package dev.timebreaker.gametest;

import java.util.ArrayList;
import java.util.List;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlock;

import dev.timebreaker.TBBlocks;
import dev.timebreaker.content.ring.BeamConductor;
import dev.timebreaker.content.ring.BeamPipeBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** Builds square test rings at y = 1 inside the 9x3x9 empty template. */
final class TestRings {
	static final List<BlockPos> CORNERS = List.of(new BlockPos(2, 1, 2), new BlockPos(6, 1, 2), new BlockPos(6, 1, 6), new BlockPos(2, 1, 6));

	private TestRings() {}

	/**
	 * Bare pipes around the square from (min, 1, min) to (max, 1, max); the corners bend on their own.
	 * Returns every segment's relative position.
	 */
	static List<BlockPos> build(GameTestHelper helper, int min, int max) {
		List<BlockPos> segments = new ArrayList<>();
		for (int x = min; x <= max; x++) {
			for (int z = min; z <= max; z++) {
				if (x != min && x != max && z != min && z != max)
					continue;
				BlockPos pos = new BlockPos(x, 1, z);
				helper.setBlock(pos, TBBlocks.BEAM_PIPE.getDefaultState());
				segments.add(pos);
			}
		}
		connectAll(helper, segments);
		return segments;
	}

	/**
	 * Placing a block state directly skips the connection logic a player's placement runs,
	 * so every pipe joins up with its neighbours here afterwards.
	 */
	static void connectAll(GameTestHelper helper, List<BlockPos> positions) {
		for (BlockPos pos : positions) {
			BlockState state = helper.getBlockState(pos);
			if (state.getBlock() instanceof BeamPipeBlock)
				helper.setBlock(pos, BeamPipeBlock.connect(state, Direction.EAST, helper.getLevel(), helper.absolutePos(pos)));
		}
	}

	/** The 5x5 ring with a dipole on each corner and quadrupoles in the middle of the north and south edges. */
	static List<BlockPos> buildFocused(GameTestHelper helper) {
		List<BlockPos> segments = build(helper, 2, 6);
		for (BlockPos corner : CORNERS)
			encase(helper, corner, TBBlocks.DIPOLE.asStack());
		encase(helper, new BlockPos(4, 1, 2), TBBlocks.QUADRUPOLE.asStack());
		encase(helper, new BlockPos(4, 1, 6), TBBlocks.QUADRUPOLE.asStack());
		return segments;
	}

	static BlockState straightPipe(Direction.Axis axis) {
		return BeamPipeBlock.withSides(TBBlocks.BEAM_PIPE.getDefaultState(), BeamConductor.straight(axis));
	}

	/** Encases the pipe at pos the way a player would, by using the housing on it. */
	static void encase(GameTestHelper helper, BlockPos pos, ItemStack housing) {
		BlockState encased = BeamPipeBlock.encasedState(housing, helper.getBlockState(pos));
		helper.assertTrue(encased != null, "Could not encase the pipe at " + pos + " with " + housing);
		helper.setBlock(pos, encased);
	}

	/** RF cavity at pos, driven by a creative motor above it (or below it, which spins it the other way). */
	static BlockPos poweredCavity(GameTestHelper helper, BlockPos pos, boolean motorAbove) {
		encase(helper, pos, TBBlocks.RF_CAVITY.asStack());
		BlockPos motor = motorAbove ? pos.above() : pos.below();
		helper.setBlock(motor, AllBlocks.CREATIVE_MOTOR.getDefaultState()
			.setValue(CreativeMotorBlock.FACING, motorAbove ? Direction.DOWN : Direction.UP));
		return motor;
	}
}
