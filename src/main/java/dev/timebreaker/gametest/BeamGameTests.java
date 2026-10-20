package dev.timebreaker.gametest;

import dev.timebreaker.TimeBreaker;
import dev.timebreaker.content.ring.Beam;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Simulates the beam physics directly, without building a ring. */
@GameTestHolder(TimeBreaker.MOD_ID)
@PrefixGameTestTemplate(false)
public class BeamGameTests {
	private static final String EMPTY = "gametest/empty";
	private static final int DIAMETER = 48;
	private static final int MAX_TICKS = 20 * 60 * 10;

	/** Field a ring of the given diameter needs so the beam settles at the given energy. */
	private static float fieldForEquilibrium(float energy, int diameter) {
		return energy * energy * Beam.RADIATION_LOSS / (Beam.ACCELERATION_PER_FIELD * diameter);
	}

	/** Injects until the beam reaches the energy, failing the test if it quenches or never gets there. */
	private static void accelerateTo(GameTestHelper helper, Beam beam, float field, float energy) {
		for (int i = 0; i < MAX_TICKS && beam.getEnergy() < energy; i++)
			helper.assertTrue(!beam.tick(field, DIAMETER, true), "Beam quenched at " + beam.getEnergy());
		helper.assertTrue(beam.getEnergy() >= energy, "Beam never reached " + energy + ", stuck at " + beam.getEnergy());
	}

	@GameTest(template = EMPTY)
	public static void beamSettlesAtEquilibrium(GameTestHelper helper) {
		float field = fieldForEquilibrium(3000, DIAMETER);
		Beam beam = new Beam();
		for (int i = 0; i < MAX_TICKS; i++)
			helper.assertTrue(!beam.tick(field, DIAMETER, true), "Beam quenched below the unstable zone");

		float equilibrium = Beam.equilibrium(field, DIAMETER);
		helper.assertTrue(Math.abs(beam.getEnergy() - equilibrium) < equilibrium * 0.01f,
			"Expected about " + equilibrium + ", got " + beam.getEnergy());
		helper.assertTrue(beam.getBand() == Beam.Band.REWIND, "Expected the rewind band, got " + beam.getBand());
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void beamStallingInUnstableZoneQuenches(GameTestHelper helper) {
		float field = fieldForEquilibrium(5500, DIAMETER);
		helper.assertTrue(!Beam.canCrossUnstableZone(field, DIAMETER), "Ring should be too weak to cross");

		Beam beam = new Beam();
		boolean quenched = false;
		for (int i = 0; i < MAX_TICKS && !quenched; i++)
			quenched = beam.tick(field, DIAMETER, true);
		helper.assertTrue(quenched, "Beam stalled at " + beam.getEnergy() + " without quenching");
		helper.assertTrue(beam.getEnergy() == 0, "Quench should empty the beam");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void strongRingReachesDayZero(GameTestHelper helper) {
		float field = fieldForEquilibrium(9000, DIAMETER);
		helper.assertTrue(Beam.canCrossUnstableZone(field, DIAMETER), "Ring should be strong enough to cross");

		Beam beam = new Beam();
		accelerateTo(helper, beam, field, Beam.DAY_ZERO);
		helper.assertTrue(beam.getBand() == Beam.Band.DAY_ZERO, "Expected Day Zero, got " + beam.getBand());
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void cuttingInjectionDumpsSafely(GameTestHelper helper) {
		float field = fieldForEquilibrium(9000, DIAMETER);
		Beam beam = new Beam();
		accelerateTo(helper, beam, field, 6000);

		for (int i = 0; i < MAX_TICKS && beam.getEnergy() > 0; i++)
			helper.assertTrue(!beam.tick(field, DIAMETER, false), "Dumping the beam should never quench");
		helper.assertTrue(beam.getEnergy() == 0, "Beam should be fully dumped, still at " + beam.getEnergy());
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void losingRingQuenchesOnlyStrongBeams(GameTestHelper helper) {
		float field = fieldForEquilibrium(9000, DIAMETER);

		Beam weak = new Beam();
		accelerateTo(helper, weak, field, 2000);
		helper.assertTrue(!weak.tick(field, 0, true), "A weak beam should fizzle out quietly");
		helper.assertTrue(weak.getEnergy() == 0, "A lost ring should empty the beam");

		Beam strong = new Beam();
		accelerateTo(helper, strong, field, 6000);
		helper.assertTrue(strong.tick(field, 0, true), "A strong beam should quench when the ring is lost");
		helper.succeed();
	}
}
