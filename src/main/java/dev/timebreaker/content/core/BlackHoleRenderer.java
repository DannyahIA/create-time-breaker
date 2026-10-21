package dev.timebreaker.content.core;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import dev.timebreaker.content.ring.BeamGeometry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Draws a black hole without shaders, keeping the sizes the physics gives:
 * <ul>
 *   <li>the shadow, a black sphere of 2.598 r_s, which is how big a Schwarzschild hole looks from any distance;</li>
 *   <li>the photon ring hugging the shadow, always facing the camera, the way lensed light wraps around it;</li>
 *   <li>a thin accretion disc from the innermost stable orbit (3 r_s) outwards, hotter and faster toward the middle:
 *       temperature falls off as r^(-3/4) and orbits slow as r^(-3/2). Bigger holes have cooler discs,
 *       T ∝ M^(-1/4), so a micro hole burns blue-white and a supermassive one glows orange.</li>
 * </ul>
 * With the lensing shader on, the shadow and the photon ring are left to {@link GravitationalLensing}.
 */
public final class BlackHoleRenderer {
	private static final Vec3 UP = new Vec3(0, 1, 0);
	private static final double DISC_TILT = Math.toRadians(20);
	/** The disc's axis: it lies in the plane through the hole perpendicular to this. */
	public static final Vec3 DISC_AXIS = new Vec3(-Math.sin(DISC_TILT), Math.cos(DISC_TILT), 0);
	/** Widest the traced disc gets, in Schwarzschild radii, and narrowest, so a tight vessel still shows one. */
	private static final float TRACED_DISC_MAX = 8;
	private static final float TRACED_DISC_MIN = 4;
	private static final float DISC_OUTER_FACTOR = 5;

	private BlackHoleRenderer() {}

	/**
	 * @param center      where to draw, in the pose's coordinates
	 * @param worldCenter the same point in the world, to face the photon ring toward the camera
	 * @param spinDegrees advances the disc's orbits
	 */
	public static void render(PoseStack poseStack, MultiBufferSource buffers, Vec3 center, Vec3 worldCenter, float mass,
							  float spinDegrees) {
		render(poseStack, buffers, center, worldCenter, mass, spinDegrees, Float.POSITIVE_INFINITY, true);
	}

	/**
	 * @param discLimit how far out the disc may reach, to keep it inside a vessel
	 * @param inWorld   false for a hole outside the world being played, like one in a Ponder scene: it gets no lensing
	 *                  and no camera-facing photon ring, since both work in the player's view of the world
	 */
	public static void render(PoseStack poseStack, MultiBufferSource buffers, Vec3 center, Vec3 worldCenter, float mass,
							  float spinDegrees, float discLimit, boolean inWorld) {
		float radius = BlackHole.schwarzschildRadius(mass);
		if (radius <= 0)
			return;
		Matrix4f pose = poseStack.last().pose();
		if (inWorld) {
			float tracedDisc = Mth.clamp(discLimit / radius, TRACED_DISC_MIN, TRACED_DISC_MAX);
			GravitationalLensing.submit(worldCenter, radius, tracedDisc, BlackHole.discHeat(mass));
		}
		// With the lensing shader on this hole, the shader traces the shadow, the photon ring and the disc itself.
		if (inWorld && GravitationalLensing.isLensed(worldCenter))
			return;

		shadow(buffers.getBuffer(RenderType.debugQuads()), pose, center, radius * BlackHole.SHADOW_FACTOR);
		VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
		disc(glow, pose, center, radius, Math.min(radius * DISC_OUTER_FACTOR, discLimit), BlackHole.discHeat(mass),
			(float) Math.toRadians(spinDegrees));
		if (inWorld)
			photonRing(glow, pose, center, worldCenter, radius);
	}

	/**
	 * A bare horizon, for a sphere being sent through a wormhole: lensed like a hole of this Schwarzschild radius, with
	 * its shadow drawn as a solid ball too, so nothing inside shows through even in front of its centre.
	 */
	public static void horizon(PoseStack poseStack, MultiBufferSource buffers, Vec3 center, Vec3 worldCenter, float radius) {
		GravitationalLensing.submit(worldCenter, radius);
		shadow(buffers.getBuffer(RenderType.debugQuads()), poseStack.last().pose(), center, radius * BlackHole.SHADOW_FACTOR);
	}

	/** The disc's outer edge, for placing things around it. */
	public static float discOuterRadius(float mass) {
		return BlackHole.schwarzschildRadius(mass) * DISC_OUTER_FACTOR;
	}

