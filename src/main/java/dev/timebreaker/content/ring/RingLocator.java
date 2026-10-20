package dev.timebreaker.content.ring;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

/** Finds the accelerator ring enclosing a position. */
public final class RingLocator {
	/** How far around a position to look for the injector of a ring enclosing it. */
	private static final int SEARCH_RADIUS_CHUNKS = 10;

	private RingLocator() {}

	/** The injector of a closed ring around pos, searching only chunks that are already loaded. */
	@Nullable
	public static ParticleInjectorBlockEntity find(Level level, BlockPos pos) {
		int chunkX = pos.getX() >> 4;
		int chunkZ = pos.getZ() >> 4;
		for (int dx = -SEARCH_RADIUS_CHUNKS; dx <= SEARCH_RADIUS_CHUNKS; dx++) {
			for (int dz = -SEARCH_RADIUS_CHUNKS; dz <= SEARCH_RADIUS_CHUNKS; dz++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX + dx, chunkZ + dz);
				if (chunk == null)
					continue;
				for (BlockEntity blockEntity : chunk.getBlockEntities().values())
					if (blockEntity instanceof ParticleInjectorBlockEntity injector && injector.ringContains(pos))
						return injector;
			}
		}
		return null;
	}
}
