package dev.timebreaker.content.rewind;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * Keeps a short history of an area so it can be rewound: the inside of a ring, or a core's temporal field.
 * History lives in memory only: it is lost when its block unloads, and starts over whenever the area changes.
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
		UNLOADED,
		BUSY;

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

	/** @param frames snapshots to restore one after another, newest first, ending with the target */
	public record Frames(Status status, List<AreaSnapshot> frames, long rewoundTicks) {
		static Frames failure(Status status) {
			return new Frames(status, List.of(), 0);
		}
	}

	@Nullable
	private Object areaKey;
	@Nullable
	private RewindRegion region;
	// Oldest first.
	private final Deque<AreaSnapshot> history = new ArrayDeque<>();

	/** Points the recorder at a ring. A different ring means a different area, so the old history is dropped. */
	public void setRing(Level level, List<BlockPos> segments, int diameter) {
		setArea(segments, () -> RewindRegion.fromRing(level, segments, diameter));
	}

	/**
	 * Points the recorder at an area, identified by key. A different key means a different area, so the old history is
	 * dropped; the same one keeps it.
	 */
	public void setArea(Object key, Supplier<RewindRegion> area) {
		if (Objects.equals(key, areaKey))
			return;
		areaKey = key;
		region = area.get();
		history.clear();
	}

	/** Drops the history, as when what made it reachable is gone. */
	public void forget() {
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

	/**
	 * Every snapshot between now and the oldest one within reach, newest first, for a rewind played back step by step.
	 * Leaves the history alone: call {@link #forgetFrom} once the rewind is done.
	 */
	public Frames framesBack(Level level, long gameTime, long reachTicks) {
		if (region == null)
			return Frames.failure(Status.NO_REGION);
		if (history.isEmpty())
			return Frames.failure(Status.NO_HISTORY);
		if (!region.isLoaded(level))
			return Frames.failure(Status.UNLOADED);
		List<AreaSnapshot> frames = new ArrayList<>();
		var newestFirst = history.descendingIterator();
		while (newestFirst.hasNext()) {
			AreaSnapshot snapshot = newestFirst.next();
			if (gameTime - snapshot.getGameTime() > reachTicks)
				break;
			frames.add(snapshot);
		}
		if (frames.isEmpty())
			return Frames.failure(Status.OUT_OF_REACH);
		return new Frames(Status.OK, frames, gameTime - frames.get(frames.size() - 1).getGameTime());
	}

	/** Everything recorded from the target onwards is a future that no longer happened. */
	public void forgetFrom(AreaSnapshot target) {
		while (!history.isEmpty() && history.peekLast().getGameTime() >= target.getGameTime())
			history.removeLast();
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
