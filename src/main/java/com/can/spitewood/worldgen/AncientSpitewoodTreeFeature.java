package com.can.spitewood.worldgen;

import com.can.spitewood.block.AmbushTreeCoreBlock;
import com.can.spitewood.registry.ModBlocks;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Generates an Ancient 2x2 Spitewood giant tree (13-19 blocks tall) with:
 * <ul>
 *   <li>A gnarled leaning 2x2 {@code spitewood_log} trunk with sturdy root buttresses at {@code y=0..1}.</li>
 *   <li>1-2 {@code ambush_tree_core[disarmed=false]} blocks embedded on outer trunk faces at {@code y+2..y+3}.</li>
 *   <li>Lower gnarled boughs and a towering layered {@code spitewood_leaves} canopy with exact BFS leaf distances.</li>
 *   <li>2-4 {@code hanging_grapple_vine} chains (2-6 blocks long, {@code tip=true} on bottom) with reachable open air over solid ground.</li>
 * </ul>
 */
public class AncientSpitewoodTreeFeature extends Feature<NoneFeatureConfiguration> {
    public AncientSpitewoodTreeFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        BlockPos origin = context.origin();
        RandomSource random = context.random();

        int height = 13 + random.nextInt(7); // 13..19 blocks tall
        if (origin.getY() <= level.getMinBuildHeight() + 3
                || origin.getY() + height + 5 >= level.getMaxBuildHeight()) {
            return false;
        }

        if (!AncientCinderbarkTreeFeature.validate2x2BaseSoil(level, origin)
                || (level instanceof WorldGenRegion
                && AncientCinderbarkTreeFeature.hasNearbyTrunkLogs(level, origin, 4))) {
            return false;
        }

        Direction leanDir = Direction.Plane.HORIZONTAL.getRandomDirection(random);
        Direction lateralDir = random.nextBoolean() ? leanDir.getClockWise() : leanDir.getCounterClockWise();
        int leanAmount = 1 + random.nextInt(3); // 1..3 blocks horizontal lean
        boolean addLateralTwist = random.nextBoolean();

        int[] offsetX = new int[height];
        int[] offsetZ = new int[height];
        AncientCinderbarkTreeFeature.computeSmoothLeanPath(
                height, leanDir, leanAmount, lateralDir, addLateralTwist, offsetX, offsetZ
        );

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

        BlockState verticalLog = ModBlocks.SPITEWOOD_LOG.get()
                .defaultBlockState()
                .setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
        BlockState ambushCore = ModBlocks.AMBUSH_TREE_CORE.get()
                .defaultBlockState()
                .setValue(AmbushTreeCoreBlock.DISARMED, false);
        BlockState baseLeaves = ModBlocks.SPITEWOOD_LEAVES.get()
                .defaultBlockState()
                .setValue(LeavesBlock.PERSISTENT, false);

        Set<BlockPos> placedLogs = new HashSet<>();
        Set<BlockPos> leafCandidates = new HashSet<>();

        // Ground the 2x2 base columns and convert grass beneath trunk to dirt
        AncientCinderbarkTreeFeature.ground2x2Base(level, origin, verticalLog, placedLogs);

        // Choose 1-2 outer trunk corner columns for Ambush Tree Cores at y+2 and y+3
        int coreCount = 1 + random.nextInt(2); // 1 or 2 cores
        int firstCorner = random.nextInt(4);
        int core1Ox = firstCorner & 1;
        int core1Oz = (firstCorner >> 1) & 1;
        // Place second core on diagonally opposite outer corner at y+3 for 360-degree ambush coverage
        int core2Ox = 1 - core1Ox;
        int core2Oz = 1 - core1Oz;

        // Place leaning 2x2 trunk with 1-2 embedded Ambush Tree Cores
        for (int dy = 0; dy < height; dy++) {
            int cx = origin.getX() + offsetX[dy];
            int cz = origin.getZ() + offsetZ[dy];
            for (int ox = 0; ox <= 1; ox++) {
                for (int oz = 0; oz <= 1; oz++) {
                    BlockPos pos = new BlockPos(cx + ox, origin.getY() + dy, cz + oz);
                    boolean isCore1 = (dy == 2 && ox == core1Ox && oz == core1Oz);
                    boolean isCore2 = (coreCount == 2 && dy == 3 && ox == core2Ox && oz == core2Oz);
                    BlockState state = (isCore1 || isCore2) ? ambushCore : verticalLog;
                    level.setBlock(pos, state, Block.UPDATE_ALL);
                    placedLogs.add(pos);
                }
            }
        }

