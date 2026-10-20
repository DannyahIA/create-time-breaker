package dev.timebreaker;

import com.simibubi.create.AllCreativeModeTabs;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class TBCreativeTabs {
	private static final DeferredRegister<CreativeModeTab> REGISTER =
		DeferredRegister.create(Registries.CREATIVE_MODE_TAB, TimeBreaker.MOD_ID);

	// Registrate fills this tab with every item registered while it is the default tab.
	public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = REGISTER.register("main",
		() -> CreativeModeTab.builder()
			.title(Component.translatable("itemGroup.timebreaker.main"))
			.withTabsBefore(AllCreativeModeTabs.PALETTES_CREATIVE_TAB.getKey())
			.icon(TBBlocks.CHRONAL_DYNAMO::asStack)
			.build());

	public static void register(IEventBus modEventBus) {
		REGISTER.register(modEventBus);
	}
}
