package dev.timebreaker;

import com.simibubi.create.content.kinetics.base.ShaftRenderer;
import com.simibubi.create.content.kinetics.base.SingleAxisRotatingVisual;
import com.simibubi.create.foundation.data.CreateRegistrate;
import com.tterrag.registrate.util.entry.BlockEntityEntry;

import dev.timebreaker.content.dynamo.ChronalDynamoBlockEntity;
import dev.timebreaker.content.ring.ParticleInjectorBlockEntity;

public class TBBlockEntityTypes {
	private static final CreateRegistrate REGISTRATE = TimeBreaker.REGISTRATE;

	public static final BlockEntityEntry<ChronalDynamoBlockEntity> CHRONAL_DYNAMO = REGISTRATE
		.blockEntity("chronal_dynamo", ChronalDynamoBlockEntity::new)
		.visual(() -> SingleAxisRotatingVisual::shaft, false)
		.validBlocks(TBBlocks.CHRONAL_DYNAMO)
		.renderer(() -> ShaftRenderer::new)
		.register();

	public static final BlockEntityEntry<ParticleInjectorBlockEntity> PARTICLE_INJECTOR = REGISTRATE
		.blockEntity("particle_injector", ParticleInjectorBlockEntity::new)
		.validBlocks(TBBlocks.PARTICLE_INJECTOR)
		.register();

	public static void register() {}
}
