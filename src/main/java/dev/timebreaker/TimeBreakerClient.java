package dev.timebreaker;

import dev.timebreaker.content.core.GravitationalLensing;
import dev.timebreaker.content.core.PlungeView;
import dev.timebreaker.content.travel.FoldView;
import dev.timebreaker.content.travel.JumpView;
import dev.timebreaker.content.travel.TemporalChamberRenderer;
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
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = TimeBreaker.MOD_ID, dist = Dist.CLIENT)
public class TimeBreakerClient {

	public TimeBreakerClient(IEventBus modEventBus, ModContainer modContainer) {
		modContainer.registerConfig(ModConfig.Type.CLIENT, TBClientConfig.SPEC);
		modEventBus.addListener(TimeBreakerClient::clientInit);
		modEventBus.addListener(TimeBreakerClient::registerReloadListeners);
		modEventBus.addListener(TimeBreakerClient::registerGuiLayers);
		NeoForge.EVENT_BUS.addListener(TemporalChamberRenderer::onRenderLevelStage);
		NeoForge.EVENT_BUS.addListener(GravitationalLensing::onRenderLevelStage);
		NeoForge.EVENT_BUS.addListener(PlungeView::onComputeCameraAngles);
		NeoForge.EVENT_BUS.addListener(PlungeView::onComputeFov);
		NeoForge.EVENT_BUS.addListener(JumpView::onClientTick);
		NeoForge.EVENT_BUS.addListener(FoldView::onClientTick);
	}

	private static void clientInit(FMLClientSetupEvent event) {
		PonderIndex.addPlugin(new TBPonderPlugin());
	}

	private static void registerGuiLayers(RegisterGuiLayersEvent event) {
		event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, TimeBreaker.asResource("plunge"), PlungeView::renderOverlay);
		event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, TimeBreaker.asResource("jump"), JumpView::renderOverlay);
		event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, TimeBreaker.asResource("fold"), FoldView::renderOverlay);
	}

	private static void registerReloadListeners(RegisterClientReloadListenersEvent event) {
		event.registerReloadListener((ResourceManagerReloadListener) resourceManager -> GravitationalLensing.reload());
	}
}
