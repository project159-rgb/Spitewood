package com.can.spitewood.block;

import com.can.spitewood.blockentity.AxeStumpBlockEntity;
import com.can.spitewood.registry.ModBlockEntities;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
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
 * Innocent-looking cut Spitewood stump hiding a spring-loaded iron axe arm,
 * powered by {@link AxeStumpBlockEntity}.
 * <p>
 * When any alive non-Creative/Spectator {@link net.minecraft.world.entity.LivingEntity}
 * steps into the surrounding 3x3 footprint, extends an iron axe arm over 7 ticks with a
 * metallic draw tell, sweeps a rapid 360-degree shield-blockable cleave over 9 ticks,
 * retracts over 5 ticks, and enters cooldown. ZERO owner immunity.
 */
public class AxeStumpBlock extends Block implements EntityBlock {
    public static final MapCodec<AxeStumpBlock> CODEC = simpleCodec(AxeStumpBlock::new);
    private static final VoxelShape SHAPE = Block.box(1.0, 0.0, 1.0, 15.0, 14.0, 15.0);

    public AxeStumpBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(TrapSentinelHelper.ALIGNMENT, TrapAlignment.WILD));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TrapSentinelHelper.ALIGNMENT);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AxeStumpBlockEntity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> blockEntityType
    ) {
        if (blockEntityType != ModBlockEntities.AXE_STUMP.get()) {
            return null;
        }
        return (BlockEntityTicker<T>) (level.isClientSide
                ? (BlockEntityTicker<AxeStumpBlockEntity>) AxeStumpBlockEntity::clientTick
                : (BlockEntityTicker<AxeStumpBlockEntity>) AxeStumpBlockEntity::serverTick);
    }
}
