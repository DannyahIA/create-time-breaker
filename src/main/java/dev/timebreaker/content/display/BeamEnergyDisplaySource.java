package dev.timebreaker.content.display;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.source.PercentOrProgressBarDisplaySource;
import com.simibubi.create.foundation.gui.ModularGuiLineBuilder;

import dev.timebreaker.TBDisplaySources;
import dev.timebreaker.TBLang;
import dev.timebreaker.content.ring.ParticleInjectorBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * The beam's energy, read off the injector, for a single line: a bar or a percentage of the most the ring can reach,
 * or either figure as a number. Made for nixie tubes and the like.
 */
public class BeamEnergyDisplaySource extends PercentOrProgressBarDisplaySource {
	public static final String[] MODES = { "progress_bar", "percent", "energy", "max" };

	@Override
	@Nullable
	protected Float getProgress(DisplayLinkContext context) {
		return context.getSourceBlockEntity() instanceof ParticleInjectorBlockEntity injector ? value(injector, mode(context)) : null;
	}

	/** What the source shows in a mode: the share of the most the ring reaches for the first two, else the figure. */
	public static float value(ParticleInjectorBlockEntity injector, int mode) {
		float max = injector.getMaxBeamEnergy();
		return switch (mode) {
			case 2 -> injector.getBeamEnergy();
			case 3 -> max;
			default -> max <= 0 ? 0 : Math.min(1, injector.getBeamEnergy() / max);
		};
	}

	@Override
	protected MutableComponent formatNumeric(DisplayLinkContext context, Float value) {
		if (mode(context) < 2)
			return super.formatNumeric(context, value);
		return Component.literal(String.format("%,d", Math.round(value)));
	}

	@Override
	protected boolean progressBarActive(DisplayLinkContext context) {
		return mode(context) == 0;
	}

	@Override
	protected boolean allowsLabeling(DisplayLinkContext context) {
		return true;
	}

	@Override
	public void initConfigurationWidgets(DisplayLinkContext context, ModularGuiLineBuilder builder, boolean isFirstLine) {
		super.initConfigurationWidgets(context, builder, isFirstLine);
		if (isFirstLine)
			return;
		builder.addSelectionScrollInput(0, 120, (input, label) -> input
			.forOptions(TBDisplaySources.options("beam_energy", MODES))
			.titled(TBLang.translate("display_source.beam_energy.display").component()), "Mode");
	}

	private static int mode(DisplayLinkContext context) {
		return context.sourceConfig().getInt("Mode");
	}
}
