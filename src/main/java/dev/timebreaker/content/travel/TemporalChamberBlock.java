package dev.timebreaker.content.travel;

import com.simibubi.create.content.equipment.wrench.IWrenchable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Placed inside an accelerator ring. Using it with an empty hand while the ring's beam
 * is at Day Zero sends the player there.
 */
public class TemporalChamberBlock extends Block implements IWrenchable {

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
}
