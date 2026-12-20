package com.can.spitewood.entity;

import com.can.spitewood.block.TrapSentinelHelper;
import com.can.spitewood.config.SpitewoodConfig;
import com.can.spitewood.registry.ModBlocks;
import com.can.spitewood.registry.ModMobEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.List;

/**
 * Chunky wooden-carapace rhino beetle inhabiting Spitewood and Ancient Spitewood forests.
 * <p>
 * Immune to forest ground traps and specialized in knocking targets into hazards with a
 * telegraphed wooden click-clack horn-bump charge. Blocking its charge (or bite) with a Shield
 * flips it onto its back in a 40-tick STUNNED state. Uses crisp dry wood clacks rather than
 * insect noises.
 */
public class CinderBeetleEntity extends Monster {
    private static final int STATE_NORMAL = 0;
    private static final int STATE_WINDUP = 1;
    private static final int STATE_CHARGING = 2;
    private static final int STATE_STUNNED = 3;

    private static final int WINDUP_TICKS = 12;
    private static final int CHARGE_DURATION_TICKS = 10;
    private static final int CHARGE_COOLDOWN_TICKS = 55;
    private static final int STUN_DURATION_TICKS = 40;

    private static final double CHARGE_MIN_DIST_SQ = 1.8 * 1.8;
    private static final double CHARGE_MAX_DIST_SQ = 5.5 * 5.5;
    private static final double CHARGE_SPEED = 0.68;
    private static final double CHARGE_KNOCKBACK_HORIZ = 1.15;
    private static final double CHARGE_KNOCKBACK_Y = 0.28;

    private static final EntityDataAccessor<Integer> DATA_COMBAT_STATE =
            SynchedEntityData.defineId(CinderBeetleEntity.class, EntityDataSerializers.INT);

    private int chargeCooldown = 25;
    private int stunTicksRemaining = 0;
    private boolean configuredAttributesApplied = false;

    // Interpolated animation progress (read by CinderBeetleRenderer)
    private float chargeAnimProgress = 0.0F;
    private float prevChargeAnimProgress = 0.0F;
    private float stunRollProgress = 0.0F;
    private float prevStunRollProgress = 0.0F;

