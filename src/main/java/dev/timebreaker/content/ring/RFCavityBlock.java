package dev.timebreaker.content.ring;

import java.util.List;

import com.simibubi.create.content.kinetics.base.KineticBlock;
import com.simibubi.create.foundation.block.IBE;

import dev.timebreaker.TBBlockEntityTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/**
 * Radio-frequency cavity: the part of the ring that accelerates the beam. The beam runs straight through it
 * along {@link #BEAM_AXIS}, and a vertical shaft drives it from above or below.
 */
public class RFCavityBlock extends KineticBlock implements IBE<RFCavityBlockEntity>, BeamConductor {
	public static final EnumProperty<Direction.Axis> BEAM_AXIS = BlockStateProperties.HORIZONTAL_AXIS;

	public RFCavityBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(BEAM_AXIS, Direction.Axis.X));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(BEAM_AXIS);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(BEAM_AXIS, BeamPipeBlock.placementAxis(context));
	}

	@Override
	public BlockState rotate(BlockState state, Rotation rotation) {
		return switch (rotation) {
			case CLOCKWISE_90, COUNTERCLOCKWISE_90 ->
				state.setValue(BEAM_AXIS, state.getValue(BEAM_AXIS) == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X);
			default -> state;
		};
	}

	@Override
	public Direction.Axis getRotationAxis(BlockState state) {
		return Direction.Axis.Y;
	}

	@Override
	public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
		return face.getAxis() == Direction.Axis.Y;
	}

	@Override
	public List<Direction> beamSides(BlockState state) {
		return BeamConductor.straight(state.getValue(BEAM_AXIS));
	}

	@Override
	public Element element() {
		return Element.RF_CAVITY;
	}

	@Override
	public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
		return EncasedBeamPipeBlock.unencase(context, asItem().getDefaultInstance(), state.getValue(BEAM_AXIS));
	}

	@Override
	public Class<RFCavityBlockEntity> getBlockEntityClass() {
		return RFCavityBlockEntity.class;
	}

	@Override
	public BlockEntityType<? extends RFCavityBlockEntity> getBlockEntityType() {
		return TBBlockEntityTypes.RF_CAVITY.get();
	}
}
