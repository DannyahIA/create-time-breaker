package dev.timebreaker;

import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.foundation.data.CreateRegistrate;
import com.simibubi.create.foundation.data.SharedProperties;
import com.tterrag.registrate.util.entry.BlockEntry;

import dev.timebreaker.content.dynamo.ChronalDynamoBlock;
import dev.timebreaker.content.ring.ElectromagnetBlock;
import dev.timebreaker.content.rewind.TemporalDischargerBlock;
import dev.timebreaker.content.ring.ParticleInjectorBlock;
import dev.timebreaker.content.travel.TemporalChamberBlock;
import net.minecraft.world.level.material.MapColor;

public class TBBlocks {
	private static final CreateRegistrate REGISTRATE = TimeBreaker.REGISTRATE;

	// Stress impact per RPM, same scale as Create's own consumers (millstone 4, crushing wheel 8).
	public static final double CHRONAL_DYNAMO_IMPACT = 8.0;

	public static final BlockEntry<ChronalDynamoBlock> CHRONAL_DYNAMO =
		REGISTRATE.block("chronal_dynamo", ChronalDynamoBlock::new)
			.initialProperties(SharedProperties::softMetal)
			.properties(p -> p.mapColor(MapColor.COLOR_PURPLE)
				.noOcclusion())
			.onRegister(block -> BlockStressValues.IMPACTS.register(block, () -> CHRONAL_DYNAMO_IMPACT))
			.item()
			.build()
			.register();

	public static final BlockEntry<ElectromagnetBlock> ELECTROMAGNET =
		REGISTRATE.block("electromagnet", ElectromagnetBlock::new)
			.initialProperties(SharedProperties::copperMetal)
			.properties(p -> p.mapColor(MapColor.COLOR_ORANGE)
				.lightLevel(ElectromagnetBlock::getLightLevel))
			.item()
			.build()
			.register();

	public static final BlockEntry<ParticleInjectorBlock> PARTICLE_INJECTOR =
		REGISTRATE.block("particle_injector", ParticleInjectorBlock::new)
			.initialProperties(SharedProperties::softMetal)
			.properties(p -> p.mapColor(MapColor.TERRACOTTA_YELLOW))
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
				.lightLevel(state -> 7))
			.item()
			.build()
			.register();

	public static void register() {}
}
