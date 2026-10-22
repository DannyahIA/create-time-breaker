package dev.timebreaker.content.rewind;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.kinetics.base.IRotate;

import dev.timebreaker.TBTags;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * One rewind under way: an area's journal played backwards as a time-lapse, {@link #SPEED} times faster than it
 * happened. Blocks come apart in the reverse of the order they were built, mobs walk back along their tracks with their
 * AI held, whatever died gets up and whatever was born goes. At the end everything in the area, the players in it
 * included, is as it was at the target: their inventories, health and hunger too, so nothing can be had twice. The
 * future that no longer happened is then wiped from the journal.
 */
public final class RewindPlayback {
	public static final int SPEED = 20;
	public static final int MIN_TICKS = 40;
	public static final int MAX_TICKS = 300;
	// Neighbour updates and drops are skipped while restoring; neighbours get one update pass at the end.
	private static final int RESTORE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	private final ServerLevel level;
	private final TimeJournal journal;
	private final TemporalArea area;
	private final long from;
	private final long target;
	private final int duration;
	// Newest first.
	private final List<TimeJournal.BlockChange> blockSteps;
	private final List<TimeJournal.ContentsChange> contentsSteps;
	private final List<TimeJournal.EntityEvent> eventSteps;
	private int nextBlock;
	private int nextContents;
	private int nextEvent;
	private final Map<UUID, Entity> movers = new LinkedHashMap<>();
	private final Map<UUID, Boolean> aiBefore = new HashMap<>();
	private final Set<UUID> rewound = new HashSet<>();
	private final LongSet changed = new LongOpenHashSet();
	private int elapsed;
	private boolean done;

	private RewindPlayback(ServerLevel level, TimeJournal journal, TemporalArea area, long target) {
		this.level = level;
		this.journal = journal;
		this.area = area;
		this.from = level.getGameTime();
		this.target = target;
		this.duration = durationFor(from - target);
		blockSteps = journal.blockChangesSince(target, area);
		contentsSteps = journal.contentsChangesSince(target, area);
		eventSteps = journal.eventsSince(target, area);
	}

	static RewindPlayback start(ServerLevel level, TimeJournal journal, TemporalArea area, long target) {
		RewindPlayback playback = new RewindPlayback(level, journal, area, target);
		playback.loadChunks();
		for (Entity entity : level.getEntities((Entity) null, area.bounds(), entity -> area.contains(entity.position()) && !isImmune(entity)))
			playback.follow(entity);
		return playback;
	}

	/** How long a rewind of span ticks takes to play back. */
	public static int durationFor(long span) {
		return (int) Mth.clamp(span / SPEED, MIN_TICKS, MAX_TICKS);
	}

	/** Everything the playback will touch has to be loaded: a change can only have happened in a loaded chunk. */
	private void loadChunks() {
		Set<ChunkPos> chunks = new HashSet<>();
		blockSteps.forEach(change -> chunks.add(new ChunkPos(BlockPos.of(change.pos()))));
		contentsSteps.forEach(change -> chunks.add(new ChunkPos(BlockPos.of(change.pos()))));
		eventSteps.forEach(event -> chunks.add(new ChunkPos(BlockPos.containing(event.at()))));
		for (ChunkPos chunk : chunks)
			level.getChunk(chunk.x, chunk.z);
	}

	/** Advances a tick. Returns whether it's over. */
	boolean tick() {
		if (done)
			return true;
		elapsed++;
		long cursor = elapsed >= duration ? target : from - (from - target) * elapsed / duration;
		playBackTo(cursor);
		if (elapsed < duration)
			return false;
		finish();
		return true;
	}

	/** Undoes everything after cursor, newest first, and puts the moving things where they were at cursor. */
	private void playBackTo(long cursor) {
		while (true) {
			long blockTick = nextBlock < blockSteps.size() ? blockSteps.get(nextBlock).tick() : Long.MIN_VALUE;
			long contentsTick = nextContents < contentsSteps.size() ? contentsSteps.get(nextContents).tick() : Long.MIN_VALUE;
			long eventTick = nextEvent < eventSteps.size() ? eventSteps.get(nextEvent).tick() : Long.MIN_VALUE;
			long newest = Math.max(blockTick, Math.max(contentsTick, eventTick));
			if (newest <= cursor)
				break;
			if (eventTick == newest)
				undo(eventSteps.get(nextEvent++));
			else if (contentsTick == newest)
				undo(contentsSteps.get(nextContents++));
			else
				undo(blockSteps.get(nextBlock++));
		}
		for (Iterator<Entity> it = movers.values().iterator(); it.hasNext(); ) {
			Entity entity = it.next();
			if (entity.isRemoved()) {
				it.remove();
				continue;
			}
			if (!entity.isPassenger())
				place(entity, journal.positionAt(entity.getUUID(), cursor));
		}
	}

