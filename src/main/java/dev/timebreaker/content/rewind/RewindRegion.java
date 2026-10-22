package dev.timebreaker.content.rewind;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * The areas machines rewind. Two shapes:
 * <ul>
 *   <li>a ring's: every column strictly inside the ring, from half the ring's diameter below it to half its diameter
 *       above it. The ring's own columns are left out, so the machine never rewinds itself;</li>
 *   <li>a ball, for a core's temporal field.</li>
 * </ul>
 * The journal's cost goes with how much changes, not with how big the area is, so neither has a size limit.
 */
public final class RewindRegion {
	public static final int MIN_HALF_HEIGHT = 4;
	public static final int MAX_HALF_HEIGHT = 16;

	private RewindRegion() {}

	/** Returns null when the ring encloses nothing. */
	@Nullable
	public static TemporalArea fromRing(Level level, List<BlockPos> segments, int diameter) {
		if (segments.isEmpty())
			return null;
		long[] interior = interiorColumns(segments);
		if (interior.length == 0)
			return null;
		int ringY = segments.get(0).getY();
		int halfHeight = Mth.clamp(diameter / 2, MIN_HALF_HEIGHT, MAX_HALF_HEIGHT);
		int minY = Math.max(level.getMinBuildHeight(), ringY - halfHeight);
		int maxY = Math.min(level.getMaxBuildHeight() - 1, ringY + halfHeight);
		return TemporalArea.Columns.of(new LongOpenHashSet(interior), minY, maxY);
	}

	/** Every block within radius of center. */
	public static TemporalArea sphere(BlockPos center, int radius) {
		return TemporalArea.Ball.around(center, radius);
	}

	/** Flood fills the ring's bounding box from outside; whatever the fill can't reach is inside the ring. */
	public static long[] interiorColumns(List<BlockPos> segments) {
		int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
		int minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
		for (BlockPos pos : segments) {
			minX = Math.min(minX, pos.getX());
			maxX = Math.max(maxX, pos.getX());
			minZ = Math.min(minZ, pos.getZ());
			maxZ = Math.max(maxZ, pos.getZ());
		}

		// Grid covers the bounding box plus a one-block border, so the fill can walk all the way around.
		int width = maxX - minX + 3;
		int depth = maxZ - minZ + 3;
		boolean[] blocked = new boolean[width * depth];
		for (BlockPos pos : segments)
			blocked[(pos.getX() - minX + 1) + (pos.getZ() - minZ + 1) * width] = true;

		boolean[] outside = new boolean[width * depth];
		Deque<Integer> queue = new ArrayDeque<>();
		queue.add(0);
		outside[0] = true;
		while (!queue.isEmpty()) {
			int cell = queue.poll();
			int x = cell % width;
			int z = cell / width;
			int[][] steps = { { x + 1, z }, { x - 1, z }, { x, z + 1 }, { x, z - 1 } };
			for (int[] step : steps) {
				if (step[0] < 0 || step[1] < 0 || step[0] >= width || step[1] >= depth)
					continue;
				int next = step[0] + step[1] * width;
				if (blocked[next] || outside[next])
					continue;
				outside[next] = true;
				queue.add(next);
			}
		}

		long[] interior = new long[width * depth];
		int count = 0;
		for (int cell = 0; cell < width * depth; cell++)
			if (!blocked[cell] && !outside[cell])
				interior[count++] = BlockPos.asLong(cell % width + minX - 1, 0, cell / width + minZ - 1);
		return Arrays.copyOf(interior, count);
	}
}
