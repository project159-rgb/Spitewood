package com.can.spitewood.worldgen;

import com.mojang.serialization.Codec;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

public class AmbushTreeFeature extends Feature<NoneFeatureConfiguration> {
    public AmbushTreeFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        return SpitewoodTreeFeature.placeTree(context.level(), context.origin(), context.random(), true);
    }
}
