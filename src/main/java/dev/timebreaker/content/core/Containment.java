package dev.timebreaker.content.core;

import java.util.EnumMap;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The containment around a temporal core: an emitter on each side, up to {@link #RANGE} blocks away with nothing
 * in between, facing the core. Each axis holds as much as its weaker emitter allows, so only opposite pairs count.
 *
 * @param strengths emitter strength in RPM per side of the core, 0 where there is none
 */
public record Containment(Map<Direction, Float> strengths) {
	public static final int RANGE = 4;
	/** A pair of emitters at 256 RPM holds one unit of mass. */
	public static final float RPM_PER_MASS = 256;

	public static final Containment NONE = new Containment(Map.of());

	public static Containment scan(Level level, BlockPos core) {
		Map<Direction, Float> strengths = new EnumMap<>(Direction.class);
		for (Direction side : Direction.values()) {
			for (int distance = 1; distance <= RANGE; distance++) {
				BlockPos pos = core.relative(side, distance);
				if (!level.isLoaded(pos))
					break;
				BlockState state = level.getBlockState(pos);
				if (state.isAir())
					continue;
				if (state.getBlock() instanceof ContainmentEmitterBlock
					&& ContainmentEmitterBlock.emitting(state) == side.getOpposite()
					&& level.getBlockEntity(pos) instanceof ContainmentEmitterBlockEntity emitter)
					strengths.put(side, emitter.getStrength());
				break;
			}
		}
		return new Containment(strengths);
	}

	public float strength(Direction side) {
		return strengths.getOrDefault(side, 0f);
	}

	/** What the pair on this axis can hold, in RPM: the weaker emitter of the two. */
	public float axisStrength(Direction.Axis axis) {
		return Math.min(strength(Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE)),
			strength(Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE)));
	}

	/** Most mass this containment can hold. */
	public float capacity() {
		float total = 0;
		for (Direction.Axis axis : Direction.Axis.values())
			total += axisStrength(axis);
		return total / RPM_PER_MASS;
	}

	public int emitterCount() {
		return strengths.size();
	}
}
