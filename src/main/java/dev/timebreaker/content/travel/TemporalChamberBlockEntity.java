package dev.timebreaker.content.travel;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;

import dev.timebreaker.TBLang;
import dev.timebreaker.content.ring.Beam;
import dev.timebreaker.content.ring.ParticleInjectorBlockEntity;
import dev.timebreaker.content.ring.RingLocator;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The core at the heart of a ring. While the ring's beam runs it gathers particles into the chamber
 * and charges up; as it charges, two hoops form around it and spin faster. Only a fully charged core
 * can send someone to Day Zero, and the trip spends the charge.
 */
public class TemporalChamberBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
	/** Ticks a beam at Day Zero energy needs to charge an empty core. Weaker beams take longer. */
	public static final int CHARGE_TICKS = 20 * 30;
	/** Ticks an unfed core takes to drain completely. */
	public static final int DRAIN_TICKS = 20 * 10;
	private static final int RING_SEARCH_INTERVAL = 40;

	private float charge;
	private boolean charging;
	private boolean inRing;
	private Beam.Band band = Beam.Band.NONE;
	private float syncedCharge;

	// Server only: the injector of the ring around this core, found every couple of seconds.
	@Nullable
	private BlockPos injectorPos;
	private int searchCooldown;

	// Client only: spin of the hoops, in degrees.
	private float spin;
	private float previousSpin;

	public TemporalChamberBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);
	}

	@Override
	public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

	/** The core's charge after one tick next to a beam with the given energy. */
	public static float nextCharge(float charge, float beamEnergy) {
		if (beamEnergy >= Beam.REWIND)
			return Math.min(1, charge + beamEnergy / (Beam.DAY_ZERO * CHARGE_TICKS));
		float drained = charge - 1f / DRAIN_TICKS;
		// Float steps don't land exactly on zero, so snap the last crumbs away.
		return drained < 1e-4f ? 0 : drained;
	}

	@Override
	public void tick() {
		super.tick();
		if (level == null)
			return;
		if (level.isClientSide) {
			tickVisuals();
			return;
		}

		ParticleInjectorBlockEntity injector = findInjector();
		float energy = injector == null ? 0 : injector.getBeamEnergy();
		float next = nextCharge(charge, energy);
		Beam.Band nextBand = injector == null ? Beam.Band.NONE : injector.getBeamBand();
		boolean nextCharging = next > charge;
		boolean nextInRing = injector != null;

		boolean changed = Math.abs(next - syncedCharge) >= 0.02f || (next == 1) != (syncedCharge == 1)
			|| nextCharging != charging || nextBand != band || nextInRing != inRing;
		charge = next;
		charging = nextCharging;
		band = nextBand;
		inRing = nextInRing;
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

	private void tickVisuals() {
		previousSpin = spin;
		spin = (spin + 2 + 18 * charge) % 360;
		if (!charging)
			return;

		// Portal particles start at position + velocity and drift back, so these stream into the core.
		RandomSource random = level.random;
		Vec3 center = Vec3.atCenterOf(worldPosition);
		for (int i = 0; i < 2; i++) {
			Vec3 offset = new Vec3(random.nextGaussian(), random.nextGaussian() * 0.5, random.nextGaussian())
				.normalize()
				.scale(3 + random.nextFloat() * 3);
			level.addParticle(ParticleTypes.PORTAL, center.x, center.y, center.z, offset.x, offset.y, offset.z);
		}
	}

	public boolean isCharged() {
		return charge >= 1;
	}

	public void spendCharge() {
		charge = 0;
		sync();
	}

	public float getCharge() {
		return charge;
	}

	public boolean isInRing() {
		return inRing;
	}

	public Beam.Band getBand() {
		return band;
	}

	/** Spin of the hoops in degrees, smoothed between ticks. Client only. */
	public float getSpin(float partialTicks) {
		float delta = spin - previousSpin;
		if (delta < 0)
			delta += 360;
		return previousSpin + delta * partialTicks;
	}

	private void sync() {
		syncedCharge = charge;
		sendData();
		setChanged();
	}

	@Override
	protected AABB createRenderBoundingBox() {
		return new AABB(worldPosition).inflate(2);
	}

	@Override
	protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
		super.write(tag, registries, clientPacket);
		tag.putFloat("Charge", charge);
		tag.putBoolean("Charging", charging);
		tag.putBoolean("InRing", inRing);
		tag.putString("Band", band.name());
	}

	@Override
	protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
		super.read(tag, registries, clientPacket);
		charge = Mth.clamp(tag.getFloat("Charge"), 0, 1);
		charging = tag.getBoolean("Charging");
		inRing = tag.getBoolean("InRing");
		try {
			band = Beam.Band.valueOf(tag.getString("Band"));
		} catch (IllegalArgumentException e) {
			band = Beam.Band.NONE;
		}
	}

	@Override
	public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
		TBLang.translate("gui.goggles.core")
			.forGoggles(tooltip);

		if (!inRing) {
			TBLang.translate("gui.goggles.core.no_ring")
				.style(ChatFormatting.GOLD)
				.forGoggles(tooltip, 1);
			return true;
		}

		TBLang.translate(charging ? "gui.goggles.core.charging" : "gui.goggles.core.charge", Math.round(charge * 100))
			.style(ChatFormatting.LIGHT_PURPLE)
			.forGoggles(tooltip, 1);
		if (isCharged())
			TBLang.translate(band == Beam.Band.DAY_ZERO ? "gui.goggles.core.ready" : "gui.goggles.core.needs_day_zero")
				.style(band == Beam.Band.DAY_ZERO ? ChatFormatting.GREEN : ChatFormatting.GRAY)
				.forGoggles(tooltip, 1);
		else if (!charging)
			TBLang.translate("gui.goggles.core.idle")
				.style(ChatFormatting.DARK_GRAY)
				.forGoggles(tooltip, 1);
		return true;
	}
}
