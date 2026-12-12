package dev.timebreaker.content.travel;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;

import dev.timebreaker.content.rewind.Echo;
import dev.timebreaker.content.rewind.TemporalArea;
import dev.timebreaker.content.ring.ParticleInjectorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The fold: a core's whole temporal field carried to the same place in another world, Day Zero or back. Everything in
 * the ball goes, blocks, block entities, mobs and players, and in the world it left there's a round crater.
 *
 * <p>It runs over a few ticks while the horizon hides the ball: the ball is read in one go, laid down at the
 * destination a batch at a time, then everything that moves crosses over, and last the ball is emptied where it was.
 * Only then does the {@link FoldEntity} let the horizon fall in on itself. Block entities cross as their data, minus
 * what ties Create's rotating machines to the network they left, so they join the one they arrive in.
 */
public final class FoldTransfer {
	/** Blocks laid down or cleared each tick. */
	public static final int BLOCKS_PER_TICK = 40_000;
	/** Keeps the destination's chunks loaded, and generated in an untouched past, from the start of the jump. */
	private static final TicketType<ChunkPos> TICKET = TicketType.create("timebreaker_fold", Comparator.comparingLong(ChunkPos::toLong), 20 * 60);
	// Ties of a rotating machine to the network it was part of.
	private static final Set<String> NETWORK_KEYS = Set.of("Speed", "Source", "Network", "Sequence", "NeedsSpeedUpdate");
	// Placing and clearing skip neighbour updates and drops: the ball goes as it is.
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	private static final List<FoldTransfer> ACTIVE = new ArrayList<>();

	private enum Stage {
		PLACING,
		CLEARING,
		DONE
	}

	private final ServerLevel source;
	private final ServerLevel destination;
	private final BlockPos center;
	private final TemporalArea ball;
	private final BlockPos offset;
	private final long[] positions;
	private final BlockState[] states;
	private final Map<Integer, CompoundTag> contents = new HashMap<>();
	private final FoldEntity fold;
	private Stage stage = Stage.PLACING;
	private int cursor;

