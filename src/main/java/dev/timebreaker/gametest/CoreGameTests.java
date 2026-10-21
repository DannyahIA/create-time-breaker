package dev.timebreaker.gametest;

import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlock;

import dev.timebreaker.TBBlocks;
import dev.timebreaker.TBDamageTypes;
import dev.timebreaker.TimeBreaker;
import dev.timebreaker.content.core.BlackHole;
import dev.timebreaker.content.core.Containment;
import dev.timebreaker.content.core.ContainmentEmitterBlock;
import dev.timebreaker.content.core.FallingSingularity;
import dev.timebreaker.content.core.FieldClock;
import dev.timebreaker.content.core.Gravity;
import dev.timebreaker.content.core.Vessel;
import dev.timebreaker.content.ring.Beam;
import dev.timebreaker.content.ring.ParticleInjectorBlock;
import dev.timebreaker.content.travel.TemporalChamberBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TimeBreaker.MOD_ID)
@PrefixGameTestTemplate(false)
public class CoreGameTests {
	private static final String EMPTY = "gametest/empty";
	/** 9×9×9 of air, room for a vessel around a core in the middle. */
	private static final String VESSEL = "gametest/vessel";
	private static final String GRAVITY = "gravity";
	private static final float DAY_ZERO_FEED = BlackHole.feedRate(Beam.DAY_ZERO);

