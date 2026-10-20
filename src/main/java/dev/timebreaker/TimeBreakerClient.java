package dev.timebreaker;

import dev.timebreaker.content.core.GravitationalLensing;
import dev.timebreaker.ponder.TBPonderPlugin;
import net.createmod.ponder.foundation.PonderIndex;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = TimeBreaker.MOD_ID, dist = Dist.CLIENT)
public class TimeBreakerClient {

	public TimeBreakerClient(IEventBus modEventBus, ModContainer modContainer) {
		modContainer.registerConfig(ModConfig.Type.CLIENT, TBClientConfig.SPEC);
		modEventBus.addListener(TimeBreakerClient::clientInit);
		modEventBus.addListener(TimeBreakerClient::registerReloadListeners);
		NeoForge.EVENT_BUS.addListener(GravitationalLensing::onRenderLevelStage);
	}

	private static void clientInit(FMLClientSetupEvent event) {
		PonderIndex.addPlugin(new TBPonderPlugin());
	}

	private static void registerReloadListeners(RegisterClientReloadListenersEvent event) {
		event.registerReloadListener((ResourceManagerReloadListener) resourceManager -> GravitationalLensing.reload());
	}
}
