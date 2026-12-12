package dev.timebreaker;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.simibubi.create.foundation.data.CreateRegistrate;
import com.simibubi.create.foundation.item.ItemDescription;
import com.simibubi.create.foundation.item.KineticStats;
import com.simibubi.create.foundation.item.TooltipModifier;

import dev.timebreaker.content.rewind.TimeJournal;
import dev.timebreaker.content.travel.FoldTransfer;
import dev.timebreaker.content.travel.TemporalTravel;
import net.createmod.catnip.lang.FontHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;

@Mod(TimeBreaker.MOD_ID)
public class TimeBreaker {
	public static final String MOD_ID = "timebreaker";
	public static final Logger LOGGER = LogUtils.getLogger();

	public static final CreateRegistrate REGISTRATE = CreateRegistrate.create(MOD_ID)
		.defaultCreativeTab(TBCreativeTabs.MAIN.getKey())
		.setTooltipModifierFactory(item ->
			new ItemDescription.Modifier(item, FontHelper.Palette.STANDARD_CREATE)
				.andThen(TooltipModifier.mapNull(KineticStats.create(item)))
		);

	public TimeBreaker(IEventBus modEventBus, ModContainer modContainer) {
		REGISTRATE.registerEventListeners(modEventBus);
		modContainer.registerConfig(ModConfig.Type.SERVER, TBServerConfig.SPEC);

		TBCreativeTabs.register(modEventBus);
		TBDisplaySources.register();
		TBBlocks.register();
		TBBlockEntityTypes.register();
		TBEntityTypes.register();
		TBItems.register();
		TBEffects.register(modEventBus);

		NeoForge.EVENT_BUS.addListener(TemporalTravel::onPlayerTick);
		TimeJournal.listen(NeoForge.EVENT_BUS);
		FoldTransfer.listen(NeoForge.EVENT_BUS);
	}

	public static ResourceLocation asResource(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}
}
