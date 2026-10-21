package dev.timebreaker.content.ring;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import dev.timebreaker.content.ring.BeamConductor.Element;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Follows the beam through a ring of conductors. A piece of a ring has exactly two openings, so the walk
 * keeps leaving through the opening it didn't come in by. The ring is closed when that leads back to the start,
 * with each neighbour opening toward the piece before it. Pipes can bend anywhere, so rings can be round.
 */
public final class RingScanner {
	public static final int MIN_SEGMENTS = 12;
	public static final int MAX_SEGMENTS = 1024;
	/** Most segments the beam can travel without a quadrupole before it spreads into the pipe walls. */
	public static final int MAX_UNFOCUSED_RUN = 12;
	/** How far along the ring, in pieces, a dipole's field reaches to bend the beam. */
	public static final int DIPOLE_REACH = 2;

	private RingScanner() {}

	public static RingScan scan(Level level, BlockPos start) {
		return scan(level, start, level::isLoaded);
	}

	/** @param loaded which positions can be judged; a ring reaching anywhere else counts as unloaded */
	public static RingScan scan(BlockGetter level, BlockPos start, Predicate<BlockPos> loaded) {
		if (!loaded.test(start))
			return RingScan.failure(RingScan.Status.UNLOADED, null);
		BlockState startState = level.getBlockState(start);
		if (!(startState.getBlock() instanceof BeamConductor startConductor))
			return RingScan.failure(RingScan.Status.NO_RING, null);

		List<Direction> sides = startConductor.beamSides(startState);
		RingScan.Status shapeProblem = checkOpenings(sides);
		if (shapeProblem != null)
			return RingScan.failure(shapeProblem, start);

		List<BlockPos> segments = new ArrayList<>();
		List<Element> elements = new ArrayList<>();
		List<Boolean> bends = new ArrayList<>();
		BlockPos current = start;
		BeamConductor conductor = startConductor;
		Direction exit = sides.get(0);

		while (true) {
			segments.add(current);
			elements.add(conductor.element());
			bends.add(sides.get(0) != sides.get(1).getOpposite());
			if (segments.size() > MAX_SEGMENTS)
				return RingScan.failure(RingScan.Status.TOO_LARGE, null);

			BlockPos next = current.relative(exit);
			if (!loaded.test(next))
				return RingScan.failure(RingScan.Status.UNLOADED, null);
			BlockState nextState = level.getBlockState(next);
			Direction entry = exit.getOpposite();
			if (!(nextState.getBlock() instanceof BeamConductor nextConductor)
				|| !nextConductor.beamSides(nextState).contains(entry))
				return RingScan.failure(RingScan.Status.OPEN, next);
			if (next.equals(start))
				break;

			sides = nextConductor.beamSides(nextState);
			shapeProblem = checkOpenings(sides);
			if (shapeProblem != null)
				return RingScan.failure(shapeProblem, next);
			exit = sides.get(0) == entry ? sides.get(1) : sides.get(0);
			current = next;
			conductor = nextConductor;
		}

		if (segments.size() < MIN_SEGMENTS)
			return RingScan.failure(RingScan.Status.TOO_SMALL, null);

		for (BlockPos segment : segments)
			if (segment.getY() != start.getY())
				return RingScan.failure(RingScan.Status.NOT_FLAT, segment);

		BlockPos unbent = findUnbentSegment(segments, elements, bends);
		if (unbent != null)
			return RingScan.failure(RingScan.Status.UNBENT, unbent);

		BlockPos unfocused = findUnfocusedSegment(segments, elements);
		if (unfocused != null)
			return RingScan.failure(RingScan.Status.UNFOCUSED, unfocused);

		return measureCavities(level, segments, elements);
	}

	/** A ring piece must open on exactly two sides: more is a junction, fewer is a dead end. */
	private static RingScan.Status checkOpenings(List<Direction> sides) {
		if (sides.size() > 2)
			return RingScan.Status.BRANCHED;
		if (sides.size() < 2)
			return RingScan.Status.OPEN;
		return null;
	}

