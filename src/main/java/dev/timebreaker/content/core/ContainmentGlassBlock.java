package dev.timebreaker.content.core;

import org.jetbrains.annotations.Nullable;

import dev.timebreaker.content.travel.TemporalChamberBlockEntity;
import dev.timebreaker.content.travel.TemporalTravel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Synthetic sapphire, the wall of a {@link Vessel}. Used with an empty hand, a pane of a sealed vessel works the core
 * inside it: the core itself is out of reach behind the glass, and too close to the hole to touch.
 */
public class ContainmentGlassBlock extends TransparentBlock {

	public ContainmentGlassBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
		// Only the server knows what each vessel encloses.
		if (level.isClientSide || !(player instanceof ServerPlayer serverPlayer))
			return InteractionResult.PASS;
		TemporalChamberBlockEntity core = sealedCore(level, pos);
		if (core == null)
			return InteractionResult.PASS;
		TemporalTravel.tryTravel(serverPlayer, core.getBlockPos());
		return InteractionResult.CONSUME;
	}

	/** The core whose sealed vessel this pane is part of, if any. */
	@Nullable
	private static TemporalChamberBlockEntity sealedCore(Level level, BlockPos wall) {
		int reach = Vessel.MAX_RADIUS + 1;
		ChunkPos min = new ChunkPos(wall.offset(-reach, 0, -reach));
		ChunkPos max = new ChunkPos(wall.offset(reach, 0, reach));
		for (int x = min.x; x <= max.x; x++)
			for (int z = min.z; z <= max.z; z++) {
				if (!level.hasChunk(x, z))
					continue;
				for (BlockEntity blockEntity : level.getChunk(x, z).getBlockEntities().values())
					if (blockEntity instanceof TemporalChamberBlockEntity core && core.getVessel().encloses(wall))
						return core;
			}
		return null;
	}
}
