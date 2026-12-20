package com.can.spitewood.blockentity;

import com.can.spitewood.block.TrapSentinelHelper;
import com.can.spitewood.config.SpitewoodConfig;
import com.can.spitewood.entity.CinderBeetleEntity;
import com.can.spitewood.registry.ModBlockEntities;
import com.can.spitewood.registry.ModDamageTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.List;

/**
 * BlockEntity for {@link com.can.spitewood.block.SlapBushBlock}.
 * <p>
 * Winds up for 5 ticks when any {@link LivingEntity} comes within {@link SpitewoodConfig#SLAP_RANGE}
 * (default 2.6 blocks), then whips forward dealing {@link SpitewoodConfig#SLAP_DAMAGE} (2.0F) and
 * heavy horizontal knockback ({@link SpitewoodConfig#SLAP_KNOCKBACK} = 1.65, lift = 0.38) with a
 * 45-tick cooldown. ZERO owner immunity.
 */
public class SlapBushBlockEntity extends BlockEntity {
    private static final int STATE_IDLE = 0;
    private static final int STATE_WINDUP = 1;
    private static final int STATE_SLAPPING = 2;
    private static final int STATE_RECOVERING = 3;

    private static final int WINDUP_TICKS = 5;
    private static final int SLAP_TICKS = 5;
    private static final int RECOVER_TICKS = 8;
    private static final int COOLDOWN_TICKS = 45;
    private static final double SLAP_VERTICAL_LIFT = 0.38;

    private int state = STATE_IDLE;
    private int stateTicks = 0;
    private int cooldown = 0;
    private int scanTicker;
    private float facingYaw = 0.0F;

    // Client-interpolated visual state read by SlapBushRenderer
    private float whipAngle = 0.0F;
    private float prevWhipAngle = 0.0F;
    private int lastSyncedState = STATE_IDLE;
    private int clientPhaseTicks = 0;

