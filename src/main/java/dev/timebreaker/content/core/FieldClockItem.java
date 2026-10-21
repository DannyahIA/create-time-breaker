package dev.timebreaker.content.core;

import dev.timebreaker.TBItems;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** A reference clock to fit into a {@link FieldRegulatorBlock}. */
public class FieldClockItem extends Item {
	public final FieldClock clock;

	public FieldClockItem(Properties properties, FieldClock clock) {
		super(properties);
		this.clock = clock;
	}

	/** The item for a clock, or nothing for the core's own. */
	public static ItemStack stackOf(FieldClock clock) {
		return switch (clock) {
			case INTERNAL -> ItemStack.EMPTY;
			case BRASS_CHRONOMETER -> TBItems.BRASS_CHRONOMETER.asStack();
			case QUARTZ_OSCILLATOR -> TBItems.QUARTZ_OSCILLATOR.asStack();
			case CESIUM_CLOCK -> TBItems.CESIUM_CLOCK.asStack();
			case OPTICAL_LATTICE_CLOCK -> TBItems.OPTICAL_LATTICE_CLOCK.asStack();
		};
	}
}
