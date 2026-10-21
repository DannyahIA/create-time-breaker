package dev.timebreaker.content.core;

import dev.timebreaker.content.ring.Beam;

/**
 * The Morris–Thorne–Yurtsever time machine (1988). A traversable wormhole has one mouth held still in the core while
 * the beam carries the other around the ring at its protons' Lorentz factor. By the twin paradox the moving mouth
 * ages less, so the two mouths drift apart in time by Δt = ∫(1 − 1/γ) dt. Whatever goes through comes out that much
 * in the past.
 *
 * <p>Chronology protection comes with it: the gap only grows while the machine runs, so nothing can be sent back to
 * before the wormhole opened. When the hole holding it open is lost, the wormhole collapses and the gap with it.
 * Pure state, so it can be simulated without a world.
 */
public class Wormhole {
	private double gap;

	/** Ticks of time gap gained per tick with the beam at this energy: 1 − 1/γ. */
	public static double gapRate(float beamEnergy) {
		return 1 - 1 / (double) Beam.lorentzFactor(beamEnergy);
	}

	public void tick(float beamEnergy) {
		gap += gapRate(beamEnergy);
	}

	public void collapse() {
		gap = 0;
	}

	/** Time between the two mouths, in ticks. */
	public long gapTicks() {
		return (long) gap;
	}

	public void load(double gap) {
		this.gap = gap;
	}

	public double getGap() {
		return gap;
	}
}
