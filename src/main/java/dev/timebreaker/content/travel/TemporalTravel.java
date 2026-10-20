package dev.timebreaker.content.travel;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import dev.timebreaker.TBDimensions;
import dev.timebreaker.TBLang;
import dev.timebreaker.content.ring.Beam;
import dev.timebreaker.content.ring.ParticleInjectorBlockEntity;
import net.createmod.catnip.lang.LangBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Trips between the present and Day Zero.
 *
 * <p>A chamber inside an Overworld ring whose beam is at Day Zero sends the player into the past,
 * tethered to that ring for a window that grows with the beam's energy. The player is pulled back
 * when the window ends, when the beam drops below Day Zero, or after holding sneak. If the machine
 * itself fails (the beam quenches or the injector is removed), the tether snaps and the player is
 * stranded. A machine built in Day Zero only goes one way: back to the present.
 */
public final class TemporalTravel {
	/** How far around a chamber to look for the injector of the ring enclosing it. */
	private static final int SEARCH_RADIUS_CHUNKS = 10;
	public static final int SNEAK_TICKS_TO_RETURN = 60;

	private static final Map<UUID, Integer> SNEAK_TICKS = new HashMap<>();

	/** What happens to a traveller on a given tick. */
	public enum Outcome {
		STAY,
		RECALL_TIME,
		RECALL_BEAM,
		RECALL_CHOICE,
		STRAND;

		public String langKey() {
			return switch (this) {
				case RECALL_TIME -> "travel.recalled_time";
				case RECALL_BEAM -> "travel.recalled_beam";
				case RECALL_CHOICE -> "travel.recalled_choice";
				case STRAND -> "travel.stranded";
				case STAY -> "travel.countdown";
			};
		}
	}

	private TemporalTravel() {}

	public static void onPlayerTick(PlayerTickEvent.Post event) {
		if (event.getEntity() instanceof ServerPlayer player)
			tickTether(player);
	}

	public static void tryTravel(ServerPlayer player, BlockPos chamberPos) {
		ServerLevel level = player.serverLevel();
		boolean inPast = level.dimension() == TBDimensions.DAY_ZERO;
		if (!inPast && level.dimension() != Level.OVERWORLD) {
			fail(player, "travel.wrong_dimension");
			return;
		}

		ParticleInjectorBlockEntity injector = findRing(level, chamberPos);
		if (injector == null) {
			fail(player, "travel.no_ring");
			return;
		}
		if (injector.getBeamBand() != Beam.Band.DAY_ZERO) {
			fail(player, "travel.low_energy");
			return;
		}

		ServerLevel target = level.getServer().getLevel(inPast ? Level.OVERWORLD : TBDimensions.DAY_ZERO);
		if (target == null)
			return;

		effects(level, player.position(), SoundEvents.PORTAL_TRIGGER);
		arriveAtSurface(player, target, chamberPos);
		effects(target, player.position(), SoundEvents.PORTAL_TRIGGER);

		if (inPast) {
			TemporalTether.detach(player);
			message(player, TBLang.translate("travel.returned_by_machine").style(ChatFormatting.LIGHT_PURPLE));
			return;
		}

		long window = Beam.dayZeroWindowTicks(injector.getBeamEnergy());
		Vec3 returnPos = Vec3.atBottomCenterOf(chamberPos.above());
		new TemporalTether(level.dimension(), injector.getBlockPos(), returnPos, overworldTime(level.getServer()) + window)
			.attach(player);
		message(player, TBLang.translate("travel.arrived", TBLang.formatTicks(window)).style(ChatFormatting.LIGHT_PURPLE));
	}

	public static void tickTether(ServerPlayer player) {
		Optional<TemporalTether> found = TemporalTether.get(player);
		if (found.isEmpty())
			return;
		TemporalTether tether = found.get();
		UUID id = player.getUUID();

		// Left the past some other way, like dying and respawning at home.
		if (player.level().dimension() != TBDimensions.DAY_ZERO) {
			TemporalTether.detach(player);
			SNEAK_TICKS.remove(id);
			return;
		}

		MinecraftServer server = player.getServer();
		ServerLevel anchorLevel = server.getLevel(tether.anchorDimension());
		boolean anchorLoaded = anchorLevel != null && anchorLevel.isLoaded(tether.anchor());
		Beam.Band anchorBand = anchorLoaded && anchorLevel.getBlockEntity(tether.anchor()) instanceof ParticleInjectorBlockEntity injector
			? injector.getBeamBand()
			: null;
		int sneaking = player.isShiftKeyDown() ? SNEAK_TICKS.merge(id, 1, Integer::sum) : 0;
		if (sneaking == 0)
			SNEAK_TICKS.remove(id);
		long now = overworldTime(server);

		Outcome outcome = decide(tether, anchorLoaded, anchorBand, now, sneaking);
		switch (outcome) {
			case STAY -> {
				if (player.tickCount % 20 == 0 || sneaking > 0)
					player.displayClientMessage(TBLang.translate(outcome.langKey(), TBLang.formatTicks(tether.returnTime() - now))
						.style(ChatFormatting.LIGHT_PURPLE)
						.component(), true);
			}
			case STRAND -> strand(player);
			default -> recall(player, tether, outcome.langKey());
		}
	}