	private static void shadow(VertexConsumer buffer, Matrix4f pose, Vec3 center, float radius) {
		int stacks = 10, slices = 16;
		for (int i = 0; i < stacks; i++) {
			double theta0 = Math.PI * i / stacks, theta1 = Math.PI * (i + 1) / stacks;
			for (int j = 0; j < slices; j++) {
				double phi0 = 2 * Math.PI * j / slices, phi1 = 2 * Math.PI * (j + 1) / slices;
				Vec3[] quad = {
					sphere(center, radius, theta0, phi0), sphere(center, radius, theta1, phi0),
					sphere(center, radius, theta1, phi1), sphere(center, radius, theta0, phi1)
				};
				for (int k = 0; k < 4; k++)
					black(buffer, pose, quad[k]);
				for (int k = 3; k >= 0; k--)
					black(buffer, pose, quad[k]);
			}
		}
	}

	private static Vec3 sphere(Vec3 center, float radius, double theta, double phi) {
		return center.add(Math.sin(theta) * Math.cos(phi) * radius, Math.cos(theta) * radius, Math.sin(theta) * Math.sin(phi) * radius);
	}

	private static void black(VertexConsumer buffer, Matrix4f pose, Vec3 at) {
		buffer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(0f, 0f, 0f, 1f);
	}

	private static void disc(VertexConsumer buffer, Matrix4f pose, Vec3 center, float radius, float outer, float heat,
							 float spin) {
		// Across and depth span the plane perpendicular to DISC_AXIS.
		Vec3 across = new Vec3(Math.cos(DISC_TILT), Math.sin(DISC_TILT), 0);
		Vec3 depth = new Vec3(0, 0, 1);
		float inner = radius * BlackHole.ISCO_FACTOR;
		if (outer <= inner)
			return;
		int rings = 5, segments = 48;
		for (int i = 0; i < rings; i++) {
			float r0 = inner + (outer - inner) * i / rings, r1 = inner + (outer - inner) * (i + 1) / rings;
			float middle = (r0 + r1) / 2;
			float[] color = blackbody(heat * (float) Math.pow(inner / middle, 0.75));
			// Keplerian: inner orbits come round faster, so the bright streaks shear as they turn.
			double orbit = spin * 4 * Math.pow(inner / middle, 1.5);
			for (int j = 0; j < segments; j++) {
				double a0 = 2 * Math.PI * j / segments, a1 = 2 * Math.PI * (j + 1) / segments;
				float brightness = (float) (0.55 + 0.45 * Math.sin(6 * a0 - orbit));
				Vec3[] quad = {
					ringPoint(center, across, depth, r0, a0), ringPoint(center, across, depth, r1, a0),
					ringPoint(center, across, depth, r1, a1), ringPoint(center, across, depth, r0, a1)
				};
				float alpha = 0.85f * brightness * (1 - 0.6f * i / rings);
				for (int k = 0; k < 4; k++)
					glow(buffer, pose, quad[k], color, alpha);
				for (int k = 3; k >= 0; k--)
					glow(buffer, pose, quad[k], color, alpha);
			}
		}
	}

	/** Rough colour of something glowing at the given temperature, where 1 is white hot: orange below, blue above. */
	private static float[] blackbody(float temperature) {
		if (temperature <= 1)
			return new float[] { 1f, 0.47f + 0.53f * temperature, 0.16f + 0.78f * temperature * temperature };
		float hotter = Math.min(1, temperature - 1);
		return new float[] { 1 - 0.35f * hotter, 1 - 0.15f * hotter, 0.94f + 0.06f * hotter };
	}

	private static Vec3 ringPoint(Vec3 center, Vec3 a, Vec3 b, float radius, double angle) {
		return center.add(a.scale(Math.cos(angle) * radius)).add(b.scale(Math.sin(angle) * radius));
	}

	private static void photonRing(VertexConsumer buffer, Matrix4f pose, Vec3 center, Vec3 worldCenter, float radius) {
		Vec3 view = worldCenter.subtract(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
		if (view.lengthSqr() < 1e-6)
			return;
		view = view.normalize();
		Vec3 right = view.cross(UP);
		right = right.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : right.normalize();
		Vec3 up = right.cross(view).normalize();
		float[] color = { 1f, 0.85f, 0.6f };
		BeamGeometry.hoop(buffer, pose, center, right, up, radius * BlackHole.SHADOW_FACTOR * 1.03f, radius * 0.06f + 0.01f,
			color, 0.8f);
	}

	private static void glow(VertexConsumer buffer, Matrix4f pose, Vec3 at, float[] color, float alpha) {
		buffer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(color[0], color[1], color[2], alpha);
	}
}
