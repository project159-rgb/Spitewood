package com.can.spitewood.blockentity;

import com.can.spitewood.block.SpiteAppleClusterBlock;
import com.can.spitewood.config.SpitewoodConfig;
import com.can.spitewood.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Lightweight server-only proximity watcher for {@link SpiteAppleClusterBlock}.
 * <p>
 * When the cluster is ripe ({@code age == 2}), registers with {@link SpiteAppleRegistry} for
 * vibration drops and scans every 4 ticks for any alive non-Creative, non-Spectator
 * {@link LivingEntity} within {@link SpitewoodConfig#APPLE_TRIGGER_RANGE} (default 5.0 blocks) to drop
 * a chasing {@link com.can.spitewood.entity.HomingAppleEntity}, resetting the cluster to {@code age == 0}
 * so the tree stays leafy and can regrow later. Sneaking players ({@link LivingEntity#isSteppingCarefully()})
 * bypass proximity auto-drop so Shift + Shears harvesting works cleanly, while loud vibrations
 * still shake ripe apples loose via {@link SpiteAppleRegistry}. ZERO owner immunity.
 */
public class SpiteAppleClusterBlockEntity extends BlockEntity {
    private int scanTicker;

    public SpiteAppleClusterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SPITE_APPLE_CLUSTER.get(), pos, state);
        // Stagger scans across clusters using block position hash
        this.scanTicker = Math.abs(pos.hashCode()) & 3;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (this.level instanceof ServerLevel serverLevel) {
            syncRegistry(serverLevel, this.getBlockState());
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void setBlockState(BlockState blockState) {
        super.setBlockState(blockState);
        if (this.level instanceof ServerLevel serverLevel) {
            syncRegistry(serverLevel, blockState);
        }
    }

    @Override
    public void setRemoved() {
        if (this.level instanceof ServerLevel serverLevel) {
            SpiteAppleRegistry.unregister(serverLevel, this.worldPosition);
        }
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        if (this.level instanceof ServerLevel serverLevel) {
            SpiteAppleRegistry.unregister(serverLevel, this.worldPosition);
        }
        super.onChunkUnloaded();
    }

    private void syncRegistry(ServerLevel serverLevel, BlockState state) {
        if (state.hasProperty(SpiteAppleClusterBlock.AGE)
                && state.getValue(SpiteAppleClusterBlock.AGE) >= SpiteAppleClusterBlock.MAX_AGE) {
            SpiteAppleRegistry.register(serverLevel, this.worldPosition);
        } else {
            SpiteAppleRegistry.unregister(serverLevel, this.worldPosition);
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState blockState, SpiteAppleClusterBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (serverLevel.getDifficulty() == Difficulty.PEACEFUL
                || blockState.getValue(SpiteAppleClusterBlock.AGE) < SpiteAppleClusterBlock.MAX_AGE) {
            return;
        }

        be.scanTicker++;
        if ((be.scanTicker & 3) != 0) {
            return;
        }

        double range = SpitewoodConfig.APPLE_TRIGGER_RANGE.get();
        double rangeSq = range * range;
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 0.4;
        double cz = pos.getZ() + 0.5;

        // Extend search box cleanly downward below canopy branches so walkers underneath trigger reliably
        AABB searchBox = new AABB(
                cx - range, cy - range - 1.5, cz - range,
                cx + range, cy + 2.5, cz + range
        );

        List<LivingEntity> candidates = serverLevel.getEntitiesOfClass(
                LivingEntity.class,
                searchBox,
                e -> isValidTarget(e) && distanceToCenterSqr(e, cx, cy, cz) <= rangeSq
        );

        LivingEntity nearest = null;
        double nearestDistSq = Double.MAX_VALUE;
        for (LivingEntity candidate : candidates) {
            double distSq = distanceToCenterSqr(candidate, cx, cy, cz);
            if (distSq < nearestDistSq) {
                nearestDistSq = distSq;
                nearest = candidate;
            }
        }

        if (nearest != null) {
            SpiteAppleClusterBlock.triggerClusterDrop(serverLevel, pos, blockState, nearest, false);
        }
    }

    private static double distanceToCenterSqr(LivingEntity entity, double cx, double cy, double cz) {
        double dx = entity.getX() - cx;
        double dy = entity.getY(0.5) - cy;
        double dz = entity.getZ() - cz;
        return dx * dx + dy * dy + dz * dz;
    }

    private static boolean isValidTarget(LivingEntity entity) {
        if (!entity.isAlive() || entity.isRemoved() || entity.isSpectator()) {
            return false;
        }
        if (entity instanceof Player player) {
            if (player.isCreative() || player.isSteppingCarefully()) {
                return false;
            }
        }
        return true;
    }
}
