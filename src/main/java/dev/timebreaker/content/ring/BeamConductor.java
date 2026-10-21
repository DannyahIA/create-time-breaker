package dev.timebreaker.content.ring;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;

/** A block the beam can travel through. A piece of a working ring has exactly two openings. */
public interface BeamConductor {

	enum Element {
		/** Vacuum pipe that connects to its neighbours like Create's fluid pipes. */
		PIPE,
		/** Bending magnet. Every bend in the ring needs one close by. */
		DIPOLE,
		/** Focuses the beam. Long runs without one let it spread into the pipe walls. */
		QUADRUPOLE,
		/** Accelerates the beam with rotational force. */
		RF_CAVITY,
		/** Takes energy back out of the beam as rotational force. */
		RECOVERY_CAVITY
	}

	/** The sides the beam can enter or leave through. */
	List<Direction> beamSides(BlockState state);

	Element element();

	/** Openings of a straight piece lying along the given horizontal axis. */
	static List<Direction> straight(Direction.Axis axis) {
		return axis == Direction.Axis.X
			? List.of(Direction.WEST, Direction.EAST)
			: List.of(Direction.NORTH, Direction.SOUTH);
	}

	/** Openings of a piece that stores one boolean per side, like pipes and dipoles. */
	static List<Direction> openSides(BlockState state) {
		List<Direction> sides = new ArrayList<>(2);
		for (Direction side : Direction.values())
			if (state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side)))
				sides.add(side);
		return sides;
	}

	/** The horizontal axis a piece runs straight along, or null if it bends, branches or goes vertical. */
	static Direction.Axis straightHorizontalAxis(List<Direction> sides) {
		if (sides.size() != 2 || sides.get(0) != sides.get(1).getOpposite() || sides.get(0).getAxis().isVertical())
			return null;
		return sides.get(0).getAxis();
	}
}
