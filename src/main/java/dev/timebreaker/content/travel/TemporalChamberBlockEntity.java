package dev.timebreaker.content.travel;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;

import dev.timebreaker.TBLang;
import dev.timebreaker.content.core.BlackHole;
import dev.timebreaker.content.core.Containment;
import dev.timebreaker.content.core.FallingSingularity;
import dev.timebreaker.content.ring.Beam;
import dev.timebreaker.content.ring.ParticleInjectorBlockEntity;
import dev.timebreaker.content.ring.RingLocator;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The core at the heart of a ring. With the ring's beam at level 1 or above and working containment around it,
 * collisions in the core light a micro black hole that the beam then feeds (see {@link BlackHole}). The hole is
 * what sends travellers to Day Zero: a trip takes {@link #TRIP_MASS} out of it.
 */
public class TemporalChamberBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
	/** Mass a trip to Day Zero takes out of the hole. One pair of emitters at 256 RPM holds exactly this much. */
	public static final float TRIP_MASS = 1;
	private static final int CONTAINMENT_SCAN_INTERVAL = 10;
	private static final int RING_SEARCH_INTERVAL = 40;

	private final BlackHole hole = new BlackHole();
	private Containment containment = Containment.NONE;
	private boolean feeding;
	private boolean inRing;
	private Beam.Band band = Beam.Band.NONE;
	private float syncedMass;
	private float syncedCapacity;

	// Server only.
	@Nullable
	private BlockPos injectorPos;
	private int searchCooldown;
	private int scanCooldown;

	// Client only: spin of the containment hoops and the disc, in degrees.
	private float spin;
	private float previousSpin;

	public TemporalChamberBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);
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

		ParticleInjectorBlockEntity injector = findInjector();
		float energy = injector == null ? 0 : injector.getBeamEnergy();
		boolean wasOverloaded = hole.isOverloaded();
		switch (hole.tick(energy, containment.capacity())) {
			case IGNITED -> effects(SoundEvents.BEACON_ACTIVATE, 0.6f);
			case EVAPORATED -> hawkingFlash();
			case BREACH -> breach();
			default -> {}
		}

		Beam.Band nextBand = injector == null ? Beam.Band.NONE : injector.getBeamBand();
		boolean nextFeeding = hole.getMass() > 0 && BlackHole.feedRate(energy) > 0;
		boolean changed = Math.abs(hole.getMass() - syncedMass) >= 0.01f
			|| containment.capacity() != syncedCapacity
			|| hole.isOverloaded() != wasOverloaded
			|| nextFeeding != feeding || nextBand != band || (injector != null) != inRing;
		feeding = nextFeeding;
		band = nextBand;
		inRing = injector != null;
		if (changed)
			sync();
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

	/** The containment couldn't hold the hole: it leaves the core and falls. */
	private void breach() {
		float mass = hole.getMass();
		hole.release();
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
		// Breaking the core frees whatever it was holding.
		if (level instanceof ServerLevel && hole.getMass() > 0)
			breach();
	}

	private void tickVisuals() {
		previousSpin = spin;
		spin = (spin + 2 + 6 * Math.min(3, hole.getMass())) % 360;
		if (!feeding)
			return;

		// Portal particles start at position + velocity and drift back, so these stream into the hole.
		RandomSource random = level.random;
		Vec3 center = Vec3.atCenterOf(worldPosition);
		for (int i = 0; i < 2; i++) {
			Vec3 offset = new Vec3(random.nextGaussian(), random.nextGaussian() * 0.5, random.nextGaussian())
				.normalize()
				.scale(3 + random.nextFloat() * 3);
			level.addParticle(ParticleTypes.PORTAL, center.x, center.y, center.z, offset.x, offset.y, offset.z);
		}
	}

	public boolean canSendTraveller() {
		return hole.getMass() >= TRIP_MASS;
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
		return containment.capacity();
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
		syncedCapacity = containment.capacity();
		sendData();
		setChanged();
	}

	@Override
	protected AABB createRenderBoundingBox() {
		return new AABB(worldPosition).inflate(5);
	}

	@Override
	protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
		super.write(tag, registries, clientPacket);
		tag.putFloat("Mass", hole.getMass());
		tag.putInt("Overload", hole.getOverload());
		tag.putBoolean("Feeding", feeding);
		tag.putBoolean("InRing", inRing);
		tag.putString("Band", band.name());
		CompoundTag strengths = new CompoundTag();
		for (Direction side : Direction.values())
			strengths.putFloat(side.getName(), containment.strength(side));
		tag.put("Containment", strengths);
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
		CompoundTag strengths = tag.getCompound("Containment");
		Map<Direction, Float> loaded = new EnumMap<>(Direction.class);
		for (Direction side : Direction.values())
			if (strengths.getFloat(side.getName()) > 0)
				loaded.put(side, strengths.getFloat(side.getName()));
		containment = new Containment(loaded);
	}

	@Override
	public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
		TBLang.translate("gui.goggles.core")
			.forGoggles(tooltip);
		addContainmentTooltip(tooltip);
		addHoleTooltip(tooltip);
		return true;
	}

	private void addContainmentTooltip(List<Component> tooltip) {
		float capacity = containment.capacity();
		if (capacity <= 0) {
			TBLang.translate("gui.goggles.core.no_containment")
				.style(ChatFormatting.GOLD)
				.forGoggles(tooltip, 1);
			return;
		}
		TBLang.translate("gui.goggles.core.containment", format(capacity))
			.style(ChatFormatting.AQUA)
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
		TBLang.translate("gui.goggles.core.hole", format(mass), format(containment.capacity()))
			.style(ChatFormatting.LIGHT_PURPLE)
			.forGoggles(tooltip, 1);
		TBLang.translate("gui.goggles.core.radius", format(radius), format(radius * BlackHole.SHADOW_FACTOR))
			.style(ChatFormatting.GRAY)
			.forGoggles(tooltip, 1);

		if (hole.isOverloaded())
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

	private static String format(float value) {
		return String.format("%.2f", value);
	}
}
