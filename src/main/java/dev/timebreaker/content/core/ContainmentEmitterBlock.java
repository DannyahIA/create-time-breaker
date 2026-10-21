package dev.timebreaker.content.core;

import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.foundation.block.IBE;

import dev.timebreaker.TBBlockEntityTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Fires a beam of electrons into a temporal core's black hole. The beam keeps the hole charged, topping up what it
 * loses to pair production, and pushes on that charge; a black hole can only be held electromagnetically, and only
 * if the forces balance, so emitters work in opposite pairs around the core. Built into a vacuum vessel, they are
 * part of its wall. Like Create's motor, {@link #FACING} is the side with the shaft; the beam leaves through the
 * other side.
 */
public class ContainmentEmitterBlock extends DirectionalKineticBlock implements IBE<ContainmentEmitterBlockEntity> {

	public ContainmentEmitterBlock(Properties properties) {
		super(properties);
	}

	/** The side the field leaves through, which has to face the core. */
	public static Direction emitting(BlockState state) {
		return state.getValue(FACING).getOpposite();
	}

	@Override
	public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
		return face == state.getValue(FACING);
	}

	@Override
	public Direction.Axis getRotationAxis(BlockState state) {
		return state.getValue(FACING).getAxis();
	}

	@Override
	public Class<ContainmentEmitterBlockEntity> getBlockEntityClass() {
		return ContainmentEmitterBlockEntity.class;
	}

	@Override
	public BlockEntityType<? extends ContainmentEmitterBlockEntity> getBlockEntityType() {
		return TBBlockEntityTypes.CONTAINMENT_EMITTER.get();
	}
}
