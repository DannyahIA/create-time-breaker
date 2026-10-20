package dev.timebreaker;

import net.neoforged.neoforge.common.ModConfigSpec;

public class TBClientConfig {
	private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

	public static final ModConfigSpec.BooleanValue GRAVITATIONAL_LENSING = BUILDER
		.comment("Bend the world around black holes with a post-processing shader.",
			"Turned off automatically while a shader pack is in use.")
		.define("gravitationalLensing", true);

	public static final ModConfigSpec SPEC = BUILDER.build();
}
