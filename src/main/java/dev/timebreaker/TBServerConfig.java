package dev.timebreaker;

import net.neoforged.neoforge.common.ModConfigSpec;

public class TBServerConfig {
	private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

	public static final ModConfigSpec.IntValue MAX_FIELD_RADIUS = BUILDER
		.comment("Largest temporal field a core can open, in blocks.",
			"Field regulators with finer clocks reach further as the black hole grows; this caps them.")
		.defineInRange("maxFieldRadius", 256, 16, 4096);

	public static final ModConfigSpec.IntValue HISTORY_MINUTES = BUILDER
		.comment("How far back machines keep the history of the areas they watch, in minutes.",
			"Longer histories reach further back and take more memory and disk.")
		.defineInRange("historyMinutes", 5, 1, 60);

	public static final ModConfigSpec SPEC = BUILDER.build();

	/** The cap, or its default before the server's config has loaded. */
	public static int maxFieldRadius() {
		try {
			return MAX_FIELD_RADIUS.get();
		} catch (IllegalStateException e) {
			return MAX_FIELD_RADIUS.getDefault();
		}
	}

	public static int historyMinutes() {
		try {
			return HISTORY_MINUTES.get();
		} catch (IllegalStateException e) {
			return HISTORY_MINUTES.getDefault();
		}
	}
}
