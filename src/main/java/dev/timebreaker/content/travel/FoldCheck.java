package dev.timebreaker.content.travel;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import dev.timebreaker.content.core.Vessel;
import dev.timebreaker.content.rewind.TemporalArea;
import dev.timebreaker.content.ring.ParticleInjectorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;

/**
 * Whether a fold would take the whole machine along. What it needs to run again on the other side has to be inside the
 * field: the ring with its injector and discharger, the core, its containment emitters and the vessel round it. A
 * machine cut in half by the fold would be left broken in both worlds.
 */
public final class FoldCheck {
	private FoldCheck() {}

	/** The blocks the machine needs to run: every piece of the ring, the injector, the discharger and the core's housing. */
	public static List<BlockPos> machine(ParticleInjectorBlockEntity injector, TemporalChamberBlockEntity core, @Nullable BlockPos discharger) {
		List<BlockPos> parts = new ArrayList<>(injector.getBeamPath());
		parts.add(injector.getBlockPos());
		if (discharger != null)
			parts.add(discharger);
		BlockPos center = core.getBlockPos();
		parts.add(center);
		for (Direction side : Direction.values()) {
			int distance = core.getContainment().distance(side);
			if (distance > 0)
				parts.add(center.relative(side, distance));
		}
		Vessel vessel = core.getVessel();
		if (vessel.sealed()) {
			// The shell's far corners: the field reaching those reaches all of it.
			int wall = Mth.ceil(vessel.innerRadius() + 0.5f);
			for (int x : new int[] { -wall, wall })
				for (int y : new int[] { -wall, wall })
					for (int z : new int[] { -wall, wall })
						parts.add(center.offset(x, y, z));
		}
		return parts;
	}

	/** The first part of the machine the field doesn't reach, or null if it takes it all. */
	@Nullable
	public static BlockPos firstOutside(TemporalArea field, Collection<BlockPos> machine) {
		for (BlockPos part : machine)
			if (!field.contains(part))
				return part;
		return null;
	}
}
