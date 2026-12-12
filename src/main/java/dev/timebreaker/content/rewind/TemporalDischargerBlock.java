package dev.timebreaker.content.rewind;

import com.simibubi.create.content.equipment.wrench.IWrenchable;

import dev.timebreaker.content.ring.ParticleInjectorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/**
 * Sits next to a particle injector. A rising redstone edge spends the injector's beam to rewind the area inside the
 * ring, or with a core holding a black hole, to jump through its wormhole. A wrench turns it from one {@link Mode} to
 * the next. It doesn't conduct redstone, so the lever that fires it never switches the injector on by accident.
 */
public class TemporalDischargerBlock extends Block implements IWrenchable {
	public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
	public static final EnumProperty<Mode> MODE = EnumProperty.create("mode", Mode.class);

	/** What a discharge does. The crystal on top shows it. */
	public enum Mode implements StringRepresentable {
		/** Violet: the area inside the ring, or the core's field, goes back. */
		REWIND,
		/** Blue: the world around the core goes back, while its field and whoever stands in it stay. */
		TRAVEL,
		/** Gold, like the first sunrise: the core's whole field folds over to Day Zero, or from Day Zero back home. */
		DAY_ZERO;

		@Override
		public String getSerializedName() {
			return name().toLowerCase();
		}
	}

	public TemporalDischargerBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(POWERED, false).setValue(MODE, Mode.REWIND));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(POWERED, MODE);
	}

	/** A wrench turns it to the next mode. */
	@Override
	public BlockState getRotatedBlockState(BlockState originalState, Direction targetedFace) {
		return originalState.cycle(MODE);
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
			discharge(level, pos, state.getValue(MODE));
	}

	private static void discharge(Level level, BlockPos pos, Mode mode) {
		for (Direction side : Direction.values()) {
			if (level.getBlockEntity(pos.relative(side)) instanceof ParticleInjectorBlockEntity injector) {
				injector.discharge(pos, mode);
				return;
			}
		}
		level.playSound(null, pos, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 1f, 0.8f);
	}
}
