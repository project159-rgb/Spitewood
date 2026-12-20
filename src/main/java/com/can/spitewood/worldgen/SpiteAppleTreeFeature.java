package com.can.spitewood.worldgen;

import com.can.spitewood.block.SpiteAppleClusterBlock;
import com.can.spitewood.registry.ModBlocks;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

import java.util.ArrayList;
import java.util.List;

/**
 * Generates a Spitewood-silhouette tree (5-6 block trunk + leafy canopy)
 * with 4-6 mature {@code spite_apple_cluster[age=2]} hanging directly underneath
 * exposed canopy leaf blocks around {@code y+2..y+4}.
 */
public class SpiteAppleTreeFeature extends Feature<NoneFeatureConfiguration> {
    public SpiteAppleTreeFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        BlockPos origin = context.origin();
        RandomSource random = context.random();

        if (!SpitewoodTreeFeature.placeTree(level, origin, random, false)) {
            return false;
        }

        List<BlockPos> candidates = new ArrayList<>();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                for (int dy = 2; dy <= 4; dy++) {
                    BlockPos pos = origin.offset(dx, dy, dz);
                    BlockPos above = pos.above();
                    if (!level.ensureCanWrite(pos) || !level.ensureCanWrite(above)) {
                        continue;
                    }
                    if (!level.getFluidState(pos).isEmpty()) {
                        continue;
                    }
                    if (level.getBlockState(pos).isAir()
                            && level.getBlockState(above).is(ModBlocks.SPITEWOOD_LEAVES.get())) {
                        candidates.add(pos);
                    }
                }
            }
        }

        if (candidates.isEmpty()) {
            return true;
        }

        // Fisher-Yates shuffle with worldgen RandomSource
        for (int i = candidates.size() - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            BlockPos tmp = candidates.get(i);
            candidates.set(i, candidates.get(j));
            candidates.set(j, tmp);
        }

        int targetCount = 4 + random.nextInt(3); // 4-6 clusters
        BlockState ripeCluster = ModBlocks.SPITE_APPLE_CLUSTER.get()
                .defaultBlockState()
                .setValue(SpiteAppleClusterBlock.AGE, 2);

        List<BlockPos> placed = new ArrayList<>(targetCount);
        List<BlockPos> deferred = new ArrayList<>();

        // First pass: space clusters out around the canopy so they read clearly from every approach
        for (BlockPos candidate : candidates) {
            if (placed.size() >= targetCount) {
                break;
            }
            if (isOrthogonallyAdjacent(candidate, placed)) {
                deferred.add(candidate);
                continue;
            }
            level.setBlock(candidate, ripeCluster, Block.UPDATE_ALL);
            placed.add(candidate);
        }

        // Second pass: fill remaining target slots if canopy was partially clipped by terrain
        for (BlockPos candidate : deferred) {
            if (placed.size() >= targetCount) {
                break;
            }
            level.setBlock(candidate, ripeCluster, Block.UPDATE_ALL);
            placed.add(candidate);
        }

        return true;
    }

    private static boolean isOrthogonallyAdjacent(BlockPos pos, List<BlockPos> placed) {
        for (BlockPos other : placed) {
            int manhattanXZ = Math.abs(pos.getX() - other.getX()) + Math.abs(pos.getZ() - other.getZ());
            if (manhattanXZ <= 1) {
                return true;
            }
        }
        return false;
    }
}
