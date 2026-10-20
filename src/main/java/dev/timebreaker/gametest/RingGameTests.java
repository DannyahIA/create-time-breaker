package dev.timebreaker.gametest;

import java.util.ArrayList;
import java.util.List;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlock;

import dev.timebreaker.TBBlocks;
import dev.timebreaker.TimeBreaker;
import dev.timebreaker.content.dynamo.ChronalDynamoBlock;
import dev.timebreaker.content.rewind.TemporalRecorder;
import dev.timebreaker.content.ring.ElectromagnetBlock;
import dev.timebreaker.content.ring.ParticleInjectorBlock;
import dev.timebreaker.content.ring.ParticleInjectorBlockEntity;
import dev.timebreaker.content.ring.RingScan;
import dev.timebreaker.content.ring.RingScanner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Run with {@code ./gradlew runGameTestServer}. */
@GameTestHolder(TimeBreaker.MOD_ID)
@PrefixGameTestTemplate(false)
public class RingGameTests {
	private static final String EMPTY = "gametest/empty";
	private static final BlockPos RING_START = new BlockPos(2, 1, 4);

	/** Perimeter of the square from (min, 1, min) to (max, 1, max), inside the 9x3x9 empty template. */
	private static List<BlockPos> ringSegments(int min, int max) {
		List<BlockPos> segments = new ArrayList<>();
		for (int x = min; x <= max; x++)
			for (int z = min; z <= max; z++)
				if (x == min || x == max || z == min || z == max)
					segments.add(new BlockPos(x, 1, z));
		return segments;
	}

	private static void placeSegments(GameTestHelper helper, List<BlockPos> segments) {
		for (BlockPos pos : segments)
			helper.setBlock(pos, TBBlocks.ELECTROMAGNET.getDefaultState());
	}

	private static RingScan scan(GameTestHelper helper, BlockPos relative) {
		return RingScanner.scan(helper.getLevel(), helper.absolutePos(relative));
	}

	private static void assertStatus(GameTestHelper helper, RingScan scan, RingScan.Status expected) {
		helper.assertTrue(scan.status() == expected, "Expected " + expected + " but got " + scan.status());
	}

