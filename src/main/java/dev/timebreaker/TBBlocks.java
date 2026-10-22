package dev.timebreaker;

import static com.simibubi.create.api.behaviour.display.DisplaySource.displaySource;

import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.foundation.data.CreateRegistrate;
import com.simibubi.create.foundation.block.connected.SimpleCTBehaviour;
import com.simibubi.create.foundation.data.SharedProperties;
import com.tterrag.registrate.util.entry.BlockEntry;

import dev.timebreaker.content.core.ContainmentEmitterBlock;
import dev.timebreaker.content.core.ContainmentGlassBlock;
import dev.timebreaker.content.core.FieldRegulatorBlock;
import dev.timebreaker.content.rewind.TemporalDischargerBlock;
import dev.timebreaker.content.ring.BeamConductor;
import dev.timebreaker.content.ring.BeamPipeBlock;
import dev.timebreaker.content.ring.DipoleBlock;
import dev.timebreaker.content.ring.EncasedBeamPipeBlock;
import dev.timebreaker.content.ring.ParticleInjectorBlock;
import dev.timebreaker.content.ring.LightPortBlock;
import dev.timebreaker.content.ring.RFCavityBlock;
import dev.timebreaker.content.ring.RecoveryCavityBlock;
import dev.timebreaker.content.ring.RecoveryCavityBlockEntity;
import dev.timebreaker.content.travel.TemporalChamberBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.MapColor;

public class TBBlocks {
	private static final CreateRegistrate REGISTRATE = TimeBreaker.REGISTRATE;

	// Stress impact per RPM, same scale as Create's own consumers (millstone 4, crushing wheel 8).
	public static final double RF_CAVITY_IMPACT = 8.0;
	public static final double CONTAINMENT_EMITTER_IMPACT = 4.0;
	public static final double FIELD_REGULATOR_IMPACT = 2.0;

	public static final BlockEntry<BeamPipeBlock> BEAM_PIPE =
		REGISTRATE.block("beam_pipe", BeamPipeBlock::new)
			.initialProperties(SharedProperties::copperMetal)
			.properties(p -> p.mapColor(MapColor.COLOR_ORANGE)
				.noOcclusion())
			.item()
			.build()
			.register();

	public static final BlockEntry<DipoleBlock> DIPOLE =
		REGISTRATE.block("dipole", DipoleBlock::new)
			.initialProperties(SharedProperties::copperMetal)
			.properties(p -> p.mapColor(MapColor.COLOR_ORANGE))
			.item()
			.build()
			.register();

	public static final BlockEntry<EncasedBeamPipeBlock> QUADRUPOLE =
		REGISTRATE.block("quadrupole", p -> new EncasedBeamPipeBlock(p, BeamConductor.Element.QUADRUPOLE))
			.initialProperties(SharedProperties::stone)
			.properties(p -> p.mapColor(MapColor.STONE))
			.item()
			.build()
			.register();

	public static final BlockEntry<RFCavityBlock> RF_CAVITY =
		REGISTRATE.block("rf_cavity", RFCavityBlock::new)
			.initialProperties(SharedProperties::softMetal)
			.properties(p -> p.mapColor(MapColor.TERRACOTTA_YELLOW)
				.noOcclusion())
			.onRegister(block -> BlockStressValues.IMPACTS.register(block, () -> RF_CAVITY_IMPACT))
			.item()
			.build()
			.register();

	public static final BlockEntry<RecoveryCavityBlock> RECOVERY_CAVITY =
		REGISTRATE.block("recovery_cavity", RecoveryCavityBlock::new)
			.initialProperties(SharedProperties::softMetal)
			.properties(p -> p.mapColor(MapColor.COLOR_CYAN)
				.noOcclusion())
			.onRegister(block -> BlockStressValues.CAPACITIES.register(block, () -> RecoveryCavityBlockEntity.CAPACITY_PER_RPM))
			.item()
			.build()
			.register();

