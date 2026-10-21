package dev.timebreaker.content.core;

import dev.timebreaker.TBEffects;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * What falling into a black hole looks like from the inside, for a player under {@link SpaghettificationEffect},
 * after the simulations of infalling observers: the shadow swells until it fills the view, the sky is squeezed into
 * a bright ring around it, the light falling in alongside you arrives blueshifted, and the tides stretch the view
 * along the fall. Then nothing. The lensing shader draws it ({@link GravitationalLensing}); without the shader,
 * the screen just blues and darkens.
 */
public final class PlungeView {
	private static boolean drawnByShader;

	private PlungeView() {}

	/** How far into the fall the local player is, from 0 to 1; 0 when not falling. */
	public static float progress(float partialTick) {
		Player player = Minecraft.getInstance().player;
		if (player == null)
			return 0;
		MobEffectInstance effect = player.getEffect(TBEffects.SPAGHETTIFICATION);
		if (effect == null)
			return 0;
		float elapsed = SpaghettificationEffect.DURATION - effect.getDuration() + partialTick;
		return Mth.clamp(elapsed / SpaghettificationEffect.DURATION, 0, 1);
	}

	/** Radius of the shadow on screen, in screen heights: a dark spot at first, then everything. */
	public static float shadowOnScreen(float progress) {
		return 0.04f + 0.9f * progress * progress * progress;
	}

	static void setDrawnByShader(boolean drawn) {
		drawnByShader = drawn;
	}

	public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
		float progress = progress((float) event.getPartialTick());
		if (progress > 0)
			event.setRoll(event.getRoll() + 30 * progress * progress);
	}

	/** Aberration: falling ever faster, the world ahead crowds into the middle of the view. */
	public static void onComputeFov(ViewportEvent.ComputeFov event) {
		float progress = progress((float) event.getPartialTick());
		if (progress > 0)
			event.setFOV(event.getFOV() * (1 + 0.4 * progress * progress));
	}

	public static void renderOverlay(GuiGraphics graphics, DeltaTracker deltaTracker) {
		float progress = progress(deltaTracker.getGameTimeDeltaPartialTick(false));
		if (progress <= 0 || drawnByShader)
			return;
		int width = graphics.guiWidth();
		int height = graphics.guiHeight();
		int blue = (int) (110 * Math.sin(Math.PI * progress));
		graphics.fill(0, 0, width, height, blue << 24 | 0x3050C0);
		graphics.fill(0, 0, width, height, (int) (255 * progress * progress) << 24);
	}
}
