package dev.timebreaker.content.travel;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;

import dev.timebreaker.TBLang;
import it.unimi.dsi.fastutil.longs.LongSets;
import dev.timebreaker.content.core.BlackHole;
import dev.timebreaker.TBDimensions;
import dev.timebreaker.TBServerConfig;
import dev.timebreaker.content.core.Containment;
import dev.timebreaker.content.core.FallingSingularity;
import dev.timebreaker.content.core.FieldClock;
import dev.timebreaker.content.core.FieldRegulatorBlockEntity;
import dev.timebreaker.content.core.Gravity;
import dev.timebreaker.content.core.Vessel;
import dev.timebreaker.content.rewind.TemporalArea;
import dev.timebreaker.content.rewind.TemporalRecorder;
import dev.timebreaker.content.rewind.TimeJournal;
import dev.timebreaker.content.ring.Beam;
import dev.timebreaker.content.ring.ParticleInjectorBlockEntity;
import dev.timebreaker.content.ring.RingLocator;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The core at the heart of a ring. With the ring's beam at level 1 or above and working containment around it,
 * collisions in the core light a micro black hole that the beam then feeds (see {@link BlackHole}). The hole is
 * what sends travellers to Day Zero: a trip takes {@link #TRIP_MASS} out of it.
 *
 * <p>The hole can grow as large as the emitters can hold and the room around it allows: its innermost stable orbit
 * has to stay clear of the nearest emitter or vessel wall. Out in the open it swallows the air and pulls in
 * whatever comes near (see {@link Gravity}); a sealed {@link Vessel} keeps it in vacuum and everyone outside safe.
 *
 * <p>If the containment gives way, the hole breaks <em>loose</em>. It is charged, so while the ring's field is up it
 * stays trapped where it is, like a particle in a Penning trap, but nothing keeps it fed or clean any more: it
 * swallows the air and the blocks around it and grows, slowly, at the Eddington limit. Containment that can hold it
 * again recaptures it. If the ring's beam stops, or the hole outgrows what its field can hold, it falls.
 *
 * <p>A held hole also keeps a wormhole open, which makes the core a time machine ({@link TimeMachine}): a discharge
 * at the ring's injector sends the core's temporal field back in time.
 */
public class TemporalChamberBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
	/** Mass a trip to Day Zero takes out of the hole: a stellar one. One pair of emitters at 128 RPM holds this much. */
	public static final float TRIP_MASS = BlackHole.Tier.STELLAR.minMass;
	private static final int CONTAINMENT_SCAN_INTERVAL = 10;
	private static final int VESSEL_SCAN_INTERVAL = 40;
	private static final int RING_SEARCH_INTERVAL = 40;
	/** How long the core shows a drain after the last word of one, in ticks. */
	private static final int DRAIN_LINGER = 10;
	/** The ring's field holds a loose hole of up to one mass per this much beam energy. */
	public static final float TRAP_ENERGY_PER_MASS = 1000;
	/** Blocks a loose hole tries to swallow each tick, at random within its reach. */
	private static final int SWALLOW_SAMPLES = 6;

	private final BlackHole hole = new BlackHole();
	private final TimeMachine timeMachine;
	private Containment containment = Containment.NONE;
	private Vessel vessel = Vessel.NONE;
	private float capacity;
	// The finest clock in the vessel's wall the hole can lock onto, the finest fitted at all, and the field's radius.
	private FieldClock clock = FieldClock.INTERNAL;
	private FieldClock fittedClock = FieldClock.INTERNAL;
	private float fieldRadius;
	private boolean loose;
	// Being drained through the wormhole, and how much mass went per tick.
	private boolean draining;
	private float drainRate;
	private long lastDrained;
	private boolean feeding;
	private boolean inRing;
	private Beam.Band band = Beam.Band.NONE;
	private float syncedMass;
	private float syncedCapacity;
	private boolean syncedDraining;

	// Server only.
	@Nullable
	private BlockPos injectorPos;
	private int searchCooldown;
	private int scanCooldown;
	private int vesselCooldown;
	private Vessel syncedVessel = Vessel.NONE;

	// Client only: spin of the hoops and the disc, in degrees, and the hoops' radius as they open up.
	private float spin;
	private float previousSpin;
	private float field;
	private float previousField;

	public TemporalChamberBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);
		timeMachine = new TimeMachine(pos);
	}

	@Override
	public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

	@Override
	public void tick() {
		super.tick();
		if (level == null)
			return;
		if (level.isClientSide) {
			tickVisuals();
			return;
		}

		if (scanCooldown-- <= 0) {
			scanCooldown = CONTAINMENT_SCAN_INTERVAL;
			containment = Containment.scan(level, worldPosition);
		}
		if (vesselCooldown-- <= 0) {
			vesselCooldown = VESSEL_SCAN_INTERVAL;
			vessel = Vessel.scan(level, worldPosition);
		}
		capacity = Math.min(containment.capacity(), BlackHole.massFitting(room()));

		ParticleInjectorBlockEntity injector = findInjector();
		float energy = injector == null ? 0 : injector.getBeamEnergy();
		// While the ring drains the hole, its beam isn't feeding it.
		float feedEnergy = injector != null && injector.isDraining() ? 0 : energy;
		if (draining && level.getGameTime() - lastDrained > DRAIN_LINGER)
			draining = false;
		boolean wasOverloaded = hole.isOverloaded();
		boolean wasLoose = loose;
		if (loose)
			tickLoose(energy);
		else
			switch (hole.tick(feedEnergy, capacity, vessel.airDensity())) {
				case IGNITED -> effects(SoundEvents.BEACON_ACTIVATE, 0.6f);
				case EVAPORATED -> hawkingFlash();
				case BREACH -> breakLoose(energy);
				default -> {}
			}
		if (hole.getMass() > 0)
			Gravity.pull(level, Vec3.atCenterOf(worldPosition), hole.getMass(), this::canReach);
		float previousRadius = fieldRadius;
		FieldClock previousClock = clock;
		updateField();
		int recordRadius = (int) Math.ceil(Math.min(TBServerConfig.maxFieldRadius(), BlackHole.fieldRadius(capacity, clock.precision)));
		// Ponder's virtual worlds tick the core too, but have no journal.
		boolean timeChanged = level instanceof ServerLevel serverLevel && timeMachine.tick(serverLevel, worldPosition, holdsHole(), energy, recordRadius)
			|| Math.abs(fieldRadius - previousRadius) >= 0.25f || clock != previousClock;
		// A trip back spends the hole that sends it.
		float owed = timeMachine.takeMassOwed();
		if (owed > 0 && hole.spend(owed))
			hawkingFlash();
		if (injector != null)
			injector.linkCore(worldPosition, holdsHole());

		Beam.Band nextBand = injector == null ? Beam.Band.NONE : injector.getBeamBand();
		boolean nextFeeding = !loose && hole.getMass() > 0 && BlackHole.feedRate(energy) > 0;
		boolean changed = timeChanged || draining != syncedDraining || Math.abs(hole.getMass() - syncedMass) >= 0.01f
			|| capacity != syncedCapacity
			|| vessel.state() != syncedVessel.state() || vessel.innerRadius() != syncedVessel.innerRadius()
			|| !Objects.equals(vessel.leak(), syncedVessel.leak())
			|| hole.isOverloaded() != wasOverloaded || loose != wasLoose
			|| nextFeeding != feeding || nextBand != band || (injector != null) != inRing;
		feeding = nextFeeding;
		band = nextBand;
		inRing = injector != null;
		if (changed)
			sync();
	}

	/**
	 * Called by the ring's injector while its recovery cavities drain the hole: this much mass has gone through the
	 * wormhole into the beam, to leave the ring as light. The last of it goes in a Hawking flash.
	 */
	public void drainThroughWormhole(float mass) {
		if (!holdsHole())
			return;
		drainRate = mass;
		lastDrained = level.getGameTime();
		draining = true;
		if (hole.spend(mass))
			hawkingFlash();
	}

	/** Whether the core holds a black hole in its containment, which keeps its wormhole open. */
	public boolean holdsHole() {
		return hole.getMass() > 0 && !loose;
	}

	/** Called by the ring's injector on a discharge: sends the temporal field back through the wormhole. */
	public TemporalRecorder.Result jump(boolean travel) {
		if (!(level instanceof ServerLevel serverLevel))
			return new TemporalRecorder.Result(TemporalRecorder.Status.NO_REGION, 0);
		TemporalRecorder.Result result = timeMachine.jump(serverLevel, worldPosition, fieldRadius, travel, hole.getMass());
		sync();
		return result;
	}

	public TimeMachine getTimeMachine() {
		return timeMachine;
	}

	/**
	 * Finds the finest running clock among the regulators in the vessel's wall that the hole is heavy enough for, and
	 * how far the field reaches with it.
	 */
	private void updateField() {
		BlackHole.Tier tier = BlackHole.Tier.of(hole.getMass());
		clock = FieldClock.INTERNAL;
		fittedClock = FieldClock.INTERNAL;
		for (long packed : vessel.regulators()) {
			if (!(level.getBlockEntity(BlockPos.of(packed)) instanceof FieldRegulatorBlockEntity regulator))
				continue;
			FieldClock running = regulator.getRunningClock();
			fittedClock = fittedClock.finer(running);
			if (running.locksOnto(tier))
				clock = clock.finer(running);
		}
		fieldRadius = Math.min(TBServerConfig.maxFieldRadius(), BlackHole.fieldRadius(hole.getMass(), clock.precision));
	}

	/** Free space around the hole: up to the nearest emitter, or the vessel's wall. */
	private float room() {
		return Math.min(containment.room(), vessel.room());
	}

	/** Inside a sealed vessel the hole only gets at what is in there with it. */
	private boolean canReach(Entity entity) {
		return !vessel.sealed() || vessel.contains(BlockPos.containing(entity.getBoundingBox().getCenter()));
	}

	@Nullable
	private ParticleInjectorBlockEntity findInjector() {
		if (injectorPos != null && level.isLoaded(injectorPos)
			&& level.getBlockEntity(injectorPos) instanceof ParticleInjectorBlockEntity injector && injector.ringContains(worldPosition))
			return injector;
		injectorPos = null;
		if (searchCooldown-- > 0)
			return null;
		searchCooldown = RING_SEARCH_INTERVAL;
		ParticleInjectorBlockEntity found = RingLocator.find(level, worldPosition);
		if (found != null)
			injectorPos = found.getBlockPos();
		return found;
	}

	/** The last of an evaporating hole leaves in a burst of Hawking radiation. */
	private void hawkingFlash() {
		if (!(level instanceof ServerLevel serverLevel))
			return;
		Vec3 center = Vec3.atCenterOf(worldPosition);
		serverLevel.sendParticles(ParticleTypes.FLASH, center.x, center.y, center.z, 1, 0, 0, 0, 0);
		serverLevel.sendParticles(ParticleTypes.END_ROD, center.x, center.y, center.z, 40, 0.2, 0.2, 0.2, 0.25);
		effects(SoundEvents.BEACON_DEACTIVATE, 1.4f);
	}

	/** Most mass the ring's field can keep in place once it is loose. */
	public static float trapCapacity(float beamEnergy) {
		return beamEnergy / TRAP_ENERGY_PER_MASS;
	}

	/** The beams gave way. While the ring's field is up, the hole stays where it is, loose. */
	private void breakLoose(float energy) {
		if (hole.getMass() > trapCapacity(energy)) {
			breach();
			return;
		}
		loose = true;
		effects(SoundEvents.WARDEN_SONIC_BOOM, 0.5f);
	}

	private void tickLoose(float energy) {
		if (hole.getMass() > trapCapacity(energy)) {
			breach();
			return;
		}
		if (hole.drift(vessel.airDensity()) == BlackHole.Event.EVAPORATED) {
			loose = false;
			hawkingFlash();
			return;
		}
		if (level instanceof ServerLevel serverLevel) {
			int swallowed = Gravity.swallowBlocks(serverLevel, Vec3.atCenterOf(worldPosition), Gravity.swallowRadius(hole.getMass()),
				SWALLOW_SAMPLES, worldPosition);
			hole.swallow(swallowed * BlackHole.MASS_PER_BLOCK);
		}
		if (hole.getMass() <= capacity) {
			loose = false;
			effects(SoundEvents.BEACON_POWER_SELECT, 0.6f);
		}
	}

	/** Nothing holds the hole up any more: it leaves the core and falls. */
	private void breach() {
		float mass = hole.getMass();
		hole.release();
		loose = false;
		if (level instanceof ServerLevel serverLevel)
			FallingSingularity.spawn(serverLevel, Vec3.atCenterOf(worldPosition), mass);
		effects(SoundEvents.WARDEN_SONIC_BOOM, 0.5f);
	}

	private void effects(SoundEvent sound, float pitch) {
		level.playSound(null, worldPosition, sound, SoundSource.BLOCKS, 1.5f, pitch);
	}

	@Override
	public void destroy() {
		super.destroy();
		if (level instanceof ServerLevel serverLevel)
			timeMachine.stop(serverLevel);
		// Breaking the core frees whatever it was holding.
		if (level instanceof ServerLevel && hole.getMass() > 0)
			breach();
	}

	private void tickVisuals() {
		ActiveCores.track(this);
		if (hole.getMass() > 0)
			Gravity.pull(level, Vec3.atCenterOf(worldPosition), hole.getMass(), this::canReach);
		previousSpin = spin;
		spin = (spin + 2 + 6 * Math.min(3, hole.getMass())) % 360;
		previousField = field;
		field += (fieldRadius - field) * 0.05f;

		RandomSource random = level.random;
		Vec3 center = Vec3.atCenterOf(worldPosition);
		float radius = BlackHole.schwarzschildRadius(hole.getMass());
		if (feeding) {
			// Portal particles start at position + velocity and drift back, so these stream into the hole.
			for (int i = 0; i < 2; i++) {
				Vec3 offset = randomDirection(random).scale(3 + radius * 3 + random.nextFloat() * 3);
				level.addParticle(ParticleTypes.PORTAL, center.x, center.y, center.z, offset.x, offset.y, offset.z);
			}
		}
		if (draining) {
			// The hole's mass leaving through the wormhole, as light.
			for (int i = 0; i < 3; i++) {
				Vec3 out = randomDirection(random).scale(0.3 + random.nextFloat() * 0.3);
				level.addParticle(ParticleTypes.END_ROD, center.x, center.y, center.z, out.x, out.y, out.z);
			}
		}
		if (!vessel.sealed() && hole.getMass() >= BlackHole.BONDI_MASS / 2) {
			// Air rushing in, the Bondi flow.
			Vec3 offset = randomDirection(random).scale(2 + radius * 4);
			Vec3 from = center.add(offset);
			Vec3 velocity = offset.normalize().scale(-0.25);
			level.addParticle(ParticleTypes.CLOUD, from.x, from.y, from.z, velocity.x, velocity.y, velocity.z);
		}
	}

	private static Vec3 randomDirection(RandomSource random) {
		return new Vec3(random.nextGaussian(), random.nextGaussian() * 0.5, random.nextGaussian()).normalize();
	}

	public boolean canSendTraveller() {
		return !loose && hole.getMass() >= TRIP_MASS;
	}

	/** What came of asking for a fold, and the part of the machine the field fell short of if that's why it failed. */
	public record FoldResult(TemporalRecorder.Status status, @Nullable BlockPos shortOf) {}

	/**
	 * Called by the ring's injector on a discharge set to Day Zero: folds the whole field over to the same place in the
	 * other world, Day Zero from the present or the present from Day Zero, with the machine in it. It takes the beam at
	 * Day Zero, a stellar hole to pay for it, and a field that takes all of the machine along.
	 */
	public FoldResult foldAcross(ParticleInjectorBlockEntity injector, BlockPos discharger) {
		if (!(level instanceof ServerLevel serverLevel))
			return new FoldResult(TemporalRecorder.Status.NO_REGION, null);
		ResourceKey<Level> to = level.dimension() == Level.OVERWORLD ? TBDimensions.DAY_ZERO
			: level.dimension() == TBDimensions.DAY_ZERO ? Level.OVERWORLD : null;
		ServerLevel destination = to == null ? null : serverLevel.getServer().getLevel(to);
		if (destination == null)
			return new FoldResult(TemporalRecorder.Status.WRONG_DIMENSION, null);
		if (injector.getBeamBand() != Beam.Band.DAY_ZERO)
			return new FoldResult(TemporalRecorder.Status.NOT_DAY_ZERO, null);
		if (!canSendTraveller())
			return new FoldResult(TemporalRecorder.Status.NO_MASS, null);
		float reach = Math.min(fieldRadius, TBServerConfig.maxFoldRadius());
		BlockPos shortOf = FoldCheck.firstOutside(TemporalArea.Ball.around(worldPosition, reach), FoldCheck.machine(injector, this, discharger));
		if (shortOf != null)
			return new FoldResult(TemporalRecorder.Status.FIELD_TOO_SMALL, shortOf);
		TemporalRecorder.Status status = timeMachine.fold(serverLevel, worldPosition, reach, destination);
		if (status == TemporalRecorder.Status.OK)
			spendForTrip();
		return new FoldResult(status, null);
	}

	/** Called where a fold set this core down. */
	void arrivedThroughFold() {
		timeMachine.arrived();
		setChanged();
	}

	/** Called where a fold took this core from: it lives on in the other world, so it's let go of without a breach. */
	void departedThroughFold() {
		if (level instanceof ServerLevel serverLevel)
			timeMachine.stop(serverLevel);
	}

	/** Takes a trip's worth of mass out of the hole. */
	public void spendForTrip() {
		if (hole.spend(TRIP_MASS))
			hawkingFlash();
		sync();
	}

	public float getMass() {
		return hole.getMass();
	}

	public float getCapacity() {
		return capacity;
	}

	public boolean isLoose() {
		return loose;
	}

	public Containment getContainment() {
		return containment;
	}

	public Vessel getVessel() {
		return vessel;
	}

	/** Radius of the temporal field the hoops mark out, as it opens up. Client only. */
	/** How far out the temporal field reaches. */
	public float getFieldReach() {
		return fieldRadius;
	}

	public float getFieldRadius(float partialTicks) {
		return Mth.lerp(partialTicks, previousField, field);
	}

	/** Space the disc can spread into before it would show through the walls. */
	public float getDiscLimit() {
		return room() - 0.3f;
	}

	public boolean isInRing() {
		return inRing;
	}

	public Beam.Band getBand() {
		return band;
	}

	/** Spin of the hoops and the disc in degrees, smoothed between ticks. Client only. */
	public float getSpin(float partialTicks) {
		float delta = spin - previousSpin;
		if (delta < 0)
			delta += 360;
		return previousSpin + delta * partialTicks;
	}

	private void sync() {
		syncedMass = hole.getMass();
		syncedCapacity = capacity;
		syncedDraining = draining;
		syncedVessel = vessel;
		sendData();
		setChanged();
	}

	@Override
	protected AABB createRenderBoundingBox() {
		return new AABB(worldPosition).inflate(Math.max(5, fieldRadius + 2));
	}

	@Override
	protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
		super.write(tag, registries, clientPacket);
		tag.putFloat("Mass", hole.getMass());
		tag.putInt("Overload", hole.getOverload());
		tag.putBoolean("Feeding", feeding);
		tag.putBoolean("InRing", inRing);
		tag.putString("Band", band.name());
		tag.putFloat("Capacity", capacity);
		tag.putFloat("FieldRadius", fieldRadius);
		tag.putString("Clock", clock.name());
		tag.putString("FittedClock", fittedClock.name());
		tag.putBoolean("Loose", loose);
		tag.putBoolean("Draining", draining);
		tag.putFloat("DrainRate", drainRate);
		tag.put("TimeMachine", timeMachine.write());
		CompoundTag strengths = new CompoundTag();
		CompoundTag distances = new CompoundTag();
		for (Direction side : Direction.values()) {
			strengths.putFloat(side.getName(), containment.strength(side));
			distances.putInt(side.getName(), containment.distance(side));
		}
		tag.put("Containment", strengths);
		tag.put("Distances", distances);
		CompoundTag shell = new CompoundTag();
		shell.putString("State", vessel.state().name());
		shell.putFloat("InnerRadius", vessel.innerRadius());
		if (vessel.leak() != null)
			shell.putLong("Leak", vessel.leak().asLong());
		tag.put("Vessel", shell);
	}

	@Override
	protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
		super.read(tag, registries, clientPacket);
		hole.load(tag.getFloat("Mass"), tag.getInt("Overload"));
		feeding = tag.getBoolean("Feeding");
		inRing = tag.getBoolean("InRing");
		try {
			band = Beam.Band.valueOf(tag.getString("Band"));
		} catch (IllegalArgumentException e) {
			band = Beam.Band.NONE;
		}
		capacity = tag.getFloat("Capacity");
		fieldRadius = tag.getFloat("FieldRadius");
		clock = clockNamed(tag.getString("Clock"));
		fittedClock = clockNamed(tag.getString("FittedClock"));
		loose = tag.getBoolean("Loose");
		draining = tag.getBoolean("Draining");
		drainRate = tag.getFloat("DrainRate");
		timeMachine.read(tag.getCompound("TimeMachine"), clientPacket);
		CompoundTag strengths = tag.getCompound("Containment");
		CompoundTag distances = tag.getCompound("Distances");
		Map<Direction, Float> loadedStrengths = new EnumMap<>(Direction.class);
		Map<Direction, Integer> loadedDistances = new EnumMap<>(Direction.class);
		for (Direction side : Direction.values()) {
			if (strengths.getFloat(side.getName()) > 0)
				loadedStrengths.put(side, strengths.getFloat(side.getName()));
			if (distances.getInt(side.getName()) > 0)
				loadedDistances.put(side, distances.getInt(side.getName()));
		}
		containment = new Containment(loadedStrengths, loadedDistances);
		if (!clientPacket)
			return;
		// What the goggles and the renderer need; the server scans the vessel again on its own.
		CompoundTag shell = tag.getCompound("Vessel");
		Vessel.State state;
		try {
			state = Vessel.State.valueOf(shell.getString("State"));
		} catch (IllegalArgumentException e) {
			state = Vessel.State.NONE;
		}
		vessel = new Vessel(state, shell.getFloat("InnerRadius"), LongSets.EMPTY_SET,
			shell.contains("Leak") ? BlockPos.of(shell.getLong("Leak")) : null, LongSets.EMPTY_SET);
		invalidateRenderBoundingBox();
	}

	@Override
	public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
		TBLang.translate("gui.goggles.core")
			.forGoggles(tooltip);
		addContainmentTooltip(tooltip);
		addHoleTooltip(tooltip);
		addTimeMachineTooltip(tooltip);
		return true;
	}

	private void addTimeMachineTooltip(List<Component> tooltip) {
		if (!holdsHole())
			return;
		TimeMachine machine = timeMachine;
		long gap = machine.getGapTicks();
		TBLang.translate("gui.goggles.core.wormhole", TBLang.formatTicks(gap), String.format("%.1f", machine.getGamma()))
			.style(ChatFormatting.LIGHT_PURPLE)
			.forGoggles(tooltip, 1);

		switch (machine.getPhase()) {
			case DEPARTING -> TBLang.translate(machine.isFolding() ? "gui.goggles.core.jump.folding" : "gui.goggles.core.jump.departing")
				.style(ChatFormatting.AQUA)
				.forGoggles(tooltip, 1);
			case FOLDING -> TBLang.translate("gui.goggles.core.jump.folding")
				.style(ChatFormatting.AQUA)
				.forGoggles(tooltip, 1);
			case REWINDING -> TBLang.translate(machine.isTravelling() ? "gui.goggles.core.jump.travelling" : "gui.goggles.core.jump.rewinding",
					TBLang.formatTicks(machine.getReach()))
				.style(ChatFormatting.AQUA)
				.forGoggles(tooltip, 1);
			case NONE -> {
				long since = machine.getRecordingSince();
				if (since < 0)
					TBLang.translate("gui.goggles.core.wormhole.recording").style(ChatFormatting.GRAY).forGoggles(tooltip, 1);
				else {
					long recorded = Math.min(level.getGameTime() - since, TimeJournal.historyTicks());
					TBLang.translate("gui.goggles.core.wormhole.reach", TBLang.formatTicks(Math.min(gap, recorded)),
							TBLang.formatTicks(recorded))
						.style(ChatFormatting.GRAY)
						.forGoggles(tooltip, 1);
				}
				if (machine.getLastJumpBlocks() >= 0 && machine.wasLastJumpTravel())
					TBLang.translate("gui.goggles.core.jump.last_trip", TBLang.formatTicks(machine.getLastJumpTicks()),
							machine.getLastJumpBlocks(), String.format("%.2f", machine.getLastJumpMass()))
						.style(ChatFormatting.DARK_GRAY)
						.forGoggles(tooltip, 1);
				else if (machine.getLastJumpBlocks() >= 0)
					TBLang.translate("gui.goggles.core.jump.last", TBLang.formatTicks(machine.getLastJumpTicks()),
							machine.getLastJumpBlocks())
						.style(ChatFormatting.DARK_GRAY)
						.forGoggles(tooltip, 1);
			}
		}
	}

	private void addContainmentTooltip(List<Component> tooltip) {
		addVesselTooltip(tooltip);
		if (containment.capacity() <= 0) {
			TBLang.translate("gui.goggles.core.no_containment")
				.style(ChatFormatting.GOLD)
				.forGoggles(tooltip, 1);
			return;
		}
		TBLang.translate("gui.goggles.core.containment", format(capacity))
			.style(ChatFormatting.AQUA)
			.forGoggles(tooltip, 1);
		if (capacity < containment.capacity())
			TBLang.translate("gui.goggles.core.cramped", format(room()))
				.style(ChatFormatting.GOLD)
				.forGoggles(tooltip, 1);
		for (Direction.Axis axis : Direction.Axis.values()) {
			float positive = containment.strength(Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE));
			float negative = containment.strength(Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE));
			if (positive <= 0 && negative <= 0)
				continue;
			TBLang.translate("gui.goggles.core.axis", axis.getName().toUpperCase(), Math.round(negative), Math.round(positive))
				.style(positive == negative ? ChatFormatting.GRAY : ChatFormatting.GOLD)
				.forGoggles(tooltip, 1);
		}
	}

	private void addVesselTooltip(List<Component> tooltip) {
		switch (vessel.state()) {
			case SEALED -> TBLang.translate("gui.goggles.core.vessel.sealed", format(vessel.innerRadius()))
				.style(ChatFormatting.AQUA)
				.forGoggles(tooltip, 1);
			case LEAKING -> {
				BlockPos leak = vessel.leak();
				(leak == null ? TBLang.translate("gui.goggles.core.vessel.open")
					: TBLang.translate("gui.goggles.core.vessel.leaking", leak.getX(), leak.getY(), leak.getZ()))
					.style(ChatFormatting.GOLD)
					.forGoggles(tooltip, 1);
			}
			case NONE -> TBLang.translate("gui.goggles.core.vessel.none", format(BlackHole.BONDI_MASS))
				.style(ChatFormatting.GRAY)
				.forGoggles(tooltip, 1);
		}
	}

	private void addHoleTooltip(List<Component> tooltip) {
		float mass = hole.getMass();
		if (mass <= 0) {
			if (!inRing)
				TBLang.translate("gui.goggles.core.no_ring").style(ChatFormatting.GOLD).forGoggles(tooltip, 1);
			else
				TBLang.translate("gui.goggles.core.idle").style(ChatFormatting.DARK_GRAY).forGoggles(tooltip, 1);
			return;
		}

		float radius = BlackHole.schwarzschildRadius(mass);
		BlackHole.Tier tier = BlackHole.Tier.of(mass);
		TBLang.translate("gui.goggles.core.tier", tier.number(), TBLang.translate(tier.langKey()).component())
			.style(ChatFormatting.LIGHT_PURPLE)
			.forGoggles(tooltip, 1);
		TBLang.translate("gui.goggles.core.hole", format(mass), format(capacity))
			.style(ChatFormatting.LIGHT_PURPLE)
			.forGoggles(tooltip, 1);
		TBLang.translate("gui.goggles.core.radius", format(radius), format(radius * BlackHole.SHADOW_FACTOR))
			.style(ChatFormatting.GRAY)
			.forGoggles(tooltip, 1);
		if (capacity > 0)
			addFieldTooltip(tooltip);

		if (!vessel.sealed() && mass >= BlackHole.BONDI_MASS)
			TBLang.translate("gui.goggles.core.accreting").style(ChatFormatting.RED).forGoggles(tooltip, 1);
		if (draining && drainRate > 0)
			TBLang.translate("gui.goggles.core.draining", String.format("%.2f", drainRate * 1200),
					TBLang.formatTicks((long) (mass / drainRate)))
				.style(ChatFormatting.AQUA)
				.forGoggles(tooltip, 1);
		if (loose) {
			TBLang.translate("gui.goggles.core.loose", format(Gravity.swallowRadius(mass)))
				.style(ChatFormatting.RED)
				.forGoggles(tooltip, 1);
			TBLang.translate("gui.goggles.core.loose.recapture", format(mass))
				.style(ChatFormatting.GOLD)
				.forGoggles(tooltip, 1);
			TBLang.translate("gui.goggles.core.loose.drop")
				.style(ChatFormatting.GRAY)
				.forGoggles(tooltip, 1);
			return;
		}
		if (mass > capacity && !hole.isOverloaded())
			TBLang.translate("gui.goggles.core.strained", format(capacity * BlackHole.BREAKING_POINT))
				.style(ChatFormatting.GOLD)
				.forGoggles(tooltip, 1);
		else if (hole.isOverloaded())
			TBLang.translate("gui.goggles.core.overload").style(ChatFormatting.RED).forGoggles(tooltip, 1);
		else if (!feeding)
			TBLang.translate("gui.goggles.core.unfed", TBLang.formatTicks((long) BlackHole.lifetimeTicks(mass)))
				.style(ChatFormatting.GOLD)
				.forGoggles(tooltip, 1);

		if (mass >= TRIP_MASS)
			TBLang.translate(band == Beam.Band.DAY_ZERO ? "gui.goggles.core.ready" : "gui.goggles.core.needs_day_zero")
				.style(band == Beam.Band.DAY_ZERO ? ChatFormatting.GREEN : ChatFormatting.GRAY)
				.forGoggles(tooltip, 1);
		else
			TBLang.translate("gui.goggles.core.needs_mass", format(TRIP_MASS))
				.style(ChatFormatting.DARK_GRAY)
				.forGoggles(tooltip, 1);
	}

	private void addFieldTooltip(List<Component> tooltip) {
		TBLang.translate("gui.goggles.core.field", format(fieldRadius), TBLang.translate(clock.langKey()).component())
			.style(ChatFormatting.GRAY)
			.forGoggles(tooltip, 1);
		if (fittedClock != clock)
			TBLang.translate("gui.goggles.core.field.no_lock", TBLang.translate(fittedClock.langKey()).component(),
					TBLang.translate(fittedClock.minTier.langKey()).component())
				.style(ChatFormatting.GOLD)
				.forGoggles(tooltip, 1);
	}

	private static FieldClock clockNamed(String name) {
		try {
			return FieldClock.valueOf(name);
		} catch (IllegalArgumentException e) {
			return FieldClock.INTERNAL;
		}
	}

	private static String format(float value) {
		return String.format("%.2f", value);
	}
}
