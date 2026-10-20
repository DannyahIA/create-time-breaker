package dev.timebreaker.gametest;

import java.util.List;

import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;

import dev.timebreaker.TBBlocks;
import dev.timebreaker.TimeBreaker;
import dev.timebreaker.content.rewind.TemporalRecorder;
import dev.timebreaker.content.ring.BeamConductor;
import dev.timebreaker.content.ring.BeamPipeBlock;
import dev.timebreaker.content.ring.EncasedBeamPipeBlock;
import dev.timebreaker.content.ring.ParticleInjectorBlock;
import dev.timebreaker.content.ring.ParticleInjectorBlockEntity;
import dev.timebreaker.content.ring.RFCavityBlock;
import dev.timebreaker.content.ring.RFCavityBlockEntity;
import dev.timebreaker.content.ring.RingScan;
import dev.timebreaker.content.ring.RingScanner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Run with {@code ./gradlew runGameTestServer}. */
@GameTestHolder(TimeBreaker.MOD_ID)
@PrefixGameTestTemplate(false)
public class RingGameTests {
	private static final String EMPTY = "gametest/empty";
	/** West edge of the 5x5 test ring, where the injector looks and the first cavity goes. */
	private static final BlockPos WEST_EDGE = new BlockPos(2, 1, 4);
	private static final BlockPos EAST_EDGE = new BlockPos(6, 1, 4);
	private static final BlockPos INJECTOR = new BlockPos(1, 1, 4);

	private static RingScan scan(GameTestHelper helper, BlockPos relative) {
		return RingScanner.scan(helper.getLevel(), helper.absolutePos(relative));
	}

	private static void assertStatus(GameTestHelper helper, RingScan scan, RingScan.Status expected) {
		helper.assertTrue(scan.status() == expected, "Expected " + expected + " but got " + scan.status());
	}

	private static void placeInjector(GameTestHelper helper) {
		helper.setBlock(INJECTOR, TBBlocks.PARTICLE_INJECTOR.getDefaultState()
			.setValue(ParticleInjectorBlock.FACING, Direction.EAST));
	}

	private static float cavitySpeed(GameTestHelper helper, BlockPos pos) {
		RFCavityBlockEntity cavity = helper.getBlockEntity(pos);
		return cavity.getField();
	}

