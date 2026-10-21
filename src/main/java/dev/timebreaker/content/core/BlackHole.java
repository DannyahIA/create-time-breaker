package dev.timebreaker.content.core;

import java.util.Locale;

import dev.timebreaker.content.ring.Beam;

/**
 * The micro black hole a temporal core holds. Pure state, so it can be simulated without a world.
 *
 * <p>The relations are the real ones, scaled to the game:
 * <ul>
 *   <li>Schwarzschild radius grows linearly with mass, r_s = 2GM/c². Light that passes closer than 2.598 r_s
 *       falls in, so from any distance the hole looks like a black disc of that radius (its shadow).
 *       Light can orbit at 1.5 r_s, and matter can orbit stably down to 3 r_s, the inner edge of a disc.</li>
 *   <li>Hawking radiation costs it mass at a rate proportional to 1/M², so on its own a hole of mass M
 *       lasts M³/3K: small holes flash away almost at once, big ones linger.</li>
 *   <li>The beam feeds it. Feeding only beats evaporation above the critical mass √(K/feed), which makes
 *       the balance unstable: a hole has to be seeded above that mass to grow, and if the feed drops
 *       below what its mass needs, it shrinks ever faster until it evaporates.</li>
 *   <li>In open air it also swallows the air around it. Bondi accretion grows as ρM², against Hawking's 1/M²,
 *       so above {@link #BONDI_MASS} the air wins and the hole grows on its own until nothing can hold it.
 *       Only a vacuum vessel stops that.</li>
 *   <li>Accretion can't outrun the Eddington limit: past it, the light of the gas heating up on its way in pushes
 *       the rest of the gas back out. That limit grows only as M, so a big hole grows exponentially, its mass
 *       multiplying by e every {@link #SALPETER_TICKS} (the Salpeter time), rather than running away.</li>
 *   <li>Containment caps the mass it can hold. The beams still hold a hole up to {@link #BREAKING_POINT} times that;
 *       past it for too long, the hole breaks free.</li>
 * </ul>
 */
public class BlackHole {
	/** Blocks of Schwarzschild radius per unit of mass. */
	public static final float RS_PER_MASS = 0.5f;
	/** Hawking loss per tick is HAWKING_K / M². Tuned so a Day Zero beam needs a 0.1 mass seed. */
	public static final float HAWKING_K = 1f / 60_000;
	/** Where air accretion overtakes Hawking radiation: heavier holes in open air grow by themselves. */
	public static final float BONDI_MASS = 0.5f;
	/** Bondi accretion per tick in open air is BONDI_RATE · M², set so it matches evaporation at {@link #BONDI_MASS}. */
	public static final float BONDI_RATE = HAWKING_K / (BONDI_MASS * BONDI_MASS * BONDI_MASS * BONDI_MASS);
	/** Time for Eddington-limited accretion to multiply a hole's mass by e: five minutes. */
	public static final int SALPETER_TICKS = 20 * 60 * 5;
	/** Mass of one block swallowed whole. */
	public static final float MASS_PER_BLOCK = 0.0001f;
	/** A Day Zero beam feeds one unit of mass in 30 seconds. */
	public static final int FEED_TICKS = 20 * 30;
	/** Seeds start this far above the critical mass so they grow instead of evaporating. */
	public static final float SEED_FACTOR = 1.25f;
	/** Below this the last of the hole radiates away at once. */
	public static final float MIN_MASS = 0.01f;
	/** How far past their capacity the containment beams still hold, straining. */
	public static final float BREAKING_POINT = 1.1f;
	/** How long the hole can stay past the breaking point before it breaks free. */
	public static final int BREACH_TICKS = 40;
	/** The temporal field reaches out to where clocks run this much slower than far away. */
	public static final float FIELD_DILATION = 0.05f;

	public static final float SHADOW_FACTOR = 2.598f;
	public static final float PHOTON_SPHERE_FACTOR = 1.5f;
	public static final float ISCO_FACTOR = 3;

	public static final float OPEN_AIR = 1;
	public static final float VACUUM = 0;

	public enum Event {
		NONE,
		IGNITED,
		EVAPORATED,
		BREACH
	}

	/** Size classes, named after the real ones. A trip to Day Zero takes a stellar hole. */
	public enum Tier {
		MICRO(0),
		PRIMORDIAL(0.25f),
		STELLAR(1),
		INTERMEDIATE(2.5f),
		SUPERMASSIVE(4.5f);

		public final float minMass;

		Tier(float minMass) {
			this.minMass = minMass;
		}

		public static Tier of(float mass) {
			Tier tier = MICRO;
			for (Tier candidate : values())
				if (mass >= candidate.minMass)
					tier = candidate;
			return tier;
		}

		public int number() {
			return ordinal() + 1;
		}

		public String langKey() {
			return "gui.goggles.core.tier." + name().toLowerCase(Locale.ROOT);
		}
	}

