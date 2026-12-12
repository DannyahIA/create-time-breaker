package dev.timebreaker.content.travel;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import dev.timebreaker.content.core.BlackHole;
import dev.timebreaker.content.core.BlackHoleRenderer;
import dev.timebreaker.content.core.Containment;
import dev.timebreaker.content.ring.Beam;
import dev.timebreaker.content.ring.BeamGeometry;
import dev.timebreaker.content.ring.ParticleInjectorRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * The black hole held in the core, the emitters' charge beams that hold it, and the three hoops of the temporal
 * field, beams of energy bent into rings ({@link FieldHoops}). The hoops mark where clocks run 5% slow ({@link BlackHole#fieldRadius}), about ten Schwarzschild radii out,
 * so they open up far faster than the hole itself grows. Each turns about its own axis like the rings of an
 * armillary sphere, and together they sweep out the sphere that a trip will take along.
 *
 * <p>A loose hole shakes in the ring's field, the emitters' beams no longer reach it and the hoops burn orange.
 *
 * <p>During a jump through the wormhole, seen from outside, a horizon swells over ten seconds until the whole sphere is
 * lost from view, then shrinks back while the sphere steps through its past. From inside, {@link JumpView} takes over.
 */
public class TemporalChamberRenderer implements BlockEntityRenderer<TemporalChamberBlockEntity> {
	private static final Vec3 CENTER = new Vec3(0.5, 0.5, 0.5);
	private static final Vec3[] HOOP_AXES = {
		new Vec3(0, 1, 0),
		new Vec3(1, 0.35, 0.2).normalize(),
		new Vec3(-0.3, 0.4, 1).normalize()
	};
	private static final float[] HOOP_SPEEDS = { 1, -1.3f, 0.8f };
	private static final float[] CHARGE_COLOR = { 0.5f, 0.8f, 1f };

	public TemporalChamberRenderer(BlockEntityRendererProvider.Context context) {}

	/** Only for worlds other than the one being played, like Ponder's; in the world, {@link #onRenderLevelStage} draws. */
	@Override
	public void render(TemporalChamberBlockEntity core, float partialTicks, PoseStack poseStack, MultiBufferSource buffers,
					   int light, int overlay) {
		if (core.getLevel() != Minecraft.getInstance().level)
			draw(core, partialTicks, poseStack, buffers, false);
	}

	/**
	 * Draws every core holding a hole that could be on screen, judged by its whole temporal field, so turning away from
	 * the core block doesn't take the hoops, the lensing or a jump's effects with it.
	 */
	public static void onRenderLevelStage(RenderLevelStageEvent event) {
		if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)
			return;
		Minecraft minecraft = Minecraft.getInstance();
		Vec3 camera = event.getCamera().getPosition();
		float partialTicks = event.getPartialTick().getGameTimeDeltaPartialTick(false);
		MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
		PoseStack poseStack = event.getPoseStack();
		for (TemporalChamberBlockEntity core : ActiveCores.all()) {
			if (core.getLevel() != minecraft.level)
				continue;
			float reach = Math.max(BlackHoleRenderer.discOuterRadius(core.getMass()), core.getFieldRadius(partialTicks))
				+ core.getTimeMachine().getRadius() + 2;
			BlockPos pos = core.getBlockPos();
			// A hole off screen still bends light onto it, and a jump's view from inside needs reporting either way.
			boolean jumping = core.getTimeMachine().getPhase() != TimeMachine.Phase.NONE;
			if (!jumping && !event.getFrustum().isVisible(new AABB(pos).inflate(reach * 4)))
				continue;
			poseStack.pushPose();
			poseStack.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
			draw(core, partialTicks, poseStack, buffers, true);
			poseStack.popPose();
		}
		buffers.endBatch();
	}

	private static void draw(TemporalChamberBlockEntity core, float partialTicks, PoseStack poseStack, MultiBufferSource buffers,
							 boolean inWorld) {
		float mass = core.getMass();
		if (mass <= 0)
			return;

		float spin = core.getSpin(partialTicks);
		Vec3 worldCenter = Vec3.atCenterOf(core.getBlockPos());
		Vec3 shake = core.isLoose() ? shake(spin, BlackHole.schwarzschildRadius(mass)) : Vec3.ZERO;
		BlackHoleRenderer.render(poseStack, buffers, CENTER.add(shake), worldCenter.add(shake), mass, spin, core.getDiscLimit(), inWorld);
		TimeMachine machine = core.getTimeMachine();
		if (inWorld && machine.getPhase() != TimeMachine.Phase.NONE)
			jump(core, machine, poseStack, buffers, worldCenter, mass, partialTicks);
		if (core.getCapacity() <= 0 && !core.isLoose())
			return;

		VertexConsumer buffer = buffers.getBuffer(RenderType.lightning());
		Matrix4f pose = poseStack.last().pose();
		if (!core.isLoose())
			chargeBeams(buffer, pose, core.getContainment(), spin);

		float radius = core.getFieldRadius(partialTicks);
		float[] color = ParticleInjectorRenderer.bandColor(core.isLoose() ? Beam.Band.UNSTABLE : core.getBand());
		double angle = Math.toRadians(spin);
		float flow = (core.getLevel().getGameTime() % 24000 + partialTicks) * 0.05f;
		for (int i = 0; i < HOOP_AXES.length; i++) {
			Vec3 axis = HOOP_AXES[i];
			Vec3 u = axis.cross(Math.abs(axis.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
			Vec3 v = axis.cross(u);
			double turn = angle * HOOP_SPEEDS[i];
			Vec3 swing = u.scale(Math.cos(turn)).add(v.scale(Math.sin(turn)));
			// Slightly different radii so the hoops never fight where they cross.
			FieldHoops.render(poseStack, buffers, CENTER, swing, axis, radius * (1 - 0.015f * i), color, flow * HOOP_SPEEDS[i]);
		}
	}

	private static void jump(TemporalChamberBlockEntity core, TimeMachine machine, PoseStack poseStack, MultiBufferSource buffers,
							 Vec3 worldCenter, float mass, float partialTicks) {
		JumpView.report(core, partialTicks);
		if (JumpView.inside(worldCenter, machine.getRadius()))
			return;
		float progress = machine.progress(core.getLevel(), partialTicks);
		float holeRadius = BlackHole.schwarzschildRadius(mass);
		// A horizon whose shadow just covers the sphere.
		float sphereRadius = machine.getRadius() / BlackHole.SHADOW_FACTOR;
		float radius = switch (machine.getPhase()) {
			case DEPARTING -> Mth.lerp(progress * progress, holeRadius, sphereRadius);
			// Held over the ball while it crosses; then the fold takes over drawing it.
			case FOLDING -> sphereRadius;
			default -> Mth.lerp(progress, sphereRadius, holeRadius);
		};
		BlackHoleRenderer.horizon(poseStack, buffers, CENTER, worldCenter, radius);
	}

	/** A loose hole wobbles about the middle of the trap. */
	private static Vec3 shake(float spin, float radius) {
		double angle = Math.toRadians(spin * 11);
		double amount = 0.08 + radius * 0.06;
		return new Vec3(Math.sin(angle), Math.sin(angle * 1.7) * 0.5, Math.cos(angle * 1.3)).scale(amount);
	}

	/** Each working emitter's beam of charge, flickering as it feeds the hole. */
	private static void chargeBeams(VertexConsumer buffer, Matrix4f pose, Containment containment, float spin) {
		for (Direction side : Direction.values()) {
			float strength = containment.strength(side);
			int distance = containment.distance(side);
			if (strength <= 0 || distance <= 0)
				continue;
			Vec3 direction = Vec3.atLowerCornerOf(side.getNormal());
			Vec3 from = CENTER.add(direction.scale(distance - 0.5));
			float flicker = 0.75f + 0.25f * (float) Math.sin(Math.toRadians(spin * 7 + side.ordinal() * 60));
			float width = 0.03f + 0.05f * Math.min(1, strength / 256);
			BeamGeometry.tube(buffer, pose, from, CENTER, width, CHARGE_COLOR, 0.55f * flicker);
			BeamGeometry.tube(buffer, pose, from, CENTER, width * 0.4f, new float[] { 1, 1, 1 }, 0.7f * flicker);
		}
	}

}
