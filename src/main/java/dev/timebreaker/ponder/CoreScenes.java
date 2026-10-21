package dev.timebreaker.ponder;

import java.util.EnumSet;
import java.util.Set;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;

import dev.timebreaker.content.core.BlackHole;
import dev.timebreaker.content.travel.TemporalChamberBlockEntity;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

/**
 * Scenes about the temporal core: holding its black hole, the tiers it grows through, and what happens when the
 * containment fails. Ponder worlds don't run the core's physics, so each scene sets the hole it wants to show.
 */
public class CoreScenes {
	private static final Set<Direction.Axis> ALL_AXES = EnumSet.allOf(Direction.Axis.class);

	/** Shows a hole of the given mass in the core, held by emitters at the given distance on the given axes. */
	private static void hole(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos core, float mass, float capacity,
							 int distance, float rpm, Set<Direction.Axis> axes, boolean loose) {
		scene.world().modifyBlockEntityNBT(util.select().position(core), TemporalChamberBlockEntity.class, tag -> {
			tag.putFloat("Mass", mass);
			tag.putFloat("Capacity", capacity);
			tag.putBoolean("Loose", loose);
			CompoundTag strengths = new CompoundTag();
			CompoundTag distances = new CompoundTag();
			for (Direction side : Direction.values()) {
				if (!axes.contains(side.getAxis()))
					continue;
				strengths.putFloat(side.getName(), rpm);
				distances.putInt(side.getName(), distance);
			}
			tag.put("Containment", strengths);
			tag.put("Distances", distances);
		});
	}

	/** Every emitter with its shaft and motor, for a vessel of this radius around the core. */
	private static Selection drives(SceneBuildingUtil util, BlockPos core, int radius, Set<Direction.Axis> axes) {
		Selection selection = null;
		for (Direction side : Direction.values()) {
			if (!axes.contains(side.getAxis()))
				continue;
			Selection drive = util.select().fromTo(core.relative(side, radius), core.relative(side, radius + 2));
			selection = selection == null ? drive : selection.add(drive);
		}
		return selection;
	}

