package com.can.spitewood.entity;

import com.can.spitewood.blockentity.AmbushTreeBlockEntity;
import com.can.spitewood.config.SpitewoodConfig;
import com.can.spitewood.registry.ModBlocks;
import com.can.spitewood.registry.ModDamageTypes;
import com.can.spitewood.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * High-velocity wooden splinter dart fired by {@link AmbushTreeBlockEntity}.
 * <p>
 * Blockable by a Shield — blocking forces a 50-tick (configurable) reload cooldown on the
 * firing Ambush Tree via {@link AmbushTreeBlockEntity#onShieldBlocked()}.
 */
public class SplinterProjectile extends ThrowableProjectile {
    public static final double SPLINTER_GRAVITY = 0.008;
    private static final int MAX_LIFE_TICKS = 100;

    @Nullable
    private BlockPos sourceTreePos;
    private int lifeTicks = 0;

    public SplinterProjectile(EntityType<? extends SplinterProjectile> type, Level level) {
        super(type, level);
    }

    public SplinterProjectile(Level level, double x, double y, double z, @Nullable BlockPos sourceTreePos) {
        super(ModEntities.SPLINTER_PROJECTILE.get(), x, y, z, level);
        this.sourceTreePos = sourceTreePos != null ? sourceTreePos.immutable() : null;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected double getDefaultGravity() {
        return SPLINTER_GRAVITY;
    }

    @Override
    public void tick() {
        super.tick();
        this.lifeTicks++;

        if (!this.level().isClientSide && this.lifeTicks > MAX_LIFE_TICKS) {
            this.discard();
            return;
        }

        if (this.level().isClientSide && (this.lifeTicks & 1) == 0) {
            Vec3 vel = this.getDeltaMovement();
            this.level().addParticle(ParticleTypes.CRIT,
                    this.getX(), this.getY(), this.getZ(),
                    -vel.x * 0.08, -vel.y * 0.08, -vel.z * 0.08);
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (this.level().isClientSide) {
            return;
        }

        Entity hitEntity = result.getEntity();
        Vec3 vel = this.getDeltaMovement();
        Vec3 incomingPos = vel.lengthSqr() > 1.0E-5
                ? this.position().subtract(vel.normalize().scale(2.0))
                : this.position();

        DamageSource source = new DamageSource(
                this.level().damageSources().damageTypes.getHolderOrThrow(ModDamageTypes.SPLINTER),
                this,
                null,
                incomingPos
        );

        float damage = SpitewoodConfig.AMBUSH_SPLINTER_DAMAGE.get().floatValue();

        if (hitEntity instanceof LivingEntity living) {
            boolean blockedByShield = living.isDamageSourceBlocked(source);
            boolean didHurt = living.hurt(source, damage);

            if (blockedByShield) {
                notifySourceTreeShieldBlocked();
                if (this.level() instanceof ServerLevel serverLevel) {
                    serverLevel.sendParticles(ParticleTypes.CRIT,
                            this.getX(), this.getY(), this.getZ(),
                            6, 0.15, 0.15, 0.15, 0.12);
                }
            } else if (didHurt) {
                this.level().playSound(null, this.blockPosition(), SoundEvents.ARROW_HIT,
                        SoundSource.NEUTRAL, 0.85F, 1.15F + this.random.nextFloat() * 0.15F);
                spawnWoodChips();
            }
        } else {
            hitEntity.hurt(source, damage);
            spawnWoodChips();
        }

        this.discard();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        BlockPos hitPos = result.getBlockPos();
        // Guard against grazing our own tree trunk column immediately upon firing
        if (this.lifeTicks <= 2 && this.sourceTreePos != null
                && hitPos.getX() == this.sourceTreePos.getX()
                && hitPos.getZ() == this.sourceTreePos.getZ()
                && Math.abs(hitPos.getY() - this.sourceTreePos.getY()) <= 1) {
            return;
        }

        BlockState hitState = this.level().getBlockState(hitPos);
        // Allow splinters to punch through Spitewood canopy leaves cleanly during ambushes/alarms
        if (hitState.is(ModBlocks.SPITEWOOD_LEAVES.get())) {
            if (this.level() instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, hitState),
                        this.getX(), this.getY(), this.getZ(),
                        2, 0.1, 0.1, 0.1, 0.04);
            }
            return;
        }

        super.onHitBlock(result);
        if (!this.level().isClientSide) {
            this.level().playSound(null, hitPos, SoundEvents.WOOD_HIT,
                    SoundSource.BLOCKS, 0.75F, 1.25F);
            spawnWoodChips();
            this.discard();
        }
    }

    private void notifySourceTreeShieldBlocked() {
        if (this.sourceTreePos != null && this.level() instanceof ServerLevel serverLevel
                && serverLevel.isLoaded(this.sourceTreePos)) {
            BlockEntity be = serverLevel.getBlockEntity(this.sourceTreePos);
            if (be instanceof AmbushTreeBlockEntity ambush) {
                ambush.onShieldBlocked();
            }
        }
    }

    private void spawnWoodChips() {
        if (this.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(
                    new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.SPITEWOOD_LOG.get().defaultBlockState()),
                    this.getX(), this.getY(), this.getZ(),
                    5, 0.1, 0.1, 0.1, 0.08
            );
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("LifeTicks", this.lifeTicks);
        if (this.sourceTreePos != null) {
            tag.putInt("TreeX", this.sourceTreePos.getX());
            tag.putInt("TreeY", this.sourceTreePos.getY());
            tag.putInt("TreeZ", this.sourceTreePos.getZ());
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.lifeTicks = tag.getInt("LifeTicks");
        if (tag.contains("TreeX") && tag.contains("TreeY") && tag.contains("TreeZ")) {
            this.sourceTreePos = new BlockPos(tag.getInt("TreeX"), tag.getInt("TreeY"), tag.getInt("TreeZ"));
        } else {
            this.sourceTreePos = null;
        }
    }
}
