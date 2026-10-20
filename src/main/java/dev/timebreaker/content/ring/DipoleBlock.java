package dev.timebreaker.content.ring;

import java.util.List;

import com.simibubi.create.content.equipment.wrench.IWrenchable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

/**
 * Bending magnet: the corner piece of a ring. It opens toward {@link #FACING} and the side clockwise from it,
 * so the four facings cover the four corners. Wrenching the top turns it to the next corner.
 */
public class DipoleBlock extends Block implements BeamConductor, IWrenchable {
	public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

	public DipoleBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		Direction look = context.getHorizontalDirection();

		// Best case: two pieces already point at this spot from perpendicular sides.
		for (Direction side : Direction.Plane.HORIZONTAL)
			if (pointsHere(level, pos, side) && pointsHere(level, pos, side.getClockWise()))
				return withCorner(side, side.getClockWise());

		// One piece points here: bend away from it, toward where the player is looking if that is perpendicular.
		for (Direction side : Direction.Plane.HORIZONTAL)
			if (pointsHere(level, pos, side))
				return withCorner(side, look.getAxis() != side.getAxis() ? look : side.getClockWise());

		return withCorner(look, look.getClockWise());
	}

	private BlockState withCorner(Direction a, Direction b) {
		return defaultBlockState().setValue(FACING, cornerFacing(a, b));
	}

	/** The facing whose corner opens toward both perpendicular sides a and b. */
	static Direction cornerFacing(Direction a, Direction b) {
		return a.getClockWise() == b ? a : b;
	}

	private static boolean pointsHere(Level level, BlockPos pos, Direction side) {
		BlockState neighbour = level.getBlockState(pos.relative(side));
		return neighbour.getBlock() instanceof BeamConductor conductor
			&& conductor.beamSides(neighbour).contains(side.getOpposite());
	}

	@Override
	public BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	public BlockState mirror(BlockState state, Mirror mirror) {
		Direction facing = state.getValue(FACING);
		return state.setValue(FACING, cornerFacing(mirror.mirror(facing), mirror.mirror(facing.getClockWise())));
	}

	@Override
	public List<Direction> beamSides(BlockState state) {
		Direction facing = state.getValue(FACING);
		return List.of(facing, facing.getClockWise());
	}

	@Override
	public Element element() {
		return Element.DIPOLE;
	}
}
