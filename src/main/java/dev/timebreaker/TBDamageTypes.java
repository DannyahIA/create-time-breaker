package dev.timebreaker;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.level.Level;

public class TBDamageTypes {
	/** Torn apart by a black hole's tides. Ignores armour, effects and totems: nothing survives it. */
	public static final ResourceKey<DamageType> SPAGHETTIFICATION =
		ResourceKey.create(Registries.DAMAGE_TYPE, TimeBreaker.asResource("spaghettification"));

	public static DamageSource spaghettification(Level level) {
		return level.damageSources().source(SPAGHETTIFICATION);
	}
}
