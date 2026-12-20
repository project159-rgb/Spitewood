package com.can.spitewood.blockentity;

import com.can.spitewood.block.TrapSentinelHelper;
import com.can.spitewood.block.VortexBloomBlock;
import com.can.spitewood.config.SpitewoodConfig;
import com.can.spitewood.entity.CinderBeetleEntity;
import com.can.spitewood.entity.HomingAppleEntity;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

/**
 * BlockEntity for {@link VortexBloomBlock}.
 * <p>
 * Continuously pulls nearby non-Creative/Spectator {@link LivingEntity}s and
 * {@link HomingAppleEntity}s smoothly inward within {@link SpitewoodConfig#VORTEX_RANGE} (5.8 blocks)
 * while open, strongest in the 2..5 block band. Punching/clicking snaps it shut for
 * {@link SpitewoodConfig#VORTEX_CLOSED_TICKS} (80 ticks = 4s).
 * <p>
 * Dedicated-server safe: non-player entities are pulled authoritatively on the server, while
 * local players receive smooth additive suction in {@link #clientTick} via {@link Player#isLocalPlayer()}
 * so WASD movement and client physics stay jitter-free with zero client-only imports.
 */
public class VortexBloomBlockEntity extends BlockEntity {
    private boolean closed = false;
    private int closedTicksRemaining = 0;
    private boolean hasVictimInRange = false;
    private int scanTicker;
    private int humTicker;
    private int beaconHumTicker;

    // Synced server config values so dedicated-server clients match exact pull physics
    private double syncedRange = 5.8;
    private double syncedPullStrength = 0.085;

    // Client-interpolated visual state read by VortexBloomRenderer
    private float spinAngle = 0.0F;
    private float prevSpinAngle = 0.0F;
    private float openProgress = 1.0F;
    private float prevOpenProgress = 1.0F;

