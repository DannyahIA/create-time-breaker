package dev.timebreaker;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;

public class TBTags {
	/** Blocks a ring's rewind leaves alone. Contains this mod's machine blocks; modpacks can add more. */
	public static final TagKey<Block> REWIND_IMMUNE = TagKey.create(Registries.BLOCK, TimeBreaker.asResource("rewind_immune"));
	/** Entities a rewind leaves alone, besides Create's contraptions and spectators. */
	public static final TagKey<EntityType<?>> REWIND_IMMUNE_ENTITIES = TagKey.create(Registries.ENTITY_TYPE, TimeBreaker.asResource("rewind_immune"));
	/** Blocks a temporal core's vacuum vessel can be built from. Contains containment glass and emitters. */
	public static final TagKey<Block> VESSEL_WALLS = TagKey.create(Registries.BLOCK, TimeBreaker.asResource("vessel_walls"));
}
