package com.can.spitewood.worldgen;

import com.can.spitewood.block.CinderbarkPodBlock;
import com.can.spitewood.registry.ModBlocks;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

/**
 * Generates a 1x1 Cinderbark tree (6-8 blocks tall) with a slight 1-block horizontal lean
 * near the top, russet Cinderbark canopy, and 1-2 ripe {@code cinderbark_pod[age=2]} hanging
 * cleanly beneath canopy leaves.
 */
public class CinderbarkTreeFeature extends Feature<NoneFeatureConfiguration> {
    public CinderbarkTreeFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        BlockPos origin = context.origin();
        RandomSource random = context.random();

        int height = 6 + random.nextInt(3); // 6..8 blocks tall
        if (origin.getY() <= level.getMinBuildHeight() + 1
                || origin.getY() + height + 3 >= level.getMaxBuildHeight()) {
            return false;
        }

        if (!level.ensureCanWrite(origin)) {
            return false;
        }

        BlockPos belowPos = origin.below();
        BlockState ground = level.getBlockState(belowPos);
        if (!SpitewoodTreeFeature.isValidTreeSoil(ground)) {
            return false;
        }

        Direction leanDir = Direction.Plane.HORIZONTAL.getRandomDirection(random);
        int leanDx = leanDir.getStepX();
        int leanDz = leanDir.getStepZ();
        int leanStartY = height - 3; // Starts leaning cleanly near upper trunk (y+3..y+5)

