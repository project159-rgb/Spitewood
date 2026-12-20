package com.can.spitewood.block;

import com.can.spitewood.SpitewoodMod;
import com.can.spitewood.config.SpitewoodConfig;
import com.can.spitewood.entity.CinderBeetleEntity;
import com.can.spitewood.item.BarkBootsItem;
import com.can.spitewood.registry.ModBlocks;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 0-TPS (no BlockEntity) grasping snare vine trap.
 * <p>
 * Roots any non-immune {@link LivingEntity} (excluding Creative/Spectator players) for
 * {@link SpitewoodConfig#SNARE_DURATION_TICKS} (50 ticks = 2.5s) using Slowness + an
 * {@link Attributes#JUMP_STRENGTH} {@code -1.0} transient modifier (1.21.1-safe jump block
 * without broken negative Jump Boost amplifier or camera distortion) + horizontal velocity
 * clamp. Breaking the vine immediately releases victims and grants
 * {@link SpitewoodConfig#SNARE_IMMUNITY_TICKS} (60 ticks = 3s) immunity. ZERO owner immunity.
 */
public class SnareVineBlock extends BushBlock {
    public static final MapCodec<SnareVineBlock> CODEC = simpleCodec(SnareVineBlock::new);
    public static final BooleanProperty SNARED = BooleanProperty.create("snared");

    public static final String TAG_IMMUNE_UNTIL = "spitewood_snare_immune_until";
    public static final String TAG_SNARED_UNTIL = "spitewood_snare_until";
    public static final String TAG_SNARE_POS = "spitewood_snare_pos";
    public static final String TAG_SNARE_DIM = "spitewood_snare_dim";

    private static final Map<ResourceKey<Level>, Set<UUID>> ACTIVE_SNARED = new ConcurrentHashMap<>();
    private static final int NATURAL_EXPIRY_GRACE_TICKS = 30;
    private static final VoxelShape SHAPE = Block.box(2.0, 0.0, 2.0, 14.0, 8.0, 14.0);

    private static final ResourceLocation JUMP_ROOT_MODIFIER_ID = SpitewoodMod.id("snare_vine_root_jump");
    private static final AttributeModifier JUMP_ROOT_MODIFIER = new AttributeModifier(
            JUMP_ROOT_MODIFIER_ID,
            -1.0,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
    );

    public SnareVineBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(SNARED, false)
                .setValue(TrapSentinelHelper.ALIGNMENT, TrapAlignment.WILD));
    }

    @Override
    protected MapCodec<? extends BushBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SNARED, TrapSentinelHelper.ALIGNMENT);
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

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (!(entity instanceof LivingEntity living) || !living.isAlive()) {
            return;
        }
        boolean isSentinel = TrapSentinelHelper.isSentinelAligned(state);
        if (living instanceof CinderBeetleEntity && !isSentinel) {
            return;
        }
        if (living instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return;
        }
        if (!TrapSentinelHelper.isTrapTargetAllowed(state, living)) {
            return;
        }
        if (BarkBootsItem.tryConsumeTrapProtection(living)) {
            return;
        }

        if (level.isClientSide) {
            if (state.getValue(SNARED) && living.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) {
                living.makeStuckInBlock(state, new Vec3(0.05, 0.2, 0.05));
            }
            return;
        }

        long now = level.getGameTime();
        CompoundTag pdc = living.getPersistentData();
        if (now < pdc.getLong(TAG_IMMUNE_UNTIL)) {
            return;
        }

        if (now < pdc.getLong(TAG_SNARED_UNTIL)) {
            living.makeStuckInBlock(state, new Vec3(0.05, 0.2, 0.05));
            return;
        }

        // Apply root / snare!
        int duration = Math.max(10, SpitewoodConfig.SNARE_DURATION_TICKS.get());
        pdc.putLong(TAG_SNARED_UNTIL, now + duration);
        pdc.putLong(TAG_SNARE_POS, pos.asLong());
        pdc.putString(TAG_SNARE_DIM, level.dimension().location().toString());
        trackSnared(level.dimension(), living.getUUID());

        living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, 6, false, true, true));
        applyJumpBlock(living);

        Vec3 vel = living.getDeltaMovement();
        living.setDeltaMovement(0.0, Math.min(vel.y, 0.0), 0.0);
        living.makeStuckInBlock(state, new Vec3(0.05, 0.2, 0.05));
        living.hurtMarked = true;

        BlockState snaredState = state.getValue(SNARED) ? state : state.setValue(SNARED, true);
        if (!state.getValue(SNARED)) {
            level.setBlock(pos, snaredState, Block.UPDATE_ALL);
        }
        level.scheduleTick(pos, this, duration + 2);

        level.playSound(null, pos, SoundEvents.VINE_PLACE, SoundSource.BLOCKS, 1.0F, 0.75F);
        level.playSound(null, pos, SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.BLOCKS, 0.9F, 0.9F);
        level.playSound(null, pos, SoundEvents.COBWEB_PLACE, SoundSource.BLOCKS, 0.85F, 1.1F);

        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, snaredState),
                    pos.getX() + 0.5, pos.getY() + 0.35, pos.getZ() + 0.5,
                    10, 0.3, 0.2, 0.3, 0.06);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(SNARED)) {
            Set<UUID> dimSet = ACTIVE_SNARED.get(level.dimension());
            if (dimSet != null && !dimSet.isEmpty()) {
                long now = level.getGameTime();
                long packedPos = pos.asLong();
                List<LivingEntity> standing = level.getEntitiesOfClass(
                        LivingEntity.class,
                        new AABB(pos).inflate(0.5),
                        e -> e.isAlive() && dimSet.contains(e.getUUID())
                );
                for (LivingEntity living : standing) {
                    CompoundTag pdc = living.getPersistentData();
                    if (pdc.contains(TAG_SNARED_UNTIL)
                            && now < pdc.getLong(TAG_SNARED_UNTIL)
                            && pdc.getLong(TAG_SNARE_POS) == packedPos) {
                        level.scheduleTick(pos, this, 10);
                        return;
                    }
                }
            }
            level.setBlock(pos, state.setValue(SNARED, false), Block.UPDATE_ALL);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel) {
            releaseEntitiesAt(serverLevel, pos, null);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    // -------------------------------------------------------------------------
    // Static Snare Lifecycle Helpers (Invoked by ModEvents)
    // -------------------------------------------------------------------------

    /**
     * Fast zero-allocation guard for {@link com.can.spitewood.event.ModEvents#onEntityTickPost}
     * so unsnared mobs never allocate a lazy {@link CompoundTag}.
     */
    public static boolean needsSnareTick(LivingEntity living) {
        Set<UUID> dimSet = ACTIVE_SNARED.get(living.level().dimension());
        return dimSet != null && dimSet.contains(living.getUUID());
    }

    public static void clearLevelTracking(ResourceKey<Level> dim) {
        ACTIVE_SNARED.remove(dim);
    }

    public static void clearActiveTracking() {
        ACTIVE_SNARED.clear();
    }

    public static void onEntityLeaveOrDimensionChange(LivingEntity living) {
        UUID id = living.getUUID();
        boolean wasTracked = false;
        for (Set<UUID> set : ACTIVE_SNARED.values()) {
            if (set.remove(id)) {
                wasTracked = true;
            }
        }
        boolean hadJumpMod = hasJumpBlock(living);
        if (!wasTracked && !hadJumpMod) {
            return;
        }
        removeJumpBlock(living);
        CompoundTag pdc = living.getPersistentData();
        boolean wasSnared = pdc.contains(TAG_SNARED_UNTIL);
        pdc.remove(TAG_SNARED_UNTIL);
        pdc.remove(TAG_SNARE_POS);
        pdc.remove(TAG_SNARE_DIM);
        if (wasSnared) {
            living.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        }
    }

    private static void trackSnared(ResourceKey<Level> dim, UUID uuid) {
        ACTIVE_SNARED.computeIfAbsent(dim, k -> ConcurrentHashMap.newKeySet()).add(uuid);
    }

    private static void untrackSnared(ResourceKey<Level> dim, UUID uuid) {
        Set<UUID> set = ACTIVE_SNARED.get(dim);
        if (set != null) {
            set.remove(uuid);
        }
    }

    public static void tickSnaredEntity(LivingEntity living) {
        if (living.level().isClientSide || !(living.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        CompoundTag pdc = living.getPersistentData();
        if (!pdc.contains(TAG_SNARED_UNTIL)) {
            untrackSnared(serverLevel.dimension(), living.getUUID());
            return;
        }

        long now = serverLevel.getGameTime();

        if (pdc.contains(TAG_SNARE_DIM)
                && !serverLevel.dimension().location().toString().equals(pdc.getString(TAG_SNARE_DIM))) {
            releaseFromSnare(living, now, 0, false);
            return;
        }

        if (!living.isAlive() || (living instanceof Player p && (p.isCreative() || p.isSpectator()))) {
            releaseFromSnare(living, now, 0, false);
            return;
        }

        long snaredUntil = pdc.getLong(TAG_SNARED_UNTIL);
        if (now >= snaredUntil) {
            releaseFromSnare(living, now, NATURAL_EXPIRY_GRACE_TICKS, true);
            return;
        }

        if (pdc.contains(TAG_SNARE_POS)) {
            BlockPos vinePos = BlockPos.of(pdc.getLong(TAG_SNARE_POS));
            if (serverLevel.isLoaded(vinePos)) {
                BlockState vineState = serverLevel.getBlockState(vinePos);
                if (!vineState.is(ModBlocks.SNARE_VINE.get())
                        || !TrapSentinelHelper.isTrapTargetAllowed(vineState, living)) {
                    releaseFromSnare(living, now, SpitewoodConfig.SNARE_IMMUNITY_TICKS.get(), false);
                    return;
                }
            }
        }

        // Maintain root: block jump strength and clamp horizontal + upward velocity
        applyJumpBlock(living);

        Vec3 vel = living.getDeltaMovement();
        if (vel.x * vel.x + vel.z * vel.z > 1.0E-4 || vel.y > 0.04) {
            living.setDeltaMovement(0.0, Math.min(vel.y, 0.0), 0.0);
            living.hurtMarked = true;
        }

        if ((now & 7L) == 0L) {
            serverLevel.sendParticles(
                    new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.SNARE_VINE.get().defaultBlockState()),
                    living.getX(), living.getY() + 0.25, living.getZ(),
                    3, 0.25, 0.1, 0.25, 0.02
            );
        }
    }

    /**
     * Immediately frees everyone snared by the vine at {@code pos} (plus {@code breaker}) and
     * grants {@link SpitewoodConfig#SNARE_IMMUNITY_TICKS} (60 ticks = 3s) immunity.
     */
    public static void releaseEntitiesAt(ServerLevel level, BlockPos pos, @Nullable LivingEntity breaker) {
        long now = level.getGameTime();
        long packedPos = pos.asLong();
        int immunity = Math.max(20, SpitewoodConfig.SNARE_IMMUNITY_TICKS.get());

        AABB searchBox = new AABB(pos).inflate(3.5);
        List<LivingEntity> nearby = level.getEntitiesOfClass(LivingEntity.class, searchBox);
        for (LivingEntity living : nearby) {
            CompoundTag pdc = living.getPersistentData();
            if (pdc.contains(TAG_SNARED_UNTIL) && pdc.getLong(TAG_SNARE_POS) == packedPos) {
                releaseFromSnare(living, now, immunity);
            }
        }

        if (breaker != null) {
            CompoundTag pdc = breaker.getPersistentData();
            if (pdc.contains(TAG_SNARED_UNTIL)) {
                releaseFromSnare(breaker, now, immunity);
            } else {
                long existing = pdc.getLong(TAG_IMMUNE_UNTIL);
                pdc.putLong(TAG_IMMUNE_UNTIL, Math.max(existing, now + immunity));
            }
        }
    }

    public static void releaseFromSnare(LivingEntity living, long now, int immunityTicks) {
        releaseFromSnare(living, now, immunityTicks, false);
    }

    private static void releaseFromSnare(LivingEntity living, long now, int immunityTicks, boolean naturalExpiry) {
        untrackSnared(living.level().dimension(), living.getUUID());
        CompoundTag pdc = living.getPersistentData();
        boolean wasSnared = pdc.contains(TAG_SNARED_UNTIL);

        pdc.remove(TAG_SNARED_UNTIL);
        pdc.remove(TAG_SNARE_POS);
        pdc.remove(TAG_SNARE_DIM);

        removeJumpBlock(living);

        if (wasSnared) {
            living.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            if (naturalExpiry) {
                living.level().playSound(null, living.blockPosition(), SoundEvents.VINE_BREAK,
                        SoundSource.BLOCKS, 0.55F, 1.15F);
            }
        }

        if (immunityTicks > 0) {
            long existing = pdc.getLong(TAG_IMMUNE_UNTIL);
            pdc.putLong(TAG_IMMUNE_UNTIL, Math.max(existing, now + immunityTicks));
        }
    }

    private static boolean hasJumpBlock(LivingEntity living) {
        AttributeInstance jumpAttr = living.getAttribute(Attributes.JUMP_STRENGTH);
        return jumpAttr != null && jumpAttr.hasModifier(JUMP_ROOT_MODIFIER_ID);
    }

    private static void applyJumpBlock(LivingEntity living) {
        AttributeInstance jumpAttr = living.getAttribute(Attributes.JUMP_STRENGTH);
        if (jumpAttr != null && !jumpAttr.hasModifier(JUMP_ROOT_MODIFIER_ID)) {
            jumpAttr.addTransientModifier(JUMP_ROOT_MODIFIER);
        }
    }

    private static void removeJumpBlock(LivingEntity living) {
        AttributeInstance jumpAttr = living.getAttribute(Attributes.JUMP_STRENGTH);
        if (jumpAttr != null && jumpAttr.hasModifier(JUMP_ROOT_MODIFIER_ID)) {
            jumpAttr.removeModifier(JUMP_ROOT_MODIFIER_ID);
        }
    }
}
