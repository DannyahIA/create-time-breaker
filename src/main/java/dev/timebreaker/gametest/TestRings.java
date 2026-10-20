package dev.timebreaker.gametest;

import java.util.ArrayList;
import java.util.List;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlock;

import dev.timebreaker.TBBlocks;
import dev.timebreaker.content.ring.BeamPipeBlock;
import dev.timebreaker.content.ring.DipoleBlock;
import dev.timebreaker.content.ring.EncasedBeamPipeBlock;
import dev.timebreaker.content.ring.RFCavityBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.state.BlockState;

/** Builds square test rings at y = 1 inside the 9x3x9 empty template. */
final class TestRings {
	private TestRings() {}

	/**
	 * Dipoles on the four corners and bare pipes along the edges of the square from (min, 1, min) to (max, 1, max).
	 * Returns every segment's relative position.
	 */
	static List<BlockPos> build(GameTestHelper helper, int min, int max) {
		List<BlockPos> segments = new ArrayList<>();
		for (int x = min; x <= max; x++) {
			for (int z = min; z <= max; z++) {
				boolean edgeX = x == min || x == max;
				boolean edgeZ = z == min || z == max;
				if (!edgeX && !edgeZ)
					continue;
				BlockPos pos = new BlockPos(x, 1, z);
				helper.setBlock(pos, edgeX && edgeZ ? dipole(x == min, z == min) : pipe(edgeZ ? Direction.Axis.X : Direction.Axis.Z));
				segments.add(pos);
			}
		}
		return segments;
	}

	/** The 5x5 ring with quadrupoles in the middle of its north and south edges, so it is focused. */
	static List<BlockPos> buildFocused(GameTestHelper helper) {
		List<BlockPos> segments = build(helper, 2, 6);
		encase(helper, new BlockPos(4, 1, 2), TBBlocks.QUADRUPOLE.getDefaultState());
		encase(helper, new BlockPos(4, 1, 6), TBBlocks.QUADRUPOLE.getDefaultState());
		return segments;
	}

	static BlockState pipe(Direction.Axis axis) {
		return TBBlocks.BEAM_PIPE.getDefaultState().setValue(BeamPipeBlock.AXIS, axis);
	}

	/** Corner opening toward the inside of the square. */
	private static BlockState dipole(boolean west, boolean north) {
		Direction facing = west ? (north ? Direction.EAST : Direction.NORTH) : (north ? Direction.SOUTH : Direction.WEST);
		return TBBlocks.DIPOLE.getDefaultState().setValue(DipoleBlock.FACING, facing);
	}

	/** Swaps the pipe at pos for an encased piece along the same axis. */
	static void encase(GameTestHelper helper, BlockPos pos, BlockState housing) {
		Direction.Axis axis = helper.getBlockState(pos).getValue(BeamPipeBlock.AXIS);
		helper.setBlock(pos, housing.hasProperty(EncasedBeamPipeBlock.AXIS)
			? housing.setValue(EncasedBeamPipeBlock.AXIS, axis)
			: housing.setValue(RFCavityBlock.BEAM_AXIS, axis));
	}

	/** RF cavity at pos, driven by a creative motor above it (or below it, which spins it the other way). */
	static BlockPos poweredCavity(GameTestHelper helper, BlockPos pos, boolean motorAbove) {
		encase(helper, pos, TBBlocks.RF_CAVITY.getDefaultState());
		BlockPos motor = motorAbove ? pos.above() : pos.below();
		helper.setBlock(motor, AllBlocks.CREATIVE_MOTOR.getDefaultState()
			.setValue(CreativeMotorBlock.FACING, motorAbove ? Direction.DOWN : Direction.UP));
		return motor;
	}
}
