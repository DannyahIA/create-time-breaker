package dev.timebreaker;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

public class TBDimensions {
	/**
	 * The world before anyone arrived: same generator and seed as the Overworld, frozen at the first sunrise.
	 * Defined by data/timebreaker/dimension/day_zero.json.
	 */
	public static final ResourceKey<Level> DAY_ZERO = ResourceKey.create(Registries.DIMENSION, TimeBreaker.asResource("day_zero"));
}
