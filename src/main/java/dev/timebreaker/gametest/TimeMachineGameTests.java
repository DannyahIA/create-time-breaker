package dev.timebreaker.gametest;

import dev.timebreaker.TimeBreaker;
import dev.timebreaker.content.core.Wormhole;
import dev.timebreaker.content.rewind.RewindPlayback;
import dev.timebreaker.content.rewind.TemporalArea;
import dev.timebreaker.content.rewind.TemporalRecorder;
import dev.timebreaker.content.ring.Beam;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TimeBreaker.MOD_ID)
@PrefixGameTestTemplate(false)
public class TimeMachineGameTests {
	private static final String EMPTY = "gametest/empty";

	@GameTest(template = EMPTY)
	public static void lorentzFactorFromKineticEnergy(GameTestHelper helper) {
		helper.assertTrue(Beam.lorentzFactor(0) == 1, "A beam at rest has γ = 1");
		helper.assertTrue(Math.abs(Beam.lorentzFactor(Beam.PROTON_REST_ENERGY) - 2) < 1e-6,
			"Kinetic energy equal to the rest energy doubles the total: γ = 2");
		float dayZero = Beam.lorentzFactor(Beam.DAY_ZERO);
		helper.assertTrue(dayZero > 8 && dayZero < 9, "Day Zero should be about γ = 8.5, got " + dayZero);
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void wormholeMouthsDriftApartLikeTwins(GameTestHelper helper) {
		Wormhole wormhole = new Wormhole();
		int ticks = 1200;
		for (int i = 0; i < ticks; i++)
			wormhole.tick(Beam.DAY_ZERO);
		double expected = ticks * (1 - 1 / Beam.lorentzFactor(Beam.DAY_ZERO));
		helper.assertTrue(Math.abs(wormhole.getGap() - expected) < 1e-3,
			"After a minute at Day Zero the gap should be ∫(1 − 1/γ) dt = " + expected + ", got " + wormhole.getGap());
		helper.assertTrue(wormhole.getGap() < ticks, "Chronology protection: never further back than the machine has run");

		Wormhole idle = new Wormhole();
		for (int i = 0; i < ticks; i++)
			idle.tick(0);
		helper.assertTrue(idle.getGap() == 0, "A mouth that doesn't move ages like the other one");

		wormhole.collapse();
		helper.assertTrue(wormhole.gapTicks() == 0, "A collapsed wormhole reaches nowhere");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void fieldRegionIsABall(GameTestHelper helper) {
		BlockPos center = helper.absolutePos(new BlockPos(4, 1, 4));
		TemporalArea ball = TemporalArea.Ball.around(center, 2);
		int inside = 0;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-3, -3, -3), center.offset(3, 3, 3)))
			if (ball.contains(pos))
				inside++;
		// Lattice points with x² + y² + z² ≤ 4: 1 + 6 + 12 + 8 + 6.
		helper.assertTrue(inside == 33, "A ball of radius 2 should hold 33 blocks, got " + inside);
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = 200)
	public static void jumpGoesBackOnlyWithinTheField(GameTestHelper helper) {
		BlockPos center = helper.absolutePos(new BlockPos(4, 1, 4));
		BlockPos near = new BlockPos(5, 1, 4);
		BlockPos far = new BlockPos(7, 1, 4);
		TemporalRecorder recorder = new TemporalRecorder("test field", center);
		recorder.setArea(helper.getLevel(), "ball", () -> TemporalArea.Ball.around(center, 3));

		helper.startSequence()
			.thenIdle(TemporalRecorder.MIN_HISTORY + 5)
			.thenExecute(() -> {
				helper.setBlock(near, Blocks.STONE);
				helper.setBlock(far, Blocks.STONE);
			})
			.thenIdle(5)
			// The field reaches two blocks out now, though three were recorded.
			.thenExecute(() -> recorder.rewind(helper.getLevel(), 600, TemporalArea.Ball.around(center, 2)))
			.thenExecuteAfter(RewindPlayback.MIN_TICKS + 5, () -> {
				helper.assertBlockPresent(Blocks.AIR, near);
				helper.assertBlockPresent(Blocks.STONE, far);
				recorder.stop(helper.getLevel());
			})
			.thenSucceed();
	}
}
