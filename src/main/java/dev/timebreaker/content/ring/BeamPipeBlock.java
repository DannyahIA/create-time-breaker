package dev.timebreaker.content.ring;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.content.equipment.wrench.IWrenchable;

import dev.timebreaker.TBBlocks;
import net.createmod.catnip.placement.IPlacementHelper;
import net.createmod.catnip.placement.PlacementHelpers;
import net.createmod.catnip.placement.PlacementOffset;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Steel vacuum pipe the beam runs through, slotted so it shows. Like Create's fluid pipes it connects to every neighbouring
 * piece of the ring, turns corners on its own, and a loose end stays open in a straight line.
 * Using a dipole, quadrupole or cavity on a pipe encases it.
 */
public class BeamPipeBlock extends Block implements BeamConductor, IWrenchable {
	public static final Map<Direction, BooleanProperty> SIDES = PipeBlock.PROPERTY_BY_DIRECTION;
	public static final EnumProperty<Shape> SHAPE = EnumProperty.create("shape", Shape.class);

	public static final int PLACEMENT_HELPER = PlacementHelpers.register(new PlacementHelper());

	private static final VoxelShape CORE = Block.box(4, 4, 4, 12, 12, 12);
	private static final Map<Direction, VoxelShape> ARMS = new EnumMap<>(Direction.class);
	static {
		ARMS.put(Direction.NORTH, Block.box(4, 4, 0, 12, 12, 4));
		ARMS.put(Direction.SOUTH, Block.box(4, 4, 12, 12, 12, 16));
		ARMS.put(Direction.WEST, Block.box(0, 4, 4, 4, 12, 12));
		ARMS.put(Direction.EAST, Block.box(12, 4, 4, 16, 12, 12));
		ARMS.put(Direction.DOWN, Block.box(4, 0, 4, 12, 4, 12));
		ARMS.put(Direction.UP, Block.box(4, 12, 4, 12, 16, 12));
	}

	/** Which model a pipe uses: the slotted tube when it runs straight, a junction box with an arm per opening otherwise. */
	public enum Shape implements StringRepresentable {
		X, Y, Z, BENT;

		@Override
		public String getSerializedName() {
			return name().toLowerCase();
		}
	}

	public BeamPipeBlock(Properties properties) {
		super(properties);
		BlockState state = defaultBlockState().setValue(SHAPE, Shape.X);
		for (Direction side : Direction.values())
			state = state.setValue(SIDES.get(side), side.getAxis() == Direction.Axis.X);
		registerDefaultState(state);
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		SIDES.values().forEach(builder::add);
		builder.add(SHAPE);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		Direction face = context.getClickedFace();
		Direction preferred = face.getAxis().isHorizontal() ? face : context.getHorizontalDirection();
		return connect(withSides(defaultBlockState(), List.of()), preferred, context.getLevel(), context.getClickedPos());
	}

	/** For straight pieces placed directly: continue the piece the player clicked on, else run where they face. */
	public static Direction.Axis placementAxis(BlockPlaceContext context) {
		Direction face = context.getClickedFace();
		if (face.getAxis().isHorizontal()) {
			BlockState clicked = context.getLevel().getBlockState(context.getClickedPos().relative(face.getOpposite()));
			if (clicked.getBlock() instanceof BeamConductor conductor && conductor.beamSides(clicked).contains(face))
				return face.getAxis();
		}
		return context.getHorizontalDirection().getAxis();
	}

	@Override
	public BlockState updateShape(BlockState state, Direction direction, BlockState neighbourState, LevelAccessor level,
								  BlockPos pos, BlockPos neighbourPos) {
		return connect(state, direction, level, pos);
	}

	/**
	 * Opens every side with a piece ready to connect, the way Create decides fluid pipe connections:
	 * a single connection also opens the opposite end, and with none the pipe keeps its old straight run
	 * or lies along the preferred direction.
	 */
	public static BlockState connect(BlockState state, Direction preferred, BlockGetter level, BlockPos pos) {
		int previousOpenings = BeamConductor.openSides(state).size();

		List<Direction> sides = new ArrayList<>();
		for (Direction side : Direction.values())
			if (canConnectTo(level.getBlockState(pos.relative(side)), side))
				sides.add(side);

		if (sides.size() == 1)
			sides.add(sides.get(0).getOpposite());
		if (sides.isEmpty()) {
			if (previousOpenings == 2)
				return state;
			sides = List.of(preferred, preferred.getOpposite());
		}
		return withSides(state, sides);
	}

	/** Bare pipes always reach for each other; encased pieces only through their open sides. */
	public static boolean canConnectTo(BlockState neighbour, Direction side) {
		if (!(neighbour.getBlock() instanceof BeamConductor conductor))
			return false;
		return conductor instanceof BeamPipeBlock || conductor.beamSides(neighbour).contains(side.getOpposite());
	}

	public static BlockState withSides(BlockState state, List<Direction> sides) {
		for (Direction side : Direction.values())
			state = state.setValue(SIDES.get(side), sides.contains(side));
		if (!state.hasProperty(SHAPE))
			return state;
		return state.setValue(SHAPE, shapeOf(sides));
	}