	@GameTest(template = EMPTY)
	public static void holeIsSeededAboveCriticalMass(GameTestHelper helper) {
		BlackHole hole = new BlackHole();
		helper.assertTrue(hole.tick(Beam.DAY_ZERO, 1, BlackHole.VACUUM) == BlackHole.Event.IGNITED,
			"A Day Zero beam inside containment should light a hole");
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
		helper.assertTrue(hole.tick(Beam.DAY_ZERO, 0, BlackHole.VACUUM) == BlackHole.Event.NONE, "No containment, no hole");
		helper.assertTrue(hole.tick(Beam.REWIND - 1, 1, BlackHole.VACUUM) == BlackHole.Event.NONE,
			"Below level 1 the beam can't make one");
		helper.assertTrue(hole.getMass() == 0, "Nothing should have been lit");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void fedHoleGrowsToCapacity(GameTestHelper helper) {
		BlackHole hole = new BlackHole();
		for (int i = 0; i < 2000; i++)
			hole.tick(Beam.DAY_ZERO, 1, BlackHole.VACUUM);
		helper.assertTrue(hole.getMass() == 1, "Containment should cap the hole at its capacity, got " + hole.getMass());
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void smallHolesEvaporateBigOnesLinger(GameTestHelper helper) {
		BlackHole small = new BlackHole();
		small.tick(Beam.DAY_ZERO, 1, BlackHole.VACUUM);
		int ticks = 0;
		BlackHole.Event event = BlackHole.Event.NONE;
		while (event != BlackHole.Event.EVAPORATED && ticks < 1000) {
			event = small.tick(0, 1, BlackHole.VACUUM);
			ticks++;
		}
		helper.assertTrue(event == BlackHole.Event.EVAPORATED && ticks < 60,
			"An unfed seed should flash away within its M³/3K lifetime, took " + ticks);

		BlackHole big = new BlackHole();
		big.load(1, 0);
		for (int i = 0; i < 1200; i++)
			big.tick(0, 1, BlackHole.VACUUM);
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
			event = hole.tick(Beam.DAY_ZERO, 0.5f, BlackHole.VACUUM);
			ticks++;
		}
		helper.assertTrue(event == BlackHole.Event.BREACH && ticks == BlackHole.BREACH_TICKS,
			"Holding 1 mass with 0.5 capacity should breach after " + BlackHole.BREACH_TICKS + " ticks, got " + event + " after " + ticks);
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void airFeedsHolesAboveTheBondiMass(GameTestHelper helper) {
		float bondi = BlackHole.BONDI_MASS;
		helper.assertTrue(Math.abs(BlackHole.accretionRate(bondi, BlackHole.OPEN_AIR) - BlackHole.evaporationRate(bondi)) < 1e-9,
			"Air accretion should match Hawking radiation exactly at the Bondi mass");
		helper.assertTrue(BlackHole.accretionRate(5, BlackHole.VACUUM) == 0, "Nothing to accrete in vacuum");

		helper.assertTrue(unfedAfter(0.6f, BlackHole.OPEN_AIR, 400) > 0.6f, "A hole over the Bondi mass should grow in open air");
		helper.assertTrue(unfedAfter(0.4f, BlackHole.OPEN_AIR, 400) < 0.4f, "A hole under it should still evaporate in open air");
		helper.assertTrue(unfedAfter(0.6f, BlackHole.VACUUM, 400) < 0.6f, "In vacuum even a heavy hole only evaporates");
		helper.succeed();
	}

	private static float unfedAfter(float mass, float airDensity, int ticks) {
		BlackHole hole = new BlackHole();
		hole.load(mass, 0);
		for (int i = 0; i < ticks; i++)
			hole.tick(0, 10, airDensity);
		return hole.getMass();
	}

	@GameTest(template = EMPTY)
	public static void leakGivesTimeBeforeTheHoleBreaksLoose(GameTestHelper helper) {
		BlackHole exposed = new BlackHole();
		exposed.load(1, 0);
		BlackHole.Event event = BlackHole.Event.NONE;
		int ticks = 0;
		while (event == BlackHole.Event.NONE && ticks < 2000) {
			event = exposed.tick(Beam.DAY_ZERO, 1, BlackHole.OPEN_AIR);
			ticks++;
		}
		helper.assertTrue(event == BlackHole.Event.BREACH,
			"A full hole in open air keeps swallowing air past what the containment holds, and breaks loose; got " + event);
		// Growing by e every five minutes, it takes ln(1.1) of that to pass the breaking point: about half a minute.
		helper.assertTrue(ticks > 20 * 25 && ticks < 20 * 35, "That should take about half a minute to fix the leak, took " + ticks);

		BlackHole sealed = new BlackHole();
		sealed.load(1, 0);
		for (int i = 0; i < 200; i++)
			helper.assertTrue(sealed.tick(Beam.DAY_ZERO, 1, BlackHole.VACUUM) == BlackHole.Event.NONE,
				"The same hole in vacuum should stay put");
		helper.assertTrue(sealed.getMass() == 1, "and stay full, got " + sealed.getMass());
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void eddingtonLimitKeepsGrowthExponential(GameTestHelper helper) {
		helper.assertTrue(BlackHole.accretionRate(4, BlackHole.OPEN_AIR) == 4f / BlackHole.SALPETER_TICKS,
			"A big hole in air should accrete at the Eddington limit, not the Bondi rate");
		BlackHole loose = new BlackHole();
		loose.load(4, 0);
		for (int i = 0; i < BlackHole.SALPETER_TICKS; i++)
			loose.drift(BlackHole.OPEN_AIR);
		double expected = 4 * Math.E;
		helper.assertTrue(Math.abs(loose.getMass() - expected) / expected < 0.01,
			"Over one Salpeter time it should grow by e, to " + expected + ", got " + loose.getMass());
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void ringFieldHoldsLooseHolesByEnergy(GameTestHelper helper) {
		helper.assertTrue(TemporalChamberBlockEntity.trapCapacity(7000) == 7, "A 7000 beam should hold 7 mass in place");
		helper.assertTrue(TemporalChamberBlockEntity.trapCapacity(0) == 0, "With no beam nothing holds it up");
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = 200)
	public static void looseHoleEatsItsSurroundings(GameTestHelper helper) {
		BlockPos middle = new BlockPos(4, 1, 4);
		BlockPos bedrock = new BlockPos(3, 1, 4);
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-1, -1, -1), middle.offset(1, 1, 1)))
			helper.setBlock(pos, Blocks.STONE);
		helper.setBlock(bedrock, Blocks.BEDROCK);
		Vec3 center = helper.absoluteVec(Vec3.atCenterOf(middle));
		helper.onEachTick(() -> Gravity.swallowBlocks(helper.getLevel(), center, 1.8f, 6, helper.absolutePos(middle)));

		helper.succeedWhen(() -> {
			for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-1, -1, -1), middle.offset(1, 1, 1)))
				if (!pos.equals(middle) && !pos.equals(bedrock))
					helper.assertBlockPresent(Blocks.AIR, pos);
			helper.assertBlockPresent(Blocks.STONE, middle);
			helper.assertBlockPresent(Blocks.BEDROCK, bedrock);
		});
	}

	@GameTest(template = EMPTY)
	public static void tiersFollowMass(GameTestHelper helper) {
		helper.assertTrue(BlackHole.Tier.of(0.1f) == BlackHole.Tier.MICRO, "A fresh seed is a micro hole");
		helper.assertTrue(BlackHole.Tier.of(0.25f) == BlackHole.Tier.PRIMORDIAL, "0.25 mass is primordial");
		helper.assertTrue(BlackHole.Tier.of(TemporalChamberBlockEntity.TRIP_MASS) == BlackHole.Tier.STELLAR,
			"A trip to Day Zero takes a stellar hole");
		helper.assertTrue(BlackHole.Tier.of(3) == BlackHole.Tier.INTERMEDIATE, "3 mass is intermediate");
		helper.assertTrue(BlackHole.Tier.of(6) == BlackHole.Tier.SUPERMASSIVE, "6 mass is supermassive");
		helper.assertTrue(BlackHole.discHeat(1) == 1 && Math.abs(BlackHole.discHeat(16) - 0.5f) < 1e-6,
			"Disc temperature should fall as M^(-1/4)");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void fieldEndsWhereClocksRunFivePercentSlow(GameTestHelper helper) {
		float rs = BlackHole.schwarzschildRadius(2);
		float field = BlackHole.fieldRadius(2);
		double dilation = 1 - Math.sqrt(1 - rs / field);
		helper.assertTrue(Math.abs(dilation - BlackHole.FIELD_DILATION) < 1e-5,
			"Gravitational time dilation at the hoops should be 5%, got " + dilation);
		helper.assertTrue(field / rs > 10, "The hoops should sit about ten Schwarzschild radii out, got " + field / rs);
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void finerClocksReachFurther(GameTestHelper helper) {
		float rs = BlackHole.schwarzschildRadius(3);
		float previous = 0;
		for (FieldClock clock : FieldClock.values()) {
			float field = BlackHole.fieldRadius(3, clock.precision);
			double dilation = 1 - Math.sqrt(1 - rs / field);
			helper.assertTrue(Math.abs(dilation - clock.precision) / clock.precision < 1e-3,
				clock + " should put the hoops where clocks run " + clock.precision + " slow, got " + dilation);
			helper.assertTrue(field > previous, clock + " should reach further than the clock before it");
			previous = field;
		}
		helper.assertTrue(!FieldClock.OPTICAL_LATTICE_CLOCK.locksOnto(BlackHole.Tier.STELLAR), "An optical clock can't lock onto a stellar hole");
		helper.assertTrue(FieldClock.OPTICAL_LATTICE_CLOCK.locksOnto(BlackHole.Tier.SUPERMASSIVE), "but it can onto a supermassive one");
		helper.assertTrue(FieldClock.INTERNAL.finer(FieldClock.CESIUM_CLOCK) == FieldClock.CESIUM_CLOCK, "Cesium is finer than the core's own clock");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void containmentCountsBalancedPairs(GameTestHelper helper) {
		Containment containment = new Containment(Map.of(
			Direction.EAST, 256f, Direction.WEST, 256f,
			Direction.NORTH, 256f, Direction.SOUTH, 128f,
			Direction.UP, 256f));
		helper.assertTrue(containment.capacity() == 3f,
			"A full X pair (2) plus a Z pair held back by its slower side (1) and a lone emitter (0) should hold 3, got "
				+ containment.capacity());
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void holeMustClearTheNearestWall(GameTestHelper helper) {
		Containment containment = new Containment(Map.of(Direction.EAST, 256f, Direction.WEST, 256f),
			Map.of(Direction.EAST, 3, Direction.WEST, 6));
		helper.assertTrue(containment.room() == 2.5f, "The nearest emitter, 3 blocks out, leaves 2.5 of room");
		float fits = BlackHole.massFitting(containment.room());
		float isco = BlackHole.schwarzschildRadius(fits) * BlackHole.ISCO_FACTOR;
		helper.assertTrue(Math.abs(isco - 2.5f) < 1e-5, "The biggest hole that fits should have its innermost orbit at the wall");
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
				"A 16 RPM pair should hold 16/" + Containment.RPM_PER_MASS + " mass, got " + chamber.getCapacity());
			helper.assertTrue(chamber.getContainment().distance(Direction.EAST) == 2, "The emitters are two blocks out");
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

	// Tests with loose entities run in their own batch, after the falling singularity above is gone.
	@GameTest(template = VESSEL, timeoutTicks = 100, batch = GRAVITY)
	public static void holePullsInAndTearsApart(GameTestHelper helper) {
		Vec3 center = helper.absoluteVec(new Vec3(4.5, 4.5, 4.5));
		Pig pig = helper.spawn(EntityType.PIG, new Vec3(4.5, 4, 8));
		helper.onEachTick(() -> Gravity.pull(helper.getLevel(), center, 2, entity -> entity == pig));

		helper.succeedWhen(() -> {
			helper.assertTrue(!pig.isAlive(), "The pig should have been pulled in");
			helper.assertTrue(pig.getLastDamageSource() != null && pig.getLastDamageSource().is(TBDamageTypes.SPAGHETTIFICATION),
				"and torn apart by the tides");
		});
	}

	/** One test for everything with glass in it, so no other test's vessel ends up in the flood. */
	@GameTest(template = VESSEL, timeoutTicks = 200, batch = GRAVITY)
	public static void vesselSealsShieldsAndLeaks(GameTestHelper helper) {
		BlockPos core = new BlockPos(4, 4, 4);
		BlockPos gap = new BlockPos(4, 4, 6);
		for (BlockPos pos : BlockPos.betweenClosed(core.offset(-2, -2, -2), core.offset(2, 2, 2)))
			if (Math.max(Math.abs(pos.getX() - 4), Math.max(Math.abs(pos.getY() - 4), Math.abs(pos.getZ() - 4))) == 2)
				helper.setBlock(pos, TBBlocks.CONTAINMENT_GLASS.get());
		helper.setBlock(new BlockPos(4, 3, 7), Blocks.STONE);
		BlockPos regulator = new BlockPos(2, 5, 5);
		helper.setBlock(regulator, TBBlocks.FIELD_REGULATOR.getDefaultState());

		AtomicReference<Vessel> vessel = new AtomicReference<>(Vessel.scan(helper.getLevel(), helper.absolutePos(core)));
		helper.assertTrue(vessel.get().sealed(), "A closed shell of containment glass should seal, regulator and all");
		helper.assertTrue(vessel.get().regulators().contains(helper.absolutePos(regulator).asLong()),
			"The vessel should know the regulator built into its wall");
		helper.assertTrue(vessel.get().innerRadius() == 1.5f, "Walls two blocks out leave 1.5 of room, got " + vessel.get().innerRadius());
		helper.assertTrue(vessel.get().contains(helper.absolutePos(new BlockPos(3, 5, 4))), "Blocks inside belong to the vessel");
		helper.assertTrue(!vessel.get().contains(helper.absolutePos(new BlockPos(4, 4, 7))), "Blocks outside don't");

		// Armour stands: they have physics, so a pull would move them, but no AI to wander off on their own.
		Vec3 center = helper.absoluteVec(Vec3.atCenterOf(core));
		ArmorStand inside = helper.spawn(EntityType.ARMOR_STAND, new Vec3(3.5, 3, 3.5));
		ArmorStand outside = helper.spawn(EntityType.ARMOR_STAND, new Vec3(4.5, 4, 7.5));
		double startZ = outside.getZ();
		helper.onEachTick(() -> Gravity.pull(helper.getLevel(), center, 2,
			entity -> vessel.get().contains(BlockPos.containing(entity.getBoundingBox().getCenter()))));

		helper.startSequence()
			.thenExecuteAfter(40, () -> {
				helper.assertTrue(!inside.isAlive(), "Inside the vessel the hole still gets you");
				helper.assertTrue(outside.isAlive() && Math.abs(outside.getZ() - startZ) < 0.1,
					"Outside the glass nothing should pull");
			})
			.thenExecute(() -> {
				helper.setBlock(gap, Blocks.AIR);
				vessel.set(Vessel.scan(helper.getLevel(), helper.absolutePos(core)));
				helper.assertTrue(vessel.get().state() == Vessel.State.LEAKING, "One missing pane should leak, got " + vessel.get().state());
				helper.assertTrue(helper.absolutePos(gap).equals(vessel.get().leak()),
					"The leak should be found at the gap, got " + vessel.get().leak());
			})
			.thenSucceed();
	}
}
