package dev.timebreaker.gametest;

import dev.timebreaker.TimeBreaker;
import dev.timebreaker.content.core.LensingMath;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Checks the lensing shader's method against what general relativity says it should give. */
@GameTestHolder(TimeBreaker.MOD_ID)
@PrefixGameTestTemplate(false)
public class LensingGameTests {
	private static final String EMPTY = "gametest/empty";

	@GameTest(template = EMPTY)
	public static void farLightBendsLikeEinsteinSaid(GameTestHelper helper) {
		for (double x : new double[] { 6, 8, 11 }) {
			double exact = LensingMath.deflection(x);
			double weak = LensingMath.weakField(x);
			helper.assertTrue(Math.abs(exact - weak) / exact < 0.05,
				"At b = " + x + " r_s the integral (" + exact + ") should agree with the weak-field series (" + weak + ")");
		}
		helper.assertTrue(Math.abs(LensingMath.weakField(100) - 0.02) < 0.001, "Far away the bend is 2 r_s / b");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void bendGrowsTowardThePhotonSphere(GameTestHelper helper) {
		double previous = 0;
		for (double x = 11.5; x > 2.7; x -= 0.25) {
			double bend = LensingMath.deflection(x);
			helper.assertTrue(bend > previous, "Deflection should keep growing as light passes closer, broke at b = " + x);
			previous = bend;
		}
		helper.assertTrue(LensingMath.deflection(2.61) > Math.PI, "Just outside the shadow light should wrap more than half a turn");
		helper.assertTrue(Double.isInfinite(LensingMath.deflection(2.5)), "Inside 2.598 r_s light falls in");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void exactAndWeakFieldMeetAtTheSwitch(GameTestHelper helper) {
		double below = LensingMath.deflection(LensingMath.EXACT_LIMIT - 1e-3);
		double above = LensingMath.deflection(LensingMath.EXACT_LIMIT + 1e-3);
		helper.assertTrue(Math.abs(below - above) / above < 0.02,
			"The shader switches methods at 12 r_s; the two should agree there (" + below + " vs " + above + ")");
		helper.succeed();
	}
}
