package dev.timebreaker.content.core;

import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.foundation.block.IBE;

import dev.timebreaker.TBBlockEntityTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Holds the reference clock a core's temporal field is measured against ({@link FieldClock}). Built into the wall of a
 * vacuum vessel, it lets the field, and the hoops that mark it, reach as far as its clock can tell time dilation.
 * The clock needs the shaft at its back turning to keep running. Use a clock on it to fit it; sneak with an empty
 * hand to take it out.
 */
public class FieldRegulatorBlock extends DirectionalKineticBlock implements IBE<FieldRegulatorBlockEntity> {

	public FieldRegulatorBlock(Properties properties) {
		super(properties);
	}

	@Override
	public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
		return face == state.getValue(FACING);
	}

	@Override
	public Direction.Axis getRotationAxis(BlockState state) {
		return state.getValue(FACING).getAxis();
	}

	@Override
	protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
											  InteractionHand hand, BlockHitResult hitResult) {
		if (!(stack.getItem() instanceof FieldClockItem clockItem))
			return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
		if (level.isClientSide)
			return ItemInteractionResult.SUCCESS;
		withBlockEntityDo(level, pos, regulator -> {
			FieldClock previous = regulator.install(clockItem.clock);
			if (!player.isCreative())
				stack.shrink(1);
			giveBack(player, previous);
		});
		return ItemInteractionResult.SUCCESS;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
		if (!player.isShiftKeyDown())
			return InteractionResult.PASS;
		if (level.isClientSide)
			return InteractionResult.SUCCESS;
		withBlockEntityDo(level, pos, regulator -> giveBack(player, regulator.install(FieldClock.INTERNAL)));
		return InteractionResult.SUCCESS;
	}

	private static void giveBack(Player player, FieldClock clock) {
		ItemStack stack = FieldClockItem.stackOf(clock);
		if (!stack.isEmpty() && !player.getInventory().add(stack))
			player.drop(stack, false);
	}

	@Override
	public Class<FieldRegulatorBlockEntity> getBlockEntityClass() {
		return FieldRegulatorBlockEntity.class;
	}

	@Override
	public BlockEntityType<? extends FieldRegulatorBlockEntity> getBlockEntityType() {
		return TBBlockEntityTypes.FIELD_REGULATOR.get();
	}
}
