package com.can.spitewood.block;

import com.can.spitewood.blockentity.AmbushTreeRegistry;
import com.can.spitewood.config.SpitewoodConfig;
import com.can.spitewood.registry.ModDamageTypes;
import com.can.spitewood.registry.ModItems;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.BushBlock;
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

/**
 * 0-TPS (no BlockEntity) tempting glowing berry bush trap.
 * <p>
 * At {@link #AGE} 2–3, emits a tempting eerie glow and sparkles. Harvesting (right-click or
 * breaking at age >= 2) drops 1–2 {@link ModItems#BAIT_BERRY}, bites the harvester for
 * {@link SpitewoodConfig#BAIT_BITE_DAMAGE} (3.0F), and wakes EVERY non-disarmed Ambush Tree within
 * {@link SpitewoodConfig#BAIT_ALARM_RANGE} (64 blocks) via {@link AmbushTreeRegistry} into an 80-tick
 * firing salvo ignoring normal tree range. ZERO owner immunity.
 */
public class BaitBerryBushBlock extends BushBlock implements BonemealableBlock {
    public static final MapCodec<BaitBerryBushBlock> CODEC = simpleCodec(BaitBerryBushBlock::new);
    public static final int MAX_AGE = 3;
    public static final IntegerProperty AGE = BlockStateProperties.AGE_3;

    private static final VoxelShape SAPLING_SHAPE = Block.box(3.0, 0.0, 3.0, 13.0, 8.0, 13.0);
    private static final VoxelShape MID_GROWTH_SHAPE = Block.box(1.0, 0.0, 1.0, 15.0, 16.0, 15.0);

    public BaitBerryBushBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(AGE, 0));
    }

    @Override
    protected MapCodec<? extends BushBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AGE);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (state.getValue(AGE) == 0) {
            return SAPLING_SHAPE;
        }
        return state.getValue(AGE) < MAX_AGE ? MID_GROWTH_SHAPE : super.getShape(state, level, pos, context);
    }

    @Override
    public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
        int age = state.getValue(AGE);
        if (age >= 3) {
            return 7;
        }
        return age == 2 ? 4 : 0;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        int age = state.getValue(AGE);
        if (age >= 2 && random.nextInt(age == 3 ? 4 : 8) == 0) {
            double px = pos.getX() + 0.2 + random.nextDouble() * 0.6;
            double py = pos.getY() + 0.25 + random.nextDouble() * 0.55;
            double pz = pos.getZ() + 0.2 + random.nextDouble() * 0.6;
            level.addParticle(ParticleTypes.GLOW, px, py, pz, 0.0, 0.015, 0.0);
        }
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return state.getValue(AGE) < MAX_AGE;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        int age = state.getValue(AGE);
        if (age < MAX_AGE && level.getRawBrightness(pos.above(), 0) >= 9
                && CommonHooks.canCropGrow(level, pos, state, random.nextInt(5) == 0)) {
            BlockState grown = state.setValue(AGE, age + 1);
            level.setBlock(pos, grown, Block.UPDATE_CLIENTS);
            CommonHooks.fireCropGrowPost(level, pos, state);
            level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(grown));
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hitResult
    ) {
        int age = state.getValue(AGE);
        return age < MAX_AGE && stack.is(Items.BONE_MEAL)
                ? ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION
                : super.useItemOn(stack, state, level, pos, player, hand, hitResult);
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult
    ) {
        int age = state.getValue(AGE);
        if (age >= 2) {
            if (!level.isClientSide) {
                int count = 1 + level.random.nextInt(2); // 1-2 Bait Berries
                popResource(level, pos, new ItemStack(ModItems.BAIT_BERRY.get(), count));

                BlockState resetState = state.setValue(AGE, 1);
                level.setBlock(pos, resetState, Block.UPDATE_CLIENTS);
                level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(player, resetState));

                triggerBiteAndAlarm(level, pos, player);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useWithoutItem(state, level, pos, player, hitResult);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && state.getValue(AGE) >= 2 && !player.isCreative()) {
            int count = 1 + level.random.nextInt(2);
            popResource(level, pos, new ItemStack(ModItems.BAIT_BERRY.get(), count));
            triggerBiteAndAlarm(level, pos, player);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    private void triggerBiteAndAlarm(Level level, BlockPos pos, Player player) {
        if (!(level instanceof ServerLevel serverLevel)
                || serverLevel.getDifficulty() == Difficulty.PEACEFUL
                || player.isCreative()
                || player.isSpectator()) {
            return;
        }

        // Bite snap audio & particles
        serverLevel.playSound(null, pos, SoundEvents.EVOKER_FANGS_ATTACK,
                SoundSource.BLOCKS, 1.0F, 1.35F);
        serverLevel.playSound(null, pos, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES,
                SoundSource.BLOCKS, 1.0F, 0.7F);

        serverLevel.sendParticles(ParticleTypes.CRIT,
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                8, 0.25, 0.25, 0.25, 0.1);

        // Bite damage (ZERO owner immunity)
        float biteDamage = SpitewoodConfig.BAIT_BITE_DAMAGE.get().floatValue();
        player.hurt(serverLevel.damageSources().source(ModDamageTypes.BAIT_BERRY), biteDamage);

        // Global alarm: wake ALL non-disarmed Ambush Trees within 64 blocks!
        double alarmRange = SpitewoodConfig.BAIT_ALARM_RANGE.get();
        int alerted = AmbushTreeRegistry.alertAllWithin(serverLevel, pos, alarmRange, player);

        if (alerted > 0) {
            serverLevel.playSound(null, pos, SoundEvents.SCULK_SHRIEKER_SHRIEK,
                    SoundSource.BLOCKS, 0.45F, 1.55F);
        }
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
        level.setBlock(pos, state.setValue(AGE, nextAge), Block.UPDATE_CLIENTS);
    }
}
