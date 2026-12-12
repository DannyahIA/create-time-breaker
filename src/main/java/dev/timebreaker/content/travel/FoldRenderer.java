package dev.timebreaker.content.travel;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import dev.timebreaker.content.core.BlackHoleRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/**
 * Draws a fold: the horizon over the ball falling in to a point, the flash and the shockwave after, or on arrival the
 * light opening out. Bright parts glow on their own, so they draw the same seen from outside or from within.
 */
public class FoldRenderer extends EntityRenderer<FoldEntity> {
	private static final ResourceLocation NOTHING = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
	private static final float[] WHITE = { 1, 0.97f, 1 };
	private static final float[] VIOLET = { 0.75f, 0.6f, 1 };

	public FoldRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public boolean shouldRender(FoldEntity fold, Frustum frustum, double camX, double camY, double camZ) {
		return true;
	}

	@Override
	public void render(FoldEntity fold, float yaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffers, int light) {
		float radius = fold.getRadius();
		if (fold.isUnfolding()) {
			// Out of a point of light to the ball's size, fading as it gets there.
			float open = fold.unfold(partialTicks);
			float reach = radius * (1 - (1 - open) * (1 - open));
			float fade = 1 - open;
			VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
			Matrix4f pose = poseStack.last().pose();
			sphere(glow, pose, reach, WHITE, 0.85f * fade);
			sphere(glow, pose, reach * 1.04f, VIOLET, 0.45f * fade);
			return;
		}

		float horizon = fold.horizonRadius(partialTicks);
		if (horizon > 0.01f)
			BlackHoleRenderer.horizon(poseStack, buffers, Vec3.ZERO, fold.position(), horizon);
		float collapse = fold.collapse(partialTicks);
		VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
		Matrix4f pose = poseStack.last().pose();
		if (collapse > 0 && collapse < 1)
			// The rim brightens as the ball is squeezed down the throat.
			sphere(glow, pose, horizon * 2.7f + 0.2f, VIOLET, 0.25f + 0.6f * collapse);
		float flash = fold.flash(partialTicks);
		if (flash >= 0) {
			float fade = 1 - flash;
			sphere(glow, pose, radius * (0.15f + 0.5f * flash), WHITE, fade * fade);
			ring(glow, pose, radius * 2.5f * flash, 0.6f + radius * 0.1f, VIOLET, fade);
		}
	}

	/** A glowing ball, drawn both ways round so it shows from within too. */
	private static void sphere(VertexConsumer buffer, Matrix4f pose, float radius, float[] color, float alpha) {
		if (alpha <= 0 || radius <= 0)
			return;
		int stacks = 12, slices = 20;
		for (int i = 0; i < stacks; i++) {
			double theta0 = Math.PI * i / stacks, theta1 = Math.PI * (i + 1) / stacks;
			for (int j = 0; j < slices; j++) {
				double phi0 = 2 * Math.PI * j / slices, phi1 = 2 * Math.PI * (j + 1) / slices;
				Vec3[] quad = { point(radius, theta0, phi0), point(radius, theta1, phi0), point(radius, theta1, phi1), point(radius, theta0, phi1) };
				for (int k = 0; k < 4; k++)
					vertex(buffer, pose, quad[k], color, alpha);
				for (int k = 3; k >= 0; k--)
					vertex(buffer, pose, quad[k], color, alpha);
			}
		}
	}

	/** A flat ring, the shockwave running out along the ground. */
	private static void ring(VertexConsumer buffer, Matrix4f pose, float radius, float width, float[] color, float alpha) {
		if (alpha <= 0 || radius <= 0)
			return;
		int slices = 48;
		for (int j = 0; j < slices; j++) {
			double a0 = 2 * Math.PI * j / slices, a1 = 2 * Math.PI * (j + 1) / slices;
			Vec3[] quad = {
				new Vec3(Math.cos(a0) * radius, 0, Math.sin(a0) * radius), new Vec3(Math.cos(a1) * radius, 0, Math.sin(a1) * radius),
				new Vec3(Math.cos(a1) * (radius + width), 0, Math.sin(a1) * (radius + width)),
				new Vec3(Math.cos(a0) * (radius + width), 0, Math.sin(a0) * (radius + width))
			};
			for (int k = 0; k < 4; k++)
				vertex(buffer, pose, quad[k], color, alpha);
			for (int k = 3; k >= 0; k--)
				vertex(buffer, pose, quad[k], color, alpha);
		}
	}

	private static Vec3 point(float radius, double theta, double phi) {
		return new Vec3(Math.sin(theta) * Math.cos(phi) * radius, Math.cos(theta) * radius, Math.sin(theta) * Math.sin(phi) * radius);
	}

	private static void vertex(VertexConsumer buffer, Matrix4f pose, Vec3 at, float[] color, float alpha) {
		buffer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(color[0], color[1], color[2], alpha);
	}

	@Override
	public ResourceLocation getTextureLocation(FoldEntity fold) {
		return NOTHING;
	}
}