	public static void containment(SceneBuilder builder, SceneBuildingUtil util) {
		CreateSceneBuilder scene = new CreateSceneBuilder(builder);
		scene.title("core_containment", "Holding a Black Hole");
		scene.configureBasePlate(0, 0, 11);
		scene.scaleSceneView(0.7f);
		scene.showBasePlate();

		int radius = 3;
		BlockPos core = util.grid().at(5, 6, 5);
		BlockPos westEmitter = core.relative(Direction.WEST, radius);
		Set<Direction.Axis> x = EnumSet.of(Direction.Axis.X);
		Selection xDrives = drives(util, core, radius, x);
		Selection otherDrives = drives(util, core, radius, EnumSet.of(Direction.Axis.Y, Direction.Axis.Z));
		Selection glass = util.select().fromTo(core.offset(-radius, -radius, -radius), core.offset(radius, radius, radius))
			.substract(util.select().fromTo(core.offset(1 - radius, 1 - radius, 1 - radius), core.offset(radius - 1, radius - 1, radius - 1)))
			.substract(drives(util, core, radius, ALL_AXES));
		scene.idle(10);

		scene.world().showSection(util.select().position(core), Direction.DOWN);
		scene.idle(15);
		scene.overlay().showText(90)
			.text("A Temporal Core goes inside an accelerator ring. Once the beam reaches level 1, collisions in it light a micro black hole")
			.pointAt(util.vector().topOf(core))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(100);

		scene.world().showSection(xDrives, Direction.DOWN);
		scene.idle(15);
		scene.world().setKineticSpeed(xDrives, 128);
		hole(scene, util, core, 0.2f, 1, radius, 128, x, false);
		scene.overlay().showText(90)
			.text("Containment Emitters fire a beam of charge into the hole, powered by the shaft at their back")
			.pointAt(util.vector().blockSurface(westEmitter, Direction.UP))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(100);
		scene.overlay().showText(100)
			.text("Only a charged black hole can be pushed by a field, and only where the forces balance, so emitters work in opposite pairs facing the core")
			.pointAt(util.vector().centerOf(core))
			.placeNearTarget();
		scene.idle(110);

		scene.world().showSection(otherDrives, Direction.DOWN);
		scene.idle(15);
		scene.world().setKineticSpeed(otherDrives, 128);
		hole(scene, util, core, 0.4f, 3, radius, 128, ALL_AXES, false);
		scene.overlay().showText(90)
			.text("Each pair holds as much as its slower emitter: 1 mass at 128 RPM, 2 at 256")
			.pointAt(util.vector().blockSurface(core.relative(Direction.NORTH, radius), Direction.UP))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(100);

		scene.world().showSection(glass, Direction.DOWN);
		scene.idle(20);
		scene.overlay().showText(110)
			.text("In open air, a hole over 0.5 mass swallows the air and grows on its own. Close a vessel of Containment Glass around it, emitters included, to keep it in vacuum")
			.pointAt(util.vector().topOf(core.above(radius)))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(120);

		float room = radius - 0.5f;
		hole(scene, util, core, 1.5f, Math.min(3, BlackHole.massFitting(room)), radius, 128, ALL_AXES, false);
		scene.idle(10);
		scene.overlay().showText(100)
			.text("It can grow until its innermost stable orbit, 3 Schwarzschild radii out, would reach the nearest emitter or pane. This vessel fits about 1.7 mass")
			.pointAt(util.vector().centerOf(core))
			.placeNearTarget();
		scene.idle(110);

		scene.overlay().showText(100)
			.text("The three hoops mark the temporal field, where clocks run 5% slow. That sphere is what a trip will take along")
			.pointAt(util.vector().centerOf(core).add(0, 2.5, 0))
			.placeNearTarget();
		scene.idle(110);

		BlockPos pane = core.offset(-radius, 1, 1);
		scene.overlay().showControls(util.vector().blockSurface(pane, Direction.WEST), Pointing.RIGHT, 50)
			.rightClick();
		scene.idle(7);
		scene.overlay().showText(100)
			.text("The core is out of reach now. Use any pane with an empty hand instead: with a stellar hole, 1 mass or more, and the beam at Day Zero, it takes you to the past")
			.pointAt(util.vector().blockSurface(pane, Direction.WEST))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(110);

		scene.overlay().showText(90)
			.text("Nothing outside the glass gets pulled in. Without a vessel, whatever comes within two Schwarzschild radii falls in for good")
			.pointAt(util.vector().centerOf(core))
			.placeNearTarget()
			.colored(PonderPalette.RED);
		scene.idle(100);
	}

	public static void tiers(SceneBuilder builder, SceneBuildingUtil util) {
		CreateSceneBuilder scene = new CreateSceneBuilder(builder);
		scene.title("core_tiers", "Black Hole Tiers");
		scene.configureBasePlate(0, 0, 15);
		scene.scaleSceneView(0.5f);
		scene.showBasePlate();

		int radius = 5;
		BlockPos core = util.grid().at(7, 8, 7);
		float capacity = Math.min(6, BlackHole.massFitting(radius - 0.5f));
		Vec3 center = util.vector().centerOf(core);
		scene.idle(10);
		scene.world().showSection(util.select().layersFrom(1), Direction.DOWN);
		scene.world().setKineticSpeed(util.select().everywhere(), 256);
		scene.idle(15);

		float[] masses = { 0.15f, 0.6f, 1.5f, 2.9f };
		String[] texts = {
			"Tier I, micro: under 0.25 mass. Small holes have the hottest discs, so it burns blue-white",
			"Tier II, primordial: up to 1 mass. Past 0.5 it has to be in vacuum, or it feeds on the air",
			"Tier III, stellar: from 1 mass. Big enough to send a traveller to Day Zero",
			"Tier IV, intermediate: from 2.5 mass. Its disc is cooler and orange. This vessel, 11 blocks across, holds up to 3"
		};
		for (int i = 0; i < masses.length; i++) {
			hole(scene, util, core, masses[i], capacity, radius, 256, ALL_AXES, false);
			scene.idle(10);
			scene.overlay().showText(100)
				.text(texts[i])
				.pointAt(center)
				.placeNearTarget()
				.attachKeyFrame();
			scene.idle(110);
		}

		scene.overlay().showText(110)
			.text("Tier V, supermassive: from 4.5 up to 6, the most three pairs at 256 RPM can hold. That takes a vessel 17 to 21 blocks across")
			.pointAt(center)
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(120);
		scene.overlay().showText(90)
			.text("Goggles on the core show the tier, the size of the hole and how far its temporal field reaches")
			.pointAt(util.vector().topOf(core.above(radius)))
			.placeNearTarget();
		scene.idle(100);
	}

