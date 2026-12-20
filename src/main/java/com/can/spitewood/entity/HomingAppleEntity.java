package com.can.spitewood.entity;

import com.can.spitewood.block.TrapSentinelHelper;
import com.can.spitewood.config.SpitewoodConfig;
import com.can.spitewood.registry.ModDamageTypes;
import com.can.spitewood.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * Rolling, hopping, accelerating explosive apple dropped by {@link com.can.spitewood.block.SpiteAppleClusterBlock}.
 * <p>
 * Features:
 * <ul>
 *   <li>Re-acquires nearest alive non-Creative/Spectator {@link LivingEntity} within 20 blocks (ZERO owner immunity).</li>
 *   <li>Accelerating speed curve: ~0.15 blocks/tick (0..30%), climbing smoothly through 0.28 (30..70%),
 *       surging to ~0.41 (70..100%) to force sharp jukes or sword batting.</li>
 *   <li>Hops cleanly ({@code vy = 0.34}) over 1-block ledges/obstacles.</li>
 *   <li>Sword-bat counterplay: hitting it knocks it away and stuns steering for 10 ticks instead of instakilling.</li>
 *   <li>Detonates on fuse expiry or contact (after 8 ticks) with {@link Level.ExplosionInteraction#NONE}
 *       (ZERO block destruction) dealing {@link SpitewoodConfig#HOMING_APPLE_DAMAGE}.</li>
 * </ul>
 */
public class HomingAppleEntity extends Entity {
    private static final EntityDataAccessor<Integer> DATA_FUSE_TICKS =
            SynchedEntityData.defineId(HomingAppleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_MAX_FUSE_TICKS =
            SynchedEntityData.defineId(HomingAppleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_ROLL_ANGLE =
            SynchedEntityData.defineId(HomingAppleEntity.class, EntityDataSerializers.FLOAT);

    private static final double TARGET_SEARCH_RANGE = 20.0;
    private static final double DETONATE_CONTACT_RANGE = 0.9;
    private static final int MIN_CONTACT_DETONATE_TICKS = 8;
    private static final double EXPLOSION_RADIUS = 2.6;
    private static final double GRAVITY = 0.055;
    private static final double HOP_VELOCITY = 0.34;
    private static final int BAT_STUN_TICKS = 10;

    private static final ExplosionDamageCalculator NO_BLOCK_OR_VANILLA_DAMAGE = new ExplosionDamageCalculator() {
        @Override
        public boolean shouldBlockExplode(Explosion explosion, BlockGetter reader, BlockPos pos, BlockState state, float power) {
            return false;
        }

        @Override
        public boolean shouldDamageEntity(Explosion explosion, Entity entity) {
            return false;
        }

        @Override
        public float getKnockbackMultiplier(Entity entity) {
            return 0.0F;
        }
    };

    @Nullable
    private UUID targetUuid;
    private int stunTicks = 0;
    private int retargetTicker = 0;
    private int hopCooldown = 0;
    private int hurtSoundCooldown = 0;
    private int nextTickSoundAt = 8;
    private boolean detonated = false;

    // Client interpolation history
    private int clientFuseTicks = 0;
    private int prevFuseTicks = 0;
    private float clientRollAngle = 0.0F;
    private float prevRollAngle = 0.0F;

    public HomingAppleEntity(EntityType<? extends HomingAppleEntity> type, Level level) {
        super(type, level);
        this.blocksBuilding = false;
        this.nextTickSoundAt = 8 + Math.floorMod(this.getId(), 4);
    }

    public HomingAppleEntity(Level level, double x, double y, double z) {
        this(ModEntities.HOMING_APPLE.get(), level);
        this.setPos(x, y, z);
        int maxFuse = Math.max(30, SpitewoodConfig.HOMING_APPLE_FUSE_TICKS.get());
        this.entityData.set(DATA_MAX_FUSE_TICKS, maxFuse);
        this.entityData.set(DATA_FUSE_TICKS, 0);
        this.entityData.set(DATA_ROLL_ANGLE, 0.0F);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_FUSE_TICKS, 0);
        builder.define(DATA_MAX_FUSE_TICKS, 90);
        builder.define(DATA_ROLL_ANGLE, 0.0F);
    }

    public void setInitialTarget(@Nullable LivingEntity target) {
        if (target != null && isValidTarget(target)) {
            this.targetUuid = target.getUUID();
        }
    }

    @Override
    public boolean isPickable() {
        return !this.isRemoved();
    }

    @Override
    public float getPickRadius() {
        return 0.25F;
    }

    @Override
    public boolean isAttackable() {
        return true;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.isRemoved() || this.detonated || this.isInvulnerableTo(source)) {
            return false;
        }
        if (source.getEntity() == null && !source.is(DamageTypeTags.IS_EXPLOSION)) {
            return false;
        }
        if (this.level().isClientSide) {
            return true;
        }

        // Sword-bat counterplay: knock the chasing apple away + brief 10-tick steering stun!
        Vec3 knockDir;
        Entity attacker = source.getEntity();
        if (attacker != null) {
            Vec3 look = attacker.getLookAngle();
            double horizLen = Math.sqrt(look.x * look.x + look.z * look.z);
            if (horizLen > 1.0E-4) {
                knockDir = new Vec3(look.x / horizLen, 0.0, look.z / horizLen);
            } else {
                knockDir = this.position().subtract(attacker.position()).multiply(1.0, 0.0, 1.0);
                knockDir = knockDir.lengthSqr() > 1.0E-4 ? knockDir.normalize() : new Vec3(0.0, 0.0, 1.0);
            }
        } else if (source.getSourcePosition() != null) {
            Vec3 away = this.position().subtract(source.getSourcePosition()).multiply(1.0, 0.0, 1.0);
            knockDir = away.lengthSqr() > 1.0E-4 ? away.normalize() : new Vec3(0.0, 0.0, 1.0);
        } else {
            knockDir = new Vec3(this.random.nextDouble() - 0.5, 0.0, this.random.nextDouble() - 0.5).normalize();
        }

        double batPower = Mth.clamp(0.85 + amount * 0.06, 0.85, 1.4);
        this.setDeltaMovement(knockDir.x * batPower, 0.36, knockDir.z * batPower);
        this.stunTicks = BAT_STUN_TICKS;
        this.hopCooldown = 6;
        this.hasImpulse = true;
        this.hurtMarked = true;

        if (this.hurtSoundCooldown <= 0) {
            this.hurtSoundCooldown = 8;
            SoundSource soundSource = attacker != null ? attacker.getSoundSource() : SoundSource.HOSTILE;
            this.level().playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK,
                    soundSource, 1.0F, 1.25F);
            this.level().playSound(null, this.blockPosition(), SoundEvents.WOOD_HIT,
                    SoundSource.BLOCKS, 0.85F, 1.35F);

            if (this.level() instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(ParticleTypes.CRIT,
                        this.getX(), this.getY() + 0.25, this.getZ(),
                        8, 0.18, 0.15, 0.18, 0.15);
            }
        }
        return true;
    }

    @Override
    public void tick() {
        this.prevFuseTicks = this.clientFuseTicks;
        this.prevRollAngle = this.clientRollAngle;
        this.yRotO = this.getYRot();

        super.tick();

        if (this.level().isClientSide) {
            this.clientFuseTicks = this.getFuseTicks();
            this.clientRollAngle = this.getSyncedRollAngle();
            spawnClientFuseParticles();
            return;
        }

        if (this.detonated || !(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (serverLevel.getDifficulty() == Difficulty.PEACEFUL) {
            this.discard();
            return;
        }

        int fuse = this.getFuseTicks() + 1;
        int maxFuse = Math.max(1, this.getMaxFuseTicks());
        this.entityData.set(DATA_FUSE_TICKS, fuse);
        this.clientFuseTicks = fuse;

        if (this.hopCooldown > 0) {
            this.hopCooldown--;
        }
        if (this.hurtSoundCooldown > 0) {
            this.hurtSoundCooldown--;
        }

        LivingEntity target = acquireOrValidateTarget(serverLevel);
        float progress = Mth.clamp((float) fuse / (float) maxFuse, 0.0F, 1.0F);

        // Escalating tik-tak audio + sparks
        playEscalatingFuseTell(serverLevel, fuse, progress);

        Vec3 vel = this.getDeltaMovement();
        double vx = vel.x;
        double vy = vel.y;
        double vz = vel.z;

        if (!this.onGround()) {
            vy -= GRAVITY;
        } else if (vy < 0.0) {
            vy = 0.0;
        }

        if (this.stunTicks > 0) {
            this.stunTicks--;
            double drag = this.onGround() ? 0.82 : 0.94;
            vx *= drag;
            vz *= drag;
        } else if (target != null) {
            double dx = target.getX() - this.getX();
            double dz = target.getZ() - this.getZ();
            double horiz = Math.sqrt(dx * dx + dz * dz);

            if (horiz > 1.0E-4) {
                double dirX = dx / horiz;
                double dirZ = dz / horiz;

                double targetSpeed = computeChaseSpeed(progress);
                double steerBlend = this.onGround() ? 0.34 : 0.18;
                vx = Mth.lerp(steerBlend, vx, dirX * targetSpeed);
                vz = Mth.lerp(steerBlend, vz, dirZ * targetSpeed);

                float desiredYaw = (float) (Mth.atan2(-dirX, dirZ) * Mth.RAD_TO_DEG);
                this.setYRot(Mth.rotLerp(0.4F, this.getYRot(), desiredYaw));
            }
        } else {
            vx *= 0.85;
            vz *= 0.85;
        }

        // Slight water buoyancy so chasing apples don't sink passively
        if (this.isInWater()) {
            vy = Math.max(vy, 0.08);
        }

        this.setDeltaMovement(vx, vy, vz);
        this.move(MoverType.SELF, this.getDeltaMovement());

        // Hop cleanly over 1-block ledges/obstacles when blocked horizontally
        if (this.stunTicks <= 0 && this.horizontalCollision && this.onGround() && this.hopCooldown <= 0) {
            Vec3 postMove = this.getDeltaMovement();
            double boostX = postMove.x;
            double boostZ = postMove.z;
            if (target != null) {
                double dx = target.getX() - this.getX();
                double dz = target.getZ() - this.getZ();
                double horiz = Math.sqrt(dx * dx + dz * dz);
                if (horiz > 1.0E-4) {
                    double hopForward = Math.max(0.18, computeChaseSpeed(progress) * 0.85);
                    boostX = (dx / horiz) * hopForward;
                    boostZ = (dz / horiz) * hopForward;
                }
            }
            this.setDeltaMovement(boostX, HOP_VELOCITY, boostZ);
            this.hopCooldown = 5;
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.SLIME_JUMP_SMALL,
                    SoundSource.HOSTILE, 0.45F, 1.55F);
        }

        // Advance physical roll angle in degrees based on horizontal speed
        Vec3 finalVel = this.getDeltaMovement();
        double horizSpeed = Math.sqrt(finalVel.x * finalVel.x + finalVel.z * finalVel.z);
        if (horizSpeed > 0.005) {
            float rollDeltaDeg = (float) (horizSpeed / 0.20) * 32.0F;
            float nextRoll = this.getSyncedRollAngle() + rollDeltaDeg;
            this.entityData.set(DATA_ROLL_ANGLE, nextRoll);
            this.clientRollAngle = nextRoll;
        }

        // Detonation check: fuse expiry OR touching target after brief spawn grace
        boolean contactHit = fuse >= MIN_CONTACT_DETONATE_TICKS && hasContactWithTarget(serverLevel, target);
        if (fuse >= maxFuse || contactHit) {
            detonate(serverLevel);
        }
    }

    /**
     * Accelerating "Trees Hate You" speed curve:
     * 0..30%: ~0.15 blocks/tick
     * 30..70%: smoothly climbs through 0.28 blocks/tick (pressures walk)
     * 70..100%: surges to 0.41 blocks/tick (outpaces sprint!)
     */
    private static double computeChaseSpeed(float progress) {
        if (progress <= 0.30F) {
            return Mth.lerp(progress / 0.30F, 0.14, 0.18);
        }
        if (progress <= 0.70F) {
            return Mth.lerp((progress - 0.30F) / 0.40F, 0.18, 0.30);
        }
        return Mth.lerp((progress - 0.70F) / 0.30F, 0.30, 0.42);
    }

    private void playEscalatingFuseTell(ServerLevel level, int fuse, float progress) {
        if (fuse >= this.nextTickSoundAt) {
            int interval;
            if (progress >= 0.85F) {
                interval = 2;
            } else if (progress >= 0.65F) {
                interval = 4;
            } else if (progress >= 0.35F) {
                interval = 6;
            } else {
                interval = 10;
            }
            this.nextTickSoundAt = fuse + interval;

            float pitch = 0.85F + progress * 1.15F;
            level.playSound(null, this.blockPosition(), SoundEvents.LEVER_CLICK,
                    SoundSource.HOSTILE, 0.75F, pitch);
            if (progress >= 0.55F) {
                level.playSound(null, this.blockPosition(), SoundEvents.NOTE_BLOCK_HAT.value(),
                        SoundSource.HOSTILE, 0.55F, 1.0F + progress * 0.85F);
            }
        }
    }

    private void spawnClientFuseParticles() {
        float progress = getFuseProgress(0.0F);
        int chance = progress >= 0.70F ? 1 : (progress >= 0.35F ? 2 : 4);
        if (this.random.nextInt(chance) == 0) {
            this.level().addParticle(ParticleTypes.SMOKE,
                    this.getX(), this.getY() + 0.45, this.getZ(),
                    (this.random.nextDouble() - 0.5) * 0.03, 0.04, (this.random.nextDouble() - 0.5) * 0.03);
            if (progress >= 0.30F) {
                this.level().addParticle(ParticleTypes.FLAME,
                        this.getX(), this.getY() + 0.45, this.getZ(),
                        (this.random.nextDouble() - 0.5) * 0.04, 0.03, (this.random.nextDouble() - 0.5) * 0.04);
            }
        }
    }

    private boolean hasContactWithTarget(ServerLevel level, @Nullable LivingEntity primaryTarget) {
        double contactSq = DETONATE_CONTACT_RANGE * DETONATE_CONTACT_RANGE;
        if (primaryTarget != null && isValidTarget(primaryTarget)) {
            if (distanceToEntityBodySqr(primaryTarget) <= contactSq
                    || this.getBoundingBox().inflate(0.25).intersects(primaryTarget.getBoundingBox())) {
                return true;
            }
        }

        AABB touchBox = this.getBoundingBox().inflate(0.35);
        List<LivingEntity> touching = level.getEntitiesOfClass(LivingEntity.class, touchBox,
                e -> isValidTarget(e) && distanceToEntityBodySqr(e) <= contactSq);
        return !touching.isEmpty();
    }

    private double distanceToEntityBodySqr(LivingEntity entity) {
        double dx = entity.getX() - this.getX();
        double dy = entity.getY(0.45) - (this.getY() + 0.22);
        double dz = entity.getZ() - this.getZ();
        return dx * dx + dy * dy + dz * dz;
    }

    private void detonate(ServerLevel level) {
        if (this.detonated) {
            return;
        }
        this.detonated = true;

        double x = this.getX();
        double y = this.getY() + 0.22;
        double z = this.getZ();

        DamageSource explosionSource = new DamageSource(
                level.damageSources().damageTypes.getHolderOrThrow(ModDamageTypes.HOMING_APPLE),
                this,
                null,
                new Vec3(x, y, z)
        );

        // ZERO block destruction (ExplosionInteraction.NONE) & custom controlled damage
        level.explode(
                this,
                explosionSource,
                NO_BLOCK_OR_VANILLA_DAMAGE,
                x, y, z,
                2.0F,
                false,
                Level.ExplosionInteraction.NONE
        );

        float baseDamage = SpitewoodConfig.HOMING_APPLE_DAMAGE.get().floatValue();
        AABB blastBox = new AABB(
                x - EXPLOSION_RADIUS, y - EXPLOSION_RADIUS, z - EXPLOSION_RADIUS,
                x + EXPLOSION_RADIUS, y + EXPLOSION_RADIUS, z + EXPLOSION_RADIUS
        );
        List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class, blastBox, HomingAppleEntity::isValidTarget);
        for (LivingEntity victim : victims) {
            double dx = victim.getX() - x;
            double dy = victim.getY(0.5) - y;
            double dz = victim.getZ() - z;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist > EXPLOSION_RADIUS) {
                continue;
            }

            float falloff = dist <= 1.2 ? 1.0F : (float) Mth.lerp((dist - 1.2) / (EXPLOSION_RADIUS - 1.2), 1.0, 0.5);
            boolean blocked = victim.isDamageSourceBlocked(explosionSource);
            boolean didHurt = victim.hurt(explosionSource, baseDamage * falloff);
            double kbScale = TrapSentinelHelper.getKnockbackMultiplier(victim);
            if (didHurt && !blocked && kbScale > 0.0) {
                double horiz = Math.sqrt(dx * dx + dz * dz);
                double kx = horiz > 1.0E-4 ? dx / horiz : 0.0;
                double kz = horiz > 1.0E-4 ? dz / horiz : 0.0;
                double kb = 0.65 * falloff * kbScale;
                Vec3 cur = victim.getDeltaMovement();
                victim.setDeltaMovement(cur.x + kx * kb, Math.max(cur.y, 0.34 * falloff * kbScale), cur.z + kz * kb);
                victim.hasImpulse = true;
                victim.hurtMarked = true;
            }
        }

        level.sendParticles(ParticleTypes.EXPLOSION, x, y, z, 2, 0.25, 0.25, 0.25, 0.0);
        level.sendParticles(ParticleTypes.FLAME, x, y, z, 14, 0.35, 0.3, 0.35, 0.14);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y, z, 10, 0.35, 0.25, 0.35, 0.06);

        this.discard();
    }

    @Nullable
    private LivingEntity acquireOrValidateTarget(ServerLevel level) {
        LivingEntity current = null;
        if (this.targetUuid != null) {
            Entity e = level.getEntity(this.targetUuid);
            if (e instanceof LivingEntity living && isValidTarget(living)
                    && living.distanceToSqr(this) <= TARGET_SEARCH_RANGE * TARGET_SEARCH_RANGE) {
                current = living;
            }
        }

        this.retargetTicker++;
        if (current != null && (this.retargetTicker % 6) != 0) {
            return current;
        }

        AABB searchBox = this.getBoundingBox().inflate(TARGET_SEARCH_RANGE);
        double maxSq = TARGET_SEARCH_RANGE * TARGET_SEARCH_RANGE;
        List<LivingEntity> candidates = level.getEntitiesOfClass(
                LivingEntity.class,
                searchBox,
                e -> isValidTarget(e) && e.distanceToSqr(this) <= maxSq
        );
        LivingEntity nearest = null;
        double nearestDistSq = Double.MAX_VALUE;
        for (LivingEntity candidate : candidates) {
            double distSq = candidate.distanceToSqr(this);
            if (distSq < nearestDistSq) {
                nearestDistSq = distSq;
                nearest = candidate;
            }
        }

        this.targetUuid = nearest != null ? nearest.getUUID() : null;
        return nearest;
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

    public int getFuseTicks() {
        return this.entityData.get(DATA_FUSE_TICKS);
    }

    public int getMaxFuseTicks() {
        return this.entityData.get(DATA_MAX_FUSE_TICKS);
    }

    private float getSyncedRollAngle() {
        return this.entityData.get(DATA_ROLL_ANGLE);
    }

    public float getFuseProgress(float partialTick) {
        int maxFuse = Math.max(1, this.getMaxFuseTicks());
        float ticks = Mth.lerp(partialTick, (float) this.prevFuseTicks, (float) this.clientFuseTicks);
        return Mth.clamp(ticks / (float) maxFuse, 0.0F, 1.0F);
    }

    public float getRollAngle(float partialTick) {
        return Mth.lerp(partialTick, this.prevRollAngle, this.clientRollAngle);
    }

    public boolean isFlashing(float partialTick) {
        float progress = this.getFuseProgress(partialTick);
        if (progress < 0.35F) {
            return false;
        }
        float ticks = Mth.lerp(partialTick, (float) this.prevFuseTicks, (float) this.clientFuseTicks);
        int period = progress >= 0.80F ? 3 : (progress >= 0.60F ? 5 : 8);
        return ((int) ticks % period) < Math.max(1, period / 2);
    }

    // -------------------------------------------------------------------------
    // NBT Persistence
    // -------------------------------------------------------------------------

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("FuseTicks", this.getFuseTicks());
        tag.putInt("MaxFuseTicks", this.getMaxFuseTicks());
        tag.putFloat("RollAngle", this.getSyncedRollAngle());
        tag.putInt("StunTicks", this.stunTicks);
        if (this.targetUuid != null) {
            tag.putUUID("Target", this.targetUuid);
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        int fuse = tag.getInt("FuseTicks");
        int maxFuse = tag.contains("MaxFuseTicks") ? Math.max(1, tag.getInt("MaxFuseTicks")) : 90;
        float roll = tag.getFloat("RollAngle");
        this.entityData.set(DATA_FUSE_TICKS, fuse);
        this.entityData.set(DATA_MAX_FUSE_TICKS, maxFuse);
        this.entityData.set(DATA_ROLL_ANGLE, roll);
        this.clientFuseTicks = fuse;
        this.prevFuseTicks = fuse;
        this.clientRollAngle = roll;
        this.prevRollAngle = roll;
        this.stunTicks = tag.getInt("StunTicks");
        this.targetUuid = tag.hasUUID("Target") ? tag.getUUID("Target") : null;
    }
}
