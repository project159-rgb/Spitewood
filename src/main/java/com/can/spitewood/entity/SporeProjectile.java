package com.can.spitewood.entity;

import com.can.spitewood.config.SpitewoodConfig;
import com.can.spitewood.registry.ModDamageTypes;
import com.can.spitewood.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Toxic spore globule fired by {@link com.can.spitewood.blockentity.SpitterBloomBlockEntity}.
 * <p>
 * Applies Poison I (4s) + Slowness II (3s) on hit, and is cleanly blockable by a Shield.
 */
public class SporeProjectile extends ThrowableProjectile {
    private static final double SPORE_GRAVITY = 0.025;
    private static final int MAX_LIFE_TICKS = 80;
    private static final int POISON_DURATION_TICKS = 80;    // 4 seconds
    private static final int SLOWNESS_DURATION_TICKS = 60;  // 3 seconds

    private int lifeTicks = 0;
    private boolean sentinelFriendly = false;

    public SporeProjectile(EntityType<? extends SporeProjectile> type, Level level) {
        super(type, level);
    }

    public SporeProjectile(Level level, double x, double y, double z) {
        super(ModEntities.SPORE_PROJECTILE.get(), x, y, z, level);
    }

    public void setSentinelFriendly(boolean sentinelFriendly) {
        this.sentinelFriendly = sentinelFriendly;
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        if (this.sentinelFriendly && entity instanceof LivingEntity living && !(living instanceof Enemy)) {
            return false;
        }
        return super.canHitEntity(entity);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected double getDefaultGravity() {
        return SPORE_GRAVITY;
    }

    @Override
    public void tick() {
        super.tick();
        this.lifeTicks++;

        if (!this.level().isClientSide && this.lifeTicks > MAX_LIFE_TICKS) {
            this.discard();
            return;
        }

        if (this.level().isClientSide) {
            this.level().addParticle(ParticleTypes.SPORE_BLOSSOM_AIR,
                    this.getX(), this.getY(), this.getZ(),
                    0.0, 0.01, 0.0);
            if ((this.lifeTicks & 1) == 0) {
                this.level().addParticle(ParticleTypes.ITEM_SLIME,
                        this.getX(), this.getY(), this.getZ(),
                        0.0, 0.0, 0.0);
            }
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (this.level().isClientSide) {
            return;
        }

        Vec3 vel = this.getDeltaMovement();
        Vec3 incomingPos = vel.lengthSqr() > 1.0E-5
                ? this.position().subtract(vel.normalize().scale(2.0))
                : this.position();

        DamageSource source = new DamageSource(
                this.level().damageSources().damageTypes.getHolderOrThrow(ModDamageTypes.SPORE),
                this,
                null,
                incomingPos
        );

        float damage = SpitewoodConfig.SPITTER_DAMAGE.get().floatValue();

        if (result.getEntity() instanceof LivingEntity living) {
            boolean blockedByShield = living.isDamageSourceBlocked(source);
            boolean didHurt = living.hurt(source, damage);

            if (blockedByShield) {
                this.level().playSound(null, this.blockPosition(), SoundEvents.SLIME_SQUISH_SMALL,
                        SoundSource.NEUTRAL, 0.7F, 1.3F);
            } else if (didHurt) {
                living.addEffect(new MobEffectInstance(MobEffects.POISON, POISON_DURATION_TICKS, 0));
                living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOWNESS_DURATION_TICKS, 1));
                this.level().playSound(null, this.blockPosition(), SoundEvents.SLIME_SQUISH,
                        SoundSource.NEUTRAL, 0.9F, 1.15F);
            }
        } else {
            result.getEntity().hurt(source, damage);
        }

        spawnSporeSplash();
        this.discard();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (!this.level().isClientSide) {
            this.level().playSound(null, result.getBlockPos(), SoundEvents.SLIME_SQUISH,
                    SoundSource.BLOCKS, 0.8F, 1.1F);
            spawnSporeSplash();
            this.discard();
        }
    }

    private void spawnSporeSplash() {
        if (this.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.SNEEZE,
                    this.getX(), this.getY(), this.getZ(),
                    8, 0.18, 0.18, 0.18, 0.04);
            serverLevel.sendParticles(ParticleTypes.ITEM_SLIME,
                    this.getX(), this.getY(), this.getZ(),
                    6, 0.15, 0.15, 0.15, 0.05);
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("LifeTicks", this.lifeTicks);
        tag.putBoolean("SentinelFriendly", this.sentinelFriendly);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.lifeTicks = tag.getInt("LifeTicks");
        this.sentinelFriendly = tag.getBoolean("SentinelFriendly");
    }
}