	@GameTest(template = EMPTY)
	public static void closedRing(GameTestHelper helper) {
		TestRings.buildFocused(helper);
		RingScan scan = scan(helper, WEST_EDGE);
		assertStatus(helper, scan, RingScan.Status.CLOSED);
		helper.assertTrue(scan.segments().size() == 16, "Expected 16 segments, got " + scan.segments().size());
		helper.assertTrue(scan.diameter() == 5, "Expected diameter 5, got " + scan.diameter());
		helper.assertTrue(scan.cavityCount() == 0 && scan.totalField() == 0, "A ring without cavities has no field");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void missingPipeOpensRing(GameTestHelper helper) {
		TestRings.buildFocused(helper);
		helper.setBlock(EAST_EDGE, Blocks.AIR);
		RingScan scan = scan(helper, WEST_EDGE);
		assertStatus(helper, scan, RingScan.Status.OPEN);
		helper.assertTrue(helper.absolutePos(EAST_EDGE).equals(scan.problem()), "Gap should be reported, got " + scan.problem());
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void pipesTurnCornersOnTheirOwn(GameTestHelper helper) {
		BlockPos corner = new BlockPos(4, 1, 4);
		helper.setBlock(corner, TBBlocks.BEAM_PIPE.getDefaultState());
		helper.setBlock(corner.east(), TBBlocks.BEAM_PIPE.getDefaultState());
		helper.assertBlockProperty(corner, BeamPipeBlock.SHAPE, BeamPipeBlock.Shape.X);
		helper.setBlock(corner.south(), TBBlocks.BEAM_PIPE.getDefaultState());

		BlockState state = helper.getBlockState(corner);
		helper.assertTrue(state.getValue(BeamPipeBlock.SHAPE) == BeamPipeBlock.Shape.BENT, "Pipe should bend toward its two neighbours");
		helper.assertTrue(BeamConductor.openSides(state).equals(List.of(Direction.SOUTH, Direction.EAST)),
			"Bend should open south and east, got " + BeamConductor.openSides(state));
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void junctionBranchesRing(GameTestHelper helper) {
		TestRings.buildFocused(helper);
		BlockPos junction = new BlockPos(3, 1, 2);
		helper.setBlock(junction.north(), TBBlocks.BEAM_PIPE.getDefaultState());
		TestRings.connectAll(helper, List.of(junction.north()));
		RingScan scan = scan(helper, WEST_EDGE);
		assertStatus(helper, scan, RingScan.Status.BRANCHED);
		helper.assertTrue(helper.absolutePos(junction).equals(scan.problem()), "Junction should be reported, got " + scan.problem());
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void bendWithoutDipoleLeaks(GameTestHelper helper) {
		TestRings.build(helper, 2, 6);
		assertStatus(helper, scan(helper, WEST_EDGE), RingScan.Status.UNBENT);
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void dipoleBendsNearbyCorners(GameTestHelper helper) {
		TestRings.buildFocused(helper);
		// Take the dipole off the north-west corner and put it on the pipe next to it instead.
		BlockPos corner = TestRings.CORNERS.get(0);
		helper.setBlock(corner, BeamPipeBlock.withSides(TBBlocks.BEAM_PIPE.getDefaultState(), List.of(Direction.EAST, Direction.SOUTH)));
		TestRings.encase(helper, corner.south(), TBBlocks.DIPOLE.asStack());
		assertStatus(helper, scan(helper, WEST_EDGE), RingScan.Status.CLOSED);
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void ringOnTwoLevelsIsNotFlat(GameTestHelper helper) {
		TestRings.buildFocused(helper);
		// Detour the east edge up one level.
		helper.setBlock(EAST_EDGE, Blocks.AIR);
		List<BlockPos> detour = List.of(new BlockPos(6, 2, 3), new BlockPos(6, 2, 4), new BlockPos(6, 2, 5));
		for (BlockPos pos : detour)
			helper.setBlock(pos, TBBlocks.BEAM_PIPE.getDefaultState());
		TestRings.connectAll(helper, detour);
		assertStatus(helper, scan(helper, WEST_EDGE), RingScan.Status.NOT_FLAT);
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void ringWithoutQuadrupolesIsUnfocused(GameTestHelper helper) {
		TestRings.build(helper, 2, 6);
		for (BlockPos corner : TestRings.CORNERS)
			TestRings.encase(helper, corner, TBBlocks.DIPOLE.asStack());
		assertStatus(helper, scan(helper, WEST_EDGE), RingScan.Status.UNFOCUSED);
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void ringTooSmall(GameTestHelper helper) {
		TestRings.build(helper, 3, 5);
		assertStatus(helper, scan(helper, new BlockPos(3, 1, 4)), RingScan.Status.TOO_SMALL);
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void noRing(GameTestHelper helper) {
		assertStatus(helper, scan(helper, WEST_EDGE), RingScan.Status.NO_RING);
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void encasingRules(GameTestHelper helper) {
		BlockState straight = TestRings.straightPipe(Direction.Axis.Z);
		BlockState bent = BeamPipeBlock.withSides(TBBlocks.BEAM_PIPE.getDefaultState(), List.of(Direction.NORTH, Direction.EAST));

		BlockState quadrupole = BeamPipeBlock.encasedState(TBBlocks.QUADRUPOLE.asStack(), straight);
		BlockState cavity = BeamPipeBlock.encasedState(TBBlocks.RF_CAVITY.asStack(), straight);
		BlockState dipole = BeamPipeBlock.encasedState(TBBlocks.DIPOLE.asStack(), bent);
		helper.assertTrue(quadrupole != null && quadrupole.getValue(EncasedBeamPipeBlock.AXIS) == Direction.Axis.Z,
			"Quadrupole should keep the pipe's axis");
		helper.assertTrue(cavity != null && cavity.getValue(RFCavityBlock.BEAM_AXIS) == Direction.Axis.Z,
			"RF cavity should keep the pipe's axis");
		helper.assertTrue(dipole != null && BeamConductor.openSides(dipole).equals(List.of(Direction.NORTH, Direction.EAST)),
			"Dipole should keep the bend's openings");

		helper.assertTrue(BeamPipeBlock.encasedState(TBBlocks.QUADRUPOLE.asStack(), bent) == null, "Quadrupoles need a straight pipe");
		helper.assertTrue(BeamPipeBlock.encasedState(TBBlocks.RF_CAVITY.asStack(), bent) == null, "RF cavities need a straight pipe");
		helper.assertTrue(BeamPipeBlock.encasedState(new ItemStack(Items.STONE), straight) == null, "Stone doesn't encase pipes");
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = 200)
	public static void spinningCavityFeedsTheRing(GameTestHelper helper) {
		TestRings.buildFocused(helper);
		TestRings.poweredCavity(helper, WEST_EDGE, true);
		placeInjector(helper);

		helper.succeedWhen(() -> {
			ParticleInjectorBlockEntity injector = helper.getBlockEntity(INJECTOR);
			helper.assertTrue(injector.getRingField() == 16, "Expected 16 chronons from a 16 RPM cavity, got " + injector.getRingField());
		});
	}

	@GameTest(template = EMPTY, timeoutTicks = 200)
	public static void reversedCavityCancelsTheOther(GameTestHelper helper) {
		TestRings.buildFocused(helper);
		TestRings.poweredCavity(helper, WEST_EDGE, true);
		TestRings.poweredCavity(helper, EAST_EDGE, false);

		helper.succeedWhen(() -> {
			helper.assertTrue(cavitySpeed(helper, WEST_EDGE) != 0 && cavitySpeed(helper, EAST_EDGE) != 0, "Cavities are not spinning yet");
			RingScan scan = scan(helper, WEST_EDGE);
			helper.assertTrue(scan.reversedCavities() == 1, "Expected one reversed cavity, got " + scan.reversedCavities());
			helper.assertTrue(scan.totalField() == 0, "Opposite cavities should cancel out, got " + scan.totalField());
		});
	}

	@GameTest(template = EMPTY, timeoutTicks = 200)
	public static void phaseSyncScalesTheField(GameTestHelper helper) {
		TestRings.buildFocused(helper);
		TestRings.poweredCavity(helper, WEST_EDGE, true);
		BlockPos fastMotor = TestRings.poweredCavity(helper, EAST_EDGE, true);
		CreativeMotorBlockEntity motor = helper.getBlockEntity(fastMotor);
		motor.generatedSpeed.setValue(32);

		helper.succeedWhen(() -> {
			helper.assertTrue(Math.abs(cavitySpeed(helper, EAST_EDGE)) == 32, "Fast cavity is not at 32 RPM yet");
			RingScan scan = scan(helper, WEST_EDGE);
			helper.assertTrue(scan.phaseSync() == 0.5f, "16 and 32 RPM should be 50% in phase, got " + scan.phaseSync());
			helper.assertTrue(scan.totalField() == 24, "Expected (16 + 32) * 0.5 = 24, got " + scan.totalField());
		});
	}

	@GameTest(template = EMPTY, timeoutTicks = 300)
	public static void redstoneDrivesTheBeam(GameTestHelper helper) {
		TestRings.buildFocused(helper);
		TestRings.poweredCavity(helper, WEST_EDGE, true);
		placeInjector(helper);
		BlockPos redstonePos = new BlockPos(0, 1, 4);

		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(ringField(helper) > 0, "Ring has no field yet"))
			.thenIdle(20)
			.thenExecute(() -> helper.assertTrue(beamEnergy(helper) == 0, "Beam ran without redstone"))
			.thenExecute(() -> helper.setBlock(redstonePos, Blocks.REDSTONE_BLOCK))
			.thenWaitUntil(() -> helper.assertTrue(beamEnergy(helper) > 0, "Beam is not accelerating"))
			.thenExecute(() -> helper.setBlock(redstonePos, Blocks.AIR))
			.thenWaitUntil(() -> helper.assertTrue(beamEnergy(helper) == 0, "Beam was not dumped"))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = 300)
	public static void dischargerFiresWithoutPoweringInjector(GameTestHelper helper) {
		TestRings.buildFocused(helper);
		TestRings.poweredCavity(helper, WEST_EDGE, true);
		placeInjector(helper);
		helper.setBlock(new BlockPos(1, 1, 5), TBBlocks.TEMPORAL_DISCHARGER.getDefaultState());

		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(ringField(helper) > 0, "Ring has no field yet"))
			.thenExecute(() -> helper.setBlock(new BlockPos(1, 1, 6), Blocks.REDSTONE_BLOCK))
			.thenWaitUntil(() -> {
				ParticleInjectorBlockEntity injector = helper.getBlockEntity(INJECTOR);
				// The beam is far below level 1, so the discharge reaches the injector and fails for lack of energy.
				helper.assertTrue(injector.getLastDischarge() == TemporalRecorder.Status.NO_ENERGY,
					"Discharger did not reach the injector, got " + injector.getLastDischarge());
			})
			.thenIdle(40)
			.thenExecute(() -> helper.assertTrue(beamEnergy(helper) == 0, "The discharger's redstone leaked into the injector"))
			.thenSucceed();
	}

	private static float beamEnergy(GameTestHelper helper) {
		ParticleInjectorBlockEntity injector = helper.getBlockEntity(INJECTOR);
		return injector.getBeamEnergy();
	}

	private static float ringField(GameTestHelper helper) {
		ParticleInjectorBlockEntity injector = helper.getBlockEntity(INJECTOR);
		return injector.getRingField();
	}
}
