package dev.timebreaker.content.ring;

import com.simibubi.create.foundation.block.IBE;

import dev.timebreaker.TBBlockEntityTypes;
import net.minecraft.world.level.block.entity.BlockEntityType;

/**
 * Radio-frequency cavity: the part of the ring that accelerates the beam, with the field its shaft's rotation drives.
 * See {@link CavityBlock} for how it sits on the ring.
 */
public class RFCavityBlock extends CavityBlock implements IBE<RFCavityBlockEntity> {

	public RFCavityBlock(Properties properties) {
		super(properties);
	}

	@Override
	public Element element() {
		return Element.RF_CAVITY;
	}

	@Override
	public Class<RFCavityBlockEntity> getBlockEntityClass() {
		return RFCavityBlockEntity.class;
	}

	@Override
	public BlockEntityType<? extends RFCavityBlockEntity> getBlockEntityType() {
		return TBBlockEntityTypes.RF_CAVITY.get();
	}
}
