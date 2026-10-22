package dev.timebreaker.gametest;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;

import dev.timebreaker.TBBlocks;
import dev.timebreaker.TimeBreaker;
import dev.timebreaker.content.rewind.RewindPlayback;
import dev.timebreaker.content.rewind.RewindRegion;
import dev.timebreaker.content.rewind.TemporalArea;
import dev.timebreaker.content.rewind.TemporalRecorder;
import dev.timebreaker.content.rewind.TimeJournal;
import dev.timebreaker.content.ring.Beam;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TimeBreaker.MOD_ID)
@PrefixGameTestTemplate(false)
public class RewindGameTests {
	private static final String EMPTY = "gametest/empty";
	// Every rewind in these tests spans less than MIN_TICKS * SPEED, so it plays back in MIN_TICKS.
	private static final int PLAYBACK = RewindPlayback.MIN_TICKS + 5;
	// Long enough a history to rewind.
	private static final int SETTLE = TemporalRecorder.MIN_HISTORY + 5;

	/** Absolute positions of a 5x5 ring, which encloses a 3x3 area. */
	private static List<BlockPos> placeRing(GameTestHelper helper) {
		return TestRings.buildFocused(helper).stream()
			.map(helper::absolutePos)
			.toList();
	}

	private static TemporalRecorder recorder(GameTestHelper helper, String name) {
		return new TemporalRecorder("test " + name, helper.absolutePos(BlockPos.ZERO));
	}

	private static TemporalRecorder recordBall(GameTestHelper helper, String name, BlockPos center, int radius) {
		TemporalRecorder recorder = recorder(helper, name);
		recorder.setArea(helper.getLevel(), "ball", () -> TemporalArea.Ball.around(helper.absolutePos(center), radius));
		return recorder;
	}

