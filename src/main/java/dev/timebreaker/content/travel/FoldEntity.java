package dev.timebreaker.content.travel;

import dev.timebreaker.TBEntityTypes;
import dev.timebreaker.content.core.BlackHole;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * What a {@link FoldTransfer} looks like, where the core that made it no longer is.
 * <ul>
 *   <li>Where the ball leaves, its horizon holds over it while it crosses, then falls in on itself to a point: the
 *       ball going down the wormhole's throat. A flash and a shockwave, and the crater is left.</li>
 *   <li>Where it arrives, the inverse: a point of light opens out to the ball's size and fades, and there it is.</li>
 * </ul>
 */
public class FoldEntity extends Entity {
	public static final int COLLAPSE_TICKS = 30;
	public static final int FLASH_TICKS = 25;
	public static final int UNFOLD_TICKS = 40;
	/** A fold that never hears the ball has crossed gives up after this long. */
	private static final int GIVE_UP_TICKS = 20 * 60;

	private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(FoldEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Boolean> UNFOLDING = SynchedEntityData.defineId(FoldEntity.class, EntityDataSerializers.BOOLEAN);
	// The tick the horizon starts falling in, or -1 while it holds.
	private static final EntityDataAccessor<Integer> COLLAPSE_AT = SynchedEntityData.defineId(FoldEntity.class, EntityDataSerializers.INT);

	public FoldEntity(EntityType<?> type, Level level) {
		super(type, level);
		noPhysics = true;
		setNoGravity(true);
	}

	/** The horizon over a ball about to leave, holding until the ball has crossed. */
	static FoldEntity collapse(ServerLevel level, Vec3 center, float radius) {
		return spawn(level, center, radius, false);
	}

	/** The light the ball arrives in. */
	static FoldEntity unfold(ServerLevel level, Vec3 center, float radius) {
		FoldEntity fold = spawn(level, center, radius, true);
		level.playSound(null, center.x, center.y, center.z, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 4f, 0.6f);
		level.playSound(null, center.x, center.y, center.z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 4f, 0.5f);
		return fold;
	}

	private static FoldEntity spawn(ServerLevel level, Vec3 center, float radius, boolean unfolding) {
		FoldEntity fold = TBEntityTypes.FOLD.create(level);
		fold.moveTo(center.x, center.y, center.z);
		fold.entityData.set(RADIUS, radius);
		fold.entityData.set(UNFOLDING, unfolding);
		level.addFreshEntity(fold);
		return fold;
	}

	/** The ball has crossed: the horizon falls in. */
	void collapseNow() {
		entityData.set(COLLAPSE_AT, tickCount);
		level().playSound(null, getX(), getY(), getZ(), SoundEvents.PORTAL_TRAVEL, SoundSource.BLOCKS, 3f, 0.5f);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(RADIUS, 1f);
		builder.define(UNFOLDING, false);
		builder.define(COLLAPSE_AT, -1);
	}

	@Override
	public void tick() {
		super.tick();
		if (level().isClientSide)
			return;
		if (isUnfolding()) {
			if (tickCount > UNFOLD_TICKS)
				discard();
			return;
		}
		int collapseAt = entityData.get(COLLAPSE_AT);
		if (collapseAt < 0) {
			if (tickCount > GIVE_UP_TICKS)
				discard();
			return;
		}
		if (tickCount == collapseAt + COLLAPSE_TICKS && level() instanceof ServerLevel level) {
			level.playSound(null, getX(), getY(), getZ(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.BLOCKS, 6f, 0.5f);
			level.playSound(null, getX(), getY(), getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 6f, 0.6f);
			level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, getX(), getY(), getZ(), 3, 1, 1, 1, 0);
			level.sendParticles(ParticleTypes.END_ROD, getX(), getY(), getZ(), 200, getRadius() * 0.3, getRadius() * 0.3, getRadius() * 0.3, 0.6);
		}
		if (tickCount > collapseAt + COLLAPSE_TICKS + FLASH_TICKS)
			discard();
	}

	public float getRadius() {
		return entityData.get(RADIUS);
	}

	public boolean isUnfolding() {
		return entityData.get(UNFOLDING);
	}

	/** How far the horizon has fallen in, from 0 while it holds to 1 when it's a point. */
	public float collapse(float partialTicks) {
		int collapseAt = entityData.get(COLLAPSE_AT);
		if (collapseAt < 0)
			return 0;
		return Mth.clamp((tickCount + partialTicks - collapseAt) / COLLAPSE_TICKS, 0, 1);
	}

	/** Radius to draw the horizon at, the way the core draws it: its shadow covers the ball until it falls in. */
	public float horizonRadius(float partialTicks) {
		float left = 1 - collapse(partialTicks);
		return getRadius() / BlackHole.SHADOW_FACTOR * left * left;
	}

	/** How far through the flash after the collapse it is, from 0 to 1, or -1 before or after it. */
	public float flash(float partialTicks) {
		int collapseAt = entityData.get(COLLAPSE_AT);
		if (isUnfolding() || collapseAt < 0)
			return -1;
		float since = tickCount + partialTicks - collapseAt - COLLAPSE_TICKS;
		return since < 0 || since > FLASH_TICKS ? -1 : since / FLASH_TICKS;
	}

	/** How far the arriving light has opened out, from 0 to 1. */
	public float unfold(float partialTicks) {
		return isUnfolding() ? Mth.clamp((tickCount + partialTicks) / UNFOLD_TICKS, 0, 1) : 0;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		double reach = Math.max(64, getRadius() * 6);
		return distance < reach * reach;
	}

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {}
}
