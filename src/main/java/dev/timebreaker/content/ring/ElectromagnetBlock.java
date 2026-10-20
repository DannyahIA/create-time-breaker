package dev.timebreaker.content.ring;

import com.simibubi.create.content.equipment.wrench.IWrenchable;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * One segment of an accelerator ring. Segments are passive: the particle injector
 * walks the ring and switches {@link #ACTIVE} on every segment once the ring is closed and powered.
 */
public class ElectromagnetBlock extends Block implements IWrenchable {
	public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

	public ElectromagnetBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(ACTIVE, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(ACTIVE);
	}

	public static int getLightLevel(BlockState state) {
		return state.getValue(ACTIVE) ? 10 : 0;
	}
}