	/**
	 * Decides a traveller's fate for this tick. While the machine's chunk is unloaded nothing can happen to it,
	 * so only the clock and the traveller's own choice matter.
	 *
	 * @param anchorBand band of the anchor's beam, or null when its chunk is loaded but the injector is gone
	 */
	public static Outcome decide(TemporalTether tether, boolean anchorLoaded, @Nullable Beam.Band anchorBand, long now,
								 int sneakTicks) {
		if (anchorLoaded) {
			if (anchorBand == null)
				return Outcome.STRAND;
			if (anchorBand != Beam.Band.DAY_ZERO)
				return Outcome.RECALL_BEAM;
		}
		if (now >= tether.returnTime())
			return Outcome.RECALL_TIME;
		if (sneakTicks >= SNEAK_TICKS_TO_RETURN)
			return Outcome.RECALL_CHOICE;
		return Outcome.STAY;
	}

	/** Snaps the tether of everyone sent into the past by this injector. Called when the machine fails. */
	public static void strandTravellers(MinecraftServer server, ResourceKey<Level> dimension, BlockPos anchor) {
		for (ServerPlayer player : server.getPlayerList().getPlayers())
			TemporalTether.get(player)
				.filter(tether -> tether.anchorDimension() == dimension && tether.anchor().equals(anchor))
				.ifPresent(tether -> strand(player));
	}

	private static void recall(ServerPlayer player, TemporalTether tether, String reasonKey) {
		TemporalTether.detach(player);
		SNEAK_TICKS.remove(player.getUUID());

		MinecraftServer server = player.getServer();
		ServerLevel home = server.getLevel(tether.anchorDimension());
		if (home == null)
			home = server.overworld();
		Vec3 pos = tether.returnPos();
		effects(player.serverLevel(), player.position(), SoundEvents.ENDERMAN_TELEPORT);
		player.teleportTo(home, pos.x, pos.y, pos.z, player.getYRot(), player.getXRot());
		effects(home, pos, SoundEvents.ENDERMAN_TELEPORT);
		message(player, TBLang.translate(reasonKey).style(ChatFormatting.LIGHT_PURPLE));
	}

	private static void strand(ServerPlayer player) {
		TemporalTether.detach(player);
		SNEAK_TICKS.remove(player.getUUID());
		player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1f, 0.5f);
		message(player, TBLang.translate(Outcome.STRAND.langKey()).style(ChatFormatting.RED));
	}

	@Nullable
	private static ParticleInjectorBlockEntity findRing(ServerLevel level, BlockPos pos) {
		int chunkX = pos.getX() >> 4;
		int chunkZ = pos.getZ() >> 4;
		for (int dx = -SEARCH_RADIUS_CHUNKS; dx <= SEARCH_RADIUS_CHUNKS; dx++) {
			for (int dz = -SEARCH_RADIUS_CHUNKS; dz <= SEARCH_RADIUS_CHUNKS; dz++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX + dx, chunkZ + dz);
				if (chunk == null)
					continue;
				for (BlockEntity blockEntity : chunk.getBlockEntities().values())
					if (blockEntity instanceof ParticleInjectorBlockEntity injector && injector.ringContains(pos))
						return injector;
			}
		}
		return null;
	}

	private static void arriveAtSurface(ServerPlayer player, ServerLevel target, BlockPos pos) {
		player.stopRiding();
		// Loads, and in an untouched past usually generates, the destination chunk so its surface is known.
		target.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
		int y = target.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
		player.teleportTo(target, pos.getX() + 0.5, y, pos.getZ() + 0.5, player.getYRot(), player.getXRot());
	}

	private static long overworldTime(MinecraftServer server) {
		return server.overworld().getGameTime();
	}

	private static void effects(ServerLevel level, Vec3 at, SoundEvent sound) {
		level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, 1f, 0.8f);
		level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y + 1, at.z, 40, 0.4, 0.8, 0.4, 0.1);
	}

	private static void fail(ServerPlayer player, String key) {
		player.displayClientMessage(TBLang.translate(key).style(ChatFormatting.GOLD).component(), true);
	}

	private static void message(ServerPlayer player, LangBuilder text) {
		player.displayClientMessage(text.component(), false);
	}
}
