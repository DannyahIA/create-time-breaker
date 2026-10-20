package dev.timebreaker;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

public class TBTags {
	/** Blocks a ring's rewind leaves alone. Contains this mod's machine blocks; modpacks can add more. */
	public static final TagKey<Block> REWIND_IMMUNE = TagKey.create(Registries.BLOCK, TimeBreaker.asResource("rewind_immune"));
}
