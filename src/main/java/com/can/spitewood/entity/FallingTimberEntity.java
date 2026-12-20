package com.can.spitewood.entity;

import com.can.spitewood.block.TrapSentinelHelper;
import com.can.spitewood.config.SpitewoodConfig;
import com.can.spitewood.registry.ModBlocks;
import com.can.spitewood.registry.ModDamageTypes;
import com.can.spitewood.registry.ModEntities;
import com.can.spitewood.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Tipping Spitewood trunk spawned by {@link com.can.spitewood.blockentity.TimberTrapBlockEntity}.
 * <p>
 * Tips from vertical (0 deg) to horizontal (90 deg) along {@code fallYaw} over 14 ticks with
 * accelerating gravity ({@code p = t * t}). Upon hitting the ground, sweeps segments {@code 1..logCount}
 * along {@code (-sin(yaw), 0, cos(yaw))}, crushing every alive non-Creative/Spectator
 * {@link LivingEntity} underneath for {@link SpitewoodConfig#TIMBER_CRUSH_DAMAGE} (8.0F) + knockback +
 * Slowness II (60 ticks), drops Spitewood Logs + a Timber Trap Sapling, and discards.
 */
public class FallingTimberEntity extends Entity {
    private static final EntityDataAccessor<Float> DATA_FALL_YAW =
            SynchedEntityData.defineId(FallingTimberEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_LOG_COUNT =
            SynchedEntityData.defineId(FallingTimberEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_FALL_TICKS =
            SynchedEntityData.defineId(FallingTimberEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_MAX_FALL_TICKS =
            SynchedEntityData.defineId(FallingTimberEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<CompoundTag> DATA_CANOPY_TAG =
            SynchedEntityData.defineId(FallingTimberEntity.class, EntityDataSerializers.COMPOUND_TAG);

    public static final int DEFAULT_MAX_FALL_TICKS = 14;
    private static final int CRUSH_SLOWNESS_TICKS = 60;
    private static final String CANOPY_LEAVES_KEY = "Leaves";

    @Nullable
    private BlockPos sourcePos;
    private boolean impacted = false;

    // Client interpolation history
    private int clientFallTicks = 0;
    private int prevFallTicks = 0;

    public FallingTimberEntity(EntityType<? extends FallingTimberEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.blocksBuilding = false;
    }

    public FallingTimberEntity(Level level, Vec3 centerPos, float fallYaw, int logCount, @Nullable BlockPos sourcePos) {
        this(level, centerPos, fallYaw, logCount, sourcePos, new int[0]);
    }

    public FallingTimberEntity(
            Level level,
            Vec3 pivotPos,
            float fallYaw,
            int logCount,
            @Nullable BlockPos sourcePos,
            int[] packedLeafOffsets
    ) {
        this(ModEntities.FALLING_TIMBER.get(), level);
        this.setPos(pivotPos.x, pivotPos.y, pivotPos.z);
        this.setYRot(fallYaw);
        this.yRotO = fallYaw;
        this.entityData.set(DATA_FALL_YAW, fallYaw);
        this.entityData.set(DATA_LOG_COUNT, Mth.clamp(logCount, 1, 5));
        this.entityData.set(DATA_FALL_TICKS, 0);
        this.entityData.set(DATA_MAX_FALL_TICKS, DEFAULT_MAX_FALL_TICKS);
        setPackedLeafOffsets(packedLeafOffsets);
        this.sourcePos = sourcePos != null ? sourcePos.immutable() : null;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_FALL_YAW, 0.0F);
        builder.define(DATA_LOG_COUNT, 4);
        builder.define(DATA_FALL_TICKS, 0);
        builder.define(DATA_MAX_FALL_TICKS, DEFAULT_MAX_FALL_TICKS);
        builder.define(DATA_CANOPY_TAG, new CompoundTag());
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isNoGravity() {
        return true;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 64.0 * 64.0;
    }

    @Override
    public void tick() {
        this.prevFallTicks = this.clientFallTicks;
        super.tick();

        if (this.level().isClientSide) {
            this.clientFallTicks = this.getFallTicks();
            return;
        }

        if (this.impacted || !(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (serverLevel.getDifficulty() == Difficulty.PEACEFUL) {
            this.discard();
            return;
        }

        int nextTicks = this.getFallTicks() + 1;
        int maxTicks = Math.max(1, this.getMaxFallTicks());
        this.entityData.set(DATA_FALL_TICKS, nextTicks);
        this.clientFallTicks = nextTicks;

        if (nextTicks == 4) {
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP,
                    SoundSource.BLOCKS, 1.0F, 0.55F);
        } else if (nextTicks == 9) {
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP,
                    SoundSource.BLOCKS, 1.15F, 0.52F);
        }

        if (nextTicks >= maxTicks) {
            performGroundImpact(serverLevel);
        }
    }

    private void performGroundImpact(ServerLevel level) {
        if (this.impacted) {
            return;
        }
        this.impacted = true;

        float fallYaw = this.getFallYaw();
        int logCount = Math.max(1, this.getLogCount());
        float yawRad = fallYaw * Mth.DEG_TO_RAD;
        double cosY = Mth.cos(yawRad);
        double sinY = Mth.sin(yawRad);
        double fx = -sinY;
        double fz = cosY;
        double groundY = this.getY() - 1.0;

        float damage = SpitewoodConfig.TIMBER_CRUSH_DAMAGE.get().floatValue();
        Set<UUID> hitIds = new HashSet<>();

        // Sweep overlapping segments along the fallen trunk off the y+1.0 cut pivot
        for (double dist = 0.85; dist <= logCount + 0.65; dist += 0.65) {
            double sx = this.getX() + fx * dist;
            double sz = this.getZ() + fz * dist;

            AABB segBox = new AABB(
                    sx - 0.85, groundY - 0.6, sz - 0.85,
                    sx + 0.85, groundY + 1.8, sz + 0.85
            );
            List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class, segBox, FallingTimberEntity::isValidTarget);
            for (LivingEntity victim : victims) {
                if (!hitIds.add(victim.getUUID())) {
                    continue;
                }

                DamageSource crushSource = new DamageSource(
                        level.damageSources().damageTypes.getHolderOrThrow(ModDamageTypes.FALLING_TIMBER),
                        this,
                        null,
                        new Vec3(sx, groundY + 0.5, sz)
                );

                boolean blockedByShield = victim.isDamageSourceBlocked(crushSource);
                boolean didHurt = victim.hurt(crushSource, damage);
                if (didHurt && !blockedByShield) {
                    victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, CRUSH_SLOWNESS_TICKS, 1));

                    double kbScale = TrapSentinelHelper.getKnockbackMultiplier(victim);
                    if (kbScale > 0.0) {
                        Vec3 cur = victim.getDeltaMovement();
                        victim.setDeltaMovement(cur.x + fx * 0.55 * kbScale, Math.min(cur.y, 0.15), cur.z + fz * 0.55 * kbScale);
                        victim.hasImpulse = true;
                        victim.hurtMarked = true;
                    }
                }
            }
        }

        // Impact dust & splinter line along the fallen trunk
        BlockParticleOption woodChips = new BlockParticleOption(
                ParticleTypes.BLOCK, ModBlocks.SPITEWOOD_LOG.get().defaultBlockState()
        );
        for (int i = 1; i <= logCount; i++) {
            double px = this.getX() + fx * (i + 0.25);
            double py = groundY + 0.5;
            double pz = this.getZ() + fz * (i + 0.25);
            level.sendParticles(woodChips, px, py, pz, 10, 0.35, 0.2, 0.35, 0.12);
            level.sendParticles(ParticleTypes.CLOUD, px, py + 0.1, pz, 4, 0.3, 0.1, 0.3, 0.04);
        }

        // Lush Spitewood leaf burst across the fallen crown footprint
        int[] packedLeaves = this.getPackedLeafOffsets();
        if (packedLeaves.length > 0) {
            BlockParticleOption leafBits = new BlockParticleOption(
                    ParticleTypes.BLOCK, ModBlocks.SPITEWOOD_LEAVES.get().defaultBlockState()
            );
            int step = Math.max(1, (int) Math.ceil(packedLeaves.length / 12.0));
            for (int i = 0; i < packedLeaves.length; i += step) {
                int packed = packedLeaves[i];
                int dx = unpackLeafX(packed);
                int dy = unpackLeafY(packed);
                int dz = unpackLeafZ(packed);

                double x1 = dx * cosY + dz * sinY;
                double z1 = -dx * sinY + dz * cosY;
                double fwd = 1.0 + dy;
                double lx = this.getX() + x1 * cosY - fwd * sinY;
                double ly = Math.max(groundY + 0.25, this.getY() - 0.5 - z1);
                double lz = this.getZ() + x1 * sinY + fwd * cosY;
                level.sendParticles(leafBits, lx, ly, lz, 3, 0.25, 0.2, 0.25, 0.08);
            }
            BlockPos crownPos = BlockPos.containing(
                    this.getX() + fx * (logCount + 0.5),
                    groundY + 0.5,
                    this.getZ() + fz * (logCount + 0.5)
            );
            level.playSound(null, crownPos, SoundEvents.GRASS_BREAK, SoundSource.BLOCKS, 1.10F, 0.75F);
        }

        // Heavy impact audio at midpoint of trunk
        double midDist = Math.max(1.2, logCount * 0.55 + 0.25);
        double midX = this.getX() + fx * midDist;
        double midY = groundY + 0.5;
        double midZ = this.getZ() + fz * midDist;
        BlockPos impactPos = BlockPos.containing(midX, midY, midZ);

        level.playSound(null, impactPos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.9F, 0.65F);
        level.playSound(null, impactPos, SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 1.15F, 0.55F);

        // Drop 2-3 Spitewood Logs (capped to avoid wood duping on 1-log trunks) + 1 Timber Trap Sapling
        int logDrops = logCount <= 1 ? 1 : Mth.clamp(logCount - 1, 2, 3);
        spawnDrop(level, midX, midY, midZ, new ItemStack(ModItems.SPITEWOOD_LOG.get(), logDrops));
        spawnDrop(level, midX + fx * 0.4, midY + 0.1, midZ + fz * 0.4,
                new ItemStack(ModItems.TIMBER_TRAP_SAPLING.get(), 1));

        this.discard();
    }

    private static void spawnDrop(ServerLevel level, double x, double y, double z, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        ItemEntity drop = new ItemEntity(level, x, y, z, stack);
        drop.setDefaultPickUpDelay();
        level.addFreshEntity(drop);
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

    // -------------------------------------------------------------------------
    // Synced Data & Renderer Getters (Contract with p2-art-client)
    // -------------------------------------------------------------------------

    public float getFallYaw() {
        return this.entityData.get(DATA_FALL_YAW);
    }

    public int getLogCount() {
        return this.entityData.get(DATA_LOG_COUNT);
    }

    public int getFallTicks() {
        return this.entityData.get(DATA_FALL_TICKS);
    }

    public int getMaxFallTicks() {
        return this.entityData.get(DATA_MAX_FALL_TICKS);
    }

    public int[] getPackedLeafOffsets() {
        return this.entityData.get(DATA_CANOPY_TAG).getIntArray(CANOPY_LEAVES_KEY);
    }

    private void setPackedLeafOffsets(int[] packedLeafOffsets) {
        CompoundTag canopyTag = new CompoundTag();
        if (packedLeafOffsets != null && packedLeafOffsets.length > 0) {
            canopyTag.putIntArray(CANOPY_LEAVES_KEY, packedLeafOffsets);
        }
        this.entityData.set(DATA_CANOPY_TAG, canopyTag);
    }

    public static int packLeafOffset(int dx, int dy, int dz) {
        return (Mth.clamp(dx + 16, 0, 31) & 0x1F)
                | ((Mth.clamp(dy + 16, 0, 31) & 0x1F) << 5)
                | ((Mth.clamp(dz + 16, 0, 31) & 0x1F) << 10);
    }

    public static int unpackLeafX(int packed) {
        return (packed & 0x1F) - 16;
    }

    public static int unpackLeafY(int packed) {
        return ((packed >> 5) & 0x1F) - 16;
    }

    public static int unpackLeafZ(int packed) {
        return ((packed >> 10) & 0x1F) - 16;
    }

    /**
     * Accelerating gravity progress ({@code p = t * t}, {@code 0.0 -> 1.0}) for smoothly
     * tipping the trunk {@code 0 -> 90} degrees along {@link #getFallYaw()}.
     */
    public float getFallProgress(float partialTick) {
        int maxTicks = Math.max(1, this.getMaxFallTicks());
        float ticks = Mth.lerp(partialTick, (float) this.prevFallTicks, (float) this.clientFallTicks);
        float t = Mth.clamp(ticks / (float) maxTicks, 0.0F, 1.0F);
        return t * t;
    }

    // -------------------------------------------------------------------------
    // NBT Persistence
    // -------------------------------------------------------------------------

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putFloat("FallYaw", this.getFallYaw());
        tag.putInt("LogCount", this.getLogCount());
        tag.putInt("FallTicks", this.getFallTicks());
        tag.putInt("MaxFallTicks", this.getMaxFallTicks());
        int[] packedLeaves = this.getPackedLeafOffsets();
        if (packedLeaves.length > 0) {
            tag.putIntArray("CanopyLeaves", packedLeaves);
        }
        if (this.sourcePos != null) {
            tag.putInt("SrcX", this.sourcePos.getX());
            tag.putInt("SrcY", this.sourcePos.getY());
            tag.putInt("SrcZ", this.sourcePos.getZ());
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        float yaw = tag.getFloat("FallYaw");
        int logs = tag.contains("LogCount") ? Mth.clamp(tag.getInt("LogCount"), 1, 5) : 4;
        int ticks = tag.getInt("FallTicks");
        int maxTicks = tag.contains("MaxFallTicks") ? Math.max(1, tag.getInt("MaxFallTicks")) : DEFAULT_MAX_FALL_TICKS;

        this.entityData.set(DATA_FALL_YAW, yaw);
        this.entityData.set(DATA_LOG_COUNT, logs);
        this.entityData.set(DATA_FALL_TICKS, ticks);
        this.entityData.set(DATA_MAX_FALL_TICKS, maxTicks);
        setPackedLeafOffsets(tag.contains("CanopyLeaves") ? tag.getIntArray("CanopyLeaves") : new int[0]);
        this.clientFallTicks = ticks;
        this.prevFallTicks = ticks;

        if (tag.contains("SrcX") && tag.contains("SrcY") && tag.contains("SrcZ")) {
            this.sourcePos = new BlockPos(tag.getInt("SrcX"), tag.getInt("SrcY"), tag.getInt("SrcZ"));
        } else {
            this.sourcePos = null;
        }
    }
}
