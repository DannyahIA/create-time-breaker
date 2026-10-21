package dev.timebreaker.content.ring;

/**
 * Particle beam circulating in an accelerator ring. Pure state, so it can be simulated without a world.
 *
 * <p>Every tick the beam gains energy from the ring's field and loses some to synchrotron radiation,
 * which grows with the square of the energy and shrinks with the ring's diameter. Gain and loss
 * balance at {@link #equilibrium}, so bigger rings with more dynamos reach higher energies.
 *
 * <p>Between {@link #UNSTABLE} and {@link #DAY_ZERO} the beam has to keep accelerating. If it stalls
 * there for {@link #QUENCH_TICKS} while still being injected, containment fails and the beam quenches.
 * Cutting the injection dumps the beam safely instead.
 *
 * <p>Recovery cavities run 180° out of phase and take energy back out of the beam, as in an energy recovery linac.
 * When they and the radiation take more than the RF cavities give, a black hole held in the ring's core can make up
 * the difference: mass going through a wormhole passes from one mouth to the other, so the hole's mass flows into the
 * beam through the mouth it carries, as fast as the light ports can shed the extra synchrotron light. That is how a
 * hole is drained: with the RF turned down, the beam lives on the hole until there is nothing left of it.
 */
public class Beam {
	public static final float REWIND = 1500;
	public static final float UNSTABLE = 4500;
	public static final float DAY_ZERO = 7000;
	/** Rest energy of a proton in MeV. The beam's energy reads as each proton's kinetic energy in MeV. */
	public static final float PROTON_REST_ENERGY = 938.272f;

	/** Energy gained per tick for each chronon of field. */
	public static final float ACCELERATION_PER_FIELD = 0.0011f;
	/**
	 * Loss per tick is RADIATION_LOSS * energy² / diameter. Tuned so a square ring about 30 across,
	 * with a cavity at 256 RPM for every four pieces, is the smallest that reaches Day Zero.
	 */
	public static final float RADIATION_LOSS = 4.135e-6f;
	/** One dynamo at 256 RPM can feed four segments; extra field beyond that is wasted. */
	public static final float MAX_FIELD_PER_SEGMENT = 64;
	/** Minimum gain per tick that counts as still accelerating inside the unstable zone. */
	public static final float MIN_UNSTABLE_GAIN = 0.5f;
	public static final int QUENCH_TICKS = 100;
	/** Beam energy one unit of a black hole's mass turns into when it is drained through the wormhole. */
	public static final float MASS_ENERGY = 675;
	/** Energy per tick a ring can shed as synchrotron light with no ports, and each light port adds. */
	public static final float BASE_SHED = 0.02f;
	public static final float PORT_SHED = 0.3f;
	/** Fraction of the energy a beam dump removes per tick, on top of radiation loss. */
	public static final float DUMP_RATE = 0.05f;
	public static final int MIN_REWIND_REACH = 20 * 30;
	public static final int MAX_REWIND_REACH = 20 * 60 * 5;
	public static final int MIN_TRIP_WINDOW = 20 * 30;
	public static final int MAX_TRIP_WINDOW = 20 * 60 * 5;

	public enum Band {
		NONE,
		REWIND,
		UNSTABLE,
		DAY_ZERO;

		public String langKey() {
			return "gui.goggles.beam.band." + name().toLowerCase();
		}
	}

	private float energy;
	private int instability;
	// What the last tick exchanged: energy the recovery cavities took out, and energy a draining hole put in.
	private float recovered;
	private float supplied;

	/** How much slower the beam's protons age: γ = 1 + K/mc², for kinetic energy K. Level 1 is about 2.6, Day Zero 8.5. */
	public static float lorentzFactor(float energy) {
		return 1 + Math.max(0, energy) / PROTON_REST_ENERGY;
	}

	public static float effectiveField(float totalField, int segments) {
		return Math.min(totalField, segments * MAX_FIELD_PER_SEGMENT);
	}

	public static float equilibrium(float effectiveField, int diameter) {
		return (float) Math.sqrt(ACCELERATION_PER_FIELD * effectiveField * diameter / RADIATION_LOSS);
	}

	/** Whether a beam would still be accelerating fast enough at the top of the unstable zone. */
	public static boolean canCrossUnstableZone(float effectiveField, int diameter) {
		return diameter > 0 && effectiveField >= fieldToCrossUnstableZone(diameter);
	}

	/** Usable field a ring of this diameter needs for its beam to settle at the given energy. */
	public static float fieldForEquilibrium(float energy, int diameter) {
		return energy * energy * RADIATION_LOSS / (ACCELERATION_PER_FIELD * diameter);
	}

	/** Usable field a ring of this diameter needs to push its beam through the unstable zone to Day Zero. */
	public static float fieldToCrossUnstableZone(int diameter) {
		return (MIN_UNSTABLE_GAIN + RADIATION_LOSS * DAY_ZERO * DAY_ZERO / diameter) / ACCELERATION_PER_FIELD;
	}

