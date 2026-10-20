package dev.timebreaker.ponder;

import dev.timebreaker.TimeBreaker;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.minecraft.resources.ResourceLocation;

public class TBPonderPlugin implements PonderPlugin {

	@Override
	public String getModId() {
		return TimeBreaker.MOD_ID;
	}

	@Override
	public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
		TBPonderScenes.register(helper);
	}
}