	/** Returns the first bend with no dipole within {@link #DIPOLE_REACH} pieces along the ring, or null. */
	private static BlockPos findUnbentSegment(List<BlockPos> segments, List<Element> elements, List<Boolean> bends) {
		int size = segments.size();
		for (int i = 0; i < size; i++) {
			if (!bends.get(i))
				continue;
			boolean covered = false;
			for (int offset = -DIPOLE_REACH; offset <= DIPOLE_REACH && !covered; offset++)
				covered = elements.get(Math.floorMod(i + offset, size)) == Element.DIPOLE;
			if (!covered)
				return segments.get(i);
		}
		return null;
	}

	/** Returns the middle of the longest run without a quadrupole if that run is too long, or null. */
	private static BlockPos findUnfocusedSegment(List<BlockPos> segments, List<Element> elements) {
		int size = segments.size();
		int firstQuad = elements.indexOf(Element.QUADRUPOLE);
		if (firstQuad < 0)
			return size > MAX_UNFOCUSED_RUN ? segments.get(size / 2) : null;

		// Walk once around the loop starting at a quadrupole, so runs that wrap past the end are counted whole.
		int run = 0;
		for (int step = 1; step <= size; step++) {
			int index = (firstQuad + step) % size;
			if (elements.get(index) == Element.QUADRUPOLE) {
				run = 0;
				continue;
			}
			if (++run > MAX_UNFOCUSED_RUN)
				return segments.get((index - MAX_UNFOCUSED_RUN / 2 + size) % size);
		}
		return null;
	}

	/**
	 * Cavities spinning the same way as most of the field push the beam; the others push against it.
	 * The whole ring is then scaled by phase sync: the slowest cavity's speed over the fastest.
	 */
	private static RingScan measureCavities(BlockGetter level, List<BlockPos> segments, List<Element> elements) {
		List<Float> fields = new ArrayList<>();
		for (int i = 0; i < segments.size(); i++)
			if (elements.get(i) == Element.RF_CAVITY && level.getBlockEntity(segments.get(i)) instanceof RFCavityBlockEntity cavity)
				fields.add(cavity.getField());

		float forward = 0, backward = 0;
		for (float field : fields) {
			if (field > 0)
				forward += field;
			else
				backward -= field;
		}
		boolean forwardWins = forward >= backward;
		float aligned = forwardWins ? forward : backward;
		float opposed = forwardWins ? backward : forward;

		int reversed = 0;
		float slowest = Float.MAX_VALUE, fastest = 0;
		for (float field : fields) {
			if (field != 0 && (field > 0) != forwardWins)
				reversed++;
			slowest = Math.min(slowest, Math.abs(field));
			fastest = Math.max(fastest, Math.abs(field));
		}
		float phaseSync = fastest > 0 ? slowest / fastest : 0;
		float totalField = Math.max(0, aligned - opposed) * phaseSync;

		return new RingScan(RingScan.Status.CLOSED, segments, diameter(segments), fields.size(), totalField,
			phaseSync, reversed, null, recoveryCavities(segments, elements), lightPorts(level, segments, elements));
	}

	private static List<BlockPos> recoveryCavities(List<BlockPos> segments, List<Element> elements) {
		List<BlockPos> found = new ArrayList<>();
		for (int i = 0; i < segments.size(); i++)
			if (elements.get(i) == Element.RECOVERY_CAVITY)
				found.add(segments.get(i));
		return found;
	}

	/** Light ports on the dipoles, off to the side of the ring and facing away from their dipole. */
	private static List<BlockPos> lightPorts(BlockGetter level, List<BlockPos> segments, List<Element> elements) {
		Set<BlockPos> ring = new HashSet<>(segments);
		List<BlockPos> found = new ArrayList<>();
		for (int i = 0; i < segments.size(); i++) {
			if (elements.get(i) != Element.DIPOLE)
				continue;
			for (Direction side : Direction.Plane.HORIZONTAL) {
				BlockPos port = segments.get(i).relative(side);
				if (!ring.contains(port) && LightPortBlock.opensAway(level.getBlockState(port), side))
					found.add(port);
			}
		}
		return found;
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
