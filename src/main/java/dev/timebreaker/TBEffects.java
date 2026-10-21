package dev.timebreaker;

import dev.timebreaker.content.core.SpaghettificationEffect;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class TBEffects {
	private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, TimeBreaker.MOD_ID);

	public static final DeferredHolder<MobEffect, SpaghettificationEffect> SPAGHETTIFICATION =
		EFFECTS.register("spaghettification", SpaghettificationEffect::new);

	public static void register(IEventBus modEventBus) {
		EFFECTS.register(modEventBus);
	}
}
