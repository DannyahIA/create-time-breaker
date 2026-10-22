package dev.timebreaker.content.rewind;

import java.util.UUID;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;

/** Draws an echo as its traveller, in their own skin, see-through like a ghost. */
public class EchoRenderer extends LivingEntityRenderer<Echo, PlayerModel<Echo>> {
	private final PlayerModel<Echo> wide;
	private final PlayerModel<Echo> slim;

	public EchoRenderer(EntityRendererProvider.Context context) {
		super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0);
		wide = model;
		slim = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
	}

	@Override
	public void render(Echo echo, float yaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffers, int light) {
		model = skin(echo).model() == PlayerSkin.Model.SLIM ? slim : wide;
		super.render(echo, yaw, partialTicks, poseStack, buffers, light);
	}

	@Override
	public ResourceLocation getTextureLocation(Echo echo) {
		return skin(echo).texture();
	}

	@Override
	protected boolean shouldShowName(Echo echo) {
		return false;
	}

	private static PlayerSkin skin(Echo echo) {
		UUID owner = echo.getOwner();
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		if (owner != null && connection != null) {
			PlayerInfo info = connection.getPlayerInfo(owner);
			if (info != null)
				return info.getSkin();
		}
		return DefaultPlayerSkin.get(owner != null ? owner : echo.getUUID());
	}
}
