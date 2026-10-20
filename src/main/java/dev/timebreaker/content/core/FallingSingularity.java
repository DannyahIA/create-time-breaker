package dev.timebreaker.content.core;

import dev.timebreaker.TBEntityTypes;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A black hole that broke out of its containment. Nothing holds it up any more, so it falls, swallowing every
 * block in its way, pulling in whatever is near and hurting whatever gets too close. It keeps falling until it hits
 * something it can't swallow, like bedrock, or leaves the world, and goes out in a Hawking flash.
 */
public class FallingSingularity extends Entity {
	private static final EntityDataAccessor<Float> MASS = SynchedEntityData.defineId(FallingSingularity.class, EntityDataSerializers.FLOAT);
	private static final double GRAVITY = 0.04;
	private static final double TERMINAL_SPEED = 0.6;
	/** Pull per tick at one block from a unit of mass, Newtonian: falls off with the square of the distance. */
	private static final double PULL = 0.3;
	private static final float MASS_PER_BLOCK = 0.001f;

	private double fallSpeed;

	public FallingSingularity(EntityType<?> type, Level level) {
		super(type, level);
		noPhysics = true;
	}

	public static void spawn(ServerLevel level, Vec3 at, float mass) {
		FallingSingularity singularity = TBEntityTypes.FALLING_SINGULARITY.get().create(level);
		if (singularity == null)
			return;
		singularity.setMass(mass);
		singularity.moveTo(at.x, at.y, at.z);
		level.addFreshEntity(singularity);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(MASS, 0f);
	}

	public float getMass() {
		return entityData.get(MASS);
	}

	public void setMass(float mass) {
		entityData.set(MASS, mass);
	}

	@Override
	public void tick() {
		super.tick();
		if (level().isClientSide) {
			Vec3 offset = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize().scale(2);
			level().addParticle(ParticleTypes.PORTAL, getX(), getY(), getZ(), offset.x, offset.y, offset.z);
			return;
		}

		float mass = getMass() - BlackHole.evaporationRate(getMass());
		if (mass < BlackHole.MIN_MASS) {
			vanish();
			return;
		}

		fallSpeed = Math.min(TERMINAL_SPEED, fallSpeed + GRAVITY);
		setPos(getX(), getY() - fallSpeed, getZ());
		if (getY() < level().getMinBuildHeight()) {
			discard();
			return;
		}

		float radius = BlackHole.schwarzschildRadius(mass) * BlackHole.SHADOW_FACTOR + 0.5f;
		Float swallowed = swallowBlocks(radius);
		if (swallowed == null) {
			vanish();
			return;
		}
		mass += swallowed;
		pull(mass, radius);
		setMass(mass);
	}

	/** Swallows every block within the radius. Returns the mass gained, or null if it landed on something unbreakable. */
	private Float swallowBlocks(float radius) {
		Level level = level();
		BlockPos center = blockPosition();
		int reach = Mth.ceil(radius);
		float gained = 0;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-reach, -reach, -reach), center.offset(reach, reach, reach))) {
			if (Vec3.atCenterOf(pos).distanceToSqr(position()) > radius * radius)
				continue;
			BlockState state = level.getBlockState(pos);
			if (state.isAir())
				continue;
			if (state.getDestroySpeed(level, pos) < 0) {
				if (pos.getX() == center.getX() && pos.getZ() == center.getZ() && pos.getY() < getY())
					return null;
				continue;
			}
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
			gained += MASS_PER_BLOCK;
		}
		return gained;
	}

	private void pull(float mass, float swallowRadius) {
		double range = 4 + 6 * mass;
		for (Entity entity : level().getEntities(this, new AABB(position(), position()).inflate(range))) {
			if (entity instanceof Player player && (player.isCreative() || player.isSpectator()))
				continue;
			Vec3 toward = position().subtract(entity.position());
			double distance = toward.length();
			if (distance > range || distance < 1e-3)
				continue;
			double strength = Math.min(0.15, PULL * mass / (distance * distance));
			entity.setDeltaMovement(entity.getDeltaMovement().add(toward.scale(strength / distance)));
			entity.hurtMarked = true;
			if (distance > swallowRadius)
				continue;
			if (entity instanceof LivingEntity living)
				living.hurt(level().damageSources().magic(), 3);
			else
				entity.discard();
		}
	}

	private void vanish() {
		if (level() instanceof ServerLevel level) {
			level.sendParticles(ParticleTypes.FLASH, getX(), getY(), getZ(), 1, 0, 0, 0, 0);
			level.sendParticles(ParticleTypes.END_ROD, getX(), getY(), getZ(), 40, 0.3, 0.3, 0.3, 0.3);
			level.playSound(null, blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 2f, 1.4f);
		}
		discard();
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		setMass(tag.getFloat("Mass"));
		fallSpeed = tag.getDouble("FallSpeed");
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		tag.putFloat("Mass", getMass());
		tag.putDouble("FallSpeed", fallSpeed);
	}

	@Override
	public boolean isPickable() {
		return false;
	}
}
