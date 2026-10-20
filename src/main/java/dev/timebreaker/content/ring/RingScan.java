package dev.timebreaker.content.ring;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;

/**
 * Result of walking an accelerator ring from one segment.
 *
 * @param segments every segment in walking order, empty unless the ring is closed
 * @param problem  the segment where the walk failed, for open or branched rings
 */
public record RingScan(Status status, List<BlockPos> segments, int diameter, int dynamoCount, float totalField,
					   @Nullable BlockPos problem) {

	public enum Status {
		NO_RING,
		OPEN,
		BRANCHED,
		TOO_SMALL,
		TOO_LARGE,
		UNLOADED,
		CLOSED;

		public String langKey() {
			return "gui.goggles.ring." + name().toLowerCase();
		}
	}

	public static RingScan failure(Status status, @Nullable BlockPos problem) {
		return new RingScan(status, List.of(), 0, 0, 0, problem);
	}

	public boolean isPowered() {
		return status == Status.CLOSED && totalField > 0;
	}
}
