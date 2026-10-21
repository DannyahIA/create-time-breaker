package dev.timebreaker.content.ring;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/**
 * A beamline port on a dipole. Bending magnets are where a synchrotron's light comes out, and real ones have ports
 * leading it away tangentially to the experiments. Here the light of a hole being drained leaves through them: each port
 * lets the ring shed more of it, so more ports drain faster. It shines out along {@link #FACING}, away from its dipole.
 */
public class LightPortBlock extends HorizontalDirectionalBlock {
	public static final MapCodec<LightPortBlock> CODEC = simpleCodec(LightPortBlock::new);

	public LightPortBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
	}

	@Override
	protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	/** Placed against the side of a dipole, it faces away from it. */
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		Direction face = context.getClickedFace();
		return defaultBlockState().setValue(FACING, face.getAxis().isHorizontal() ? face : context.getHorizontalDirection().getOpposite());
	}

	/** Whether this is a port on the given side of a dipole, facing away from it. */
	public static boolean opensAway(BlockState state, Direction fromDipole) {
		return state.getBlock() instanceof LightPortBlock && state.getValue(FACING) == fromDipole;
	}
}
