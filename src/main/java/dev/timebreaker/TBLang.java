package dev.timebreaker;

import net.createmod.catnip.lang.LangBuilder;

/** Lang helpers bound to this mod's namespace, mirroring Create's {@code CreateLang}. */
public class TBLang {
	public static LangBuilder builder() {
		return new LangBuilder(TimeBreaker.MOD_ID);
	}

	public static LangBuilder translate(String langKey, Object... args) {
		return builder().translate(langKey, args);
	}

	/** Formats a duration in ticks as minutes and seconds, like 2:05. */
	public static String formatTicks(long ticks) {
		long seconds = ticks / 20;
		return String.format("%d:%02d", seconds / 60, seconds % 60);
	}
}
