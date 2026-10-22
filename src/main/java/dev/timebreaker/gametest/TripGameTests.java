package dev.timebreaker.gametest;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.mojang.authlib.GameProfile;

import dev.timebreaker.TimeBreaker;
import dev.timebreaker.content.rewind.Echo;
import dev.timebreaker.content.rewind.RewindPlayback;
import dev.timebreaker.content.rewind.TemporalArea;
import dev.timebreaker.content.rewind.TemporalRecorder;
import dev.timebreaker.content.travel.TimeMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Travelling back: the world goes back around a bubble that stays, with the travellers in it. */
@GameTestHolder(TimeBreaker.MOD_ID)
@PrefixGameTestTemplate(false)
public class TripGameTests {
	private static final String EMPTY = "gametest/empty";
	private static final int SETTLE = TemporalRecorder.MIN_HISTORY + 5;
	private static final int PLAYBACK = RewindPlayback.MIN_TICKS + 5;
	private static final BlockPos CENTER = new BlockPos(4, 1, 4);

	private static TemporalRecorder record(GameTestHelper helper, String name) {
		TemporalRecorder recorder = new TemporalRecorder("test " + name, helper.absolutePos(BlockPos.ZERO));
		recorder.setArea(helper.getLevel(), "ball", () -> TemporalArea.Ball.around(helper.absolutePos(CENTER), 4));
		return recorder;
	}

	/** A bubble that leaves the whole test area outside it. */
	private static TemporalArea farBubble(GameTestHelper helper) {
		return TemporalArea.Ball.around(helper.absolutePos(new BlockPos(4, 1, 40)), 1);
	}

	@GameTest(template = EMPTY, timeoutTicks = 200)
	public static void theWorldGoesBackButNotTheBubble(GameTestHelper helper) {
		BlockPos inside = new BlockPos(4, 1, 4);
		BlockPos outside = new BlockPos(7, 1, 4);
		TemporalRecorder recorder = record(helper, "bubble");
		helper.startSequence()
			.thenIdle(SETTLE)
			.thenExecute(() -> {
				helper.setBlock(inside, Blocks.STONE);
				helper.setBlock(outside, Blocks.STONE);
			})
			.thenIdle(5)
			.thenExecute(() -> {
				TemporalArea bubble = TemporalArea.Ball.around(helper.absolutePos(CENTER), 1.5);
				RewindPlayback trip = recorder.prepareTravel(helper.getLevel(), 600, bubble, Set.of());
				helper.assertTrue(trip != null, "A trip should be ready");
				helper.assertTrue(trip.changeCount() == 1, "Only the change outside the bubble is undone, got " + trip.changeCount());
				helper.assertTrue(Math.abs(trip.changeCount() * TimeMachine.MASS_PER_CHANGE - 1e-4f) < 1e-9, "It costs its changes in mass");
				recorder.play(helper.getLevel(), trip);
			})
			.thenExecuteAfter(PLAYBACK, () -> {
				helper.assertBlockPresent(Blocks.STONE, inside);
				helper.assertBlockPresent(Blocks.AIR, outside);
				recorder.stop(helper.getLevel());
			})
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = 200)
	public static void whatTravellersDidStaysDone(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ServerPlayer traveller = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "test-traveller"),
			ClientInformation.createDefault());
		BlockPos theirs = new BlockPos(3, 1, 4);
		BlockPos others = new BlockPos(6, 1, 4);
		TemporalRecorder recorder = record(helper, "paradox");
		helper.startSequence()
			.thenIdle(SETTLE)
			.thenExecute(() -> {
				// The traveller uses a block and places one: the change is theirs.
				BlockPos at = helper.absolutePos(theirs);
				traveller.setPos(Vec3.atCenterOf(at).add(0, 0, 1));
				NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(traveller, InteractionHand.MAIN_HAND, at,
					new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false)));
				helper.setBlock(theirs, Blocks.STONE);
			})
			.thenIdle(2)
			.thenExecute(() -> helper.setBlock(others, Blocks.STONE))
			.thenIdle(5)
			.thenExecute(() -> {
				RewindPlayback trip = recorder.prepareTravel(level, 600, farBubble(helper), Set.of(traveller.getUUID()));
				helper.assertTrue(trip != null && trip.changeCount() == 1, "Only the change that isn't the traveller's is undone");
				recorder.play(level, trip);
			})
			.thenExecuteAfter(PLAYBACK, () -> {
				helper.assertBlockPresent(Blocks.STONE, theirs);
				helper.assertBlockPresent(Blocks.AIR, others);
				recorder.stop(level);
			})
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = 300)
	public static void anEchoWalksTheTravellersPathAndFades(GameTestHelper helper) {
		ArmorStand traveller = helper.spawn(EntityType.ARMOR_STAND, new BlockPos(3, 1, 4));
		Vec3[] start = new Vec3[1];
		Vec3[] end = new Vec3[1];
		TemporalRecorder[] recorder = new TemporalRecorder[1];
		AABB area = new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(12);
		helper.startSequence()
			.thenIdle(SETTLE)
			.thenExecute(() -> {
				start[0] = traveller.position();
				recorder[0] = record(helper, "echo");
			})
			.thenIdle(SETTLE)
			.thenExecute(() -> traveller.teleportTo(start[0].x + 1, start[0].y, start[0].z))
			.thenIdle(4)
			.thenExecute(() -> {
				traveller.teleportTo(start[0].x + 2, start[0].y, start[0].z + 1);
				end[0] = traveller.position();
			})
			.thenIdle(4)
			.thenExecute(() -> {
				RewindPlayback trip = recorder[0].prepareTravel(helper.getLevel(), 600, farBubble(helper), Set.of(traveller.getUUID()));
				helper.assertTrue(trip != null, "A trip should be ready");
				recorder[0].play(helper.getLevel(), trip);
			})
			.thenExecuteAfter(PLAYBACK, () -> {
				helper.assertTrue(traveller.position().distanceTo(end[0]) < 0.1, "The traveller stays where they are");
				List<Echo> echoes = helper.getLevel().getEntitiesOfClass(Echo.class, area);
				helper.assertTrue(echoes.size() == 1 && traveller.getUUID().equals(echoes.get(0).getOwner()),
					"The traveller should leave one echo of themselves, got " + echoes.size());
				helper.assertTrue(echoes.get(0).position().distanceTo(start[0]) < 0.1,
					"It starts where they stood when the trip went back to, is " + echoes.get(0).position());
			})
			// It walks the stretch the trip went back over, then fades.
			.thenExecuteAfter(SETTLE + 20, () -> {
				helper.assertTrue(helper.getLevel().getEntitiesOfClass(Echo.class, area).isEmpty(), "The echo should have faded");
				recorder[0].stop(helper.getLevel());
			})
			.thenSucceed();
	}
}
