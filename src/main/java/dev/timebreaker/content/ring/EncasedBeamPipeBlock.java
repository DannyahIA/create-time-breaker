package dev.timebreaker.content.ring;

import java.util.List;

import com.simibubi.create.content.equipment.wrench.IWrenchable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/**
 * A straight pipe inside a magnet housing; used for quadrupoles. Sneak-wrenching it takes the
 * housing off again and leaves the bare pipe behind, the way Create's encased shafts work.
 */
public class EncasedBeamPipeBlock extends Block implements BeamConductor, IWrenchable {
	public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;

	private final Element element;

	public EncasedBeamPipeBlock(Properties properties, Element element) {
		super(properties);
		this.element = element;
		registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.X));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(AXIS);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(AXIS, BeamPipeBlock.placementAxis(context));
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
		return element;
	}

	@Override
	public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
		return unencase(context, asItem().getDefaultInstance(), state.getValue(AXIS));
	}

	/** Swaps a straight encased piece back to a bare pipe and hands the housing back to the player. */
	static InteractionResult unencase(UseOnContext context, ItemStack housing, Direction.Axis axis) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		if (level.isClientSide)
			return InteractionResult.SUCCESS;
		level.setBlockAndUpdate(pos, BeamPipeBlock.bareAt(BeamConductor.straight(axis), level, pos));
		giveBack(context, housing);
		IWrenchable.playRemoveSound(level, pos);
		return InteractionResult.SUCCESS;
	}

	static void giveBack(UseOnContext context, ItemStack housing) {
		Player player = context.getPlayer();
		if (player != null && !player.isCreative())
			player.getInventory().placeItemBackInInventory(housing);
	}
}
