package dev.timebreaker.content.rewind;

import com.simibubi.create.content.equipment.wrench.IWrenchable;

import dev.timebreaker.content.ring.ParticleInjectorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * Sits next to a particle injector. A rising redstone edge spends the injector's beam to rewind the area inside the
 * ring, or with a core holding a black hole, to jump through its wormhole. A wrench turns it to {@link #TRAVEL}: then a
 * jump sends the world around the core back instead, while the core's field and whoever stands in it stay. It doesn't
 * conduct redstone, so the lever that fires it never switches the injector on by accident.
 */
public class TemporalDischargerBlock extends Block implements IWrenchable {
	public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
	public static final BooleanProperty TRAVEL = BooleanProperty.create("travel");

	public TemporalDischargerBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(POWERED, false).setValue(TRAVEL, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(POWERED, TRAVEL);
	}

	/** A wrench switches between rewinding and travelling back. */
	@Override
	public BlockState getRotatedBlockState(BlockState originalState, Direction targetedFace) {
		return originalState.cycle(TRAVEL);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		// Placing it next to a live signal must not fire it.
		return defaultBlockState().setValue(POWERED, context.getLevel().hasNeighborSignal(context.getClickedPos()));
	}

	@Override
	public void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock, BlockPos neighborPos,
								boolean movedByPiston) {
		if (level.isClientSide)
			return;
		boolean powered = level.hasNeighborSignal(pos);
		if (powered == state.getValue(POWERED))
			return;
		level.setBlock(pos, state.setValue(POWERED, powered), Block.UPDATE_CLIENTS);
		if (powered)
			discharge(level, pos, state.getValue(TRAVEL));
	}

	private static void discharge(Level level, BlockPos pos, boolean travel) {
		for (Direction side : Direction.values()) {
			if (level.getBlockEntity(pos.relative(side)) instanceof ParticleInjectorBlockEntity injector) {
				injector.discharge(pos, travel);
				return;
			}
		}
		level.playSound(null, pos, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 1f, 0.8f);
	}
}
