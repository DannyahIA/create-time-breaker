package dev.timebreaker.content.core;

import java.util.Locale;

/**
 * The reference clock a temporal field is measured against. The hoops sit where gravitational time dilation drops to
 * what the clock can still tell apart, so a finer clock reaches out further: r = r_s / (2ε − ε²) for a precision ε.
 * Real clocks span that whole range, down to optical lattice clocks that notice raising them by a centimetre.
 *
 * <p>Each clock also needs a hole of some tier: any lighter and its field, out where the clock would reach, is lost in
 * the clock's own noise, so it can't lock on.
 */
public enum FieldClock {
	INTERNAL(0.05f, BlackHole.Tier.MICRO),
	BRASS_CHRONOMETER(0.01f, BlackHole.Tier.PRIMORDIAL),
	QUARTZ_OSCILLATOR(0.0025f, BlackHole.Tier.STELLAR),
	CESIUM_CLOCK(0.0005f, BlackHole.Tier.INTERMEDIATE),
	OPTICAL_LATTICE_CLOCK(0.0001f, BlackHole.Tier.SUPERMASSIVE);

	/** Smallest fraction by which the clock can tell a slowed clock from its own. */
	public final float precision;
	/** Lightest hole it can lock onto. */
	public final BlackHole.Tier minTier;

	FieldClock(float precision, BlackHole.Tier minTier) {
		this.precision = precision;
		this.minTier = minTier;
	}

	public boolean locksOnto(BlackHole.Tier tier) {
		return tier.ordinal() >= minTier.ordinal();
	}

	/** The finer of two clocks. */
	public FieldClock finer(FieldClock other) {
		return other.precision < precision ? other : this;
	}

	public String langKey() {
		return "gui.goggles.field_clock." + name().toLowerCase(Locale.ROOT);
	}
}
