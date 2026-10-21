package dev.timebreaker.content.ring;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;

/**
 * Result of walking an accelerator ring from one conductor.
 *
 * @param segments        every conductor in walking order, empty unless the ring is closed
 * @param totalField      field the RF cavities push into the beam, after phase sync and reversed cavities
 * @param phaseSync       slowest cavity speed over the fastest, 1 when all cavities spin at the same RPM
 * @param reversedCavities cavities spinning against the rest, which push the beam backwards
 * @param problem         the position where the ring breaks the rules, when there is one to point at
 * @param recoveryCavities recovery cavities on the ring
 * @param ports            light ports on the ring's dipoles, facing away from them
 */
public record RingScan(Status status, List<BlockPos> segments, int diameter, int cavityCount, float totalField,
					   float phaseSync, int reversedCavities, @Nullable BlockPos problem, List<BlockPos> recoveryCavities,
					   List<BlockPos> ports) {

	public enum Status {
		NO_RING,
		OPEN,
		BRANCHED,
		NOT_FLAT,
		UNBENT,
		UNFOCUSED,
		TOO_SMALL,
		TOO_LARGE,
		UNLOADED,
		CLOSED;

		public String langKey() {
			return "gui.goggles.ring." + name().toLowerCase();
		}
	}

	public static RingScan failure(Status status, @Nullable BlockPos problem) {
		return new RingScan(status, List.of(), 0, 0, 0, 0, 0, problem, List.of(), List.of());
	}

	public boolean isPowered() {
		return status == Status.CLOSED && totalField > 0;
	}
}