    public VortexBloomBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.VORTEX_BLOOM.get(), pos, state);
        if (state.hasProperty(VortexBloomBlock.CLOSED)) {
            this.closed = state.getValue(VortexBloomBlock.CLOSED);
            this.openProgress = this.closed ? 0.0F : 1.0F;
            this.prevOpenProgress = this.openProgress;
        }
        int hash = Math.abs(pos.hashCode());
        this.scanTicker = hash & 3;
        this.humTicker = hash % 24;
        this.beaconHumTicker = hash % 76;
    }

    /**
     * Snaps the Vortex Bloom shut for {@link SpitewoodConfig#VORTEX_CLOSED_TICKS} (default 80 ticks).
     */
    public void shutFlower(ServerLevel level) {
        int closeDuration = Math.max(20, SpitewoodConfig.VORTEX_CLOSED_TICKS.get());
        this.closed = true;
        this.closedTicksRemaining = closeDuration;
        this.hasVictimInRange = false;

        BlockState state = this.getBlockState();
        if (state.hasProperty(VortexBloomBlock.CLOSED) && !state.getValue(VortexBloomBlock.CLOSED)) {
            level.setBlock(this.worldPosition, state.setValue(VortexBloomBlock.CLOSED, true), Block.UPDATE_ALL);
        }

        level.playSound(null, this.worldPosition, SoundEvents.SHULKER_CLOSE,
                SoundSource.BLOCKS, 0.9F, 1.35F);
        level.playSound(null, this.worldPosition, SoundEvents.PUFFER_FISH_BLOW_OUT,
                SoundSource.BLOCKS, 0.75F, 1.25F);

        double cx = this.worldPosition.getX() + 0.5;
        double cy = this.worldPosition.getY() + 0.55;
        double cz = this.worldPosition.getZ() + 0.5;
        level.sendParticles(ParticleTypes.WITCH, cx, cy, cz, 10, 0.25, 0.2, 0.25, 0.05);
        level.sendParticles(ParticleTypes.SMOKE, cx, cy, cz, 6, 0.2, 0.15, 0.2, 0.03);

        this.sync();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState blockState, VortexBloomBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        boolean blockClosed = blockState.hasProperty(VortexBloomBlock.CLOSED)
                && blockState.getValue(VortexBloomBlock.CLOSED);

        if (blockClosed || be.closed) {
            if (!be.closed) {
                be.closed = true;
                be.closedTicksRemaining = Math.max(20, SpitewoodConfig.VORTEX_CLOSED_TICKS.get());
                be.hasVictimInRange = false;
                be.sync();
            }
            if (be.closedTicksRemaining > 0) {
                be.closedTicksRemaining--;
            }
            if (be.closedTicksRemaining <= 0) {
                be.closed = false;
                be.hasVictimInRange = false;
                if (blockState.hasProperty(VortexBloomBlock.CLOSED) && blockState.getValue(VortexBloomBlock.CLOSED)) {
                    serverLevel.setBlock(pos, blockState.setValue(VortexBloomBlock.CLOSED, false), Block.UPDATE_ALL);
                }
                serverLevel.playSound(null, pos, SoundEvents.SHULKER_OPEN,
                        SoundSource.BLOCKS, 0.75F, 1.15F);
                serverLevel.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME,
                        SoundSource.BLOCKS, 0.55F, 0.75F);
                serverLevel.sendParticles(ParticleTypes.PORTAL,
                        pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5,
                        12, 0.35, 0.25, 0.35, 0.15);
                be.sync();
            }
            return;
        }

        if (serverLevel.getDifficulty() == Difficulty.PEACEFUL) {
            if (be.hasVictimInRange) {
                be.hasVictimInRange = false;
                be.sync();
            }
            return;
        }

        boolean shouldScan = be.hasVictimInRange || ((++be.scanTicker & 3) == 0);
        boolean foundAny = be.hasVictimInRange;

        if (shouldScan) {
            double range = SpitewoodConfig.VORTEX_RANGE.get();
            double pullBase = SpitewoodConfig.VORTEX_PULL_STRENGTH.get();
            boolean configChanged = Math.abs(be.syncedRange - range) > 1.0E-4
                    || Math.abs(be.syncedPullStrength - pullBase) > 1.0E-5;
            be.syncedRange = range;
            be.syncedPullStrength = pullBase;

            double cx = pos.getX() + 0.5;
            double cy = pos.getY() + 0.5;
            double cz = pos.getZ() + 0.5;
            double rangeSq = range * range;

            AABB box = new AABB(
                    cx - range, cy - 2.0, cz - range,
                    cx + range, cy + 3.5, cz + range
            );

            List<Entity> candidates = serverLevel.getEntitiesOfClass(Entity.class, box,
                    e -> isPullableEntity(blockState, e) && distanceHorizAndVertOk(e, cx, cy, cz, rangeSq));

            foundAny = !candidates.isEmpty();
            for (Entity entity : candidates) {
                if (entity instanceof Player) {
                    // Local player physics applied smoothly in clientTick to preserve WASD without packet fighting
                    continue;
                }
                Vec3 pull = computePullVector(entity, cx, cy, cz, range, pullBase);
                if (pull != Vec3.ZERO) {
                    entity.setDeltaMovement(entity.getDeltaMovement().add(pull));
                    entity.hasImpulse = true;
                    entity.hurtMarked = true;
                }
            }

            if (foundAny != be.hasVictimInRange || configChanged) {
                be.hasVictimInRange = foundAny;
                be.sync();
            }
        }

        // Low eerie wind whoosh + throttled 76-tick beacon hum while open (only when active or player nearby)
        be.humTicker++;
        int humInterval = foundAny ? 12 : 24;
        if (be.humTicker >= humInterval) {
            be.humTicker = 0;
            if (foundAny || hasPlayerWithin(serverLevel, pos, 12.0)) {
                float vol = foundAny ? 0.55F : 0.28F;
                serverLevel.playSound(null, pos, SoundEvents.PHANTOM_FLAP,
                        SoundSource.BLOCKS, vol * 0.65F, foundAny ? 0.55F : 0.52F);
            }
        }

        be.beaconHumTicker++;
        if (be.beaconHumTicker >= 76) {
            be.beaconHumTicker = 0;
            if (foundAny || hasPlayerWithin(serverLevel, pos, 12.0)) {
                float vol = foundAny ? 0.55F : 0.28F;
                serverLevel.playSound(null, pos, SoundEvents.BEACON_AMBIENT,
                        SoundSource.BLOCKS, vol * 0.75F, foundAny ? 1.35F : 1.05F);
            }
        }
    }

    private static boolean hasPlayerWithin(ServerLevel level, BlockPos pos, double radius) {
        double radiusSq = radius * radius;
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 0.5;
        double cz = pos.getZ() + 0.5;
        for (Player player : level.players()) {
            if (!player.isSpectator() && player.distanceToSqr(cx, cy, cz) <= radiusSq) {
                return true;
            }
        }
        return false;
    }

    public static void clientTick(Level level, BlockPos pos, BlockState blockState, VortexBloomBlockEntity be) {
        be.prevSpinAngle = be.spinAngle;
        be.prevOpenProgress = be.openProgress;

        boolean isPeaceful = level.getDifficulty() == Difficulty.PEACEFUL;
        boolean isClosed = be.closed
                || (blockState.hasProperty(VortexBloomBlock.CLOSED) && blockState.getValue(VortexBloomBlock.CLOSED));
        float targetOpen = (isClosed || isPeaceful) ? 0.0F : 1.0F;
        be.openProgress = Mth.lerp(0.24F, be.openProgress, targetOpen);
        if (Math.abs(be.openProgress - targetOpen) < 0.005F) {
            be.openProgress = targetOpen;
        }

        if (isPeaceful || isClosed) {
            return;
        }

        float spinSpeed = be.hasVictimInRange ? 15.0F : 9.0F;
        be.spinAngle += spinSpeed * Math.max(0.25F, be.openProgress);

        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 0.5;
        double cz = pos.getZ() + 0.5;
        double range = be.syncedRange;
        double rangeSq = range * range;

        // Apply smooth client-side suction to local player (zero AABB allocation & zero client-only imports!)
        if (!TrapSentinelHelper.isSentinelAligned(blockState)) {
            for (Player player : level.players()) {
                if (player.isLocalPlayer()
                        && isPullablePlayer(player)
                        && distanceHorizAndVertOk(player, cx, cy, cz, rangeSq)) {
                    Vec3 pull = computePullVector(player, cx, cy, cz, range, be.syncedPullStrength);
                    if (pull != Vec3.ZERO) {
                        player.addDeltaMovement(pull);
                    }
                }
            }
        }

        // Swirling portal & spore particles pulled inward toward funnel mouth
        if (level.random.nextInt(be.hasVictimInRange ? 1 : 2) == 0) {
            double angle = level.random.nextDouble() * Math.PI * 2.0;
            double radius = 1.1 + level.random.nextDouble() * Math.min(3.4, range - 1.2);
            double px = cx + Math.cos(angle) * radius;
            double py = cy + 0.15 + level.random.nextDouble() * 0.9;
            double pz = cz + Math.sin(angle) * radius;
            double vx = (cx - px) * 0.12;
            double vy = (cy + 0.45 - py) * 0.08;
            double vz = (cz - pz) * 0.12;
            level.addParticle(ParticleTypes.PORTAL, px, py, pz, vx, vy, vz);
            if (level.random.nextInt(3) == 0) {
                level.addParticle(ParticleTypes.SPORE_BLOSSOM_AIR, px, py + 0.1, pz, vx * 0.6, 0.01, vz * 0.6);
            }
        }
    }

    /**
     * Smooth radial inward pull vector, strongest across the 2..5 block zone and gently damped
     * right at center so entities don't oscillate.
     */
    private static Vec3 computePullVector(
            Entity entity, double cx, double cy, double cz, double range, double pullBase
    ) {
        double dx = cx - entity.getX();
        double dz = cz - entity.getZ();
        double horiz = Math.sqrt(dx * dx + dz * dz);
        if (horiz < 0.22 || horiz > range) {
            return Vec3.ZERO;
        }

        double weight;
        if (horiz < 2.0) {
            weight = Mth.lerp((horiz - 0.22) / (2.0 - 0.22), 0.28, 1.15);
        } else if (horiz <= Math.min(5.0, range)) {
            weight = 1.15;
        } else {
            double outerSpan = Math.max(0.25, range - 5.0);
            weight = Mth.lerp((horiz - 5.0) / outerSpan, 1.15, 0.35);
        }

        double strength = pullBase * weight;
        if (entity instanceof HomingAppleEntity) {
            strength *= 1.15;
        }

        double dirX = dx / horiz;
        double dirZ = dz / horiz;
        double pullY = (entity.getY() > cy + 0.75 && !entity.onGround()) ? -0.015 : 0.0;
        return new Vec3(dirX * strength, pullY, dirZ * strength);
    }

    private static boolean distanceHorizAndVertOk(Entity e, double cx, double cy, double cz, double rangeSq) {
        double dx = e.getX() - cx;
        double dz = e.getZ() - cz;
        double dy = e.getY() - cy;
        return (dx * dx + dz * dz) <= rangeSq && dy >= -2.2 && dy <= 3.5;
    }

    private static boolean isPullableEntity(BlockState blockState, Entity entity) {
        if (!entity.isAlive() || entity.isRemoved() || entity.isSpectator()) {
            return false;
        }
        boolean isSentinel = TrapSentinelHelper.isSentinelAligned(blockState);
        if (entity instanceof CinderBeetleEntity) {
            return isSentinel;
        }
        if (entity instanceof HomingAppleEntity) {
            return !isSentinel;
        }
        if (entity instanceof Player player) {
            return !isSentinel && isPullablePlayer(player);
        }
        if (entity instanceof LivingEntity living) {
            return TrapSentinelHelper.isTrapTargetAllowed(blockState, living);
        }
        return false;
    }

    private static boolean isPullablePlayer(Player player) {
        return player.isAlive()
                && !player.isRemoved()
                && !player.isCreative()
                && !player.isSpectator()
                && !player.getAbilities().flying;
    }

    private void sync() {
        this.setChanged();
        if (this.level != null && !this.level.isClientSide) {
            BlockState blockState = this.getBlockState();
            this.level.sendBlockUpdated(this.worldPosition, blockState, blockState, Block.UPDATE_CLIENTS);
        }
    }

    // -------------------------------------------------------------------------
    // Renderer Synced Getters (Contract with p2-art-client)
    // -------------------------------------------------------------------------

    public float getSpinAngle(float partialTick) {
        return Mth.lerp(partialTick, this.prevSpinAngle, this.spinAngle);
    }

    public float getOpenProgress(float partialTick) {
        return Mth.clamp(Mth.lerp(partialTick, this.prevOpenProgress, this.openProgress), 0.0F, 1.0F);
    }

    public boolean isSucking() {
        return !this.closed && this.openProgress > 0.15F;
    }

    // -------------------------------------------------------------------------
    // NBT & Client Sync
    // -------------------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("Closed", this.closed);
        tag.putInt("ClosedTicks", this.closedTicksRemaining);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.closed = tag.getBoolean("Closed");
        this.closedTicksRemaining = tag.getInt("ClosedTicks");
        if (tag.contains("HasVictim")) {
            this.hasVictimInRange = tag.getBoolean("HasVictim");
        }
        if (tag.contains("Range")) {
            this.syncedRange = tag.getDouble("Range");
        }
        if (tag.contains("Pull")) {
            this.syncedPullStrength = tag.getDouble("Pull");
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("Closed", this.closed);
        tag.putBoolean("HasVictim", this.hasVictimInRange);
        tag.putDouble("Range", this.syncedRange);
        tag.putDouble("Pull", this.syncedPullStrength);
        return tag;
    }

    @Override
    @Nullable
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
