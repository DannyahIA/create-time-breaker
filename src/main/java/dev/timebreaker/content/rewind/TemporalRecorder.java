package dev.timebreaker.content.rewind;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * Keeps a short history of the area inside a ring so it can be rewound.
 * History lives in memory only: it is lost when the injector unloads, and starts over whenever the ring changes.
 */
public class TemporalRecorder {
	public static final int SNAPSHOT_INTERVAL = 20 * 30;
	public static final int MAX_SNAPSHOTS = 10;

	/** Outcome of a discharge. {@code NO_ENERGY} comes from the injector, before the recorder is asked. */
	public enum Status {
		OK,
		NO_ENERGY,
		NO_REGION,
		NO_HISTORY,
		OUT_OF_REACH,
		UNLOADED;

		public String langKey() {
			return "gui.goggles.rewind.result." + name().toLowerCase();
		}
	}

	/** @param rewoundTicks how far back the area went */
	public record Result(Status status, int changedBlocks, long rewoundTicks) {
		static Result failure(Status status) {
			return new Result(status, 0, 0);
		}
	}

	private List<BlockPos> ring = List.of();
	@Nullable
	private RewindRegion region;
	// Oldest first.
	private final Deque<AreaSnapshot> history = new ArrayDeque<>();

	/** Points the recorder at a ring. A different ring means a different area, so the old history is dropped. */
	public void setRing(Level level, List<BlockPos> segments, int diameter) {
		if (segments.equals(ring))
			return;
		ring = segments;
		region = RewindRegion.fromRing(level, segments, diameter);
		history.clear();
	}

	/** Takes a snapshot when one is due. Returns whether the history changed. */
	public boolean tick(Level level, long gameTime, boolean recording) {
		if (!recording || region == null)
			return false;
		AreaSnapshot newest = history.peekLast();
		if (newest != null && gameTime - newest.getGameTime() < SNAPSHOT_INTERVAL)
			return false;
		if (!region.isLoaded(level))
			return false;

		history.addLast(AreaSnapshot.capture(level, region, gameTime));
		while (history.size() > MAX_SNAPSHOTS)
			history.removeFirst();
		return true;
	}

	/** Restores the oldest snapshot no older than {@code reachTicks}. */
	public Result rewind(Level level, long gameTime, long reachTicks) {
		if (region == null)
			return Result.failure(Status.NO_REGION);
		if (history.isEmpty())
			return Result.failure(Status.NO_HISTORY);
		if (!region.isLoaded(level))
			return Result.failure(Status.UNLOADED);

		AreaSnapshot target = null;
		for (AreaSnapshot snapshot : history) {
			if (gameTime - snapshot.getGameTime() <= reachTicks) {
				target = snapshot;
				break;
			}
		}
		if (target == null)
			return Result.failure(Status.OUT_OF_REACH);

		int changed = target.restore(level, region);
		// Everything recorded from the target onwards is a future that no longer happened.
		while (!history.isEmpty() && history.peekLast().getGameTime() >= target.getGameTime())
			history.removeLast();
		return new Result(Status.OK, changed, gameTime - target.getGameTime());
	}

	public boolean hasRegion() {
		return region != null;
	}

	@Nullable
	public RewindRegion getRegion() {
		return region;
	}

	/** Game time of the oldest snapshot, or -1 without history. */
	public long getOldestSnapshotTime() {
		AreaSnapshot oldest = history.peekFirst();
		return oldest == null ? -1 : oldest.getGameTime();
	}
}