	public static void breach(SceneBuilder builder, SceneBuildingUtil util) {
		CreateSceneBuilder scene = new CreateSceneBuilder(builder);
		scene.title("core_breach", "When Containment Fails");
		scene.configureBasePlate(0, 0, 15);
		scene.scaleSceneView(0.5f);
		scene.showBasePlate();

		int radius = 5;
		BlockPos core = util.grid().at(7, 8, 7);
		BlockPos leak = core.offset(2, 2, radius);
		Vec3 center = util.vector().centerOf(core);
		scene.idle(10);
		scene.world().showSection(util.select().layersFrom(1), Direction.DOWN);
		scene.world().setKineticSpeed(util.select().everywhere(), 256);
		hole(scene, util, core, 3, 3, radius, 256, ALL_AXES, false);
		scene.idle(15);
		scene.overlay().showText(90)
			.text("A hole fed to its full capacity sits right at the limit of its containment")
			.pointAt(center)
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(100);

		scene.world().destroyBlock(leak);
		scene.idle(15);
		scene.overlay().showText(100)
			.text("If the vessel leaks, the air rushing in feeds the hole past what the emitters are rated for")
			.pointAt(util.vector().blockSurface(leak, Direction.SOUTH))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(110);
		hole(scene, util, core, 3.2f, 3, radius, 256, ALL_AXES, false);
		scene.overlay().showText(100)
			.text("The beams still hold it up to 110% of their capacity. That leaves about half a minute to patch the leak")
			.pointAt(util.vector().blockSurface(leak, Direction.SOUTH))
			.placeNearTarget();
		scene.idle(110);

		hole(scene, util, core, 3.4f, 3, radius, 256, ALL_AXES, true);
		scene.overlay().showText(110)
			.text("Past that it breaks loose. Being charged, it stays trapped in the ring's field, but nothing keeps it fed or in check any more")
			.pointAt(center)
			.placeNearTarget()
			.colored(PonderPalette.RED)
			.attachKeyFrame();
		scene.idle(120);

		// Grown past the walls, it eats into them bit by bit.
		hole(scene, util, core, 3.8f, 3, radius, 256, ALL_AXES, true);
		BlockPos south = core.relative(Direction.SOUTH, radius);
		BlockPos[] eaten = { south.above(), south.west(), south, south.east(), south.below(), south.above().west(), south.below().east(),
			core.relative(Direction.UP, radius).south(), core.relative(Direction.EAST, radius).north() };
		for (BlockPos pos : eaten) {
			scene.world().destroyBlock(pos);
			scene.idle(6);
		}
		scene.overlay().showText(110)
			.text("It swallows everything within reach, a few blocks at a time, and keeps growing: by about 2.7 times every 5 minutes")
			.pointAt(util.vector().blockSurface(south, Direction.SOUTH))
			.placeNearTarget();
		scene.idle(120);

		scene.overlay().showText(120)
			.text("Recapture it with containment that can hold its mass again, or stop the ring's beam to drop it. Then it falls, boring a shaft down to bedrock")
			.pointAt(center)
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(130);
	}
}