	private static Shape shapeOf(List<Direction> sides) {
		if (sides.size() != 2 || sides.get(0) != sides.get(1).getOpposite())
			return Shape.BENT;
		return switch (sides.get(0).getAxis()) {
			case X -> Shape.X;
			case Y -> Shape.Y;
			case Z -> Shape.Z;
		};
	}

	@Override
	public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		VoxelShape shape = CORE;
		for (Direction side : BeamConductor.openSides(state))
			shape = Shapes.or(shape, ARMS.get(side));
		return shape;
	}

	@Override
	public BlockState rotate(BlockState state, Rotation rotation) {
		List<Direction> sides = BeamConductor.openSides(state).stream().map(rotation::rotate).toList();
		return withSides(state, sides);
	}

	@Override
	public BlockState mirror(BlockState state, Mirror mirror) {
		List<Direction> sides = BeamConductor.openSides(state).stream().map(mirror::mirror).toList();
		return withSides(state, sides);
	}

	@Override
	public List<Direction> beamSides(BlockState state) {
		return BeamConductor.openSides(state);
	}

	@Override
	public Element element() {
		return Element.PIPE;
	}

	@Override
	protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
											  InteractionHand hand, BlockHitResult hitResult) {
		if (player.isShiftKeyDown() || !player.mayBuild())
			return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;

		BlockState encased = encasedState(stack, state, hitResult.getDirection());
		if (encased != null) {
			if (!level.isClientSide) {
				level.setBlockAndUpdate(pos, encased);
				level.playSound(null, pos, SoundEvents.NETHERITE_BLOCK_PLACE, SoundSource.BLOCKS, 0.75f, 1.2f);
				if (!player.isCreative())
					stack.shrink(1);
			}
			return ItemInteractionResult.sidedSuccess(level.isClientSide);
		}

		IPlacementHelper helper = PlacementHelpers.get(PLACEMENT_HELPER);
		if (helper.matchesItem(stack))
			return helper.getOffset(player, level, state, pos, hitResult)
				.placeInWorld(level, (BlockItem) stack.getItem(), player, hand, hitResult);

		return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
	}

	/**
	 * The encased version of this pipe for the held item, or null if the item can't encase it.
	 * Dipoles take any pipe and keep its openings; quadrupoles and cavities need a straight horizontal run.
	 * A cavity put on from the side lies on its side, its shaft across the beam.
	 */
	@Nullable
	public static BlockState encasedState(ItemStack stack, BlockState pipe) {
		return encasedState(stack, pipe, Direction.UP);
	}

	@Nullable
	public static BlockState encasedState(ItemStack stack, BlockState pipe, Direction clickedFace) {
		List<Direction> sides = BeamConductor.openSides(pipe);
		if (TBBlocks.DIPOLE.isIn(stack))
			return withSides(TBBlocks.DIPOLE.getDefaultState(), sides);

		Direction.Axis axis = BeamConductor.straightHorizontalAxis(sides);
		if (axis == null)
			return null;
		if (TBBlocks.QUADRUPOLE.isIn(stack))
			return TBBlocks.QUADRUPOLE.getDefaultState().setValue(EncasedBeamPipeBlock.AXIS, axis);
		if (TBBlocks.RF_CAVITY.isIn(stack))
			return TBBlocks.RF_CAVITY.get().encasing(axis, clickedFace);
		if (TBBlocks.RECOVERY_CAVITY.isIn(stack))
			return TBBlocks.RECOVERY_CAVITY.get().encasing(axis, clickedFace);
		return null;
	}

	/** A bare pipe with the given openings, joined up with whatever is around it. */
	public static BlockState bareAt(List<Direction> sides, Level level, BlockPos pos) {
		BlockState pipe = withSides(TBBlocks.BEAM_PIPE.getDefaultState(), sides);
		Direction preferred = sides.isEmpty() ? Direction.EAST : sides.get(0);
		return connect(pipe, preferred, level, pos);
	}

	/** Extends straight runs of pipe along their axis, like Create's shafts. */
	private static class PlacementHelper implements IPlacementHelper {

		@Override
		public Predicate<ItemStack> getItemPredicate() {
			return TBBlocks.BEAM_PIPE::isIn;
		}

		@Override
		public Predicate<BlockState> getStatePredicate() {
			return state -> state.getBlock() instanceof BeamPipeBlock && state.getValue(SHAPE) != Shape.BENT;
		}

		@Override
		public PlacementOffset getOffset(Player player, Level level, BlockState state, BlockPos pos, BlockHitResult ray) {
			Direction.Axis axis = switch (state.getValue(SHAPE)) {
				case X -> Direction.Axis.X;
				case Y -> Direction.Axis.Y;
				default -> Direction.Axis.Z;
			};
			for (Direction direction : IPlacementHelper.orderedByDistance(pos, ray.getLocation(), d -> d.getAxis() == axis)) {
				BlockPos next = pos.relative(direction);
				int steps = 1;
				while (steps < 16 && getStatePredicate().test(level.getBlockState(next))) {
					next = next.relative(direction);
					steps++;
				}
				if (level.getBlockState(next).canBeReplaced())
					return PlacementOffset.success(next, placed -> withSides(placed, List.of(direction, direction.getOpposite())));
			}
			return PlacementOffset.fail();
		}
	}
}
