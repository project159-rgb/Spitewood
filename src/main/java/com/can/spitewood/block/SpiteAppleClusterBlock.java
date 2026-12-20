package com.can.spitewood.block;

import com.can.spitewood.blockentity.SpiteAppleClusterBlockEntity;
import com.can.spitewood.entity.HomingAppleEntity;
import com.can.spitewood.registry.ModBlockEntities;
import com.can.spitewood.registry.ModBlocks;
import com.can.spitewood.registry.ModItems;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.Tags;

import javax.annotation.Nullable;

/**
 * Hanging hostile apple cluster growing beneath Spitewood leaves or solid ceilings.
 * <p>
 * Grows from {@code age=0} (unripe) -> {@code age=1} (growing) -> {@code age=2} (ripe).
 * Right-clicking a ripe cluster with Shears cleanly harvests {@link ModItems#SPITE_APPLE_CLUSTER}
 * and resets to {@code age=0} with no attack. Otherwise, approaching within range, striking/breaking
 * the ripe cluster, or chopping its parent tree drops a chasing {@link HomingAppleEntity}.
 * ZERO owner immunity.
 */
public class SpiteAppleClusterBlock extends Block implements EntityBlock, BonemealableBlock {
    public static final MapCodec<SpiteAppleClusterBlock> CODEC = simpleCodec(SpiteAppleClusterBlock::new);
    public static final int MAX_AGE = 2;
    public static final IntegerProperty AGE = BlockStateProperties.AGE_2;

    private static final VoxelShape SHAPE_AGE_0 = Block.box(5.0, 8.0, 5.0, 11.0, 16.0, 11.0);
    private static final VoxelShape SHAPE_AGE_1 = Block.box(3.5, 5.0, 3.5, 12.5, 16.0, 12.5);
    private static final VoxelShape SHAPE_AGE_2 = Block.box(2.5, 3.0, 2.5, 13.5, 16.0, 13.5);

