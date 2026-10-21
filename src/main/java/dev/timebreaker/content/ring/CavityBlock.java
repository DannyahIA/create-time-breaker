package dev.timebreaker.content.ring;

import java.util.List;

import com.simibubi.create.content.kinetics.base.KineticBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/**
 * Shape shared by the ring's cavities. The beam runs straight through along {@link #BEAM_AXIS}; a shaft drives the
 * cavity across it, either standing up (the shaft vertical, from above or below) or lying on its side ({@link
 * #SIDEWAYS}, the shaft horizontal). A wrench turns it between the two.
 */
public abstract class CavityBlock extends KineticBlock implements BeamConductor {
	public static final EnumProperty<Direction.Axis> BEAM_AXIS = BlockStateProperties.HORIZONTAL_AXIS;
	public static final BooleanProperty SIDEWAYS = BooleanProperty.create("sideways");

	protected CavityBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(BEAM_AXIS, Direction.Axis.X).setValue(SIDEWAYS, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(BEAM_AXIS, SIDEWAYS);
	}

	/** A cavity around a straight pipe on this axis, lying on its side if it went on from the side. */
	public BlockState encasing(Direction.Axis beamAxis, Direction clickedFace) {
		return defaultBlockState().setValue(BEAM_AXIS, beamAxis).setValue(SIDEWAYS, clickedFace.getAxis().isHorizontal());
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return encasing(BeamPipeBlock.placementAxis(context), context.getClickedFace());
	}

	/** The axis the shaft turns on: up and down, or across the beam when lying on its side. */
	public static Direction.Axis shaftAxis(BlockState state) {
		if (!state.getValue(SIDEWAYS))
			return Direction.Axis.Y;
		return state.getValue(BEAM_AXIS) == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
	}

	@Override
	public Direction.Axis getRotationAxis(BlockState state) {
		return shaftAxis(state);
	}

	@Override
	public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
		return face.getAxis() == shaftAxis(state);
	}

	@Override
	public BlockState rotate(BlockState state, Rotation rotation) {
		return switch (rotation) {
			case CLOCKWISE_90, COUNTERCLOCKWISE_90 ->
				state.setValue(BEAM_AXIS, state.getValue(BEAM_AXIS) == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X);
			default -> state;
		};
	}

	/** A wrench stands the cavity up or lays it down; the beam keeps running through it the same way. */
	@Override
	public BlockState getRotatedBlockState(BlockState originalState, Direction targetedFace) {
		return originalState.cycle(SIDEWAYS);
	}

	@Override
	public List<Direction> beamSides(BlockState state) {
		return BeamConductor.straight(state.getValue(BEAM_AXIS));
	}

	@Override
	public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
		return EncasedBeamPipeBlock.unencase(context, asItem().getDefaultInstance(), state.getValue(BEAM_AXIS));
	}
}
