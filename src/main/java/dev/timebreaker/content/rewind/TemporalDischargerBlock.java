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
 * Sits next to a particle injector. A rising redstone edge spends the injector's beam
 * to rewind the area inside the ring. It doesn't conduct redstone, so the lever that
 * fires it never switches the injector on by accident.
 */
public class TemporalDischargerBlock extends Block implements IWrenchable {
	public static final BooleanProperty POWERED = BlockStateProperties.POWERED;

	public TemporalDischargerBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(POWERED, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(POWERED);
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
			discharge(level, pos);
	}

	private static void discharge(Level level, BlockPos pos) {
		for (Direction side : Direction.values()) {
			if (level.getBlockEntity(pos.relative(side)) instanceof ParticleInjectorBlockEntity injector) {
				injector.discharge(pos);
				return;
			}
		}
		level.playSound(null, pos, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 1f, 0.8f);
	}
}
