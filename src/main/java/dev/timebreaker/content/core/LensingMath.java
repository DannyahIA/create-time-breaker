package dev.timebreaker.content.core;

/**
 * How much a Schwarzschild black hole bends light, as a function of the impact parameter x = b / r_s.
 * The lensing shader (assets/timebreaker/shaders/program/lensing.fsh) runs this same computation per pixel;
 * this copy exists so the method can be tested.
 *
 * <p>The photon's orbit obeys the Binet equation for null geodesics, u'' + u = (3/2) r_s u² with u = 1/r.
 * In units of r_s it becomes u'' = -u + 1.5 u². A photon coming from infinity starts at u = 0 with u' = 1/x
 * and escapes when u returns to 0; the angle it swept minus π is the deflection.
 * Photons with x below 3√3/2 ≈ 2.598 spiral in: that is the hole's shadow.
 */
public final class LensingMath {
	public static final float SHADOW = 2.598076f;
	/** Beyond this the weak-field series is accurate and much cheaper than integrating. */
	public static final float EXACT_LIMIT = 12;
	public static final float STEP = 0.03f;
	public static final int MAX_STEPS = 400;

	private LensingMath() {}

	/** Deflection angle in radians, or a full turn for photons that wind around the photon sphere. */
	public static double deflection(double x) {
		if (x <= SHADOW)
			return Double.POSITIVE_INFINITY;
		if (x > EXACT_LIMIT)
			return weakField(x);

		double u = 0, w = 1 / x, phi = 0;
		for (int i = 0; i < MAX_STEPS; i++) {
			double previousU = u;
			double k1u = w, k1w = acceleration(u);
			double k2u = w + 0.5 * STEP * k1w, k2w = acceleration(u + 0.5 * STEP * k1u);
			double k3u = w + 0.5 * STEP * k2w, k3w = acceleration(u + 0.5 * STEP * k2u);
			double k4u = w + STEP * k3w, k4w = acceleration(u + STEP * k3u);
			u += STEP / 6 * (k1u + 2 * k2u + 2 * k3u + k4u);
			w += STEP / 6 * (k1w + 2 * k2w + 2 * k3w + k4w);
			phi += STEP;
			if (u < 0 && i > 0)
				// Back at infinity: step back to where u crossed zero.
				return phi - STEP * u / (u - previousU) - Math.PI;
		}
		return 2 * Math.PI;
	}

	/**
	 * The weak-deflection series (Keeton and Petters 2005) to fourth order:
	 * 4(M/b) + 15π/4 (M/b)² + 128/3 (M/b)³ + 3465π/64 (M/b)⁴, with M/b = 1/(2x).
	 * The first term is Einstein's 4GM/(c²b) = 2 r_s/b.
	 */
	public static double weakField(double x) {
		double k = 1 / x;
		return 2 * k + 15 * Math.PI / 16 * k * k + 16.0 / 3 * k * k * k + 3465 * Math.PI / 1024 * k * k * k * k;
	}

	private static double acceleration(double u) {
		return -u + 1.5 * u * u;
	}
}
