package com.can.spitewood.blockentity;

import com.can.spitewood.block.AmbushTreeCoreBlock;
import com.can.spitewood.block.TrapSentinelHelper;
import com.can.spitewood.config.SpitewoodConfig;
import com.can.spitewood.entity.SplinterProjectile;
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
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * BlockEntity for {@link AmbushTreeCoreBlock}.
 * <p>
 * Rules enforced:
 * <ul>
 *   <li>ZERO owner immunity — attacks every living target identically whether wild or player-planted.</li>
 *   <li>NEVER shoots passersby idly — only activates via trunk strike or Bait Berry global alarm.</li>
 *   <li>Shield blocking a splinter forces a 50-tick (configurable) reload window.</li>
 *   <li>Shears right-click permanently disarms the core.</li>
 * </ul>
 */
public class AmbushTreeBlockEntity extends BlockEntity {
    private static final int STATE_IDLE = 0;
    private static final int STATE_CHARGING = 1;
    private static final int STATE_FIRING = 2;
    private static final int STATE_RELOADING = 3;

    private static final int NORMAL_CHARGE_TICKS = 12;
    private static final int SOUND_CHARGE_TICKS = 14;
    private static final int ALARM_CHARGE_TICKS = 10;
    private static final int NORMAL_FIRE_INTERVAL = 14;
    private static final int ALARM_FIRE_INTERVAL = 12;
    private static final int NORMAL_SHOTS_PER_TRIGGER = 2;
    private static final int SOUND_SHOTS_PER_TRIGGER = 1;
    private static final int NORMAL_RELOAD_TICKS = 28;
    private static final int SOUND_RELOAD_TICKS = 45;

    private int state = STATE_IDLE;
    private int stateTicks = 0;
    private int fireCooldown = 0;
    private int shotsRemaining = 0;
    private int pendingReloadTicks = NORMAL_RELOAD_TICKS;
    private int alarmTicksRemaining = 0;
    private int syncTicker = 0;

    private boolean disarmed = false;
    private boolean alarmActive = false;

    @Nullable
    private UUID targetUuid;

    // Synced animation targets (server writes, client interpolates toward these)
    private float targetBarrelExtension = 0.0F;
    private float targetAimYaw = 0.0F;
    private float targetAimPitch = 0.0F;

    // Client-interpolated visual state read by AmbushTreeRenderer
    private float barrelExtension = 0.0F;
    private float prevBarrelExtension = 0.0F;
    private float aimYaw = 0.0F;
    private float prevAimYaw = 0.0F;
    private float aimPitch = 0.0F;
    private float prevAimPitch = 0.0F;
    private int clientParticleTick = 0;

