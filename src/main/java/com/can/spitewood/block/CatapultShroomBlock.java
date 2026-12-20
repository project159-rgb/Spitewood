package com.can.spitewood.block;

import com.can.spitewood.config.SpitewoodConfig;
import com.can.spitewood.entity.CinderBeetleEntity;
import com.can.spitewood.item.BarkBootsItem;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 0-TPS (no BlockEntity) spring-loaded mushroom trap.
 * <p>
 * Launches any {@link LivingEntity} touching or stepping on it ~10 blocks skyward
 * ({@code vy = 1.32} configurable + tiny random horizontal nudge {@code ±0.18}), compresses
 * visually for 10 ticks via scheduled block tick, and applies a 15-tick PDC cooldown on the
 * entity to prevent double-bouncing. ZERO owner immunity.
 */
public class CatapultShroomBlock extends BushBlock {
    public static final MapCodec<CatapultShroomBlock> CODEC = simpleCodec(CatapultShroomBlock::new);
    public static final BooleanProperty COMPRESSED = BooleanProperty.create("compressed");

    private static final String TAG_COOLDOWN_UNTIL = "spitewood_catapult_cooldown_until";
    private static final long ENTITY_COOLDOWN_TICKS = 15L;
    private static final int COMPRESSED_RESET_TICKS = 10;
    private static final double HORIZONTAL_NUDGE = 0.18;

    private static final VoxelShape NORMAL_SHAPE = Shapes.or(
            Block.box(5.0, 0.0, 5.0, 11.0, 6.0, 11.0),
            Block.box(2.0, 6.0, 2.0, 14.0, 12.0, 14.0)
    );
    private static final VoxelShape COMPRESSED_SHAPE = Shapes.or(
            Block.box(5.0, 0.0, 5.0, 11.0, 3.0, 11.0),
            Block.box(1.0, 3.0, 1.0, 15.0, 8.0, 15.0)
    );

    public CatapultShroomBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(COMPRESSED, false)
                .setValue(TrapSentinelHelper.ALIGNMENT, TrapAlignment.WILD));
    }

    @Override
    protected MapCodec<? extends BushBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(COMPRESSED, TrapSentinelHelper.ALIGNMENT);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(COMPRESSED) ? COMPRESSED_SHAPE : NORMAL_SHAPE;
    }

    @Override
    protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
        return state.is(BlockTags.DIRT)
                || state.is(Blocks.MOSS_BLOCK)
                || state.is(Blocks.FARMLAND);
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        super.stepOn(level, pos, state, entity);
        tryLaunch(state, level, pos, entity);
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        super.entityInside(state, level, pos, entity);
        tryLaunch(state, level, pos, entity);
    }

    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float fallDistance) {
        entity.causeFallDamage(fallDistance, 0.25F, entity.damageSources().fall());
        tryLaunch(state, level, pos, entity);
    }

    private void tryLaunch(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (level.isClientSide || !(entity instanceof LivingEntity living)) {
            return;
        }
        boolean isSentinel = TrapSentinelHelper.isSentinelAligned(state);
        if (living instanceof CinderBeetleEntity && !isSentinel) {
            return;
        }
        if (!living.isAlive() || living.isSpectator()) {
            return;
        }
        if (living instanceof Player player && (player.isCreative() || player.getAbilities().flying)) {
            return;
        }
        if (!TrapSentinelHelper.isTrapTargetAllowed(state, living)) {
            return;
        }
        if (BarkBootsItem.tryConsumeTrapProtection(living)) {
            return;
        }

        long now = level.getGameTime();
        CompoundTag pdc = living.getPersistentData();
        if (now < pdc.getLong(TAG_COOLDOWN_UNTIL)) {
            return;
        }
        pdc.putLong(TAG_COOLDOWN_UNTIL, now + ENTITY_COOLDOWN_TICKS);

        double launchVy = SpitewoodConfig.CATAPULT_LAUNCH_VELOCITY.get();
        double nudgeX = (level.random.nextDouble() * 2.0 - 1.0) * HORIZONTAL_NUDGE;
        double nudgeZ = (level.random.nextDouble() * 2.0 - 1.0) * HORIZONTAL_NUDGE;

        Vec3 current = living.getDeltaMovement();
        living.setDeltaMovement(current.x * 0.5 + nudgeX, launchVy, current.z * 0.5 + nudgeZ);
        living.fallDistance = 0.0F;
        living.hasImpulse = true;
        living.hurtMarked = true;

        level.playSound(null, pos, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.85F, 1.35F);
        level.playSound(null, pos, SoundEvents.SLIME_JUMP, SoundSource.BLOCKS, 1.0F, 1.15F);

        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.CLOUD,
                    pos.getX() + 0.5, pos.getY() + 0.75, pos.getZ() + 0.5,
                    10, 0.3, 0.1, 0.3, 0.06);
            serverLevel.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR,
                    pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5,
                    6, 0.25, 0.15, 0.25, 0.03);
        }

        if (!state.getValue(COMPRESSED)) {
            level.setBlock(pos, state.setValue(COMPRESSED, true), Block.UPDATE_ALL);
        }
        level.scheduleTick(pos, this, COMPRESSED_RESET_TICKS);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(COMPRESSED)) {
            level.setBlock(pos, state.setValue(COMPRESSED, false), Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.FUNGUS_PLACE, SoundSource.BLOCKS, 0.6F, 1.25F);
        }
    }
}