    public CinderBeetleEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 4;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 10.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.27D)
                .add(Attributes.ATTACK_DAMAGE, 3.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.35D)
                .add(Attributes.FOLLOW_RANGE, 16.0D);
    }

    /**
     * Allows spawns on dirt, moss, or podzol under shady canopies (day or night, brightness {@code <= 11})
     * whenever difficulty is not Peaceful.
     */
    public static boolean checkCinderBeetleSpawnRules(
            EntityType<CinderBeetleEntity> type,
            ServerLevelAccessor level,
            MobSpawnType spawnType,
            BlockPos pos,
            RandomSource random
    ) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            return false;
        }
        BlockState below = level.getBlockState(pos.below());
        boolean validGround = below.is(BlockTags.DIRT)
                || below.is(Blocks.MOSS_BLOCK)
                || below.is(Blocks.PODZOL);
        if (!validGround) {
            return false;
        }
        if (level.getMaxLocalRawBrightness(pos) > 11) {
            return false;
        }
        return checkMobSpawnRules(type, level, spawnType, pos, random);
    }

    public static boolean isValidCombatTarget(LivingEntity entity) {
        if (!entity.isAlive() || entity.isRemoved() || entity.isSpectator()) {
            return false;
        }
        if (entity instanceof Player player && player.isCreative()) {
            return false;
        }
        return !(entity instanceof CinderBeetleEntity);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_COMBAT_STATE, STATE_NORMAL);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new CinderBeetleChargeGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15D, false) {
            @Override
            public boolean canUse() {
                return !CinderBeetleEntity.this.isBusyOrStunned() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return !CinderBeetleEntity.this.isBusyOrStunned() && super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 0.85D) {
            @Override
            public boolean canUse() {
                return !CinderBeetleEntity.this.isBusyOrStunned() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return !CinderBeetleEntity.this.isBusyOrStunned() && super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8.0F) {
            @Override
            public boolean canUse() {
                return !CinderBeetleEntity.this.isStunned() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return !CinderBeetleEntity.this.isStunned() && super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(5, new RandomLookAroundGoal(this) {
            @Override
            public boolean canUse() {
                return !CinderBeetleEntity.this.isStunned() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return !CinderBeetleEntity.this.isStunned() && super.canContinueToUse();
            }
        });

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(
            ServerLevelAccessor level,
            DifficultyInstance difficulty,
            MobSpawnType spawnType,
            @Nullable SpawnGroupData spawnGroupData
    ) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, spawnType, spawnGroupData);
        this.applyConfiguredAttributes(true);
        return data;
    }

    private void applyConfiguredAttributes(boolean healToMax) {
        this.configuredAttributesApplied = true;

        double configuredHealth = SpitewoodConfig.CINDER_BEETLE_HEALTH.get();
        AttributeInstance maxHealthAttr = this.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealthAttr != null && Math.abs(maxHealthAttr.getBaseValue() - configuredHealth) > 1.0E-4) {
            boolean wasFull = this.getHealth() >= this.getMaxHealth() - 0.05F;
            maxHealthAttr.setBaseValue(configuredHealth);
            if (healToMax || wasFull) {
                this.setHealth((float) configuredHealth);
            } else if (this.getHealth() > (float) configuredHealth) {
                this.setHealth((float) configuredHealth);
            }
        }

        double configuredDamage = SpitewoodConfig.CINDER_BEETLE_DAMAGE.get();
        AttributeInstance damageAttr = this.getAttribute(Attributes.ATTACK_DAMAGE);
        if (damageAttr != null && Math.abs(damageAttr.getBaseValue() - configuredDamage) > 1.0E-4) {
            damageAttr.setBaseValue(configuredDamage);
        }
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        if (target instanceof CinderBeetleEntity) {
            return;
        }
        super.setTarget(target);
    }

    @Override
    public void tick() {
        super.tick();
        this.updateAnimationProgress();
    }

    private void updateAnimationProgress() {
        this.prevChargeAnimProgress = this.chargeAnimProgress;
        this.prevStunRollProgress = this.stunRollProgress;

        int state = this.getCombatState();
        if (state == STATE_WINDUP) {
            this.chargeAnimProgress = Math.min(0.75F, this.chargeAnimProgress + 0.075F);
        } else if (state == STATE_CHARGING) {
            this.chargeAnimProgress = Mth.lerp(0.55F, this.chargeAnimProgress, 1.0F);
        } else {
            this.chargeAnimProgress = Mth.lerp(0.32F, this.chargeAnimProgress, 0.0F);
            if (this.chargeAnimProgress < 0.01F) {
                this.chargeAnimProgress = 0.0F;
            }
        }

        if (state == STATE_STUNNED) {
            this.stunRollProgress = Math.min(1.0F, this.stunRollProgress + 0.22F);
        } else {
            this.stunRollProgress = Math.max(0.0F, this.stunRollProgress - 0.20F);
        }
    }

    @Override
    protected void customServerAiStep() {
        if (!this.configuredAttributesApplied) {
            this.applyConfiguredAttributes(false);
        }

        if (this.chargeCooldown > 0 && !this.isWindingUp() && !this.isCharging()) {
            this.chargeCooldown--;
        }

        if (this.stunTicksRemaining > 0) {
            this.stunTicksRemaining--;
            this.getNavigation().stop();
            Vec3 vel = this.getDeltaMovement();
            this.setDeltaMovement(vel.x * 0.72, vel.y, vel.z * 0.72);

            if ((this.stunTicksRemaining % 8) == 0 && this.level() instanceof ServerLevel serverLevel) {
                this.playSound(SoundEvents.BAMBOO_WOOD_STEP, 0.4F, 1.25F + this.random.nextFloat() * 0.2F);
                serverLevel.sendParticles(
                        ParticleTypes.CRIT,
                        this.getX(), this.getY() + 0.55, this.getZ(),
                        2, 0.2, 0.1, 0.2, 0.04
                );
            }

            if (this.stunTicksRemaining <= 0) {
                this.setCombatState(STATE_NORMAL);
                this.chargeCooldown = Math.max(this.chargeCooldown, 45);
                this.playSound(SoundEvents.WOOD_HIT, 0.7F, 1.05F);
            }
            return;
        } else if (this.getCombatState() == STATE_STUNNED) {
            this.setCombatState(STATE_NORMAL);
        }

        super.customServerAiStep();
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        if (this.isStunned()) {
            return false;
        }

        float damage = SpitewoodConfig.CINDER_BEETLE_DAMAGE.get().floatValue();
        DamageSource attackSource = this.damageSources().mobAttack(this);

        if (target instanceof LivingEntity living) {
            boolean blockedByShield = living.isDamageSourceBlocked(attackSource);
            boolean hurt = living.hurt(attackSource, damage);

            if (blockedByShield) {
                this.onBlockedByShield(this.getX() - living.getX(), this.getZ() - living.getZ());
                return false;
            }

            if (hurt) {
                double kbScale = TrapSentinelHelper.getKnockbackMultiplier(living);
                if (kbScale > 0.0) {
                    double dx = living.getX() - this.getX();
                    double dz = living.getZ() - this.getZ();
                    double horiz = Math.sqrt(dx * dx + dz * dz);
                    if (horiz > 1.0E-4) {
                        living.setDeltaMovement(
                                living.getDeltaMovement().add(
                                        (dx / horiz) * 0.45 * kbScale,
                                        0.16 * kbScale,
                                        (dz / horiz) * 0.45 * kbScale
                                )
                        );
                        living.hasImpulse = true;
                        living.hurtMarked = true;
                    }
                }
                this.playSound(SoundEvents.WOOD_HIT, 0.85F, 0.9F);
            }
            return hurt;
        }

        return target.hurt(attackSource, damage);
    }

    private void onBlockedByShield(double pushBackX, double pushBackZ) {
        double horiz = Math.sqrt(pushBackX * pushBackX + pushBackZ * pushBackZ);
        double bx = horiz > 1.0E-4 ? pushBackX / horiz : -Mth.sin(this.getYRot() * Mth.DEG_TO_RAD);
        double bz = horiz > 1.0E-4 ? pushBackZ / horiz : Mth.cos(this.getYRot() * Mth.DEG_TO_RAD);

        this.enterStunnedState(STUN_DURATION_TICKS, bx, bz);

        this.level().playSound(null, this.blockPosition(), SoundEvents.WOOD_BREAK,
                SoundSource.HOSTILE, 0.85F, 1.15F);

        if (this.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(
                    ParticleTypes.CRIT,
                    this.getX(), this.getY() + 0.4, this.getZ(),
                    8, 0.25, 0.2, 0.25, 0.12
            );
            serverLevel.sendParticles(
                    new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.CINDERBARK_LOG.get().defaultBlockState()),
                    this.getX(), this.getY() + 0.35, this.getZ(),
                    6, 0.2, 0.15, 0.2, 0.06
            );
        }
    }

    public void enterStunnedState(int ticks, double bounceDirX, double bounceDirZ) {
        this.stunTicksRemaining = ticks;
        this.setCombatState(STATE_STUNNED);
        this.chargeCooldown = CHARGE_COOLDOWN_TICKS;
        this.getNavigation().stop();
        this.setDeltaMovement(bounceDirX * 0.34, 0.26, bounceDirZ * 0.34);
        this.hasImpulse = true;
        this.hurtMarked = true;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean damaged = super.hurt(source, amount);
        if (damaged && !this.level().isClientSide && this.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(
                    new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.CINDERBARK_LOG.get().defaultBlockState()),
                    this.getX(), this.getY() + 0.3, this.getZ(),
                    5, 0.2, 0.15, 0.2, 0.05
            );
        }
        return damaged;
    }

    // -------------------------------------------------------------------------
    // Non-Phobic Dry Wood Sound Profile
    // -------------------------------------------------------------------------

    @Nullable
    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.WOOD_HIT;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        this.playSound(SoundEvents.BAMBOO_WOOD_STEP, 0.35F, 0.9F + this.random.nextFloat() * 0.2F);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource damageSource) {
        return SoundEvents.WOOD_BREAK;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.TURTLE_EGG_CRACK;
    }

    @Override
    protected float getSoundVolume() {
        return 0.65F;
    }

    @Override
    public float getVoicePitch() {
        return 0.8F + this.random.nextFloat() * 0.25F;
    }

    // -------------------------------------------------------------------------
    // Synced Renderer Getters (Exact Contract with CinderBeetleRenderer)
    // -------------------------------------------------------------------------

    private int getCombatState() {
        return this.entityData.get(DATA_COMBAT_STATE);
    }

    private void setCombatState(int state) {
        this.entityData.set(DATA_COMBAT_STATE, state);
    }

    private boolean isBusyOrStunned() {
        return this.getCombatState() != STATE_NORMAL || this.stunTicksRemaining > 0;
    }

    public boolean isWindingUp() {
        return this.getCombatState() == STATE_WINDUP;
    }

    public boolean isCharging() {
        return this.getCombatState() == STATE_CHARGING;
    }

    public boolean isStunned() {
        return this.getCombatState() == STATE_STUNNED;
    }

    public float getChargeAnimProgress(float partialTick) {
        return Mth.clamp(Mth.lerp(partialTick, this.prevChargeAnimProgress, this.chargeAnimProgress), 0.0F, 1.0F);
    }

    public float getStunRollProgress(float partialTick) {
        return Mth.clamp(Mth.lerp(partialTick, this.prevStunRollProgress, this.stunRollProgress), 0.0F, 1.0F);
    }

    // -------------------------------------------------------------------------
    // NBT Persistence
    // -------------------------------------------------------------------------

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("ChargeCooldown", this.chargeCooldown);
        tag.putInt("StunTicks", this.stunTicksRemaining);
        tag.putBoolean("ConfigApplied", this.configuredAttributesApplied);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.chargeCooldown = Math.max(0, tag.getInt("ChargeCooldown"));
        this.stunTicksRemaining = Math.max(0, tag.getInt("StunTicks"));
        this.configuredAttributesApplied = tag.getBoolean("ConfigApplied");
        if (this.stunTicksRemaining > 0) {
            this.setCombatState(STATE_STUNNED);
        } else {
            this.setCombatState(STATE_NORMAL);
        }
    }

    // -------------------------------------------------------------------------
    // Horn-Bump Charge Goal
    // -------------------------------------------------------------------------

    private static final class CinderBeetleChargeGoal extends Goal {
        private final CinderBeetleEntity beetle;
        private int phaseTicks = 0;
        private boolean chargingPhase = false;
        private double chargeDirX = 0.0;
        private double chargeDirZ = 1.0;

        private CinderBeetleChargeGoal(CinderBeetleEntity beetle) {
            this.beetle = beetle;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (this.beetle.isStunned() || this.beetle.chargeCooldown > 0 || !this.beetle.onGround()) {
                return false;
            }
            LivingEntity target = this.beetle.getTarget();
            if (target == null || !isValidCombatTarget(target)) {
                return false;
            }
            if (this.beetle.hasEffect(ModMobEffects.SENTINEL) && !(target instanceof Enemy)) {
                return false;
            }
            double distSq = this.beetle.distanceToSqr(target);
            if (distSq < CHARGE_MIN_DIST_SQ || distSq > CHARGE_MAX_DIST_SQ) {
                return false;
            }
            return Math.abs(target.getY() - this.beetle.getY()) <= 2.2
                    && this.beetle.getSensing().hasLineOfSight(target);
        }

        @Override
        public boolean canContinueToUse() {
            if (this.beetle.isStunned()) {
                return false;
            }
            if (!this.chargingPhase) {
                LivingEntity target = this.beetle.getTarget();
                if (target == null || !isValidCombatTarget(target)) {
                    return false;
                }
                if (this.beetle.hasEffect(ModMobEffects.SENTINEL) && !(target instanceof Enemy)) {
                    return false;
                }
                return this.phaseTicks <= WINDUP_TICKS;
            }
            return this.phaseTicks < CHARGE_DURATION_TICKS;
        }

        @Override
        public void start() {
            this.phaseTicks = 0;
            this.chargingPhase = false;
            this.beetle.setCombatState(STATE_WINDUP);
            this.beetle.getNavigation().stop();
            this.lockDirectionTowardTarget();
        }

        @Override
        public void stop() {
            if (!this.beetle.isStunned()) {
                this.beetle.setCombatState(STATE_NORMAL);
            }
            this.beetle.chargeCooldown = CHARGE_COOLDOWN_TICKS;
            this.chargingPhase = false;
            this.phaseTicks = 0;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            this.phaseTicks++;

            if (!this.chargingPhase) {
                this.tickWindup();
            } else {
                this.tickCharge();
            }
        }

        private void tickWindup() {
            this.beetle.getNavigation().stop();
            Vec3 vel = this.beetle.getDeltaMovement();
            this.beetle.setDeltaMovement(vel.x * 0.4, vel.y, vel.z * 0.4);

            this.lockDirectionTowardTarget();

            // Crisp wooden click-clack telegraph during 12-tick windup
            if (this.phaseTicks == 1) {
                this.beetle.playSound(SoundEvents.WOODEN_PRESSURE_PLATE_CLICK_ON, 0.9F, 1.1F);
                this.beetle.playSound(SoundEvents.WOOD_HIT, 0.75F, 1.35F);
            } else if (this.phaseTicks == 5) {
                this.beetle.playSound(SoundEvents.WOODEN_BUTTON_CLICK_ON, 0.85F, 1.3F);
            } else if (this.phaseTicks == 9) {
                this.beetle.playSound(SoundEvents.WOODEN_PRESSURE_PLATE_CLICK_ON, 0.95F, 1.55F);
            }

            if ((this.phaseTicks % 3) == 0 && this.beetle.level() instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(
                        new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.CINDERBARK_LOG.get().defaultBlockState()),
                        this.beetle.getX(), this.beetle.getY() + 0.15, this.beetle.getZ(),
                        3, 0.2, 0.05, 0.2, 0.04
                );
            }

            if (this.phaseTicks >= WINDUP_TICKS) {
                this.chargingPhase = true;
                this.phaseTicks = 0;
                this.beetle.setCombatState(STATE_CHARGING);
                this.beetle.playSound(SoundEvents.BAMBOO_WOOD_TRAPDOOR_OPEN, 0.95F, 0.75F);
                this.beetle.playSound(SoundEvents.WOOD_BREAK, 0.7F, 0.85F);
            }
        }

        private void tickCharge() {
            float yaw = (float) (Mth.atan2(this.chargeDirZ, this.chargeDirX) * Mth.RAD_TO_DEG) - 90.0F;
            this.beetle.setYRot(yaw);
            this.beetle.yBodyRot = yaw;
            this.beetle.yHeadRot = yaw;

            Vec3 cur = this.beetle.getDeltaMovement();
            this.beetle.setDeltaMovement(
                    this.chargeDirX * CHARGE_SPEED,
                    Math.min(cur.y, 0.05),
                    this.chargeDirZ * CHARGE_SPEED
            );
            this.beetle.hasImpulse = true;

            if (this.beetle.level() instanceof ServerLevel serverLevel && (this.phaseTicks & 1) == 0) {
                serverLevel.sendParticles(
                        ParticleTypes.CAMPFIRE_COSY_SMOKE,
                        this.beetle.getX() - this.chargeDirX * 0.35,
                        this.beetle.getY() + 0.1,
                        this.beetle.getZ() - this.chargeDirZ * 0.35,
                        1, 0.08, 0.04, 0.08, 0.01
                );
            }

            // Check horn-bump contact against valid living targets
            boolean isSentinel = this.beetle.hasEffect(ModMobEffects.SENTINEL);
            AABB hitBox = this.beetle.getBoundingBox().inflate(0.35, 0.2, 0.35);
            List<LivingEntity> hitTargets = this.beetle.level().getEntitiesOfClass(
                    LivingEntity.class,
                    hitBox,
                    e -> e != this.beetle
                            && isValidCombatTarget(e)
                            && (!isSentinel || e instanceof Enemy)
            );

            if (!hitTargets.isEmpty()) {
                LivingEntity preferred = this.beetle.getTarget();
                LivingEntity victim = (preferred != null && hitTargets.contains(preferred))
                        ? preferred
                        : hitTargets.get(0);
                this.resolveChargeImpact(victim);
                this.phaseTicks = CHARGE_DURATION_TICKS;
                return;
            }

            if (this.beetle.horizontalCollision) {
                this.beetle.playSound(SoundEvents.WOOD_HIT, 0.9F, 0.8F);
                this.phaseTicks = CHARGE_DURATION_TICKS;
            }
        }

        private void resolveChargeImpact(LivingEntity victim) {
            float damage = SpitewoodConfig.CINDER_BEETLE_DAMAGE.get().floatValue();
            DamageSource attackSource = this.beetle.damageSources().mobAttack(this.beetle);

            boolean blockedByShield = victim.isDamageSourceBlocked(attackSource);
            boolean didHurt = victim.hurt(attackSource, damage);

            if (blockedByShield) {
                this.beetle.onBlockedByShield(-this.chargeDirX, -this.chargeDirZ);
                return;
            }
            if (!didHurt) {
                return;
            }

            // Heavy horizontal horn-bump knockback to shove targets into forest traps (respecting knockback resistance & Unsteady)
            double kbScale = TrapSentinelHelper.getKnockbackMultiplier(victim);
            if (kbScale > 0.0) {
                victim.setDeltaMovement(
                        this.chargeDirX * CHARGE_KNOCKBACK_HORIZ * kbScale,
                        CHARGE_KNOCKBACK_Y * kbScale,
                        this.chargeDirZ * CHARGE_KNOCKBACK_HORIZ * kbScale
                );
                victim.hasImpulse = true;
                victim.hurtMarked = true;
            }

            this.beetle.level().playSound(null, victim.blockPosition(), SoundEvents.WOOD_BREAK,
                    SoundSource.HOSTILE, 1.0F, 0.85F);
            this.beetle.level().playSound(null, victim.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK,
                    SoundSource.HOSTILE, 0.95F, 1.1F);

            if (this.beetle.level() instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(
                        ParticleTypes.CRIT,
                        victim.getX(), victim.getY() + 0.7, victim.getZ(),
                        8, 0.25, 0.25, 0.25, 0.14
                );
                serverLevel.sendParticles(
                        ParticleTypes.CLOUD,
                        victim.getX(), victim.getY() + 0.4, victim.getZ(),
                        5, 0.2, 0.1, 0.2, 0.06
                );
            }
        }

        private void lockDirectionTowardTarget() {
            LivingEntity target = this.beetle.getTarget();
            if (target == null) {
                return;
            }
            this.beetle.getLookControl().setLookAt(target, 35.0F, 35.0F);
            double dx = target.getX() - this.beetle.getX();
            double dz = target.getZ() - this.beetle.getZ();
            double horiz = Math.sqrt(dx * dx + dz * dz);
            if (horiz > 1.0E-4) {
                this.chargeDirX = dx / horiz;
                this.chargeDirZ = dz / horiz;
                float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
                this.beetle.setYRot(yaw);
                this.beetle.yBodyRot = yaw;
                this.beetle.yHeadRot = yaw;
            }
        }
    }
}