	@GameTest(template = EMPTY)
	public static void regionCoversRingInterior(GameTestHelper helper) {
		TemporalArea area = RewindRegion.fromRing(helper.getLevel(), placeRing(helper), 5);
		helper.assertTrue(area instanceof TemporalArea.Columns columns && columns.columns().size() == 9,
			"A closed 5x5 ring should enclose 9 columns");
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = 400)
	public static void rewindPlaysTheAreaBackButNotTheMachine(GameTestHelper helper) {
		List<BlockPos> segments = placeRing(helper);
		BlockPos placedLater = new BlockPos(4, 1, 4);
		BlockPos minedLater = new BlockPos(3, 1, 3);
		BlockPos chestPos = new BlockPos(5, 1, 3);
		BlockPos machinePos = new BlockPos(5, 1, 5);
		BlockPos outside = new BlockPos(0, 1, 0);

		helper.setBlock(minedLater, Blocks.STONE);
		helper.setBlock(chestPos, Blocks.CHEST);
		((ChestBlockEntity) helper.getBlockEntity(chestPos)).setItem(0, new ItemStack(Items.DIAMOND));
		TemporalRecorder recorder = recorder(helper, "ring");
		recorder.setRing(helper.getLevel(), segments, 5);

		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> {
				helper.setBlock(placedLater, Blocks.GLASS);
				helper.setBlock(minedLater, Blocks.AIR);
				((ChestBlockEntity) helper.getBlockEntity(chestPos)).setItem(0, ItemStack.EMPTY);
				helper.setBlock(machinePos, TBBlocks.DIPOLE.getDefaultState());
				helper.setBlock(outside, Blocks.STONE);
			})
			// The chest's change is noted on the next round of states.
			.thenIdle(TimeJournal.STATE_INTERVAL + 5)
			.thenExecute(() -> {
				TemporalRecorder.Result result = recorder.rewind(helper.getLevel(), 20 * 60);
				helper.assertTrue(result.status() == TemporalRecorder.Status.OK, "Rewind failed: " + result.status());
				helper.assertTrue(recorder.isRewinding(), "A rewind plays out over time");
			})
			.thenExecuteAfter(PLAYBACK, () -> {
				helper.assertTrue(!recorder.isRewinding(), "The rewind should be over");
				helper.assertBlockPresent(Blocks.AIR, placedLater);
				helper.assertBlockPresent(Blocks.STONE, minedLater);
				helper.assertBlockPresent(TBBlocks.DIPOLE.get(), machinePos);
				helper.assertBlockPresent(Blocks.STONE, outside);
				ChestBlockEntity chest = helper.getBlockEntity(chestPos);
				helper.assertTrue(chest.getItem(0).is(Items.DIAMOND), "Chest contents were not rewound");
				int changed = recorder.getPlayback().changedBlocks();
				helper.assertTrue(changed == 2, "Expected 2 blocks put back, got " + changed);
				recorder.stop(helper.getLevel());
			})
			.thenSucceed();
	}

	@GameTest(template = EMPTY)
	public static void rewindNeedsAnAreaAndSomeHistory(GameTestHelper helper) {
		helper.assertTrue(recorder(helper, "idle").rewind(helper.getLevel(), 600).status() == TemporalRecorder.Status.NO_REGION,
			"Nothing watched, nothing to rewind");
		TemporalRecorder recorder = recorder(helper, "fresh");
		recorder.setRing(helper.getLevel(), placeRing(helper), 5);
		TemporalRecorder.Result result = recorder.rewind(helper.getLevel(), 600);
		helper.assertTrue(result.status() == TemporalRecorder.Status.NO_HISTORY, "Just started recording, got " + result.status());
		recorder.stop(helper.getLevel());
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = 300)
	public static void rewindGoesOnlyAsFarAsItsReach(GameTestHelper helper) {
		BlockPos early = new BlockPos(3, 1, 4);
		BlockPos late = new BlockPos(5, 1, 4);
		TemporalRecorder recorder = recordBall(helper, "reach", new BlockPos(4, 1, 4), 3);
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> helper.setBlock(early, Blocks.STONE))
			.thenIdle(40)
			.thenExecute(() -> helper.setBlock(late, Blocks.STONE))
			.thenIdle(5)
			.thenExecute(() -> recorder.rewind(helper.getLevel(), 25))
			.thenExecuteAfter(PLAYBACK, () -> {
				helper.assertBlockPresent(Blocks.STONE, early);
				helper.assertBlockPresent(Blocks.AIR, late);
				// Once more with all the reach there is: the rest of the history goes too.
				recorder.rewind(helper.getLevel(), 20 * 60);
			})
			.thenExecuteAfter(PLAYBACK, () -> {
				helper.assertBlockPresent(Blocks.AIR, early);
				helper.assertBlockPresent(Blocks.AIR, late);
				recorder.stop(helper.getLevel());
			})
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = 300)
	public static void rewindWalksEntitiesBackAndRaisesTheDead(GameTestHelper helper) {
		ArmorStand walker = helper.spawn(EntityType.ARMOR_STAND, new BlockPos(3, 1, 4));
		ArmorStand victim = helper.spawn(EntityType.ARMOR_STAND, new BlockPos(5, 1, 4));
		UUID victimId = victim.getUUID();
		UUID[] newborn = new UUID[1];
		Vec3[] start = new Vec3[1];
		TemporalRecorder[] recorder = new TemporalRecorder[1];

		helper.startSequence()
			// The stands land first, so the recording starts with them standing still.
			.thenIdle(SETTLE)
			.thenExecute(() -> {
				start[0] = walker.position();
				recorder[0] = recordBall(helper, "entities", new BlockPos(4, 1, 4), 4);
			})
			.thenIdle(SETTLE)
			.thenExecute(() -> {
				walker.teleportTo(start[0].x + 2, start[0].y, start[0].z + 1);
				victim.kill();
				newborn[0] = helper.spawn(EntityType.ARMOR_STAND, new BlockPos(4, 1, 3)).getUUID();
			})
			.thenIdle(6)
			.thenExecute(() -> recorder[0].rewind(helper.getLevel(), 20 * 60))
			.thenExecuteAfter(PLAYBACK, () -> {
				helper.assertTrue(walker.position().distanceTo(start[0]) < 0.1,
					"The walker should be back where it started, is " + walker.position() + " not " + start[0]);
				helper.assertTrue(helper.getLevel().getEntity(victimId) != null, "The dead should get up");
				helper.assertTrue(helper.getLevel().getEntity(newborn[0]) == null, "What was born since should be gone");
				recorder[0].stop(helper.getLevel());
			})
			.thenSucceed();
	}

	/**
	 * What a rewind puts back on a player inside the area. A whole rewind with a player in it isn't tested here: the
	 * test server's mock players have no real connection, and Create's syncing to them stops the server.
	 */
	@GameTest(template = EMPTY)
	public static void playerStateComesBackWhole(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ServerPlayer player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "test-traveller"),
			ClientInformation.createDefault());
		player.getInventory().add(new ItemStack(Items.DIAMOND, 3));
		player.setHealth(7);
		player.getFoodData().setFoodLevel(5);
		player.setExperienceLevels(4);
		CompoundTag state = TimeJournal.playerState(player);

		player.getInventory().clearContent();
		player.getInventory().add(new ItemStack(Items.DIRT));
		player.setHealth(20);
		player.getFoodData().setFoodLevel(20);
		player.setExperienceLevels(0);
		TimeJournal.applyPlayerState(player, state);

		helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 3 && player.getInventory().countItem(Items.DIRT) == 0,
			"The inventory should be as it was");
		helper.assertTrue(player.getHealth() == 7, "And the health, got " + player.getHealth());
		helper.assertTrue(player.getFoodData().getFoodLevel() == 5, "And the hunger");
		helper.assertTrue(player.experienceLevel == 4, "And the experience");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void journalKeepsItsHistoryThroughASave(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		TimeJournal journal = TimeJournal.get(level);
		String owner = "test save " + helper.absolutePos(BlockPos.ZERO);
		TemporalArea area = TemporalArea.Ball.around(helper.absolutePos(new BlockPos(4, 1, 4)), 3);
		journal.watch(level, owner, area);
		helper.setBlock(new BlockPos(4, 1, 4), Blocks.STONE);

		CompoundTag saved = journal.save(new CompoundTag(), level.registryAccess());
		TimeJournal copy = TimeJournal.load(saved, level.registryAccess());
		journal.unwatch(level, owner);
		helper.assertTrue(area.equals(copy.area(owner)), "The watched area should come back");
		helper.assertTrue(copy.since(owner) == journal.since(owner) || journal.since(owner) == -1, "So should when it started");
		List<TimeJournal.BlockChange> changes = copy.blockChangesSince(copy.since(owner) - 1, area);
		helper.assertTrue(changes.size() == 1 && changes.get(0).old().isAir(), "And the change, with what it replaced");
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
