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

	public static final ModConfigSpec.IntValue MAX_FOLD_RADIUS = BUILDER
		.comment("Largest field a core can fold over to Day Zero and back, in blocks.",
			"The whole ball is carried, so a larger one takes longer and more memory at the moment it crosses.")
		.defineInRange("maxFoldRadius", 64, 8, 128);

	public static final ModConfigSpec.IntValue REWIND_SPEED = BUILDER
		.comment("How many times faster than it happened a rewind plays back.")
		.defineInRange("rewindSpeed", 10, 2, 40);

	public static final ModConfigSpec.IntValue TRAVEL_RADIUS = BUILDER
		.comment("How far around a core, in chunks, the world goes back when travelling back in time.",
			"A core with a black hole records all of it, so larger takes more memory and disk.")
		.defineInRange("travelRadiusChunks", 8, 2, 32);

	public static final ModConfigSpec.BooleanValue REWIND_OTHER_PLAYERS = BUILDER
		.comment("Whether players outside the bubble go back with the world when someone travels back in time.",
			"Off, they stay as they are, wherever they stand.")
		.define("rewindOtherPlayers", true);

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

	public static int maxFoldRadius() {
		try {
			return MAX_FOLD_RADIUS.get();
		} catch (IllegalStateException e) {
			return MAX_FOLD_RADIUS.getDefault();
		}
	}

	public static int rewindSpeed() {
		try {
			return REWIND_SPEED.get();
		} catch (IllegalStateException e) {
			return REWIND_SPEED.getDefault();
		}
	}

	public static int travelRadiusChunks() {
		try {
			return TRAVEL_RADIUS.get();
		} catch (IllegalStateException e) {
			return TRAVEL_RADIUS.getDefault();
		}
	}

	public static boolean rewindOtherPlayers() {
		try {
			return REWIND_OTHER_PLAYERS.get();
		} catch (IllegalStateException e) {
			return REWIND_OTHER_PLAYERS.getDefault();
		}
	}
}
