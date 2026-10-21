package dev.timebreaker.content.core;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import com.mojang.blaze3d.pipeline.RenderTarget;

import dev.timebreaker.TBClientConfig;
import dev.timebreaker.TimeBreaker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Bends the rendered world around the most prominent black hole with the lensing post shader. The shader works with
 * each pixel's ray of light in the world rather than with screen distances, so it gets the view, the matrices that
 * take camera-relative positions to the screen and back, and the hole's position relative to the camera.
 * Black hole renderers submit themselves while the level draws; once it is done, the hole that looks biggest
 * gets lensed. Renderers ask {@link #isLensed} so they can leave the shadow to the shader.
 *
 * <p>Shader packs replace the whole pipeline, so with one active, or with lensing turned off in the client
 * config, holes keep their shaderless look.
 */
public final class GravitationalLensing {
	private static final ResourceLocation CHAIN = TimeBreaker.asResource("shaders/post/gravitational_lensing.json");

	/**
	 * @param discOuter outer edge of the accretion disc in Schwarzschild radii, or 0 for a bare horizon
	 * @param discHeat  temperature of the disc's inner edge relative to a stellar hole's
	 */
	private record Candidate(Vec3 center, float schwarzschildRadius, float discOuter, float discHeat) {}

	private static final List<Candidate> SUBMITTED = new ArrayList<>();
	@Nullable
	private static PostChain chain;
	private static List<PostPass> passes = List.of();
	private static boolean failed;
	private static int width;
	private static int height;
	// Chosen at the end of the previous frame; renderers draw before this frame's choice is made.
	@Nullable
	private static Vec3 lensedCenter;

	private GravitationalLensing() {}

	/** A bare horizon, with nothing around it to light it up. */
	public static void submit(Vec3 worldCenter, float schwarzschildRadius) {
		submit(worldCenter, schwarzschildRadius, 0, 0);
	}

	/** A hole with an accretion disc, which the shader traces along with the hole. */
	public static void submit(Vec3 worldCenter, float schwarzschildRadius, float discOuter, float discHeat) {
		if (enabled())
			SUBMITTED.add(new Candidate(worldCenter, schwarzschildRadius, discOuter, discHeat));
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

		// The shader rebuilds each pixel's ray in camera-relative world space, so it needs the way back from the screen.
		Matrix4f viewProj = new Matrix4f(event.getProjectionMatrix()).mul(event.getModelViewMatrix());
		Matrix4f inverse = new Matrix4f(viewProj).invert();
		Vec3 relative = target.center().subtract(camera);
		Vector3f discAxis = BlackHoleRenderer.DISC_AXIS.toVector3f();
		Vec3 sky = Minecraft.getInstance().level.getSkyColor(camera, partialTick);
		float[] fog = RenderSystem.getShaderFogColor();
		for (PostPass pass : passes) {
			EffectInstance shader = pass.getEffect();
			shader.safeGetUniform("ViewProj").set(viewProj);
			shader.safeGetUniform("InvViewProj").set(inverse);
			shader.safeGetUniform("HoleRel").set((float) relative.x, (float) relative.y, (float) relative.z);
			shader.safeGetUniform("DiscAxis").set(discAxis);
			shader.safeGetUniform("SkyColor").set((float) sky.x, (float) sky.y, (float) sky.z);
			shader.safeGetUniform("FogColor").set(fog[0], fog[1], fog[2]);
		}
		effect.setUniform("Rs", target.schwarzschildRadius());
		effect.setUniform("DiscOn", target.discOuter() > 0 ? 1 : 0);
		effect.setUniform("DiscOuter", target.discOuter());
		effect.setUniform("DiscHeat", target.discHeat());
		long gameTime = Minecraft.getInstance().level.getGameTime();
		effect.setUniform("Time", (gameTime % 24000 + partialTick) / 20f);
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
				// PostChain only sets float uniforms by name; matrices and vectors go to each pass's shader directly.
				passes = ObfuscationReflectionHelper.getPrivateValue(PostChain.class, chain, "passes");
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
