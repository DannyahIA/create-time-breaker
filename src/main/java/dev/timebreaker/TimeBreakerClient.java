package dev.timebreaker;

import dev.timebreaker.ponder.TBPonderPlugin;
import net.createmod.ponder.foundation.PonderIndex;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@Mod(value = TimeBreaker.MOD_ID, dist = Dist.CLIENT)
public class TimeBreakerClient {

	public TimeBreakerClient(IEventBus modEventBus) {
		modEventBus.addListener(TimeBreakerClient::clientInit);
	}

	private static void clientInit(FMLClientSetupEvent event) {
		PonderIndex.addPlugin(new TBPonderPlugin());
	}
}
