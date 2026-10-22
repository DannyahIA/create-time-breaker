package dev.timebreaker.content.rewind;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import org.jetbrains.annotations.Nullable;

import dev.timebreaker.TBServerConfig;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * What changed, and when, in the areas machines watch: the history a rewind plays back. One per dimension, saved with
 * the world.
 *
 * <ul>
 *   <li><b>Blocks</b>: every change, with the state and block entity data it replaced, caught as it happens in
 *       {@code LevelChunk.setBlockState} (by mixin). Players, water, pistons and explosions alike.</li>
 *   <li><b>Block entity contents</b>: a chest filled or a furnace smelting doesn't change the block, so block entities
 *       that report a change ({@code setChanged}, by mixin) are compared every {@link #STATE_INTERVAL} ticks with
 *       what they held before.</li>
 *   <li><b>Entities</b>: a track of where each one was every {@link #TRACK_INTERVAL} ticks, the ones that appeared
 *       and the ones that died or went away (with their data, to bring them back), and their state now and then.</li>
 *   <li><b>Players</b>: a track, and their inventory, health, hunger and experience now and then.</li>
 * </ul>
 * Areas are registered here by their machines and stay watched while the machine's own chunk is unloaded, so the
 * record has no holes: an area can go back as far as it has been watched without a break, up to the configured
 * history. Machines start rewinds through here too ({@link #rewind}); while one plays back, its area isn't recorded.
 */
public final class TimeJournal extends SavedData {
	public static final String NAME = "timebreaker_journal";
	/** Entities are sampled this often, in ticks: smooth enough to watch them walk back. */
	public static final int TRACK_INTERVAL = 2;
	/** Block entity contents, entity states and players' inventories are noted this often, in ticks. */
	public static final int STATE_INTERVAL = 100;
	/** Entities are tracked this far outside an area too, so the ones that walked in can walk back out. */
	public static final double TRACK_MARGIN = 8;
	/** Past this many block changes the oldest go, and every area's history starts after them. */
	public static final int MAX_BLOCK_CHANGES = 2_000_000;

	// Journals with areas to watch: the mixins look here, so a world without machines pays nothing.
	private static final Map<ServerLevel, TimeJournal> WATCHING = new ConcurrentHashMap<>();
	// Left out when telling whether an entity's state changed: they change all the time, or are tracked anyway.
	private static final Set<String> RESTLESS = Set.of("Pos", "Motion", "Rotation", "FallDistance", "Fire", "Air", "OnGround",
		"PortalCooldown", "HurtTime", "HurtByTimestamp", "Brain", "Age", "PickupDelay", "Sleeping");

	public record Watch(TemporalArea area, long since) {}

	/** A block that changed at tick, what was there before, and the player who changed it if one did. */
	public record BlockChange(long tick, long pos, BlockState old, @Nullable CompoundTag oldContents, @Nullable UUID actor) {}

	/** A block entity whose contents changed by tick, and what it held before. */
	public record ContentsChange(long tick, long pos, CompoundTag old) {}

	public enum EventKind {
		APPEARED,
		REMOVED
	}

	/**
	 * An entity that appeared, or died or went away, at tick, and the player who brought that about if one did. A
	 * removed one keeps its data to come back with.
	 */
	public record EntityEvent(long tick, UUID id, EventKind kind, Vec3 at, @Nullable CompoundTag data, @Nullable UUID actor) {}

	/** A player opening a block entity at tick, a chest say: whatever it holds from then on is down to them. */
	public record Touch(long tick, long pos, UUID actor) {}

	public record StateFrame(long tick, CompoundTag data) {}

	public record Sample(double x, double y, double z, float yRot, float xRot) {}

	private final Map<String, Watch> watches = new LinkedHashMap<>();
	// All oldest first.
	private final ArrayDeque<BlockChange> blocks = new ArrayDeque<>();
	private final ArrayDeque<ContentsChange> contents = new ArrayDeque<>();
	private final ArrayDeque<EntityEvent> events = new ArrayDeque<>();
	private final ArrayDeque<Touch> touches = new ArrayDeque<>();
	private final Map<UUID, Track> tracks = new HashMap<>();
	private final Map<UUID, List<StateFrame>> states = new HashMap<>();
	// Not saved: block entity data as last seen, to tell what a change replaced, and the ones that reported changes.
	private final Map<Long, CompoundTag> knownContents = new HashMap<>();
	private final LongSet dirtyContents = new LongOpenHashSet();
	private final List<RewindPlayback> playbacks = new ArrayList<>();
	// Not saved: the players doing something this tick and where they stand, to tell who changed what, and the entities a
	// player is taking, throwing or killing.
	private final Map<UUID, Vec3> acting = new HashMap<>();
	private long actingTick = -1;
	private final Map<UUID, UUID> entityActors = new HashMap<>();
	@Nullable
	private AABB watchedBounds;

	public static TimeJournal get(ServerLevel level) {
		TimeJournal journal = level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(TimeJournal::new, TimeJournal::load), NAME);
		journal.activate(level);
		return journal;
	}

	private void activate(ServerLevel level) {
		if (watches.isEmpty())
			WATCHING.remove(level);
		else
			WATCHING.put(level, this);
	}

	/** Hooks the journal into the game: it ticks with each level and hears entities and chunks come and go. */
	public static void listen(IEventBus bus) {
		bus.addListener((LevelEvent.Load event) -> {
			if (event.getLevel() instanceof ServerLevel level)
				get(level);
		});
		bus.addListener((LevelTickEvent.Post event) -> {
			if (event.getLevel() instanceof ServerLevel level)
				levelTick(level);
		});
		bus.addListener((EntityJoinLevelEvent event) -> entityJoined(event.getEntity(), event.loadedFromDisk()));
		bus.addListener((PlayerInteractEvent.RightClickBlock event) -> playerActed(event.getEntity(), event.getPos()));
		bus.addListener((PlayerInteractEvent.LeftClickBlock event) -> playerActed(event.getEntity(), null));
		bus.addListener((PlayerInteractEvent.RightClickItem event) -> playerActed(event.getEntity(), null));
		bus.addListener((PlayerInteractEvent.EntityInteract event) -> playerActed(event.getEntity(), null));
		bus.addListener((BlockEvent.BreakEvent event) -> playerActed(event.getPlayer(), null));
		bus.addListener((ItemEntityPickupEvent.Pre event) -> entityHandled(event.getItemEntity(), event.getPlayer()));
		bus.addListener((ItemTossEvent event) -> entityHandled(event.getEntity(), event.getPlayer()));
		bus.addListener((LivingDropsEvent event) -> {
			if (event.getSource().getEntity() instanceof Player killer)
				event.getDrops().forEach(drop -> entityHandled(drop, killer));
		});
		bus.addListener((EntityLeaveLevelEvent event) -> entityLeft(event.getEntity()));
		bus.addListener((ChunkEvent.Load event) -> {
			if (event.getLevel() instanceof ServerLevel level && event.getChunk() instanceof LevelChunk chunk)
				chunkLoaded(level, chunk);
		});
		// The levels belonged to a server that has stopped.
		bus.addListener((ServerStoppedEvent event) -> WATCHING.clear());
	}

	// ---------------------------------------------------------------------------------------------------------------
	// Areas

	/**
	 * Starts watching an area for owner, or keeps watching it if it's the one already watched. A different area starts
	 * the owner's history over.
	 */
	public void watch(ServerLevel level, String owner, TemporalArea area) {
		Watch current = watches.get(owner);
		if (current != null && current.area().equals(area))
			return;
		watches.put(owner, new Watch(area, level.getGameTime()));
		watchedBounds = null;
		activate(level);
		noteContents(level, area);
		setDirty();
	}

	public void unwatch(ServerLevel level, String owner) {
		if (watches.remove(owner) == null)
			return;
		watchedBounds = null;
		activate(level);
		setDirty();
	}

	/** Starts the owner's history over from now, as when what made its past reachable is gone. */
	public void restart(ServerLevel level, String owner) {
		Watch current = watches.get(owner);
		if (current == null)
			return;
		watches.put(owner, new Watch(current.area(), level.getGameTime()));
		setDirty();
	}

	@Nullable
	public TemporalArea area(String owner) {
		Watch watch = watches.get(owner);
		return watch == null ? null : watch.area();
	}

	/** When the owner's area started being watched without a break, or -1 if it isn't. */
	public long since(String owner) {
		Watch watch = watches.get(owner);
		return watch == null ? -1 : watch.since();
	}

	/** The earliest time the owner's area can go back to, or -1 if it isn't watched. */
	public long oldest(String owner, long now) {
		Watch watch = watches.get(owner);
		if (watch == null)
			return -1;
		return Math.max(watch.since(), now - historyTicks());
	}

	public static long historyTicks() {
		return 20L * 60 * TBServerConfig.historyMinutes();
	}

	private boolean records(double x, double y, double z) {
		AABB bounds = bounds();
		if (bounds == null || !bounds.contains(x, y, z))
			return false;
		for (RewindPlayback playback : playbacks)
			if (playback.area().contains(x, y, z))
				return false;
		for (Watch watch : watches.values())
			if (watch.area().contains(x, y, z))
				return true;
		return false;
	}

	private boolean records(BlockPos pos) {
		return records(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
	}

	@Nullable
	private AABB bounds() {
		if (watchedBounds == null && !watches.isEmpty()) {
			AABB union = null;
			for (Watch watch : watches.values())
				union = union == null ? watch.area().bounds() : union.minmax(watch.area().bounds());
			watchedBounds = union;
		}
		return watchedBounds;
	}

	// ---------------------------------------------------------------------------------------------------------------
	// Recording

	/** From the chunk mixin, before a block changes. */
	public static void beforeBlockChange(Level level, LevelChunk chunk, BlockPos pos, BlockState next) {
		if (!(level instanceof ServerLevel serverLevel))
			return;
		TimeJournal journal = WATCHING.get(serverLevel);
		if (journal != null)
			journal.noteBlock(serverLevel, chunk, pos, next);
	}

	private void noteBlock(ServerLevel level, LevelChunk chunk, BlockPos pos, BlockState next) {
		BlockState old = chunk.getBlockState(pos);
		if (old == next || !records(pos))
			return;
		CompoundTag oldContents = null;
		if (old.hasBlockEntity()) {
			BlockEntity blockEntity = chunk.getBlockEntities().get(pos);
			if (blockEntity != null)
				oldContents = blockEntity.saveWithoutMetadata(level.registryAccess());
		}
		if (!old.is(next.getBlock())) {
			knownContents.remove(pos.asLong());
			dirtyContents.remove(pos.asLong());
		}
		blocks.addLast(new BlockChange(level.getGameTime(), pos.asLong(), old, oldContents, actorNear(level.getGameTime(), Vec3.atCenterOf(pos))));
		if (blocks.size() > MAX_BLOCK_CHANGES) {
			blocks.removeFirst();
			// What came before the dropped change can't be reached any more.
			long from = blocks.getFirst().tick();
			watches.replaceAll((owner, watch) -> watch.since() < from ? new Watch(watch.area(), from) : watch);
		}
		setDirty();
	}

	/** From the block entity mixin, when one reports its contents changed. */
	public static void contentsChanged(Level level, BlockPos pos) {
		if (!(level instanceof ServerLevel serverLevel))
			return;
		TimeJournal journal = WATCHING.get(serverLevel);
		if (journal != null && journal.records(pos))
			journal.dirtyContents.add(pos.asLong());
	}

	/** A player is doing something this tick: what changes around them is down to them. */
	private static void playerActed(Player player, @Nullable BlockPos used) {
		if (!(player instanceof ServerPlayer serverPlayer))
			return;
		TimeJournal journal = WATCHING.get(serverPlayer.serverLevel());
		if (journal == null)
			return;
		long now = serverPlayer.serverLevel().getGameTime();
		if (journal.actingTick != now) {
			journal.acting.clear();
			journal.actingTick = now;
		}
		journal.acting.put(player.getUUID(), player.position());
		if (used != null && serverPlayer.serverLevel().getBlockEntity(used) != null && journal.records(used)) {
			journal.touches.addLast(new Touch(now, used.asLong(), player.getUUID()));
			journal.setDirty();
		}
	}

	/** A player is taking, throwing or killing for an entity: its coming or going is down to them. */
	private static void entityHandled(Entity entity, Player player) {
		if (player instanceof ServerPlayer serverPlayer && WATCHING.get(serverPlayer.serverLevel()) instanceof TimeJournal journal)
			journal.entityActors.put(entity.getUUID(), player.getUUID());
	}

	/** The player acting this tick nearest to at, within reach, if any: the one who made a change there. */
	@Nullable
	private UUID actorNear(long now, Vec3 at) {
		if (actingTick != now)
			return null;
		UUID nearest = null;
		double best = 8 * 8;
		for (Map.Entry<UUID, Vec3> entry : acting.entrySet()) {
			double distance = entry.getValue().distanceToSqr(at);
			if (distance <= best) {
				best = distance;
				nearest = entry.getKey();
			}
		}
		return nearest;
	}

	/** An entity entered the level: noted if it was born inside an area, rather than loaded with its chunk. */
	private static void entityJoined(Entity entity, boolean loadedFromDisk) {
		if (loadedFromDisk || !(entity.level() instanceof ServerLevel level) || entity instanceof Player || RewindPlayback.isImmune(entity))
			return;
		TimeJournal journal = WATCHING.get(level);
		if (journal != null && journal.records(entity.getX(), entity.getY(), entity.getZ())) {
			long now = level.getGameTime();
			UUID actor = journal.entityActors.remove(entity.getUUID());
			journal.events.addLast(new EntityEvent(now, entity.getUUID(), EventKind.APPEARED, entity.position(), null,
				actor != null ? actor : journal.actorNear(now, entity.position())));
			journal.setDirty();
		}
	}

	/** An entity left the level: noted, with its data, if it died or went away inside an area. */
	private static void entityLeft(Entity entity) {
		Entity.RemovalReason reason = entity.getRemovalReason();
		if (reason != Entity.RemovalReason.KILLED && reason != Entity.RemovalReason.DISCARDED)
			return;
		if (!(entity.level() instanceof ServerLevel level) || entity instanceof Player || RewindPlayback.isImmune(entity))
			return;
		TimeJournal journal = WATCHING.get(level);
		if (journal != null && journal.records(entity.getX(), entity.getY(), entity.getZ())) {
			UUID actor = journal.entityActors.remove(entity.getUUID());
			if (actor == null && entity instanceof LivingEntity living && living.getKillCredit() instanceof Player killer)
				actor = killer.getUUID();
			journal.events.addLast(new EntityEvent(level.getGameTime(), entity.getUUID(), EventKind.REMOVED, entity.position(),
				entityState(entity), actor));
			journal.setDirty();
		}
	}

	/** A chunk loaded: what its block entities hold is where their next changes start from. */
	private static void chunkLoaded(ServerLevel level, LevelChunk chunk) {
		TimeJournal journal = WATCHING.get(level);
		if (journal == null)
			return;
		for (BlockEntity blockEntity : chunk.getBlockEntities().values())
			if (journal.records(blockEntity.getBlockPos()))
				journal.knownContents.putIfAbsent(blockEntity.getBlockPos().asLong(), blockEntity.saveWithoutMetadata(level.registryAccess()));
	}

	private static void levelTick(ServerLevel level) {
		TimeJournal journal = WATCHING.get(level);
		if (journal != null)
			journal.tick(level);
	}

	private void tick(ServerLevel level) {
		long now = level.getGameTime();
		prune(now - historyTicks());
		playbacks.removeIf(RewindPlayback::tick);
		if (now % TRACK_INTERVAL == 0)
			sampleEntities(level, now, now % STATE_INTERVAL == 0);
		if (now % STATE_INTERVAL == 0)
			noteDirtyContents(level, now);
		entityActors.clear();
	}

	private void sampleEntities(ServerLevel level, long now, boolean noteStates) {
		Set<Entity> seen = new HashSet<>();
		for (Watch watch : watches.values())
			seen.addAll(level.getEntities((Entity) null, watch.area().bounds().inflate(TRACK_MARGIN), entity -> !RewindPlayback.isImmune(entity)));
		for (Entity entity : seen) {
			if (quiet(entity.position()))
				continue;
			tracks.computeIfAbsent(entity.getUUID(), id -> new Track()).add(now, entity);
			if (noteStates && records(entity.getX(), entity.getY(), entity.getZ()))
				noteState(entity.getUUID(), now, entity instanceof ServerPlayer player ? playerState(player) : entityState(entity));
		}
		setDirty();
	}

	private boolean quiet(Vec3 at) {
		for (RewindPlayback playback : playbacks)
			if (playback.area().contains(at))
				return true;
		return false;
	}

	private void noteState(UUID id, long now, CompoundTag state) {
		List<StateFrame> frames = states.computeIfAbsent(id, key -> new ArrayList<>());
		if (!frames.isEmpty() && settled(frames.get(frames.size() - 1).data()).equals(settled(state)))
			return;
		frames.add(new StateFrame(now, state));
	}

	private static CompoundTag settled(CompoundTag state) {
		CompoundTag copy = state.copy();
		RESTLESS.forEach(copy::remove);
		return copy;
	}

	private void noteDirtyContents(ServerLevel level, long now) {
		if (dirtyContents.isEmpty())
			return;
		for (long pos : dirtyContents) {
			BlockPos blockPos = BlockPos.of(pos);
			BlockEntity blockEntity = level.isLoaded(blockPos) ? level.getBlockEntity(blockPos) : null;
			if (blockEntity == null) {
				knownContents.remove(pos);
				continue;
			}
			CompoundTag current = blockEntity.saveWithoutMetadata(level.registryAccess());
			CompoundTag before = knownContents.put(pos, current);
			if (before != null && !before.equals(current))
				contents.addLast(new ContentsChange(now, pos, before));
		}
		dirtyContents.clear();
		setDirty();
	}

	/** Notes what the block entities in an area hold now, so their next changes have something to go back to. */
	private void noteContents(ServerLevel level, TemporalArea area) {
		AABB box = area.bounds();
		for (int cx = ((int) Math.floor(box.minX)) >> 4; cx <= ((int) Math.floor(box.maxX)) >> 4; cx++)
			for (int cz = ((int) Math.floor(box.minZ)) >> 4; cz <= ((int) Math.floor(box.maxZ)) >> 4; cz++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
				if (chunk == null)
					continue;
				for (BlockEntity blockEntity : chunk.getBlockEntities().values())
					if (area.contains(blockEntity.getBlockPos()))
						knownContents.put(blockEntity.getBlockPos().asLong(), blockEntity.saveWithoutMetadata(level.registryAccess()));
			}
	}

	private void prune(long cutoff) {
		boolean pruned = false;
		while (!blocks.isEmpty() && blocks.getFirst().tick() < cutoff) {
			blocks.removeFirst();
			pruned = true;
		}
		while (!contents.isEmpty() && contents.getFirst().tick() < cutoff) {
			contents.removeFirst();
			pruned = true;
		}
		while (!events.isEmpty() && events.getFirst().tick() < cutoff) {
			events.removeFirst();
			pruned = true;
		}
		while (!touches.isEmpty() && touches.getFirst().tick() < cutoff) {
			touches.removeFirst();
			pruned = true;
		}
		if (cutoff % STATE_INTERVAL == 0) {
			tracks.values().removeIf(track -> track.pruneBefore(cutoff));
			// Keep the last state before the cutoff: it's the state at the cutoff.
			for (Iterator<List<StateFrame>> it = states.values().iterator(); it.hasNext(); ) {
				List<StateFrame> frames = it.next();
				int keepFrom = 0;
				while (keepFrom + 1 < frames.size() && frames.get(keepFrom + 1).tick() <= cutoff)
					keepFrom++;
				frames.subList(0, keepFrom).clear();
				if (frames.size() == 1 && frames.get(0).tick() < cutoff - historyTicks())
					it.remove();
			}
			pruned = true;
		}
		if (pruned)
			setDirty();
	}

	// ---------------------------------------------------------------------------------------------------------------
	// Entity and player states

	public static CompoundTag entityState(Entity entity) {
		CompoundTag tag = new CompoundTag();
		tag.putString("id", EntityType.getKey(entity.getType()).toString());
		entity.saveWithoutId(tag);
		return tag;
	}

	public static CompoundTag playerState(ServerPlayer player) {
		CompoundTag tag = new CompoundTag();
		tag.put("Inventory", player.getInventory().save(new ListTag()));
		tag.putInt("Selected", player.getInventory().selected);
		tag.putFloat("Health", player.getHealth());
		player.getFoodData().addAdditionalSaveData(tag);
		tag.putInt("XpLevel", player.experienceLevel);
		tag.putFloat("XpP", player.experienceProgress);
		tag.putInt("XpTotal", player.totalExperience);
		return tag;
	}

	public static void applyPlayerState(ServerPlayer player, CompoundTag tag) {
		player.getInventory().load(tag.getList("Inventory", Tag.TAG_COMPOUND));
		player.getInventory().selected = tag.getInt("Selected");
		player.setHealth(tag.getFloat("Health"));
		player.getFoodData().readAdditionalSaveData(tag);
		player.experienceProgress = tag.getFloat("XpP");
		player.totalExperience = tag.getInt("XpTotal");
		// Setting the level makes the server send all three again.
		player.setExperienceLevels(tag.getInt("XpLevel"));
		player.inventoryMenu.broadcastChanges();
	}

	// ---------------------------------------------------------------------------------------------------------------
	// Reading it back

	/**
	 * Starts playing an area back to target, as a time-lapse running backwards; its machine follows it through the
	 * returned playback.
	 */
	public RewindPlayback rewind(ServerLevel level, TemporalArea area, long target) {
		return play(prepare(level, RewindPlayback.Scope.area(area), target));
	}

	/** Works out what going back to target would undo, without starting: to see what it costs first. */
	public RewindPlayback prepare(ServerLevel level, RewindPlayback.Scope scope, long target) {
		return new RewindPlayback(level, this, scope, target);
	}

	public RewindPlayback play(RewindPlayback playback) {
		playback.begin();
		playbacks.add(playback);
		return playback;
	}

	/** Changes after target inside area, newest first. */
	public List<BlockChange> blockChangesSince(long target, TemporalArea area) {
		return newestFirst(blocks, change -> change.tick() > target && area.contains(change.pos()));
	}

	List<ContentsChange> contentsChangesSince(long target, TemporalArea area) {
		return newestFirst(contents, change -> change.tick() > target && area.contains(change.pos()));
	}

	List<EntityEvent> eventsSince(long target, TemporalArea area) {
		return newestFirst(events, event -> event.tick() > target && area.contains(event.at()));
	}

	List<Touch> touchesSince(long target, TemporalArea area) {
		return newestFirst(touches, touch -> touch.tick() > target && area.contains(touch.pos()));
	}

	private static <T> List<T> newestFirst(ArrayDeque<T> entries, Predicate<T> wanted) {
		List<T> found = new ArrayList<>();
		for (Iterator<T> it = entries.descendingIterator(); it.hasNext(); ) {
			T entry = it.next();
			if (wanted.test(entry))
				found.add(entry);
		}
		return found;
	}

	/** Where an entity was at tick, or the earliest place known if the track starts later. Null if never tracked. */
	@Nullable
	public Sample positionAt(UUID id, double tick) {
		Track track = tracks.get(id);
		return track == null ? null : track.at(tick);
	}

	/** A copy of where an entity went between from and to, or null if it was never tracked. */
	@Nullable
	Track trackBetween(UUID id, long from, long to) {
		Track track = tracks.get(id);
		return track == null ? null : track.slice(from, to);
	}

	/** An entity's or player's state as of tick, or the earliest one noted if they were first seen later. */
	@Nullable
	public CompoundTag stateAt(UUID id, long tick) {
		List<StateFrame> frames = states.get(id);
		if (frames == null || frames.isEmpty())
			return null;
		CompoundTag found = frames.get(0).data();
		for (StateFrame frame : frames) {
			if (frame.tick() > tick)
				break;
			found = frame.data();
		}
		return found;
	}

	/**
	 * Erases what happened inside area between target and from: after a rewind it's a future that no longer happened.
	 * What the area's block entities hold now is where their next changes start from.
	 */
	void eraseFuture(ServerLevel level, TemporalArea area, long target, long from, Collection<UUID> rewound, Set<UUID> travellers) {
		blocks.removeIf(change -> change.tick() > target && change.tick() <= from && area.contains(change.pos())
			&& (change.actor() == null || !travellers.contains(change.actor())));
		contents.removeIf(change -> change.tick() > target && change.tick() <= from && area.contains(change.pos()));
		events.removeIf(event -> event.tick() > target && event.tick() <= from && area.contains(event.at())
			&& (event.actor() == null || !travellers.contains(event.actor())));
		for (UUID id : rewound) {
			Track track = tracks.get(id);
			if (track != null)
				track.cutAfter(target);
			List<StateFrame> frames = states.get(id);
			if (frames != null)
				frames.removeIf(frame -> frame.tick() > target);
		}
		knownContents.keySet().removeIf(area::contains);
		dirtyContents.removeIf(area::contains);
		noteContents(level, area);
		setDirty();
	}

	public boolean isPlayingBack(TemporalArea area) {
		for (RewindPlayback playback : playbacks)
			if (playback.area().equals(area))
				return true;
		return false;
	}

	// ---------------------------------------------------------------------------------------------------------------
	// Saving

	@Override
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		ListTag watchList = new ListTag();
		watches.forEach((owner, watch) -> {
			CompoundTag entry = new CompoundTag();
			entry.putString("Owner", owner);
			entry.put("Area", watch.area().write());
			entry.putLong("Since", watch.since());
			watchList.add(entry);
		});
		tag.put("Watches", watchList);

		Object2IntOpenHashMap<BlockState> paletteIndex = new Object2IntOpenHashMap<>();
		ListTag palette = new ListTag();
		long[] ticks = new long[blocks.size()];
		long[] positions = new long[blocks.size()];
		int[] stateIds = new int[blocks.size()];
		int[] actorIds = new int[blocks.size()];
		Object2IntOpenHashMap<UUID> actorIndex = new Object2IntOpenHashMap<>();
		ListTag actors = new ListTag();
		ListTag blockContents = new ListTag();
		int i = 0;
		for (BlockChange change : blocks) {
			ticks[i] = change.tick();
			positions[i] = change.pos();
			actorIds[i] = change.actor() == null ? -1 : actorIndex.computeIfAbsent(change.actor(), id -> {
				actors.add(NbtUtils.createUUID((UUID) id));
				return actors.size() - 1;
			});
			stateIds[i] = paletteIndex.computeIfAbsent(change.old(), state -> {
				palette.add(NbtUtils.writeBlockState((BlockState) state));
				return palette.size() - 1;
			});
			if (change.oldContents() != null) {
				CompoundTag entry = new CompoundTag();
				entry.putInt("I", i);
				entry.put("Data", change.oldContents());
				blockContents.add(entry);
			}
			i++;
		}
		CompoundTag blockTag = new CompoundTag();
		blockTag.put("Palette", palette);
		blockTag.putLongArray("Ticks", ticks);
		blockTag.putLongArray("Pos", positions);
		blockTag.putIntArray("State", stateIds);
		blockTag.putIntArray("Actor", actorIds);
		blockTag.put("Actors", actors);
		blockTag.put("Contents", blockContents);
		tag.put("Blocks", blockTag);

		ListTag contentList = new ListTag();
		for (ContentsChange change : contents) {
			CompoundTag entry = new CompoundTag();
			entry.putLong("T", change.tick());
			entry.putLong("P", change.pos());
			entry.put("Data", change.old());
			contentList.add(entry);
		}
		tag.put("BlockEntities", contentList);

		ListTag eventList = new ListTag();
		for (EntityEvent event : events) {
			CompoundTag entry = new CompoundTag();
			entry.putLong("T", event.tick());
			entry.putUUID("Id", event.id());
			entry.putString("Kind", event.kind().name());
			entry.putDouble("X", event.at().x);
			entry.putDouble("Y", event.at().y);
			entry.putDouble("Z", event.at().z);
			if (event.data() != null)
				entry.put("Data", event.data());
			if (event.actor() != null)
				entry.putUUID("A", event.actor());
			eventList.add(entry);
		}
		tag.put("Events", eventList);

		ListTag touchList = new ListTag();
		for (Touch touch : touches) {
			CompoundTag entry = new CompoundTag();
			entry.putLong("T", touch.tick());
			entry.putLong("P", touch.pos());
			entry.putUUID("A", touch.actor());
			touchList.add(entry);
		}
		tag.put("Touches", touchList);

		ListTag trackList = new ListTag();
		tracks.forEach((id, track) -> {
			CompoundTag entry = track.write();
			entry.putUUID("Id", id);
			trackList.add(entry);
		});
		tag.put("Tracks", trackList);

		ListTag stateList = new ListTag();
		states.forEach((id, frames) -> {
			CompoundTag entry = new CompoundTag();
			entry.putUUID("Id", id);
			ListTag frameList = new ListTag();
			for (StateFrame frame : frames) {
				CompoundTag frameTag = new CompoundTag();
				frameTag.putLong("T", frame.tick());
				frameTag.put("Data", frame.data());
				frameList.add(frameTag);
			}
			entry.put("Frames", frameList);
			stateList.add(entry);
		});
		tag.put("States", stateList);
		return tag;
	}

	public static TimeJournal load(CompoundTag tag, HolderLookup.Provider registries) {
		TimeJournal journal = new TimeJournal();
		for (Tag entry : tag.getList("Watches", Tag.TAG_COMPOUND)) {
			CompoundTag watch = (CompoundTag) entry;
			journal.watches.put(watch.getString("Owner"), new Watch(TemporalArea.read(watch.getCompound("Area")), watch.getLong("Since")));
		}

		CompoundTag blockTag = tag.getCompound("Blocks");
		var blockLookup = registries.lookupOrThrow(Registries.BLOCK);
		List<BlockState> palette = new ArrayList<>();
		for (Tag state : blockTag.getList("Palette", Tag.TAG_COMPOUND))
			palette.add(NbtUtils.readBlockState(blockLookup, (CompoundTag) state));
		long[] ticks = blockTag.getLongArray("Ticks");
		long[] positions = blockTag.getLongArray("Pos");
		int[] stateIds = blockTag.getIntArray("State");
		int[] actorIds = blockTag.getIntArray("Actor");
		List<UUID> actors = new ArrayList<>();
		for (Tag actor : blockTag.getList("Actors", Tag.TAG_INT_ARRAY))
			actors.add(NbtUtils.loadUUID(actor));
		Map<Integer, CompoundTag> blockContents = new HashMap<>();
		for (Tag entry : blockTag.getList("Contents", Tag.TAG_COMPOUND))
			blockContents.put(((CompoundTag) entry).getInt("I"), ((CompoundTag) entry).getCompound("Data"));
		for (int i = 0; i < ticks.length && i < positions.length && i < stateIds.length; i++) {
			UUID actor = i < actorIds.length && actorIds[i] >= 0 && actorIds[i] < actors.size() ? actors.get(actorIds[i]) : null;
			journal.blocks.addLast(new BlockChange(ticks[i], positions[i], palette.get(stateIds[i]), blockContents.get(i), actor));
		}

		for (Tag entry : tag.getList("BlockEntities", Tag.TAG_COMPOUND)) {
			CompoundTag change = (CompoundTag) entry;
			journal.contents.addLast(new ContentsChange(change.getLong("T"), change.getLong("P"), change.getCompound("Data")));
		}
		for (Tag entry : tag.getList("Events", Tag.TAG_COMPOUND)) {
			CompoundTag event = (CompoundTag) entry;
			EventKind kind = event.getString("Kind").equals(EventKind.REMOVED.name()) ? EventKind.REMOVED : EventKind.APPEARED;
			journal.events.addLast(new EntityEvent(event.getLong("T"), event.getUUID("Id"), kind,
				new Vec3(event.getDouble("X"), event.getDouble("Y"), event.getDouble("Z")),
				event.contains("Data") ? event.getCompound("Data") : null, event.hasUUID("A") ? event.getUUID("A") : null));
		}
		for (Tag entry : tag.getList("Touches", Tag.TAG_COMPOUND)) {
			CompoundTag touch = (CompoundTag) entry;
			journal.touches.addLast(new Touch(touch.getLong("T"), touch.getLong("P"), touch.getUUID("A")));
		}
		for (Tag entry : tag.getList("Tracks", Tag.TAG_COMPOUND))
			journal.tracks.put(((CompoundTag) entry).getUUID("Id"), Track.read((CompoundTag) entry));
		for (Tag entry : tag.getList("States", Tag.TAG_COMPOUND)) {
			CompoundTag stateTag = (CompoundTag) entry;
			List<StateFrame> frames = new ArrayList<>();
			for (Tag frame : stateTag.getList("Frames", Tag.TAG_COMPOUND))
				frames.add(new StateFrame(((CompoundTag) frame).getLong("T"), ((CompoundTag) frame).getCompound("Data")));
			journal.states.put(stateTag.getUUID("Id"), frames);
		}
		return journal;
	}

	/** Where one entity has been: a sample each time it moved or turned, oldest first. */
	static final class Track {
		private long[] ticks = new long[8];
		private double[] places = new double[24];
		private float[] turns = new float[16];
		private int size;

		void add(long tick, Entity entity) {
			double x = entity.getX(), y = entity.getY(), z = entity.getZ();
			float yRot = entity.getYRot(), xRot = entity.getXRot();
			if (size > 0) {
				int last = size - 1;
				if (places[last * 3] == x && places[last * 3 + 1] == y && places[last * 3 + 2] == z
					&& turns[last * 2] == yRot && turns[last * 2 + 1] == xRot)
					return;
				if (ticks[last] == tick)
					size--;
			}
			if (size == ticks.length) {
				ticks = Arrays.copyOf(ticks, size * 2);
				places = Arrays.copyOf(places, size * 6);
				turns = Arrays.copyOf(turns, size * 4);
			}
			ticks[size] = tick;
			places[size * 3] = x;
			places[size * 3 + 1] = y;
			places[size * 3 + 2] = z;
			turns[size * 2] = yRot;
			turns[size * 2 + 1] = xRot;
			size++;
		}

		/**
		 * Where the entity was at tick, or the first sample if tick comes before them all. Between two samples taken one
		 * round apart it's somewhere in between; a longer gap means it stood still until the later one.
		 */
		@Nullable
		Sample at(double tick) {
			if (size == 0)
				return null;
			int low = 0, high = size - 1, found = 0;
			while (low <= high) {
				int mid = (low + high) >>> 1;
				if (ticks[mid] <= tick) {
					found = mid;
					low = mid + 1;
				} else {
					high = mid - 1;
				}
			}
			int next = found + 1;
			if (next < size && ticks[found] <= tick && ticks[next] - ticks[found] <= TRACK_INTERVAL) {
				float t = (float) ((tick - ticks[found]) / (ticks[next] - ticks[found]));
				return new Sample(Mth.lerp(t, places[found * 3], places[next * 3]), Mth.lerp(t, places[found * 3 + 1], places[next * 3 + 1]),
					Mth.lerp(t, places[found * 3 + 2], places[next * 3 + 2]), Mth.rotLerp(t, turns[found * 2], turns[next * 2]),
					Mth.lerp(t, turns[found * 2 + 1], turns[next * 2 + 1]));
			}
			return new Sample(places[found * 3], places[found * 3 + 1], places[found * 3 + 2], turns[found * 2], turns[found * 2 + 1]);
		}

		/** A copy of the stretch between from and to, with where it was at from to start, for an echo to walk again. */
		Track slice(long from, long to) {
			Track slice = new Track();
			Sample start = at(from);
			if (start != null)
				slice.add(from, start);
			for (int i = 0; i < size; i++)
				if (ticks[i] > from && ticks[i] <= to)
					slice.add(ticks[i], new Sample(places[i * 3], places[i * 3 + 1], places[i * 3 + 2], turns[i * 2], turns[i * 2 + 1]));
			return slice;
		}

		private void add(long tick, Sample at) {
			if (size == ticks.length) {
				ticks = Arrays.copyOf(ticks, size * 2);
				places = Arrays.copyOf(places, size * 6);
				turns = Arrays.copyOf(turns, size * 4);
			}
			ticks[size] = tick;
			places[size * 3] = at.x();
			places[size * 3 + 1] = at.y();
			places[size * 3 + 2] = at.z();
			turns[size * 2] = at.yRot();
			turns[size * 2 + 1] = at.xRot();
			size++;
		}

		int size() {
			return size;
		}

		/** Drops samples before cutoff, keeping the last of them: it says where the entity was at the cutoff. */
		boolean pruneBefore(long cutoff) {
			int keepFrom = 0;
			while (keepFrom + 1 < size && ticks[keepFrom + 1] <= cutoff)
				keepFrom++;
			if (keepFrom > 0) {
				System.arraycopy(ticks, keepFrom, ticks, 0, size - keepFrom);
				System.arraycopy(places, keepFrom * 3, places, 0, (size - keepFrom) * 3);
				System.arraycopy(turns, keepFrom * 2, turns, 0, (size - keepFrom) * 2);
				size -= keepFrom;
			}
			// A track whose only sample is older than a whole history belongs to something long gone.
			return size == 0 || (size == 1 && ticks[0] < cutoff - historyTicks());
		}

		void cutAfter(long tick) {
			while (size > 1 && ticks[size - 1] > tick)
				size--;
		}

		CompoundTag write() {
			CompoundTag tag = new CompoundTag();
			tag.putLongArray("Ticks", Arrays.copyOf(ticks, size));
			long[] placeBits = new long[size * 3];
			for (int i = 0; i < placeBits.length; i++)
				placeBits[i] = Double.doubleToRawLongBits(places[i]);
			tag.putLongArray("Places", placeBits);
			int[] turnBits = new int[size * 2];
			for (int i = 0; i < turnBits.length; i++)
				turnBits[i] = Float.floatToRawIntBits(turns[i]);
			tag.putIntArray("Turns", turnBits);
			return tag;
		}

		static Track read(CompoundTag tag) {
			Track track = new Track();
			long[] ticks = tag.getLongArray("Ticks");
			long[] placeBits = tag.getLongArray("Places");
			int[] turnBits = tag.getIntArray("Turns");
			int size = Math.min(ticks.length, Math.min(placeBits.length / 3, turnBits.length / 2));
			track.ticks = Arrays.copyOf(ticks, Math.max(8, size));
			track.places = new double[Math.max(8, size) * 3];
			track.turns = new float[Math.max(8, size) * 2];
			for (int i = 0; i < size * 3; i++)
				track.places[i] = Double.longBitsToDouble(placeBits[i]);
			for (int i = 0; i < size * 2; i++)
				track.turns[i] = Float.intBitsToFloat(turnBits[i]);
			track.size = size;
			return track;
		}
	}
}
