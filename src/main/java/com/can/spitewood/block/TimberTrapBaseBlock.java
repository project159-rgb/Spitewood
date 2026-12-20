package com.can.spitewood.block;

import com.can.spitewood.blockentity.TimberTrapBlockEntity;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * Camouflaged base log of a Timber Trap tree, powered by {@link TimberTrapBlockEntity}.
 * <p>
 * While {@link #TRIGGERED} is {@code false}, blends in as a full-block Spitewood log.
 * When a non-Creative/Spectator {@link net.minecraft.world.entity.LivingEntity} approaches
 * within range or strikes the trunk above, the tree groans for 13 ticks and topples toward
 * them as a {@link com.can.spitewood.entity.FallingTimberEntity}, leaving behind a harmless
 * splintered cut stump ({@code triggered=true}). ZERO owner immunity.
 */
public class TimberTrapBaseBlock extends Block implements EntityBlock {
    public static final MapCodec<TimberTrapBaseBlock> CODEC = simpleCodec(TimberTrapBaseBlock::new);
    public static final BooleanProperty TRIGGERED = BooleanProperty.create("triggered");

    private static final VoxelShape TRIGGERED_STUMP_SHAPE = Block.box(1.0, 0.0, 1.0, 15.0, 6.0, 15.0);

    public TimberTrapBaseBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(TRIGGERED, false));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TRIGGERED);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(TRIGGERED) ? TRIGGERED_STUMP_SHAPE : Shapes.block();
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return state.getValue(TRIGGERED);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TimberTrapBlockEntity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> blockEntityType
    ) {
        if (level.isClientSide
                || blockEntityType != ModBlockEntities.TIMBER_TRAP.get()
                || state.getValue(TRIGGERED)) {
            return null;
        }
        return (BlockEntityTicker<T>) (BlockEntityTicker<TimberTrapBlockEntity>) TimberTrapBlockEntity::serverTick;
    }
}
