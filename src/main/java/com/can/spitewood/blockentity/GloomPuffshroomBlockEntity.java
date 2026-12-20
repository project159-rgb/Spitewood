package com.can.spitewood.blockentity;

import com.can.spitewood.block.GloomPuffshroomBlock;
import com.can.spitewood.block.TrapSentinelHelper;
import com.can.spitewood.config.SpitewoodConfig;
import com.can.spitewood.entity.CinderBeetleEntity;
import com.can.spitewood.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Server-only BlockEntity for {@link GloomPuffshroomBlock}.
 * <p>
 * Runs a staggered 4-tick proximity scan ({@link SpitewoodConfig#GLOOM_PUFFSHROOM_RANGE}, default 2.6 blocks)
 * when idle, and bursts a 4.0-block radius spore cloud applying strictly {@link MobEffects#BLINDNESS}
 * for {@link SpitewoodConfig#GLOOM_PUFFSHROOM_BLINDNESS_TICKS} (default 65 ticks) before resting for 80 ticks.
 * Excludes Creative/Spectator players and {@link CinderBeetleEntity}.
 */
public class GloomPuffshroomBlockEntity extends BlockEntity {
    private static final int PUFF_COOLDOWN_TICKS = 80;
    private static final double CLOUD_EFFECT_RADIUS = 4.0;

    private int cooldown = 0;
    private int scanTicker;

    public GloomPuffshroomBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.GLOOM_PUFFSHROOM.get(), pos, state);
        this.scanTicker = Math.abs(pos.hashCode()) & 3;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState blockState, GloomPuffshroomBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        boolean isPuffed = blockState.getValue(GloomPuffshroomBlock.PUFFED);

        if (be.cooldown > 0) {
            be.cooldown--;
            if (be.cooldown == 0 && isPuffed) {
                serverLevel.setBlock(pos, blockState.setValue(GloomPuffshroomBlock.PUFFED, false), Block.UPDATE_ALL);
                serverLevel.playSound(null, pos, SoundEvents.FUNGUS_PLACE, SoundSource.BLOCKS, 0.45F, 0.85F);
                be.setChanged();
            }
            return;
        }

        // Recover visual state if block was loaded puffed with cooldown == 0
        if (isPuffed) {
            serverLevel.setBlock(pos, blockState.setValue(GloomPuffshroomBlock.PUFFED, false), Block.UPDATE_ALL);
            be.setChanged();
            return;
        }

        // Staggered 4-tick scan when unpuffed and off cooldown
        be.scanTicker++;
        if ((be.scanTicker & 3) != 0) {
            return;
        }

        double range = SpitewoodConfig.GLOOM_PUFFSHROOM_RANGE.get();
        double rangeSq = range * range;
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 0.5;
        double cz = pos.getZ() + 0.5;

        AABB triggerBox = new AABB(
                cx - range, cy - 1.2, cz - range,
                cx + range, cy + 2.2, cz + range
        );
        List<LivingEntity> candidates = serverLevel.getEntitiesOfClass(
                LivingEntity.class,
                triggerBox,
                e -> isValidTarget(blockState, e) && e.distanceToSqr(cx, cy, cz) <= rangeSq
        );

        if (!candidates.isEmpty()) {
            be.triggerPuff(serverLevel, pos, blockState);
        }
    }

    /**
     * Triggers the dark spore cloud burst if not already puffed/on cooldown.
     */
    public void triggerPuff(ServerLevel level, BlockPos pos, BlockState state) {
        if (this.cooldown > 0 || state.getValue(GloomPuffshroomBlock.PUFFED)) {
            return;
        }

        this.cooldown = PUFF_COOLDOWN_TICKS;
        BlockState puffedState = state.setValue(GloomPuffshroomBlock.PUFFED, true);
        level.setBlock(pos, puffedState, Block.UPDATE_ALL);
        this.setChanged();

        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 0.55;
        double cz = pos.getZ() + 0.5;
        double cloudRadiusSq = CLOUD_EFFECT_RADIUS * CLOUD_EFFECT_RADIUS;

        int blindnessTicks = Math.max(20, SpitewoodConfig.GLOOM_PUFFSHROOM_BLINDNESS_TICKS.get());

        AABB cloudBox = new AABB(
                cx - CLOUD_EFFECT_RADIUS, cy - 2.0, cz - CLOUD_EFFECT_RADIUS,
                cx + CLOUD_EFFECT_RADIUS, cy + 3.0, cz + CLOUD_EFFECT_RADIUS
        );
        List<LivingEntity> victims = level.getEntitiesOfClass(
                LivingEntity.class,
                cloudBox,
                e -> isValidTarget(state, e) && e.distanceToSqr(cx, cy, cz) <= cloudRadiusSq
        );

        for (LivingEntity victim : victims) {
            victim.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, blindnessTicks, 0, false, true, true));
        }

        // Dense dark spore cloud particles
        level.sendParticles(ParticleTypes.SQUID_INK, cx, cy + 0.15, cz, 26, 1.35, 0.55, 1.35, 0.08);
        level.sendParticles(ParticleTypes.SMOKE, cx, cy + 0.2, cz, 22, 1.4, 0.65, 1.4, 0.06);
        level.sendParticles(ParticleTypes.ASH, cx, cy + 0.3, cz, 24, 1.5, 0.7, 1.5, 0.04);
        level.sendParticles(
                new BlockParticleOption(ParticleTypes.BLOCK, puffedState),
                cx, cy, cz, 12, 0.7, 0.4, 0.7, 0.08
        );

        // Muffled spore puff audio
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.85F, 0.65F);
        level.playSound(null, pos, SoundEvents.FUNGUS_BREAK, SoundSource.BLOCKS, 0.95F, 0.75F);
    }

    public static boolean isValidTarget(BlockState state, LivingEntity entity) {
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

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Cooldown", this.cooldown);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.cooldown = Math.max(0, tag.getInt("Cooldown"));
    }
}
