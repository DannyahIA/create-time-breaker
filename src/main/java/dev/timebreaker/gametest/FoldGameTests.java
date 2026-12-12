package dev.timebreaker.gametest;

import java.util.List;

import dev.timebreaker.TBBlocks;
import dev.timebreaker.TimeBreaker;
import dev.timebreaker.content.rewind.TemporalArea;
import dev.timebreaker.content.rewind.TemporalDischargerBlock;
import dev.timebreaker.content.travel.FoldCheck;
import dev.timebreaker.content.travel.FoldTransfer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Folding a core's field over to another world. The test server has no Day Zero, so the fold here moves the ball within
 * one world, shifted upwards: the same transfer, minus the change of world.
 */
@GameTestHolder(TimeBreaker.MOD_ID)
@PrefixGameTestTemplate(false)
public class FoldGameTests {
	private static final String EMPTY = "gametest/empty";

	@GameTest(template = EMPTY)
	public static void theFieldHasToTakeTheWholeMachine(GameTestHelper helper) {
		BlockPos core = helper.absolutePos(new BlockPos(4, 1, 4));
		List<BlockPos> machine = List.of(core, core.east(3), core.north(5));
		helper.assertTrue(FoldCheck.firstOutside(TemporalArea.Ball.around(core, 6), machine) == null, "A field six blocks out takes it all");
		helper.assertTrue(core.north(5).equals(FoldCheck.firstOutside(TemporalArea.Ball.around(core, 4), machine)),
			"Four blocks out it falls short of the far piece");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void aWrenchTurnsTheDischargerThroughItsModes(GameTestHelper helper) {
		TemporalDischargerBlock block = TBBlocks.TEMPORAL_DISCHARGER.get();
		BlockState state = block.defaultBlockState();
		helper.assertTrue(state.getValue(TemporalDischargerBlock.MODE) == TemporalDischargerBlock.Mode.REWIND, "It starts out rewinding");
		state = block.getRotatedBlockState(state, Direction.UP);
		helper.assertTrue(state.getValue(TemporalDischargerBlock.MODE) == TemporalDischargerBlock.Mode.TRAVEL, "Then travels back");
		state = block.getRotatedBlockState(state, Direction.UP);
		helper.assertTrue(state.getValue(TemporalDischargerBlock.MODE) == TemporalDischargerBlock.Mode.DAY_ZERO, "Then folds to Day Zero");
		state = block.getRotatedBlockState(state, Direction.UP);
		helper.assertTrue(state.getValue(TemporalDischargerBlock.MODE) == TemporalDischargerBlock.Mode.REWIND, "And round again");
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = 100)
	public static void theBallCrossesWholeAndLeavesACrater(GameTestHelper helper) {
		BlockPos center = new BlockPos(4, 1, 4);
		BlockPos chest = new BlockPos(5, 1, 4);
		BlockPos up = new BlockPos(0, 5, 0);
		helper.setBlock(center, Blocks.STONE);
		helper.setBlock(chest, Blocks.CHEST);
		((ChestBlockEntity) helper.getBlockEntity(chest)).setItem(0, new ItemStack(Items.DIAMOND));
		ArmorStand stand = helper.spawn(EntityType.ARMOR_STAND, new Vec3(4.5, 2, 3.5));
		Vec3 standStart = stand.position();

		FoldTransfer transfer = FoldTransfer.start(helper.getLevel(), helper.getLevel(), helper.absolutePos(center), 1.5, up);
		helper.assertTrue(transfer.size() > 0, "The ball should hold some blocks");
		helper.succeedWhen(() -> {
			helper.assertTrue(transfer.isDone(), "The fold should finish");
			helper.assertBlockPresent(Blocks.AIR, center);
			helper.assertBlockPresent(Blocks.AIR, chest);
			helper.assertBlockPresent(Blocks.STONE, center.offset(up));
			helper.assertBlockPresent(Blocks.CHEST, chest.offset(up));
			ChestBlockEntity moved = helper.getBlockEntity(chest.offset(up));
			helper.assertTrue(moved.getItem(0).is(Items.DIAMOND), "The chest should arrive with what it held");
			helper.assertTrue(stand.position().distanceTo(standStart.add(0, 5, 0)) < 0.5,
				"What stood in the ball should stand in the same place in it, is " + stand.position());
		});
	}
}
