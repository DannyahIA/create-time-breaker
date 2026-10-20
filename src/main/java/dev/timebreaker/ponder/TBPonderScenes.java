package dev.timebreaker.ponder;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import com.tterrag.registrate.util.entry.ItemProviderEntry;
import com.tterrag.registrate.util.entry.RegistryEntry;

import dev.timebreaker.TBBlocks;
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
		BlockState pipeX = TBBlocks.BEAM_PIPE.getDefaultState().setValue(BeamPipeBlock.AXIS, Direction.Axis.X);
		BlockState pipeZ = TBBlocks.BEAM_PIPE.getDefaultState().setValue(BeamPipeBlock.AXIS, Direction.Axis.Z);
		BlockState quadrupole = TBBlocks.QUADRUPOLE.getDefaultState().setValue(EncasedBeamPipeBlock.AXIS, Direction.Axis.X);
		BlockState rfCavity = TBBlocks.RF_CAVITY.getDefaultState().setValue(RFCavityBlock.BEAM_AXIS, Direction.Axis.Z);
		scene.world().setBlock(quadNorth, pipeX, false);
		scene.world().setBlock(quadSouth, pipeX, false);
		scene.world().setBlock(cavity, pipeZ, false);
		scene.idle(15);

		Selection northPipes = util.select().fromTo(3, 1, 2, 5, 1, 2);
		scene.world().showSection(northPipes, Direction.DOWN);
		scene.idle(15);
		scene.overlay().showText(70)
			.text("Beam Pipes carry the beam, but only in a straight line")
			.pointAt(util.vector().topOf(quadNorth))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(80);

		Selection corners = util.select().position(2, 1, 2)
			.add(util.select().position(6, 1, 2))
			.add(util.select().position(6, 1, 6))
			.add(util.select().position(2, 1, 6));
		scene.world().showSection(corners, Direction.DOWN);
		scene.idle(15);
		scene.overlay().showText(70)
			.text("Every corner needs a Dipole, the magnet that bends the beam")
			.pointAt(util.vector().topOf(6, 1, 2))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(80);

		Selection rest = util.select().fromTo(6, 1, 3, 6, 1, 5)
			.add(util.select().fromTo(3, 1, 6, 5, 1, 6))
			.add(util.select().fromTo(2, 1, 3, 2, 1, 5));
		scene.world().showSection(rest, Direction.DOWN);
		scene.idle(15);
		scene.overlay().showText(70)
			.text("Close the loop on a single level. A ring needs at least 12 pieces")
			.pointAt(util.vector().topOf(6, 1, 4))
			.placeNearTarget();
		scene.idle(80);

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
