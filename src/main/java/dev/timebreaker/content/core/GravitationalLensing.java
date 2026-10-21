package dev.timebreaker.content.core;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import com.mojang.blaze3d.pipeline.RenderTarget;

import dev.timebreaker.TBClientConfig;
import dev.timebreaker.TimeBreaker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Bends the rendered world around the most prominent black hole on screen with the lensing post shader.
 * Black hole renderers submit themselves while the level draws; once it is done, the hole that looks biggest
 * gets lensed. Renderers ask {@link #isLensed} so they can leave the shadow to the shader.
 *
 * <p>Shader packs replace the whole pipeline, so with one active, or with lensing turned off in the client
 * config, holes keep their shaderless look.
 */
public final class GravitationalLensing {
	private static final ResourceLocation CHAIN = TimeBreaker.asResource("shaders/post/gravitational_lensing.json");

	private record Candidate(Vec3 center, float schwarzschildRadius) {}

	private static final List<Candidate> SUBMITTED = new ArrayList<>();
	@Nullable
	private static PostChain chain;
	private static boolean failed;
	private static int width;
	private static int height;
	// Chosen at the end of the previous frame; renderers draw before this frame's choice is made.
	@Nullable
	private static Vec3 lensedCenter;

	private GravitationalLensing() {}

	public static void submit(Vec3 worldCenter, float schwarzschildRadius) {
		if (enabled())
			SUBMITTED.add(new Candidate(worldCenter, schwarzschildRadius));
	}

	/** Whether the hole at this spot got the shader last frame. Loose holes shake, so near enough counts. */
	public static boolean isLensed(Vec3 worldCenter) {
		return lensedCenter != null && lensedCenter.distanceToSqr(worldCenter) < 0.25 && enabled();
	}

	public static boolean enabled() {
		return !failed && TBClientConfig.GRAVITATIONAL_LENSING.get() && !shaderPackInUse();
	}

	public static void onRenderLevelStage(RenderLevelStageEvent event) {
		if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL)
			return;
		PlungeView.setDrawnByShader(false);
		float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
		float plunge = PlungeView.progress(partialTick);
		if (plunge > 0) {
			SUBMITTED.clear();
			lensedCenter = null;
			plunge(plunge, event.getProjectionMatrix(), partialTick);
			return;
		}
		Vec3 camera = event.getCamera().getPosition();
		Candidate target = null;
		double best = 0;
		for (Candidate candidate : SUBMITTED) {
			double apparentSize = candidate.schwarzschildRadius() / Math.max(0.1, candidate.center().distanceTo(camera));
			if (apparentSize > best) {
				best = apparentSize;
				target = candidate;
			}
		}
		SUBMITTED.clear();
		lensedCenter = null;
		if (target == null || !enabled())
			return;
		PostChain effect = chain();
		if (effect == null)
			return;

		Matrix4f projection = event.getProjectionMatrix();
		Vec3 relative = target.center().subtract(camera);
		Vector4f clip = new Vector4f((float) relative.x, (float) relative.y, (float) relative.z, 1);
		event.getModelViewMatrix().transform(clip);
		projection.transform(clip);
		if (clip.w <= 0)
			return;

		// Screen-space scale: a small angle of θ radians spans θ * m11 / 2 of the screen's height.
		float radToScreen = projection.m11() / 2;
		float distance = (float) relative.length();
		effect.setUniform("HoleX", clip.x / clip.w * 0.5f + 0.5f);
		effect.setUniform("HoleY", clip.y / clip.w * 0.5f + 0.5f);
		effect.setUniform("HoleDepth", clip.z / clip.w * 0.5f + 0.5f);
		effect.setUniform("RsScreen", target.schwarzschildRadius() / distance * radToScreen);
		effect.setUniform("RadToScreen", radToScreen);
		effect.setUniform("Aspect", (float) width / height);
		effect.setUniform("Active", 1);
		effect.setUniform("Plunge", 0);
		effect.process(partialTick);
		Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
		lensedCenter = target.center();
	}

	/** Falling in: the hole is straight ahead, its shadow growing to fill the view (see {@link PlungeView}). */
	private static void plunge(float progress, Matrix4f projection, float partialTick) {
		PostChain effect = enabled() ? chain() : null;
		if (effect == null)
			return;
		float radToScreen = projection.m11() / 2;
		effect.setUniform("HoleX", 0.5f);
		effect.setUniform("HoleY", 0.5f);
		effect.setUniform("HoleDepth", 1);
		effect.setUniform("RsScreen", PlungeView.shadowOnScreen(progress) / BlackHole.SHADOW_FACTOR);
		effect.setUniform("RadToScreen", radToScreen);
		effect.setUniform("Aspect", (float) width / height);
		effect.setUniform("Active", 1);
		effect.setUniform("Plunge", progress);
		effect.process(partialTick);
		Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
		PlungeView.setDrawnByShader(true);
	}

	/** Called when resources reload: rebuilds the effect so shader edits and resource packs take hold. */
	public static void reload() {
		if (chain != null)
			chain.close();
		chain = null;
		failed = false;
		if (chain() != null)
			TimeBreaker.LOGGER.info("Gravitational lensing shader loaded");
	}

	@Nullable
	private static PostChain chain() {
		Minecraft minecraft = Minecraft.getInstance();
		RenderTarget main = minecraft.getMainRenderTarget();
		if (chain == null && !failed) {
			try {
				chain = new PostChain(minecraft.getTextureManager(), minecraft.getResourceManager(), main, CHAIN);
				width = 0;
			} catch (Exception e) {
				failed = true;
				TimeBreaker.LOGGER.error("Could not load the gravitational lensing shader; black holes fall back to their shaderless look", e);
				return null;
			}
		}
		if (chain != null && (main.width != width || main.height != height)) {
			width = main.width;
			height = main.height;
			chain.resize(width, height);
		}
		return chain;
	}

	private static boolean shaderPackInUse() {
		if (!ModList.get().isLoaded("iris") && !ModList.get().isLoaded("oculus"))
			return false;
		try {
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			Object instance = api.getMethod("getInstance").invoke(null);
			return (boolean) api.getMethod("isShaderPackInUse").invoke(instance);
		} catch (ReflectiveOperationException | ClassCastException e) {
			return false;
		}
	}
}