	private FoldTransfer(ServerLevel source, ServerLevel destination, BlockPos center, double radius, BlockPos offset) {
		this.source = source;
		this.destination = destination;
		this.center = center;
		this.ball = TemporalArea.Ball.around(center, radius);
		this.offset = offset;

		// Read the whole ball now: what happens in it from here on is hidden behind the horizon.
		List<Long> inside = new ArrayList<>();
		int reach = (int) Math.ceil(radius);
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-reach, -reach, -reach), center.offset(reach, reach, reach)))
			if (ball.contains(pos) && !source.isOutsideBuildHeight(pos) && !destination.isOutsideBuildHeight(pos.offset(offset))
				&& source.getBlockState(pos).getDestroySpeed(source, pos) >= 0)
				inside.add(pos.asLong());
		positions = inside.stream().mapToLong(Long::longValue).toArray();
		states = new BlockState[positions.length];
		for (int i = 0; i < positions.length; i++) {
			BlockPos pos = BlockPos.of(positions[i]);
			states[i] = source.getBlockState(pos);
			BlockEntity blockEntity = source.getBlockEntity(pos);
			if (blockEntity != null)
				contents.put(i, crossing(blockEntity, source));
		}
		fold = FoldEntity.collapse(source, Vec3.atCenterOf(center), (float) radius);
	}

	/** Loads the destination around center ahead of a fold, while the jump departs. */
	public static void prepare(ServerLevel destination, BlockPos center, double radius) {
		ChunkPos chunk = new ChunkPos(center);
		destination.getChunkSource().addRegionTicket(TICKET, chunk, (int) Math.ceil(radius / 16) + 2, chunk);
	}

	/**
	 * Folds the ball of radius around center over to the same place in destination, shifted by offset (nothing, in a
	 * real fold: tests move it within one world).
	 */
	public static FoldTransfer start(ServerLevel source, ServerLevel destination, BlockPos center, double radius, BlockPos offset) {
		FoldTransfer transfer = new FoldTransfer(source, destination, center, radius, offset);
		ACTIVE.add(transfer);
		source.playSound(null, center, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 4f, 0.5f);
		return transfer;
	}

	public static void listen(IEventBus bus) {
		bus.addListener((ServerTickEvent.Post event) -> ACTIVE.removeIf(FoldTransfer::tick));
		bus.addListener((ServerStoppedEvent event) -> ACTIVE.clear());
	}

	/** What a block entity takes across: its data, freed of the network a rotating machine was part of. */
	private static CompoundTag crossing(BlockEntity blockEntity, ServerLevel level) {
		CompoundTag data = blockEntity.saveWithoutMetadata(level.registryAccess());
		if (blockEntity instanceof KineticBlockEntity)
			NETWORK_KEYS.forEach(data::remove);
		return data;
	}

	/** Advances a tick. Returns whether it's over. */
	private boolean tick() {
		switch (stage) {
			case PLACING -> place();
			case CLEARING -> clear();
			case DONE -> {
				return true;
			}
		}
		return stage == Stage.DONE;
	}

	private void place() {
		if (cursor == 0)
			clearWay();
		int end = Math.min(positions.length, cursor + BLOCKS_PER_TICK);
		for (int i = cursor; i < end; i++) {
			BlockPos to = BlockPos.of(positions[i]).offset(offset);
			destination.setBlock(to, states[i], FLAGS);
			CompoundTag data = contents.get(i);
			BlockEntity blockEntity = data == null ? null : destination.getBlockEntity(to);
			if (blockEntity != null) {
				blockEntity.loadWithComponents(data, destination.registryAccess());
				blockEntity.setChanged();
				if (blockEntity instanceof TemporalChamberBlockEntity core)
					core.arrivedThroughFold();
				destination.sendBlockUpdated(to, states[i], states[i], Block.UPDATE_CLIENTS);
			}
		}
		cursor = end;
		if (cursor < positions.length)
			return;
		carryAcross();
		FoldEntity.unfold(destination, Vec3.atCenterOf(center.offset(offset)), (float) radius());
		stage = Stage.CLEARING;
		cursor = 0;
	}

	/** Whatever was already where the ball lands is gone: it's taken by the ball. */
	private void clearWay() {
		BlockPos landing = center.offset(offset);
		TemporalArea arrival = TemporalArea.Ball.around(landing, radius());
		for (Entity entity : destination.getEntities((Entity) null, arrival.bounds(), entity -> arrival.contains(entity.position())))
			if (!(entity instanceof Player) && entity != fold)
				entity.discard();
	}

	/** Everything that moves in the ball crosses over, standing where it stood. */
	private void carryAcross() {
		for (Entity entity : source.getEntities((Entity) null, ball.bounds(), entity -> ball.contains(entity.position()))) {
			if (entity == fold || entity.isPassenger() || entity instanceof AbstractContraptionEntity)
				continue;
			if (entity instanceof Echo) {
				entity.discard();
				continue;
			}
			Vec3 to = entity.position().add(Vec3.atLowerCornerOf(offset));
			entity.teleportTo(destination, to.x, to.y, to.z, Set.of(), entity.getYRot(), entity.getXRot());
		}
	}

	/** Empties the ball where it was: a crater. The machines it took are let go of here without breaking. */
	private void clear() {
		int end = Math.min(positions.length, cursor + BLOCKS_PER_TICK);
		for (int i = cursor; i < end; i++) {
			BlockPos pos = BlockPos.of(positions[i]);
			BlockEntity blockEntity = source.getBlockEntity(pos);
			if (blockEntity instanceof TemporalChamberBlockEntity core)
				core.departedThroughFold();
			else if (blockEntity instanceof ParticleInjectorBlockEntity injector)
				injector.departedThroughFold();
			// Gone without being broken: no drops, and nothing the machine would do on being taken apart.
			if (blockEntity != null)
				source.removeBlockEntity(pos);
			if (!source.getBlockState(pos).isAir())
				source.setBlock(pos, Blocks.AIR.defaultBlockState(), FLAGS);
		}
		cursor = end;
		if (cursor < positions.length)
			return;
		fold.collapseNow();
		stage = Stage.DONE;
	}

	private double radius() {
		return ((TemporalArea.Ball) ball).radius();
	}

	/** Blocks the fold carries. */
	public int size() {
		return positions.length;
	}

	public boolean isDone() {
		return stage == Stage.DONE;
	}
}
