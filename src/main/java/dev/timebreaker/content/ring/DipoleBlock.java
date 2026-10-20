package dev.timebreaker.content.ring;

import java.util.ArrayList;
import java.util.List;

import com.simibubi.create.content.equipment.wrench.IWrenchable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/**
 * Bending magnet, encased around a pipe. It keeps the openings of the pipe it was put on, so it works
 * on bends and straight runs alike. Every bend in a ring needs a dipole at most two pieces away.
 * Wrenching a side opens or closes it, the way Create's encased pipes work.
 */
public class DipoleBlock extends Block implements BeamConductor, IWrenchable {

	public DipoleBlock(Properties properties) {
		super(properties);
		registerDefaultState(BeamPipeBlock.withSides(defaultBlockState(), BeamConductor.straight(Direction.Axis.X)));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		BeamPipeBlock.SIDES.values().forEach(builder::add);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		Direction face = context.getClickedFace();
		Direction preferred = face.getAxis().isHorizontal() ? face : context.getHorizontalDirection();
		return BeamPipeBlock.connect(BeamPipeBlock.withSides(defaultBlockState(), List.of()), preferred,
			context.getLevel(), context.getClickedPos());
	}

	@Override
	public InteractionResult onWrenched(BlockState state, UseOnContext context) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		Direction side = context.getClickedFace();
		List<Direction> sides = new ArrayList<>(BeamConductor.openSides(state));
		if (!sides.remove(side))
			sides.add(side);
		if (!level.isClientSide) {
			level.setBlockAndUpdate(pos, BeamPipeBlock.withSides(state, sides));
			IWrenchable.playRotateSound(level, pos);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		if (level.isClientSide)
			return InteractionResult.SUCCESS;
		level.setBlockAndUpdate(pos, BeamPipeBlock.bareAt(BeamConductor.openSides(state), level, pos));
		EncasedBeamPipeBlock.giveBack(context, asItem().getDefaultInstance());
		IWrenchable.playRemoveSound(level, pos);
		return InteractionResult.SUCCESS;
	}

	@Override
	public BlockState rotate(BlockState state, Rotation rotation) {
		return BeamPipeBlock.withSides(state, BeamConductor.openSides(state).stream().map(rotation::rotate).toList());
	}

	@Override
	public BlockState mirror(BlockState state, Mirror mirror) {
		return BeamPipeBlock.withSides(state, BeamConductor.openSides(state).stream().map(mirror::mirror).toList());
	}

	@Override
	public List<Direction> beamSides(BlockState state) {
		return BeamConductor.openSides(state);
	}

	@Override
	public Element element() {
		return Element.DIPOLE;
	}
}
