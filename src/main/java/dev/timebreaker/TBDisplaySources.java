package dev.timebreaker;

import java.util.List;
import java.util.stream.Stream;

import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.foundation.data.CreateRegistrate;
import com.tterrag.registrate.util.entry.RegistryEntry;

import dev.timebreaker.content.display.BeamEnergyDisplaySource;
import dev.timebreaker.content.display.BlackHoleDisplaySource;
import dev.timebreaker.content.display.CoreDisplaySource;
import dev.timebreaker.content.display.RingDisplaySource;
import net.minecraft.network.chat.Component;

/** What Create's Display Links can read off the machine: the ring from its injector, the hole from its core or vessel. */
public class TBDisplaySources {
	private static final CreateRegistrate REGISTRATE = TimeBreaker.REGISTRATE;

	public static final RegistryEntry<DisplaySource, RingDisplaySource> RING_STATUS =
		REGISTRATE.displaySource("ring_status", RingDisplaySource::new).register();
	public static final RegistryEntry<DisplaySource, BeamEnergyDisplaySource> BEAM_ENERGY =
		REGISTRATE.displaySource("beam_energy", BeamEnergyDisplaySource::new).register();
	public static final RegistryEntry<DisplaySource, CoreDisplaySource> CORE_STATUS =
		REGISTRATE.displaySource("core_status", CoreDisplaySource::new).register();
	public static final RegistryEntry<DisplaySource, BlackHoleDisplaySource> BLACK_HOLE =
		REGISTRATE.displaySource("black_hole", BlackHoleDisplaySource::new).register();

	/** The names of a source's modes, for its selection in the Display Link's screen. */
	public static List<Component> options(String source, String... modes) {
		return Stream.of(modes)
			.map(mode -> (Component) Component.translatable(TimeBreaker.MOD_ID + ".display_source." + source + "." + mode))
			.toList();
	}

	public static void register() {}
}
