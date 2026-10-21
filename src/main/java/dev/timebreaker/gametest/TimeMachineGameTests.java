package dev.timebreaker.gametest;

import dev.timebreaker.TimeBreaker;
import dev.timebreaker.content.core.Wormhole;
import dev.timebreaker.content.rewind.AreaSnapshot;
import dev.timebreaker.content.rewind.RewindRegion;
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
		RewindRegion ball = RewindRegion.sphere(helper.getLevel(), helper.absolutePos(new BlockPos(4, 1, 4)), 2);
		// Lattice points with x² + y² + z² ≤ 4: 1 + 6 + 12 + 8 + 6.
		helper.assertTrue(ball != null && ball.size() == 33, "A ball of radius 2 should hold 33 blocks, got " + (ball == null ? 0 : ball.size()));
		helper.assertTrue(RewindRegion.sphere(helper.getLevel(), BlockPos.ZERO, 64) == null, "Too big to record");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void jumpStepsBackNewestFirst(GameTestHelper helper) {
		BlockPos center = helper.absolutePos(new BlockPos(4, 1, 4));
		BlockPos near = new BlockPos(5, 1, 4);
		BlockPos far = new BlockPos(7, 1, 4);
		TemporalRecorder recorder = new TemporalRecorder();
		recorder.setArea("test", () -> RewindRegion.sphere(helper.getLevel(), center, 3));

		recorder.tick(helper.getLevel(), 0, true);
		helper.setBlock(near, Blocks.STONE);
		helper.setBlock(far, Blocks.STONE);
		recorder.tick(helper.getLevel(), TemporalRecorder.SNAPSHOT_INTERVAL, true);
		recorder.tick(helper.getLevel(), 2L * TemporalRecorder.SNAPSHOT_INTERVAL, true);

		long now = 2L * TemporalRecorder.SNAPSHOT_INTERVAL + 100;
		TemporalRecorder.Frames frames = recorder.framesBack(helper.getLevel(), now, TemporalRecorder.SNAPSHOT_INTERVAL + 200);
		helper.assertTrue(frames.status() == TemporalRecorder.Status.OK && frames.frames().size() == 2,
			"Two snapshots lie within reach, got " + frames.status() + " with " + frames.frames().size());
		helper.assertTrue(frames.frames().get(0).getGameTime() > frames.frames().get(1).getGameTime(), "Newest comes first");
		helper.assertTrue(frames.rewoundTicks() == TemporalRecorder.SNAPSHOT_INTERVAL + 100, "Goes back to the oldest one within reach");
		helper.assertTrue(recorder.framesBack(helper.getLevel(), now, 50).status() == TemporalRecorder.Status.OUT_OF_REACH,
			"A gap shorter than the newest snapshot's age reaches nothing");

		// The first snapshot, from before the stones, restored only within two blocks of the centre.
		TemporalRecorder.Frames all = recorder.framesBack(helper.getLevel(), now, now);
		AreaSnapshot first = all.frames().get(all.frames().size() - 1);
		first.restore(helper.getLevel(), recorder.getRegion(), pos -> pos.distSqr(center) <= 4);
		helper.assertBlockPresent(Blocks.AIR, near);
		helper.assertBlockPresent(Blocks.STONE, far);
		helper.succeed();
	}
}
