package dev.timebreaker.content.rewind;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A volume the {@link TimeJournal} watches, and so one a machine can send back: the inside of a ring, the ball of a
 * core's temporal field, or the world around a core. It is only a shape; what happened inside it lives in the journal.
 */
public sealed interface TemporalArea permits TemporalArea.Ball, TemporalArea.Columns, TemporalArea.Chunks, TemporalArea.Without {
	boolean contains(double x, double y, double z);

	default boolean contains(BlockPos pos) {
		return contains(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
	}

	default boolean contains(long pos) {
		return contains(BlockPos.getX(pos) + 0.5, BlockPos.getY(pos) + 0.5, BlockPos.getZ(pos) + 0.5);
	}

	default boolean contains(Vec3 at) {
		return contains(at.x, at.y, at.z);
	}

	/** A box around the whole area. */
	AABB bounds();

	CompoundTag write();

	static TemporalArea read(CompoundTag tag) {
		return switch (tag.getString("Shape")) {
			case "columns" -> Columns.of(new LongOpenHashSet(tag.getLongArray("Columns")), tag.getInt("MinY"), tag.getInt("MaxY"));
			case "chunks" -> new Chunks(tag.getInt("X"), tag.getInt("Z"), tag.getInt("Radius"), tag.getInt("MinY"), tag.getInt("MaxY"));
			case "without" -> new Without(read(tag.getCompound("Area")), read(tag.getCompound("Hole")));
			default -> new Ball(new Vec3(tag.getDouble("X"), tag.getDouble("Y"), tag.getDouble("Z")), tag.getDouble("Radius"));
		};
	}

	/** Every block whose centre is within radius of the centre. */
	record Ball(Vec3 center, double radius) implements TemporalArea {
		public static Ball around(BlockPos center, double radius) {
			return new Ball(Vec3.atCenterOf(center), radius);
		}

		@Override
		public boolean contains(double x, double y, double z) {
			double dx = x - center.x, dy = y - center.y, dz = z - center.z;
			return dx * dx + dy * dy + dz * dz <= radius * radius;
		}

		@Override
		public AABB bounds() {
			return new AABB(center, center).inflate(radius);
		}

		@Override
		public CompoundTag write() {
			CompoundTag tag = new CompoundTag();
			tag.putString("Shape", "ball");
			tag.putDouble("X", center.x);
			tag.putDouble("Y", center.y);
			tag.putDouble("Z", center.z);
			tag.putDouble("Radius", radius);
			return tag;
		}
	}

	/** Every chunk within radius chunks of a centre chunk, from the bottom of the world to the top: the world around a core. */
	record Chunks(int centerX, int centerZ, int radius, int minY, int maxY) implements TemporalArea {
		public static Chunks around(Level level, BlockPos center, int radius) {
			return new Chunks(center.getX() >> 4, center.getZ() >> 4, radius, level.getMinBuildHeight(), level.getMaxBuildHeight() - 1);
		}

		@Override
		public boolean contains(double x, double y, double z) {
			int chunkX = Mth.floor(x) >> 4, chunkZ = Mth.floor(z) >> 4;
			return y >= minY && y < maxY + 1 && Math.abs(chunkX - centerX) <= radius && Math.abs(chunkZ - centerZ) <= radius;
		}

		@Override
		public AABB bounds() {
			return new AABB((centerX - radius) * 16, minY, (centerZ - radius) * 16, (centerX + radius + 1) * 16, maxY + 1,
				(centerZ + radius + 1) * 16);
		}

		@Override
		public CompoundTag write() {
			CompoundTag tag = new CompoundTag();
			tag.putString("Shape", "chunks");
			tag.putInt("X", centerX);
			tag.putInt("Z", centerZ);
			tag.putInt("Radius", radius);
			tag.putInt("MinY", minY);
			tag.putInt("MaxY", maxY);
			return tag;
		}
	}

	/** One area with another cut out of it: the world around a core, less the bubble of its field. */
	record Without(TemporalArea area, TemporalArea hole) implements TemporalArea {
		@Override
		public boolean contains(double x, double y, double z) {
			return area.contains(x, y, z) && !hole.contains(x, y, z);
		}

		@Override
		public AABB bounds() {
			return area.bounds();
		}

		@Override
		public CompoundTag write() {
			CompoundTag tag = new CompoundTag();
			tag.putString("Shape", "without");
			tag.put("Area", area.write());
			tag.put("Hole", hole.write());
			return tag;
		}
	}

	/** Whole columns (block x and z, packed as a BlockPos at y 0) between two heights: the inside of a ring. */
	record Columns(LongSet columns, int minY, int maxY, AABB bounds) implements TemporalArea {
		public static Columns of(LongSet columns, int minY, int maxY) {
			int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
			for (long column : columns) {
				minX = Math.min(minX, BlockPos.getX(column));
				maxX = Math.max(maxX, BlockPos.getX(column));
				minZ = Math.min(minZ, BlockPos.getZ(column));
				maxZ = Math.max(maxZ, BlockPos.getZ(column));
			}
			AABB bounds = columns.isEmpty() ? new AABB(0, 0, 0, 0, 0, 0) : new AABB(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1);
			return new Columns(columns, minY, maxY, bounds);
		}

		@Override
		public boolean contains(double x, double y, double z) {
			int by = (int) Math.floor(y);
			return by >= minY && by <= maxY && columns.contains(BlockPos.asLong((int) Math.floor(x), 0, (int) Math.floor(z)));
		}

		@Override
		public CompoundTag write() {
			CompoundTag tag = new CompoundTag();
			tag.putString("Shape", "columns");
			tag.putLongArray("Columns", columns.toLongArray());
			tag.putInt("MinY", minY);
			tag.putInt("MaxY", maxY);
			return tag;
		}
	}
}
