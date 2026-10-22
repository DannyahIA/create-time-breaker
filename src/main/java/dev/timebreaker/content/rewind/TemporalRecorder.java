package dev.timebreaker.content.rewind;

import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * A machine's hold on the {@link TimeJournal}: the area it has watched, how far back that reaches, and its rewinds. The
 * inside of a ring, or a core's temporal field.
 */
public class TemporalRecorder {
	/** A rewind needs at least this much history, in ticks. */
	public static final int MIN_HISTORY = 20;

	/** Outcome of a discharge. {@code NO_ENERGY} comes from the injector, before the recorder is asked. */
	public enum Status {
		OK,
		NO_ENERGY,
		NO_REGION,
		NO_HISTORY,
		BUSY;

		public String langKey() {
			return "gui.goggles.rewind.result." + name().toLowerCase();
		}
	}

	/** @param rewoundTicks how far back the area is going */
	public record Result(Status status, long rewoundTicks) {
		static Result failure(Status status) {
			return new Result(status, 0);
		}
	}

	// Unique to the machine, for the journal to know its area by.
	private final String owner;
	@Nullable
	private Object areaKey;
	private boolean watching;
	@Nullable
	private RewindPlayback playback;

	public TemporalRecorder(String kind, BlockPos pos) {
		owner = kind + " " + pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}

	/** Watches the inside of a ring. A different ring means a different area, whose history starts now. */
	public void setRing(ServerLevel level, List<BlockPos> segments, int diameter) {
		setArea(level, segments.isEmpty() ? null : segments, () -> RewindRegion.fromRing(level, segments, diameter));
	}

	/**
	 * Watches an area, identified by key: the same key keeps its history, a different one starts it over. A null key,
	 * or an area that comes out null, stops watching.
	 */
	public void setArea(ServerLevel level, @Nullable Object key, Supplier<TemporalArea> area) {
		if (Objects.equals(key, areaKey) && watching == (key != null))
			return;
		areaKey = key;
		TimeJournal journal = TimeJournal.get(level);
		TemporalArea made = key == null ? null : area.get();
		watching = made != null;
		if (watching)
			journal.watch(level, owner, made);
		else
			journal.unwatch(level, owner);
	}

	/** Stops watching, as when the machine is taken down. */
	public void stop(ServerLevel level) {
		areaKey = null;
		watching = false;
		TimeJournal.get(level).unwatch(level, owner);
	}

	/** Starts the history over from now, as when what made the past reachable is gone. */
	public void forget(ServerLevel level) {
		TimeJournal.get(level).restart(level, owner);
	}

	public boolean hasArea() {
		return watching;
	}

	/** Game time the area started being recorded without a break, or -1 if nothing is watched. */
	public long since(ServerLevel level) {
		return watching ? TimeJournal.get(level).since(owner) : -1;
	}

	/** Game time of the earliest moment the area can go back to, or -1 if nothing is watched. */
	public long oldest(ServerLevel level) {
		return watching ? TimeJournal.get(level).oldest(owner, level.getGameTime()) : -1;
	}

	/** Starts playing the whole area back by up to reachTicks. */
	public Result rewind(ServerLevel level, long reachTicks) {
		return rewind(level, reachTicks, null);
	}

	/** Starts playing the area back by up to reachTicks, only the part within the given area if there is one. */
	public Result rewind(ServerLevel level, long reachTicks, @Nullable TemporalArea within) {
		if (isRewinding())
			return Result.failure(Status.BUSY);
		TimeJournal journal = TimeJournal.get(level);
		TemporalArea area = journal.area(owner);
		if (!watching || area == null)
			return Result.failure(Status.NO_REGION);
		long now = level.getGameTime();
		long oldest = journal.oldest(owner, now);
		if (oldest < 0 || now - oldest < MIN_HISTORY)
			return Result.failure(Status.NO_HISTORY);
		long target = Math.max(oldest, now - reachTicks);
		playback = journal.rewind(level, within != null ? within : area, target);
		return new Result(Status.OK, now - target);
	}

	public boolean isRewinding() {
		return playback != null && !playback.isDone();
	}

	/** The rewind under way or last played, or null before the first. */
	@Nullable
	public RewindPlayback getPlayback() {
		return playback;
	}
}
