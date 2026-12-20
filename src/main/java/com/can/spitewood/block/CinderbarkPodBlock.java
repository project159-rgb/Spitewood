package com.can.spitewood.block;

import com.can.spitewood.blockentity.CinderbarkPodBlockEntity;
import com.can.spitewood.entity.CinderBeetleEntity;
import com.can.spitewood.registry.ModBlocks;
import com.can.spitewood.registry.ModEntities;
import com.can.spitewood.registry.ModItems;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.Tags;
import org.joml.Vector3f;

import javax.annotation.Nullable;

/**
 * Hanging beetle burrow pod growing beneath Cinderbark canopies or sturdy undersides.
 * <p>
 * Grows slowly through {@code age=0..2} via random ticks. Right-clicking a ripe pod
 * ({@code age=2}) with Shears cleanly harvests {@link ModItems#CINDERBARK_POD} and resets
 * {@code age=0} with no beetle spawn. Breaking a ripe pod, chopping its parent Cinderbark
 * tree, or making loud nearby sounds cracks it open to drop a {@link CinderBeetleEntity}
 * (capped at 3 beetles within 12 blocks and disabled in Peaceful). 0-TPS (no BlockEntity ticker).
 */
public class CinderbarkPodBlock extends Block implements EntityBlock, BonemealableBlock {
    public static final MapCodec<CinderbarkPodBlock> CODEC = simpleCodec(CinderbarkPodBlock::new);
    public static final int MAX_AGE = 2;
    public static final IntegerProperty AGE = BlockStateProperties.AGE_2;

    private static final double ANTI_SPAM_RADIUS = 12.0;
    private static final int MAX_NEARBY_BEETLES = 3;
    private static final DustParticleOptions AMBER_DUST =
            new DustParticleOptions(new Vector3f(0.86F, 0.56F, 0.20F), 1.0F);

    private static final VoxelShape SHAPE_AGE_0 = Block.box(5.0, 9.0, 5.0, 11.0, 16.0, 11.0);
    private static final VoxelShape SHAPE_AGE_1 = Block.box(4.0, 6.0, 4.0, 12.0, 16.0, 12.0);
    private static final VoxelShape SHAPE_AGE_2 = Block.box(3.0, 3.0, 3.0, 13.0, 16.0, 13.0);

