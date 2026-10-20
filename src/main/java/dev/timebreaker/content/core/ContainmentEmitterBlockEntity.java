package dev.timebreaker.content.core;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public class ContainmentEmitterBlockEntity extends KineticBlockEntity {

	public ContainmentEmitterBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);
	}

	/** Field strength in RPM: the shaft speed, or nothing while the network is overstressed. */
	public float getStrength() {
		return isOverStressed() ? 0 : Math.abs(getSpeed());
	}
}