	/** Most energy per tick a ring with this many light ports can take from a draining hole. */
	public static float shedLimit(int ports) {
		return BASE_SHED + PORT_SHED * ports;
	}

	/** Most usable field a ring with this many pieces can take, however many cavities it has. */
	public static float maxField(int segments) {
		return segments * MAX_FIELD_PER_SEGMENT;
	}

	/**
	 * How far back a discharge can rewind the area, in ticks: 30 seconds at the start of the rewind band,
	 * growing to 5 minutes at the unstable zone. Zero below the rewind band.
	 */
	public static long rewindReachTicks(float energy) {
		if (energy < REWIND)
			return 0;
		float progress = Math.min(1, (energy - REWIND) / (UNSTABLE - REWIND));
		return Math.round(MIN_REWIND_REACH + progress * (MAX_REWIND_REACH - MIN_REWIND_REACH));
	}

	/**
	 * How long a trip to Day Zero lasts, in ticks: 30 seconds when departing right at the Day Zero threshold,
	 * growing to 5 minutes with 2000 energy to spare. Zero below Day Zero.
	 */
	public static long dayZeroWindowTicks(float energy) {
		if (energy < DAY_ZERO)
			return 0;
		float progress = Math.min(1, (energy - DAY_ZERO) / 2000);
		return Math.round(MIN_TRIP_WINDOW + progress * (MAX_TRIP_WINDOW - MIN_TRIP_WINDOW));
	}

	public static Band bandOf(float energy) {
		if (energy >= DAY_ZERO)
			return Band.DAY_ZERO;
		if (energy >= UNSTABLE)
			return Band.UNSTABLE;
		if (energy >= REWIND)
			return Band.REWIND;
		return Band.NONE;
	}

	/**
	 * Advances the beam by one tick.
	 *
	 * @param diameter  diameter of the closed ring, or 0 when the ring is broken
	 * @param injecting whether the injector is driving the beam
	 * @return true if the beam quenched this tick
	 */
	public boolean tick(float effectiveField, int diameter, boolean injecting) {
		return tick(effectiveField, diameter, injecting, 0, 0);
	}

	/**
	 * Advances the beam by one tick, with recovery cavities on the ring and maybe a hole to drain.
	 *
	 * @param recoveryDemand energy per tick the recovery cavities try to take out
	 * @param supplyLimit    most energy per tick a held hole can pour in through the wormhole: what the light ports
	 *                       can shed, and never more than the hole has left; 0 with no hole
	 * @return true if the beam quenched this tick
	 */
	public boolean tick(float effectiveField, int diameter, boolean injecting, float recoveryDemand, float supplyLimit) {
		recovered = 0;
		supplied = 0;
		if (diameter <= 0) {
			// Losing the ring under a high-energy beam is violent; a weak beam just fizzles out.
			boolean quench = energy >= UNSTABLE;
			reset();
			return quench;
		}

		float loss = RADIATION_LOSS * energy * energy / diameter;
		if (!injecting) {
			energy = Math.max(0, energy - loss - energy * DUMP_RATE);
			if (energy < 1)
				energy = 0;
			instability = 0;
			return false;
		}

		float gain = effectiveField * ACCELERATION_PER_FIELD;
		// Whatever the recovery cavities and the radiation take beyond what the RF gives, a held hole makes up.
		float shortfall = recoveryDemand + loss - gain;
		if (shortfall > 0 && energy > 0)
			supplied = Math.min(shortfall, supplyLimit);
		recovered = Math.max(0, Math.min(recoveryDemand, energy + gain + supplied - loss));
		float net = gain + supplied - loss - recovered;
		energy = Math.max(0, energy + net);

		// A beam slowed on purpose, or held up by a draining hole, isn't stalling.
		if (getBand() != Band.UNSTABLE || recovered > 0 || supplied > 0)
			instability = 0;
		else if (net < MIN_UNSTABLE_GAIN)
			instability++;
		else
			instability = Math.max(0, instability - 1);

		if (instability < QUENCH_TICKS)
			return false;
		reset();
		return true;
	}

	public void reset() {
		energy = 0;
		instability = 0;
		recovered = 0;
		supplied = 0;
	}

	/** Energy the recovery cavities took out on the last tick. */
	public float getRecovered() {
		return recovered;
	}

	/** Energy a draining hole poured in through the wormhole on the last tick. */
	public float getSupplied() {
		return supplied;
	}

	public float getEnergy() {
		return energy;
	}

	public Band getBand() {
		return bandOf(energy);
	}

	/** 1 while the beam is stable, dropping to 0 as it approaches a quench. */
	public float getStability() {
		return 1 - (float) instability / QUENCH_TICKS;
	}

	public void load(float energy, int instability) {
		this.energy = energy;
		this.instability = instability;
	}

	public int getInstability() {
		return instability;
	}
}
