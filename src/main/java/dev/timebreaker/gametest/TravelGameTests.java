package dev.timebreaker.gametest;

import dev.timebreaker.TBDimensions;
import dev.timebreaker.TimeBreaker;
import dev.timebreaker.content.ring.Beam;
import dev.timebreaker.content.travel.TemporalTether;
import dev.timebreaker.content.travel.TemporalTravel;
import dev.timebreaker.content.travel.TemporalTravel.Outcome;
import java.util.Optional;
import java.util.OptionalLong;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Teleporting is left out: GameTest's mock server players have no real connection,
 * and Create refuses to send them its packets. The tether's rules are tested directly instead.
 */
@GameTestHolder(TimeBreaker.MOD_ID)
@PrefixGameTestTemplate(false)
public class TravelGameTests {
	private static final String EMPTY = "gametest/empty";
	private static final long NOW = 10_000;
	private static final TemporalTether TETHER =
		new TemporalTether(Level.OVERWORLD, new BlockPos(10, 64, -20), new Vec3(10.5, 65, -19.5), NOW + 600);

	/**
	 * The GameTest server builds its world from an empty dimension registry, so the Day Zero level itself
	 * never exists here. Its dimension type does, and the dimension JSON is parsed at startup either way.
	 */
	@GameTest(template = EMPTY)
	public static void dayZeroTypeIsFrozenAtSunrise(GameTestHelper helper) {
		ResourceKey<DimensionType> key = ResourceKey.create(Registries.DIMENSION_TYPE, TBDimensions.DAY_ZERO.location());
		Optional<DimensionType> type = helper.getLevel().registryAccess().registryOrThrow(Registries.DIMENSION_TYPE)
			.getOptional(key);
		helper.assertTrue(type.isPresent(), "Day Zero dimension type is missing");
		helper.assertTrue(type.get().fixedTime().equals(OptionalLong.of(0)), "Day Zero should be frozen at sunrise");
		helper.assertTrue(type.get().hasSkyLight() && !type.get().hasCeiling(), "Day Zero should look like the Overworld");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void tripWindowGrowsWithEnergy(GameTestHelper helper) {
		helper.assertTrue(Beam.dayZeroWindowTicks(Beam.DAY_ZERO - 1) == 0, "No trip below Day Zero");
		helper.assertTrue(Beam.dayZeroWindowTicks(Beam.DAY_ZERO) == Beam.MIN_TRIP_WINDOW, "Trips start at 30 seconds");
		helper.assertTrue(Beam.dayZeroWindowTicks(8000) == 3300, "Halfway should last 2:45, got " + Beam.dayZeroWindowTicks(8000));
		helper.assertTrue(Beam.dayZeroWindowTicks(20000) == Beam.MAX_TRIP_WINDOW, "Trips are capped at 5 minutes");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void tetherSurvivesSaving(GameTestHelper helper) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		TETHER.attach(player);
		helper.assertTrue(TemporalTether.get(player).equals(Optional.of(TETHER)), "Tether did not round-trip");
		TemporalTether.detach(player);
		helper.assertTrue(TemporalTether.get(player).isEmpty(), "Tether should be gone after detaching");
		helper.succeed();
	}

	private static void assertOutcome(GameTestHelper helper, Outcome expected, boolean anchorLoaded, Beam.Band band,
									  long now, int sneakTicks) {
		Outcome actual = TemporalTravel.decide(TETHER, anchorLoaded, band, now, sneakTicks);
		helper.assertTrue(actual == expected, "Expected " + expected + " but got " + actual);
	}

	@GameTest(template = EMPTY)
	public static void tetherRules(GameTestHelper helper) {
		// Machine far away and unloaded: only the clock and the traveller's choice count.
		assertOutcome(helper, Outcome.STAY, false, null, NOW, 0);
		assertOutcome(helper, Outcome.RECALL_TIME, false, null, NOW + 600, 0);
		assertOutcome(helper, Outcome.RECALL_CHOICE, false, null, NOW, TemporalTravel.SNEAK_TICKS_TO_RETURN);
		assertOutcome(helper, Outcome.STAY, false, null, NOW, TemporalTravel.SNEAK_TICKS_TO_RETURN - 1);

		// Machine loaded: its beam decides first.
		assertOutcome(helper, Outcome.STAY, true, Beam.Band.DAY_ZERO, NOW, 0);
		assertOutcome(helper, Outcome.RECALL_BEAM, true, Beam.Band.UNSTABLE, NOW, 0);
		assertOutcome(helper, Outcome.RECALL_BEAM, true, Beam.Band.NONE, NOW + 600, 0);
		assertOutcome(helper, Outcome.STRAND, true, null, NOW, 0);
		helper.succeed();
	}
}