	private float mass;
	private int overload;
	private boolean strained;

	public static float feedRate(float beamEnergy) {
		return beamEnergy >= Beam.REWIND ? beamEnergy / (Beam.DAY_ZERO * FEED_TICKS) : 0;
	}

	public static float evaporationRate(float mass) {
		return mass <= 0 ? 0 : HAWKING_K / (mass * mass);
	}

	/** Bondi accretion, Ṁ ∝ ρM², capped by the Eddington limit, Ṁ ∝ M: what the hole swallows of the gas around it. */
	public static float accretionRate(float mass, float airDensity) {
		return Math.min(BONDI_RATE * airDensity * mass * mass, mass / SALPETER_TICKS);
	}

	/** Smallest mass the given feed can keep growing; anything lighter evaporates. */
	public static float criticalMass(float feed) {
		return feed <= 0 ? Float.POSITIVE_INFINITY : (float) Math.sqrt(HAWKING_K / feed);
	}

	/** Ticks a hole lasts with nothing feeding it: the integral of M²/K dM. */
	public static float lifetimeTicks(float mass) {
		return mass * mass * mass / (3 * HAWKING_K);
	}

	public static float schwarzschildRadius(float mass) {
		return RS_PER_MASS * mass;
	}

	/** Heaviest hole whose innermost stable orbit stays inside the given room: anything nearer gets torn in. */
	public static float massFitting(float room) {
		return Math.max(0, room) / (ISCO_FACTOR * RS_PER_MASS);
	}

	/**
	 * Radius of the temporal field, where gravitational time dilation 1 - √(1 - r_s/r) reaches {@link #FIELD_DILATION}:
	 * r = r_s / (2ε - ε²). It grows with the hole but stays about ten times wider.
	 */
	public static float fieldRadius(float mass) {
		return fieldRadius(mass, FIELD_DILATION);
	}

	/** Radius where time dilation reaches the given fraction: how far a clock of that precision can measure the field. */
	public static float fieldRadius(float mass, float dilation) {
		return schwarzschildRadius(mass) / (2 * dilation - dilation * dilation);
	}

	/**
	 * Temperature of the inner edge of the disc relative to a stellar hole's. Discs around bigger holes are cooler,
	 * T ∝ M^(-1/4), so small holes burn blue-white and big ones glow orange.
	 */
	public static float discHeat(float mass) {
		return mass <= 0 ? 0 : (float) Math.pow(Tier.STELLAR.minMass / mass, 0.25);
	}

	/**
	 * Advances the hole by one tick.
	 *
	 * @param capacity   most mass the core's containment can hold right now
	 * @param airDensity {@link #OPEN_AIR} or {@link #VACUUM}
	 */
	public Event tick(float beamEnergy, float capacity, float airDensity) {
		float feed = feedRate(beamEnergy);
		if (mass <= 0) {
			// A hole is only lit inside working containment, seeded just above what the beam can sustain.
			if (feed <= 0 || capacity <= 0)
				return Event.NONE;
			float seed = SEED_FACTOR * criticalMass(feed);
			if (seed > capacity)
				return Event.NONE;
			mass = seed;
			overload = 0;
			return Event.IGNITED;
		}

		strained = mass > capacity;
		overload = mass > capacity * BREAKING_POINT ? overload + 1 : 0;
		if (overload >= BREACH_TICKS)
			return Event.BREACH;

		mass += accretionRate(mass, airDensity) - evaporationRate(mass);
		// The injector only feeds what the containment can hold, but nothing turns the air away.
		if (mass < capacity)
			mass = Math.min(capacity, mass + feed);
		if (mass < MIN_MASS) {
			mass = 0;
			return Event.EVAPORATED;
		}
		return Event.NONE;
	}

	/** Advances a hole that nothing holds: it feeds on whatever air there is and radiates, unchecked. */
	public Event drift(float airDensity) {
		strained = false;
		overload = 0;
		mass += accretionRate(mass, airDensity) - evaporationRate(mass);
		if (mass < MIN_MASS) {
			mass = 0;
			return Event.EVAPORATED;
		}
		return Event.NONE;
	}

	public void swallow(float amount) {
		mass += amount;
	}

	/** Takes mass out of the hole, as a trip through it does. Returns whether it was left too small to exist. */
	public boolean spend(float amount) {
		mass -= amount;
		if (mass >= MIN_MASS)
			return false;
		mass = 0;
		return true;
	}

	public void release() {
		mass = 0;
		overload = 0;
		strained = false;
	}

	public float getMass() {
		return mass;
	}

	/** Heavier than the containment is rated for, but still held. */
	public boolean isStrained() {
		return strained;
	}

	/** Past the breaking point: about to break free. */
	public boolean isOverloaded() {
		return overload > 0;
	}

	public void load(float mass, int overload) {
		this.mass = mass;
		this.overload = overload;
	}

	public int getOverload() {
		return overload;
	}
}