	private void place(Entity entity, TimeJournal.Sample at) {
		if (at == null)
			return;
		if (entity instanceof ServerPlayer player) {
			player.teleportTo(level, at.x(), at.y(), at.z(), at.yRot(), at.xRot());
		} else {
			entity.moveTo(at.x(), at.y(), at.z(), at.yRot(), at.xRot());
			entity.setYHeadRot(at.yRot());
		}
		entity.setDeltaMovement(Vec3.ZERO);
		entity.fallDistance = 0;
	}

	private void undo(TimeJournal.BlockChange change) {
		BlockPos pos = BlockPos.of(change.pos());
		BlockState current = level.getBlockState(pos);
		if (isImmune(level, pos, current) || isImmune(level, pos, change.old()))
			return;
		if (current != change.old()) {
			// A container about to go back to something else mustn't spill what it holds.
			BlockEntity blockEntity = level.getBlockEntity(pos);
			if (blockEntity != null)
				Clearable.tryClear(blockEntity);
			level.setBlock(pos, change.old(), RESTORE_FLAGS);
			changed.add(change.pos());
		}
		if (change.oldContents() != null)
			loadContents(pos, change.oldContents());
	}

	private void undo(TimeJournal.ContentsChange change) {
		BlockPos pos = BlockPos.of(change.pos());
		if (!isImmune(level, pos, level.getBlockState(pos)))
			loadContents(pos, change.old());
	}

	private void loadContents(BlockPos pos, CompoundTag data) {
		BlockEntity blockEntity = level.getBlockEntity(pos);
		if (blockEntity == null)
			return;
		blockEntity.loadWithComponents(data, level.registryAccess());
		blockEntity.setChanged();
		BlockState state = level.getBlockState(pos);
		level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
	}

	private void undo(TimeJournal.EntityEvent event) {
		Entity existing = level.getEntity(event.id());
		if (event.kind() == TimeJournal.EventKind.APPEARED) {
			// Whatever was born after the target never was.
			if (existing != null && !(existing instanceof Player))
				existing.discard();
			movers.remove(event.id());
			return;
		}
		if (existing != null)
			return;
		// Whatever died gets up again, as it was the last time it was seen alive.
		CompoundTag before = journal.stateAt(event.id(), event.tick());
		CompoundTag data = before != null ? before : event.data();
		if (data == null)
			return;
		EntityType.create(data, level).ifPresent(entity -> {
			entity.moveTo(event.at().x, event.at().y, event.at().z, entity.getYRot(), entity.getXRot());
			if (entity instanceof LivingEntity living && living.getHealth() <= 0) {
				living.setHealth(living.getMaxHealth());
				living.deathTime = 0;
			}
			if (level.addFreshEntity(entity))
				follow(entity);
		});
	}

	private void follow(Entity entity) {
		movers.put(entity.getUUID(), entity);
		rewound.add(entity.getUUID());
		if (entity instanceof Mob mob) {
			aiBefore.putIfAbsent(mob.getUUID(), mob.isNoAi());
			mob.setNoAi(true);
		}
	}

	/** Puts every rewound thing in its state at the target, lets the mobs go and wipes the future from the journal. */
	private void finish() {
		for (Entity entity : movers.values()) {
			if (entity.isRemoved())
				continue;
			CompoundTag state = journal.stateAt(entity.getUUID(), target);
			if (entity instanceof ServerPlayer player) {
				if (state != null)
					TimeJournal.applyPlayerState(player, state);
			} else if (state != null) {
				entity.load(state);
			}
			place(entity, journal.positionAt(entity.getUUID(), target));
		}
		aiBefore.forEach((id, noAi) -> {
			if (level.getEntity(id) instanceof Mob mob)
				mob.setNoAi(noAi);
		});
		for (long pos : changed) {
			BlockPos blockPos = BlockPos.of(pos);
			level.blockUpdated(blockPos, level.getBlockState(blockPos).getBlock());
		}
		journal.eraseFuture(level, area, target, from, rewound);
		done = true;
	}

	/**
	 * Blocks a rewind never touches: the machine itself and anything tagged {@code timebreaker:rewind_immune},
	 * Create's rotating machinery (its kinetic networks can't be rebuilt from old data), and unbreakable blocks.
	 */
	public static boolean isImmune(Level level, BlockPos pos, BlockState state) {
		return state.is(TBTags.REWIND_IMMUNE)
			|| state.getBlock() instanceof IRotate
			|| state.getDestroySpeed(level, pos) < 0;
	}

	/** Entities a rewind leaves alone: Create's contraptions, spectators and anything tagged {@code timebreaker:rewind_immune}. */
	public static boolean isImmune(Entity entity) {
		return entity instanceof AbstractContraptionEntity
			|| entity.isSpectator()
			|| entity.getType().is(TBTags.REWIND_IMMUNE_ENTITIES);
	}

	public TemporalArea area() {
		return area;
	}

	public boolean isDone() {
		return done;
	}

	/** How far through the playback it is, from 0 to 1. */
	public float progress() {
		return Math.min(1, elapsed / (float) duration);
	}

	public int duration() {
		return duration;
	}

	public long rewoundTicks() {
		return from - target;
	}

	/** Blocks put back so far. */
	public int changedBlocks() {
		return changed.size();
	}
}
