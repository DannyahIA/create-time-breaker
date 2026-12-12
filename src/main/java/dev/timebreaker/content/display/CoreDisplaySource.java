package dev.timebreaker.content.display;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.target.DisplayTargetStats;

import dev.timebreaker.TBLang;
import dev.timebreaker.content.core.BlackHole;
import dev.timebreaker.content.core.ContainmentGlassBlock;
import dev.timebreaker.content.travel.TemporalChamberBlockEntity;
import dev.timebreaker.content.travel.TimeMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A temporal core at a glance: its black hole's tier and mass, what the containment holds, how far the field reaches
 * and the wormhole, or the jump under way. Read off the core, or off any pane of the sealed vessel around it, so a hole
 * shut away behind glass can still be watched from outside.
 */
public class CoreDisplaySource extends DisplaySource {
	@Override
	public List<MutableComponent> provideText(DisplayLinkContext context, DisplayTargetStats stats) {
		TemporalChamberBlockEntity core = coreAt(context.level(), context.getSourcePos());
		if (core == null)
			return EMPTY;
		List<MutableComponent> lines = lines(core);
		return lines.subList(0, Math.min(lines.size(), stats.maxRows()));
	}

	/** The core at pos, or the one sealed in behind the containment glass at pos. */
	@Nullable
	public static TemporalChamberBlockEntity coreAt(Level level, BlockPos pos) {
		if (level.getBlockEntity(pos) instanceof TemporalChamberBlockEntity core)
			return core;
		BlockState state = level.getBlockState(pos);
		if (state.getBlock() instanceof ContainmentGlassBlock glass
			&& level.getBlockEntity(glass.getInformationSource(level, pos, state)) instanceof TemporalChamberBlockEntity core)
			return core;
		return null;
	}

	public static List<MutableComponent> lines(TemporalChamberBlockEntity core) {
		List<MutableComponent> lines = new ArrayList<>();
		float mass = core.getMass();
		if (mass <= 0) {
			lines.add(TBLang.translate("display.no_hole").component());
			return lines;
		}
		BlackHole.Tier tier = BlackHole.Tier.of(mass);
		lines.add(core.isLoose()
			? TBLang.translate("display.loose", String.format("%.2f", mass)).component()
			: TBLang.translate("display.hole", tier.number(), String.format("%.2f", mass)).component());
		if (core.isLoose())
			return lines;
		lines.add(TBLang.translate("display.holds", String.format("%.2f", core.getCapacity())).component());
		lines.add(TBLang.translate("display.field", Math.round(core.getFieldReach())).component());
		TimeMachine machine = core.getTimeMachine();
		lines.add(switch (machine.getPhase()) {
			case DEPARTING -> TBLang.translate(machine.isFolding() ? "gui.goggles.core.jump.folding" : "gui.goggles.core.jump.departing").component();
			case FOLDING -> TBLang.translate("gui.goggles.core.jump.folding").component();
			case REWINDING -> TBLang.translate(machine.isTravelling() ? "gui.goggles.core.jump.travelling" : "gui.goggles.core.jump.rewinding",
				TBLang.formatTicks(machine.getReach())).component();
			case NONE -> TBLang.translate("display.wormhole", TBLang.formatTicks(machine.getGapTicks())).component();
		});
		return lines;
	}
}