        // Place sturdy root-buttress logs at base y=0..1 (leaves y+2..y+3 Ambush Cores completely unobstructed)
        AncientCinderbarkTreeFeature.placeRootButtresses(level, origin, random, verticalLog, placedLogs);

        // Place 2 gnarled lower side boughs at y+6..y+8 wrapped cleanly in foliage
        int lowerBoughCount = 2;
        Direction[] dirs = new Direction[]{Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        AncientCinderbarkTreeFeature.shuffleDirections(dirs, random);
        for (int i = 0; i < lowerBoughCount; i++) {
            Direction boughDir = dirs[i];
            int boughY = 6 + random.nextInt(3);
            int boughLen = 2;
            int trunkX = origin.getX() + offsetX[boughY];
            int trunkZ = origin.getZ() + offsetZ[boughY];
            BlockPos anchor = AncientCinderbarkTreeFeature.pickTrunkFaceAnchor(
                    trunkX, origin.getY() + boughY, trunkZ, boughDir, random
            );
            BlockPos tip = AncientCinderbarkTreeFeature.placeBranch(
                    level, anchor, boughDir, boughLen, 0,
                    ModBlocks.SPITEWOOD_LOG.get(), placedLogs
            );
            AncientCinderbarkTreeFeature.encloseBranchTip(level, tip, placedLogs, leafCandidates);
            AncientCinderbarkTreeFeature.encloseBranchTip(
                    level, tip.relative(boughDir.getOpposite()), placedLogs, leafCandidates
            );
            AncientCinderbarkTreeFeature.addLeafCluster(level, tip, 2, 1, 2, random, placedLogs, leafCandidates);
        }

        // Place 4 compact upper canopy boughs tucked cleanly inside the massive layered Spitewood crown
        int upperCrownBaseY = height - 4;
        for (int i = 0; i < 4; i++) {
            Direction boughDir = dirs[i];
            int boughY = Math.max(upperCrownBaseY, Math.min(height - 2, upperCrownBaseY + random.nextInt(3)));
            int boughLen = 1 + random.nextInt(2);
            int trunkX = origin.getX() + offsetX[boughY];
            int trunkZ = origin.getZ() + offsetZ[boughY];
            BlockPos anchor = AncientCinderbarkTreeFeature.pickTrunkFaceAnchor(
                    trunkX, origin.getY() + boughY, trunkZ, boughDir, random
            );
            BlockPos tip = AncientCinderbarkTreeFeature.placeBranch(
                    level, anchor, boughDir, boughLen, 0,
                    ModBlocks.SPITEWOOD_LOG.get(), placedLogs
            );
            AncientCinderbarkTreeFeature.encloseBranchTip(level, tip, placedLogs, leafCandidates);
        }

        // Build wide layered main canopy around the leaned trunk top
        int topX = origin.getX() + offsetX[height - 1];
        int topZ = origin.getZ() + offsetZ[height - 1];
        AncientCinderbarkTreeFeature.addLayeredCrown(
                level, origin.getY(), height, topX + 0.5, topZ + 0.5, random, placedLogs, leafCandidates
        );

        // Place all valid leaves with exact multi-source BFS distance (1..6) so zero leaves decay
        Set<BlockPos> placedLeaves = AncientCinderbarkTreeFeature.placeLeavesWithDistances(
                level, placedLogs, leafCandidates, baseLeaves
        );

        // Place 2-4 Hanging Grapple Vine chains (2-6 blocks long, tip=true on bottom) with reachable ground below
        AncientCinderbarkTreeFeature.placeHangingGrappleVines(
                level, origin, random, placedLeaves, Collections.emptySet(), 2 + random.nextInt(3)
        );

        return true;
    }
}
