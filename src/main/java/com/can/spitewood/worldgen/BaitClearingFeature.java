package com.can.spitewood.worldgen;

import com.can.spitewood.block.BaitBerryBushBlock;
import com.can.spitewood.registry.ModBlocks;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * Natural Bait Clearing set-piece inside Spitewood Forest:
 * - Small mossy clearing with a ripe (AGE=3) Bait Berry Bush at center
 * - 3-4 Ambush Trees ringing the clearing at 6-10 blocks radius
 * - 2-3 Catapult Shrooms and Snare Vines scattered around the approach
 */
public class BaitClearingFeature extends Feature<NoneFeatureConfiguration> {
    public BaitClearingFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        BlockPos origin = context.origin();
        RandomSource random = context.random();

        if (!level.ensureCanWrite(origin)) {
            return false;
        }

        BlockState centerGround = level.getBlockState(origin.below());
        if (!SpitewoodTreeFeature.isValidTreeSoil(centerGround)) {
            return false;
        }
        if (!level.getFluidState(origin).isEmpty() || !level.getFluidState(origin.below()).isEmpty()) {
            return false;
        }
        if (!isClearPlantSpot(level.getBlockState(origin)) || !level.getBlockState(origin.above()).isAir()) {
            return false;
        }

        // 1. Sculpt a subtle mossy clearing floor (radius 4)
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                int distSq = dx * dx + dz * dz;
                if (distSq > 16) {
                    continue;
                }
                BlockPos surface = findLocalSurface(level, origin.getX() + dx, origin.getZ() + dz, origin.getY(), 2);
                if (surface == null || !level.ensureCanWrite(surface) || !level.ensureCanWrite(surface.below())) {
                    continue;
                }
                if (!level.getFluidState(surface).isEmpty()) {
                    continue;
                }

                // Clear low clutter right around the center so the glowing berry bush draws the eye
                if (distSq <= 9 && isLowClutter(level.getBlockState(surface))) {
                    level.setBlock(surface, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }

                if (distSq <= 12) {
                    float roll = random.nextFloat();
                    if (roll < 0.55F) {
                        level.setBlock(surface.below(), Blocks.MOSS_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
                    } else if (roll < 0.80F) {
                        level.setBlock(surface.below(), Blocks.PODZOL.defaultBlockState(), Block.UPDATE_ALL);
                    }
                }
            }
        }

        // 2. Place the ripe center Bait Berry Bush (AGE = 3)
        BlockState ripeBaitBerry = ModBlocks.BAIT_BERRY_BUSH.get()
                .defaultBlockState()
                .setValue(BaitBerryBushBlock.AGE, 3);
        level.setBlock(origin, ripeBaitBerry, Block.UPDATE_ALL);

        // 3. Place 3-4 Ambush Trees around 6-10 blocks radius
        int desiredTrees = 3 + random.nextInt(2);
        double baseAngle = random.nextDouble() * Math.PI * 2.0;
        int placedTrees = 0;

        for (int i = 0; i < desiredTrees; i++) {
            double angle = baseAngle + (i * (Math.PI * 2.0 / desiredTrees)) + (random.nextDouble() - 0.5) * 0.45;
            boolean placed = false;

            for (int attempt = 0; attempt < 4 && !placed; attempt++) {
                double radius = 6.0 + random.nextDouble() * 4.0; // 6-10 blocks
                int tx = origin.getX() + (int) Math.round(Math.cos(angle) * radius);
                int tz = origin.getZ() + (int) Math.round(Math.sin(angle) * radius);

                BlockPos probe = new BlockPos(tx, origin.getY(), tz);
                if (!level.ensureCanWrite(probe)) {
                    continue;
                }

                BlockPos treePos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, probe);
                if (Math.abs(treePos.getY() - origin.getY()) > 4) {
                    continue;
                }
                if (!level.getFluidState(treePos).isEmpty() || !level.getFluidState(treePos.below()).isEmpty()) {
                    continue;
                }

                if (SpitewoodTreeFeature.placeTree(level, treePos, random, true)) {
                    placed = true;
                    placedTrees++;
                }
            }
        }

        // 4. Place 2-3 perimeter traps (mix of Catapult Shrooms and Snare Vines)
        int trapCount = 2 + random.nextInt(2);
        int placedTraps = 0;
        BlockState shroomState = ModBlocks.CATAPULT_SHROOM.get().defaultBlockState();
        BlockState snareState = ModBlocks.SNARE_VINE.get().defaultBlockState();

        for (int attempt = 0; attempt < 16 && placedTraps < trapCount; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double radius = 2.5 + random.nextDouble() * 3.0; // 2.5-5.5 blocks around bait
            int px = origin.getX() + (int) Math.round(Math.cos(angle) * radius);
            int pz = origin.getZ() + (int) Math.round(Math.sin(angle) * radius);

            BlockPos spot = findLocalSurface(level, px, pz, origin.getY(), 2);
            if (spot == null || spot.equals(origin) || !level.ensureCanWrite(spot)) {
                continue;
            }
            if (!level.getFluidState(spot).isEmpty() || !isClearPlantSpot(level.getBlockState(spot))) {
                continue;
            }

            // Guarantee a mix: first trap shroom, second snare, third random
            BlockState trapState;
            if (placedTraps == 0) {
                trapState = shroomState;
            } else if (placedTraps == 1) {
                trapState = snareState;
            } else {
                trapState = random.nextBoolean() ? shroomState : snareState;
            }

            level.setBlock(spot, trapState, Block.UPDATE_ALL);
            placedTraps++;
        }

        return placedTrees > 0 || placedTraps > 0;
    }

    private static BlockPos findLocalSurface(WorldGenLevel level, int x, int z, int refY, int maxDeltaY) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = refY + maxDeltaY; y >= refY - maxDeltaY; y--) {
            pos.set(x, y, z);
            if (!level.ensureCanWrite(pos)) {
                return null;
            }
            BlockState at = level.getBlockState(pos);
            BlockState below = level.getBlockState(pos.below());
            if ((at.isAir() || isLowClutter(at)) && SpitewoodTreeFeature.isValidTreeSoil(below)) {
                return pos.immutable();
            }
        }
        return null;
    }

    private static boolean isClearPlantSpot(BlockState state) {
        return state.isAir() || isLowClutter(state);
    }

    private static boolean isLowClutter(BlockState state) {
        return state.is(BlockTags.REPLACEABLE_BY_TREES)
                || state.is(BlockTags.FLOWERS)
                || state.is(Blocks.MOSS_CARPET)
                || state.canBeReplaced();
    }
}
