package com.can.spitewood.worldgen;

import com.can.spitewood.block.CinderbarkPodBlock;
import com.can.spitewood.block.HangingGrappleVineBlock;
import com.can.spitewood.registry.ModBlocks;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.WorldGenRegion;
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
 * Generates an Ancient 2x2 Cinderbark giant tree (14-20 blocks tall) with:
 * <ul>
 *   <li>A sturdy 2x2 trunk with root-buttress logs at {@code y=0..1}, leaning smoothly 1-3 blocks horizontally as it climbs.</li>
 *   <li>Gnarled lower side boughs and a wide multi-layered {@code cinderbark_leaves} canopy with exact BFS leaf distances.</li>
 *   <li>2-4 ripe {@code cinderbark_pod[age=2]} hanging beneath canopy leaves.</li>
 *   <li>2-3 {@code hanging_grapple_vine} chains (2-6 blocks long, {@code tip=true} on bottom block) with reachable open air over solid ground.</li>
 * </ul>
 */
public class AncientCinderbarkTreeFeature extends Feature<NoneFeatureConfiguration> {
    public AncientCinderbarkTreeFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        BlockPos origin = context.origin();
        RandomSource random = context.random();

        int height = 14 + random.nextInt(7); // 14..20 blocks tall
        if (origin.getY() <= level.getMinBuildHeight() + 3
                || origin.getY() + height + 5 >= level.getMaxBuildHeight()) {
            return false;
        }

        // Validate 2x2 base soil (all 4 corners grounded) and enforce trunk breathing room during chunkgen only
        if (!validate2x2BaseSoil(level, origin)
                || (level instanceof WorldGenRegion && hasNearbyTrunkLogs(level, origin, 4))) {
            return false;
        }

        Direction leanDir = Direction.Plane.HORIZONTAL.getRandomDirection(random);
        Direction lateralDir = random.nextBoolean() ? leanDir.getClockWise() : leanDir.getCounterClockWise();
        int leanAmount = 1 + random.nextInt(3); // 1..3 blocks horizontal lean
        boolean addLateralTwist = random.nextBoolean();

        // Precompute smooth trunk path per Y level (at most 1-block single-axis shift per step -> always 6-connected)
        int[] offsetX = new int[height];
        int[] offsetZ = new int[height];
        computeSmoothLeanPath(height, leanDir, leanAmount, lateralDir, addLateralTwist, offsetX, offsetZ);

