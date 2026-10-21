package dev.timebreaker.content.rewind;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import com.simibubi.create.content.kinetics.base.IRotate;

import dev.timebreaker.TBTags;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Every block state in a {@link RewindRegion} at one moment, plus the data of its block entities.
 * States are stored as indices into a small palette, two bytes per block.
 */
public final class AreaSnapshot {
	// Neighbour updates and drops are skipped while restoring; neighbours get one update pass at the end.
	private static final int RESTORE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	private final long gameTime;
	private final BlockState[] palette;
	private final short[] states;
	private final Int2ObjectMap<CompoundTag> blockEntities;

	private AreaSnapshot(long gameTime, BlockState[] palette, short[] states, Int2ObjectMap<CompoundTag> blockEntities) {
		this.gameTime = gameTime;
		this.palette = palette;
		this.states = states;
		this.blockEntities = blockEntities;
	}

	public static AreaSnapshot capture(Level level, RewindRegion region, long gameTime) {
		Map<BlockState, Short> paletteIndex = new HashMap<>();
		List<BlockState> palette = new ArrayList<>();
		short[] states = new short[region.size()];
		Int2ObjectMap<CompoundTag> blockEntities = new Int2ObjectOpenHashMap<>();

		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int i = 0; i < states.length; i++) {
			region.setPos(i, pos);
			BlockState state = level.getBlockState(pos);
			states[i] = paletteIndex.computeIfAbsent(state, s -> {
				palette.add(s);
				return (short) (palette.size() - 1);
			});
			if (state.hasBlockEntity() && !isImmune(level, pos, state)) {
				BlockEntity blockEntity = level.getBlockEntity(pos);
				if (blockEntity != null)
					blockEntities.put(i, blockEntity.saveWithoutMetadata(level.registryAccess()));
			}
		}
		return new AreaSnapshot(gameTime, palette.toArray(BlockState[]::new), states, blockEntities);
	}

	/** Puts the region back the way it was. Returns how many blocks changed. */
	public int restore(Level level, RewindRegion region) {
		return restore(level, region, pos -> true);
	}

	/** Puts the part of the region that passes the filter back the way it was. Returns how many blocks changed. */
	public int restore(Level level, RewindRegion region, Predicate<BlockPos> within) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		List<BlockPos> changed = new ArrayList<>();

		for (int i = 0; i < states.length; i++) {
			region.setPos(i, pos);
			if (!within.test(pos))
				continue;
			BlockState target = palette[states[i]];
			BlockState current = level.getBlockState(pos);
			if (isImmune(level, pos, current) || isImmune(level, pos, target))
				continue;

			if (current != target) {
				level.setBlock(pos, target, RESTORE_FLAGS);
				changed.add(pos.immutable());
			}

			CompoundTag data = blockEntities.get(i);
			BlockEntity blockEntity = data == null ? null : level.getBlockEntity(pos);
			if (blockEntity != null) {
				blockEntity.loadWithComponents(data, level.registryAccess());
				blockEntity.setChanged();
				level.sendBlockUpdated(pos, target, target, Block.UPDATE_CLIENTS);
			}
		}

		for (BlockPos changedPos : changed)
			level.blockUpdated(changedPos, level.getBlockState(changedPos).getBlock());
		return changed.size();
	}

	/**
	 * Blocks a rewind never touches: the machine itself and anything tagged {@code timebreaker:rewind_immune},
	 * Create's rotating machinery (its kinetic networks can't be rebuilt from old data), and unbreakable blocks.
	 */
	public static boolean isImmune(Level level, BlockPos pos, BlockState state) {
		return state.is(TBTags.REWIND_IMMUNE)
			|| state.getBlock() instanceof IRotate
			|| state.getDestroySpeed(level, pos) < 0;
	}

	public long getGameTime() {
		return gameTime;
	}
}
