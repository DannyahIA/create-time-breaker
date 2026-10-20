package dev.timebreaker.gametest;

import java.util.ArrayList;
import java.util.List;

import dev.timebreaker.TBBlocks;
import dev.timebreaker.TimeBreaker;
import dev.timebreaker.content.dynamo.ChronalDynamoBlock;
import dev.timebreaker.content.rewind.RewindRegion;
import dev.timebreaker.content.rewind.TemporalRecorder;
import dev.timebreaker.content.ring.Beam;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TimeBreaker.MOD_ID)
@PrefixGameTestTemplate(false)
public class RewindGameTests {
	private static final String EMPTY = "gametest/empty";
	private static final long START = 1000;

	/** Absolute positions of a 5x5 ring, which encloses a 3x3 area. */
	private static List<BlockPos> placeRing(GameTestHelper helper) {
		List<BlockPos> segments = new ArrayList<>();
		for (int x = 2; x <= 6; x++)
			for (int z = 2; z <= 6; z++)
				if (x == 2 || x == 6 || z == 2 || z == 6) {
					BlockPos pos = new BlockPos(x, 1, z);
					helper.setBlock(pos, TBBlocks.ELECTROMAGNET.getDefaultState());
					segments.add(helper.absolutePos(pos));
				}
		return segments;
	}

	private static TemporalRecorder recordRing(GameTestHelper helper, List<BlockPos> segments) {
		TemporalRecorder recorder = new TemporalRecorder();
		recorder.setRing(helper.getLevel(), segments, 5);
		return recorder;
	}

	@GameTest(template = EMPTY)
	public static void regionCoversRingInterior(GameTestHelper helper) {
		RewindRegion region = RewindRegion.fromRing(helper.getLevel(), placeRing(helper), 5);
		helper.assertTrue(region != null, "A closed ring should enclose an area");
		helper.assertTrue(region.columnCount() == 9, "Expected 9 columns inside, got " + region.columnCount());
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void rewindRestoresAreaButNotMachine(GameTestHelper helper) {
		List<BlockPos> segments = placeRing(helper);
		BlockPos placedLater = new BlockPos(4, 1, 4);
		BlockPos minedLater = new BlockPos(3, 1, 3);
		BlockPos chestPos = new BlockPos(5, 1, 3);
		BlockPos dynamoPos = new BlockPos(5, 1, 5);
		BlockPos outside = new BlockPos(0, 1, 0);

		helper.setBlock(minedLater, Blocks.STONE);
		helper.setBlock(chestPos, Blocks.CHEST);
		ChestBlockEntity chest = helper.getBlockEntity(chestPos);
		chest.setItem(0, new ItemStack(Items.DIAMOND));

		TemporalRecorder recorder = recordRing(helper, segments);
		helper.assertTrue(recorder.tick(helper.getLevel(), START, true), "First tick should take a snapshot");

		helper.setBlock(placedLater, Blocks.GLASS);
		helper.setBlock(minedLater, Blocks.AIR);
		chest.clearContent();
		helper.setBlock(dynamoPos, TBBlocks.CHRONAL_DYNAMO.getDefaultState()
			.setValue(ChronalDynamoBlock.AXIS, Direction.Axis.X));
		helper.setBlock(outside, Blocks.STONE);

		TemporalRecorder.Result result = recorder.rewind(helper.getLevel(), START + 100, 600);
		helper.assertTrue(result.status() == TemporalRecorder.Status.OK, "Rewind failed: " + result.status());
		helper.assertTrue(result.changedBlocks() == 2, "Expected 2 changed blocks, got " + result.changedBlocks());

		helper.assertBlockPresent(Blocks.AIR, placedLater);
		helper.assertBlockPresent(Blocks.STONE, minedLater);
		helper.assertBlockPresent(TBBlocks.CHRONAL_DYNAMO.get(), dynamoPos);
		helper.assertBlockPresent(Blocks.STONE, outside);
		ChestBlockEntity restoredChest = helper.getBlockEntity(chestPos);
		helper.assertTrue(restoredChest.getItem(0).is(Items.DIAMOND), "Chest contents were not rewound");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void rewindNeedsHistoryWithinReach(GameTestHelper helper) {
		TemporalRecorder recorder = recordRing(helper, placeRing(helper));
		helper.assertTrue(recorder.rewind(helper.getLevel(), START, 600).status() == TemporalRecorder.Status.NO_HISTORY,
			"Rewinding without history should fail");

		recorder.tick(helper.getLevel(), START, true);
		TemporalRecorder.Result result = recorder.rewind(helper.getLevel(), START + 2000, 600);
		helper.assertTrue(result.status() == TemporalRecorder.Status.OUT_OF_REACH, "Expected out of reach, got " + result.status());
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void rewindErasesTheFuture(GameTestHelper helper) {
		TemporalRecorder recorder = recordRing(helper, placeRing(helper));
		recorder.tick(helper.getLevel(), START, true);
		helper.assertTrue(!recorder.tick(helper.getLevel(), START + 10, true), "Snapshots should be spaced out");
		recorder.tick(helper.getLevel(), START + TemporalRecorder.SNAPSHOT_INTERVAL, true);

		TemporalRecorder.Result result = recorder.rewind(helper.getLevel(), START + 700, 1000);
		helper.assertTrue(result.rewoundTicks() == 700, "Should go back to the oldest snapshot in reach, went " + result.rewoundTicks());
		helper.assertTrue(recorder.getOldestSnapshotTime() == -1, "Snapshots from the erased future should be gone");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void rewindReachGrowsWithEnergy(GameTestHelper helper) {
		helper.assertTrue(Beam.rewindReachTicks(1000) == 0, "Below level 1 there is no reach");
		helper.assertTrue(Beam.rewindReachTicks(Beam.REWIND) == Beam.MIN_REWIND_REACH, "Level 1 starts at 30 seconds");
		helper.assertTrue(Beam.rewindReachTicks(3000) == 3300, "Halfway should reach 2:45, got " + Beam.rewindReachTicks(3000));
		helper.assertTrue(Beam.rewindReachTicks(Beam.DAY_ZERO) == Beam.MAX_REWIND_REACH, "Reach is capped at 5 minutes");
		helper.succeed();
	}
}
