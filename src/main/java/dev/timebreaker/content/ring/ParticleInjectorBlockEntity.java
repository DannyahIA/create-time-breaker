package dev.timebreaker.content.ring;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;

import dev.timebreaker.TBLang;
import dev.timebreaker.content.rewind.RewindPlayback;
import dev.timebreaker.content.rewind.TemporalDischargerBlock;
import dev.timebreaker.content.rewind.RewindRegion;
import dev.timebreaker.content.rewind.TemporalArea;
import dev.timebreaker.content.rewind.TemporalRecorder;
import dev.timebreaker.content.rewind.TimeJournal;
import dev.timebreaker.content.travel.TemporalChamberBlockEntity;
import dev.timebreaker.content.travel.TemporalTravel;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.createmod.catnip.lang.LangBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class ParticleInjectorBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {

	private RingScan.Status status = RingScan.Status.NO_RING;
	private int segmentCount;
	private int diameter;
	private int cavityCount;
	private float totalField;
	private float phaseSync;
	private int reversedCavities;
	@Nullable
	private BlockPos problem;

	// Segments of the closed ring in walking order. Synced so the client can draw the beam along them.
	private List<BlockPos> beamPath = List.of();
	// Server only: columns enclosed by the ring, for finding chambers inside it.
	private LongSet ringInterior = new LongOpenHashSet();

	private final Beam beam = new Beam();
	private boolean injecting;
	private float syncedEnergy;
	private boolean syncedInjecting;

	// Server only: the ring's hold on the time journal, for rewinding the area inside it.
	private final TemporalRecorder recorder;
	private boolean recording;
	private long recordingSince = -1;
	private boolean rewinding;
	@Nullable
	private TemporalRecorder.Status lastDischarge;
	private long lastRewindTicks;
	private int lastRewindBlocks;
	private boolean lastWasJump;
	private boolean lastWasFold;
	// Where the field fell short of the machine, when that's why the last discharge failed.
	@Nullable
	private BlockPos lastShortOf;
	// A core inside the ring holding a black hole turns discharges into jumps through its wormhole.
	@Nullable
	private BlockPos corePos;
	private boolean wormhole;
	// Recovery cavities on the ring (server only) and light ports on its dipoles. While a hole drains, how much of
	// what the ports can shed is pouring out of them, from 0 to 1.
	private List<BlockPos> recoveryCavities = List.of();
	private int recoveryCount;
	private List<BlockPos> ports = List.of();
	private boolean draining;
	private float shedFraction;

	@Nullable
	private List<Vec3> smoothBeamPath;
	// Client only: position of the beam's head along beamPath, in segments, and how far it moves per tick.
	private float beamHead;
	private float beamSpeed;

	public ParticleInjectorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);
		setLazyTickRate(20);
		recorder = new TemporalRecorder("injector", pos);
	}

	@Override
	public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

	@Override
	public void tick() {
		super.tick();
		if (level == null)
			return;
		if (level.isClientSide) {
			advanceBeamHead();
			return;
		}
		tickBeam();
		tickRecorder();
	}

	@Override
	public void lazyTick() {
		super.lazyTick();
		if (level == null || level.isClientSide)
			return;
		boolean ringChanged = rescan();
		boolean beamChanged = Math.abs(beam.getEnergy() - syncedEnergy) >= 1 || injecting != syncedInjecting;
		if (ringChanged || beamChanged)
			sync();
	}

	private void tickBeam() {
		// Freeze the beam until the whole ring is loaded again.
		if (status == RingScan.Status.UNLOADED)
			return;

		injecting = level.hasNeighborSignal(worldPosition);
		Beam.Band bandBefore = beam.getBand();
		int ringDiameter = status == RingScan.Status.CLOSED ? diameter : 0;

		float demand = 0;
		List<RecoveryCavityBlockEntity> cavities = new ArrayList<>(recoveryCavities.size());
		for (BlockPos pos : recoveryCavities) {
			if (level.getBlockEntity(pos) instanceof RecoveryCavityBlockEntity cavity) {
				cavities.add(cavity);
				demand += cavity.getDemand();
			}
		}
		// A hole held in the core can feed the beam through the wormhole, as fast as the ring can shed the light.
		TemporalChamberBlockEntity core = ringDiameter > 0 ? linkedCore() : null;
		float shed = Beam.shedLimit(ports.size());
		float supplyLimit = core != null && core.holdsHole() ? Math.min(shed, core.getMass() * Beam.MASS_ENERGY) : 0;

		boolean quenched = beam.tick(Beam.effectiveField(totalField, segmentCount), ringDiameter, injecting, demand, supplyLimit);
		float load = demand > 0 ? beam.getRecovered() / demand : 0;
		for (RecoveryCavityBlockEntity cavity : cavities)
			cavity.setLoad(load);
		draining = beam.getSupplied() > 0;
		if (draining)
			core.drainThroughWormhole(beam.getSupplied() / Beam.MASS_ENERGY);
		float nextShed = draining ? beam.getSupplied() / shed : 0;
		boolean shedChanged = Math.abs(nextShed - shedFraction) > 0.1f || (nextShed > 0) != (shedFraction > 0);
		if (shedChanged)
			shedFraction = nextShed;

		if (quenched)
			quench();
		if (quenched || shedChanged || beam.getBand() != bandBefore)
			sync();
	}

	/** Whether a hole in the ring's core is being drained into the beam right now. Server only. */
	public boolean isDraining() {
		return draining;
	}

	/** Light ports on the ring's dipoles. */
	public List<BlockPos> getLightPorts() {
		return ports;
	}

	/** While a hole drains, how much of what the ports can shed is pouring out of them, from 0 to 1. */
	public float getShedFraction() {
		return shedFraction;
	}

	/** The ring records the area inside it for as long as it is closed; a rewind plays out over a few seconds. */
	private void tickRecorder() {
		// Ponder's virtual worlds tick the machine too, but have no journal.
		if (!(level instanceof ServerLevel serverLevel))
			return;
		boolean nowRecording = recorder.hasArea();
		long since = recorder.since(serverLevel);
		boolean nowRewinding = recorder.isRewinding();
		if (nowRewinding && level.getGameTime() % 4 == 0)
			rewindEffects(serverLevel);
		if (rewinding && !nowRewinding && !lastWasJump && recorder.getPlayback() != null)
			lastRewindBlocks = recorder.getPlayback().changedBlocks();
		if (nowRecording == recording && since == recordingSince && nowRewinding == rewinding)
			return;
		recording = nowRecording;
		recordingSince = since;
		rewinding = nowRewinding;
		sync();
	}

	/** Called every tick by a temporal core that found this ring around it. */
	public void linkCore(BlockPos core, boolean holdsHole) {
		corePos = core;
		if (holdsHole != wormhole) {
			wormhole = holdsHole;
			sync();
		}
	}

	@Nullable
	private TemporalChamberBlockEntity linkedCore() {
		if (corePos == null || !level.isLoaded(corePos) || !ringContains(corePos)
			|| !(level.getBlockEntity(corePos) instanceof TemporalChamberBlockEntity core))
			return null;
		return core;
	}

	/**
	 * Called by a temporal discharger. With a black hole held in a core inside the ring, it sends the core's temporal
	 * field back through the wormhole, or on a trip the world around it; otherwise it spends the beam to rewind the
	 * area inside the ring. A trip takes the wormhole. Set to Day Zero, it folds the core's field over to the other world.
	 */
	public void discharge(BlockPos dischargerPos, TemporalDischargerBlock.Mode mode) {
		if (level == null || level.isClientSide)
			return;

		TemporalChamberBlockEntity core = linkedCore();
		lastShortOf = null;
		if (mode == TemporalDischargerBlock.Mode.DAY_ZERO) {
			TemporalChamberBlockEntity.FoldResult result = core == null || !core.holdsHole()
				? new TemporalChamberBlockEntity.FoldResult(TemporalRecorder.Status.NO_WORMHOLE, null)
				: core.foldAcross(this, dischargerPos);
			lastDischarge = result.status();
			lastShortOf = result.shortOf();
			lastWasFold = result.status() == TemporalRecorder.Status.OK;
			if (!lastWasFold)
				level.playSound(null, dischargerPos, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 1f, 0.8f);
			sync();
			return;
		}
		lastWasFold = false;
		boolean travel = mode == TemporalDischargerBlock.Mode.TRAVEL;
		if (travel && (core == null || !core.holdsHole())) {
			lastDischarge = TemporalRecorder.Status.NO_WORMHOLE;
			level.playSound(null, dischargerPos, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 1f, 0.8f);
			sync();
			return;
		}
		if (core != null && core.holdsHole()) {
			TemporalRecorder.Result result = core.jump(travel);
			lastDischarge = result.status();
			if (result.status() == TemporalRecorder.Status.OK) {
				lastRewindTicks = result.rewoundTicks();
				lastWasJump = true;
			} else {
				level.playSound(null, dischargerPos, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 1f, 0.8f);
			}
			sync();
			return;
		}

		long reach = status == RingScan.Status.CLOSED ? Beam.rewindReachTicks(beam.getEnergy()) : 0;
		TemporalRecorder.Result result = reach > 0 && level instanceof ServerLevel serverLevel
			? recorder.rewind(serverLevel, reach)
			: new TemporalRecorder.Result(TemporalRecorder.Status.NO_ENERGY, 0);
		lastDischarge = result.status();

		if (result.status() != TemporalRecorder.Status.OK) {
			level.playSound(null, dischargerPos, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 1f, 0.8f);
			sync();
			return;
		}

		beam.reset();
		lastRewindTicks = result.rewoundTicks();
		lastRewindBlocks = 0;
		lastWasJump = false;
		level.playSound(null, worldPosition, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 2f, 0.5f);
		sync();
	}

	/** Reversed portal sparks across the area while it plays back. */
	private void rewindEffects(ServerLevel serverLevel) {
		RewindPlayback playback = recorder.getPlayback();
		if (playback == null)
			return;
		TemporalArea area = playback.area();
		AABB box = area.bounds();
		for (int i = 0; i < 16; i++) {
			double x = Mth.lerp(level.random.nextDouble(), box.minX, box.maxX);
			double y = Mth.lerp(level.random.nextDouble(), box.minY, box.maxY);
			double z = Mth.lerp(level.random.nextDouble(), box.minZ, box.maxZ);
			if (area.contains(x, y, z))
				serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL, x, y, z, 3, 0.3, 0.3, 0.3, 0.05);
		}
	}

	/**
	 * For Ponder scenes: traces the ring and shows its beam at the given energy, the way a running machine would look,
	 * without simulating it. A Ponder world can't tell which chunks are loaded, so the trace treats all as loaded.
	 */
	public void showcase(float energy) {
		BlockPos front = worldPosition.relative(getBlockState().getValue(ParticleInjectorBlock.FACING));
		RingScan scan = RingScanner.scan(level, front, pos -> true);
		setBeamPath(scan.segments());
		status = scan.status();
		segmentCount = scan.segments().size();
		diameter = scan.diameter();
		cavityCount = scan.cavityCount();
		totalField = scan.totalField();
		phaseSync = scan.phaseSync();
		beam.load(energy, 0);
		injecting = energy > 0;
	}

	/** Returns whether anything shown to players changed. */
	private boolean rescan() {
		BlockPos front = worldPosition.relative(getBlockState().getValue(ParticleInjectorBlock.FACING));
		RingScan scan = RingScanner.scan(level, front);

		boolean pathChanged = false;
		// A half-loaded ring can't be judged, so leave the segments and the beam as they are until it loads.
		if (scan.status() != RingScan.Status.UNLOADED) {
			// Handle a lost ring here, while beamPath still holds the old segments for the quench effects.
			if (scan.status() != RingScan.Status.CLOSED && beam.tick(0, 0, false))
				quench();
			pathChanged = !beamPath.equals(scan.segments());
			setBeamPath(scan.segments());
			if (level instanceof ServerLevel serverLevel) {
				if (scan.status() == RingScan.Status.CLOSED)
					recorder.setRing(serverLevel, scan.segments(), scan.diameter());
				else
					recorder.setArea(serverLevel, null, () -> null);
			}
			if (pathChanged)
				ringInterior = beamPath.isEmpty() ? new LongOpenHashSet() : new LongOpenHashSet(RewindRegion.interiorColumns(beamPath));
		}

		boolean changed = pathChanged
			|| status != scan.status()
			|| segmentCount != scan.segments().size()
			|| diameter != scan.diameter()
			|| cavityCount != scan.cavityCount()
			|| totalField != scan.totalField()
			|| phaseSync != scan.phaseSync()
			|| reversedCavities != scan.reversedCavities()
			|| !Objects.equals(problem, scan.problem());

		status = scan.status();
		segmentCount = scan.segments().size();
		diameter = scan.diameter();
		cavityCount = scan.cavityCount();
		totalField = scan.totalField();
		phaseSync = scan.phaseSync();
		reversedCavities = scan.reversedCavities();
		problem = scan.problem();
		changed |= !ports.equals(scan.ports()) || recoveryCount != scan.recoveryCavities().size();
		recoveryCavities = scan.recoveryCavities();
		recoveryCount = recoveryCavities.size();
		ports = scan.ports();
		return changed;
	}

	private void setBeamPath(List<BlockPos> path) {
		beamPath = path;
		smoothBeamPath = null;
		invalidateRenderBoundingBox();
	}

	/** The beam path as a rounded loop, relative to this injector, for the renderer. Client only. */
	public List<Vec3> getSmoothBeamPath() {
		if (smoothBeamPath == null) {
			List<Vec3> centers = beamPath.stream()
				.map(pos -> Vec3.atCenterOf(pos.subtract(worldPosition)))
				.toList();
			smoothBeamPath = centers.size() < 3 ? centers : BeamGeometry.smoothLoop(centers, 2);
		}
		return smoothBeamPath;
	}

	/** The beam renders along the whole ring, so it must stay visible while any of the ring is on screen. */
	@Override
	protected AABB createRenderBoundingBox() {
		AABB bounds = new AABB(worldPosition);
		for (BlockPos pos : beamPath)
			bounds = bounds.minmax(new AABB(pos));
		return bounds.inflate(1);
	}

	/**
	 * The beam blew out of the ring. Anyone this machine sent to Day Zero is stranded there.
	 * Temporal fractures will open here later; for now it is only noise and sparks.
	 */
	private void quench() {
		if (!(level instanceof ServerLevel serverLevel))
			return;
		TemporalTravel.strandTravellers(serverLevel.getServer(), level.dimension(), worldPosition);
		serverLevel.playSound(null, worldPosition, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 2f, 0.6f);
		for (int i = 0; i < beamPath.size(); i += 3) {
			Vec3 at = Vec3.atCenterOf(beamPath.get(i)).add(0, 0.7, 0);
			serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 6, 0.3, 0.3, 0.3, 0.3);
			serverLevel.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 1, 0.2, 0.2, 0.2, 0.02);
		}
	}

	private void sync() {
		syncedEnergy = beam.getEnergy();
		syncedInjecting = injecting;
		sendData();
		setChanged();
	}

	/** Moves the beam's bright head around the ring; faster beams lap it faster. The renderer draws it. */
	private void advanceBeamHead() {
		int size = beamPath.size();
		if (beam.getEnergy() <= 0 || size < 2) {
			beamSpeed = 0;
			return;
		}
		beamSpeed = Mth.clamp(beam.getEnergy() / 400f, 0.2f, 8f);
		beamHead = (beamHead + beamSpeed) % size;

		// An unstable beam throws sparks out of the pipe windows.
		if (beam.getBand() == Beam.Band.UNSTABLE && level.random.nextInt(3) == 0) {
			Vec3 at = Vec3.atCenterOf(beamPath.get(level.random.nextInt(size)));
			level.addParticle(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z,
				level.random.nextGaussian() * 0.1, 0.1, level.random.nextGaussian() * 0.1);
		}
	}

	@Override
	public void destroy() {
		super.destroy();
		if (level instanceof ServerLevel serverLevel) {
			recorder.stop(serverLevel);
			TemporalTravel.strandTravellers(serverLevel.getServer(), level.dimension(), worldPosition);
		}
	}

	/** Called where a fold took the ring from: it lives on in the other world, so this one just stops recording. */
	public void departedThroughFold() {
		if (level instanceof ServerLevel serverLevel)
			recorder.stop(serverLevel);
	}

	@Override
	protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
		super.write(tag, registries, clientPacket);
		tag.putString("Status", status.name());
		tag.putInt("Segments", segmentCount);
		tag.putInt("Diameter", diameter);
		tag.putInt("Cavities", cavityCount);
		tag.putFloat("Field", totalField);
		tag.putFloat("PhaseSync", phaseSync);
		tag.putInt("ReversedCavities", reversedCavities);
		if (problem != null)
			tag.putLong("Problem", problem.asLong());
		tag.putFloat("Energy", beam.getEnergy());
		tag.putInt("Instability", beam.getInstability());
		tag.putBoolean("Injecting", injecting);
		tag.putBoolean("Recording", recording);
		tag.putLong("RecordingSince", recordingSince);
		tag.putBoolean("Rewinding", rewinding);
		if (lastDischarge != null)
			tag.putString("LastDischarge", lastDischarge.name());
		tag.putLong("LastRewindTicks", lastRewindTicks);
		tag.putInt("LastRewindBlocks", lastRewindBlocks);
		tag.putBoolean("LastWasJump", lastWasJump);
		tag.putBoolean("LastWasFold", lastWasFold);
		if (lastShortOf != null)
			tag.putLong("ShortOf", lastShortOf.asLong());
		tag.putBoolean("Wormhole", wormhole);
		tag.putInt("RecoveryCavities", recoveryCount);
		tag.putLongArray("LightPorts", toLongs(ports));
		tag.putFloat("Shed", shedFraction);
		if (clientPacket)
			tag.putLongArray("BeamPath", toLongs(beamPath));
	}

	@Override
	protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
		super.read(tag, registries, clientPacket);
		status = parseStatus(tag.getString("Status"));
		segmentCount = tag.getInt("Segments");
		diameter = tag.getInt("Diameter");
		cavityCount = tag.getInt("Cavities");
		totalField = tag.getFloat("Field");
		phaseSync = tag.getFloat("PhaseSync");
		reversedCavities = tag.getInt("ReversedCavities");
		problem = tag.contains("Problem") ? BlockPos.of(tag.getLong("Problem")) : null;
		beam.load(tag.getFloat("Energy"), tag.getInt("Instability"));
		injecting = tag.getBoolean("Injecting");
		recording = tag.getBoolean("Recording");
		recordingSince = tag.contains("RecordingSince") ? tag.getLong("RecordingSince") : -1;
		rewinding = tag.getBoolean("Rewinding");
		lastDischarge = tag.contains("LastDischarge") ? parseDischarge(tag.getString("LastDischarge")) : null;
		lastRewindTicks = tag.getLong("LastRewindTicks");
		lastRewindBlocks = tag.getInt("LastRewindBlocks");
		lastWasJump = tag.getBoolean("LastWasJump");
		lastWasFold = tag.getBoolean("LastWasFold");
		lastShortOf = tag.contains("ShortOf") ? BlockPos.of(tag.getLong("ShortOf")) : null;
		wormhole = tag.getBoolean("Wormhole");
		recoveryCount = tag.getInt("RecoveryCavities");
		ports = fromLongs(tag.getLongArray("LightPorts"));
		shedFraction = tag.getFloat("Shed");
		if (clientPacket)
			setBeamPath(fromLongs(tag.getLongArray("BeamPath")));
	}

	private static long[] toLongs(List<BlockPos> positions) {
		return positions.stream().mapToLong(BlockPos::asLong).toArray();
	}

	private static List<BlockPos> fromLongs(long[] longs) {
		return Arrays.stream(longs).mapToObj(BlockPos::of).toList();
	}

	private static RingScan.Status parseStatus(String name) {
		try {
			return RingScan.Status.valueOf(name);
		} catch (IllegalArgumentException e) {
			return RingScan.Status.NO_RING;
		}
	}

	@Nullable
	private static TemporalRecorder.Status parseDischarge(String name) {
		try {
			return TemporalRecorder.Status.valueOf(name);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	/** Whether the ring is closed and how many segments it has, or where it breaks and why. */
	public LangBuilder statusLine() {
		Object detail = switch (status) {
			case OPEN, BRANCHED, NOT_FLAT, UNBENT, UNFOCUSED -> problem == null ? "?" : problem.toShortString();
			case TOO_SMALL -> RingScanner.MIN_SEGMENTS;
			case TOO_LARGE -> RingScanner.MAX_SEGMENTS;
			case CLOSED -> segmentCount;
			default -> "";
		};
		return TBLang.translate(status.langKey(), detail);
	}

	public RingScan.Status getRingStatus() {
		return status;
	}

	/** The energy the beam settles at in this ring, where what the cavities give matches what it radiates. */
	public float getMaxBeamEnergy() {
		return status == RingScan.Status.CLOSED ? Beam.equilibrium(Beam.effectiveField(totalField, segmentCount), diameter) : 0;
	}

	/** Game time the area inside the ring started being recorded, or -1 if it isn't. */
	public long getRecordingSince() {
		return recording ? recordingSince : -1;
	}

	public float getBeamEnergy() {
		return beam.getEnergy();
	}

	public Beam.Band getBeamBand() {
		return beam.getBand();
	}

	public List<BlockPos> getBeamPath() {
		return beamPath;
	}

	/** Where the beam's head is along the path, in segments, smoothed between ticks. Client only. */
	public float getBeamHead(float partialTicks) {
		return beamPath.isEmpty() ? 0 : (beamHead + beamSpeed * partialTicks) % beamPath.size();
	}

	public float getRingField() {
		return totalField;
	}

	/** Whether the position is inside this injector's closed ring, within the height a rewind would cover. Server only. */
	public boolean ringContains(BlockPos pos) {
		if (status != RingScan.Status.CLOSED || beamPath.isEmpty())
			return false;
		if (Math.abs(pos.getY() - beamPath.get(0).getY()) > RewindRegion.MAX_HALF_HEIGHT)
			return false;
		return ringInterior.contains(BlockPos.asLong(pos.getX(), 0, pos.getZ()));
	}

	@Nullable
	public TemporalRecorder.Status getLastDischarge() {
		return lastDischarge;
	}

	@Override
	public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
		TBLang.translate("gui.goggles.ring")
			.forGoggles(tooltip);

		statusLine()
			.style(status == RingScan.Status.CLOSED ? ChatFormatting.GREEN : ChatFormatting.GOLD)
			.forGoggles(tooltip, 1);

		if (status != RingScan.Status.CLOSED)
			return true;

		float usableField = Beam.effectiveField(totalField, segmentCount);
		TBLang.translate("gui.goggles.ring.diameter", diameter)
			.style(ChatFormatting.GRAY)
			.forGoggles(tooltip, 1);
		TBLang.translate("gui.goggles.ring.cavities", cavityCount)
			.style(ChatFormatting.GRAY)
			.forGoggles(tooltip, 1);
		if (cavityCount > 1)
			TBLang.translate("gui.goggles.ring.phase_sync", Math.round(phaseSync * 100))
				.style(phaseSync >= 1 ? ChatFormatting.GRAY : ChatFormatting.GOLD)
				.forGoggles(tooltip, 1);
		if (reversedCavities > 0)
			TBLang.translate("gui.goggles.ring.reversed", reversedCavities)
				.style(ChatFormatting.GOLD)
				.forGoggles(tooltip, 1);
		(usableField < totalField
			? TBLang.translate("gui.goggles.ring.field_capped", Math.round(totalField), Math.round(usableField))
			: TBLang.translate("gui.goggles.ring.field", Math.round(totalField)))
			.style(totalField > 0 ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.DARK_GRAY)
			.forGoggles(tooltip, 1);

		addBeamTooltip(tooltip, usableField);
		addRecoveryTooltip(tooltip);
		addRewindTooltip(tooltip);
		return true;
	}

	private void addRewindTooltip(List<Component> tooltip) {
		TBLang.translate("gui.goggles.rewind")
			.forGoggles(tooltip);

		if (rewinding)
			TBLang.translate("gui.goggles.rewind.playing")
				.style(ChatFormatting.LIGHT_PURPLE)
				.forGoggles(tooltip, 1);
		if (!recording) {
			TBLang.translate("gui.goggles.rewind.paused")
				.style(ChatFormatting.DARK_GRAY)
				.forGoggles(tooltip, 1);
		} else {
			long recorded = recordingSince < 0 ? 0 : Math.min(level.getGameTime() - recordingSince, TimeJournal.historyTicks());
			TBLang.translate("gui.goggles.rewind.history", TBLang.formatTicks(recorded))
				.style(ChatFormatting.GRAY)
				.forGoggles(tooltip, 1);
		}

		long reach = Beam.rewindReachTicks(beam.getEnergy());
		if (wormhole)
			TBLang.translate("gui.goggles.rewind.wormhole")
				.style(ChatFormatting.LIGHT_PURPLE)
				.forGoggles(tooltip, 1);
		else if (reach > 0)
			TBLang.translate("gui.goggles.rewind.reach", TBLang.formatTicks(reach))
				.style(ChatFormatting.GREEN)
				.forGoggles(tooltip, 1);

		if (lastDischarge == TemporalRecorder.Status.OK && lastWasFold)
			TBLang.translate("gui.goggles.rewind.last_fold")
				.style(ChatFormatting.GRAY)
				.forGoggles(tooltip, 1);
		else if (lastDischarge == TemporalRecorder.Status.OK && lastWasJump)
			TBLang.translate("gui.goggles.rewind.last_jump", TBLang.formatTicks(lastRewindTicks))
				.style(ChatFormatting.GRAY)
				.forGoggles(tooltip, 1);
		else if (lastDischarge == TemporalRecorder.Status.OK)
			TBLang.translate("gui.goggles.rewind.last", TBLang.formatTicks(lastRewindTicks), lastRewindBlocks)
				.style(ChatFormatting.GRAY)
				.forGoggles(tooltip, 1);
		else if (lastDischarge != null)
			TBLang.translate(lastDischarge.langKey(), lastShortOf == null ? "" : lastShortOf.toShortString())
				.style(ChatFormatting.GOLD)
				.forGoggles(tooltip, 1);
	}

	private void addRecoveryTooltip(List<Component> tooltip) {
		if (recoveryCount == 0 && ports.isEmpty())
			return;
		TBLang.translate("gui.goggles.recovery.ring", recoveryCount, ports.size(),
				String.format("%.2f", Beam.shedLimit(ports.size()) / Beam.MASS_ENERGY * 1200))
			.style(ChatFormatting.GRAY)
			.forGoggles(tooltip, 1);
		if (shedFraction > 0)
			TBLang.translate("gui.goggles.recovery.draining", Math.round(shedFraction * 100))
				.style(ChatFormatting.AQUA)
				.forGoggles(tooltip, 1);
	}

	private void addBeamTooltip(List<Component> tooltip, float usableField) {
		TBLang.translate("gui.goggles.beam")
			.forGoggles(tooltip);

		float maxEnergy = Beam.equilibrium(usableField, diameter);
		TBLang.translate("gui.goggles.beam.energy", Math.round(beam.getEnergy()), Math.round(maxEnergy))
			.style(ChatFormatting.AQUA)
			.forGoggles(tooltip, 1);

		Beam.Band band = beam.getBand();
		ChatFormatting bandColor = switch (band) {
			case NONE -> ChatFormatting.DARK_GRAY;
			case REWIND -> ChatFormatting.GREEN;
			case UNSTABLE -> ChatFormatting.RED;
			case DAY_ZERO -> ChatFormatting.LIGHT_PURPLE;
		};
		TBLang.translate(band.langKey())
			.style(bandColor)
			.forGoggles(tooltip, 1);

		if (band == Beam.Band.UNSTABLE)
			TBLang.translate("gui.goggles.beam.stability", Math.round(beam.getStability() * 100))
				.style(ChatFormatting.RED)
				.forGoggles(tooltip, 1);
		if (band == Beam.Band.DAY_ZERO)
			TBLang.translate("gui.goggles.beam.trip_window", TBLang.formatTicks(Beam.dayZeroWindowTicks(beam.getEnergy())))
				.style(ChatFormatting.LIGHT_PURPLE)
				.forGoggles(tooltip, 1);
		if (maxEnergy >= Beam.UNSTABLE && !Beam.canCrossUnstableZone(usableField, diameter))
			TBLang.translate("gui.goggles.beam.cannot_cross")
				.style(ChatFormatting.GOLD)
				.forGoggles(tooltip, 1);
		addNextLevelHint(tooltip, usableField, maxEnergy);
		if (!injecting)
			TBLang.translate("gui.goggles.beam.idle")
				.style(ChatFormatting.DARK_GRAY)
				.forGoggles(tooltip, 1);
	}

	/** Tells the player what the ring is missing for the next level it can't reach yet, or that it never will. */
	private void addNextLevelHint(List<Component> tooltip, float usableField, float maxEnergy) {
		float ringLimit = Beam.maxField(segmentCount);
		String level;
		float needed;
		if (maxEnergy < Beam.REWIND) {
			level = "rewind";
			needed = Beam.fieldForEquilibrium(Beam.REWIND, diameter);
		} else if (!Beam.canCrossUnstableZone(usableField, diameter)) {
			level = "day_zero";
			needed = Beam.fieldToCrossUnstableZone(diameter);
		} else {
			return;
		}

		(needed <= ringLimit
			? TBLang.translate("gui.goggles.beam.next." + level, (int) Math.ceil(needed), Math.round(usableField))
			: TBLang.translate("gui.goggles.beam.next." + level + "_too_small"))
			.style(ChatFormatting.GOLD)
			.forGoggles(tooltip, 1);
	}
}