    public SlapBushBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SLAP_BUSH.get(), pos, state);
        this.scanTicker = Math.abs(pos.hashCode()) & 1;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState blockState, SlapBushBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        if (be.state == STATE_IDLE) {
            if (serverLevel.getDifficulty() == Difficulty.PEACEFUL) {
                return;
            }
            if (be.cooldown > 0) {
                be.cooldown--;
                return;
            }
            be.scanTicker++;
            if ((be.scanTicker & 1) != 0) {
                return;
            }

            double range = SpitewoodConfig.SLAP_RANGE.get();
            LivingEntity nearest = be.findNearestTarget(serverLevel, range);
            if (nearest != null) {
                be.updateFacingToward(nearest);
                be.state = STATE_WINDUP;
                be.stateTicks = 0;

                // Crisp windup tell sound & rustle
                serverLevel.playSound(null, pos, SoundEvents.AZALEA_LEAVES_HIT,
                        SoundSource.BLOCKS, 1.0F, 1.35F);
                serverLevel.playSound(null, pos, SoundEvents.WOODEN_BUTTON_CLICK_ON,
                        SoundSource.BLOCKS, 0.7F, 1.4F);
                serverLevel.sendParticles(
                        new BlockParticleOption(ParticleTypes.BLOCK, blockState),
                        pos.getX() + 0.5, pos.getY() + 0.45, pos.getZ() + 0.5,
                        4, 0.25, 0.15, 0.25, 0.04
                );
                be.sync();
            }
            return;
        }

        be.stateTicks++;

        if (be.state == STATE_WINDUP) {
            if (serverLevel.getDifficulty() == Difficulty.PEACEFUL) {
                be.state = STATE_IDLE;
                be.stateTicks = 0;
                be.sync();
                return;
            }
            if (be.stateTicks >= WINDUP_TICKS) {
                be.performSlap(serverLevel);
                be.state = STATE_SLAPPING;
                be.stateTicks = 0;
                be.cooldown = COOLDOWN_TICKS;
                be.sync();
            }
            return;
        }

        if (be.state == STATE_SLAPPING) {
            if (be.stateTicks >= SLAP_TICKS) {
                be.state = STATE_RECOVERING;
                be.stateTicks = 0;
                be.sync();
            }
            return;
        }

        if (be.state == STATE_RECOVERING) {
            if (be.stateTicks >= RECOVER_TICKS) {
                be.state = STATE_IDLE;
                be.stateTicks = 0;
                be.sync();
            }
        }
    }

    public static void clientTick(Level level, BlockPos pos, BlockState blockState, SlapBushBlockEntity be) {
        be.prevWhipAngle = be.whipAngle;

        if (be.state != be.lastSyncedState) {
            be.lastSyncedState = be.state;
            be.clientPhaseTicks = 0;
        } else {
            be.clientPhaseTicks++;
        }

        switch (be.state) {
            case STATE_WINDUP -> {
                float progress = Mth.clamp((be.clientPhaseTicks + 1) / (float) WINDUP_TICKS, 0.0F, 1.0F);
                be.whipAngle = Mth.lerp(progress, 0.0F, -55.0F);
            }
            case STATE_SLAPPING -> {
                float progress = Mth.clamp((be.clientPhaseTicks + 1) / 2.0F, 0.0F, 1.0F);
                be.whipAngle = Mth.lerp(progress, -55.0F, 95.0F);
            }
            case STATE_RECOVERING -> {
                float progress = Mth.clamp((be.clientPhaseTicks + 1) / (float) RECOVER_TICKS, 0.0F, 1.0F);
                be.whipAngle = Mth.lerp(progress, 95.0F, 0.0F);
            }
            default -> {
                be.whipAngle = Mth.lerp(0.35F, be.whipAngle, 0.0F);
                if (Math.abs(be.whipAngle) < 0.25F) {
                    be.whipAngle = 0.0F;
                }
            }
        }
    }

    private void performSlap(ServerLevel level) {
        double hitRange = Math.max(SpitewoodConfig.SLAP_RANGE.get() + 0.45, 3.0);
        double kbStrength = SpitewoodConfig.SLAP_KNOCKBACK.get();
        float damage = SpitewoodConfig.SLAP_DAMAGE.get().floatValue();

        double cx = this.worldPosition.getX() + 0.5;
        double cy = this.worldPosition.getY() + 0.5;
        double cz = this.worldPosition.getZ() + 0.5;

        List<LivingEntity> victims = findValidTargets(level, hitRange);
        for (LivingEntity victim : victims) {
            double dx = victim.getX() - cx;
            double dz = victim.getZ() - cz;
            double horiz = Math.sqrt(dx * dx + dz * dz);
            double dirX;
            double dirZ;
            if (horiz > 1.0E-4) {
                dirX = dx / horiz;
                dirZ = dz / horiz;
            } else {
                float yawRad = this.facingYaw * Mth.DEG_TO_RAD;
                dirX = -Mth.sin(yawRad);
                dirZ = Mth.cos(yawRad);
            }

            // Apply damage first, then override velocity with crisp heavy slap knockback (respecting knockback resistance & Unsteady)
            victim.hurt(level.damageSources().source(ModDamageTypes.SLAP_BUSH), damage);
            double kbScale = TrapSentinelHelper.getKnockbackMultiplier(victim);
            if (kbScale > 0.0) {
                victim.setDeltaMovement(dirX * kbStrength * kbScale, SLAP_VERTICAL_LIFT * kbScale, dirZ * kbStrength * kbScale);
                victim.hasImpulse = true;
                victim.hurtMarked = true;
            }
        }

        if (!victims.isEmpty()) {
            level.playSound(null, this.worldPosition, SoundEvents.PLAYER_ATTACK_KNOCKBACK,
                    SoundSource.BLOCKS, 1.05F, 0.95F);
        }
        level.playSound(null, this.worldPosition, SoundEvents.PLAYER_ATTACK_SWEEP,
                SoundSource.BLOCKS, 0.9F, 1.15F);

        float yawRad = this.facingYaw * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yawRad);
        double fz = Mth.cos(yawRad);
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, cx + fx * 0.9, cy + 0.35, cz + fz * 0.9, 1, 0.0, 0.0, 0.0, 0.0);
        if (!victims.isEmpty()) {
            level.sendParticles(ParticleTypes.CRIT, cx + fx * 0.7, cy + 0.3, cz + fz * 0.7, 6, 0.3, 0.2, 0.3, 0.12);
        }
    }

    @Nullable
    private LivingEntity findNearestTarget(ServerLevel level, double range) {
        double cx = this.worldPosition.getX() + 0.5;
        double cy = this.worldPosition.getY() + 0.5;
        double cz = this.worldPosition.getZ() + 0.5;
        List<LivingEntity> candidates = findValidTargets(level, range);
        LivingEntity best = null;
        boolean bestIsBait = false;
        double bestDistSq = Double.MAX_VALUE;
        for (LivingEntity candidate : candidates) {
            boolean isBait = TrapSentinelHelper.isBaitTarget(candidate);
            double distSq = candidate.distanceToSqr(cx, cy, cz);
            if (best == null || (isBait && !bestIsBait) || (isBait == bestIsBait && distSq < bestDistSq)) {
                best = candidate;
                bestIsBait = isBait;
                bestDistSq = distSq;
            }
        }
        return best;
    }

    private List<LivingEntity> findValidTargets(ServerLevel level, double range) {
        double cx = this.worldPosition.getX() + 0.5;
        double cy = this.worldPosition.getY() + 0.5;
        double cz = this.worldPosition.getZ() + 0.5;
        double rangeSq = range * range;
        BlockState state = this.getBlockState();
        AABB box = new AABB(cx - range, cy - 1.5, cz - range, cx + range, cy + 2.2, cz + range);
        return level.getEntitiesOfClass(LivingEntity.class, box,
                e -> isValidTarget(state, e) && e.distanceToSqr(cx, cy, cz) <= rangeSq);
    }

    private void updateFacingToward(LivingEntity target) {
        double dx = target.getX() - (this.worldPosition.getX() + 0.5);
        double dz = target.getZ() - (this.worldPosition.getZ() + 0.5);
        this.facingYaw = (float) (Mth.atan2(-dx, dz) * Mth.RAD_TO_DEG);
    }

    private static boolean isValidTarget(BlockState state, LivingEntity entity) {
        if (!entity.isAlive() || entity.isRemoved() || entity.isSpectator()) {
            return false;
        }
        if (entity instanceof Player player && player.isCreative()) {
            return false;
        }
        boolean isSentinel = TrapSentinelHelper.isSentinelAligned(state);
        if (entity instanceof CinderBeetleEntity && !isSentinel) {
            return false;
        }
        return TrapSentinelHelper.isTrapTargetAllowed(state, entity);
    }

    private void sync() {
        this.setChanged();
        if (this.level != null && !this.level.isClientSide) {
            BlockState blockState = this.getBlockState();
            this.level.sendBlockUpdated(this.worldPosition, blockState, blockState, Block.UPDATE_CLIENTS);
        }
    }

    // -------------------------------------------------------------------------
    // Renderer Synced Getters (Contract with spitewood-art-client)
    // -------------------------------------------------------------------------

    public float getWhipAngle() {
        return this.whipAngle;
    }

    public float getPrevWhipAngle() {
        return this.prevWhipAngle;
    }

    public float getFacingYaw() {
        return this.facingYaw;
    }

    public boolean isWindingOrSlapping() {
        return this.state == STATE_WINDUP || this.state == STATE_SLAPPING;
    }

    // -------------------------------------------------------------------------
    // NBT & Client Sync
    // -------------------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("State", this.state);
        tag.putInt("StateTicks", this.stateTicks);
        tag.putInt("Cooldown", this.cooldown);
        tag.putFloat("FacingYaw", this.facingYaw);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.state = tag.getInt("State");
        this.stateTicks = tag.getInt("StateTicks");
        this.cooldown = tag.getInt("Cooldown");
        this.facingYaw = tag.getFloat("FacingYaw");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("State", this.state);
        tag.putFloat("FacingYaw", this.facingYaw);
        return tag;
    }

    @Override
    @Nullable
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
