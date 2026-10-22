package dev.timebreaker.content.display;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.source.PercentOrProgressBarDisplaySource;
import com.simibubi.create.foundation.gui.ModularGuiLineBuilder;

import dev.timebreaker.TBDisplaySources;
import dev.timebreaker.TBLang;
import dev.timebreaker.content.core.BlackHole;
import dev.timebreaker.content.travel.TemporalChamberBlockEntity;
import net.minecraft.network.chat.MutableComponent;

/**
 * A core's black hole for a single line: a bar or a percentage of what the containment holds, or the mass, the
 * Schwarzschild radius or how far the field reaches. Read off the core or its vessel's glass, like {@link CoreDisplaySource}.
 */
public class BlackHoleDisplaySource extends PercentOrProgressBarDisplaySource {
	public static final String[] MODES = { "progress_bar", "percent", "mass", "radius", "field" };

	@Override
	@Nullable
	protected Float getProgress(DisplayLinkContext context) {
		TemporalChamberBlockEntity core = CoreDisplaySource.coreAt(context.level(), context.getSourcePos());
		return core == null ? null : value(core, mode(context));
	}

	/** What the source shows in a mode: the share of the containment for the first two, else the figure. */
	public static float value(TemporalChamberBlockEntity core, int mode) {
		return switch (mode) {
			case 2 -> core.getMass();
			case 3 -> BlackHole.schwarzschildRadius(core.getMass());
			case 4 -> core.getFieldReach();
			default -> core.getCapacity() <= 0 ? 0 : Math.min(1, core.getMass() / core.getCapacity());
		};
	}

	@Override
	protected MutableComponent formatNumeric(DisplayLinkContext context, Float value) {
		return switch (mode(context)) {
			case 2 -> TBLang.translate("display_source.unit.mass", String.format("%.2f", value)).component();
			case 3 -> TBLang.translate("display_source.unit.blocks", String.format("%.2f", value)).component();
			case 4 -> TBLang.translate("display_source.unit.blocks", Math.round(value)).component();
			default -> super.formatNumeric(context, value);
		};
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
			.forOptions(TBDisplaySources.options("black_hole", MODES))
			.titled(TBLang.translate("display_source.black_hole.display").component()), "Mode");
	}

	private static int mode(DisplayLinkContext context) {
		return context.sourceConfig().getInt("Mode");
	}
}
