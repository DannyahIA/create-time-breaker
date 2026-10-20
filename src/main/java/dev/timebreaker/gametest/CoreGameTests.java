package dev.timebreaker.gametest;

import dev.timebreaker.TBBlocks;
import dev.timebreaker.TimeBreaker;
import dev.timebreaker.content.ring.Beam;
import dev.timebreaker.content.ring.ParticleInjectorBlock;
import dev.timebreaker.content.travel.TemporalChamberBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TimeBreaker.MOD_ID)
@PrefixGameTestTemplate(false)
public class CoreGameTests {
	private static final String EMPTY = "gametest/empty";

	@GameTest(template = EMPTY)
	public static void coreChargesFromTheBeam(GameTestHelper helper) {
		float charge = 0;
		int ticks = 0;
		while (charge < 1 && ticks < 10_000) {
			charge = TemporalChamberBlockEntity.nextCharge(charge, Beam.DAY_ZERO);
			ticks++;
		}
		helper.assertTrue(Math.abs(ticks - TemporalChamberBlockEntity.CHARGE_TICKS) <= 1,
			"A Day Zero beam should charge the core in " + TemporalChamberBlockEntity.CHARGE_TICKS + " ticks, took " + ticks);
		helper.assertTrue(TemporalChamberBlockEntity.nextCharge(1, Beam.DAY_ZERO * 2) == 1, "Charge is capped at full");

		float halfway = 0;
		for (int i = 0; i < TemporalChamberBlockEntity.CHARGE_TICKS; i++)
			halfway = TemporalChamberBlockEntity.nextCharge(halfway, Beam.DAY_ZERO / 2);
		helper.assertTrue(Math.abs(halfway - 0.5f) < 0.01f, "Half the energy should charge half as fast, got " + halfway);
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void coreDrainsWithoutABeam(GameTestHelper helper) {
		helper.assertTrue(TemporalChamberBlockEntity.nextCharge(0.5f, Beam.REWIND - 1) < 0.5f, "A weak beam can't hold the charge");
		float charge = 1;
		for (int i = 0; i < TemporalChamberBlockEntity.DRAIN_TICKS; i++)
			charge = TemporalChamberBlockEntity.nextCharge(charge, 0);
		helper.assertTrue(charge == 0, "An unfed core should drain completely, still at " + charge);
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = 200)
	public static void coreFindsTheRingAroundIt(GameTestHelper helper) {
		TestRings.buildFocused(helper);
		helper.setBlock(new BlockPos(1, 1, 4), TBBlocks.PARTICLE_INJECTOR.getDefaultState()
			.setValue(ParticleInjectorBlock.FACING, Direction.EAST));
		BlockPos inside = new BlockPos(4, 1, 4);
		BlockPos outside = new BlockPos(0, 1, 0);
		helper.setBlock(inside, TBBlocks.TEMPORAL_CHAMBER.getDefaultState());
		helper.setBlock(outside, TBBlocks.TEMPORAL_CHAMBER.getDefaultState());

		helper.startSequence()
			.thenWaitUntil(() -> {
				TemporalChamberBlockEntity core = helper.getBlockEntity(inside);
				helper.assertTrue(core.isInRing(), "Core inside the ring should find it");
			})
			.thenExecute(() -> {
				TemporalChamberBlockEntity core = helper.getBlockEntity(outside);
				helper.assertTrue(!core.isInRing(), "Core outside the ring should not");
			})
			.thenSucceed();
	}
}
