package com.can.spitewood.blockentity;

import com.can.spitewood.block.CinderbarkPodBlock;
import com.can.spitewood.entity.CinderBeetleEntity;
import com.can.spitewood.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight, 0-TPS chunk-bucketed spatial index of loaded {@link CinderbarkPodBlockEntity} positions per dimension.
 * Allows loud sound/vibration events to crack open nearby ripe {@link CinderbarkPodBlock} pods
 * without ticking or scanning blocks.
 */
public final class CinderbarkPodRegistry {
    private static final Map<ResourceKey<Level>, Map<Long, Set<BlockPos>>> LOADED_PODS = new ConcurrentHashMap<>();

    private CinderbarkPodRegistry() {
    }

    public static void register(ServerLevel level, BlockPos pos) {
        BlockPos immutable = pos.immutable();
        LOADED_PODS
                .computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>())
                .computeIfAbsent(ChunkPos.asLong(immutable), k -> ConcurrentHashMap.newKeySet())
                .add(immutable);
    }

    public static void unregister(ServerLevel level, BlockPos pos) {
        Map<Long, Set<BlockPos>> byChunk = LOADED_PODS.get(level.dimension());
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

    public static void clearLevel(ServerLevel level) {
        LOADED_PODS.remove(level.dimension());
    }

    /**
     * Checks all loaded Cinderbark Pods within {@code radius} blocks of {@code soundPos} and cracks
     * any ripe ({@code AGE >= 2}) pod to drop a {@link CinderBeetleEntity} targeting {@code source}.
     *
     * @return number of pods that dropped a beetle
     */
    public static int alertNearbyBySound(ServerLevel level, Vec3 soundPos, double radius, LivingEntity source) {
        if (level.getDifficulty() == Difficulty.PEACEFUL
                || radius <= 0.0
                || source == null
                || !source.isAlive()
                || source instanceof CinderBeetleEntity) {
            return 0;
        }
        Map<Long, Set<BlockPos>> byChunk = LOADED_PODS.get(level.dimension());
        if (byChunk == null || byChunk.isEmpty()) {
            return 0;
        }

        double radiusSq = radius * radius;
        int centerChunkX = SectionPos.blockToSectionCoord(Mth.floor(soundPos.x));
        int centerChunkZ = SectionPos.blockToSectionCoord(Mth.floor(soundPos.z));
        int chunkRadius = Mth.ceil(radius / 16.0);
        int triggered = 0;

        for (int cx = centerChunkX - chunkRadius; cx <= centerChunkX + chunkRadius; cx++) {
            for (int cz = centerChunkZ - chunkRadius; cz <= centerChunkZ + chunkRadius; cz++) {
                long chunkKey = ChunkPos.asLong(cx, cz);
                Set<BlockPos> bucket = byChunk.get(chunkKey);
                if (bucket == null || bucket.isEmpty()) {
                    continue;
                }

                Iterator<BlockPos> it = bucket.iterator();
                while (it.hasNext()) {
                    BlockPos podPos = it.next();
                    if (podPos.distToCenterSqr(soundPos) > radiusSq) {
                        continue;
                    }
                    if (!level.isLoaded(podPos)) {
                        continue;
                    }

                    BlockState podState = level.getBlockState(podPos);
                    if (!podState.is(ModBlocks.CINDERBARK_POD.get())) {
                        it.remove();
                        continue;
                    }

                    if (podState.getValue(CinderbarkPodBlock.AGE) >= CinderbarkPodBlock.MAX_AGE) {
                        if (CinderbarkPodBlock.triggerPodDrop(level, podPos, podState, source)) {
                            triggered++;
                        }
                    }
                }
                if (bucket.isEmpty()) {
                    byChunk.remove(chunkKey, bucket);
                }
            }
        }

        return triggered;
    }
}
