package dev.timebreaker.content.travel;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.block.IBE;

import dev.timebreaker.TBBlockEntityTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The core of a ring, placed inside it. It charges while the beam runs; using it with an empty hand
 * once it is charged and the beam is at Day Zero sends the player there.
 */
public class TemporalChamberBlock extends Block implements IBE<TemporalChamberBlockEntity>, IWrenchable {

	public TemporalChamberBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
		if (level.isClientSide)
			return InteractionResult.SUCCESS;
		if (player instanceof ServerPlayer serverPlayer)
			TemporalTravel.tryTravel(serverPlayer, pos);
		return InteractionResult.CONSUME;
	}

	@Override
	public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
		IBE.onRemove(state, level, pos, newState);
	}

	@Override
	public Class<TemporalChamberBlockEntity> getBlockEntityClass() {
		return TemporalChamberBlockEntity.class;
	}

	@Override
	public BlockEntityType<? extends TemporalChamberBlockEntity> getBlockEntityType() {
		return TBBlockEntityTypes.TEMPORAL_CHAMBER.get();
	}
}
