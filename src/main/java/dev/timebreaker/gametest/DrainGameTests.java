package dev.timebreaker.gametest;

import dev.timebreaker.TBBlocks;
import dev.timebreaker.TimeBreaker;
import dev.timebreaker.content.ring.Beam;
import dev.timebreaker.content.ring.BeamPipeBlock;
import dev.timebreaker.content.ring.CavityBlock;
import dev.timebreaker.content.ring.LightPortBlock;
import dev.timebreaker.content.ring.RingScan;
import dev.timebreaker.content.ring.RingScanner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TimeBreaker.MOD_ID)
@PrefixGameTestTemplate(false)
public class DrainGameTests {
	private static final String EMPTY = "gametest/empty";
	private static final int DIAMETER = 56;

	@GameTest(template = EMPTY)
	public static void drainingHoleHoldsTheBeamUp(GameTestHelper helper) {
		Beam beam = new Beam();
		beam.load(3000, 0);
		float demand = 0.5f;
		float loss = Beam.RADIATION_LOSS * 3000 * 3000 / DIAMETER;
		// RF off: only the hole keeps the beam going while the recovery cavities pull on it.
		beam.tick(0, DIAMETER, true, demand, 10);
		helper.assertTrue(Math.abs(beam.getSupplied() - (demand + loss)) < 1e-4,
			"The hole should make up the recovery and the radiation, " + (demand + loss) + ", got " + beam.getSupplied());
		helper.assertTrue(beam.getRecovered() == demand, "The recovery cavities should get all they ask for");
		helper.assertTrue(Math.abs(beam.getEnergy() - 3000) < 1e-2, "So the beam holds steady, got " + beam.getEnergy());
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void lightPortsLimitTheDrain(GameTestHelper helper) {
		Beam beam = new Beam();
		beam.load(3000, 0);
		float limit = Beam.shedLimit(1);
		beam.tick(0, DIAMETER, true, 2, limit);
		helper.assertTrue(beam.getSupplied() == limit, "One port sheds at most " + limit + ", got " + beam.getSupplied());
		helper.assertTrue(beam.getEnergy() < 3000, "Asking for more than the ports shed runs the beam down");

		// Run it until it gives out: the channel closes, nothing more drains.
		for (int i = 0; i < 20000 && beam.getEnergy() > 0; i++)
			beam.tick(0, DIAMETER, true, 2, limit);
		beam.tick(0, DIAMETER, true, 2, limit);
		helper.assertTrue(beam.getEnergy() == 0 && beam.getSupplied() == 0, "A dead beam drains nothing");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void rfWinningMeansFeedingNotDraining(GameTestHelper helper) {
		Beam beam = new Beam();
		beam.load(1000, 0);
		beam.tick(4096, DIAMETER, true, 0.5f, 10);
		helper.assertTrue(beam.getSupplied() == 0, "With the RF giving more than is taken, the hole isn't drained");
		helper.assertTrue(beam.getRecovered() == 0.5f, "though the recovery cavities still recover");
		helper.assertTrue(beam.getEnergy() > 1000, "and the beam still climbs");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void stellarHoleDrainsInHalfAMinuteThroughFourPorts(GameTestHelper helper) {
		float ticks = Beam.MASS_ENERGY / Beam.shedLimit(4);
		helper.assertTrue(ticks > 20 * 25 && ticks < 20 * 35, "One mass through four ports should take about half a minute, took " + ticks);
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = 100)
	public static void ringFindsRecoveryCavitiesAndLightPorts(GameTestHelper helper) {
		TestRings.buildFocused(helper);
		BlockPos cavity = new BlockPos(3, 1, 2);
		BlockState sideways = BeamPipeBlock.encasedState(TBBlocks.RECOVERY_CAVITY.asStack(), helper.getBlockState(cavity), Direction.NORTH);
		helper.assertTrue(sideways != null && sideways.getValue(CavityBlock.SIDEWAYS), "Put on from the side, a cavity lies on its side");
		helper.assertTrue(CavityBlock.shaftAxis(sideways) == Direction.Axis.Z, "with its shaft across the beam");
		helper.setBlock(cavity, sideways);
		helper.setBlock(new BlockPos(2, 1, 1), TBBlocks.LIGHT_PORT.getDefaultState().setValue(LightPortBlock.FACING, Direction.NORTH));
		helper.setBlock(new BlockPos(6, 1, 1), TBBlocks.LIGHT_PORT.getDefaultState().setValue(LightPortBlock.FACING, Direction.SOUTH));

		RingScan scan = RingScanner.scan(helper.getLevel(), helper.absolutePos(new BlockPos(2, 1, 4)));
		helper.assertTrue(scan.status() == RingScan.Status.CLOSED, "The ring should still close, got " + scan.status());
		helper.assertTrue(scan.recoveryCavities().size() == 1, "It should find the recovery cavity, got " + scan.recoveryCavities().size());
		helper.assertTrue(scan.ports().size() == 1, "Only the port facing away from its dipole counts, got " + scan.ports().size());
		helper.succeed();
	}
}
