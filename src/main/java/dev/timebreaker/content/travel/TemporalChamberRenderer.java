package dev.timebreaker.content.travel;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import dev.timebreaker.content.core.BlackHoleRenderer;
import dev.timebreaker.content.ring.BeamGeometry;
import dev.timebreaker.content.ring.ParticleInjectorRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.Vec3;

/**
 * The black hole held in the core, and the two containment hoops around it. The hoops sit just outside the
 * accretion disc, so they open up as the hole grows. One spins around the vertical axis and the other around a
 * tilted horizontal one, like the coils of a gyroscope.
 */
public class TemporalChamberRenderer implements BlockEntityRenderer<TemporalChamberBlockEntity> {
	private static final Vec3 CENTER = new Vec3(0.5, 0.5, 0.5);
	private static final Vec3 UP = new Vec3(0, 1, 0);
	private static final float THICKNESS = 0.035f;

	public TemporalChamberRenderer(BlockEntityRendererProvider.Context context) {}

	@Override
	public void render(TemporalChamberBlockEntity core, float partialTicks, PoseStack poseStack, MultiBufferSource buffers,
					   int light, int overlay) {
		float mass = core.getMass();
		if (mass <= 0)
			return;

		float spin = core.getSpin(partialTicks);
		BlackHoleRenderer.render(poseStack, buffers, CENTER, Vec3.atCenterOf(core.getBlockPos()), mass, spin);
		if (core.getCapacity() <= 0)
			return;

		float radius = Math.max(0.9f, BlackHoleRenderer.discOuterRadius(mass) + 0.4f);
		float[] color = ParticleInjectorRenderer.bandColor(core.getBand());
		double angle = Math.toRadians(spin);
		VertexConsumer buffer = buffers.getBuffer(RenderType.lightning());
		Matrix4f pose = poseStack.last().pose();

		Vec3 swing = new Vec3(Math.cos(angle), 0, Math.sin(angle));
		BeamGeometry.hoop(buffer, pose, CENTER, swing, UP, radius, THICKNESS, color, 0.7f);

		Vec3 axis = new Vec3(Math.cos(Math.PI / 6), 0, Math.sin(Math.PI / 6));
		Vec3 across = axis.cross(UP).normalize();
		Vec3 turning = across.scale(Math.cos(-angle * 1.3)).add(UP.scale(Math.sin(-angle * 1.3)));
		BeamGeometry.hoop(buffer, pose, CENTER, axis, turning, radius * 1.1f, THICKNESS, color, 0.7f);
	}

	@Override
	public boolean shouldRenderOffScreen(TemporalChamberBlockEntity core) {
		return true;
	}
}
