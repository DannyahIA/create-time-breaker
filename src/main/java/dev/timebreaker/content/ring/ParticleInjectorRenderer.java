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
import net.minecraft.world.phys.Vec3;

/**
 * Draws the beam as a glowing line through the middle of every pipe in the ring, with a brighter
 * head lapping around it. The injector renders the whole ring, so the beam is one draw per ring.
 */
public class ParticleInjectorRenderer implements BlockEntityRenderer<ParticleInjectorBlockEntity> {
	private static final float BEAM_RADIUS = 0.05f;
	private static final float HEAD_RADIUS = 0.09f;
	private static final float HEAD_LENGTH = 3;
	private static final float HEAD_STEP = 0.5f;

	public ParticleInjectorRenderer(BlockEntityRendererProvider.Context context) {}

	@Override
	public void render(ParticleInjectorBlockEntity injector, float partialTicks, PoseStack poseStack, MultiBufferSource buffers,
					   int light, int overlay) {
		List<BlockPos> path = injector.getBeamPath();
		float energy = injector.getBeamEnergy();
		if (energy <= 0 || path.size() < 2)
			return;

		float[] color = switch (injector.getBeamBand()) {
			case NONE -> new float[] { 0.55f, 0.75f, 1f };
			case REWIND -> new float[] { 0.4f, 1f, 0.8f };
			case UNSTABLE -> new float[] { 1f, 0.45f, 0.2f };
			case DAY_ZERO -> new float[] { 0.75f, 0.45f, 1f };
		};
		float alpha = Mth.clamp(0.2f + energy / 10000f, 0.2f, 0.7f);

		VertexConsumer buffer = buffers.getBuffer(RenderType.lightning());
		Matrix4f pose = poseStack.last().pose();
		BlockPos origin = injector.getBlockPos();
		int size = path.size();

		for (int i = 0; i < size; i++)
			box(buffer, pose, center(path, i, origin), center(path, i + 1, origin), BEAM_RADIUS, color, alpha);

		float head = injector.getBeamHead(partialTicks);
		for (float behind = 0; behind < HEAD_LENGTH; behind += HEAD_STEP) {
			Vec3 front = along(path, head - behind, origin);
			Vec3 back = along(path, head - behind - HEAD_STEP, origin);
			float fade = 1 - behind / HEAD_LENGTH;
			box(buffer, pose, back, front, HEAD_RADIUS * fade + BEAM_RADIUS, color, 0.9f * fade);
		}
	}

	private static Vec3 center(List<BlockPos> path, int index, BlockPos origin) {
		BlockPos pos = path.get(Math.floorMod(index, path.size()));
		return new Vec3(pos.getX() - origin.getX() + 0.5, pos.getY() - origin.getY() + 0.5, pos.getZ() - origin.getZ() + 0.5);
	}

	/** A point partway along the path, measured in segments. */
	private static Vec3 along(List<BlockPos> path, float position, BlockPos origin) {
		int index = Mth.floor(position);
		return center(path, index, origin).lerp(center(path, index + 1, origin), position - index);
	}

	/** Box hugging the straight line between two points, drawn from both sides since the beam has no back. */
	private static void box(VertexConsumer buffer, Matrix4f pose, Vec3 a, Vec3 b, float radius, float[] color, float alpha) {
		float x0 = (float) Math.min(a.x, b.x) - radius, x1 = (float) Math.max(a.x, b.x) + radius;
		float y0 = (float) Math.min(a.y, b.y) - radius, y1 = (float) Math.max(a.y, b.y) + radius;
		float z0 = (float) Math.min(a.z, b.z) - radius, z1 = (float) Math.max(a.z, b.z) + radius;

		float[][][] faces = {
			{ { x0, y0, z0 }, { x1, y0, z0 }, { x1, y0, z1 }, { x0, y0, z1 } },
			{ { x0, y1, z0 }, { x0, y1, z1 }, { x1, y1, z1 }, { x1, y1, z0 } },
			{ { x0, y0, z0 }, { x0, y1, z0 }, { x1, y1, z0 }, { x1, y0, z0 } },
			{ { x0, y0, z1 }, { x1, y0, z1 }, { x1, y1, z1 }, { x0, y1, z1 } },
			{ { x0, y0, z0 }, { x0, y0, z1 }, { x0, y1, z1 }, { x0, y1, z0 } },
			{ { x1, y0, z0 }, { x1, y1, z0 }, { x1, y1, z1 }, { x1, y0, z1 } },
		};
		for (float[][] face : faces) {
			for (int i = 0; i < 4; i++)
				vertex(buffer, pose, face[i], color, alpha);
			for (int i = 3; i >= 0; i--)
				vertex(buffer, pose, face[i], color, alpha);
		}
	}

	private static void vertex(VertexConsumer buffer, Matrix4f pose, float[] at, float[] color, float alpha) {
		buffer.addVertex(pose, at[0], at[1], at[2]).setColor(color[0], color[1], color[2], alpha);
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
