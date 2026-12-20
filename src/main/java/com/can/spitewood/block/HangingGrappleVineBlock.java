package com.can.spitewood.block;

import com.can.spitewood.blockentity.HangingGrappleVineBlockEntity;
import com.can.spitewood.config.SpitewoodConfig;
import com.can.spitewood.registry.ModBlockEntities;
import com.can.spitewood.registry.ModBlocks;
import com.can.spitewood.registry.ModDamageTypes;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.Tags;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Canopy-hanging grapple vine trap.
 * <p>
 * Chains hang beneath leaves, logs, sturdy ceilings, or upper grapple vine segments; only the
 * bottom {@link #TIP} segment scans and snags victims walking beneath it. Captured entities are
 * hoisted smoothly toward {@code tipY - 0.8}, suspended for {@link SpitewoodConfig#GRAPPLE_VINE_HOLD_TICKS}
 * (default 45t = 2.25s) with {@code fallDistance = 0}, and dropped safely with 60-tick immunity
 * and a 70-tick vine cooldown. Breaking ANY block in the chain (faster with Shears or an Axe)
 * immediately frees the victim with 60-tick immunity. ZERO owner immunity.
 */
public class HangingGrappleVineBlock extends Block implements EntityBlock {
    public static final MapCodec<HangingGrappleVineBlock> CODEC = simpleCodec(HangingGrappleVineBlock::new);
    public static final BooleanProperty TIP = BooleanProperty.create("tip");
    public static final BooleanProperty HOLDING = BooleanProperty.create("holding");

    public static final String TAG_GRAPPLE_IMMUNE_UNTIL = "spitewood_grapple_immune_until";
    public static final String TAG_GRAPPLE_UNTIL = "spitewood_grapple_until";
    public static final String TAG_GRAPPLE_TIP_POS = "spitewood_grapple_tip_pos";
    public static final String TAG_GRAPPLE_DIM = "spitewood_grapple_dim";

    public static final int GRAPPLE_IMMUNITY_TICKS = 60;
    public static final int VINE_COOLDOWN_TICKS = 70;
    private static final int MAX_CHAIN_SEARCH_DEPTH = 24;
    private static final double MAX_TETHER_DISTANCE_SQ = 5.0 * 5.0;

    private static final Map<ResourceKey<Level>, Set<UUID>> ACTIVE_GRAPPLED = new ConcurrentHashMap<>();

    private static final VoxelShape STEM_SHAPE = Block.box(3.0, 0.0, 3.0, 13.0, 16.0, 13.0);
    private static final VoxelShape TIP_SHAPE = Block.box(2.5, 2.0, 2.5, 13.5, 16.0, 13.5);

    public HangingGrappleVineBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(TIP, true)
                .setValue(HOLDING, false)
                .setValue(TrapSentinelHelper.ALIGNMENT, TrapAlignment.WILD));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TIP, HOLDING, TrapSentinelHelper.ALIGNMENT);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(TIP) ? TIP_SHAPE : STEM_SHAPE;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState below = context.getLevel().getBlockState(context.getClickedPos().below());
        boolean isTip = !below.is(this);
        TrapAlignment alignment = TrapSentinelHelper.isPermanentItem(context.getItemInHand())
                ? TrapAlignment.PERMANENT
                : TrapAlignment.WILD;
        return this.defaultBlockState()
                .setValue(TIP, isTip)
                .setValue(HOLDING, false)
                .setValue(TrapSentinelHelper.ALIGNMENT, alignment);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos abovePos = pos.above();
        BlockState aboveState = level.getBlockState(abovePos);
        return aboveState.is(ModBlocks.HANGING_GRAPPLE_VINE.get())
                || aboveState.is(BlockTags.LEAVES)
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
        if (direction == Direction.DOWN) {
            boolean shouldBeTip = !neighborState.is(ModBlocks.HANGING_GRAPPLE_VINE.get());
            boolean holding = shouldBeTip && state.getValue(HOLDING);
            if (state.getValue(TIP) != shouldBeTip || state.getValue(HOLDING) != holding) {
                return state.setValue(TIP, shouldBeTip).setValue(HOLDING, holding);
            }
        }
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        float progress = super.getDestroyProgress(state, player, level, pos);
        ItemStack held = player.getMainHandItem();
        if (held.is(Items.SHEARS) || held.is(Tags.Items.TOOLS_SHEAR)) {
            progress *= 6.0F;
        }
        return progress;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(TIP) && random.nextInt(9) == 0) {
            double px = pos.getX() + 0.3 + random.nextDouble() * 0.4;
            double py = pos.getY() + 0.12;
            double pz = pos.getZ() + 0.3 + random.nextDouble() * 0.4;
            level.addParticle(ParticleTypes.FALLING_SPORE_BLOSSOM, px, py, pz, 0.0, 0.0, 0.0);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel) {
            releaseEntitiesAt(serverLevel, pos, null);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new HangingGrappleVineBlockEntity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> blockEntityType
    ) {
        if (level.isClientSide
                || blockEntityType != ModBlockEntities.HANGING_GRAPPLE_VINE.get()
                || !state.getValue(TIP)) {
            return null;
        }
        return (BlockEntityTicker<T>) (BlockEntityTicker<HangingGrappleVineBlockEntity>) HangingGrappleVineBlockEntity::serverTick;
    }

    // -------------------------------------------------------------------------
    // Static Grapple Lifecycle Helpers (Invoked by ModEvents & BlockEntity)
    // -------------------------------------------------------------------------

    /**
     * Fast zero-allocation guard for {@link com.can.spitewood.event.ModEvents#onEntityTickPost}.
     */
    public static boolean needsGrappleTick(LivingEntity living) {
        Set<UUID> dimSet = ACTIVE_GRAPPLED.get(living.level().dimension());
        return dimSet != null && dimSet.contains(living.getUUID());
    }

    public static void clearLevelTracking(ResourceKey<Level> dim) {
        ACTIVE_GRAPPLED.remove(dim);
    }

    public static void clearActiveTracking() {
        ACTIVE_GRAPPLED.clear();
    }

    public static void onEntityLeaveOrDimensionChange(LivingEntity living) {
        UUID id = living.getUUID();
        boolean wasTracked = false;
        for (Set<UUID> set : ACTIVE_GRAPPLED.values()) {
            if (set.remove(id)) {
                wasTracked = true;
            }
        }
        if (!wasTracked) {
            return;
        }
        CompoundTag pdc = living.getPersistentData();
        pdc.remove(TAG_GRAPPLE_UNTIL);
        pdc.remove(TAG_GRAPPLE_TIP_POS);
        pdc.remove(TAG_GRAPPLE_DIM);
    }

    public static void trackActiveGrappled(ResourceKey<Level> dim, UUID entityUuid) {
        ACTIVE_GRAPPLED.computeIfAbsent(dim, k -> ConcurrentHashMap.newKeySet()).add(entityUuid);
    }

    public static void untrackActiveGrappled(ResourceKey<Level> dim, UUID entityUuid) {
        Set<UUID> set = ACTIVE_GRAPPLED.get(dim);
        if (set != null) {
            set.remove(entityUuid);
        }
    }

    public static boolean isCurrentlyGrappled(LivingEntity living, long now) {
        Set<UUID> dimSet = ACTIVE_GRAPPLED.get(living.level().dimension());
        if (dimSet == null || !dimSet.contains(living.getUUID())) {
            return false;
        }
        CompoundTag pdc = living.getPersistentData();
        return pdc.contains(TAG_GRAPPLE_UNTIL) && now < pdc.getLong(TAG_GRAPPLE_UNTIL);
    }

    public static boolean isImmuneToGrapple(LivingEntity living, long now) {
        CompoundTag pdc = living.getPersistentData();
        return now < pdc.getLong(TAG_GRAPPLE_IMMUNE_UNTIL);
    }

    /**
     * Captures {@code target} under the tip block at {@code tipPos}.
     */
    public static void startGrapple(ServerLevel level, BlockPos tipPos, LivingEntity target) {
        long now = level.getGameTime();
        int holdTicks = Math.max(15, SpitewoodConfig.GRAPPLE_VINE_HOLD_TICKS.get());

        CompoundTag pdc = target.getPersistentData();
        pdc.putLong(TAG_GRAPPLE_UNTIL, now + holdTicks);
        pdc.putLong(TAG_GRAPPLE_TIP_POS, tipPos.asLong());
        pdc.putString(TAG_GRAPPLE_DIM, level.dimension().location().toString());
        trackActiveGrappled(level.dimension(), target.getUUID());

        target.fallDistance = 0.0F;

        float snagDamage = SpitewoodConfig.GRAPPLE_VINE_DAMAGE.get().floatValue();
        if (snagDamage > 0.0F) {
            target.hurt(level.damageSources().source(ModDamageTypes.GRAPPLE_VINE), snagDamage);
        }

        // Initial upward yank (applied after snag damage so hurt knockback never cancels the lift)
        double targetX = tipPos.getX() + 0.5;
        double targetZ = tipPos.getZ() + 0.5;
        double dx = Mth.clamp((targetX - target.getX()) * 0.35, -0.35, 0.35);
        double dz = Mth.clamp((targetZ - target.getZ()) * 0.35, -0.35, 0.35);
        target.setDeltaMovement(dx, 0.45, dz);
        target.hasImpulse = true;
        target.hurtMarked = true;
    }

    /**
     * Pulls and suspends a grappled {@link LivingEntity} smoothly toward {@code tipY - 0.8},
     * keeping {@code fallDistance = 0} with vine particles until hold expiry or vine break.
     */
    public static void tickGrappledEntity(LivingEntity living) {
        if (living.level().isClientSide || !(living.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        CompoundTag pdc = living.getPersistentData();
        if (!pdc.contains(TAG_GRAPPLE_UNTIL) || !pdc.contains(TAG_GRAPPLE_TIP_POS)) {
            untrackActiveGrappled(serverLevel.dimension(), living.getUUID());
            return;
        }

        long now = serverLevel.getGameTime();
        BlockPos tipPos = BlockPos.of(pdc.getLong(TAG_GRAPPLE_TIP_POS));

        if (pdc.contains(TAG_GRAPPLE_DIM)
                && !serverLevel.dimension().location().toString().equals(pdc.getString(TAG_GRAPPLE_DIM))) {
            releaseFromGrapple(serverLevel, living, tipPos, now, 0, false);
            return;
        }

        if (serverLevel.getDifficulty() == Difficulty.PEACEFUL
                || !living.isAlive()
                || living.isRemoved()
                || living.isSpectator()
                || (living instanceof Player p && (p.isCreative() || p.getAbilities().flying))) {
            releaseFromGrapple(serverLevel, living, tipPos, now, 0, true);
            return;
        }

        long grappleUntil = pdc.getLong(TAG_GRAPPLE_UNTIL);
        if (now >= grappleUntil) {
            releaseFromGrapple(serverLevel, living, tipPos, now, GRAPPLE_IMMUNITY_TICKS, true);
            return;
        }

        if (serverLevel.isLoaded(tipPos)) {
            BlockState tipState = serverLevel.getBlockState(tipPos);
            if (!tipState.is(ModBlocks.HANGING_GRAPPLE_VINE.get())
                    || !tipState.getValue(TIP)
                    || !TrapSentinelHelper.isTrapTargetAllowed(tipState, living)) {
                releaseFromGrapple(serverLevel, living, tipPos, now, GRAPPLE_IMMUNITY_TICKS, true);
                return;
            }
        }

        double targetX = tipPos.getX() + 0.5;
        double targetZ = tipPos.getZ() + 0.5;
        // Pull feet toward tipY - 0.8 (and keep taller mobs' heads clear of the block above the tip)
        double desiredY = Math.min(tipPos.getY() - 0.8, tipPos.getY() + 1.0 - living.getBbHeight());

        double dx = targetX - living.getX();
        double dy = desiredY - living.getY();
        double dz = targetZ - living.getZ();

        // Safety release if teleported far away (e.g., Ender Pearl)
        if (dx * dx + dy * dy + dz * dz > MAX_TETHER_DISTANCE_SQ) {
            releaseFromGrapple(serverLevel, living, tipPos, now, GRAPPLE_IMMUNITY_TICKS, true);
            return;
        }

        double vx = Mth.clamp(dx * 0.35, -0.45, 0.45);
        double vy = Mth.clamp(dy * 0.38 + 0.08, -0.22, 0.48);
        double vz = Mth.clamp(dz * 0.35, -0.45, 0.45);

        living.setDeltaMovement(vx, vy, vz);
        living.fallDistance = 0.0F;
        living.hasImpulse = true;
        living.hurtMarked = true;

        if ((now % 4L) == 0L) {
            BlockParticleOption vineParticles = new BlockParticleOption(
                    ParticleTypes.BLOCK,
                    ModBlocks.HANGING_GRAPPLE_VINE.get().defaultBlockState()
            );
            serverLevel.sendParticles(
                    vineParticles,
                    living.getX(), living.getY() + living.getBbHeight() * 0.6, living.getZ(),
                    3, 0.25, 0.2, 0.25, 0.02
            );
            serverLevel.sendParticles(
                    vineParticles,
                    targetX, tipPos.getY() + 0.2, targetZ,
                    2, 0.15, 0.15, 0.15, 0.01
            );
        }
    }

    /**
     * Immediately frees any entity grappled by the vine chain containing {@code pos}
     * (whether {@code pos} is the tip or any upper stem segment), resets the tip to
     * {@code HOLDING = false} with a 70-tick cooldown, and grants 60-tick immunity.
     */
    public static void releaseEntitiesAt(ServerLevel level, BlockPos pos, @Nullable LivingEntity breaker) {
        long now = level.getGameTime();

        // Reset any tip block entities in the vertical chain column
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dy = 2; dy >= -MAX_CHAIN_SEARCH_DEPTH; dy--) {
            cursor.set(pos.getX(), pos.getY() + dy, pos.getZ());
            if (!level.isLoaded(cursor)) {
                continue;
            }
            BlockState state = level.getBlockState(cursor);
            if (state.is(ModBlocks.HANGING_GRAPPLE_VINE.get())) {
                if (state.getValue(HOLDING)) {
                    level.setBlock(cursor, state.setValue(HOLDING, false), Block.UPDATE_ALL);
                }
                BlockEntity be = level.getBlockEntity(cursor);
                if (be instanceof HangingGrappleVineBlockEntity vineBe) {
                    vineBe.onHoldEnded(level, false);
                }
            }
        }

        // Release every entity tethered to a tip in this chain column
        AABB searchBox = new AABB(
                pos.getX() - 3.0, pos.getY() - (MAX_CHAIN_SEARCH_DEPTH + 4.0), pos.getZ() - 3.0,
                pos.getX() + 4.0, pos.getY() + 4.0, pos.getZ() + 4.0
        );
        List<LivingEntity> nearby = level.getEntitiesOfClass(LivingEntity.class, searchBox);
        for (LivingEntity living : nearby) {
            CompoundTag pdc = living.getPersistentData();
            if (!pdc.contains(TAG_GRAPPLE_UNTIL) || !pdc.contains(TAG_GRAPPLE_TIP_POS)) {
                continue;
            }
            BlockPos tipPos = BlockPos.of(pdc.getLong(TAG_GRAPPLE_TIP_POS));
            if (tipPos.getX() == pos.getX()
                    && tipPos.getZ() == pos.getZ()
                    && tipPos.getY() <= pos.getY() + 2
                    && tipPos.getY() >= pos.getY() - MAX_CHAIN_SEARCH_DEPTH) {
                releaseFromGrapple(level, living, tipPos, now, GRAPPLE_IMMUNITY_TICKS, false);
            }
        }

        // Also free and grant immunity to the breaker/shearer
        if (breaker != null) {
            CompoundTag pdc = breaker.getPersistentData();
            if (pdc.contains(TAG_GRAPPLE_UNTIL)) {
                BlockPos tipPos = pdc.contains(TAG_GRAPPLE_TIP_POS)
                        ? BlockPos.of(pdc.getLong(TAG_GRAPPLE_TIP_POS))
                        : pos;
                releaseFromGrapple(level, breaker, tipPos, now, GRAPPLE_IMMUNITY_TICKS, true);
            } else {
                long existing = pdc.getLong(TAG_GRAPPLE_IMMUNE_UNTIL);
                pdc.putLong(TAG_GRAPPLE_IMMUNE_UNTIL, Math.max(existing, now + GRAPPLE_IMMUNITY_TICKS));
            }
        }
    }

    public static void releaseFromGrapple(
            ServerLevel level,
            LivingEntity living,
            BlockPos tipPos,
            long now,
            int immunityTicks,
            boolean notifyTip
    ) {
        untrackActiveGrappled(level.dimension(), living.getUUID());

        CompoundTag pdc = living.getPersistentData();
        boolean wasGrappled = pdc.contains(TAG_GRAPPLE_UNTIL);
        pdc.remove(TAG_GRAPPLE_UNTIL);
        pdc.remove(TAG_GRAPPLE_TIP_POS);
        pdc.remove(TAG_GRAPPLE_DIM);

        if (immunityTicks > 0) {
            long existing = pdc.getLong(TAG_GRAPPLE_IMMUNE_UNTIL);
            pdc.putLong(TAG_GRAPPLE_IMMUNE_UNTIL, Math.max(existing, now + immunityTicks));
        }

        if (wasGrappled) {
            // Safe drop from 3-4 blocks up without harsh fall damage
            living.fallDistance = -2.0F;
            Vec3 vel = living.getDeltaMovement();
            living.setDeltaMovement(vel.x * 0.3, Math.min(vel.y, -0.04), vel.z * 0.3);
            living.hurtMarked = true;

            level.playSound(null, living.blockPosition(), SoundEvents.VINE_BREAK, SoundSource.BLOCKS, 0.7F, 1.1F);
        }

        if (notifyTip && level.isLoaded(tipPos)) {
            BlockEntity be = level.getBlockEntity(tipPos);
            if (be instanceof HangingGrappleVineBlockEntity vineBe) {
                vineBe.onHoldEnded(level, true);
            } else {
                BlockState tipState = level.getBlockState(tipPos);
                if (tipState.is(ModBlocks.HANGING_GRAPPLE_VINE.get()) && tipState.getValue(HOLDING)) {
                    level.setBlock(tipPos, tipState.setValue(HOLDING, false), Block.UPDATE_ALL);
                }
            }
        }
    }
}
