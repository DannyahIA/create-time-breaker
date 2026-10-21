package dev.timebreaker.ponder;

import java.util.List;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;

import dev.timebreaker.TBBlocks;
import dev.timebreaker.content.ring.BeamConductor;
import dev.timebreaker.content.ring.BeamPipeBlock;
import dev.timebreaker.content.ring.EncasedBeamPipeBlock;
import dev.timebreaker.content.ring.ParticleInjectorBlockEntity;
import dev.timebreaker.content.ring.RFCavityBlock;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Scenes about building accelerator rings and pushing their beam up the levels. */
public class RingScenes {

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
			.text("RF Cavities accelerate the beam with rotational force. Stood up they take a shaft from above or below; laid on their side, from the side")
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
		scene.overlay().showText(90)
			.text("A ring this small can't hold enough energy for level 1. Wider rings with more cavities can")
			.pointAt(util.vector().topOf(4, 1, 4))
			.placeNearTarget()
			.colored(PonderPalette.RED);
		scene.idle(100);
	}

	public static void levelOne(SceneBuilder builder, SceneBuildingUtil util) {
		CreateSceneBuilder scene = new CreateSceneBuilder(builder);
		scene.title("ring_level_one", "Level 1: Rewinding the Area");
		scene.configureBasePlate(0, 0, 19);
		scene.scaleSceneView(0.45f);
		scene.showBasePlate();

		BlockPos injector = util.grid().at(0, 1, 10);
		BlockPos lever = util.grid().at(0, 1, 9);
		BlockPos discharger = util.grid().at(0, 1, 11);
		BlockPos button = util.grid().at(0, 2, 11);
		BlockPos westCavity = util.grid().at(1, 1, 9);
		Selection controls = util.select().fromTo(0, 1, 9, 0, 2, 11);
		Selection tree = util.select().fromTo(8, 1, 8, 10, 4, 10).add(util.select().fromTo(6, 1, 11, 12, 1, 11));
		Selection ring = util.select().layers(1, 2).substract(controls).substract(tree);
		scene.idle(10);

		scene.world().showSection(ring, Direction.DOWN);
		scene.idle(20);
		scene.overlay().showText(90)
			.text("A beam settles where the push of the cavities matches what it radiates away. Wider rings radiate less, so they hold more energy")
			.pointAt(util.vector().topOf(9, 1, 1))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(100);

		scene.world().setKineticSpeed(util.select().everywhere(), 256);
		scene.idle(10);
		scene.overlay().showText(90)
			.text("This ring is 17 blocks across with three cavities at 256 RPM. Its beam settles near 1860 energy: level 1")
			.pointAt(util.vector().topOf(westCavity))
			.placeNearTarget();
		scene.idle(100);

		scene.world().showSection(controls, Direction.DOWN);
		scene.idle(15);
		scene.world().toggleRedstonePower(util.select().position(lever).add(util.select().position(injector)));
		scene.effects().indicateRedstone(lever);
		scene.world().modifyBlockEntity(injector, ParticleInjectorBlockEntity.class, be -> be.showcase(1860));
		scene.overlay().showText(80)
			.text("Switch the injector on. A green beam means level 1")
			.pointAt(util.vector().topOf(injector))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(90);

		scene.world().showSection(tree, Direction.DOWN);
		scene.idle(15);
		scene.overlay().showText(100)
			.text("At level 1 the ring keeps recording the area inside it: 30 seconds back at the start of level 1, up to 5 minutes near the unstable zone")
			.pointAt(util.vector().topOf(9, 3, 9))
			.placeNearTarget();
		scene.idle(110);

		for (BlockPos pos : List.of(util.grid().at(9, 4, 9), util.grid().at(9, 3, 10), util.grid().at(10, 3, 9), util.grid().at(9, 3, 9),
			util.grid().at(9, 2, 9), util.grid().at(9, 1, 9))) {
			scene.world().destroyBlock(pos);
			scene.idle(4);
		}
		scene.world().setBlocks(util.select().fromTo(7, 1, 11, 11, 1, 11), Blocks.DIRT.defaultBlockState(), true);
		scene.idle(20);

		scene.overlay().showControls(util.vector().topOf(button), Pointing.DOWN, 30)
			.rightClick();
		scene.idle(7);
		scene.world().toggleRedstonePower(util.select().position(button).add(util.select().position(discharger)));
		scene.effects().indicateRedstone(discharger);
		scene.world().restoreBlocks(tree);
		scene.effects().emitParticles(util.vector().topOf(9, 1, 9),
			scene.effects().simpleParticleEmitter(ParticleTypes.REVERSE_PORTAL, new Vec3(0, 0.1, 0)), 8, 20);
		scene.world().modifyBlockEntity(injector, ParticleInjectorBlockEntity.class, be -> be.showcase(0));
		scene.overlay().showText(90)
			.text("A redstone pulse on a Temporal Discharger next to the injector spends the beam to rewind everything inside")
			.pointAt(util.vector().topOf(discharger))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(15);
		scene.world().toggleRedstonePower(util.select().position(button).add(util.select().position(discharger)));
		scene.idle(85);

		scene.overlay().showText(80)
			.text("Machines and the ring itself are left alone. The beam then has to build up again before the next rewind")
			.pointAt(util.vector().topOf(injector))
			.placeNearTarget();
		scene.idle(40);
		scene.world().modifyBlockEntity(injector, ParticleInjectorBlockEntity.class, be -> be.showcase(1860));
		scene.idle(50);

		scene.overlay().showText(80)
			.text("Goggles on the injector show the ring, the beam and what the next level needs")
			.pointAt(util.vector().blockSurface(injector, Direction.WEST))
			.placeNearTarget();
		scene.idle(90);
	}

	public static void dayZero(SceneBuilder builder, SceneBuildingUtil util) {
		CreateSceneBuilder scene = new CreateSceneBuilder(builder);
		scene.title("ring_day_zero", "Level 2: Reaching Day Zero");
		scene.configureBasePlate(0, 0, 58);
		scene.scaleSceneView(0.15f);
		scene.showBasePlate();

		BlockPos injector = util.grid().at(0, 1, 29);
		BlockPos dipole = util.grid().at(10, 1, 7);
		BlockPos quadrupole = util.grid().at(4, 1, 15);
		Selection ring = util.select().layers(1, 2).substract(util.select().position(injector));
		scene.idle(10);

		scene.world().showSection(ring, Direction.DOWN);
		scene.idle(20);
		scene.overlay().showText(100)
			.text("Day Zero takes far more energy. On the way the beam crosses the unstable zone, 4500 to 7000, where it radiates almost as fast as it gains")
			.pointAt(util.vector().topOf(28, 1, 1))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(110);

		scene.overlay().showText(100)
			.text("So build wide and round. This ring is 56 blocks across, laid out in steps of three, so each step has a straight piece in its middle")
			.pointAt(util.vector().topOf(dipole))
			.placeNearTarget();
		scene.idle(110);

		scene.overlay().showOutline(PonderPalette.BLUE, dipole, util.select().position(dipole), 90);
		scene.overlay().showOutline(PonderPalette.GREEN, quadrupole, util.select().position(quadrupole), 90);
		scene.overlay().showText(100)
			.text("A Dipole goes on every bend. A Quadrupole sits on a straight piece every 6 to 8 pieces, well within the 12 the beam allows")
			.pointAt(util.vector().topOf(quadrupole))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(110);

		scene.world().setKineticSpeed(util.select().everywhere(), 256);
		scene.idle(10);
		scene.overlay().showText(100)
			.text("Sixteen cavities at 256 RPM, four on each side, give it the field to push through. The beam settles near 7800")
			.pointAt(util.vector().topOf(28, 2, 1))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(110);

		scene.world().showSection(util.select().position(injector), Direction.DOWN);
		scene.idle(15);
		scene.world().modifyBlockEntity(injector, ParticleInjectorBlockEntity.class, be -> be.showcase(7800));
		scene.overlay().showText(100)
			.text("A purple beam means Day Zero: a Temporal Core inside the ring can now reach the past")
			.pointAt(util.vector().topOf(injector))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(110);

		scene.overlay().showText(100)
			.text("A ring that can't push through stalls in the unstable zone, throws sparks and quenches. Goggles on the injector say how much field it lacks")
			.pointAt(util.vector().topOf(injector))
			.placeNearTarget()
			.colored(PonderPalette.RED);
		scene.idle(110);
	}
}
