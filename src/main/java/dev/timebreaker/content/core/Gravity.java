package dev.timebreaker.content.core;

import java.util.function.Predicate;

import dev.timebreaker.TBDamageTypes;
import dev.timebreaker.TBEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * What a black hole does to the things around it. The pull is Newton's a = GM/r², which with r_s = 2GM/c² becomes
 * a = (c²/2) r_s / r²; {@link #PULL} stands in for c²/2 at game scale. Anything that gets within twice the
 * Schwarzschild radius, the marginally bound orbit, can no longer swing past and falls in: creatures are torn apart
 * by the tides and players get a few seconds of {@link SpaghettificationEffect} first.
 *
 * <p>Players move themselves on their own client, so the pull on a player is applied there; the server pulls
 * everything else and decides who is captured.
 */
public final class Gravity {
	/** Pull in blocks/tick² at one block from a hole with one block of Schwarzschild radius. */
	public static final double PULL = 1;
	public static final double MAX_PULL = 0.2;
	/** Weaker than this, about a twentieth of the world's own gravity, the pull is not worth applying. */
	public static final double FAINTEST_PULL = 0.004;
	public static final float CAPTURE_FACTOR = 2;

	private Gravity() {}

	public static double acceleration(float schwarzschildRadius, double distance) {
		return Math.min(MAX_PULL, PULL * schwarzschildRadius / (distance * distance));
	}

	/** Distance at which the pull fades to {@link #FAINTEST_PULL}. */
	public static double range(float schwarzschildRadius) {
		return Math.sqrt(PULL * schwarzschildRadius / FAINTEST_PULL);
	}

	public static double captureRadius(float schwarzschildRadius) {
		return CAPTURE_FACTOR * schwarzschildRadius;
	}

	/** How far a hole reaches into solid matter: its shadow, and a little more. */
	public static float swallowRadius(float mass) {
		return BlackHole.schwarzschildRadius(mass) * BlackHole.SHADOW_FACTOR + 0.5f;
	}

	/**
	 * Pulls everything within range toward the hole and, on the server, swallows what crosses the capture radius.
	 * Call it on both sides.
	 *
	 * @param reachable which entities the hole can get at; a vacuum vessel shuts out everything outside it
	 */
	public static void pull(Level level, Vec3 center, float mass, Predicate<Entity> reachable) {
		float radius = BlackHole.schwarzschildRadius(mass);
		double range = range(radius);
		if (level.isClientSide) {
			// Only holes in the player's own world: a Ponder scene's hole mustn't reach out of the screen.
			for (Player player : level.players())
				if (player.isLocalPlayer() && player.level() == level && feelsPull(player) && reachable.test(player))
					accelerate(player, center, radius, range);
			return;
		}

		double capture = captureRadius(radius);
		for (Entity entity : level.getEntities((Entity) null, new AABB(center, center).inflate(range), Gravity::feelsPull)) {
			if (!reachable.test(entity))
				continue;
			if (entity.getBoundingBox().distanceToSqr(center) <= capture * capture)
				capture((ServerLevel) level, entity);
			else if (!(entity instanceof Player))
				accelerate(entity, center, radius, range);
		}
	}

	private static void accelerate(Entity entity, Vec3 center, float radius, double range) {
		Vec3 toward = center.subtract(entity.getBoundingBox().getCenter());
		double distance = toward.length();
		if (distance > range || distance < 1e-3)
			return;
		entity.setDeltaMovement(entity.getDeltaMovement().add(toward.scale(acceleration(radius, distance) / distance)));
		entity.hurtMarked = true;
	}

	/**
	 * Swallows a few random blocks within the radius, so a hole eats into its surroundings bit by bit.
	 * Unbreakable blocks and the spared one are left alone. Returns how many were swallowed.
	 */
	public static int swallowBlocks(ServerLevel level, Vec3 center, float radius, int samples, BlockPos spared) {
		RandomSource random = level.random;
		int swallowed = 0;
		for (int i = 0; i < samples; i++) {
			// Uniform over the ball: a random direction, and a radius weighted toward the outside.
			Vec3 direction = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
			BlockPos pos = BlockPos.containing(center.add(direction.scale(radius * Math.cbrt(random.nextDouble()))));
			if (pos.equals(spared))
				continue;
			BlockState state = level.getBlockState(pos);
			if (state.isAir() || state.getDestroySpeed(level, pos) < 0)
				continue;
			level.destroyBlock(pos, false);
			swallowed++;
		}
		return swallowed;
	}

	private static boolean feelsPull(Entity entity) {
		if (!entity.isAlive())
			return false;
		if (entity instanceof Player player)
			return !player.isCreative() && !player.isSpectator() && !player.hasEffect(TBEffects.SPAGHETTIFICATION);
		return entity instanceof LivingEntity || entity instanceof ItemEntity || entity instanceof ExperienceOrb
			|| entity instanceof Projectile;
	}

	private static void capture(ServerLevel level, Entity entity) {
		if (entity instanceof Player player)
			SpaghettificationEffect.begin(player);
		else if (entity instanceof LivingEntity living)
			living.hurt(TBDamageTypes.spaghettification(level), Float.MAX_VALUE);
		else
			entity.discard();
	}
}
