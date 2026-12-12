package dev.timebreaker.content.travel;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * The white-out of a fold for whoever is close: when the horizon falls in to a point, and for those who crossed with
 * the ball, when they come out of the light on the other side.
 */
public final class FoldView {
	private static float brightness;

	private FoldView() {}

	public static void onClientTick(ClientTickEvent.Post event) {
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		brightness = 0;
		if (level == null || minecraft.player == null)
			return;
		Vec3 eye = minecraft.player.getEyePosition();
		for (Entity entity : level.getEntities((Entity) null, new AABB(eye, eye).inflate(512), entity -> entity instanceof FoldEntity)) {
			FoldEntity fold = (FoldEntity) entity;
			float radius = fold.getRadius();
			// Full strength within twice the ball, gone by four times it.
			float near = 1 - Mth.clamp((float) (eye.distanceTo(fold.position()) / radius - 2) / 2, 0, 1);
			float strength;
			if (fold.isUnfolding()) {
				strength = 1 - Mth.clamp(fold.unfold(0) * 3, 0, 1);
			} else {
				float flash = fold.flash(0);
				strength = flash < 0 ? 0 : (1 - flash) * (1 - flash);
			}
			brightness = Math.max(brightness, near * strength);
		}
	}

	public static void renderOverlay(GuiGraphics graphics, DeltaTracker deltaTracker) {
		if (brightness <= 0.01f)
			return;
		int alpha = (int) (brightness * 230);
		graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), (alpha << 24) | 0xFFF6FF);
	}
}
