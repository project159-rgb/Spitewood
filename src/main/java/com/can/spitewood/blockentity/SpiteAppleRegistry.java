package com.can.spitewood.blockentity;

import com.can.spitewood.block.SpiteAppleClusterBlock;
import com.can.spitewood.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight, 0-TPS chunk-bucketed spatial index of loaded {@link SpiteAppleClusterBlockEntity}
 * positions per dimension. Allows loud sound/vibration events to shake loose nearby ripe
 * {@link SpiteAppleClusterBlock} clusters without scanning blocks.
 */
public final class SpiteAppleRegistry {
    private static final Map<ResourceKey<Level>, Map<Long, Set<BlockPos>>> LOADED_APPLES = new ConcurrentHashMap<>();

    private SpiteAppleRegistry() {
    }

    public static void register(ServerLevel level, BlockPos pos) {
        BlockPos immutable = pos.immutable();
        LOADED_APPLES
                .computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>())
                .computeIfAbsent(ChunkPos.asLong(immutable), k -> ConcurrentHashMap.newKeySet())
                .add(immutable);
    }

    public static void unregister(ServerLevel level, BlockPos pos) {
        Map<Long, Set<BlockPos>> byChunk = LOADED_APPLES.get(level.dimension());
        if (byChunk == null) {
            return;
        }
        long chunkKey = ChunkPos.asLong(pos);
        Set<BlockPos> bucket = byChunk.get(chunkKey);
        if (bucket != null) {
            bucket.remove(pos);
            if (bucket.isEmpty()) {
                byChunk.remove(chunkKey, bucket);
            }
        }
    }

    /**
     * Checks loaded Spite Apple Clusters in surrounding chunks within {@code radius} blocks of
     * {@code soundPos} and drops any ripe ({@code AGE >= 2}) cluster toward {@code cause}.
     */
    public static void alertNearbyBySound(ServerLevel level, Vec3 soundPos, double radius, LivingEntity cause) {
        if (level.getDifficulty() == Difficulty.PEACEFUL
                || radius <= 0.0
                || cause == null
                || !cause.isAlive()
                || cause.isSpectator()
                || (cause instanceof Player player && player.isCreative())) {
            return;
        }
        Map<Long, Set<BlockPos>> byChunk = LOADED_APPLES.get(level.dimension());
        if (byChunk == null || byChunk.isEmpty()) {
            return;
        }

        double radiusSq = radius * radius;
        int centerChunkX = SectionPos.blockToSectionCoord(Mth.floor(soundPos.x));
        int centerChunkZ = SectionPos.blockToSectionCoord(Mth.floor(soundPos.z));
        int chunkRadius = Mth.ceil(radius / 16.0);

        for (int cx = centerChunkX - chunkRadius; cx <= centerChunkX + chunkRadius; cx++) {
            for (int cz = centerChunkZ - chunkRadius; cz <= centerChunkZ + chunkRadius; cz++) {
                long chunkKey = ChunkPos.asLong(cx, cz);
                Set<BlockPos> bucket = byChunk.get(chunkKey);
                if (bucket == null || bucket.isEmpty()) {
                    continue;
                }

                Iterator<BlockPos> it = bucket.iterator();
                while (it.hasNext()) {
                    BlockPos applePos = it.next();
                    if (applePos.distToCenterSqr(soundPos) > radiusSq) {
                        continue;
                    }
                    if (!level.isLoaded(applePos)) {
                        continue;
                    }

                    BlockState appleState = level.getBlockState(applePos);
                    if (!appleState.is(ModBlocks.SPITE_APPLE_CLUSTER.get())) {
                        it.remove();
                        continue;
                    }

                    if (appleState.getValue(SpiteAppleClusterBlock.AGE) >= SpiteAppleClusterBlock.MAX_AGE) {
                        SpiteAppleClusterBlock.triggerClusterDrop(level, applePos, appleState, cause, false);
                    }
                }
                if (bucket.isEmpty()) {
                    byChunk.remove(chunkKey, bucket);
                }
            }
        }
    }

    public static void clearLevel(ServerLevel level) {
        LOADED_APPLES.remove(level.dimension());
    }
}
