package dev.timebreaker.content.dynamo;

import com.simibubi.create.content.kinetics.base.AbstractEncasedShaftBlock;
import com.simibubi.create.foundation.block.IBE;

import dev.timebreaker.TBBlockEntityTypes;
import net.minecraft.world.level.block.entity.BlockEntityType;

/**
 * Encased shaft that turns rotational force into a chronal field.
 * Dynamos sit around an accelerator ring and power the electromagnets next to them.
 */
public class ChronalDynamoBlock extends AbstractEncasedShaftBlock implements IBE<ChronalDynamoBlockEntity> {

	public ChronalDynamoBlock(Properties properties) {
		super(properties);
	}

	@Override
	public Class<ChronalDynamoBlockEntity> getBlockEntityClass() {
		return ChronalDynamoBlockEntity.class;
	}

	@Override
	public BlockEntityType<? extends ChronalDynamoBlockEntity> getBlockEntityType() {
		return TBBlockEntityTypes.CHRONAL_DYNAMO.get();
	}
}
