package com.can.spitewood.block;

import com.can.spitewood.blockentity.VortexBloomBlockEntity;
import com.can.spitewood.registry.ModBlockEntities;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * Swirling purple suction flower trap powered by {@link VortexBloomBlockEntity}.
 * <p>
 * While open ({@link #CLOSED} = {@code false}), smoothly pulls nearby living entities and
 * {@link com.can.spitewood.entity.HomingAppleEntity}s inward toward neighboring forest hazards.
 * Punching or clicking the flower snaps it shut ({@code closed = true}) for
 * {@link com.can.spitewood.config.SpitewoodConfig#VORTEX_CLOSED_TICKS} (80 ticks = 4s). ZERO owner immunity.
 */
public class VortexBloomBlock extends BushBlock implements EntityBlock {
    public static final MapCodec<VortexBloomBlock> CODEC = simpleCodec(VortexBloomBlock::new);
    public static final BooleanProperty CLOSED = BooleanProperty.create("closed");

    private static final VoxelShape OPEN_SHAPE = Block.box(2.0, 0.0, 2.0, 14.0, 14.0, 14.0);
    private static final VoxelShape CLOSED_SHAPE = Block.box(3.5, 0.0, 3.5, 12.5, 10.0, 12.5);

    public VortexBloomBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(CLOSED, false)
                .setValue(TrapSentinelHelper.ALIGNMENT, TrapAlignment.WILD));
    }

    @Override
    protected MapCodec<? extends BushBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CLOSED, TrapSentinelHelper.ALIGNMENT);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(CLOSED) ? CLOSED_SHAPE : OPEN_SHAPE;
    }

    @Override
    protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
        return state.is(BlockTags.DIRT)
                || state.is(Blocks.MOSS_BLOCK)
                || state.is(Blocks.FARMLAND);
    }

    @Override
    protected void attack(BlockState state, Level level, BlockPos pos, Player player) {
        super.attack(state, level, pos, player);
        if (!level.isClientSide && !state.getValue(CLOSED) && level instanceof ServerLevel serverLevel) {
            BlockEntity be = serverLevel.getBlockEntity(pos);
            if (be instanceof VortexBloomBlockEntity vortex) {
                vortex.shutFlower(serverLevel);
            }
        }
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult
    ) {
        if (!state.getValue(CLOSED)) {
            if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
                BlockEntity be = serverLevel.getBlockEntity(pos);
                if (be instanceof VortexBloomBlockEntity vortex) {
                    vortex.shutFlower(serverLevel);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useWithoutItem(state, level, pos, player, hitResult);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new VortexBloomBlockEntity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> blockEntityType
    ) {
        if (blockEntityType != ModBlockEntities.VORTEX_BLOOM.get()) {
            return null;
        }
        return (BlockEntityTicker<T>) (level.isClientSide
                ? (BlockEntityTicker<VortexBloomBlockEntity>) VortexBloomBlockEntity::clientTick
                : (BlockEntityTicker<VortexBloomBlockEntity>) VortexBloomBlockEntity::serverTick);
    }
}
