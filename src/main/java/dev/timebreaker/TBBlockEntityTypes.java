package dev.timebreaker;

import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.OrientedRotatingVisual;
import com.simibubi.create.content.kinetics.base.ShaftRenderer;
import com.simibubi.create.content.kinetics.base.SingleAxisRotatingVisual;
import com.simibubi.create.foundation.data.CreateRegistrate;
import com.tterrag.registrate.util.entry.BlockEntityEntry;

import dev.timebreaker.content.core.ContainmentEmitterBlockEntity;
import dev.timebreaker.content.core.FieldRegulatorBlockEntity;
import dev.timebreaker.content.core.HalfShaftRenderer;
import dev.timebreaker.content.ring.ParticleInjectorBlockEntity;
import dev.timebreaker.content.ring.ParticleInjectorRenderer;
import dev.timebreaker.content.ring.RFCavityBlockEntity;
import dev.timebreaker.content.ring.RecoveryCavityBlockEntity;
import dev.timebreaker.content.travel.TemporalChamberBlockEntity;
import dev.timebreaker.content.travel.TemporalChamberRenderer;

public class TBBlockEntityTypes {
	private static final CreateRegistrate REGISTRATE = TimeBreaker.REGISTRATE;

	public static final BlockEntityEntry<RFCavityBlockEntity> RF_CAVITY = REGISTRATE
		.blockEntity("rf_cavity", RFCavityBlockEntity::new)
		.visual(() -> SingleAxisRotatingVisual::shaft, false)
		.validBlocks(TBBlocks.RF_CAVITY)
		.renderer(() -> ShaftRenderer::new)
		.register();

	public static final BlockEntityEntry<RecoveryCavityBlockEntity> RECOVERY_CAVITY = REGISTRATE
		.blockEntity("recovery_cavity", RecoveryCavityBlockEntity::new)
		.visual(() -> SingleAxisRotatingVisual::shaft, false)
		.validBlocks(TBBlocks.RECOVERY_CAVITY)
		.renderer(() -> ShaftRenderer::new)
		.register();

	public static final BlockEntityEntry<ParticleInjectorBlockEntity> PARTICLE_INJECTOR = REGISTRATE
		.blockEntity("particle_injector", ParticleInjectorBlockEntity::new)
		.validBlocks(TBBlocks.PARTICLE_INJECTOR)
		.renderer(() -> ParticleInjectorRenderer::new)
		.register();

	public static final BlockEntityEntry<TemporalChamberBlockEntity> TEMPORAL_CHAMBER = REGISTRATE
		.blockEntity("temporal_chamber", TemporalChamberBlockEntity::new)
		.validBlocks(TBBlocks.TEMPORAL_CHAMBER)
		.renderer(() -> TemporalChamberRenderer::new)
		.register();

	public static final BlockEntityEntry<ContainmentEmitterBlockEntity> CONTAINMENT_EMITTER = REGISTRATE
		.blockEntity("containment_emitter", ContainmentEmitterBlockEntity::new)
		.visual(() -> OrientedRotatingVisual.of(AllPartialModels.SHAFT_HALF), false)
		.validBlocks(TBBlocks.CONTAINMENT_EMITTER)
		.renderer(() -> HalfShaftRenderer::new)
		.register();

	public static final BlockEntityEntry<FieldRegulatorBlockEntity> FIELD_REGULATOR = REGISTRATE
		.blockEntity("field_regulator", FieldRegulatorBlockEntity::new)
		.visual(() -> OrientedRotatingVisual.of(AllPartialModels.SHAFT_HALF), false)
		.validBlocks(TBBlocks.FIELD_REGULATOR)
		.renderer(() -> HalfShaftRenderer::new)
		.register();

	public static void register() {}
}
