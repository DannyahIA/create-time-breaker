package dev.timebreaker.ponder;

import java.util.List;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import com.tterrag.registrate.util.entry.ItemProviderEntry;
import com.tterrag.registrate.util.entry.RegistryEntry;

import dev.timebreaker.TBBlocks;
import dev.timebreaker.content.ring.BeamConductor;
import dev.timebreaker.content.ring.BeamPipeBlock;
import dev.timebreaker.content.ring.EncasedBeamPipeBlock;
import dev.timebreaker.content.ring.RFCavityBlock;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

/** Schematics live in assets/timebreaker/ponder. */
public class TBPonderScenes {

	public static void register(PonderSceneRegistrationHelper<ResourceLocation> helper) {
		PonderSceneRegistrationHelper<ItemProviderEntry<?, ?>> entries = helper.withKeyFunction(RegistryEntry::getId);
		entries.forComponents(TBBlocks.BEAM_PIPE, TBBlocks.DIPOLE, TBBlocks.QUADRUPOLE, TBBlocks.RF_CAVITY, TBBlocks.PARTICLE_INJECTOR)
			.addStoryBoard("ring/assembly", TBPonderScenes::ringAssembly);
	}

	private static BlockState straightPipe(Direction.Axis axis) {
		return BeamPipeBlock.withSides(TBBlocks.BEAM_PIPE.getDefaultState(), BeamConductor.straight(axis));
	}

	public static void ringAssembly(SceneBuilder builder, SceneBuildingUtil util) {
		CreateSceneBuilder scene = new CreateSceneBuilder(builder);
		scene.title("ring_assembly", "Building an Accelerator Ring");
		scene.configureBasePlate(0, 0, 9);
		scene.showBasePlate();

		BlockPos quadNorth = util.grid().at(4, 1, 2);
		BlockPos quadSouth = util.grid().at(4, 1, 6);
		BlockPos cavity = util.grid().at(2, 1, 4);
		BlockPos motor = util.grid().at(2, 2, 4);
		BlockPos injector = util.grid().at(1, 1, 4);

		// The schematic holds the finished ring; start from bare pipe where the encased pieces go.
		BlockState pipeX = straightPipe(Direction.Axis.X);
		BlockState pipeZ = straightPipe(Direction.Axis.Z);
		BlockState quadrupole = TBBlocks.QUADRUPOLE.getDefaultState().setValue(EncasedBeamPipeBlock.AXIS, Direction.Axis.X);
		BlockState rfCavity = TBBlocks.RF_CAVITY.getDefaultState().setValue(RFCavityBlock.BEAM_AXIS, Direction.Axis.Z);
		scene.world().setBlock(quadNorth, pipeX, false);
		scene.world().setBlock(quadSouth, pipeX, false);
		scene.world().setBlock(cavity, pipeZ, false);

		BlockPos[] corners = { util.grid().at(2, 1, 2), util.grid().at(6, 1, 2), util.grid().at(6, 1, 6), util.grid().at(2, 1, 6) };
		List<List<Direction>> cornerSides = List.of(
			List.of(Direction.EAST, Direction.SOUTH), List.of(Direction.WEST, Direction.SOUTH),
			List.of(Direction.WEST, Direction.NORTH), List.of(Direction.EAST, Direction.NORTH));
		for (int i = 0; i < corners.length; i++)
			scene.world().setBlock(corners[i], BeamPipeBlock.withSides(TBBlocks.BEAM_PIPE.getDefaultState(), cornerSides.get(i)), false);
		scene.idle(15);

		Selection northRow = util.select().fromTo(2, 1, 2, 6, 1, 2);
		scene.world().showSection(northRow, Direction.DOWN);
		scene.idle(15);
		scene.overlay().showText(80)
			.text("Beam Pipes connect to each other like fluid pipes, turning corners on their own")
			.pointAt(util.vector().topOf(corners[1]))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(90);

		Selection rest = util.select().fromTo(6, 1, 3, 6, 1, 6)
			.add(util.select().fromTo(2, 1, 6, 5, 1, 6))
			.add(util.select().fromTo(2, 1, 3, 2, 1, 5));
		scene.world().showSection(rest, Direction.DOWN);
		scene.idle(15);
		scene.overlay().showText(70)
			.text("Close the loop on a single level. A ring needs at least 12 pieces, and can be as round as you like")
			.pointAt(util.vector().topOf(6, 1, 4))
			.placeNearTarget();
		scene.idle(80);

		scene.overlay().showControls(util.vector().topOf(corners[0]), Pointing.DOWN, 40)
			.rightClick()
			.withItem(TBBlocks.DIPOLE.asStack());
		scene.idle(7);
		for (int i = 0; i < corners.length; i++) {
			scene.world().setBlock(corners[i], BeamPipeBlock.withSides(TBBlocks.DIPOLE.getDefaultState(), cornerSides.get(i)), true);
			scene.idle(5);
		}
		scene.overlay().showText(90)
			.text("Every bend needs a Dipole at most two pieces away. Encase a pipe with one to bend the beam")
			.pointAt(util.vector().topOf(corners[0]))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(100);

		scene.overlay().showControls(util.vector().topOf(quadNorth), Pointing.DOWN, 40)
			.rightClick()
			.withItem(TBBlocks.QUADRUPOLE.asStack());
		scene.idle(7);
		scene.world().setBlock(quadNorth, quadrupole, true);
		scene.idle(10);
		scene.overlay().showControls(util.vector().topOf(quadSouth), Pointing.DOWN, 40)
			.rightClick()
			.withItem(TBBlocks.QUADRUPOLE.asStack());
		scene.idle(7);
		scene.world().setBlock(quadSouth, quadrupole, true);
		scene.idle(10);
		scene.overlay().showText(80)
			.text("Encase pipes with Quadrupoles to focus the beam. Without one at least every 12 pieces, it spreads into the walls")
			.pointAt(util.vector().topOf(quadSouth))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(90);

		scene.overlay().showControls(util.vector().topOf(cavity), Pointing.DOWN, 40)
			.rightClick()
			.withItem(TBBlocks.RF_CAVITY.asStack());
		scene.idle(7);
		scene.world().setBlock(cavity, rfCavity, true);
		scene.idle(10);
		scene.world().showSection(util.select().position(motor), Direction.DOWN);
		scene.world().setKineticSpeed(util.select().position(cavity).add(util.select().position(motor)), -16);
		scene.idle(15);
		scene.overlay().showText(90)
			.text("RF Cavities accelerate the beam with rotational force from a vertical shaft")
			.pointAt(util.vector().topOf(motor))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(100);
		scene.overlay().showText(90)
			.text("Every cavity in a ring must spin at the same speed and in the same direction, or the beam falls out of phase")
			.pointAt(util.vector().blockSurface(cavity, Direction.WEST))
			.placeNearTarget();
		scene.idle(100);

		scene.world().showSection(util.select().position(injector), Direction.DOWN);
		scene.idle(15);
		scene.overlay().showText(90)
			.text("A Particle Injector facing the ring controls it. Look at it with Goggles to check the ring")
			.pointAt(util.vector().topOf(injector))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(100);
		scene.overlay().showText(80)
			.text("A redstone signal on the injector starts the beam")
			.pointAt(util.vector().blockSurface(injector, Direction.WEST))
			.placeNearTarget();
		scene.idle(90);
	}
}
