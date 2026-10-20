package dev.timebreaker.content.ring;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import dev.timebreaker.TBBlocks;
import dev.timebreaker.content.dynamo.ChronalDynamoBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/**
 * Walks a ring of electromagnets lying flat on one Y level.
 * A valid ring is a single loop where every segment touches exactly two other segments
 * on its horizontal sides, so diagonal steps don't connect and circles need staircase corners.
 */
public final class RingScanner {
	public static final int MIN_SEGMENTS = 12;
	public static final int MAX_SEGMENTS = 1024;

	private RingScanner() {}

	public static RingScan scan(Level level, BlockPos start) {
		if (!level.isLoaded(start))
			return RingScan.failure(RingScan.Status.UNLOADED, null);
		if (!isSegment(level, start))
			return RingScan.failure(RingScan.Status.NO_RING, null);

		List<BlockPos> segments = new ArrayList<>();
		BlockPos previous = null;
		BlockPos current = start;
		do {
			List<BlockPos> neighbours = segmentNeighbours(level, current);
			if (neighbours == null)
				return RingScan.failure(RingScan.Status.UNLOADED, null);
			if (neighbours.size() < 2)
				return RingScan.failure(RingScan.Status.OPEN, current);
			if (neighbours.size() > 2)
				return RingScan.failure(RingScan.Status.BRANCHED, current);

			segments.add(current);
			if (segments.size() > MAX_SEGMENTS)
				return RingScan.failure(RingScan.Status.TOO_LARGE, null);

			BlockPos next = neighbours.get(0).equals(previous) ? neighbours.get(1) : neighbours.get(0);
			previous = current;
			current = next;
		} while (!current.equals(start));

		if (segments.size() < MIN_SEGMENTS)
			return RingScan.failure(RingScan.Status.TOO_SMALL, null);

		Set<BlockPos> dynamos = new HashSet<>();
		float totalField = 0;
		for (BlockPos segment : segments) {
			for (Direction side : Direction.values()) {
				BlockPos pos = segment.relative(side);
				if (!level.isLoaded(pos) || dynamos.contains(pos))
					continue;
				if (level.getBlockEntity(pos) instanceof ChronalDynamoBlockEntity dynamo) {
					dynamos.add(pos);
					totalField += dynamo.getFieldStrength();
				}
			}
		}

		return new RingScan(RingScan.Status.CLOSED, segments, diameter(segments), dynamos.size(), totalField, null);
	}

	/** Returns null when a neighbour sits in an unloaded chunk, so a half-loaded ring is never judged. */
	@Nullable
	private static List<BlockPos> segmentNeighbours(Level level, BlockPos pos) {
		List<BlockPos> neighbours = new ArrayList<>(2);
		for (Direction side : Direction.Plane.HORIZONTAL) {
			BlockPos neighbour = pos.relative(side);
			if (!level.isLoaded(neighbour))
				return null;
			if (isSegment(level, neighbour))
				neighbours.add(neighbour);
		}
		return neighbours;
	}

	private static boolean isSegment(Level level, BlockPos pos) {
		return level.getBlockState(pos).is(TBBlocks.ELECTROMAGNET.get());
	}

	private static int diameter(List<BlockPos> segments) {
		int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
		int minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
		for (BlockPos pos : segments) {
			minX = Math.min(minX, pos.getX());
			maxX = Math.max(maxX, pos.getX());
			minZ = Math.min(minZ, pos.getZ());
			maxZ = Math.max(maxZ, pos.getZ());
		}
		return Math.round((maxX - minX + 1 + maxZ - minZ + 1) / 2f);
	}
}
