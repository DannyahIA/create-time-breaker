package dev.timebreaker.content.ring;

import com.simibubi.create.foundation.block.IBE;

import dev.timebreaker.TBBlockEntityTypes;
import net.minecraft.world.level.block.entity.BlockEntityType;

/**
 * An RF cavity run 180° out of phase, as in an energy recovery linac: instead of pushing the beam, it takes energy
 * back out of it and turns it into rotational force at its shaft. Set how hard it pulls with the value on its side.
 * With the RF cavities turned down, this is what drains a black hole held in the ring's core.
 */
public class RecoveryCavityBlock extends CavityBlock implements IBE<RecoveryCavityBlockEntity> {

	public RecoveryCavityBlock(Properties properties) {
		super(properties);
	}

	@Override
	public Element element() {
		return Element.RECOVERY_CAVITY;
	}

	@Override
	public Class<RecoveryCavityBlockEntity> getBlockEntityClass() {
		return RecoveryCavityBlockEntity.class;
	}

	@Override
	public BlockEntityType<? extends RecoveryCavityBlockEntity> getBlockEntityType() {
		return TBBlockEntityTypes.RECOVERY_CAVITY.get();
	}
}
