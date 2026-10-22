package dev.timebreaker.gametest;

import java.util.List;

import com.simibubi.create.api.behaviour.display.DisplaySource;

import dev.timebreaker.TBBlocks;
import dev.timebreaker.TBDisplaySources;
import dev.timebreaker.TimeBreaker;
import dev.timebreaker.content.display.BeamEnergyDisplaySource;
import dev.timebreaker.content.display.CoreDisplaySource;
import dev.timebreaker.content.display.RingDisplaySource;
import dev.timebreaker.content.ring.ParticleInjectorBlock;
import dev.timebreaker.content.ring.ParticleInjectorBlockEntity;
import dev.timebreaker.content.ring.RingScan;
import dev.timebreaker.content.travel.TemporalChamberBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What Create's Display Links read off the machine. */
@GameTestHolder(TimeBreaker.MOD_ID)
@PrefixGameTestTemplate(false)
public class DisplayGameTests {
	private static final String EMPTY = "gametest/empty";
	private static final String VESSEL = "gametest/vessel";
	private static final BlockPos INJECTOR = new BlockPos(1, 1, 4);

	private static String key(MutableComponent line) {
		return line.getContents() instanceof TranslatableContents translatable ? translatable.getKey() : line.getString();
	}

	@GameTest(template = EMPTY)
	public static void injectorCoreAndVesselAreDisplaySources(GameTestHelper helper) {
		BlockPos core = new BlockPos(4, 1, 4);
		BlockPos glass = new BlockPos(6, 1, 4);
		helper.setBlock(INJECTOR, TBBlocks.PARTICLE_INJECTOR.getDefaultState());
		helper.setBlock(core, TBBlocks.TEMPORAL_CHAMBER.getDefaultState());
		helper.setBlock(glass, TBBlocks.CONTAINMENT_GLASS.getDefaultState());

		List<DisplaySource> injectorSources = DisplaySource.getAll(helper.getLevel(), helper.absolutePos(INJECTOR));
		helper.assertTrue(injectorSources.contains(TBDisplaySources.RING_STATUS.get()) && injectorSources.contains(TBDisplaySources.BEAM_ENERGY.get()),
			"A display link on the injector should read the ring and the beam, got " + injectorSources);
		for (BlockPos pos : List.of(core, glass)) {
			List<DisplaySource> sources = DisplaySource.getAll(helper.getLevel(), helper.absolutePos(pos));
			helper.assertTrue(sources.contains(TBDisplaySources.CORE_STATUS.get()) && sources.contains(TBDisplaySources.BLACK_HOLE.get()),
				"A display link on the core or its vessel should read the hole, got " + sources);
		}
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = 100)
	public static void ringSourceReadsTheInjector(GameTestHelper helper) {
		TestRings.buildFocused(helper);
		helper.setBlock(INJECTOR, TBBlocks.PARTICLE_INJECTOR.getDefaultState().setValue(ParticleInjectorBlock.FACING, Direction.EAST));
		helper.succeedWhen(() -> {
			ParticleInjectorBlockEntity injector = helper.getBlockEntity(INJECTOR);
			helper.assertTrue(injector.getRingStatus() == RingScan.Status.CLOSED, "The injector should find its ring");
			List<MutableComponent> lines = RingDisplaySource.lines(injector, helper.getLevel().getGameTime());
			helper.assertTrue(lines.size() >= 3, "A closed ring shows its status, beam and level, got " + lines.size() + " lines");
			helper.assertTrue(key(lines.get(0)).equals("timebreaker.gui.goggles.ring.closed"), "First the ring, got " + key(lines.get(0)));
			helper.assertTrue(key(lines.get(1)).equals("timebreaker.display.beam"), "Then the beam, got " + key(lines.get(1)));
			helper.assertTrue(BeamEnergyDisplaySource.value(injector, 3) == injector.getMaxBeamEnergy(), "Peak energy reads the ring's peak");
			float share = BeamEnergyDisplaySource.value(injector, 0);
			helper.assertTrue(share >= 0 && share <= 1, "The bar is a share of the peak, got " + share);
		});
	}

	@GameTest(template = VESSEL, timeoutTicks = 120)
	public static void coreSourceReadsThroughTheGlass(GameTestHelper helper) {
		BlockPos core = new BlockPos(4, 4, 4);
		BlockPos pane = new BlockPos(4, 4, 6);
		for (BlockPos pos : BlockPos.betweenClosed(core.offset(-2, -2, -2), core.offset(2, 2, 2)))
			if (Math.max(Math.abs(pos.getX() - 4), Math.max(Math.abs(pos.getY() - 4), Math.abs(pos.getZ() - 4))) == 2)
				helper.setBlock(pos, TBBlocks.CONTAINMENT_GLASS.get());
		helper.setBlock(core, TBBlocks.TEMPORAL_CHAMBER.getDefaultState());
		// The core finds its vessel on its next scan.
		helper.succeedWhen(() -> {
			TemporalChamberBlockEntity found = CoreDisplaySource.coreAt(helper.getLevel(), helper.absolutePos(pane));
			helper.assertTrue(found != null && found.getBlockPos().equals(helper.absolutePos(core)),
				"A pane of the sealed vessel should lead to the core inside");
			List<MutableComponent> lines = CoreDisplaySource.lines(found);
			helper.assertTrue(lines.size() == 1 && key(lines.get(0)).equals("timebreaker.display.no_hole"),
				"With nothing held, it says so, got " + lines);
		});
	}
}
