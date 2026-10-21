package dev.timebreaker.content.core;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.api.equipment.goggles.IProxyHoveringInformation;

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
 * Synthetic sapphire, the wall of a {@link Vessel}. Panes join into one window with Create's connected textures.
 * The core inside is out of reach behind the glass, and too close to the hole to touch, so the glass stands in for it:
 * used with an empty hand a pane works the core, and Goggles on a pane read the core's state.
 */
public class ContainmentGlassBlock extends TransparentBlock implements IProxyHoveringInformation {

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

	/** Goggles on a pane show the core inside. */
	@Override
	public BlockPos getInformationSource(Level level, BlockPos pos, BlockState state) {
		TemporalChamberBlockEntity core = sealedCore(level, pos);
		return core == null ? pos : core.getBlockPos();
	}

	/**
	 * The core whose sealed vessel this pane is part of, if any. The server knows each vessel's inside; a client only
	 * knows which cores are sealed in, so it takes the nearest one whose wall could reach this far.
	 */
	@Nullable
	private static TemporalChamberBlockEntity sealedCore(Level level, BlockPos wall) {
		int reach = Vessel.MAX_RADIUS + 1;
		ChunkPos min = new ChunkPos(wall.offset(-reach, 0, -reach));
		ChunkPos max = new ChunkPos(wall.offset(reach, 0, reach));
		TemporalChamberBlockEntity nearest = null;
		double nearestDistance = Double.MAX_VALUE;
		for (int x = min.x; x <= max.x; x++)
			for (int z = min.z; z <= max.z; z++) {
				if (!level.hasChunk(x, z))
					continue;
				for (BlockEntity blockEntity : level.getChunk(x, z).getBlockEntities().values()) {
					if (!(blockEntity instanceof TemporalChamberBlockEntity core))
						continue;
					Vessel vessel = core.getVessel();
					if (!level.isClientSide) {
						if (vessel.encloses(wall))
							return core;
						continue;
					}
					double distance = Math.sqrt(core.getBlockPos().distSqr(wall));
					if (vessel.sealed() && distance >= vessel.innerRadius() && distance <= reach * Math.sqrt(3) && distance < nearestDistance) {
						nearest = core;
						nearestDistance = distance;
					}
				}
			}
		return nearest;
	}
}