    public AmbushTreeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.AMBUSH_TREE.get(), pos, state);
        if (state.hasProperty(AmbushTreeCoreBlock.DISARMED)) {
            this.disarmed = state.getValue(AmbushTreeCoreBlock.DISARMED);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (this.level instanceof ServerLevel serverLevel) {
            AmbushTreeRegistry.register(serverLevel, this.worldPosition);
        }
    }

    @Override
    public void setRemoved() {
        if (this.level instanceof ServerLevel serverLevel) {
            AmbushTreeRegistry.unregister(serverLevel, this.worldPosition);
        }
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        if (this.level instanceof ServerLevel serverLevel) {
            AmbushTreeRegistry.unregister(serverLevel, this.worldPosition);
        }
        super.onChunkUnloaded();
    }

    // -------------------------------------------------------------------------
    // Gameplay API
    // -------------------------------------------------------------------------

    public boolean isDisarmed() {
        if (this.disarmed) {
            return true;
        }
        BlockState blockState = this.getBlockState();
        return blockState.hasProperty(AmbushTreeCoreBlock.DISARMED)
                && blockState.getValue(AmbushTreeCoreBlock.DISARMED);
    }

    /**
     * Activates this Ambush Tree from a struck trunk/core or from a Bait Berry global alarm.
     *
     * @param level     server level
     * @param target    living entity to target (zero owner immunity)
     * @param alarmMode true when woken by {@link AmbushTreeRegistry} (80-tick salvo ignoring normal range)
     * @return {@code true} iff this tree was actually alerted/triggered
     */
    public boolean triggerFromTrunk(ServerLevel level, LivingEntity target, boolean alarmMode) {
        if (level.getDifficulty() == Difficulty.PEACEFUL || this.isDisarmed() || target == null || !isValidTarget(target)) {
            return false;
        }

        if (alarmMode) {
            LivingEntity chosen = this.selectPreferredTarget(level, target);
            this.targetUuid = chosen.getUUID();
            this.alarmActive = true;
            this.alarmTicksRemaining = Math.max(20, SpitewoodConfig.BAIT_ALARM_DURATION_TICKS.get());
            if (this.state == STATE_IDLE || this.state == STATE_RELOADING) {
                this.state = STATE_CHARGING;
                this.stateTicks = ALARM_CHARGE_TICKS;
                this.fireCooldown = 0;
            }
            this.targetBarrelExtension = 1.0F;
            this.updateAimAt(chosen);
            level.playSound(null, this.worldPosition, SoundEvents.CROSSBOW_LOADING_START.value(),
                    SoundSource.BLOCKS, 1.0F, 1.15F);
            this.sync();
            return true;
        }

        // Normal trunk strike: do NOT interrupt an active shield-earned reload window!
        if (this.state == STATE_RELOADING) {
            return false;
        }

        if (!this.isWithinRange(target, false)) {
            return false;
        }

        LivingEntity chosen = this.selectPreferredTarget(level, target);
        this.targetUuid = chosen.getUUID();
        if (this.state == STATE_IDLE) {
            this.alarmActive = false;
            this.state = STATE_CHARGING;
            this.stateTicks = NORMAL_CHARGE_TICKS;
            this.shotsRemaining = NORMAL_SHOTS_PER_TRIGGER;
            this.pendingReloadTicks = NORMAL_RELOAD_TICKS;
            this.fireCooldown = 0;
            this.targetBarrelExtension = 1.0F;
            this.updateAimAt(chosen);

            level.playSound(null, this.worldPosition, SoundEvents.CROSSBOW_LOADING_START.value(),
                    SoundSource.BLOCKS, 1.0F, 0.9F);
            level.playSound(null, this.worldPosition, SoundEvents.WOODEN_TRAPDOOR_OPEN,
                    SoundSource.BLOCKS, 0.85F, 0.8F);
            level.sendParticles(ParticleTypes.SMOKE,
                    this.worldPosition.getX() + 0.5,
                    this.worldPosition.getY() + 0.5,
                    this.worldPosition.getZ() + 0.5,
                    4, 0.35, 0.25, 0.35, 0.02);
            this.sync();
            return true;
        } else if (!this.alarmActive) {
            this.shotsRemaining = Math.max(this.shotsRemaining, NORMAL_SHOTS_PER_TRIGGER);
            this.pendingReloadTicks = NORMAL_RELOAD_TICKS;
            this.updateAimAt(chosen);
            this.sync();
            return true;
        }
        return false;
    }

    /**
     * Provokes a single warning splinter (1 shot) when a living entity makes a loud sound/vibration
     * clearly close to an idle Ambush Tree with clear line of sight. Never overrides trunk-strike
     * bursts, Bait Berry alarms, or active reload windows.
     */
    public boolean triggerFromSound(ServerLevel level, LivingEntity target, Vec3 soundPos) {
        if (level.getDifficulty() == Difficulty.PEACEFUL || this.isDisarmed() || this.state != STATE_IDLE || target == null || !isValidTarget(target)) {
            return false;
        }

        double soundRange = SpitewoodConfig.AMBUSH_SOUND_RANGE.get();
        double soundRangeSq = soundRange * soundRange;
        Vec3 origin = Vec3.atCenterOf(this.worldPosition);
        if (soundPos.distanceToSqr(origin) > soundRangeSq) {
            return false;
        }
        double targetLimit = soundRange + 1.5;
        if (target.distanceToSqr(origin) > targetLimit * targetLimit) {
            return false;
        }
        if (!hasLineOfSight(level, origin, target)) {
            return false;
        }

        LivingEntity chosen = this.selectPreferredTarget(level, target);
        this.targetUuid = chosen.getUUID();
        this.alarmActive = false;
        this.state = STATE_CHARGING;
        this.stateTicks = SOUND_CHARGE_TICKS;
        this.shotsRemaining = SOUND_SHOTS_PER_TRIGGER;
        this.pendingReloadTicks = SOUND_RELOAD_TICKS;
        this.fireCooldown = 0;
        this.targetBarrelExtension = 1.0F;
        this.updateAimAt(chosen);

        level.playSound(null, this.worldPosition, SoundEvents.CROSSBOW_LOADING_START.value(),
                SoundSource.BLOCKS, 0.9F, 1.05F);
        level.playSound(null, this.worldPosition, SoundEvents.WOODEN_TRAPDOOR_OPEN,
                SoundSource.BLOCKS, 0.75F, 0.9F);
        level.sendParticles(ParticleTypes.SMOKE,
                origin.x, origin.y, origin.z,
                3, 0.3, 0.2, 0.3, 0.02);
        this.sync();
        return true;
    }

    /**
     * Called when a player blocks a {@link SplinterProjectile} fired by this tree with a Shield.
     * Forces a 50-tick (2.5s, configurable) reload cooldown so the player gets a fair chop window.
     */
    public void onShieldBlocked() {
        if (this.isDisarmed()) {
            return;
        }
        this.state = STATE_RELOADING;
        this.stateTicks = Math.max(10, SpitewoodConfig.AMBUSH_SHIELD_RELOAD_TICKS.get());
        this.alarmActive = false;
        this.alarmTicksRemaining = 0;
        this.shotsRemaining = 0;
        this.fireCooldown = 0;
        this.targetBarrelExtension = 0.35F;

        if (this.level instanceof ServerLevel serverLevel) {
            serverLevel.playSound(null, this.worldPosition, SoundEvents.DISPENSER_FAIL,
                    SoundSource.BLOCKS, 1.0F, 0.75F);
            serverLevel.sendParticles(ParticleTypes.SMOKE,
                    this.worldPosition.getX() + 0.5,
                    this.worldPosition.getY() + 0.55,
                    this.worldPosition.getZ() + 0.5,
                    8, 0.35, 0.25, 0.35, 0.03);
        }
        this.sync();
    }

    /**
     * Permanently disarms this Ambush Tree (e.g. via Shears right-click).
     */
    public void disarm() {
        this.disarmed = true;
        this.state = STATE_IDLE;
        this.stateTicks = 0;
        this.fireCooldown = 0;
        this.shotsRemaining = 0;
        this.alarmActive = false;
        this.alarmTicksRemaining = 0;
        this.targetUuid = null;
        this.targetBarrelExtension = 0.0F;

        if (this.level != null && !this.level.isClientSide) {
            BlockState current = this.getBlockState();
            if (current.hasProperty(AmbushTreeCoreBlock.DISARMED) && !current.getValue(AmbushTreeCoreBlock.DISARMED)) {
                this.level.setBlock(this.worldPosition, current.setValue(AmbushTreeCoreBlock.DISARMED, true), Block.UPDATE_ALL);
            }
            this.sync();
        }
    }

    // -------------------------------------------------------------------------
    // Tickers (Server + Smooth Client)
    // -------------------------------------------------------------------------

    public static void serverTick(Level level, BlockPos pos, BlockState blockState, AmbushTreeBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        if (blockState.hasProperty(AmbushTreeCoreBlock.DISARMED) && blockState.getValue(AmbushTreeCoreBlock.DISARMED)) {
            if (!be.disarmed) {
                be.disarm();
            }
            return;
        }

        if (be.disarmed || be.state == STATE_IDLE) {
            return;
        }

        if (serverLevel.getDifficulty() == Difficulty.PEACEFUL) {
            be.enterIdle();
            return;
        }

        if (be.state == STATE_RELOADING) {
            be.stateTicks--;
            if (be.stateTicks <= 0) {
                be.enterIdle();
            }
            return;
        }

        LivingEntity target = be.resolveTarget(serverLevel);
        if (target == null || !isValidTarget(target) || !be.isWithinRange(target, be.alarmActive)) {
            if (be.state == STATE_FIRING) {
                be.enterReload(NORMAL_RELOAD_TICKS);
            } else {
                be.enterIdle();
            }
            return;
        }

        if ((be.syncTicker & 3) == 0 && !TrapSentinelHelper.isBaitTarget(target)) {
            LivingEntity baitTarget = be.findNearestBaitTarget(serverLevel);
            if (baitTarget != null) {
                target = baitTarget;
                be.targetUuid = baitTarget.getUUID();
            }
        }

        be.updateAimAt(target);
        be.syncTicker++;

        if (be.state == STATE_CHARGING) {
            be.stateTicks--;
            if (be.stateTicks == 6) {
                serverLevel.playSound(null, pos, SoundEvents.CROSSBOW_LOADING_MIDDLE.value(),
                        SoundSource.BLOCKS, 0.85F, 1.05F);
            } else if (be.stateTicks == 2) {
                serverLevel.playSound(null, pos, SoundEvents.CROSSBOW_LOADING_END.value(),
                        SoundSource.BLOCKS, 0.9F, 1.15F);
            }

            if (be.stateTicks <= 0) {
                be.state = STATE_FIRING;
                be.fireCooldown = 0;
                be.sync();
            } else if ((be.syncTicker & 1) == 0) {
                be.sync();
            }
            return;
        }

        if (be.state == STATE_FIRING) {
            if (be.alarmActive) {
                be.alarmTicksRemaining--;
                if (be.alarmTicksRemaining <= 0) {
                    be.enterReload(NORMAL_RELOAD_TICKS);
                    return;
                }
                if (be.fireCooldown <= 0) {
                    be.fireSplinter(serverLevel, target);
                    be.fireCooldown = ALARM_FIRE_INTERVAL;
                    be.sync();
                } else {
                    be.fireCooldown--;
                    if ((be.syncTicker & 1) == 0) {
                        be.sync();
                    }
                }
            } else {
                if (be.shotsRemaining <= 0) {
                    be.enterReload(be.pendingReloadTicks);
                    return;
                }
                if (be.fireCooldown <= 0) {
                    be.fireSplinter(serverLevel, target);
                    be.shotsRemaining--;
                    if (be.shotsRemaining <= 0) {
                        be.enterReload(be.pendingReloadTicks);
                    } else {
                        be.fireCooldown = NORMAL_FIRE_INTERVAL;
                        be.sync();
                    }
                } else {
                    be.fireCooldown--;
                    if ((be.syncTicker & 1) == 0) {
                        be.sync();
                    }
                }
            }
        }
    }

    public static void clientTick(Level level, BlockPos pos, BlockState blockState, AmbushTreeBlockEntity be) {
        be.prevBarrelExtension = be.barrelExtension;
        be.prevAimYaw = be.aimYaw;
        be.prevAimPitch = be.aimPitch;

        float desiredExt = be.disarmed ? 0.0F : be.targetBarrelExtension;
        be.barrelExtension = Mth.lerp(0.28F, be.barrelExtension, desiredExt);
        if (Math.abs(be.barrelExtension - desiredExt) < 0.005F) {
            be.barrelExtension = desiredExt;
        }

        be.aimYaw = Mth.rotLerp(0.35F, be.aimYaw, be.targetAimYaw);
        be.aimPitch = Mth.lerp(0.35F, be.aimPitch, be.targetAimPitch);

        if (!be.disarmed && be.alarmActive && be.barrelExtension > 0.5F) {
            be.clientParticleTick++;
            if ((be.clientParticleTick % 6) == 0) {
                float yawRad = be.aimYaw * Mth.DEG_TO_RAD;
                float pitchRad = be.aimPitch * Mth.DEG_TO_RAD;
                double dx = -Mth.sin(yawRad) * Mth.cos(pitchRad);
                double dy = -Mth.sin(pitchRad);
                double dz = Mth.cos(yawRad) * Mth.cos(pitchRad);
                level.addParticle(ParticleTypes.SMOKE,
                        pos.getX() + 0.5 + dx * 0.85,
                        pos.getY() + 0.5 + dy * 0.85,
                        pos.getZ() + 0.5 + dz * 0.85,
                        dx * 0.02, 0.02, dz * 0.02);
            }
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private void enterReload(int ticks) {
        this.state = STATE_RELOADING;
        this.stateTicks = ticks;
        this.alarmActive = false;
        this.alarmTicksRemaining = 0;
        this.shotsRemaining = 0;
        this.pendingReloadTicks = NORMAL_RELOAD_TICKS;
        this.fireCooldown = 0;
        this.targetBarrelExtension = 0.35F;
        this.sync();
    }

    private void enterIdle() {
        this.state = STATE_IDLE;
        this.stateTicks = 0;
        this.fireCooldown = 0;
        this.shotsRemaining = 0;
        this.pendingReloadTicks = NORMAL_RELOAD_TICKS;
        this.alarmActive = false;
        this.alarmTicksRemaining = 0;
        this.targetUuid = null;
        this.targetBarrelExtension = 0.0F;
        this.sync();
    }

    private static boolean hasLineOfSight(ServerLevel level, Vec3 origin, LivingEntity target) {
        Vec3 targetPos = new Vec3(target.getX(), target.getY(0.55), target.getZ());
        Vec3 rawDir = targetPos.subtract(origin);
        if (rawDir.lengthSqr() < 1.0E-4) {
            return true;
        }
        Vec3 rawNorm = rawDir.normalize();
        double horizLen = Math.sqrt(rawDir.x * rawDir.x + rawDir.z * rawDir.z);
        double hx = horizLen > 1.0E-4 ? rawDir.x / horizLen : 0.0;
        double hz = horizLen > 1.0E-4 ? rawDir.z / horizLen : 1.0;
        Vec3 start = new Vec3(
                origin.x + hx * 0.78,
                origin.y + Mth.clamp(rawNorm.y * 0.45, -0.35, 0.35),
                origin.z + hz * 0.78
        );
        if (start.distanceToSqr(targetPos) < 0.04) {
            return true;
        }
        HitResult hit = level.clip(new ClipContext(
                start, targetPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, target
        ));
        return hit.getType() == HitResult.Type.MISS;
    }

    private void fireSplinter(ServerLevel level, LivingEntity target) {
        Vec3 origin = Vec3.atCenterOf(this.worldPosition);
        Vec3 targetPos = new Vec3(target.getX(), target.getY(0.55), target.getZ());
        Vec3 rawDir = targetPos.subtract(origin);
        if (rawDir.lengthSqr() < 1.0E-6) {
            rawDir = new Vec3(0.0, 0.0, 1.0);
        }
        Vec3 rawNorm = rawDir.normalize();

        // Offset spawn horizontally clear of the entire trunk column (coreX, *, coreZ) at all angles/pitches
        double horizLen = Math.sqrt(rawDir.x * rawDir.x + rawDir.z * rawDir.z);
        double hx = horizLen > 1.0E-4 ? rawDir.x / horizLen : 0.0;
        double hz = horizLen > 1.0E-4 ? rawDir.z / horizLen : 1.0;
        Vec3 spawnPos = new Vec3(
                origin.x + hx * 0.78,
                origin.y + Mth.clamp(rawNorm.y * 0.45, -0.35, 0.35),
                origin.z + hz * 0.78
        );

        // Compute final shoot vector directly from spawnPos to targetPos with gravity compensation
        Vec3 shotVec = targetPos.subtract(spawnPos);
        double shotDist = shotVec.length();
        if (shotDist < 1.0E-4) {
            shotVec = new Vec3(hx, rawNorm.y, hz);
            shotDist = 1.0;
        }
        float speed = this.alarmActive ? 2.55F : 2.2F;
        double travelTicks = shotDist / speed;
        double gravityComp = 0.5 * SplinterProjectile.SPLINTER_GRAVITY * travelTicks * travelTicks;
        Vec3 aimVec = shotVec.add(0.0, gravityComp * 0.85, 0.0).normalize();

        SplinterProjectile splinter = new SplinterProjectile(level, spawnPos.x, spawnPos.y, spawnPos.z, this.worldPosition);
        splinter.shoot(aimVec.x, aimVec.y, aimVec.z, speed, this.alarmActive ? 1.6F : 0.7F);
        level.addFreshEntity(splinter);

        level.playSound(null, this.worldPosition, SoundEvents.CROSSBOW_SHOOT,
                SoundSource.BLOCKS, 1.1F, 0.9F + level.random.nextFloat() * 0.2F);
        level.playSound(null, this.worldPosition, SoundEvents.WOOD_HIT,
                SoundSource.BLOCKS, 0.6F, 1.4F);
        level.sendParticles(ParticleTypes.SMOKE, spawnPos.x, spawnPos.y, spawnPos.z, 3, 0.06, 0.06, 0.06, 0.02);
        level.sendParticles(ParticleTypes.CRIT, spawnPos.x, spawnPos.y, spawnPos.z, 3, 0.08, 0.08, 0.08, 0.05);
    }

    private void updateAimAt(LivingEntity target) {
        double dx = target.getX() - (this.worldPosition.getX() + 0.5);
        double dy = target.getY(0.55) - (this.worldPosition.getY() + 0.5);
        double dz = target.getZ() - (this.worldPosition.getZ() + 0.5);
        double horiz = Math.sqrt(dx * dx + dz * dz);

        this.targetAimYaw = (float) (Mth.atan2(-dx, dz) * Mth.RAD_TO_DEG);
        this.targetAimPitch = (float) (Mth.atan2(-dy, horiz) * Mth.RAD_TO_DEG);
    }

    private boolean isWithinRange(LivingEntity target, boolean ignoreNormalRange) {
        double maxRange = ignoreNormalRange
                ? Math.max(SpitewoodConfig.BAIT_ALARM_RANGE.get() + 24.0, 96.0)
                : SpitewoodConfig.AMBUSH_RANGE.get();
        double dx = target.getX() - (this.worldPosition.getX() + 0.5);
        double dy = target.getY() - (this.worldPosition.getY() + 0.5);
        double dz = target.getZ() - (this.worldPosition.getZ() + 0.5);
        return (dx * dx + dy * dy + dz * dz) <= maxRange * maxRange;
    }

    @Nullable
    private LivingEntity resolveTarget(ServerLevel level) {
        if (this.targetUuid == null) {
            return null;
        }
        Entity entity = level.getEntity(this.targetUuid);
        return entity instanceof LivingEntity living ? living : null;
    }

    private LivingEntity selectPreferredTarget(ServerLevel level, LivingEntity fallback) {
        if (TrapSentinelHelper.isBaitTarget(fallback)) {
            return fallback;
        }
        LivingEntity bait = findNearestBaitTarget(level);
        return bait != null ? bait : fallback;
    }

    @Nullable
    private LivingEntity findNearestBaitTarget(ServerLevel level) {
        double range = SpitewoodConfig.AMBUSH_RANGE.get();
        double rangeSq = range * range;
        Vec3 origin = Vec3.atCenterOf(this.worldPosition);
        AABB box = new AABB(
                origin.x - range, origin.y - range, origin.z - range,
                origin.x + range, origin.y + range, origin.z + range
        );
        List<LivingEntity> candidates = level.getEntitiesOfClass(
                LivingEntity.class,
                box,
                e -> isValidTarget(e)
                        && TrapSentinelHelper.isBaitTarget(e)
                        && e.distanceToSqr(origin) <= rangeSq
                        && hasLineOfSight(level, origin, e)
        );
        LivingEntity best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (LivingEntity candidate : candidates) {
            double distSq = candidate.distanceToSqr(origin);
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                best = candidate;
            }
        }
        return best;
    }

    private static boolean isValidTarget(LivingEntity entity) {
        if (!entity.isAlive() || entity.isRemoved() || entity.isSpectator()) {
            return false;
        }
        if (entity instanceof Player player && player.isCreative()) {
            return false;
        }
        return true;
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

    public float getBarrelExtension() {
        return this.barrelExtension;
    }

    public float getPrevBarrelExtension() {
        return this.prevBarrelExtension;
    }

    public float getAimYaw() {
        return this.aimYaw;
    }

    public float getPrevAimYaw() {
        return this.prevAimYaw;
    }

    public float getAimPitch() {
        return this.aimPitch;
    }

    public float getPrevAimPitch() {
        return this.prevAimPitch;
    }

    public boolean isArmedVisual() {
        return !this.disarmed && (this.state != STATE_IDLE || this.barrelExtension > 0.02F);
    }

    public boolean isAlarmActive() {
        return !this.disarmed && this.alarmActive;
    }

    // -------------------------------------------------------------------------
    // NBT & Client Sync
    // -------------------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("Disarmed", this.disarmed);
        tag.putInt("State", this.state);
        tag.putInt("StateTicks", this.stateTicks);
        tag.putInt("FireCooldown", this.fireCooldown);
        tag.putInt("ShotsRemaining", this.shotsRemaining);
        tag.putInt("PendingReloadTicks", this.pendingReloadTicks);
        tag.putBoolean("AlarmActive", this.alarmActive);
        tag.putInt("AlarmTicks", this.alarmTicksRemaining);
        tag.putFloat("BarrelExt", this.targetBarrelExtension);
        tag.putFloat("AimYaw", this.targetAimYaw);
        tag.putFloat("AimPitch", this.targetAimPitch);
        if (this.targetUuid != null) {
            tag.putUUID("Target", this.targetUuid);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.disarmed = tag.getBoolean("Disarmed");
        this.state = tag.getInt("State");
        this.stateTicks = tag.getInt("StateTicks");
        this.fireCooldown = tag.getInt("FireCooldown");
        this.shotsRemaining = tag.getInt("ShotsRemaining");
        this.pendingReloadTicks = tag.contains("PendingReloadTicks")
                ? Math.max(10, tag.getInt("PendingReloadTicks"))
                : NORMAL_RELOAD_TICKS;
        this.alarmActive = tag.getBoolean("AlarmActive");
        this.alarmTicksRemaining = tag.getInt("AlarmTicks");
        this.targetBarrelExtension = tag.getFloat("BarrelExt");
        this.targetAimYaw = tag.getFloat("AimYaw");
        this.targetAimPitch = tag.getFloat("AimPitch");
        this.targetUuid = tag.hasUUID("Target") ? tag.getUUID("Target") : null;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("Disarmed", this.disarmed);
        tag.putInt("State", this.state);
        tag.putBoolean("AlarmActive", this.alarmActive);
        tag.putFloat("BarrelExt", this.targetBarrelExtension);
        tag.putFloat("AimYaw", this.targetAimYaw);
        tag.putFloat("AimPitch", this.targetAimPitch);
        return tag;
    }

    @Override
    @Nullable
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
