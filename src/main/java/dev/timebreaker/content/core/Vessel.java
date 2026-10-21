package dev.timebreaker.content.core;

import java.util.ArrayDeque;

import org.jetbrains.annotations.Nullable;

import dev.timebreaker.TBTags;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/**
 * The vacuum vessel around a temporal core: a closed shell of {@link TBTags#VESSEL_WALLS} (containment glass, with
 * the emitters built into it). Sealed, the hole swallows the little air inside and is left in vacuum, with nothing
 * to accrete; without it, it feeds on the open air (see {@link BlackHole#accretionRate}). The shell is also what
 * keeps people out: inside, the hole pulls on everything, but outside the glass there is no air rushing in and
 * the walls hold.
 *
 * <p>Found by flooding outward from the core through everything that is not a wall. If the flood gets further than
 * {@link #MAX_RADIUS} from the core, the shell has a gap.
 *
 * @param state       whether there is a shell, and whether it holds
 * @param innerRadius distance from the core to the nearest wall, when sealed
 * @param interior    every block inside the shell, when sealed
 * @param leak        a block in or near the gap, when leaking
 * @param regulators  field regulators built into the wall, when sealed
 */
public record Vessel(State state, float innerRadius, LongSet interior, @Nullable BlockPos leak, LongSet regulators) {
	public static final int MAX_RADIUS = 16;

	public enum State {
		NONE,
		LEAKING,
		SEALED
	}

	public static final Vessel NONE = new Vessel(State.NONE, 0, LongSets.EMPTY_SET, null, LongSets.EMPTY_SET);

	public static Vessel scan(Level level, BlockPos core) {
		LongOpenHashSet interior = new LongOpenHashSet();
		LongOpenHashSet regulators = new LongOpenHashSet();
		Long2LongOpenHashMap cameFrom = new Long2LongOpenHashMap();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		interior.add(core.asLong());
		queue.add(core);
		double nearestWall = Double.POSITIVE_INFINITY;

		while (!queue.isEmpty()) {
			BlockPos pos = queue.poll();
			for (Direction side : Direction.values()) {
				BlockPos next = pos.relative(side);
				long key = next.asLong();
				if (interior.contains(key))
					continue;
				if (!level.isLoaded(next))
					return open(level, cameFrom, pos, nearestWall);
				if (isWall(level, next)) {
					nearestWall = Math.min(nearestWall, Math.sqrt(next.distSqr(core)));
					if (level.getBlockState(next).getBlock() instanceof FieldRegulatorBlock)
						regulators.add(key);
					continue;
				}
				if (chessboardDistance(next, core) > MAX_RADIUS)
					return open(level, cameFrom, pos, nearestWall);
				interior.add(key);
				cameFrom.put(key, pos.asLong());
				queue.add(next);
			}
		}
		return new Vessel(State.SEALED, (float) nearestWall - 0.5f, interior, null, regulators);
	}

	/**
	 * The flood got out through escape. Walking its path back toward the core, the gap is the first block with wall
	 * on two opposite sides, like a missing pane; failing that, the first block beside a wall. With no wall anywhere,
	 * there is no vessel at all.
	 */
	private static Vessel open(Level level, Long2LongOpenHashMap cameFrom, BlockPos escape, double nearestWall) {
		if (nearestWall == Double.POSITIVE_INFINITY)
			return NONE;
		BlockPos besideWall = null;
		long key = escape.asLong();
		while (true) {
			BlockPos pos = BlockPos.of(key);
			if (betweenWalls(level, pos))
				return leaking(pos);
			if (besideWall == null && besideWall(level, pos))
				besideWall = pos;
			if (!cameFrom.containsKey(key))
				return leaking(besideWall);
			key = cameFrom.get(key);
		}
	}

	private static Vessel leaking(@Nullable BlockPos leak) {
		return new Vessel(State.LEAKING, 0, LongSets.EMPTY_SET, leak, LongSets.EMPTY_SET);
	}

	private static boolean betweenWalls(Level level, BlockPos pos) {
		for (Direction.Axis axis : Direction.Axis.values())
			if (isWall(level, pos.relative(axis, 1)) && isWall(level, pos.relative(axis, -1)))
				return true;
		return false;
	}

	private static boolean besideWall(Level level, BlockPos pos) {
		for (Direction side : Direction.values())
			if (isWall(level, pos.relative(side)))
				return true;
		return false;
	}

	private static boolean isWall(Level level, BlockPos pos) {
		return level.getBlockState(pos).is(TBTags.VESSEL_WALLS);
	}

	private static int chessboardDistance(BlockPos a, BlockPos b) {
		return Math.max(Math.abs(a.getX() - b.getX()), Math.max(Math.abs(a.getY() - b.getY()), Math.abs(a.getZ() - b.getZ())));
	}

	public boolean sealed() {
		return state == State.SEALED;
	}

	public boolean contains(BlockPos pos) {
		return interior.contains(pos.asLong());
	}

	/** Whether the given wall block is part of this sealed shell: it borders the inside. */
	public boolean encloses(BlockPos wall) {
		if (!sealed())
			return false;
		for (Direction side : Direction.values())
			if (contains(wall.relative(side)))
				return true;
		return false;
	}

	/** Room the hole has before it reaches the shell. */
	public float room() {
		return sealed() ? innerRadius : Float.POSITIVE_INFINITY;
	}

	public float airDensity() {
		return sealed() ? BlackHole.VACUUM : BlackHole.OPEN_AIR;
	}
}