	public static final BlockEntry<LightPortBlock> LIGHT_PORT =
		REGISTRATE.block("light_port", LightPortBlock::new)
			.initialProperties(SharedProperties::copperMetal)
			.properties(p -> p.mapColor(MapColor.COLOR_ORANGE)
				.noOcclusion()
				.lightLevel(state -> 4))
			.item()
			.build()
			.register();

	public static final BlockEntry<ParticleInjectorBlock> PARTICLE_INJECTOR =
		REGISTRATE.block("particle_injector", ParticleInjectorBlock::new)
			.initialProperties(SharedProperties::softMetal)
			.properties(p -> p.mapColor(MapColor.TERRACOTTA_YELLOW))
			.transform(displaySource(TBDisplaySources.RING_STATUS))
			.transform(displaySource(TBDisplaySources.BEAM_ENERGY))
			.item()
			.build()
			.register();

	public static final BlockEntry<TemporalDischargerBlock> TEMPORAL_DISCHARGER =
		REGISTRATE.block("temporal_discharger", TemporalDischargerBlock::new)
			.initialProperties(SharedProperties::softMetal)
			.properties(p -> p.mapColor(MapColor.TERRACOTTA_YELLOW)
				.isRedstoneConductor((state, level, pos) -> false))
			.item()
			.build()
			.register();

	public static final BlockEntry<TemporalChamberBlock> TEMPORAL_CHAMBER =
		REGISTRATE.block("temporal_chamber", TemporalChamberBlock::new)
			.initialProperties(SharedProperties::netheriteMetal)
			.properties(p -> p.mapColor(MapColor.COLOR_PURPLE)
				.lightLevel(state -> 7)
				.noOcclusion())
			.transform(displaySource(TBDisplaySources.CORE_STATUS))
			.transform(displaySource(TBDisplaySources.BLACK_HOLE))
			.item()
			.build()
			.register();

	public static final BlockEntry<ContainmentEmitterBlock> CONTAINMENT_EMITTER =
		REGISTRATE.block("containment_emitter", ContainmentEmitterBlock::new)
			.initialProperties(SharedProperties::softMetal)
			.properties(p -> p.mapColor(MapColor.COLOR_LIGHT_BLUE)
				.noOcclusion())
			.onRegister(block -> BlockStressValues.IMPACTS.register(block, () -> CONTAINMENT_EMITTER_IMPACT))
			.item()
			.build()
			.register();

	// Synthetic sapphire, what real vacuum viewports are made of: as clear as glass and as tough as obsidian.
	public static final BlockEntry<ContainmentGlassBlock> CONTAINMENT_GLASS =
		REGISTRATE.block("containment_glass", ContainmentGlassBlock::new)
			.initialProperties(() -> Blocks.GLASS)
			.properties(p -> p.mapColor(MapColor.COLOR_LIGHT_BLUE)
				.strength(5f, 1200f)
				.requiresCorrectToolForDrops()
				.isValidSpawn((state, level, pos, entity) -> false)
				.isRedstoneConductor((state, level, pos) -> false)
				.isSuffocating((state, level, pos) -> false)
				.isViewBlocking((state, level, pos) -> false))
			.onRegister(CreateRegistrate.connectedTextures(() -> new SimpleCTBehaviour(TBSpriteShifts.CONTAINMENT_GLASS)))
			// A display link on the vessel reads the core sealed inside.
			.transform(displaySource(TBDisplaySources.CORE_STATUS))
			.transform(displaySource(TBDisplaySources.BLACK_HOLE))
			.item()
			.build()
			.register();

	public static final BlockEntry<FieldRegulatorBlock> FIELD_REGULATOR =
		REGISTRATE.block("field_regulator", FieldRegulatorBlock::new)
			.initialProperties(SharedProperties::softMetal)
			.properties(p -> p.mapColor(MapColor.TERRACOTTA_YELLOW)
				.noOcclusion())
			.onRegister(block -> BlockStressValues.IMPACTS.register(block, () -> FIELD_REGULATOR_IMPACT))
			.item()
			.build()
			.register();

	public static void register() {}
}
