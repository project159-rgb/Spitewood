package com.can.spitewood.worldgen;

import com.can.spitewood.block.TimberTrapBaseBlock;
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

/**
 * Generates a Timber Trap Tree matching the normal Spitewood tree silhouette:
 * {@code timber_trap_base[triggered=false]} at {@code origin}, 4-5 {@code spitewood_log}
 * directly above it, and a standard {@code spitewood_leaves} canopy.
 */
public class TimberTrapTreeFeature extends Feature<NoneFeatureConfiguration> {
    public TimberTrapTreeFeature(Codec<NoneFeatureConfiguration> codec) {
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

        BlockState trapBase = ModBlocks.TIMBER_TRAP_BASE.get()
                .defaultBlockState()
                .setValue(TimberTrapBaseBlock.TRIGGERED, false);
        level.setBlock(origin, trapBase, Block.UPDATE_ALL);
        return true;
    }
}
