package com.dfwm.ttrpg.block;

import com.dfwm.ttrpg.config.TtrpgConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

/** Where scrolls are written and learned. Two blocks wide and placed as one, like a bed; left and right are as seen from the front. */
public final class ScribeTable extends HorizontalDirectionalBlock {
    public static final BooleanProperty RIGHT = BooleanProperty.create("right");
    /** How far away the table still counts, a little more than a player reaches. */
    private static final int NEAR = 6;
    private static final VoxelShape SHAPE = Shapes.or(Block.box(0, 12, 0, 16, 14, 16), Block.box(1, 0, 1, 15, 12, 15));

    ScribeTable(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(RIGHT, false));
    }

    /** Whether this player may work with scrolls here. */
    public static boolean isMissing(Player p) {
        if (!TtrpgConfig.SCROLLS_NEED_TABLE.get()) return false;
        return BlockPos.betweenClosedStream(p.getBoundingBox().inflate(NEAR)).noneMatch(at -> p.level().isLoaded(at) && p.level().getBlockState(at).getBlock() instanceof ScribeTable && at.distToCenterSqr(p.getEyePosition()) <= NEAR * NEAR);
    }

    /** From this half to the other one. The front looks at the player, so its left is where the block's clockwise side is. */
    private static Direction toOther(BlockState s) {
        Direction right = s.getValue(FACING).getCounterClockWise();
        return s.getValue(RIGHT) ? right.getOpposite() : right;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState left = defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite());
        for (BlockState s : new BlockState[]{left, left.setValue(RIGHT, true)}) {
            BlockPos other = c.getClickedPos().relative(toOther(s));
            if (c.getLevel().getBlockState(other).canBeReplaced(c) && c.getLevel().getWorldBorder().isWithinBounds(other)) return s;
        }
        return null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState s, LivingEntity by, ItemStack stack) {
        if (level.isClientSide()) return;
        level.setBlock(pos.relative(toOther(s)), s.cycle(RIGHT), 3);
        level.blockUpdated(pos, Blocks.AIR);
        s.updateNeighbourShapes(level, pos, 3);
    }

    @Override
    public BlockState updateShape(BlockState s, Direction from, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos at) {
        if (from != toOther(s)) return s;
        return neighbour.is(this) && neighbour.getValue(RIGHT) != s.getValue(RIGHT) && neighbour.getValue(FACING) == s.getValue(FACING) ? s : Blocks.AIR.defaultBlockState();
    }

    /** Only the left half drops the table. In creative nothing may drop, so that half goes first and quietly. */
    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState s, Player p) {
        BlockPos other = pos.relative(toOther(s));
        BlockState left = level.getBlockState(other);
        if (!level.isClientSide() && p.isCreative() && s.getValue(RIGHT) && left.is(this) && !left.getValue(RIGHT)) {
            level.setBlock(other, Blocks.AIR.defaultBlockState(), 35);
            level.levelEvent(p, 2001, other, Block.getId(left));
        }
        super.playerWillDestroy(level, pos, s, p);
    }

    @Override
    public InteractionResult use(BlockState s, Level level, BlockPos pos, Player p, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide()) DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.dfwm.ttrpg.client.ScribeScreen.open(p.getItemInHand(hand)));
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    public VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
        return SHAPE;
    }

    @Override
    public boolean isPathfindable(BlockState s, BlockGetter level, BlockPos pos, PathComputationType type) {
        return false;
    }

    /** A mirrored table has its halves the other way round. */
    @Override
    public BlockState mirror(BlockState s, Mirror mirror) {
        return mirror == Mirror.NONE ? s : s.rotate(mirror.getRotation(s.getValue(FACING))).cycle(RIGHT);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, RIGHT);
    }
}
