package com.can.spitewood.block;

import com.can.spitewood.blockentity.GloomPuffshroomBlockEntity;
import com.can.spitewood.registry.ModBlockEntities;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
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
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * Gloom Puffshroom spore-bursting fungus trap.
 * <p>
 * When approached or stepped on by any valid non-beetle {@link LivingEntity}, vents a dense
 * dark spore cloud applying {@link net.minecraft.world.effect.MobEffects#BLINDNESS} within 4 blocks
 * and deflates ({@link #PUFFED} = {@code true}) for 80 ticks before reinflating.
 * Server-only staggered 4-tick ticker (0 client tick). ZERO owner immunity.
 */
public class GloomPuffshroomBlock extends BushBlock implements EntityBlock {
    public static final MapCodec<GloomPuffshroomBlock> CODEC = simpleCodec(GloomPuffshroomBlock::new);
    public static final BooleanProperty PUFFED = BooleanProperty.create("puffed");

    private static final VoxelShape NORMAL_SHAPE = Shapes.or(
            Block.box(5.0, 0.0, 5.0, 11.0, 5.0, 11.0),
            Block.box(3.0, 4.0, 3.0, 13.0, 11.0, 13.0)
    );
    private static final VoxelShape PUFFED_SHAPE = Shapes.or(
            Block.box(5.0, 0.0, 5.0, 11.0, 4.0, 11.0),
            Block.box(3.0, 3.0, 3.0, 13.0, 8.0, 13.0)
    );

    public GloomPuffshroomBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(PUFFED, false)
                .setValue(TrapSentinelHelper.ALIGNMENT, TrapAlignment.WILD));
    }

    @Override
    protected MapCodec<? extends BushBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PUFFED, TrapSentinelHelper.ALIGNMENT);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(PUFFED) ? PUFFED_SHAPE : NORMAL_SHAPE;
    }

    @Override
    protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
        return state.is(BlockTags.DIRT)
                || state.is(Blocks.MOSS_BLOCK)
                || state.is(Blocks.FARMLAND);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(PUFFED) && random.nextInt(9) == 0) {
            double px = pos.getX() + 0.25 + random.nextDouble() * 0.5;
            double py = pos.getY() + 0.5 + random.nextDouble() * 0.3;
            double pz = pos.getZ() + 0.25 + random.nextDouble() * 0.5;
            level.addParticle(ParticleTypes.ASH, px, py, pz, 0.0, 0.015, 0.0);
            if (random.nextInt(3) == 0) {
                level.addParticle(ParticleTypes.SPORE_BLOSSOM_AIR, px, py, pz, 0.0, 0.01, 0.0);
            }
        }
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        super.stepOn(level, pos, state, entity);
        tryImmediatePuff(level, pos, state, entity);
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        super.entityInside(state, level, pos, entity);
        tryImmediatePuff(level, pos, state, entity);
    }

    private static void tryImmediatePuff(Level level, BlockPos pos, BlockState state, Entity entity) {
        if (level.isClientSide || state.getValue(PUFFED) || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!(entity instanceof LivingEntity living) || !GloomPuffshroomBlockEntity.isValidTarget(state, living)) {
            return;
        }
        BlockEntity be = serverLevel.getBlockEntity(pos);
        if (be instanceof GloomPuffshroomBlockEntity puffshroom) {
            puffshroom.triggerPuff(serverLevel, pos, state);
        }
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new GloomPuffshroomBlockEntity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> blockEntityType
    ) {
        if (level.isClientSide || blockEntityType != ModBlockEntities.GLOOM_PUFFSHROOM.get()) {
            return null;
        }
        return (BlockEntityTicker<T>) (BlockEntityTicker<GloomPuffshroomBlockEntity>) GloomPuffshroomBlockEntity::serverTick;
    }
}
