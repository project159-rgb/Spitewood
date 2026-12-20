package com.can.spitewood.blockentity;

import com.can.spitewood.block.HangingGrappleVineBlock;
import com.can.spitewood.block.TrapSentinelHelper;
import com.can.spitewood.entity.CinderBeetleEntity;
import com.can.spitewood.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * Server-only BlockEntity for {@link HangingGrappleVineBlock}.
 * <p>
 * Only actively scans on the bottom {@link HangingGrappleVineBlock#TIP} segment via a staggered
 * 3-tick cadence; upper stem segments exit immediately. Scans directly below the tip
 * (horizontal {@code <= 1.15}, vertical down to {@code tipY - 3.6}) with clear line-of-sight,
 * excluding Creative/Spectator players, {@link CinderBeetleEntity}, and grapple-immune or
 * already-grappled entities.
 */
public class HangingGrappleVineBlockEntity extends BlockEntity {
    private static final double HORIZONTAL_RADIUS = 1.15;
    private static final double VERTICAL_REACH_DOWN = 3.6;

    private int cooldown = 0;
    private int scanTicker;
    @Nullable
    private UUID heldEntityUuid;

    public HangingGrappleVineBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.HANGING_GRAPPLE_VINE.get(), pos, state);
        this.scanTicker = Math.abs(pos.hashCode()) % 3;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void setBlockState(BlockState blockState) {
        super.setBlockState(blockState);
        if (!blockState.getValue(HangingGrappleVineBlock.TIP)) {
            if (this.heldEntityUuid != null && this.level instanceof ServerLevel serverLevel) {
                HangingGrappleVineBlock.untrackActiveGrappled(serverLevel.dimension(), this.heldEntityUuid);
            }
            this.heldEntityUuid = null;
            this.cooldown = 0;
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState blockState, HangingGrappleVineBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        // Only the bottom TIP segment scans or holds victims
        if (!blockState.getValue(HangingGrappleVineBlock.TIP)) {
            if (blockState.getValue(HangingGrappleVineBlock.HOLDING)) {
                serverLevel.setBlock(pos, blockState.setValue(HangingGrappleVineBlock.HOLDING, false), Block.UPDATE_ALL);
            }
            if (be.heldEntityUuid != null) {
                HangingGrappleVineBlock.untrackActiveGrappled(serverLevel.dimension(), be.heldEntityUuid);
                be.heldEntityUuid = null;
            }
            be.cooldown = 0;
            return;
        }

        long now = serverLevel.getGameTime();

        // Maintain active hold state until released or expired
        if (be.heldEntityUuid != null) {
            Entity held = serverLevel.getEntity(be.heldEntityUuid);
            if (serverLevel.getDifficulty() == Difficulty.PEACEFUL) {
                if (held instanceof LivingEntity living) {
                    HangingGrappleVineBlock.releaseFromGrapple(serverLevel, living, pos, now, 0, true);
                } else {
                    be.onHoldEnded(serverLevel, true);
                }
                return;
            }

            boolean stillHeld = false;
            if (held instanceof LivingEntity living
                    && living.isAlive()
                    && !living.isRemoved()
                    && !living.isSpectator()
                    && !(living instanceof Player p && (p.isCreative() || p.getAbilities().flying))) {
                CompoundTag pdc = living.getPersistentData();
                boolean dimMatches = !pdc.contains(HangingGrappleVineBlock.TAG_GRAPPLE_DIM)
                        || serverLevel.dimension().location().toString()
                                .equals(pdc.getString(HangingGrappleVineBlock.TAG_GRAPPLE_DIM));
                if (dimMatches
                        && pdc.contains(HangingGrappleVineBlock.TAG_GRAPPLE_UNTIL)
                        && now < pdc.getLong(HangingGrappleVineBlock.TAG_GRAPPLE_UNTIL)
                        && pdc.getLong(HangingGrappleVineBlock.TAG_GRAPPLE_TIP_POS) == pos.asLong()) {
                    stillHeld = true;
                    HangingGrappleVineBlock.trackActiveGrappled(serverLevel.dimension(), living.getUUID());
                }
            }

            if (!stillHeld) {
                be.onHoldEnded(serverLevel, true);
            } else if (!blockState.getValue(HangingGrappleVineBlock.HOLDING)) {
                serverLevel.setBlock(pos, blockState.setValue(HangingGrappleVineBlock.HOLDING, true), Block.UPDATE_ALL);
            }
            return;
        }

        if (blockState.getValue(HangingGrappleVineBlock.HOLDING)) {
            serverLevel.setBlock(pos, blockState.setValue(HangingGrappleVineBlock.HOLDING, false), Block.UPDATE_ALL);
        }

        if (be.cooldown > 0) {
            be.cooldown--;
            return;
        }

        if (serverLevel.getDifficulty() == Difficulty.PEACEFUL) {
            return;
        }

        // Staggered 3-tick scan directly below tip
        be.scanTicker++;
        if ((be.scanTicker % 3) != 0) {
            return;
        }

        LivingEntity victim = be.findTargetBelow(serverLevel, pos, blockState, now);
        if (victim != null) {
            be.captureVictim(serverLevel, pos, blockState, victim);
        }
    }

    private void captureVictim(ServerLevel level, BlockPos pos, BlockState blockState, LivingEntity victim) {
        this.heldEntityUuid = victim.getUUID();
        this.setChanged();

        BlockState holdingState = blockState.setValue(HangingGrappleVineBlock.HOLDING, true);
        if (!blockState.getValue(HangingGrappleVineBlock.HOLDING)) {
            level.setBlock(pos, holdingState, Block.UPDATE_ALL);
        }

        HangingGrappleVineBlock.startGrapple(level, pos, victim);

        level.playSound(null, pos, SoundEvents.VINE_PLACE, SoundSource.BLOCKS, 1.0F, 0.85F);
        level.playSound(null, pos, SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.BLOCKS, 0.9F, 0.8F);
        level.playSound(null, pos, SoundEvents.LEASH_KNOT_PLACE, SoundSource.BLOCKS, 0.85F, 0.9F);

        BlockParticleOption vineParticle = new BlockParticleOption(ParticleTypes.BLOCK, holdingState);
        level.sendParticles(vineParticle, pos.getX() + 0.5, pos.getY() + 0.25, pos.getZ() + 0.5,
                8, 0.22, 0.2, 0.22, 0.05);
        level.sendParticles(vineParticle, victim.getX(), victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(),
                8, 0.3, 0.25, 0.3, 0.05);
    }

    /**
     * Called when a held victim is released (naturally, via Shears, or via chain break).
     */
    public void onHoldEnded(ServerLevel level, boolean updateBlockState) {
        if (this.heldEntityUuid != null) {
            HangingGrappleVineBlock.untrackActiveGrappled(level.dimension(), this.heldEntityUuid);
            this.heldEntityUuid = null;
        }
        this.cooldown = Math.max(this.cooldown, HangingGrappleVineBlock.VINE_COOLDOWN_TICKS);
        this.setChanged();

        if (updateBlockState) {
            BlockState state = this.getBlockState();
            if (state.hasProperty(HangingGrappleVineBlock.HOLDING) && state.getValue(HangingGrappleVineBlock.HOLDING)) {
                level.setBlock(this.worldPosition, state.setValue(HangingGrappleVineBlock.HOLDING, false), Block.UPDATE_ALL);
            }
        }
    }

    @Nullable
    private LivingEntity findTargetBelow(ServerLevel level, BlockPos tipPos, BlockState blockState, long now) {
        double tipX = tipPos.getX() + 0.5;
        double tipY = tipPos.getY();
        double tipZ = tipPos.getZ() + 0.5;
        double horizSq = HORIZONTAL_RADIUS * HORIZONTAL_RADIUS;
        double minY = tipY - VERTICAL_REACH_DOWN;

        AABB scanBox = new AABB(
                tipX - HORIZONTAL_RADIUS, minY, tipZ - HORIZONTAL_RADIUS,
                tipX + HORIZONTAL_RADIUS, tipY + 0.5, tipZ + HORIZONTAL_RADIUS
        );

        Vec3 rayOrigin = new Vec3(tipX, tipY + 0.15, tipZ);

        List<LivingEntity> candidates = level.getEntitiesOfClass(
                LivingEntity.class,
                scanBox,
                e -> isDirectlyBelow(e, tipX, tipY, tipZ, minY, horizSq)
                        && isValidTarget(blockState, e, now)
                        && hasLineOfSight(level, tipPos, rayOrigin, e)
        );

        LivingEntity best = null;
        boolean bestIsBait = false;
        double bestDistSq = Double.MAX_VALUE;
        for (LivingEntity candidate : candidates) {
            boolean isBait = TrapSentinelHelper.isBaitTarget(candidate);
            double distSq = candidate.distanceToSqr(tipX, tipY, tipZ);
            if (best == null || (isBait && !bestIsBait) || (isBait == bestIsBait && distSq < bestDistSq)) {
                best = candidate;
                bestIsBait = isBait;
                bestDistSq = distSq;
            }
        }
        return best;
    }

    private static boolean isDirectlyBelow(
            LivingEntity entity, double tipX, double tipY, double tipZ, double minY, double horizSq
    ) {
        double dx = entity.getX() - tipX;
        double dz = entity.getZ() - tipZ;
        if (dx * dx + dz * dz > horizSq) {
            return false;
        }
        return entity.getY() <= tipY + 0.4 && entity.getEyeY() >= minY;
    }

    private static boolean hasLineOfSight(ServerLevel level, BlockPos tipPos, Vec3 from, LivingEntity target) {
        Vec3 to = new Vec3(target.getX(), target.getEyeY(), target.getZ());
        if (from.distanceToSqr(to) <= 0.36) {
            return true;
        }
        HitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, target));
        if (hit.getType() == HitResult.Type.MISS) {
            return true;
        }
        if (hit instanceof BlockHitResult bhr && bhr.getBlockPos().equals(tipPos)) {
            Vec3 stepDir = to.subtract(from).normalize();
            Vec3 cleared = from.add(stepDir.scale(0.45));
            if (cleared.distanceToSqr(to) <= 0.25) {
                return true;
            }
            HitResult retry = level.clip(new ClipContext(cleared, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, target));
            return retry.getType() == HitResult.Type.MISS;
        }
        return false;
    }

    private static boolean isValidTarget(BlockState state, LivingEntity entity, long now) {
        if (!entity.isAlive() || entity.isRemoved() || entity.isSpectator()) {
            return false;
        }
        if (entity instanceof Player player && (player.isCreative() || player.getAbilities().flying)) {
            return false;
        }
        boolean isSentinel = TrapSentinelHelper.isSentinelAligned(state);
        if (entity instanceof CinderBeetleEntity && !isSentinel) {
            return false;
        }
        if (!TrapSentinelHelper.isTrapTargetAllowed(state, entity)) {
            return false;
        }
        if (HangingGrappleVineBlock.isImmuneToGrapple(entity, now)) {
            return false;
        }
        return !HangingGrappleVineBlock.isCurrentlyGrappled(entity, now);
    }

    // Forwarding static helpers for callers referencing HangingGrappleVineBlockEntity directly
    public static boolean needsGrappleTick(LivingEntity living) {
        return HangingGrappleVineBlock.needsGrappleTick(living);
    }

    public static void tickGrappledEntity(LivingEntity living) {
        HangingGrappleVineBlock.tickGrappledEntity(living);
    }

    public static void releaseEntitiesAt(ServerLevel level, BlockPos pos, @Nullable LivingEntity breaker) {
        HangingGrappleVineBlock.releaseEntitiesAt(level, pos, breaker);
    }

    public static void clearLevelTracking(ResourceKey<Level> dim) {
        HangingGrappleVineBlock.clearLevelTracking(dim);
    }

    public static void clearActiveTracking() {
        HangingGrappleVineBlock.clearActiveTracking();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Cooldown", this.cooldown);
        if (this.heldEntityUuid != null) {
            tag.putUUID("HeldEntity", this.heldEntityUuid);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.cooldown = Math.max(0, tag.getInt("Cooldown"));
        if (tag.hasUUID("HeldEntity")) {
            this.heldEntityUuid = tag.getUUID("HeldEntity");
        } else {
            this.heldEntityUuid = null;
        }
    }
}
