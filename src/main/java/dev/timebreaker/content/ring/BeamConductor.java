package dev.timebreaker.content.ring;

import java.util.List;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** A block the beam can travel through. Every conductor has exactly two horizontal openings. */
public interface BeamConductor {

	enum Element {
		/** Straight glass pipe. */
		PIPE,
		/** Bends the beam 90 degrees. The only way to turn a corner. */
		DIPOLE,
		/** Focuses the beam. Long runs without one let it spread into the pipe walls. */
		QUADRUPOLE,
		/** Accelerates the beam with rotational force. */
		RF_CAVITY
	}

	/** The two horizontal sides the beam enters and leaves through. */
	List<Direction> beamSides(BlockState state);

	Element element();

	/** Openings of a straight piece lying along the given horizontal axis. */
	static List<Direction> straight(Direction.Axis axis) {
		return axis == Direction.Axis.X
			? List.of(Direction.WEST, Direction.EAST)
			: List.of(Direction.NORTH, Direction.SOUTH);
	}
}
