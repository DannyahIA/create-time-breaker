package dev.timebreaker.content.travel;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import dev.timebreaker.content.core.Wormhole;
import dev.timebreaker.content.rewind.AreaSnapshot;
import dev.timebreaker.content.rewind.RewindRegion;
import dev.timebreaker.content.rewind.TemporalRecorder;
import dev.timebreaker.content.ring.Beam;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A temporal core's time machine: the {@link Wormhole} its black hole holds open, and the jumps it makes.
 *
 * <p>The core records its temporal field, the sphere the hoops mark out. A discharge sends that sphere back through the
 * wormhole by up to the time gap between its mouths, and never to before the wormhole opened. A jump plays out in
 * two phases:
 * <ol>
 *   <li><b>Departure</b>, {@link #DEPARTURE_TICKS}: the field's well deepens. From outside, the sphere is lensed ever
 *       more strongly until it is lost from view; from inside, clocks slow so much that the world outside seems to race
 *       ahead, as on Miller's planet.</li>
 *   <li><b>Rewind</b>: the field steps back through its recorded past, newest snapshot first, {@link #FRAME_TICKS}
 *       per snapshot, until it reaches the target: a time-lapse running backwards.</li>
 * </ol>
 * Recording, the gap and the jump itself run on the server; clients get the phase and draw it.
 */
public class TimeMachine {
	public static final int DEPARTURE_TICKS = 20 * 10;
	public static final int FRAME_TICKS = 8;
	/** Largest ball the snapshot recording can hold ({@link RewindRegion#MAX_VOLUME}); bigger fields jump only this much. */
	public static final int MAX_RECORD_RADIUS = 39;

	public enum Phase {
		NONE,
		DEPARTING,
		REWINDING
	}

	private final Wormhole wormhole = new Wormhole();
	private float gamma = 1;
	private Phase phase = Phase.NONE;
	private long phaseStart;
	private int frameCount;
	private float radius;
	private long reach;
	private long oldestSnapshot = -1;
	private long lastJumpTicks;
	private int lastJumpBlocks = -1;

	// Server only.
	private final TemporalRecorder recorder = new TemporalRecorder();
	private List<AreaSnapshot> frames = List.of();
	// The area the frames were recorded over, kept for the whole jump.
	@Nullable
	private RewindRegion jumpRegion;
	private int nextFrame;

	/**
	 * Advances the machine one tick. Returns whether anything players see changed.
	 *
	 * @param holeHeld     whether the core holds a black hole, which is what keeps the wormhole open
	 * @param recordRadius radius of the ball to record: as far as the field will reach once the hole is full
	 */
	public boolean tick(Level level, BlockPos core, boolean holeHeld, float beamEnergy, int recordRadius) {
		long now = level.getGameTime();
		long gapSeconds = wormhole.gapTicks() / 20;
		Phase phaseBefore = phase;
		long oldestBefore = oldestSnapshot;

		if (!holeHeld) {
			// The wormhole collapses, and with it everything it could reach.
			wormhole.collapse();
			recorder.forget();
			phase = Phase.NONE;
			frames = List.of();
			jumpRegion = null;
		} else {
			wormhole.tick(beamEnergy);
			gamma = Beam.lorentzFactor(beamEnergy);
			// The recording holds still during a jump: its frames have to fit the area they were taken over.
			if (phase == Phase.NONE) {
				recorder.setArea(recordRadius, () -> RewindRegion.sphere(level, core, recordRadius));
				recorder.tick(level, now, true);
			}
		}
		oldestSnapshot = recorder.getOldestSnapshotTime();

		if (phase == Phase.DEPARTING && now - phaseStart >= DEPARTURE_TICKS) {
			phase = Phase.REWINDING;
			phaseStart = now;
			nextFrame = 0;
			lastJumpBlocks = 0;
			sound(level, core, SoundEvents.WARDEN_SONIC_BOOM, 0.7f);
		}
		if (phase == Phase.REWINDING)
			tickRewind(level, core, now);

		return phase != phaseBefore || oldestSnapshot != oldestBefore || wormhole.gapTicks() / 20 != gapSeconds;
	}

	private void tickRewind(Level level, BlockPos core, long now) {
		if (nextFrame < frames.size()) {
			if (now - phaseStart < (long) nextFrame * FRAME_TICKS)
				return;
			AreaSnapshot frame = frames.get(nextFrame++);
			double reachSqr = radius * radius;
			lastJumpBlocks += frame.restore(level, jumpRegion, pos -> pos.distSqr(core) <= reachSqr);
			rewindEffects(level, core);
			return;
		}
		if (now - phaseStart < (long) frames.size() * FRAME_TICKS)
			return;
		recorder.forgetFrom(frames.get(frames.size() - 1));
		wormhole.collapse();
		lastJumpTicks = reach;
		frames = List.of();
		jumpRegion = null;
		phase = Phase.NONE;
		sound(level, core, SoundEvents.BEACON_DEACTIVATE, 0.5f);
	}

	/**
	 * Starts a jump: the core's field goes back by up to the wormhole's time gap.
	 *
	 * @param fieldRadius how far out the field reaches right now; everything within it goes
	 */
	public TemporalRecorder.Result jump(Level level, BlockPos core, float fieldRadius) {
		if (phase != Phase.NONE)
			return new TemporalRecorder.Result(TemporalRecorder.Status.BUSY, 0, 0);
		TemporalRecorder.Frames found = recorder.framesBack(level, level.getGameTime(), wormhole.gapTicks());
		if (found.status() != TemporalRecorder.Status.OK)
			return new TemporalRecorder.Result(found.status(), 0, 0);

		frames = found.frames();
		jumpRegion = recorder.getRegion();
		frameCount = frames.size();
		radius = fieldRadius;
		reach = found.rewoundTicks();
		phase = Phase.DEPARTING;
		phaseStart = level.getGameTime();
		sound(level, core, SoundEvents.PORTAL_TRIGGER, 0.6f);
		return new TemporalRecorder.Result(TemporalRecorder.Status.OK, 0, reach);
	}

	private static void rewindEffects(Level level, BlockPos core) {
		sound(level, core, SoundEvents.AMETHYST_BLOCK_RESONATE, 0.5f);
		if (level instanceof ServerLevel serverLevel) {
			Vec3 center = Vec3.atCenterOf(core);
			serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL, center.x, center.y, center.z, 80, 3, 3, 3, 0.4);
		}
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
			case REWINDING -> Mth.clamp(elapsed / Math.max(1, frameCount * FRAME_TICKS), 0, 1);
		};
	}

	public Phase getPhase() {
		return phase;
	}

	/** Radius of the sphere a jump under way is sending back. */
	public float getRadius() {
		return radius;
	}

	public long getGapTicks() {
		return wormhole.gapTicks();
	}

	public float getGamma() {
		return gamma;
	}

	/** Game time of the oldest recorded state of the field, or -1 with nothing recorded. */
	public long getOldestSnapshot() {
		return oldestSnapshot;
	}

	public long getReach() {
		return reach;
	}

	public long getLastJumpTicks() {
		return lastJumpTicks;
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
		tag.putInt("Frames", frameCount);
		tag.putFloat("Radius", radius);
		tag.putLong("Reach", reach);
		tag.putLong("Oldest", oldestSnapshot);
		tag.putLong("LastJumpTicks", lastJumpTicks);
		tag.putInt("LastJumpBlocks", lastJumpBlocks);
		return tag;
	}

	/** @param clientPacket only clients take the jump's phase: on the server a jump never survives a reload */
	public void read(CompoundTag tag, boolean clientPacket) {
		wormhole.load(tag.getDouble("Gap"));
		gamma = Math.max(1, tag.getFloat("Gamma"));
		lastJumpTicks = tag.getLong("LastJumpTicks");
		lastJumpBlocks = tag.contains("LastJumpBlocks") ? tag.getInt("LastJumpBlocks") : -1;
		if (!clientPacket)
			return;
		try {
			phase = Phase.valueOf(tag.getString("Phase"));
		} catch (IllegalArgumentException e) {
			phase = Phase.NONE;
		}
		phaseStart = tag.getLong("PhaseStart");
		frameCount = tag.getInt("Frames");
		radius = tag.getFloat("Radius");
		reach = tag.getLong("Reach");
		oldestSnapshot = tag.getLong("Oldest");
	}
}