        // Verify clearance along the 2x2 climbing trunk path
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dy = 0; dy < height; dy++) {
            for (int ox = 0; ox <= 1; ox++) {
                for (int oz = 0; oz <= 1; oz++) {
                    cursor.set(origin.getX() + offsetX[dy] + ox, origin.getY() + dy, origin.getZ() + offsetZ[dy] + oz);
                    if (!level.ensureCanWrite(cursor)
                            || !SpitewoodTreeFeature.isReplaceableForTree(level.getBlockState(cursor))) {
                        return false;
                    }
                }
            }
        }

        BlockState verticalLog = ModBlocks.CINDERBARK_LOG.get()
                .defaultBlockState()
                .setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
        BlockState baseLeaves = ModBlocks.CINDERBARK_LEAVES.get()
                .defaultBlockState()
                .setValue(LeavesBlock.PERSISTENT, false);

        Set<BlockPos> placedLogs = new HashSet<>();
        Set<BlockPos> leafCandidates = new HashSet<>();

        // Ground the 2x2 base columns and convert grass beneath trunk to dirt
        ground2x2Base(level, origin, verticalLog, placedLogs);

        // Place leaning 2x2 trunk
        for (int dy = 0; dy < height; dy++) {
            int cx = origin.getX() + offsetX[dy];
            int cz = origin.getZ() + offsetZ[dy];
            for (int ox = 0; ox <= 1; ox++) {
                for (int oz = 0; oz <= 1; oz++) {
                    BlockPos pos = new BlockPos(cx + ox, origin.getY() + dy, cz + oz);
                    level.setBlock(pos, verticalLog, Block.UPDATE_ALL);
                    placedLogs.add(pos);
                }
            }
        }

        // Place sturdy root-buttress logs at base y=0..1 around the 2x2 perimeter
        placeRootButtresses(level, origin, random, verticalLog, placedLogs);

        // Place 2 gnarled lower side boughs at y+6..y+8 wrapped cleanly in foliage
        int lowerBoughCount = 2;
        Direction[] dirs = new Direction[]{Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        shuffleDirections(dirs, random);
        for (int i = 0; i < lowerBoughCount; i++) {
            Direction boughDir = dirs[i];
            int boughY = 6 + random.nextInt(3); // y+6..y+8
            int boughLen = 2;
            int trunkX = origin.getX() + offsetX[boughY];
            int trunkZ = origin.getZ() + offsetZ[boughY];
            BlockPos anchor = pickTrunkFaceAnchor(trunkX, origin.getY() + boughY, trunkZ, boughDir, random);
            BlockPos tip = placeBranch(level, anchor, boughDir, boughLen, 0,
                    ModBlocks.CINDERBARK_LOG.get(), placedLogs);
            encloseBranchTip(level, tip, placedLogs, leafCandidates);
            encloseBranchTip(level, tip.relative(boughDir.getOpposite()), placedLogs, leafCandidates);
            addLeafCluster(level, tip, 2, 1, 2, random, placedLogs, leafCandidates);
        }

        // Place 4 compact upper canopy boughs tucked cleanly inside the wide layered crown
        int upperCrownBaseY = height - 4;
        for (int i = 0; i < 4; i++) {
            Direction boughDir = dirs[i];
            int boughY = Math.max(upperCrownBaseY, Math.min(height - 2, upperCrownBaseY + random.nextInt(3)));
            int boughLen = 1 + random.nextInt(2); // 1..2 blocks so cut ends stay tucked inside crown
            int trunkX = origin.getX() + offsetX[boughY];
            int trunkZ = origin.getZ() + offsetZ[boughY];
            BlockPos anchor = pickTrunkFaceAnchor(trunkX, origin.getY() + boughY, trunkZ, boughDir, random);
            BlockPos tip = placeBranch(level, anchor, boughDir, boughLen, 0,
                    ModBlocks.CINDERBARK_LOG.get(), placedLogs);
            encloseBranchTip(level, tip, placedLogs, leafCandidates);
        }

        // Build wide layered main canopy around the leaned trunk top
        int topX = origin.getX() + offsetX[height - 1];
        int topZ = origin.getZ() + offsetZ[height - 1];
        double crownCenterX = topX + 0.5;
        double crownCenterZ = topZ + 0.5;

        addLayeredCrown(level, origin.getY(), height, crownCenterX, crownCenterZ, random, placedLogs, leafCandidates);

        // Place all valid leaves with exact multi-source BFS distance (1..6) so zero leaves decay
        Set<BlockPos> placedLeaves = placeLeavesWithDistances(level, placedLogs, leafCandidates, baseLeaves);

        // Place 2-4 ripe age=2 Cinderbark Pods under canopy leaves (preferring reachable lower/mid canopy)
        Set<BlockPos> occupiedUnderLeaf = placeRipePods(
                level, origin, height, random, placedLeaves, 2 + random.nextInt(3)
        );

        // Place 2-3 Hanging Grapple Vine chains (2-6 blocks long, tip=true on bottom) with reachable ground below
        placeHangingGrappleVines(
                level, origin, random, placedLeaves, occupiedUnderLeaf, 2 + random.nextInt(2)
        );

        return true;
    }

    static boolean validate2x2BaseSoil(WorldGenLevel level, BlockPos origin) {
        BlockPos originBelow = origin.below();
        if (!level.ensureCanWrite(origin) || !level.ensureCanWrite(originBelow)) {
            return false;
        }
        BlockState originGround = level.getBlockState(originBelow);
        if (!originGround.getFluidState().isEmpty() || !SpitewoodTreeFeature.isValidTreeSoil(originGround)) {
            return false;
        }

        for (int ox = 0; ox <= 1; ox++) {
            for (int oz = 0; oz <= 1; oz++) {
                BlockPos cell = origin.offset(ox, 0, oz);
                if (!level.ensureCanWrite(cell) || !level.getFluidState(cell).isEmpty()) {
                    return false;
                }
                if (!hasGroundedCornerSupport(level, cell)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean hasGroundedCornerSupport(WorldGenLevel level, BlockPos cell) {
        // Every 2x2 corner must stand on valid soil at y-1 OR reach solid non-fluid ground
        // within y-2..y-3 with only dry replaceable blocks in between (never over cliffs, caves, or fluids).
        for (int depth = 1; depth <= 3; depth++) {
            BlockPos probe = cell.below(depth);
            if (probe.getY() < level.getMinBuildHeight() || !level.ensureCanWrite(probe)) {
                return false;
            }
            BlockState state = level.getBlockState(probe);
            if (!state.getFluidState().isEmpty()) {
                return false;
            }
            if (depth == 1 && SpitewoodTreeFeature.isValidTreeSoil(state)) {
                return true;
            }
            if (isSolidNonFluidGround(level, probe, state)) {
                return true;
            }
            if (!SpitewoodTreeFeature.isReplaceableForTree(state)) {
                return false;
            }
        }
        return false;
    }

    static boolean isSolidNonFluidGround(WorldGenLevel level, BlockPos pos, BlockState state) {
        return state.getFluidState().isEmpty()
                && !state.is(BlockTags.LEAVES)
                && !state.is(BlockTags.LOGS)
                && !state.is(ModBlocks.AMBUSH_TREE_CORE.get())
                && !state.is(ModBlocks.TIMBER_TRAP_BASE.get())
                && !SpitewoodTreeFeature.isReplaceableForTree(state)
                && (SpitewoodTreeFeature.isValidTreeSoil(state)
                || state.isFaceSturdy(level, pos, Direction.UP));
    }

    /**
     * Enforces breathing room around 2x2 giant trunks so nearby giant trees do not fuse
     * into solid walls of logs and forest floor paths remain open underneath.
     */
    static boolean hasNearbyTrunkLogs(WorldGenLevel level, BlockPos origin, int margin) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dy = 0; dy <= 5; dy++) {
            int y = origin.getY() + dy;
            for (int dx = -margin; dx <= margin + 1; dx++) {
                for (int dz = -margin; dz <= margin + 1; dz++) {
                    cursor.set(origin.getX() + dx, y, origin.getZ() + dz);
                    if (!level.ensureCanWrite(cursor)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(cursor);
                    if (state.is(BlockTags.LOGS)
                            || state.is(ModBlocks.AMBUSH_TREE_CORE.get())
                            || state.is(ModBlocks.TIMBER_TRAP_BASE.get())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Wraps a branch end with guaranteed leaf candidates so cut log faces never poke bare outside the canopy.
     */
    static void encloseBranchTip(
            WorldGenLevel level,
            BlockPos tip,
            Set<BlockPos> placedLogs,
            Set<BlockPos> leafCandidates
    ) {
        for (Direction dir : Direction.values()) {
            tryAddLeafCandidate(level, tip.relative(dir), placedLogs, leafCandidates);
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 && dz != 0) {
                    tryAddLeafCandidate(level, tip.offset(dx, 0, dz), placedLogs, leafCandidates);
                    tryAddLeafCandidate(level, tip.offset(dx, 1, dz), placedLogs, leafCandidates);
                }
            }
        }
    }

    static void computeSmoothLeanPath(
            int height,
            Direction leanDir,
            int leanAmount,
            Direction lateralDir,
            boolean addLateralTwist,
            int[] offsetX,
            int[] offsetZ
    ) {
        int curX = 0;
        int curZ = 0;
        int curPrimary = 0;
        int curLateral = 0;
        int lateralTarget = addLateralTwist ? 1 : 0;

        for (int dy = 0; dy < height; dy++) {
            if (dy >= 4) {
                float progress = (float) (dy - 3) / Math.max(1, height - 4);
                int desiredPrimary = Math.min(leanAmount, Math.round(leanAmount * progress * progress));
                int desiredLateral = (lateralTarget > 0 && dy >= (height * 2) / 3) ? 1 : 0;

                // Never shift primary and lateral on the exact same Y step so layers remain 6-connected
                if (desiredPrimary > curPrimary) {
                    curPrimary++;
                    curX += leanDir.getStepX();
                    curZ += leanDir.getStepZ();
                } else if (desiredLateral > curLateral) {
                    curLateral++;
                    curX += lateralDir.getStepX();
                    curZ += lateralDir.getStepZ();
                }
            }
            offsetX[dy] = curX;
            offsetZ[dy] = curZ;
        }
    }

    static void ground2x2Base(
            WorldGenLevel level,
            BlockPos origin,
            BlockState verticalLog,
            Set<BlockPos> placedLogs
    ) {
        for (int ox = 0; ox <= 1; ox++) {
            for (int oz = 0; oz <= 1; oz++) {
                boolean filledAll = true;
                for (int depth = 1; depth <= 3; depth++) {
                    BlockPos pos = origin.offset(ox, -depth, oz);
                    if (pos.getY() < level.getMinBuildHeight() || !level.ensureCanWrite(pos)) {
                        filledAll = false;
                        break;
                    }
                    BlockState state = level.getBlockState(pos);
                    if (!state.getFluidState().isEmpty()) {
                        filledAll = false;
                        break;
                    }
                    if (SpitewoodTreeFeature.isReplaceableForTree(state)) {
                        level.setBlock(pos, verticalLog, Block.UPDATE_ALL);
                        placedLogs.add(pos);
                    } else {
                        if (state.is(Blocks.GRASS_BLOCK)) {
                            level.setBlock(pos, Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
                        }
                        filledAll = false;
                        break;
                    }
                }
                if (filledAll) {
                    BlockPos belowMax = origin.offset(ox, -4, oz);
                    if (belowMax.getY() >= level.getMinBuildHeight()
                            && level.ensureCanWrite(belowMax)
                            && level.getBlockState(belowMax).is(Blocks.GRASS_BLOCK)) {
                        level.setBlock(belowMax, Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
                    }
                }
            }
        }
    }

    static void placeRootButtresses(
            WorldGenLevel level,
            BlockPos origin,
            RandomSource random,
            BlockState verticalLog,
            Set<BlockPos> placedLogs
    ) {
        int[][] sides = {
                {-1, 0, -1, 1},
                {2, 0, 2, 1},
                {0, -1, 1, -1},
                {0, 2, 1, 2}
        };

        // Shuffle perimeter sides and place 2-3 clean ground-hugging root buttresses
        for (int i = sides.length - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            int[] tmp = sides[i];
            sides[i] = sides[j];
            sides[j] = tmp;
        }

        int count = 2 + random.nextInt(2); // 2..3 roots max, at most 1 per side
        for (int i = 0; i < count; i++) {
            int[] side = sides[i];
            boolean pickSecond = random.nextBoolean();
            int rx = pickSecond ? side[2] : side[0];
            int rz = pickSecond ? side[3] : side[1];
            placeSingleButtress(level, origin.offset(rx, 0, rz), random, verticalLog, placedLogs);
        }
    }

    private static void placeSingleButtress(
            WorldGenLevel level,
            BlockPos rootPos,
            RandomSource random,
            BlockState verticalLog,
            Set<BlockPos> placedLogs
    ) {
        BlockPos below = rootPos.below();
        BlockPos below2 = below.below();
        if (!level.ensureCanWrite(rootPos) || !level.ensureCanWrite(below) || !level.ensureCanWrite(below2)) {
            return;
        }
        BlockState rootState = level.getBlockState(rootPos);
        if (!rootState.getFluidState().isEmpty() || !SpitewoodTreeFeature.isReplaceableForTree(rootState)) {
            return;
        }

        // Only place root buttress if it rests solidly on non-fluid ground within 1 block below
        BlockState belowState = level.getBlockState(below);
        if (!belowState.getFluidState().isEmpty()) {
            return;
        }
        if (SpitewoodTreeFeature.isReplaceableForTree(belowState)) {
            BlockState below2State = level.getBlockState(below2);
            if (!isSolidNonFluidGround(level, below2, below2State)) {
                return;
            }
            level.setBlock(below, verticalLog, Block.UPDATE_ALL);
            placedLogs.add(below);
            if (below2State.is(Blocks.GRASS_BLOCK)) {
                level.setBlock(below2, Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
            }
        } else if (!isSolidNonFluidGround(level, below, belowState)) {
            return;
        } else if (belowState.is(Blocks.GRASS_BLOCK)) {
            level.setBlock(below, Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
        }

        level.setBlock(rootPos, verticalLog, Block.UPDATE_ALL);
        placedLogs.add(rootPos);

        // 30% chance to rise to y+1 as a subtle root knee
        if (random.nextFloat() < 0.30F) {
            BlockPos upperRoot = rootPos.above();
            if (level.ensureCanWrite(upperRoot)) {
                BlockState upperState = level.getBlockState(upperRoot);
                if (upperState.getFluidState().isEmpty()
                        && SpitewoodTreeFeature.isReplaceableForTree(upperState)) {
                    level.setBlock(upperRoot, verticalLog, Block.UPDATE_ALL);
                    placedLogs.add(upperRoot);
                }
            }
        }
    }

    static BlockPos pickTrunkFaceAnchor(int trunkX, int y, int trunkZ, Direction dir, RandomSource random) {
        int ox = dir == Direction.EAST ? 1 : (dir == Direction.WEST ? 0 : random.nextInt(2));
        int oz = dir == Direction.SOUTH ? 1 : (dir == Direction.NORTH ? 0 : random.nextInt(2));
        return new BlockPos(trunkX + ox, y, trunkZ + oz);
    }

    static BlockPos placeBranch(
            WorldGenLevel level,
            BlockPos anchor,
            Direction dir,
            int length,
            int riseAtTip,
            Block logBlock,
            Set<BlockPos> placedLogs
    ) {
        BlockState horizLog = logBlock.defaultBlockState().setValue(RotatedPillarBlock.AXIS, dir.getAxis());
        BlockState vertLog = logBlock.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);

        BlockPos current = anchor;
        for (int step = 1; step <= length; step++) {
            BlockPos next = current.relative(dir);
            if (!level.ensureCanWrite(next)
                    || !SpitewoodTreeFeature.isReplaceableForTree(level.getBlockState(next))) {
                break;
            }
            level.setBlock(next, horizLog, Block.UPDATE_ALL);
            placedLogs.add(next);
            current = next;

            if (riseAtTip > 0 && step == length) {
                BlockPos up = current.above();
                if (level.ensureCanWrite(up)
                        && SpitewoodTreeFeature.isReplaceableForTree(level.getBlockState(up))) {
                    level.setBlock(up, vertLog, Block.UPDATE_ALL);
                    placedLogs.add(up);
                    current = up;
                }
            }
        }
        return current;
    }

    static void addLeafCluster(
            WorldGenLevel level,
            BlockPos center,
            int radiusXZ,
            int downY,
            int upY,
            RandomSource random,
            Set<BlockPos> placedLogs,
            Set<BlockPos> leafCandidates
    ) {
        for (int dy = -downY; dy <= upY; dy++) {
            double layerRadius = (dy == upY || dy == -downY) ? radiusXZ - 0.45 : radiusXZ + 0.25;
            for (int dx = -radiusXZ; dx <= radiusXZ; dx++) {
                for (int dz = -radiusXZ; dz <= radiusXZ; dz++) {
                    double distSq = dx * dx + dz * dz;
                    if (distSq > layerRadius * layerRadius) {
                        continue;
                    }
                    if (distSq > (layerRadius - 0.6) * (layerRadius - 0.6) && random.nextFloat() < 0.30F) {
                        continue;
                    }
                    BlockPos pos = center.offset(dx, dy, dz);
                    tryAddLeafCandidate(level, pos, placedLogs, leafCandidates);
                }
            }
        }
    }

    static void addLayeredCrown(
            WorldGenLevel level,
            int originY,
            int height,
            double centerX,
            double centerZ,
            RandomSource random,
            Set<BlockPos> placedLogs,
            Set<BlockPos> leafCandidates
    ) {
        int startDy = height - 5;
        int endDy = height + 2;

        for (int dy = startDy; dy <= endDy; dy++) {
            int relY = dy - startDy; // 0..7
            double radius;
            float edgeSkipChance;
            switch (relY) {
                case 0 -> {
                    radius = 3.8;
                    edgeSkipChance = 0.45F;
                }
                case 1 -> {
                    radius = 4.8;
                    edgeSkipChance = 0.25F;
                }
                case 2 -> {
                    radius = 5.1;
                    edgeSkipChance = 0.22F;
                }
                case 3 -> {
                    radius = 4.5;
                    edgeSkipChance = 0.25F;
                }
                case 4 -> {
                    radius = 3.9;
                    edgeSkipChance = 0.28F;
                }
                case 5 -> {
                    radius = 3.1;
                    edgeSkipChance = 0.30F;
                }
                case 6 -> {
                    radius = 2.1;
                    edgeSkipChance = 0.30F;
                }
                default -> {
                    radius = 1.25;
                    edgeSkipChance = 0.35F;
                }
            }

            int ceilR = (int) Math.ceil(radius);
            int baseX = (int) Math.floor(centerX);
            int baseZ = (int) Math.floor(centerZ);

            for (int x = baseX - ceilR; x <= baseX + ceilR + 1; x++) {
                for (int z = baseZ - ceilR; z <= baseZ + ceilR + 1; z++) {
                    double ddx = (x + 0.5) - centerX;
                    double ddz = (z + 0.5) - centerZ;
                    double dist = Math.sqrt(ddx * ddx + ddz * ddz);
                    if (dist > radius) {
                        continue;
                    }
                    if (dist > radius - 0.85 && random.nextFloat() < edgeSkipChance) {
                        continue;
                    }
                    BlockPos pos = new BlockPos(x, originY + dy, z);
                    tryAddLeafCandidate(level, pos, placedLogs, leafCandidates);
                }
            }
        }
    }

    private static void tryAddLeafCandidate(
            WorldGenLevel level,
            BlockPos pos,
            Set<BlockPos> placedLogs,
            Set<BlockPos> leafCandidates
    ) {
        if (placedLogs.contains(pos) || !level.ensureCanWrite(pos)) {
            return;
        }
        if (pos.getY() <= level.getMinBuildHeight() || pos.getY() >= level.getMaxBuildHeight() - 1) {
            return;
        }
        BlockState existing = level.getBlockState(pos);
        if (existing.getFluidState().isEmpty()
                && (existing.isAir() || existing.is(BlockTags.LEAVES) || existing.canBeReplaced())) {
            leafCandidates.add(pos);
        }
    }

    static Set<BlockPos> placeLeavesWithDistances(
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

    private static Set<BlockPos> placeRipePods(
            WorldGenLevel level,
            BlockPos origin,
            int height,
            RandomSource random,
            Set<BlockPos> placedLeaves,
            int targetCount
    ) {
        List<BlockPos> preferred = new ArrayList<>();
        List<BlockPos> fallback = new ArrayList<>();

        for (BlockPos leafPos : placedLeaves) {
            BlockPos podPos = leafPos.below();
            BlockPos belowPod = podPos.below();
            if (!level.ensureCanWrite(podPos) || !level.ensureCanWrite(belowPod)) {
                continue;
            }
            if (podPos.getY() < origin.getY() + 3) {
                continue;
            }
            if (!level.getFluidState(podPos).isEmpty()) {
                continue;
            }
            if (!level.getBlockState(podPos).isAir() || !level.getBlockState(belowPod).isAir()) {
                continue;
            }

            // Prefer lower/mid canopy pods within trunk-shake BFS reach (±16 Y, ±5 XZ)
            int dy = podPos.getY() - origin.getY();
            int dx = Math.abs(podPos.getX() - origin.getX());
            int dz = Math.abs(podPos.getZ() - origin.getZ());
            if (dy <= Math.min(16, height - 2) && dx <= 5 && dz <= 5) {
                preferred.add(podPos);
            } else {
                fallback.add(podPos);
            }
        }

        shufflePositions(preferred, random);
        shufflePositions(fallback, random);

        List<BlockPos> ordered = new ArrayList<>(preferred.size() + fallback.size());
        ordered.addAll(preferred);
        ordered.addAll(fallback);

        BlockState ripePod = ModBlocks.CINDERBARK_POD.get()
                .defaultBlockState()
                .setValue(CinderbarkPodBlock.AGE, 2);

        List<BlockPos> placed = new ArrayList<>(targetCount);
        Set<BlockPos> occupied = new HashSet<>();

        for (BlockPos candidate : ordered) {
            if (placed.size() >= targetCount) {
                break;
            }
            if (isNearAnyXZ(candidate, placed, 2)) {
                continue;
            }
            level.setBlock(candidate, ripePod, Block.UPDATE_ALL);
            placed.add(candidate);
            occupied.add(candidate);
        }

        if (placed.size() < targetCount) {
            for (BlockPos candidate : ordered) {
                if (placed.size() >= targetCount) {
                    break;
                }
                if (occupied.contains(candidate)) {
                    continue;
                }
                level.setBlock(candidate, ripePod, Block.UPDATE_ALL);
                placed.add(candidate);
                occupied.add(candidate);
            }
        }

        return occupied;
    }

    static void placeHangingGrappleVines(
            WorldGenLevel level,
            BlockPos origin,
            RandomSource random,
            Set<BlockPos> placedLeaves,
            Set<BlockPos> excludedTopPositions,
            int targetChains
    ) {
        List<VineCandidate> idealAmbush = new ArrayList<>();
        List<VineCandidate> secondaryAmbush = new ArrayList<>();

        for (BlockPos leafPos : placedLeaves) {
            BlockPos topPos = leafPos.below();
            if (excludedTopPositions.contains(topPos)) {
                continue;
            }
            if (topPos.getY() < origin.getY() + 4) {
                continue;
            }

            // Probe up to 18 blocks down so tall crowns (height 14..20) accurately detect
            // real solid open ground, water/lava, ravines, and lower tree canopies below.
            int airClearance = 0;
            int floorDistance = -1;
            int maxProbe = 18;
            boolean blocked = false;
            for (int i = 0; i < maxProbe; i++) {
                BlockPos probe = topPos.below(i);
                if (!level.ensureCanWrite(probe) || probe.getY() <= level.getMinBuildHeight() + 1) {
                    blocked = true;
                    break;
                }
                if (!level.getFluidState(probe).isEmpty()) {
                    blocked = true;
                    break;
                }
                BlockState probeState = level.getBlockState(probe);
                if (probeState.isAir()) {
                    airClearance++;
                    continue;
                }
                if (probeState.is(BlockTags.LEAVES)
                        || probeState.is(ModBlocks.HANGING_GRAPPLE_VINE.get())
                        || probeState.is(ModBlocks.CINDERBARK_POD.get())) {
                    blocked = true;
                    break;
                }
                if (isSolidNonFluidGround(level, probe, probeState)) {
                    floorDistance = airClearance;
                    break;
                }
                // Allow 1-block-tall dry ground cover (e.g. short grass, fern, snow layer) over solid ground
                if (probeState.canBeReplaced()) {
                    BlockPos belowCover = probe.below();
                    if (level.ensureCanWrite(belowCover) && belowCover.getY() >= level.getMinBuildHeight()) {
                        BlockState belowCoverState = level.getBlockState(belowCover);
                        if (isSolidNonFluidGround(level, belowCover, belowCoverState)) {
                            floorDistance = airClearance + 1;
                            break;
                        }
                    }
                }
                blocked = true;
                break;
            }

            // Need solid open ground below and room for at least a 2-block chain + 2 air blocks
            if (blocked || floorDistance < 4 || airClearance < 4) {
                continue;
            }

            // Require reachable tipToFloor in [2, 5] (HangingGrappleVineBlockEntity.VERTICAL_REACH_DOWN = 3.6,
            // max standing player reach ~5.2). Allow chain length up to 6 to hit the 3-4 sweet spot.
            int minChainLen = Math.max(2, floorDistance - 5);
            int maxChainLen = Math.min(6, Math.min(airClearance - 2, floorDistance - 2));
            if (minChainLen > maxChainLen) {
                continue;
            }

            int prefMin = Math.max(minChainLen, floorDistance - 4);
            int prefMax = Math.min(maxChainLen, floorDistance - 3);
            int chainLen;
            if (prefMin <= prefMax) {
                chainLen = prefMin + random.nextInt(prefMax - prefMin + 1);
            } else {
                chainLen = minChainLen + random.nextInt(maxChainLen - minChainLen + 1);
            }

            int tipToFloor = floorDistance - chainLen;
            if (tipToFloor >= 2 && tipToFloor <= 5) {
                if (tipToFloor == 3 || tipToFloor == 4) {
                    idealAmbush.add(new VineCandidate(topPos, chainLen));
                } else {
                    secondaryAmbush.add(new VineCandidate(topPos, chainLen));
                }
            }
        }

        shuffleVineCandidates(idealAmbush, random);
        shuffleVineCandidates(secondaryAmbush, random);

        List<VineCandidate> ordered = new ArrayList<>(idealAmbush.size() + secondaryAmbush.size());
        ordered.addAll(idealAmbush);
        ordered.addAll(secondaryAmbush);

        BlockState stemState = ModBlocks.HANGING_GRAPPLE_VINE.get()
                .defaultBlockState()
                .setValue(HangingGrappleVineBlock.TIP, false)
                .setValue(HangingGrappleVineBlock.HOLDING, false);
        BlockState tipState = ModBlocks.HANGING_GRAPPLE_VINE.get()
                .defaultBlockState()
                .setValue(HangingGrappleVineBlock.TIP, true)
                .setValue(HangingGrappleVineBlock.HOLDING, false);

        List<BlockPos> placedRoots = new ArrayList<>(targetChains);
        for (VineCandidate candidate : ordered) {
            if (placedRoots.size() >= targetChains) {
                break;
            }
            if (isNearAnyXZ(candidate.topPos, placedRoots, 2)) {
                continue;
            }
            if (!canPlaceVineChain(level, candidate.topPos, candidate.length)) {
                continue;
            }
            for (int i = 0; i < candidate.length; i++) {
                BlockPos segPos = candidate.topPos.below(i);
                BlockState segState = (i == candidate.length - 1) ? tipState : stemState;
                level.setBlock(segPos, segState, Block.UPDATE_CLIENTS);
            }
            placedRoots.add(candidate.topPos);
        }
    }

    private static boolean canPlaceVineChain(WorldGenLevel level, BlockPos topPos, int length) {
        for (int i = 0; i < length + 2; i++) {
            BlockPos p = topPos.below(i);
            if (!level.ensureCanWrite(p) || !level.getFluidState(p).isEmpty() || !level.getBlockState(p).isAir()) {
                return false;
            }
        }
        return true;
    }

    static void shuffleDirections(Direction[] dirs, RandomSource random) {
        for (int i = dirs.length - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            Direction tmp = dirs[i];
            dirs[i] = dirs[j];
            dirs[j] = tmp;
        }
    }

    private static void shufflePositions(List<BlockPos> list, RandomSource random) {
        for (int i = list.size() - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            BlockPos tmp = list.get(i);
            list.set(i, list.get(j));
            list.set(j, tmp);
        }
    }

    private static void shuffleVineCandidates(List<VineCandidate> list, RandomSource random) {
        for (int i = list.size() - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            VineCandidate tmp = list.get(i);
            list.set(i, list.get(j));
            list.set(j, tmp);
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

    private record VineCandidate(BlockPos topPos, int length) {}
}
