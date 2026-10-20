package dev.timebreaker.content.core;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

public class FallingSingularityRenderer extends EntityRenderer<FallingSingularity> {

	public FallingSingularityRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public void render(FallingSingularity singularity, float yaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffers,
					   int light) {
		Vec3 worldCenter = singularity.getPosition(partialTicks);
		float spin = (singularity.tickCount + partialTicks) * 12;
		BlackHoleRenderer.render(poseStack, buffers, Vec3.ZERO, worldCenter, singularity.getMass(), spin);
	}

	@Override
	public boolean shouldRender(FallingSingularity singularity, Frustum frustum, double x, double y, double z) {
		return singularity.distanceToSqr(x, y, z) < 128 * 128;
	}

	@Override
	public ResourceLocation getTextureLocation(FallingSingularity singularity) {
		return TextureAtlas.LOCATION_BLOCKS;
	}
}
