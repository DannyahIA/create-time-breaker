package dev.timebreaker.content.ring;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.world.phys.Vec3;

/** Straight shafts of light, drawn like a beacon's beam: a bright streaming core inside a faint sleeve. */
public final class LightBeams {
	private static final float SLEEVE_ALPHA = 0.2f;

	private LightBeams() {}

	/** A beam from start along a unit direction, length blocks long and halfWidth thick each way. */
	public static void render(PoseStack poseStack, MultiBufferSource buffers, Vec3 start, Vec3 direction, float length,
							  float halfWidth, float[] color, float flow) {
		PoseStack.Pose pose = poseStack.last();
		Vec3 across = Math.abs(direction.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
		Vec3 u = direction.cross(across).normalize();
		Vec3 v = direction.cross(u).normalize();
		Vec3 end = start.add(direction.scale(length));
		box(buffers.getBuffer(RenderType.beaconBeam(BeaconRenderer.BEAM_LOCATION, false)), pose, start, end, u, v, halfWidth, color, 1,
			length, flow);
		box(buffers.getBuffer(RenderType.beaconBeam(BeaconRenderer.BEAM_LOCATION, true)), pose, start, end, u, v, halfWidth * 2.5f, color,
			SLEEVE_ALPHA, length, flow * 0.5f);
	}

	private static void box(VertexConsumer buffer, PoseStack.Pose pose, Vec3 start, Vec3 end, Vec3 u, Vec3 v, float half,
							float[] color, float alpha, float length, float flow) {
		Vec3[] corners = { u.add(v), u.subtract(v), u.scale(-1).subtract(v), v.subtract(u) };
		float v0 = -flow, v1 = length - flow;
		for (int side = 0; side < 4; side++) {
			Vec3 c0 = corners[side].scale(half);
			Vec3 c1 = corners[(side + 1) % 4].scale(half);
			Vec3 normal = c0.add(c1).normalize();
			quad(buffer, pose, start.add(c0), start.add(c1), end.add(c1), end.add(c0), v0, v1, normal, color, alpha);
			quad(buffer, pose, end.add(c0), end.add(c1), start.add(c1), start.add(c0), v1, v0, normal.scale(-1), color, alpha);
		}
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