	@GameTest(template = EMPTY)
	public static void closedRing(GameTestHelper helper) {
		placeSegments(helper, ringSegments(2, 6));
		RingScan scan = scan(helper, RING_START);
		assertStatus(helper, scan, RingScan.Status.CLOSED);
		helper.assertTrue(scan.segments().size() == 16, "Expected 16 segments, got " + scan.segments().size());
		helper.assertTrue(scan.diameter() == 5, "Expected diameter 5, got " + scan.diameter());
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void openRing(GameTestHelper helper) {
		List<BlockPos> segments = ringSegments(2, 6);
		segments.remove(new BlockPos(6, 1, 4));
		placeSegments(helper, segments);
		assertStatus(helper, scan(helper, RING_START), RingScan.Status.OPEN);
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void branchedRing(GameTestHelper helper) {
		placeSegments(helper, ringSegments(2, 6));
		helper.setBlock(new BlockPos(4, 1, 1), TBBlocks.ELECTROMAGNET.getDefaultState());
		RingScan scan = scan(helper, RING_START);
		assertStatus(helper, scan, RingScan.Status.BRANCHED);
		helper.assertTrue(helper.absolutePos(new BlockPos(4, 1, 2)).equals(scan.problem()),
			"Expected the branch at the segment next to the spur, got " + scan.problem());
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void ringTooSmall(GameTestHelper helper) {
		placeSegments(helper, ringSegments(3, 5));
		assertStatus(helper, scan(helper, new BlockPos(3, 1, 4)), RingScan.Status.TOO_SMALL);
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void noRing(GameTestHelper helper) {
		assertStatus(helper, scan(helper, RING_START), RingScan.Status.NO_RING);
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = 200)
	public static void injectorPowersAndReleasesRing(GameTestHelper helper) {
		List<BlockPos> segments = ringSegments(2, 6);
		placeSegments(helper, segments);
		helper.setBlock(new BlockPos(1, 1, 4), TBBlocks.PARTICLE_INJECTOR.getDefaultState()
			.setValue(ParticleInjectorBlock.FACING, Direction.EAST));
		helper.setBlock(new BlockPos(4, 1, 7), TBBlocks.CHRONAL_DYNAMO.getDefaultState()
			.setValue(ChronalDynamoBlock.AXIS, Direction.Axis.X));
		helper.setBlock(new BlockPos(3, 1, 7), AllBlocks.CREATIVE_MOTOR.getDefaultState()
			.setValue(CreativeMotorBlock.FACING, Direction.EAST));

		BlockPos broken = new BlockPos(6, 1, 4);
		helper.startSequence()
			.thenWaitUntil(() -> segments.forEach(pos -> helper.assertBlockProperty(pos, ElectromagnetBlock.ACTIVE, true)))
			.thenExecute(() -> helper.destroyBlock(broken))
			.thenWaitUntil(() -> segments.stream()
				.filter(pos -> !pos.equals(broken))
				.forEach(pos -> helper.assertBlockProperty(pos, ElectromagnetBlock.ACTIVE, false)))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = 300)
	public static void redstoneDrivesTheBeam(GameTestHelper helper) {
		List<BlockPos> segments = ringSegments(2, 6);
		placeSegments(helper, segments);
		BlockPos injectorPos = new BlockPos(1, 1, 4);
		BlockPos redstonePos = new BlockPos(0, 1, 4);
		helper.setBlock(injectorPos, TBBlocks.PARTICLE_INJECTOR.getDefaultState()
			.setValue(ParticleInjectorBlock.FACING, Direction.EAST));
		helper.setBlock(new BlockPos(4, 1, 7), TBBlocks.CHRONAL_DYNAMO.getDefaultState()
			.setValue(ChronalDynamoBlock.AXIS, Direction.Axis.X));
		helper.setBlock(new BlockPos(3, 1, 7), AllBlocks.CREATIVE_MOTOR.getDefaultState()
			.setValue(CreativeMotorBlock.FACING, Direction.EAST));

		helper.startSequence()
			.thenWaitUntil(() -> segments.forEach(pos -> helper.assertBlockProperty(pos, ElectromagnetBlock.ACTIVE, true)))
			.thenIdle(20)
			.thenExecute(() -> helper.assertTrue(beamEnergy(helper, injectorPos) == 0, "Beam ran without redstone"))
			.thenExecute(() -> helper.setBlock(redstonePos, Blocks.REDSTONE_BLOCK))
			.thenWaitUntil(() -> helper.assertTrue(beamEnergy(helper, injectorPos) > 0, "Beam is not accelerating"))
			.thenExecute(() -> helper.setBlock(redstonePos, Blocks.AIR))
			.thenWaitUntil(() -> helper.assertTrue(beamEnergy(helper, injectorPos) == 0, "Beam was not dumped"))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = 300)
	public static void dischargerFiresWithoutPoweringInjector(GameTestHelper helper) {
		List<BlockPos> segments = ringSegments(2, 6);
		placeSegments(helper, segments);
		BlockPos injectorPos = new BlockPos(1, 1, 4);
		helper.setBlock(injectorPos, TBBlocks.PARTICLE_INJECTOR.getDefaultState()
			.setValue(ParticleInjectorBlock.FACING, Direction.EAST));
		helper.setBlock(new BlockPos(1, 1, 5), TBBlocks.TEMPORAL_DISCHARGER.getDefaultState());
		helper.setBlock(new BlockPos(4, 1, 7), TBBlocks.CHRONAL_DYNAMO.getDefaultState()
			.setValue(ChronalDynamoBlock.AXIS, Direction.Axis.X));
		helper.setBlock(new BlockPos(3, 1, 7), AllBlocks.CREATIVE_MOTOR.getDefaultState()
			.setValue(CreativeMotorBlock.FACING, Direction.EAST));

		helper.startSequence()
			.thenWaitUntil(() -> segments.forEach(pos -> helper.assertBlockProperty(pos, ElectromagnetBlock.ACTIVE, true)))
			.thenExecute(() -> helper.setBlock(new BlockPos(1, 1, 6), Blocks.REDSTONE_BLOCK))
			.thenWaitUntil(() -> {
				ParticleInjectorBlockEntity injector = helper.getBlockEntity(injectorPos);
				// The beam is far below level 1, so the discharge reaches the injector and fails for lack of energy.
				helper.assertTrue(injector.getLastDischarge() == TemporalRecorder.Status.NO_ENERGY,
					"Discharger did not reach the injector, got " + injector.getLastDischarge());
			})
			.thenIdle(40)
			.thenExecute(() -> helper.assertTrue(beamEnergy(helper, injectorPos) == 0,
				"The discharger's redstone leaked into the injector"))
			.thenSucceed();
	}

	private static float beamEnergy(GameTestHelper helper, BlockPos injectorPos) {
		ParticleInjectorBlockEntity injector = helper.getBlockEntity(injectorPos);
		return injector.getBeamEnergy();
	}
}
