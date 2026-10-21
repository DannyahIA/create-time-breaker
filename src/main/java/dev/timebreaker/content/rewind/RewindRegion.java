package dev.timebreaker.content.rewind;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

/**
 * A volume that can be recorded and rewound, as a list of block positions. Two shapes:
 * <ul>
 *   <li>a ring's: every column strictly inside the ring, from half the ring's diameter below it to half its diameter
 *       above it. The ring's own columns are left out, so the machine never rewinds itself;</li>
 *   <li>a ball, for a core's temporal field.</li>
 * </ul>
 */
public final class RewindRegion {
	public static final int MIN_HALF_HEIGHT = 4;
	public static final int MAX_HALF_HEIGHT = 16;
	/** Keeps ten snapshots of the largest region around 5 MB. */
	public static final int MAX_VOLUME = 64 * 64 * 64;

	private final long[] positions;
	private final int columnCount;
	private final Set<Long> chunks = new HashSet<>();

	private RewindRegion(long[] positions, int columnCount) {
		this.positions = positions;
		this.columnCount = columnCount;
		for (long position : positions)
			chunks.add(ChunkPos.asLong(BlockPos.getX(position) >> 4, BlockPos.getZ(position) >> 4));
	}

	/** Returns null when the ring encloses nothing or the region would be too large to record. */
	@Nullable
	public static RewindRegion fromRing(Level level, List<BlockPos> segments, int diameter) {
		if (segments.isEmpty())
			return null;
		long[] interior = interiorColumns(segments);
		if (interior.length == 0)
			return null;

		int ringY = segments.get(0).getY();
		int halfHeight = Mth.clamp(diameter / 2, MIN_HALF_HEIGHT, MAX_HALF_HEIGHT);
		while (halfHeight > MIN_HALF_HEIGHT && (long) interior.length * (2 * halfHeight + 1) > MAX_VOLUME)
			halfHeight--;
		if ((long) interior.length * (2 * halfHeight + 1) > MAX_VOLUME)
			return null;

		int minY = Math.max(level.getMinBuildHeight(), ringY - halfHeight);
		int maxY = Math.min(level.getMaxBuildHeight() - 1, ringY + halfHeight);
		int height = maxY - minY + 1;
		long[] positions = new long[interior.length * height];
		for (int i = 0; i < positions.length; i++) {
			long column = interior[i / height];
			positions[i] = BlockPos.asLong(BlockPos.getX(column), minY + i % height, BlockPos.getZ(column));
		}
		return new RewindRegion(positions, interior.length);
	}

	/** Every block within radius of center, inside the build height. Null if it would be too large to record. */
	@Nullable
	public static RewindRegion sphere(Level level, BlockPos center, int radius) {
		if (radius < 0 || 4 / 3.0 * Math.PI * radius * radius * radius > MAX_VOLUME)
			return null;
		long[] positions = new long[(2 * radius + 1) * (2 * radius + 1) * (2 * radius + 1)];
		Set<Long> columns = new HashSet<>();
		int count = 0;
		for (int dx = -radius; dx <= radius; dx++)
			for (int dz = -radius; dz <= radius; dz++)
				for (int dy = -radius; dy <= radius; dy++) {
					int y = center.getY() + dy;
					if (dx * dx + dy * dy + dz * dz > radius * radius || y < level.getMinBuildHeight() || y >= level.getMaxBuildHeight())
						continue;
					positions[count++] = BlockPos.asLong(center.getX() + dx, y, center.getZ() + dz);
					columns.add(BlockPos.asLong(center.getX() + dx, 0, center.getZ() + dz));
				}
		return new RewindRegion(Arrays.copyOf(positions, count), columns.size());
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

	public int size() {
		return positions.length;
	}

	public int columnCount() {
		return columnCount;
	}

	public void setPos(int index, BlockPos.MutableBlockPos pos) {
		pos.set(positions[index]);
	}

	public boolean isLoaded(Level level) {
		for (long chunk : chunks)
			if (!level.hasChunk(ChunkPos.getX(chunk), ChunkPos.getZ(chunk)))
				return false;
		return true;
	}
}
