package dev.timebreaker.content.travel;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import dev.timebreaker.TBServerConfig;
import dev.timebreaker.content.core.Wormhole;
import dev.timebreaker.content.rewind.Echo;
import dev.timebreaker.content.rewind.RewindPlayback;
import dev.timebreaker.content.rewind.TemporalArea;
import dev.timebreaker.content.rewind.TemporalRecorder;
import dev.timebreaker.content.rewind.TimeJournal;
import dev.timebreaker.content.ring.Beam;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A temporal core's time machine: the {@link Wormhole} its black hole holds open, and the jumps it makes.
 *
 * <p>The core has the world around it recorded in the {@link TimeJournal}, its temporal field included: the ball the
 * hoops mark out. A discharge goes back through the wormhole by up to the time gap between its mouths, and never to
 * before the wormhole opened, one of two ways:
 * <ul>
 *   <li>a <b>rewind</b> sends the field back: everything in the ball, the players in it included, is as it was;</li>
 *   <li>a <b>trip</b> sends the world back around it: the field is a bubble that stays in the present, and the players
 *       in it travel back with all they have, while everything around goes back. Their past selves stay behind as
 *       {@link Echo echoes}. A trip spends the hole's mass, {@link #MASS_PER_CHANGE} for each change it undoes.</li>
 * </ul>
 * A jump plays out in two phases:
 * <ol>
 *   <li><b>Departure</b>, {@link #DEPARTURE_TICKS}: the field's well deepens. From outside, the ball is lensed ever
 *       more strongly until it is lost from view; from inside, clocks slow so much that the world outside seems to race
 *       ahead, as on Miller's planet.</li>
 *   <li><b>Rewind</b>: the field plays its recorded past backwards, a time-lapse of blocks coming apart and mobs and
 *       players walking back, until it reaches the target.</li>
 * </ol>
 * Recording, the gap and the jump itself run on the server; clients get the phase and draw it.
 */
public class TimeMachine {
	public static final int DEPARTURE_TICKS = 20 * 10;
	/** Mass a trip spends for each change it undoes: ten thousand changes take one stellar mass. */
	public static final float MASS_PER_CHANGE = 1e-4f;
	/** A trip can spend at most this much of the hole, so it never ends the hole that makes it. */
	public static final float MAX_TRIP_SHARE = 0.9f;

	public enum Phase {
		NONE,
		DEPARTING,
		REWINDING,
		/** The ball is crossing to another world: the horizon holds over it until it's gone. */
		FOLDING
	}

	private final Wormhole wormhole = new Wormhole();
	private float gamma = 1;
	private Phase phase = Phase.NONE;
	private long phaseStart;
	private int rewindTicks;
	private float radius;
	private long reach;
	private long recordingSince = -1;
	private boolean travel;
	private boolean fold;
	private long lastJumpTicks;
	private int lastJumpBlocks = -1;
	private boolean lastJumpTravel;
	private float lastJumpMass;

	// Server only.
	private final TemporalRecorder recorder;
	private long jumpStart;
	private float massOwed;
	@Nullable
	private ResourceKey<Level> foldTo;

	public TimeMachine(BlockPos core) {
		recorder = new TemporalRecorder("core", core);
	}

	/**
	 * Advances the machine one tick, on the server. Returns whether anything players see changed.
	 *
	 * @param holeHeld     whether the core holds a black hole, which is what keeps the wormhole open
	 * @param recordRadius as far as the field will reach once the hole is full: the world is recorded at least this far
	 */
	public boolean tick(ServerLevel level, BlockPos core, boolean holeHeld, float beamEnergy, int recordRadius) {
		long now = level.getGameTime();
		long gapSeconds = wormhole.gapTicks() / 20;
		Phase phaseBefore = phase;
		long sinceBefore = recordingSince;

		if (!holeHeld) {
			// The wormhole collapses, and with it everything it could reach.
			wormhole.collapse();
			recorder.setArea(level, null, () -> null);
			if (phase == Phase.DEPARTING)
				phase = Phase.NONE;
		} else {
			wormhole.tick(beamEnergy);
			gamma = Beam.lorentzFactor(beamEnergy);
			// The recorded area holds still during a jump: the jump goes back through what it recorded.
			if (phase == Phase.NONE) {
				int chunks = Math.max(TBServerConfig.travelRadiusChunks(), recordRadius / 16 + 1);
				recorder.setArea(level, chunks, () -> TemporalArea.Chunks.around(level, core, chunks));
			}
		}
		recordingSince = recorder.since(level);

		if (phase == Phase.DEPARTING && now - phaseStart >= DEPARTURE_TICKS) {
			if (fold)
				startFold(level, core, now);
			else
				startRewind(level, core, now);
		}
		if (phase == Phase.REWINDING)
			tickRewind(level, core, now);

		return phase != phaseBefore || recordingSince != sinceBefore || wormhole.gapTicks() / 20 != gapSeconds;
	}

	/** The departure is over: the ball crosses, and the core goes with it. */
	private void startFold(ServerLevel level, BlockPos core, long now) {
		ServerLevel destination = foldTo == null ? null : level.getServer().getLevel(foldTo);
		if (destination == null) {
			phase = Phase.NONE;
			fold = false;
			return;
		}
		phase = Phase.FOLDING;
		phaseStart = now;
		FoldTransfer.start(level, destination, core, radius, BlockPos.ZERO);
	}

	/**
	 * Starts a fold to the same place in another world: the whole field crosses after the departure, the machine in it
	 * included. The other world starts loading now.
	 */
	public TemporalRecorder.Status fold(ServerLevel level, BlockPos core, float fieldRadius, ServerLevel destination) {
		if (phase != Phase.NONE || recorder.isRewinding())
			return TemporalRecorder.Status.BUSY;
		radius = fieldRadius;
		travel = false;
		fold = true;
		foldTo = destination.dimension();
		jumpStart = level.getGameTime();
		phase = Phase.DEPARTING;
		phaseStart = jumpStart;
		FoldTransfer.prepare(destination, core, fieldRadius);
		sound(level, core, SoundEvents.PORTAL_TRIGGER, 0.4f);
		return TemporalRecorder.Status.OK;
	}

	/**
	 * Called on the core where the ball arrived: the wormhole's mouths were in the world it left, so it starts over,
	 * and nothing is under way.
	 */
	public void arrived() {
		wormhole.collapse();
		phase = Phase.NONE;
		fold = false;
		travel = false;
	}

	private void startRewind(ServerLevel level, BlockPos core, long now) {
		// Back to where the gap reached when the jump began: the departure itself goes too.
		long back = now - jumpStart + reach;
		TemporalArea field = TemporalArea.Ball.around(core, radius);
		boolean started;
		if (travel) {
			RewindPlayback trip = recorder.prepareTravel(level, back, field, travellers(level, field));
			started = trip != null;
			if (started) {
				massOwed = trip.changeCount() * MASS_PER_CHANGE;
				lastJumpMass = massOwed;
				recorder.play(level, trip);
			}
		} else {
			started = recorder.rewind(level, back, field).status() == TemporalRecorder.Status.OK;
		}
		RewindPlayback playback = recorder.getPlayback();
		if (!started || playback == null) {
			phase = Phase.NONE;
			travel = false;
			sound(level, core, SoundEvents.BEACON_DEACTIVATE, 0.5f);
			return;
		}
		phase = Phase.REWINDING;
		phaseStart = now;
		rewindTicks = playback.duration();
		lastJumpBlocks = 0;
		sound(level, core, SoundEvents.WARDEN_SONIC_BOOM, 0.7f);
	}

	private void tickRewind(ServerLevel level, BlockPos core, long now) {
		if ((now - phaseStart) % 8 == 0)
			rewindEffects(level, core);
		if (recorder.isRewinding())
			return;
		RewindPlayback playback = recorder.getPlayback();
		lastJumpBlocks = playback == null ? 0 : playback.changedBlocks();
		wormhole.collapse();
		lastJumpTicks = reach;
		lastJumpTravel = travel;
		travel = false;
		phase = Phase.NONE;
		sound(level, core, SoundEvents.BEACON_DEACTIVATE, 0.5f);
	}

	/**
	 * Starts a jump back by up to the wormhole's time gap: the core's field goes back, or on a trip, the world around it.
	 *
	 * @param fieldRadius how far out the field reaches right now: everything within it goes back, or on a trip stays
	 * @param holeMass    what the hole has to spend on a trip
	 */
	public TemporalRecorder.Result jump(ServerLevel level, BlockPos core, float fieldRadius, boolean travel, float holeMass) {
		if (phase != Phase.NONE || recorder.isRewinding())
			return new TemporalRecorder.Result(TemporalRecorder.Status.BUSY, 0);
		if (!recorder.hasArea())
			return new TemporalRecorder.Result(TemporalRecorder.Status.NO_REGION, 0);
		long now = level.getGameTime();
		long oldest = recorder.oldest(level);
		long available = oldest < 0 ? 0 : Math.min(wormhole.gapTicks(), now - oldest);
		if (available < TemporalRecorder.MIN_HISTORY)
			return new TemporalRecorder.Result(TemporalRecorder.Status.NO_HISTORY, 0);

		if (travel) {
			TemporalArea field = TemporalArea.Ball.around(core, fieldRadius);
			RewindPlayback trip = recorder.prepareTravel(level, available, field, travellers(level, field));
			if (trip == null)
				return new TemporalRecorder.Result(TemporalRecorder.Status.NO_HISTORY, 0);
			if (trip.changeCount() * MASS_PER_CHANGE > holeMass * MAX_TRIP_SHARE)
				return new TemporalRecorder.Result(TemporalRecorder.Status.NO_MASS, 0);
		}

		reach = available;
		radius = fieldRadius;
		this.travel = travel;
		jumpStart = now;
		phase = Phase.DEPARTING;
		phaseStart = now;
		sound(level, core, SoundEvents.PORTAL_TRIGGER, 0.6f);
		return new TemporalRecorder.Result(TemporalRecorder.Status.OK, reach);
	}

	/** Stops recording, as when the core is taken down. */
	public void stop(ServerLevel level) {
		recorder.stop(level);
	}

	/** The players in the field: on a trip, the travellers. */
	private static Set<UUID> travellers(ServerLevel level, TemporalArea field) {
		Set<UUID> travellers = new HashSet<>();
		for (Player player : level.getEntitiesOfClass(Player.class, field.bounds(), player -> field.contains(player.position())))
			if (!player.isSpectator())
				travellers.add(player.getUUID());
		return travellers;
	}

	/** Mass the trip under way has to take from the hole, now: the core takes it. */
	public float takeMassOwed() {
		float owed = massOwed;
		massOwed = 0;
		return owed;
	}

	private static void rewindEffects(ServerLevel level, BlockPos core) {
		sound(level, core, SoundEvents.AMETHYST_BLOCK_RESONATE, 0.5f);
		Vec3 center = Vec3.atCenterOf(core);
		level.sendParticles(ParticleTypes.REVERSE_PORTAL, center.x, center.y, center.z, 80, 3, 3, 3, 0.4);
	}

	private static void sound(Level level, BlockPos core, SoundEvent sound, float pitch) {
		level.playSound(null, core, sound, SoundSource.BLOCKS, 2f, pitch);
	}

	/** How far through the current phase the jump is, from 0 to 1. */
	public float progress(Level level, float partialTicks) {
		float elapsed = level.getGameTime() - phaseStart + partialTicks;
		return switch (phase) {
			case NONE -> 0;
			case DEPARTING -> Mth.clamp(elapsed / DEPARTURE_TICKS, 0, 1);
			case REWINDING -> Mth.clamp(elapsed / Math.max(1, rewindTicks), 0, 1);
			case FOLDING -> 1;
		};
	}

	public Phase getPhase() {
		return phase;
	}

	/** Radius of the ball a jump under way is sending back. */
	public float getRadius() {
		return radius;
	}

	public long getGapTicks() {
		return wormhole.gapTicks();
	}

	public float getGamma() {
		return gamma;
	}

	/** Game time the field started being recorded without a break, or -1 with nothing recorded. */
	public long getRecordingSince() {
		return recordingSince;
	}

	public long getReach() {
		return reach;
	}

	public long getLastJumpTicks() {
		return lastJumpTicks;
	}

	/** Whether the jump under way is a fold, carrying the field to another world. */
	public boolean isFolding() {
		return fold;
	}

	/** Whether the jump under way is a trip, sending the world back rather than the field. */
	public boolean isTravelling() {
		return travel;
	}

	public boolean wasLastJumpTravel() {
		return lastJumpTravel;
	}

	public float getLastJumpMass() {
		return lastJumpMass;
	}

	/** Blocks the last jump changed, or -1 before the first. */
	public int getLastJumpBlocks() {
		return lastJumpBlocks;
	}

	public CompoundTag write() {
		CompoundTag tag = new CompoundTag();
		tag.putDouble("Gap", wormhole.getGap());
		tag.putFloat("Gamma", gamma);
		tag.putString("Phase", phase.name());
		tag.putLong("PhaseStart", phaseStart);
		tag.putInt("RewindTicks", rewindTicks);
		tag.putFloat("Radius", radius);
		tag.putLong("Reach", reach);
		tag.putLong("Since", recordingSince);
		tag.putLong("LastJumpTicks", lastJumpTicks);
		tag.putInt("LastJumpBlocks", lastJumpBlocks);
		tag.putBoolean("Travel", travel);
		tag.putBoolean("Fold", fold);
		tag.putBoolean("LastJumpTravel", lastJumpTravel);
		tag.putFloat("LastJumpMass", lastJumpMass);
		return tag;
	}

	/** @param clientPacket only clients take the jump's phase: on the server a jump never survives a reload */
	public void read(CompoundTag tag, boolean clientPacket) {
		wormhole.load(tag.getDouble("Gap"));
		gamma = Math.max(1, tag.getFloat("Gamma"));
		lastJumpTicks = tag.getLong("LastJumpTicks");
		lastJumpBlocks = tag.contains("LastJumpBlocks") ? tag.getInt("LastJumpBlocks") : -1;
		lastJumpTravel = tag.getBoolean("LastJumpTravel");
		lastJumpMass = tag.getFloat("LastJumpMass");
		if (!clientPacket)
			return;
		travel = tag.getBoolean("Travel");
		fold = tag.getBoolean("Fold");
		try {
			phase = Phase.valueOf(tag.getString("Phase"));
		} catch (IllegalArgumentException e) {
			phase = Phase.NONE;
		}
		phaseStart = tag.getLong("PhaseStart");
		rewindTicks = tag.getInt("RewindTicks");
		radius = tag.getFloat("Radius");
		reach = tag.getLong("Reach");
		recordingSince = tag.contains("Since") ? tag.getLong("Since") : -1;
	}
}
