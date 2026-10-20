package dev.timebreaker.content.ring;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Client-side shapes for glowing beams: smoothed loops, thin tubes and hoops. */
public final class BeamGeometry {
	private static final Vec3 UP = new Vec3(0, 1, 0);
	private static final Vec3 EAST = new Vec3(1, 0, 0);

	private BeamGeometry() {}

	/**
	 * Rounds off a closed loop by cutting every corner (Chaikin's algorithm). Each pass doubles the points;
	 * a staircase of pipes comes out as a smooth curve that stays inside the pipes.
	 */
	public static List<Vec3> smoothLoop(List<Vec3> points, int passes) {
		List<Vec3> loop = points;
		for (int pass = 0; pass < passes; pass++) {
			int size = loop.size();
			List<Vec3> next = new ArrayList<>(size * 2);
			for (int i = 0; i < size; i++) {
				Vec3 a = loop.get(i);
				Vec3 b = loop.get((i + 1) % size);
				next.add(a.lerp(b, 0.25));
				next.add(a.lerp(b, 0.75));
			}
			loop = next;
		}
		return loop;
	}

	/** A point partway along a closed loop, where position counts loop points. */
	public static Vec3 along(List<Vec3> loop, float position) {
		int size = loop.size();
		int index = Mth.floor(position);
		Vec3 a = loop.get(Math.floorMod(index, size));
		Vec3 b = loop.get(Math.floorMod(index + 1, size));
		return a.lerp(b, position - index);
	}

	/** A square tube between two points, drawn from both sides since glowing beams have no back face. */
	public static void tube(VertexConsumer buffer, Matrix4f pose, Vec3 a, Vec3 b, float radius, float[] color, float alpha) {
		Vec3 direction = b.subtract(a);
		if (direction.lengthSqr() < 1e-8)
			return;
		direction = direction.normalize();
		Vec3 reference = Math.abs(direction.y) > 0.9 ? EAST : UP;
		Vec3 u = direction.cross(reference).normalize().scale(radius);
		Vec3 v = direction.cross(u).normalize().scale(radius);

		Vec3[] around = { u.add(v), u.subtract(v), u.scale(-1).subtract(v), v.subtract(u) };
		for (int i = 0; i < 4; i++) {
			Vec3 c0 = around[i];
			Vec3 c1 = around[(i + 1) % 4];
			Vec3[] quad = { a.add(c0), b.add(c0), b.add(c1), a.add(c1) };
			for (int k = 0; k < 4; k++)
				vertex(buffer, pose, quad[k], color, alpha);
			for (int k = 3; k >= 0; k--)
				vertex(buffer, pose, quad[k], color, alpha);
		}
	}

	/**
	 * A hoop of the given radius around center, lying in the plane spanned by axes a and b.
	 * Drawn as a ring of short tubes.
	 */
	public static void hoop(VertexConsumer buffer, Matrix4f pose, Vec3 center, Vec3 a, Vec3 b, float radius, float thickness,
							float[] color, float alpha) {
		int steps = 40;
		Vec3 previous = center.add(a.scale(radius));
		for (int i = 1; i <= steps; i++) {
			double angle = Math.PI * 2 * i / steps;
			Vec3 point = center.add(a.scale(Math.cos(angle) * radius)).add(b.scale(Math.sin(angle) * radius));
			tube(buffer, pose, previous, point, thickness, color, alpha);
			previous = point;
		}
	}

	private static void vertex(VertexConsumer buffer, Matrix4f pose, Vec3 at, float[] color, float alpha) {
		buffer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(color[0], color[1], color[2], alpha);
	}
}
