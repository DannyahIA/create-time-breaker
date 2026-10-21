package dev.timebreaker;

import com.simibubi.create.foundation.data.CreateRegistrate;
import com.tterrag.registrate.util.entry.ItemEntry;

import dev.timebreaker.content.core.FieldClock;
import dev.timebreaker.content.core.FieldClockItem;

public class TBItems {
	private static final CreateRegistrate REGISTRATE = TimeBreaker.REGISTRATE;

	public static final ItemEntry<FieldClockItem> BRASS_CHRONOMETER = clock("brass_chronometer", FieldClock.BRASS_CHRONOMETER);
	public static final ItemEntry<FieldClockItem> QUARTZ_OSCILLATOR = clock("quartz_oscillator", FieldClock.QUARTZ_OSCILLATOR);
	public static final ItemEntry<FieldClockItem> CESIUM_CLOCK = clock("cesium_clock", FieldClock.CESIUM_CLOCK);
	public static final ItemEntry<FieldClockItem> OPTICAL_LATTICE_CLOCK = clock("optical_lattice_clock", FieldClock.OPTICAL_LATTICE_CLOCK);

	private static ItemEntry<FieldClockItem> clock(String name, FieldClock clock) {
		return REGISTRATE.item(name, properties -> new FieldClockItem(properties.stacksTo(1), clock))
			.register();
	}

	public static void register() {}
}
