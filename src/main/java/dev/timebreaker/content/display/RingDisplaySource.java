package dev.timebreaker.content.display;

import java.util.ArrayList;
import java.util.List;

import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.target.DisplayTargetStats;

import dev.timebreaker.TBLang;
import dev.timebreaker.content.rewind.TimeJournal;
import dev.timebreaker.content.ring.ParticleInjectorBlockEntity;
import dev.timebreaker.content.ring.RingScan;
import net.minecraft.network.chat.MutableComponent;

/**
 * An accelerator ring at a glance, read off its injector: whether it's closed, the beam and how far it can climb, the
 * level it's at and how much of the area is recorded. A line each, as many as the display has room for.
 */
public class RingDisplaySource extends DisplaySource {
	@Override
	public List<MutableComponent> provideText(DisplayLinkContext context, DisplayTargetStats stats) {
		if (!(context.getSourceBlockEntity() instanceof ParticleInjectorBlockEntity injector))
			return EMPTY;
		List<MutableComponent> lines = lines(injector, context.level().getGameTime());
		return lines.subList(0, Math.min(lines.size(), stats.maxRows()));
	}

	public static List<MutableComponent> lines(ParticleInjectorBlockEntity injector, long now) {
		List<MutableComponent> lines = new ArrayList<>();
		lines.add(injector.statusLine().component());
		if (injector.getRingStatus() != RingScan.Status.CLOSED)
			return lines;
		lines.add(TBLang.translate("display.beam", Math.round(injector.getBeamEnergy()), Math.round(injector.getMaxBeamEnergy())).component());
		lines.add(TBLang.translate(injector.getBeamBand().langKey()).component());
		long since = injector.getRecordingSince();
		if (since >= 0)
			lines.add(TBLang.translate("display.history", TBLang.formatTicks(Math.min(now - since, TimeJournal.historyTicks()))).component());
		return lines;
	}
}
