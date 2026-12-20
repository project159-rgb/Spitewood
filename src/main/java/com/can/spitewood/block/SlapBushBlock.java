package com.can.spitewood.block;

import com.can.spitewood.blockentity.SlapBushBlockEntity;
import com.can.spitewood.registry.ModBlockEntities;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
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
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * Thorny bush trap powered by {@link SlapBushBlockEntity}.
 * Whips any nearby {@link net.minecraft.world.entity.LivingEntity} with heavy horizontal
 * knockback after a 5-tick tell windup. ZERO owner immunity.
 */
public class SlapBushBlock extends BushBlock implements EntityBlock {
    public static final MapCodec<SlapBushBlock> CODEC = simpleCodec(SlapBushBlock::new);
    private static final VoxelShape SHAPE = Block.box(2.0, 0.0, 2.0, 14.0, 14.0, 14.0);

    public SlapBushBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(TrapSentinelHelper.ALIGNMENT, TrapAlignment.WILD));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TrapSentinelHelper.ALIGNMENT);
    }

    @Override
    protected MapCodec<? extends BushBlock> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
        return state.is(BlockTags.DIRT)
                || state.is(Blocks.MOSS_BLOCK)
                || state.is(Blocks.FARMLAND);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SlapBushBlockEntity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> blockEntityType
    ) {
        if (blockEntityType != ModBlockEntities.SLAP_BUSH.get()) {
            return null;
        }
        return (BlockEntityTicker<T>) (level.isClientSide
                ? (BlockEntityTicker<SlapBushBlockEntity>) SlapBushBlockEntity::clientTick
                : (BlockEntityTicker<SlapBushBlockEntity>) SlapBushBlockEntity::serverTick);
    }
}
