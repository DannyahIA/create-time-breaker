package dev.timebreaker.content.travel;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import dev.timebreaker.content.ring.BeamGeometry;
import dev.timebreaker.content.ring.ParticleInjectorRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.Vec3;

/**
 * The two hoops of a charging core. One spins around the vertical axis and the other around a tilted
 * horizontal one, so together they read as a gyroscope. They grow, brighten and speed up with the charge.
 */
public class TemporalChamberRenderer implements BlockEntityRenderer<TemporalChamberBlockEntity> {
	private static final Vec3 CENTER = new Vec3(0.5, 0.5, 0.5);
	private static final Vec3 UP = new Vec3(0, 1, 0);
	private static final float THICKNESS = 0.035f;

	public TemporalChamberRenderer(BlockEntityRendererProvider.Context context) {}

	@Override
	public void render(TemporalChamberBlockEntity core, float partialTicks, PoseStack poseStack, MultiBufferSource buffers,
					   int light, int overlay) {
		float charge = core.getCharge();
		if (charge <= 0)
			return;

		float radius = 0.7f + 0.8f * charge;
		float alpha = 0.25f + 0.6f * charge;
		float[] color = ParticleInjectorRenderer.bandColor(core.getBand());
		double spin = Math.toRadians(core.getSpin(partialTicks));
		VertexConsumer buffer = buffers.getBuffer(RenderType.lightning());
		Matrix4f pose = poseStack.last().pose();

		// Vertical hoop turning around the vertical axis.
		Vec3 swing = new Vec3(Math.cos(spin), 0, Math.sin(spin));
		BeamGeometry.hoop(buffer, pose, CENTER, swing, UP, radius, THICKNESS, color, alpha);

		// Second hoop turning the other way around a horizontal axis tilted 30 degrees off east.
		Vec3 axis = new Vec3(Math.cos(Math.PI / 6), 0, Math.sin(Math.PI / 6));
		Vec3 across = axis.cross(UP).normalize();
		Vec3 turning = across.scale(Math.cos(-spin * 1.3)).add(UP.scale(Math.sin(-spin * 1.3)));
		BeamGeometry.hoop(buffer, pose, CENTER, axis, turning, radius * 1.15f, THICKNESS, color, alpha);
	}
}