        // Verify clearance along the straight lower trunk, bent upper trunk, and core canopy
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dy = 0; dy <= height + 1; dy++) {
            int centerX = origin.getX() + (dy > leanStartY ? leanDx : 0);
            int centerZ = origin.getZ() + (dy > leanStartY ? leanDz : 0);
            int checkRadius = dy >= leanStartY ? 1 : 0;

            for (int dx = -checkRadius; dx <= checkRadius; dx++) {
                for (int dz = -checkRadius; dz <= checkRadius; dz++) {
                    cursor.set(centerX + dx, origin.getY() + dy, centerZ + dz);
                    if (!level.ensureCanWrite(cursor)
                            || !SpitewoodTreeFeature.isReplaceableForTree(level.getBlockState(cursor))) {
                        return false;
                    }
                }
            }
        }

        if (ground.is(Blocks.GRASS_BLOCK) && level.ensureCanWrite(belowPos)) {
            level.setBlock(belowPos, Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
        }

        BlockState verticalLog = ModBlocks.CINDERBARK_LOG.get()
                .defaultBlockState()
                .setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
        BlockState elbowLog = ModBlocks.CINDERBARK_LOG.get()
                .defaultBlockState()
                .setValue(RotatedPillarBlock.AXIS, leanDir.getAxis());
        BlockState baseLeaves = ModBlocks.CINDERBARK_LEAVES.get()
                .defaultBlockState()
                .setValue(LeavesBlock.PERSISTENT, false);

        Set<BlockPos> placedLogs = new HashSet<>();

        // Place straight lower trunk up to leanStartY
        for (int dy = 0; dy <= leanStartY; dy++) {
            BlockPos logPos = origin.offset(0, dy, 0);
            level.setBlock(logPos, verticalLog, Block.UPDATE_ALL);
            placedLogs.add(logPos);
        }

        // Place horizontal elbow log at leanStartY so trunk remains 6-connected through the lean
        BlockPos elbowPos = origin.offset(leanDx, leanStartY, leanDz);
        if (level.ensureCanWrite(elbowPos)
                && SpitewoodTreeFeature.isReplaceableForTree(level.getBlockState(elbowPos))) {
            level.setBlock(elbowPos, elbowLog, Block.UPDATE_ALL);
            placedLogs.add(elbowPos);
        }

        // Place leaned upper trunk
        int topX = origin.getX() + leanDx;
        int topZ = origin.getZ() + leanDz;
        for (int dy = leanStartY + 1; dy < height; dy++) {
            BlockPos logPos = new BlockPos(topX, origin.getY() + dy, topZ);
            level.setBlock(logPos, verticalLog, Block.UPDATE_ALL);
            placedLogs.add(logPos);
        }

        // Collect organic canopy leaf candidates around leaned crown
        Set<BlockPos> leafCandidates = new HashSet<>();
        int canopyBottom = height - 3;
        for (int dy = canopyBottom; dy <= height + 1; dy++) {
            int relY = dy - canopyBottom; // 0..4
            int radius;
            if (relY == 0 || relY == 2) {
                radius = 2;
            } else if (relY == 1) {
                radius = 2;
            } else {
                radius = 1;
            }

            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    int absX = Math.abs(dx);
                    int absZ = Math.abs(dz);

                    if (relY == 4 && absX + absZ > 1) {
                        continue;
                    }
                    if (relY == 0 && absX == 2 && absZ == 2 && random.nextFloat() < 0.55F) {
                        continue;
                    }
                    if (relY == 1 && absX == 2 && absZ == 2 && random.nextFloat() < 0.35F) {
                        continue;
                    }
                    if (relY == 2 && absX == 2 && absZ == 2 && random.nextFloat() < 0.70F) {
                        continue;
                    }
                    if (relY == 3 && absX == 1 && absZ == 1 && random.nextFloat() < 0.35F) {
                        continue;
                    }

                    BlockPos pos = new BlockPos(topX + dx, origin.getY() + dy, topZ + dz);
                    if (placedLogs.contains(pos) || !level.ensureCanWrite(pos)) {
                        continue;
                    }
                    BlockState existing = level.getBlockState(pos);
                    if (existing.isAir() || existing.is(BlockTags.LEAVES) || existing.canBeReplaced()) {
                        leafCandidates.add(pos);
                    }
                }
            }

            // Slight natural overhang tuft on the leaning side at mid-canopy
            if (relY == 1) {
                BlockPos tuft = new BlockPos(topX + leanDx * 3, origin.getY() + dy, topZ + leanDz * 3);
                if (!placedLogs.contains(tuft) && level.ensureCanWrite(tuft)) {
                    BlockState existing = level.getBlockState(tuft);
                    if (existing.isAir() || existing.is(BlockTags.LEAVES) || existing.canBeReplaced()) {
                        leafCandidates.add(tuft);
                    }
                }
            }
        }

        // Compute exact vanilla leaf distances (1..6) via multi-source BFS from placed logs
        Set<BlockPos> placedLeaves = placeLeavesWithDistances(level, placedLogs, leafCandidates, baseLeaves);

        // Place 1-2 ripe age=2 Cinderbark Pods hanging cleanly under canopy leaves
        placeRipePods(level, random, placedLeaves, 1 + random.nextInt(2));

        return true;
    }

    private static Set<BlockPos> placeLeavesWithDistances(
            WorldGenLevel level,
            Set<BlockPos> logs,
            Set<BlockPos> candidates,
            BlockState baseLeaves
    ) {
        Map<BlockPos, Integer> distances = new HashMap<>(candidates.size() * 2);
        Queue<BlockPos> queue = new ArrayDeque<>(logs.size() + candidates.size());
        for (BlockPos log : logs) {
            distances.put(log, 0);
            queue.add(log);
        }

        while (!queue.isEmpty()) {
            BlockPos current = queue.poll();
            int dist = distances.get(current);
            if (dist >= 6) {
                continue;
            }
            for (Direction dir : Direction.values()) {
                BlockPos next = current.relative(dir);
                if (!candidates.contains(next) || distances.containsKey(next)) {
                    continue;
                }
                distances.put(next, dist + 1);
                queue.add(next);
            }
        }

        Set<BlockPos> placedLeaves = new HashSet<>(candidates.size());
        for (BlockPos pos : candidates) {
            Integer dist = distances.get(pos);
            if (dist == null || dist < 1 || dist > 6) {
                continue;
            }
            level.setBlock(pos, baseLeaves.setValue(LeavesBlock.DISTANCE, dist), Block.UPDATE_ALL);
            placedLeaves.add(pos);
        }
        return placedLeaves;
    }

    private static void placeRipePods(
            WorldGenLevel level,
            RandomSource random,
            Set<BlockPos> placedLeaves,
            int targetCount
    ) {
        List<BlockPos> podCandidates = new ArrayList<>();
        for (BlockPos leafPos : placedLeaves) {
            BlockPos podPos = leafPos.below();
            BlockPos belowPod = podPos.below();
            if (!level.ensureCanWrite(podPos) || !level.ensureCanWrite(belowPod)) {
                continue;
            }
            if (!level.getFluidState(podPos).isEmpty()) {
                continue;
            }
            if (level.getBlockState(podPos).isAir() && level.getBlockState(belowPod).isAir()) {
                podCandidates.add(podPos);
            }
        }

        if (podCandidates.isEmpty()) {
            return;
        }

        // Fisher-Yates shuffle
        for (int i = podCandidates.size() - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            BlockPos tmp = podCandidates.get(i);
            podCandidates.set(i, podCandidates.get(j));
            podCandidates.set(j, tmp);
        }

        BlockState ripePod = ModBlocks.CINDERBARK_POD.get()
                .defaultBlockState()
                .setValue(CinderbarkPodBlock.AGE, 2);

        List<BlockPos> placed = new ArrayList<>(targetCount);
        List<BlockPos> deferred = new ArrayList<>();

        for (BlockPos candidate : podCandidates) {
            if (placed.size() >= targetCount) {
                break;
            }
            if (isNearAnyXZ(candidate, placed, 1)) {
                deferred.add(candidate);
                continue;
            }
            level.setBlock(candidate, ripePod, Block.UPDATE_ALL);
            placed.add(candidate);
        }

        for (BlockPos candidate : deferred) {
            if (placed.size() >= targetCount) {
                break;
            }
            level.setBlock(candidate, ripePod, Block.UPDATE_ALL);
            placed.add(candidate);
        }
    }

    private static boolean isNearAnyXZ(BlockPos pos, List<BlockPos> others, int maxManhattan) {
        for (BlockPos other : others) {
            int manhattan = Math.abs(pos.getX() - other.getX()) + Math.abs(pos.getZ() - other.getZ());
            if (manhattan <= maxManhattan) {
                return true;
            }
        }
        return false;
    }
}
