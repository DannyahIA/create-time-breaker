package dev.timebreaker.content.ring;

import java.util.List;
import java.util.function.Predicate;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.placement.PoleHelper;

import dev.timebreaker.TBBlocks;
import net.createmod.catnip.placement.IPlacementHelper;
import net.createmod.catnip.placement.PlacementHelpers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Straight glass pipe the beam runs through. Pipes never turn; corners need a dipole.
 * Using a quadrupole or RF cavity on a pipe encases it, like casing on a shaft.
 */
public class BeamPipeBlock extends Block implements BeamConductor, IWrenchable {
	public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;

	private static final VoxelShape SHAPE_X = Block.box(0, 4, 4, 16, 12, 12);
	private static final VoxelShape SHAPE_Z = Block.box(4, 4, 0, 12, 12, 16);

	public static final int PLACEMENT_HELPER = PlacementHelpers.register(new PlacementHelper());

	public BeamPipeBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.X));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(AXIS);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(AXIS, placementAxis(context));
	}

	/** Continues a conductor the player clicked on; otherwise runs along the direction the player faces. */
	public static Direction.Axis placementAxis(BlockPlaceContext context) {
		Direction face = context.getClickedFace();
		if (face.getAxis().isHorizontal()) {
			BlockPos against = context.getClickedPos().relative(face.getOpposite());
			BlockState clicked = context.getLevel().getBlockState(against);
			if (clicked.getBlock() instanceof BeamConductor conductor && conductor.beamSides(clicked).contains(face))
				return face.getAxis();
		}
		return context.getHorizontalDirection().getAxis();
	}

	@Override
	public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return state.getValue(AXIS) == Direction.Axis.X ? SHAPE_X : SHAPE_Z;
	}

	@Override
	public BlockState rotate(BlockState state, Rotation rotation) {
		return switch (rotation) {
			case CLOCKWISE_90, COUNTERCLOCKWISE_90 ->
				state.setValue(AXIS, state.getValue(AXIS) == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X);
			default -> state;
		};
	}

	@Override
	public List<Direction> beamSides(BlockState state) {
		return BeamConductor.straight(state.getValue(AXIS));
	}

	@Override
	public Element element() {
		return Element.PIPE;
	}

	@Override
	protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
											  InteractionHand hand, BlockHitResult hitResult) {
		if (player.isShiftKeyDown() || !player.mayBuild())
			return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;

		BlockState encased = encasedState(stack, state);
		if (encased != null) {
			if (!level.isClientSide) {
				level.setBlockAndUpdate(pos, encased);
				level.playSound(null, pos, SoundEvents.NETHERITE_BLOCK_PLACE, SoundSource.BLOCKS, 0.75f, 1.2f);
				if (!player.isCreative())
					stack.shrink(1);
			}
			return ItemInteractionResult.sidedSuccess(level.isClientSide);
		}

		IPlacementHelper helper = PlacementHelpers.get(PLACEMENT_HELPER);
		if (helper.matchesItem(stack))
			return helper.getOffset(player, level, state, pos, hitResult)
				.placeInWorld(level, (BlockItem) stack.getItem(), player, hand, hitResult);

		return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
	}

	/** The encased version of this pipe for the held item, or null if the item doesn't encase pipes. */
	public static BlockState encasedState(ItemStack stack, BlockState pipe) {
		Direction.Axis axis = pipe.getValue(AXIS);
		if (TBBlocks.QUADRUPOLE.isIn(stack))
			return TBBlocks.QUADRUPOLE.getDefaultState().setValue(EncasedBeamPipeBlock.AXIS, axis);
		if (TBBlocks.RF_CAVITY.isIn(stack))
			return TBBlocks.RF_CAVITY.getDefaultState().setValue(RFCavityBlock.BEAM_AXIS, axis);
		return null;
	}

	/** Extends straight runs of pipe along their axis, like Create's shafts. */
	private static class PlacementHelper extends PoleHelper<Direction.Axis> {
		private PlacementHelper() {
			super(state -> state.hasProperty(AXIS) && state.getBlock() instanceof BeamConductor, state -> state.getValue(AXIS), AXIS);
		}

		@Override
		public Predicate<ItemStack> getItemPredicate() {
			return TBBlocks.BEAM_PIPE::isIn;
		}
	}
}
