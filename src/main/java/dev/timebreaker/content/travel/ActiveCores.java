package dev.timebreaker.content.travel;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Temporal cores holding a black hole on this client, kept by their own ticks. Their hole, hoops and lensing are drawn
 * from this list rather than by the block entity renderer, which Minecraft skips whenever the core's block is out of
 * view, even with hoops thirty blocks wide still on screen.
 */
public final class ActiveCores {
	private static final Set<TemporalChamberBlockEntity> CORES = Collections.newSetFromMap(new WeakHashMap<>());

	private ActiveCores() {}

	static void track(TemporalChamberBlockEntity core) {
		if (core.getMass() > 0)
			CORES.add(core);
		else
			CORES.remove(core);
	}

	/** Cores still loaded and holding a hole. */
	public static Iterable<TemporalChamberBlockEntity> all() {
		CORES.removeIf(core -> core.isRemoved() || core.getMass() <= 0);
		return CORES;
	}
}
