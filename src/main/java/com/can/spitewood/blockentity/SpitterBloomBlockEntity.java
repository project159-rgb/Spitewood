package com.can.spitewood.blockentity;

import com.can.spitewood.block.TrapSentinelHelper;
import com.can.spitewood.config.SpitewoodConfig;
import com.can.spitewood.entity.CinderBeetleEntity;
import com.can.spitewood.entity.SporeProjectile;
import com.can.spitewood.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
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
 * BlockEntity for {@link com.can.spitewood.block.SpitterBloomBlock}.
 * <p>
 * Detects any {@link LivingEntity} within {@link SpitewoodConfig#SPITTER_RANGE} (default 10.0),
 * aims its flower head ({@code headYaw}/{@code headPitch}), inflates over 14 ticks
 * ({@code inflation: 0 -> 1} with swelling tell sound), spits a shield-blockable
 * {@link SporeProjectile}, and enters a 55-tick cooldown. ZERO owner immunity.
 */
public class SpitterBloomBlockEntity extends BlockEntity {
    private static final int STATE_IDLE = 0;
    private static final int STATE_INFLATING = 1;
    private static final int STATE_DEFLATING = 2;

    private static final int INFLATE_TICKS = 14;
    private static final int DEFLATE_TICKS = 4;
    private static final int COOLDOWN_TICKS = 55;

    private int state = STATE_IDLE;
    private int stateTicks = 0;
    private int cooldown = 0;
    private int scanTicker;
    private int syncTicker = 0;

    @Nullable
    private UUID targetUuid;

    // Synced targets
    private float targetHeadYaw = 0.0F;
    private float targetHeadPitch = 0.0F;
    private float targetInflation = 0.0F;

    // Client-interpolated visual state read by SpitterBloomRenderer
    private float headYaw = 0.0F;
    private float prevHeadYaw = 0.0F;
    private float headPitch = 0.0F;
    private float prevHeadPitch = 0.0F;
    private float inflation = 0.0F;
    private float prevInflation = 0.0F;

    public SpitterBloomBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SPITTER_BLOOM.get(), pos, state);
        this.scanTicker = Math.abs(pos.hashCode()) & 3;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState blockState, SpitterBloomBlockEntity be) {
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
            if ((be.scanTicker % 4) != 0) {
                return;
            }

            double range = SpitewoodConfig.SPITTER_RANGE.get();
            LivingEntity target = be.findNearestVisibleTarget(serverLevel, blockState, range);
            if (target != null) {
                be.targetUuid = target.getUUID();
                be.state = STATE_INFLATING;
                be.stateTicks = 0;
                be.targetInflation = 0.1F;
                be.updateAimAt(target);

                serverLevel.playSound(null, pos, SoundEvents.PUFFER_FISH_BLOW_UP,
                        SoundSource.BLOCKS, 0.85F, 0.85F);
                be.sync();
            }
            return;
        }

        if (be.state == STATE_DEFLATING) {
            be.stateTicks++;
            be.targetInflation = 0.0F;
            if (be.stateTicks >= DEFLATE_TICKS) {
                be.state = STATE_IDLE;
                be.stateTicks = 0;
                be.sync();
            }
            return;
        }

        if (be.state == STATE_INFLATING) {
            if (serverLevel.getDifficulty() == Difficulty.PEACEFUL) {
                be.state = STATE_DEFLATING;
                be.stateTicks = 0;
                be.targetInflation = 0.0F;
                be.targetUuid = null;
                be.sync();
                return;
            }
            LivingEntity target = be.resolveTarget(serverLevel);
            double maxTrackRange = SpitewoodConfig.SPITTER_RANGE.get() + 2.5;
            if (target == null || !isValidTarget(blockState, target) || !be.isWithinRange(target, maxTrackRange)) {
                be.state = STATE_DEFLATING;
                be.stateTicks = 0;
                be.targetInflation = 0.0F;
                be.targetUuid = null;
                be.sync();
                return;
            }

            be.updateAimAt(target);
            be.stateTicks++;
            be.targetInflation = Mth.clamp(be.stateTicks / (float) INFLATE_TICKS, 0.0F, 1.0F);
            be.syncTicker++;

            if (be.stateTicks == 7) {
                serverLevel.playSound(null, pos, SoundEvents.SLIME_SQUISH_SMALL,
                        SoundSource.BLOCKS, 0.75F, 1.25F);
                serverLevel.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR,
                        pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5,
                        5, 0.2, 0.15, 0.2, 0.02);
            }

            if (be.stateTicks >= INFLATE_TICKS) {
                be.spitSpore(serverLevel, target);
                be.state = STATE_DEFLATING;
                be.stateTicks = 0;
                be.targetInflation = 0.0F;
                be.cooldown = COOLDOWN_TICKS;
                be.targetUuid = null;
                be.sync();
            } else if ((be.syncTicker & 1) == 0) {
                be.sync();
            }
        }
    }

    public static void clientTick(Level level, BlockPos pos, BlockState blockState, SpitterBloomBlockEntity be) {
        be.prevHeadYaw = be.headYaw;
        be.prevHeadPitch = be.headPitch;
        be.prevInflation = be.inflation;

        be.headYaw = Mth.rotLerp(0.32F, be.headYaw, be.targetHeadYaw);
        be.headPitch = Mth.lerp(0.32F, be.headPitch, be.targetHeadPitch);

        float inflationRate = be.state == STATE_INFLATING ? 0.35F : 0.45F;
        be.inflation = Mth.lerp(inflationRate, be.inflation, be.targetInflation);
        if (Math.abs(be.inflation - be.targetInflation) < 0.005F) {
            be.inflation = be.targetInflation;
        }
    }

    private void spitSpore(ServerLevel level, LivingEntity target) {
        Vec3 mouthPos = this.getHeadPos();
        Vec3 targetPos = new Vec3(target.getX(), target.getY(0.55), target.getZ());
        Vec3 diff = targetPos.subtract(mouthPos);
        double horiz = Math.sqrt(diff.x * diff.x + diff.z * diff.z);

        // Gentle upward arc compensation for SporeProjectile gravity
        Vec3 shootDir = new Vec3(diff.x, diff.y + horiz * 0.05, diff.z);
        if (shootDir.lengthSqr() < 1.0E-6) {
            shootDir = new Vec3(0.0, 0.1, 1.0);
        }

        Vec3 norm = shootDir.normalize();
        Vec3 spawnPos = mouthPos.add(norm.scale(0.35));

        SporeProjectile spore = new SporeProjectile(level, spawnPos.x, spawnPos.y, spawnPos.z);
        spore.setSentinelFriendly(TrapSentinelHelper.isSentinelAligned(this.getBlockState()));
        spore.shoot(norm.x, norm.y, norm.z, 1.15F, 1.4F);
        level.addFreshEntity(spore);

        level.playSound(null, this.worldPosition, SoundEvents.LLAMA_SPIT,
                SoundSource.BLOCKS, 1.0F, 0.9F);
        level.playSound(null, this.worldPosition, SoundEvents.PUFFER_FISH_BLOW_OUT,
                SoundSource.BLOCKS, 0.75F, 1.15F);
        level.sendParticles(ParticleTypes.SNEEZE, spawnPos.x, spawnPos.y, spawnPos.z, 6, 0.12, 0.12, 0.12, 0.04);
    }

    @Nullable
    private LivingEntity findNearestVisibleTarget(ServerLevel level, BlockState blockState, double range) {
        Vec3 head = this.getHeadPos();
        double rangeSq = range * range;
        AABB box = new AABB(head.x - range, head.y - range, head.z - range,
                head.x + range, head.y + range, head.z + range);
        List<LivingEntity> candidates = level.getEntitiesOfClass(
                LivingEntity.class,
                box,
                e -> isValidTarget(blockState, e)
                        && e.distanceToSqr(head.x, head.y, head.z) <= rangeSq
                        && hasLineOfSight(level, head, e)
        );
        LivingEntity best = null;
        boolean bestIsBait = false;
        double bestDistSq = Double.MAX_VALUE;
        for (LivingEntity candidate : candidates) {
            boolean isBait = TrapSentinelHelper.isBaitTarget(candidate);
            double distSq = candidate.distanceToSqr(head.x, head.y, head.z);
            if (best == null || (isBait && !bestIsBait) || (isBait == bestIsBait && distSq < bestDistSq)) {
                best = candidate;
                bestIsBait = isBait;
                bestDistSq = distSq;
            }
        }
        return best;
    }

    private boolean hasLineOfSight(ServerLevel level, Vec3 from, LivingEntity target) {
        Vec3 to = new Vec3(target.getX(), target.getEyeY() - 0.1, target.getZ());
        if (from.distanceToSqr(to) <= 0.64) {
            return true;
        }
        HitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, target));
        if (hit.getType() == HitResult.Type.MISS) {
            return true;
        }
        // Defense-in-depth: ignore self-hit on our own block position if a collider is ever present
        if (hit instanceof BlockHitResult bhr && bhr.getBlockPos().equals(this.worldPosition)) {
            Vec3 stepDir = to.subtract(from).normalize();
            Vec3 clearedStart = from.add(stepDir.scale(0.55));
            if (clearedStart.distanceToSqr(to) <= 0.25) {
                return true;
            }
            HitResult retry = level.clip(new ClipContext(clearedStart, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, target));
            return retry.getType() == HitResult.Type.MISS;
        }
        return false;
    }

    private Vec3 getHeadPos() {
        return new Vec3(this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 0.85, this.worldPosition.getZ() + 0.5);
    }

    private void updateAimAt(LivingEntity target) {
        Vec3 head = this.getHeadPos();
        double dx = target.getX() - head.x;
        double dy = target.getY(0.55) - head.y;
        double dz = target.getZ() - head.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);

        this.targetHeadYaw = (float) (Mth.atan2(-dx, dz) * Mth.RAD_TO_DEG);
        this.targetHeadPitch = (float) (Mth.atan2(-dy, horiz) * Mth.RAD_TO_DEG);
    }

    private boolean isWithinRange(LivingEntity target, double range) {
        Vec3 head = this.getHeadPos();
        return target.distanceToSqr(head.x, head.y, head.z) <= range * range;
    }

    @Nullable
    private LivingEntity resolveTarget(ServerLevel level) {
        if (this.targetUuid == null) {
            return null;
        }
        Entity entity = level.getEntity(this.targetUuid);
        return entity instanceof LivingEntity living ? living : null;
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

    public float getHeadYaw() {
        return this.headYaw;
    }

    public float getPrevHeadYaw() {
        return this.prevHeadYaw;
    }

    public float getHeadPitch() {
        return this.headPitch;
    }

    public float getPrevHeadPitch() {
        return this.prevHeadPitch;
    }

    public float getInflation() {
        return this.inflation;
    }

    public float getPrevInflation() {
        return this.prevInflation;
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
        tag.putFloat("HeadYaw", this.targetHeadYaw);
        tag.putFloat("HeadPitch", this.targetHeadPitch);
        tag.putFloat("Inflation", this.targetInflation);
        if (this.targetUuid != null) {
            tag.putUUID("Target", this.targetUuid);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.state = tag.getInt("State");
        this.stateTicks = tag.getInt("StateTicks");
        this.cooldown = tag.getInt("Cooldown");
        this.targetHeadYaw = tag.getFloat("HeadYaw");
        this.targetHeadPitch = tag.getFloat("HeadPitch");
        this.targetInflation = tag.getFloat("Inflation");
        this.targetUuid = tag.hasUUID("Target") ? tag.getUUID("Target") : null;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("State", this.state);
        tag.putFloat("HeadYaw", this.targetHeadYaw);
        tag.putFloat("HeadPitch", this.targetHeadPitch);
        tag.putFloat("Inflation", this.targetInflation);
        return tag;
    }

    @Override
    @Nullable
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
