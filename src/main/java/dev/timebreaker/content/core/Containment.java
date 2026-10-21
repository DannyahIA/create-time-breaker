package dev.timebreaker.content.core;

import java.util.EnumMap;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The containment around a temporal core: an emitter on each side, up to {@link Vessel#MAX_RADIUS} blocks away with
 * nothing in between, facing the core. Each emitter fires a beam of charge into the hole. A charged black hole
 * (Reissner–Nordström) is the only kind an electric field can push, and the push only holds it still where the
 * forces balance, so each axis holds as much as its weaker emitter allows and only opposite pairs count.
 *
 * @param strengths emitter strength in RPM per side of the core, 0 where there is none
 * @param distances how far each emitter is from the core, in blocks
 */
public record Containment(Map<Direction, Float> strengths, Map<Direction, Integer> distances) {
	/** A pair of emitters at 128 RPM holds one unit of mass. */
	public static final float RPM_PER_MASS = 128;

	public static final Containment NONE = new Containment(Map.of(), Map.of());

	public Containment(Map<Direction, Float> strengths) {
		this(strengths, Map.of());
	}

	public static Containment scan(Level level, BlockPos core) {
		Map<Direction, Float> strengths = new EnumMap<>(Direction.class);
		Map<Direction, Integer> distances = new EnumMap<>(Direction.class);
		for (Direction side : Direction.values()) {
			for (int distance = 1; distance <= Vessel.MAX_RADIUS; distance++) {
				BlockPos pos = core.relative(side, distance);
				if (!level.isLoaded(pos))
					break;
				BlockState state = level.getBlockState(pos);
				if (state.isAir())
					continue;
				if (state.getBlock() instanceof ContainmentEmitterBlock
					&& ContainmentEmitterBlock.emitting(state) == side.getOpposite()
					&& level.getBlockEntity(pos) instanceof ContainmentEmitterBlockEntity emitter) {
					strengths.put(side, emitter.getStrength());
					distances.put(side, distance);
				}
				break;
			}
		}
		return new Containment(strengths, distances);
	}

	public float strength(Direction side) {
		return strengths.getOrDefault(side, 0f);
	}

	/** How far the emitter on this side is, or 0 without one. */
	public int distance(Direction side) {
		return distances.getOrDefault(side, 0);
	}

	/** What the pair on this axis can hold, in RPM: the weaker emitter of the two. */
	public float axisStrength(Direction.Axis axis) {
		return Math.min(strength(Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE)),
			strength(Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE)));
	}

	/** Most mass the emitters' beams can hold. */
	public float capacity() {
		float total = 0;
		for (Direction.Axis axis : Direction.Axis.values())
			total += axisStrength(axis);
		return total / RPM_PER_MASS;
	}

	/** Free space between the core and its nearest emitter: the hole has to stay clear of it. */
	public float room() {
		float room = Float.POSITIVE_INFINITY;
		for (int distance : distances.values())
			room = Math.min(room, distance - 0.5f);
		return room;
	}

	public int emitterCount() {
		return strengths.size();
	}
}
