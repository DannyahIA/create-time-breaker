package dev.timebreaker.content.ring;

import java.util.List;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Draws the beam as a glowing line through the middle of the ring's pipes, smoothed so a staircase
 * of pipes reads as a round ring, with a brighter head lapping around it. While a black hole drains into the beam, the
 * synchrotron light it sheds streams out of the light ports.
 */
public class ParticleInjectorRenderer implements BlockEntityRenderer<ParticleInjectorBlockEntity> {
	private static final float BEAM_RADIUS = 0.05f;
	private static final float HEAD_RADIUS = 0.09f;
	private static final float HEAD_LENGTH = 3;
	private static final float HEAD_STEP = 0.25f;
	private static final float PORT_BEAM_LENGTH = 48;
	private static final float[] SYNCHROTRON_COLOR = { 0.85f, 0.8f, 1f };

	public ParticleInjectorRenderer(BlockEntityRendererProvider.Context context) {}

	public static float[] bandColor(Beam.Band band) {
		return switch (band) {
			case NONE -> new float[] { 0.55f, 0.75f, 1f };
			case REWIND -> new float[] { 0.4f, 1f, 0.8f };
			case UNSTABLE -> new float[] { 1f, 0.45f, 0.2f };
			case DAY_ZERO -> new float[] { 0.75f, 0.45f, 1f };
		};
	}

	@Override
	public void render(ParticleInjectorBlockEntity injector, float partialTicks, PoseStack poseStack, MultiBufferSource buffers,
					   int light, int overlay) {
		List<Vec3> loop = injector.getSmoothBeamPath();
		float energy = injector.getBeamEnergy();
		if (energy <= 0 || loop.size() < 2)
			return;

		float[] color = bandColor(injector.getBeamBand());
		float alpha = Mth.clamp(0.2f + energy / 10000f, 0.2f, 0.7f);
		VertexConsumer buffer = buffers.getBuffer(RenderType.lightning());
		Matrix4f pose = poseStack.last().pose();

		int size = loop.size();
		for (int i = 0; i < size; i++)
			BeamGeometry.tube(buffer, pose, loop.get(i), loop.get((i + 1) % size), BEAM_RADIUS, color, alpha);

		// The head position counts pipe segments; the smoothed loop has more points per segment.
		float pointsPerSegment = (float) size / injector.getBeamPath().size();
		float head = injector.getBeamHead(partialTicks) * pointsPerSegment;
		float length = HEAD_LENGTH * pointsPerSegment;
		float step = HEAD_STEP * pointsPerSegment;
		for (float behind = 0; behind < length; behind += step) {
			Vec3 front = BeamGeometry.along(loop, head - behind);
			Vec3 back = BeamGeometry.along(loop, head - behind - step);
			float fade = 1 - behind / length;
			BeamGeometry.tube(buffer, pose, back, front, HEAD_RADIUS * fade + BEAM_RADIUS, color, 0.9f * fade);
		}

		float shed = injector.getShedFraction();
		if (shed > 0)
			portLight(injector, partialTicks, poseStack, buffers, shed);
	}

	/** Light pouring out of each port, away from its dipole, brighter and wider the harder the hole drains. */
	private static void portLight(ParticleInjectorBlockEntity injector, float partialTicks, PoseStack poseStack, MultiBufferSource buffers,
								  float shed) {
		float flow = (injector.getLevel().getGameTime() % 24000 + partialTicks) * 0.15f;
		for (BlockPos port : injector.getLightPorts()) {
			BlockState state = injector.getLevel().getBlockState(port);
			if (!(state.getBlock() instanceof LightPortBlock))
				continue;
			Vec3 out = Vec3.atLowerCornerOf(state.getValue(LightPortBlock.FACING).getNormal());
			Vec3 start = Vec3.atCenterOf(port.subtract(injector.getBlockPos())).add(out.scale(0.5));
			LightBeams.render(poseStack, buffers, start, out, PORT_BEAM_LENGTH, 0.06f + 0.18f * shed, SYNCHROTRON_COLOR, flow);
		}
	}

	@Override
	public boolean shouldRenderOffScreen(ParticleInjectorBlockEntity injector) {
		return true;
	}

	@Override
	public int getViewDistance() {
		return 128;
	}
}
