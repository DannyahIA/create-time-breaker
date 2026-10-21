package dev.timebreaker.content.core;

import java.util.function.Predicate;

import dev.timebreaker.TBDamageTypes;
import dev.timebreaker.TBEffects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * What a black hole does to the things around it. The pull is Newton's a = GM/r², which with r_s = 2GM/c² becomes
 * a = (c²/2) r_s / r²; {@link #PULL} stands in for c²/2 at game scale. Anything that gets within twice the
 * Schwarzschild radius, the marginally bound orbit, can no longer swing past and falls in: creatures are torn apart
 * by the tides and players get a few seconds of {@link SpaghettificationEffect} first.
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

	/**
	 * Pulls everything within range toward the hole and swallows what crosses the capture radius.
	 *
	 * @param reachable which entities the hole can get at; a vacuum vessel shuts out everything outside it
	 */
	public static void pull(ServerLevel level, Vec3 center, float mass, Predicate<Entity> reachable) {
		float radius = BlackHole.schwarzschildRadius(mass);
		double range = range(radius);
		double capture = captureRadius(radius);
		for (Entity entity : level.getEntities((Entity) null, new AABB(center, center).inflate(range), Gravity::feelsPull)) {
			if (!reachable.test(entity))
				continue;
			AABB box = entity.getBoundingBox();
			if (box.distanceToSqr(center) <= capture * capture) {
				capture(level, entity);
				continue;
			}
			Vec3 toward = center.subtract(box.getCenter());
			double distance = toward.length();
			if (distance > range || distance < 1e-3)
				continue;
			entity.setDeltaMovement(entity.getDeltaMovement().add(toward.scale(acceleration(radius, distance) / distance)));
			entity.hurtMarked = true;
		}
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
