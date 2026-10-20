package dev.timebreaker.gametest;

import java.util.Map;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlock;

import dev.timebreaker.TBBlocks;
import dev.timebreaker.TimeBreaker;
import dev.timebreaker.content.core.BlackHole;
import dev.timebreaker.content.core.Containment;
import dev.timebreaker.content.core.ContainmentEmitterBlock;
import dev.timebreaker.content.core.FallingSingularity;
import dev.timebreaker.content.ring.Beam;
import dev.timebreaker.content.ring.ParticleInjectorBlock;
import dev.timebreaker.content.travel.TemporalChamberBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TimeBreaker.MOD_ID)
@PrefixGameTestTemplate(false)
public class CoreGameTests {
	private static final String EMPTY = "gametest/empty";
	private static final float DAY_ZERO_FEED = BlackHole.feedRate(Beam.DAY_ZERO);

	@GameTest(template = EMPTY)
	public static void holeIsSeededAboveCriticalMass(GameTestHelper helper) {
		BlackHole hole = new BlackHole();
		helper.assertTrue(hole.tick(Beam.DAY_ZERO, 1) == BlackHole.Event.IGNITED, "A Day Zero beam inside containment should light a hole");
		float critical = BlackHole.criticalMass(DAY_ZERO_FEED);
		helper.assertTrue(Math.abs(critical - 0.1f) < 1e-4, "Critical mass at Day Zero should be 0.1, got " + critical);
		helper.assertTrue(Math.abs(hole.getMass() - BlackHole.SEED_FACTOR * critical) < 1e-4, "Seed should sit just above critical");
		helper.assertTrue(BlackHole.criticalMass(BlackHole.feedRate(Beam.REWIND)) > critical,
			"Weaker beams need heavier seeds, since Hawking loss grows as the hole shrinks");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void noHoleWithoutContainmentOrBeam(GameTestHelper helper) {
		BlackHole hole = new BlackHole();
		helper.assertTrue(hole.tick(Beam.DAY_ZERO, 0) == BlackHole.Event.NONE, "No containment, no hole");
		helper.assertTrue(hole.tick(Beam.REWIND - 1, 1) == BlackHole.Event.NONE, "Below level 1 the beam can't make one");
		helper.assertTrue(hole.getMass() == 0, "Nothing should have been lit");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void fedHoleGrowsToCapacity(GameTestHelper helper) {
		BlackHole hole = new BlackHole();
		for (int i = 0; i < 2000; i++)
			hole.tick(Beam.DAY_ZERO, 1);
		helper.assertTrue(hole.getMass() == 1, "Containment should cap the hole at its capacity, got " + hole.getMass());
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void smallHolesEvaporateBigOnesLinger(GameTestHelper helper) {
		BlackHole small = new BlackHole();
		small.tick(Beam.DAY_ZERO, 1);
		int ticks = 0;
		BlackHole.Event event = BlackHole.Event.NONE;
		while (event != BlackHole.Event.EVAPORATED && ticks < 1000) {
			event = small.tick(0, 1);
			ticks++;
		}
		helper.assertTrue(event == BlackHole.Event.EVAPORATED && ticks < 60,
			"An unfed seed should flash away within its M³/3K lifetime, took " + ticks);

		BlackHole big = new BlackHole();
		big.load(1, 0);
		for (int i = 0; i < 1200; i++)
			big.tick(0, 1);
		helper.assertTrue(big.getMass() > 0.9f, "A 1-mass hole should barely shrink in a minute, got " + big.getMass());
		helper.assertTrue(Math.abs(BlackHole.lifetimeTicks(1) - 20_000) < 1, "Lifetime should be M³/3K");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void weakContainmentBreaches(GameTestHelper helper) {
		BlackHole hole = new BlackHole();
		hole.load(1, 0);
		BlackHole.Event event = BlackHole.Event.NONE;
		int ticks = 0;
		while (event == BlackHole.Event.NONE && ticks < 100) {
			event = hole.tick(Beam.DAY_ZERO, 0.5f);
			ticks++;
		}
		helper.assertTrue(event == BlackHole.Event.BREACH && ticks == BlackHole.BREACH_TICKS,
			"Holding 1 mass with 0.5 capacity should breach after " + BlackHole.BREACH_TICKS + " ticks, got " + event + " after " + ticks);
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void containmentCountsBalancedPairs(GameTestHelper helper) {
		Containment containment = new Containment(Map.of(
			Direction.EAST, 256f, Direction.WEST, 256f,
			Direction.NORTH, 256f, Direction.SOUTH, 128f,
			Direction.UP, 256f));
		helper.assertTrue(containment.capacity() == 1.5f,
			"A full X pair (1) plus a Z pair held back by its slower side (0.5) and a lone emitter (0) should hold 1.5, got "
				+ containment.capacity());
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = 200)
	public static void coreFindsItsContainment(GameTestHelper helper) {
		BlockPos core = new BlockPos(4, 1, 4);
		helper.setBlock(core, TBBlocks.TEMPORAL_CHAMBER.getDefaultState());
		// Emitters two blocks west and east of the core, shafts pointing away from it, driven by creative motors.
		helper.setBlock(new BlockPos(2, 1, 4), TBBlocks.CONTAINMENT_EMITTER.getDefaultState().setValue(ContainmentEmitterBlock.FACING, Direction.WEST));
		helper.setBlock(new BlockPos(1, 1, 4), AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(CreativeMotorBlock.FACING, Direction.EAST));
		helper.setBlock(new BlockPos(6, 1, 4), TBBlocks.CONTAINMENT_EMITTER.getDefaultState().setValue(ContainmentEmitterBlock.FACING, Direction.EAST));
		helper.setBlock(new BlockPos(7, 1, 4), AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(CreativeMotorBlock.FACING, Direction.WEST));

		helper.succeedWhen(() -> {
			TemporalChamberBlockEntity chamber = helper.getBlockEntity(core);
			helper.assertTrue(chamber.getCapacity() == 16f / Containment.RPM_PER_MASS,
				"A 16 RPM pair should hold 16/256 mass, got " + chamber.getCapacity());
		});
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

	@GameTest(template = EMPTY, timeoutTicks = 100)
	public static void freedHoleFallsAndSwallows(GameTestHelper helper) {
		BlockPos floor = new BlockPos(4, 1, 4);
		helper.setBlock(floor, Blocks.STONE);
		Vec3 start = helper.absoluteVec(new Vec3(4.5, 2.5, 4.5));
		FallingSingularity.spawn(helper.getLevel(), start, 1);

		helper.succeedWhen(() -> helper.assertBlockPresent(Blocks.AIR, floor));
	}
}
