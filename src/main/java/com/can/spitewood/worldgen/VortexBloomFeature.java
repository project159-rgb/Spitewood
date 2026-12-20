package com.can.spitewood.worldgen;

import com.can.spitewood.block.VortexBloomBlock;
import com.can.spitewood.registry.ModBlocks;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

import java.util.HashSet;
import java.util.Set;

/**
 * Generates a Vortex Bloom cluster:
 * - 1 {@code vortex_bloom[closed=false]} on valid soil at {@code origin}
 * - 4-6 candidate surface spots within 2-5 blocks horizontally (±2 Y surface search),
 *   each with a 70% chance to spawn a random companion ground trap
 *   ({@code snare_vine}, {@code catapult_shroom}, {@code slap_bush}, or {@code spitter_bloom}).
 */
public class VortexBloomFeature extends Feature<NoneFeatureConfiguration> {
    public VortexBloomFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        BlockPos origin = context.origin();
        RandomSource random = context.random();

        if (!level.ensureCanWrite(origin) || !level.ensureCanWrite(origin.below())) {
            return false;
        }
        if (!SpitewoodTreeFeature.isValidTreeSoil(level.getBlockState(origin.below()))) {
            return false;
        }
        if (!level.getFluidState(origin).isEmpty() || !level.getFluidState(origin.below()).isEmpty()) {
            return false;
        }
        if (!isClearPlantSpot(level.getBlockState(origin))) {
            return false;
        }

        BlockState vortexState = ModBlocks.VORTEX_BLOOM.get()
                .defaultBlockState()
                .setValue(VortexBloomBlock.CLOSED, false);
        level.setBlock(origin, vortexState, Block.UPDATE_ALL);

        int sampleCount = 4 + random.nextInt(3); // 4-6 candidate surface spots
        double baseAngle = random.nextDouble() * Math.PI * 2.0;
        Set<Long> visitedColumns = new HashSet<>();
        visitedColumns.add(columnKey(origin.getX(), origin.getZ()));

        for (int i = 0; i < sampleCount; i++) {
            BlockPos spot = null;
            for (int attempt = 0; attempt < 3 && spot == null; attempt++) {
                double angle = baseAngle
                        + (i * (Math.PI * 2.0 / sampleCount))
                        + (random.nextDouble() - 0.5) * 0.55;
                double radius = 2.0 + random.nextDouble() * 3.0; // 2-5 blocks horizontally
                int dx = (int) Math.round(Math.cos(angle) * radius);
                int dz = (int) Math.round(Math.sin(angle) * radius);
                int distSq = dx * dx + dz * dz;
                if (distSq < 4 || distSq > 25) {
                    continue;
                }

                int px = origin.getX() + dx;
                int pz = origin.getZ() + dz;
                long key = columnKey(px, pz);
                if (!visitedColumns.add(key)) {
                    continue;
                }

                spot = findLocalSurface(level, px, pz, origin.getY(), 2);
            }

            if (spot == null) {
                continue;
            }

            if (random.nextFloat() < 0.70F) {
                BlockState trapState = pickRandomCompanionTrap(random);
                level.setBlock(spot, trapState, Block.UPDATE_ALL);
            }
        }

        return true;
    }

    private static BlockState pickRandomCompanionTrap(RandomSource random) {
        return switch (random.nextInt(4)) {
            case 0 -> ModBlocks.SNARE_VINE.get().defaultBlockState();
            case 1 -> ModBlocks.CATAPULT_SHROOM.get().defaultBlockState();
            case 2 -> ModBlocks.SLAP_BUSH.get().defaultBlockState();
            default -> ModBlocks.SPITTER_BLOOM.get().defaultBlockState();
        };
    }

    private static BlockPos findLocalSurface(WorldGenLevel level, int x, int z, int refY, int maxDeltaY) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = refY + maxDeltaY; y >= refY - maxDeltaY; y--) {
            pos.set(x, y, z);
            if (!level.ensureCanWrite(pos) || !level.ensureCanWrite(pos.below())) {
                return null;
            }
            if (!level.getFluidState(pos).isEmpty() || !level.getFluidState(pos.below()).isEmpty()) {
                continue;
            }
            BlockState at = level.getBlockState(pos);
            BlockState below = level.getBlockState(pos.below());
            if (isClearPlantSpot(at) && SpitewoodTreeFeature.isValidTreeSoil(below)) {
                return pos.immutable();
            }
        }
        return null;
    }

    private static boolean isClearPlantSpot(BlockState state) {
        return state.isAir()
                || state.is(BlockTags.REPLACEABLE_BY_TREES)
                || state.is(BlockTags.FLOWERS)
                || state.is(Blocks.MOSS_CARPET)
                || state.canBeReplaced();
    }

    private static long columnKey(int x, int z) {
        return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
    }
}