    public CinderbarkPodBlock(BlockBehaviour.Properties properties) {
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
        if (age < MAX_AGE && CommonHooks.canCropGrow(level, pos, state, random.nextInt(7) == 0)) {
            BlockState grown = state.setValue(AGE, age + 1);
            level.setBlock(pos, grown, Block.UPDATE_ALL);
            CommonHooks.fireCropGrowPost(level, pos, state);
            level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(grown));
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(AGE) >= MAX_AGE && random.nextInt(12) == 0) {
            double px = pos.getX() + 0.3 + random.nextDouble() * 0.4;
            double py = pos.getY() + 0.25 + random.nextDouble() * 0.4;
            double pz = pos.getZ() + 0.3 + random.nextDouble() * 0.4;
            level.addParticle(AMBER_DUST, px, py, pz, 0.0, -0.01, 0.0);
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hitResult
    ) {
        int age = state.getValue(AGE);

        // Shears cleanly harvest ripe Cinderbark Pods with zero beetle spawn
        if (age >= MAX_AGE && (stack.is(Items.SHEARS) || stack.is(Tags.Items.TOOLS_SHEAR))) {
            if (!level.isClientSide) {
                popResource(level, pos, new ItemStack(ModItems.CINDERBARK_POD.get(), 1));
                BlockState resetState = state.setValue(AGE, 0);
                level.setBlock(pos, resetState, Block.UPDATE_ALL);

                stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));

                level.playSound(null, pos, SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS, 1.0F, 1.1F);
                level.playSound(null, pos, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 0.7F, 1.25F);

                if (level instanceof ServerLevel serverLevel) {
                    serverLevel.sendParticles(
                            new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.CINDERBARK_LEAVES.get().defaultBlockState()),
                            pos.getX() + 0.5, pos.getY() + 0.55, pos.getZ() + 0.5,
                            6, 0.22, 0.22, 0.22, 0.05
                    );
                    serverLevel.sendParticles(
                            new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.CINDERBARK_LOG.get().defaultBlockState()),
                            pos.getX() + 0.5, pos.getY() + 0.45, pos.getZ() + 0.5,
                            5, 0.18, 0.18, 0.18, 0.04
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
                && serverLevel.getDifficulty() != Difficulty.PEACEFUL
                && !player.isCreative() && !player.isSpectator()
                && !hasSilkTouch(serverLevel, player.getMainHandItem())) {
            BlockState liveState = serverLevel.getBlockState(pos);
            if (liveState.is(ModBlocks.CINDERBARK_POD.get()) && liveState.getValue(AGE) >= MAX_AGE) {
                triggerPodDrop(serverLevel, pos, liveState, player);
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    private static boolean hasSilkTouch(ServerLevel level, ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        return level.registryAccess()
                .lookup(Registries.ENCHANTMENT)
                .flatMap(reg -> reg.get(Enchantments.SILK_TOUCH))
                .map(holder -> EnchantmentHelper.getItemEnchantmentLevel(holder, stack) > 0)
                .orElse(false);
    }

    /**
     * Cracks open a ripe Cinderbark Pod ({@code AGE >= 2}), immediately resetting it to {@code AGE = 0}.
     * Respects Peaceful difficulty (without mutating the pod) and an anti-spam cap of 3
     * {@link CinderBeetleEntity} within 12 blocks.
     *
     * @return {@code true} if a Cinder Beetle was spawned
     */
    public static boolean triggerPodDrop(
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            @Nullable LivingEntity target
    ) {
        if (level.getDifficulty() == Difficulty.PEACEFUL
                || !state.is(ModBlocks.CINDERBARK_POD.get())
                || state.getValue(AGE) < MAX_AGE) {
            return false;
        }

        // Immediately reset age to prevent double-spawning
        level.setBlock(pos, state.setValue(AGE, 0), Block.UPDATE_ALL);

        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 0.35;
        double cz = pos.getZ() + 0.5;

        double radiusSq = ANTI_SPAM_RADIUS * ANTI_SPAM_RADIUS;
        int nearbyBeetles = level.getEntitiesOfClass(
                CinderBeetleEntity.class,
                new AABB(pos).inflate(ANTI_SPAM_RADIUS),
                b -> b.isAlive() && b.distanceToSqr(cx, cy, cz) <= radiusSq
        ).size();

        if (nearbyBeetles >= MAX_NEARBY_BEETLES) {
            level.playSound(null, pos, SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 0.8F, 1.1F);
            level.playSound(null, pos, SoundEvents.TURTLE_EGG_CRACK, SoundSource.BLOCKS, 0.75F, 0.95F);
            level.sendParticles(
                    new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.CINDERBARK_LOG.get().defaultBlockState()),
                    cx, cy, cz, 8, 0.22, 0.18, 0.22, 0.05
            );
            return false;
        }

        CinderBeetleEntity beetle = ModEntities.CINDER_BEETLE.get().create(level);
        if (beetle == null) {
            return false;
        }

        double spawnY = pos.getY() + 0.05;
        beetle.moveTo(cx, spawnY, cz, level.random.nextFloat() * 360.0F, 0.0F);
        beetle.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.TRIGGERED, null);

        double vx = (level.random.nextDouble() - 0.5) * 0.14;
        double vz = (level.random.nextDouble() - 0.5) * 0.14;
        beetle.setDeltaMovement(vx, -0.12, vz);

        if (target != null && CinderBeetleEntity.isValidCombatTarget(target)) {
            beetle.setTarget(target);
        }

        level.addFreshEntity(beetle);

        // Crisp dry wood crack + amber & leaf burst
        level.playSound(null, pos, SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 0.95F, 1.0F);
        level.playSound(null, pos, SoundEvents.TURTLE_EGG_CRACK, SoundSource.BLOCKS, 0.85F, 0.88F);

        level.sendParticles(AMBER_DUST, cx, cy, cz, 10, 0.24, 0.2, 0.24, 0.04);
        level.sendParticles(
                new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.CINDERBARK_LOG.get().defaultBlockState()),
                cx, cy, cz, 8, 0.22, 0.18, 0.22, 0.06
        );
        level.sendParticles(
                new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.CINDERBARK_LEAVES.get().defaultBlockState()),
                cx, pos.getY() + 0.7, cz, 8, 0.28, 0.18, 0.28, 0.06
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
        return new CinderbarkPodBlockEntity(pos, state);
    }
}
