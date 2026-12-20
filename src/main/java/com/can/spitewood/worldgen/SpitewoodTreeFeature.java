package com.can.spitewood.worldgen;

import com.can.spitewood.block.AmbushTreeCoreBlock;
import com.can.spitewood.registry.ModBlocks;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

public class SpitewoodTreeFeature extends Feature<NoneFeatureConfiguration> {
    public SpitewoodTreeFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        return placeTree(context.level(), context.origin(), context.random(), false);
    }

    /**
     * Places a Spitewood tree (or an identical-silhouette Ambush Tree when {@code ambush} is true).
     * Trunk height is 5-6 blocks so the eye-level {@code ambush_tree_core} at {@code y+2} always
     * sits cleanly below the canopy with unobstructed line of sight.
     */
    public static boolean placeTree(
            WorldGenLevel level,
            BlockPos origin,
            RandomSource random,
            boolean ambush
    ) {
        int height = 5 + random.nextInt(2); // 5 or 6 blocks tall

        if (origin.getY() <= level.getMinBuildHeight() + 1
                || origin.getY() + height + 2 >= level.getMaxBuildHeight()) {
            return false;
        }

        if (!level.ensureCanWrite(origin)) {
            return false;
        }

        BlockPos belowPos = origin.below();
        BlockState ground = level.getBlockState(belowPos);
        if (!isValidTreeSoil(ground)) {
            return false;
        }

        // Verify trunk column and immediate canopy core have room
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dy = 0; dy <= height + 1; dy++) {
            int checkRadius = dy >= height - 2 ? 1 : 0;
            for (int dx = -checkRadius; dx <= checkRadius; dx++) {
                for (int dz = -checkRadius; dz <= checkRadius; dz++) {
                    cursor.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
                    if (!level.ensureCanWrite(cursor)) {
                        return false;
                    }
                    if (!isReplaceableForTree(level.getBlockState(cursor))) {
                        return false;
                    }
                }
            }
        }

        // Convert grass below trunk to dirt, matching vanilla tree behavior
        if (ground.is(Blocks.GRASS_BLOCK) && level.ensureCanWrite(belowPos)) {
            level.setBlock(belowPos, Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
        }

        BlockState logState = ModBlocks.SPITEWOOD_LOG.get().defaultBlockState();
        BlockState coreState = ModBlocks.AMBUSH_TREE_CORE.get()
                .defaultBlockState()
                .setValue(AmbushTreeCoreBlock.DISARMED, false);
        BlockState baseLeaves = ModBlocks.SPITEWOOD_LEAVES.get()
                .defaultBlockState()
                .setValue(LeavesBlock.PERSISTENT, false);

        // Place trunk: base (y, y+1), eye-level core (y+2) if ambush, upper trunk (y+3..height-1)
        for (int dy = 0; dy < height; dy++) {
            cursor.set(origin.getX(), origin.getY() + dy, origin.getZ());
            BlockState trunkBlock = (ambush && dy == 2) ? coreState : logState;
            level.setBlock(cursor, trunkBlock, Block.UPDATE_ALL);
        }

        // Place canopy layers starting at y + (height - 2), always above y + 2
        int canopyBottom = height - 2;
        for (int dy = canopyBottom; dy <= height + 1; dy++) {
            int relY = dy - canopyBottom; // 0, 1, 2, 3
            int radius = (relY <= 1) ? 2 : 1;

            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx == 0 && dz == 0 && dy < height) {
                        continue; // Keep trunk intact
                    }

                    int absX = Math.abs(dx);
                    int absZ = Math.abs(dz);

                    // Topmost layer is a compact plus-shaped cap
                    if (relY == 3 && absX + absZ > 1) {
                        continue;
                    }

                    // Round off canopy corners organically
                    if (relY == 0 && absX == 2 && absZ == 2 && random.nextFloat() < 0.45F) {
                        continue;
                    }
                    if (relY == 1 && absX == 2 && absZ == 2 && random.nextFloat() < 0.65F) {
                        continue;
                    }
                    if (relY == 2 && absX == 1 && absZ == 1 && random.nextFloat() < 0.30F) {
                        continue;
                    }

                    cursor.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
                    if (!level.ensureCanWrite(cursor)) {
                        continue;
                    }

                    BlockState existing = level.getBlockState(cursor);
                    if (existing.getFluidState().isEmpty()
                            && (existing.isAir() || existing.is(BlockTags.LEAVES) || existing.canBeReplaced())) {
                        int verticalExtra = Math.max(0, dy - (height - 1));
                        int dist = Math.max(1, Math.min(6, absX + absZ + verticalExtra));
                        level.setBlock(cursor, baseLeaves.setValue(LeavesBlock.DISTANCE, dist), Block.UPDATE_ALL);
                    }
                }
            }
        }

        return true;
    }

    public static boolean isValidTreeSoil(BlockState state) {
        return state.getFluidState().isEmpty()
                && (state.is(BlockTags.DIRT) || state.is(Blocks.FARMLAND));
    }

    public static boolean isReplaceableForTree(BlockState state) {
        if (!state.getFluidState().isEmpty()) {
            return false;
        }
        return state.isAir()
                || state.is(BlockTags.LEAVES)
                || state.is(BlockTags.SAPLINGS)
                || state.is(BlockTags.REPLACEABLE_BY_TREES)
                || state.canBeReplaced();
    }
}
