package com.dfwm.ttrpg.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A rod fixed in place. Nothing holds it up, and one can stand on it. */
public final class ImmovableRod extends Block implements SimpleWaterloggedBlock {
    private static final VoxelShape ALONG_X = box(0, 6, 6, 16, 10, 10);
    private static final VoxelShape ALONG_Z = box(6, 6, 0, 10, 10, 16);

    ImmovableRod(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.X).setValue(BlockStateProperties.WATERLOGGED, false));
    }

    /** Across the view, like a rung. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS, c.getHorizontalDirection().getClockWise().getAxis())
                .setValue(BlockStateProperties.WATERLOGGED, c.getLevel().getFluidState(c.getClickedPos()).getType() == Fluids.WATER);
    }

    @Override
    public InteractionResult use(BlockState s, Level level, BlockPos pos, Player p, InteractionHand hand, BlockHitResult hit) {
        if (!p.mayBuild()) return InteractionResult.PASS;
        if (!level.isClientSide()) {
            level.removeBlock(pos, false);
            level.playSound(null, pos, getSoundType(s, level, pos, p).getBreakSound(), p.getSoundSource(), 0.8f, 1.2f);
            ItemStack rod = new ItemStack(this);
            if (!p.getAbilities().instabuild && !p.getInventory().add(rod)) p.drop(rod, false);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    public BlockState updateShape(BlockState s, Direction from, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos at) {
        if (s.getValue(BlockStateProperties.WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        return s;
    }

    @Override
    public FluidState getFluidState(BlockState s) {
        return s.getValue(BlockStateProperties.WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(s);
    }

    @Override
    public VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
        return s.getValue(BlockStateProperties.HORIZONTAL_AXIS) == Direction.Axis.X ? ALONG_X : ALONG_Z;
    }

    @Override
    public BlockState rotate(BlockState s, Rotation turn) {
        return turn == Rotation.CLOCKWISE_90 || turn == Rotation.COUNTERCLOCKWISE_90 ? s.cycle(BlockStateProperties.HORIZONTAL_AXIS) : s;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(BlockStateProperties.HORIZONTAL_AXIS, BlockStateProperties.WATERLOGGED);
    }
}
