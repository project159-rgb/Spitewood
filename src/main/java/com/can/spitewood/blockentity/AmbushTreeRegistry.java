package com.can.spitewood.blockentity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight, 0-TPS chunk-bucketed spatial index of loaded {@link AmbushTreeBlockEntity} instances per dimension.
 * Allows {@link com.can.spitewood.block.BaitBerryBushBlock} global alarms (64+ blocks) and close sound
 * vibrations to wake nearby loaded, non-disarmed Ambush Trees instantly without scanning blocks.
 */
public final class AmbushTreeRegistry {
    private static final Map<ResourceKey<Level>, Map<Long, Set<BlockPos>>> LOADED_TREES = new ConcurrentHashMap<>();

    private AmbushTreeRegistry() {
    }

    public static void register(ServerLevel level, BlockPos pos) {
        BlockPos immutable = pos.immutable();
        LOADED_TREES
                .computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>())
                .computeIfAbsent(ChunkPos.asLong(immutable), k -> ConcurrentHashMap.newKeySet())
                .add(immutable);
    }

    public static void unregister(ServerLevel level, BlockPos pos) {
        Map<Long, Set<BlockPos>> byChunk = LOADED_TREES.get(level.dimension());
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
        LOADED_TREES.remove(level.dimension());
    }

    /**
     * Wakes ALL loaded, non-disarmed Ambush Trees within {@code radius} blocks of {@code origin}
     * into Bait Berry alarm salvo mode targeting {@code target} (ignoring normal tree range).
     *
     * @return number of Ambush Trees alerted
     */
    public static int alertAllWithin(ServerLevel level, BlockPos origin, double radius, LivingEntity target) {
        if (level.getDifficulty() == Difficulty.PEACEFUL || radius <= 0.0 || target == null || !target.isAlive()) {
            return 0;
        }
        Map<Long, Set<BlockPos>> byChunk = LOADED_TREES.get(level.dimension());
        if (byChunk == null || byChunk.isEmpty()) {
            return 0;
        }

        double radiusSq = radius * radius;
        int centerChunkX = SectionPos.blockToSectionCoord(origin.getX());
        int centerChunkZ = SectionPos.blockToSectionCoord(origin.getZ());
        int chunkRadius = Mth.ceil(radius / 16.0);
        int alerted = 0;

        for (int cx = centerChunkX - chunkRadius; cx <= centerChunkX + chunkRadius; cx++) {
            for (int cz = centerChunkZ - chunkRadius; cz <= centerChunkZ + chunkRadius; cz++) {
                long chunkKey = ChunkPos.asLong(cx, cz);
                Set<BlockPos> bucket = byChunk.get(chunkKey);
                if (bucket == null || bucket.isEmpty()) {
                    continue;
                }

                Iterator<BlockPos> it = bucket.iterator();
                while (it.hasNext()) {
                    BlockPos treePos = it.next();
                    if (treePos.distSqr(origin) > radiusSq) {
                        continue;
                    }
                    if (!level.isLoaded(treePos)) {
                        continue;
                    }

                    BlockEntity be = level.getBlockEntity(treePos);
                    if (be instanceof AmbushTreeBlockEntity ambush) {
                        if (!ambush.isDisarmed() && ambush.triggerFromTrunk(level, target, true)) {
                            alerted++;
                        }
                    } else {
                        it.remove();
                    }
                }
                if (bucket.isEmpty()) {
                    byChunk.remove(chunkKey, bucket);
                }
            }
        }

        return alerted;
    }

    /**
     * Wakes loaded, idle, non-disarmed Ambush Trees within {@code radius} blocks of a loud
     * vibration/sound at {@code soundPos}, prompting a single warning splinter (1 shot) at {@code source}.
     *
     * @return number of Ambush Trees provoked by the sound
     */
    public static int alertNearbyBySound(ServerLevel level, Vec3 soundPos, double radius, LivingEntity source) {
        if (level.getDifficulty() == Difficulty.PEACEFUL || radius <= 0.0 || source == null || !source.isAlive()) {
            return 0;
        }
        Map<Long, Set<BlockPos>> byChunk = LOADED_TREES.get(level.dimension());
        if (byChunk == null || byChunk.isEmpty()) {
            return 0;
        }

        double radiusSq = radius * radius;
        int centerChunkX = SectionPos.blockToSectionCoord(Mth.floor(soundPos.x));
        int centerChunkZ = SectionPos.blockToSectionCoord(Mth.floor(soundPos.z));
        int chunkRadius = Mth.ceil(radius / 16.0);
        int alerted = 0;

        for (int cx = centerChunkX - chunkRadius; cx <= centerChunkX + chunkRadius; cx++) {
            for (int cz = centerChunkZ - chunkRadius; cz <= centerChunkZ + chunkRadius; cz++) {
                long chunkKey = ChunkPos.asLong(cx, cz);
                Set<BlockPos> bucket = byChunk.get(chunkKey);
                if (bucket == null || bucket.isEmpty()) {
                    continue;
                }

                Iterator<BlockPos> it = bucket.iterator();
                while (it.hasNext()) {
                    BlockPos treePos = it.next();
                    if (treePos.distToCenterSqr(soundPos) > radiusSq) {
                        continue;
                    }
                    if (!level.isLoaded(treePos)) {
                        continue;
                    }

                    BlockEntity be = level.getBlockEntity(treePos);
                    if (be instanceof AmbushTreeBlockEntity ambush) {
                        if (!ambush.isDisarmed() && ambush.triggerFromSound(level, source, soundPos)) {
                            alerted++;
                        }
                    } else {
                        it.remove();
                    }
                }
                if (bucket.isEmpty()) {
                    byChunk.remove(chunkKey, bucket);
                }
            }
        }

        return alerted;
    }
}
