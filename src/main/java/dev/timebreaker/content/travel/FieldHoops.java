package dev.timebreaker.content.travel;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The hoops of a temporal field as beams of energy bent into rings, drawn like a beacon's beam: a bright core with the
 * beam texture streaming along it, inside a faint translucent sleeve, both in the beam's colour and lit by themselves.
 */
public final class FieldHoops {
	/** Roughly how long each segment is along the ring, in blocks. */
	private static final float SEGMENT_LENGTH = 0.5f;
	private static final float SLEEVE_ALPHA = 0.18f;

	private FieldHoops() {}

	/** Half the core's thickness for a hoop of this radius: a little heavier as the field grows. */
	public static float halfThickness(float radius) {
		return 0.05f + radius * 0.004f;
	}

	/**
	 * Draws one hoop around center, in the plane spanned by unit vectors a and b.
	 *
	 * @param flow how far the beam texture has streamed along, in texture lengths
	 */
	public static void render(PoseStack poseStack, MultiBufferSource buffers, Vec3 center, Vec3 a, Vec3 b, float radius,
							  float[] color, float flow) {
		if (radius <= 0.05f)
			return;
		PoseStack.Pose pose = poseStack.last();
		Vec3 normal = a.cross(b).normalize();
		float half = halfThickness(radius);
		int segments = Mth.clamp(Math.round(Mth.TWO_PI * radius / SEGMENT_LENGTH), 32, 512);
		tube(buffers.getBuffer(RenderType.beaconBeam(BeaconRenderer.BEAM_LOCATION, false)), pose, center, a, b, normal, radius, half,
			segments, color, 1, flow);
		tube(buffers.getBuffer(RenderType.beaconBeam(BeaconRenderer.BEAM_LOCATION, true)), pose, center, a, b, normal, radius,
			half * 2.2f, segments, color, SLEEVE_ALPHA, flow * 0.5f);
	}

	/** A square tube bent round the ring. Each face is drawn from both sides, since beams have no inside. */
	private static void tube(VertexConsumer buffer, PoseStack.Pose pose, Vec3 center, Vec3 a, Vec3 b, Vec3 normal, float radius,
							 float half, int segments, float[] color, float alpha, float flow) {
		// The texture runs along the ring: one length of it per block of arc, streaming forward.
		float arc = Mth.TWO_PI * radius / segments;
		for (int i = 0; i < segments; i++) {
			double t0 = Mth.TWO_PI * i / segments, t1 = Mth.TWO_PI * (i + 1) / segments;
			Vec3 r0 = a.scale(Math.cos(t0)).add(b.scale(Math.sin(t0)));
			Vec3 r1 = a.scale(Math.cos(t1)).add(b.scale(Math.sin(t1)));
			float v0 = i * arc - flow;
			float v1 = v0 + arc;
			// Corners of the square section, as (radial, height) offsets.
			float[][] corners = { { half, half }, { half, -half }, { -half, -half }, { -half, half } };
			for (int side = 0; side < 4; side++) {
				float[] c0 = corners[side];
				float[] c1 = corners[(side + 1) % 4];
				Vec3 p00 = point(center, r0, normal, radius, c0);
				Vec3 p01 = point(center, r0, normal, radius, c1);
				Vec3 p11 = point(center, r1, normal, radius, c1);
				Vec3 p10 = point(center, r1, normal, radius, c0);
				Vec3 facing = r0.scale(c0[0] + c1[0]).add(normal.scale(c0[1] + c1[1])).normalize();
				quad(buffer, pose, p00, p01, p11, p10, v0, v1, facing, color, alpha);
				quad(buffer, pose, p10, p11, p01, p00, v1, v0, facing.scale(-1), color, alpha);
			}
		}
	}

	private static Vec3 point(Vec3 center, Vec3 radial, Vec3 normal, float radius, float[] corner) {
		return center.add(radial.scale(radius + corner[0])).add(normal.scale(corner[1]));
	}

	private static void quad(VertexConsumer buffer, PoseStack.Pose pose, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float v0, float v1,
							 Vec3 normal, float[] color, float alpha) {
		vertex(buffer, pose, p0, 0, v0, normal, color, alpha);
		vertex(buffer, pose, p1, 1, v0, normal, color, alpha);
		vertex(buffer, pose, p2, 1, v1, normal, color, alpha);
		vertex(buffer, pose, p3, 0, v1, normal, color, alpha);
	}

	private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, Vec3 at, float u, float v, Vec3 normal, float[] color,
							   float alpha) {
		buffer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z)
			.setColor(color[0], color[1], color[2], alpha)
			.setUv(u, v)
			.setLight(LightTexture.FULL_BRIGHT)
			.setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
	}
}