    public SpiteAppleClusterBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(AGE, 0));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AGE);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(AGE)) {
            case 0 -> SHAPE_AGE_0;
            case 1 -> SHAPE_AGE_1;
            default -> SHAPE_AGE_2;
        };
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos abovePos = pos.above();
        BlockState aboveState = level.getBlockState(abovePos);
        return aboveState.is(BlockTags.LEAVES)
                || aboveState.is(BlockTags.LOGS);
    }

    @Override
    protected BlockState updateShape(
            BlockState state, Direction direction, BlockState neighborState,
            LevelAccessor level, BlockPos pos, BlockPos neighborPos
    ) {
        if (direction == Direction.UP && !state.canSurvive(level, pos)) {
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return state.getValue(AGE) < MAX_AGE;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        int age = state.getValue(AGE);
        if (age < MAX_AGE && CommonHooks.canCropGrow(level, pos, state, random.nextInt(5) == 0)) {
            BlockState grown = state.setValue(AGE, age + 1);
            level.setBlock(pos, grown, Block.UPDATE_ALL);
            CommonHooks.fireCropGrowPost(level, pos, state);
            level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(grown));
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(AGE) >= MAX_AGE && random.nextInt(6) == 0) {
            double px = pos.getX() + 0.25 + random.nextDouble() * 0.5;
            double py = pos.getY() + 0.25 + random.nextDouble() * 0.45;
            double pz = pos.getZ() + 0.25 + random.nextDouble() * 0.5;
            level.addParticle(ParticleTypes.SMOKE, px, py, pz, 0.0, 0.015, 0.0);
            if (random.nextInt(3) == 0) {
                level.addParticle(ParticleTypes.FLAME, px, py, pz, 0.0, 0.01, 0.0);
            }
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hitResult
    ) {
        int age = state.getValue(AGE);

        // Shears cleanly harvest ripe Spite Apple Clusters with zero hostility
        if (age >= MAX_AGE && (stack.is(Items.SHEARS) || stack.is(Tags.Items.TOOLS_SHEAR))) {
            if (!level.isClientSide) {
                popResource(level, pos, new ItemStack(ModItems.SPITE_APPLE_CLUSTER.get(), 1));
                BlockState resetState = state.setValue(AGE, 0);
                level.setBlock(pos, resetState, Block.UPDATE_ALL);

                stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));

                level.playSound(null, pos, SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS, 1.0F, 1.15F);
                level.playSound(null, pos, SoundEvents.AZALEA_LEAVES_BREAK, SoundSource.BLOCKS, 0.55F, 1.3F);

                if (level instanceof ServerLevel serverLevel) {
                    serverLevel.sendParticles(
                            new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.SPITEWOOD_LEAVES.get().defaultBlockState()),
                            pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                            8, 0.25, 0.25, 0.25, 0.05
                    );
                }
                level.gameEvent(player, GameEvent.SHEAR, pos);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        if (age < MAX_AGE && stack.is(Items.BONE_MEAL)) {
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }

        return super.useItemOn(stack, state, level, pos, player, hand, hitResult);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && level instanceof ServerLevel serverLevel
                && !player.isCreative() && !player.isSpectator()) {
            BlockState liveState = serverLevel.getBlockState(pos);
            if (liveState.is(ModBlocks.SPITE_APPLE_CLUSTER.get()) && liveState.getValue(AGE) >= MAX_AGE) {
                triggerClusterDrop(serverLevel, pos, liveState, player, false);
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    /**
     * Drops a chasing {@link HomingAppleEntity} from a ripe Spite Apple Cluster.
     * Mutates the block immediately (to {@code age=0} or air) to prevent double-spawning.
     *
     * @return {@code true} if a Homing Apple was spawned
     */
    public static boolean triggerClusterDrop(
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            @Nullable LivingEntity target,
            boolean removeBlock
    ) {
        if (level.getDifficulty() == Difficulty.PEACEFUL
                || !state.is(ModBlocks.SPITE_APPLE_CLUSTER.get())
                || state.getValue(AGE) < MAX_AGE) {
            return false;
        }

        if (removeBlock) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        } else {
            level.setBlock(pos, state.setValue(AGE, 0), Block.UPDATE_ALL);
        }

        double spawnX = pos.getX() + 0.5;
        double spawnY = pos.getY() + 0.35;
        double spawnZ = pos.getZ() + 0.5;

        HomingAppleEntity apple = new HomingAppleEntity(level, spawnX, spawnY, spawnZ);
        double vx = (level.random.nextDouble() - 0.5) * 0.18;
        double vz = (level.random.nextDouble() - 0.5) * 0.18;
        apple.setDeltaMovement(vx, -0.06, vz);
        if (target != null) {
            apple.setInitialTarget(target);
        }
        level.addFreshEntity(apple);

        level.playSound(null, pos, SoundEvents.SWEET_BERRY_BUSH_BREAK, SoundSource.BLOCKS, 0.9F, 0.75F);
        level.playSound(null, pos, SoundEvents.CREEPER_PRIMED, SoundSource.HOSTILE, 0.55F, 1.55F);

        level.sendParticles(ParticleTypes.SMOKE, spawnX, spawnY, spawnZ, 6, 0.18, 0.15, 0.18, 0.03);
        level.sendParticles(ParticleTypes.FLAME, spawnX, spawnY, spawnZ, 4, 0.15, 0.15, 0.15, 0.02);
        level.sendParticles(
                new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.SPITEWOOD_LEAVES.get().defaultBlockState()),
                spawnX, pos.getY() + 0.75, spawnZ,
                6, 0.25, 0.15, 0.25, 0.05
        );

        return true;
    }

    @Override
    public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) {
        return state.getValue(AGE) < MAX_AGE;
    }

    @Override
    public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state) {
        return true;
    }

    @Override
    public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state) {
        int nextAge = Math.min(MAX_AGE, state.getValue(AGE) + 1);
        level.setBlock(pos, state.setValue(AGE, nextAge), Block.UPDATE_ALL);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SpiteAppleClusterBlockEntity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> blockEntityType
    ) {
        if (level.isClientSide
                || blockEntityType != ModBlockEntities.SPITE_APPLE_CLUSTER.get()
                || state.getValue(AGE) < MAX_AGE) {
            return null;
        }
        return (BlockEntityTicker<T>) (BlockEntityTicker<SpiteAppleClusterBlockEntity>) SpiteAppleClusterBlockEntity::serverTick;
    }
}
