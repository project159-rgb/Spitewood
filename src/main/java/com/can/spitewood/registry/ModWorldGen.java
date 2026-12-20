package com.can.spitewood.registry;

import com.can.spitewood.SpitewoodMod;
import com.can.spitewood.worldgen.AmbushTreeFeature;
import com.can.spitewood.worldgen.AncientCinderbarkTreeFeature;
import com.can.spitewood.worldgen.AncientSpitewoodTreeFeature;
import com.can.spitewood.worldgen.BaitClearingFeature;
import com.can.spitewood.worldgen.CinderbarkTreeFeature;
import com.can.spitewood.worldgen.SpiteAppleTreeFeature;
import com.can.spitewood.worldgen.SpitewoodTreeFeature;
import com.can.spitewood.worldgen.TimberTrapTreeFeature;
import com.can.spitewood.worldgen.VortexBloomFeature;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Optional;

public final class ModWorldGen {
    public static final DeferredRegister<Feature<?>> FEATURES =
            DeferredRegister.create(Registries.FEATURE, SpitewoodMod.MOD_ID);

    public static final ResourceKey<Biome> SPITEWOOD_BIOME =
            ResourceKey.create(Registries.BIOME, SpitewoodMod.id("spitewood"));
    public static final ResourceKey<Biome> ANCIENT_SPITEWOOD_BIOME =
            ResourceKey.create(Registries.BIOME, SpitewoodMod.id("ancient_spitewood"));

    public static final ResourceKey<ConfiguredFeature<?, ?>> SPITEWOOD_TREE_KEY =
            ResourceKey.create(Registries.CONFIGURED_FEATURE, SpitewoodMod.id("spitewood_tree"));
    public static final ResourceKey<ConfiguredFeature<?, ?>> AMBUSH_TREE_KEY =
            ResourceKey.create(Registries.CONFIGURED_FEATURE, SpitewoodMod.id("ambush_tree"));
    public static final ResourceKey<ConfiguredFeature<?, ?>> BAIT_CLEARING_KEY =
            ResourceKey.create(Registries.CONFIGURED_FEATURE, SpitewoodMod.id("bait_clearing"));
    public static final ResourceKey<ConfiguredFeature<?, ?>> SPITE_APPLE_TREE_KEY =
            ResourceKey.create(Registries.CONFIGURED_FEATURE, SpitewoodMod.id("spite_apple_tree"));
    public static final ResourceKey<ConfiguredFeature<?, ?>> TIMBER_TRAP_TREE_KEY =
            ResourceKey.create(Registries.CONFIGURED_FEATURE, SpitewoodMod.id("timber_trap_tree"));
    public static final ResourceKey<ConfiguredFeature<?, ?>> VORTEX_BLOOM_CLUSTER_KEY =
            ResourceKey.create(Registries.CONFIGURED_FEATURE, SpitewoodMod.id("vortex_bloom_cluster"));
    public static final ResourceKey<ConfiguredFeature<?, ?>> CINDERBARK_TREE_KEY =
            ResourceKey.create(Registries.CONFIGURED_FEATURE, SpitewoodMod.id("cinderbark_tree"));
    public static final ResourceKey<ConfiguredFeature<?, ?>> ANCIENT_CINDERBARK_TREE_KEY =
            ResourceKey.create(Registries.CONFIGURED_FEATURE, SpitewoodMod.id("ancient_cinderbark_tree"));
    public static final ResourceKey<ConfiguredFeature<?, ?>> ANCIENT_SPITEWOOD_TREE_KEY =
            ResourceKey.create(Registries.CONFIGURED_FEATURE, SpitewoodMod.id("ancient_spitewood_tree"));

    public static final TreeGrower SPITEWOOD_TREE_GROWER = new TreeGrower(
            "spitewood:spitewood",
            Optional.of(ANCIENT_SPITEWOOD_TREE_KEY),
            Optional.of(SPITEWOOD_TREE_KEY),
            Optional.empty()
    );

    public static final TreeGrower CINDERBARK_TREE_GROWER = new TreeGrower(
            "spitewood:cinderbark",
            Optional.of(ANCIENT_CINDERBARK_TREE_KEY),
            Optional.of(CINDERBARK_TREE_KEY),
            Optional.empty()
    );

    public static final TreeGrower AMBUSH_TREE_GROWER = new TreeGrower(
            "spitewood:ambush",
            Optional.empty(),
            Optional.of(AMBUSH_TREE_KEY),
            Optional.empty()
    );

    public static final TreeGrower SPITE_APPLE_TREE_GROWER = new TreeGrower(
            "spitewood:spite_apple",
            Optional.empty(),
            Optional.of(SPITE_APPLE_TREE_KEY),
            Optional.empty()
    );

    public static final TreeGrower TIMBER_TRAP_TREE_GROWER = new TreeGrower(
            "spitewood:timber_trap",
            Optional.empty(),
            Optional.of(TIMBER_TRAP_TREE_KEY),
            Optional.empty()
    );

    public static final DeferredHolder<Feature<?>, SpitewoodTreeFeature> SPITEWOOD_TREE =
            FEATURES.register("spitewood_tree", () -> new SpitewoodTreeFeature(NoneFeatureConfiguration.CODEC));

    public static final DeferredHolder<Feature<?>, AmbushTreeFeature> AMBUSH_TREE =
            FEATURES.register("ambush_tree", () -> new AmbushTreeFeature(NoneFeatureConfiguration.CODEC));

    public static final DeferredHolder<Feature<?>, BaitClearingFeature> BAIT_CLEARING =
            FEATURES.register("bait_clearing", () -> new BaitClearingFeature(NoneFeatureConfiguration.CODEC));

    public static final DeferredHolder<Feature<?>, SpiteAppleTreeFeature> SPITE_APPLE_TREE =
            FEATURES.register("spite_apple_tree", () -> new SpiteAppleTreeFeature(NoneFeatureConfiguration.CODEC));

    public static final DeferredHolder<Feature<?>, TimberTrapTreeFeature> TIMBER_TRAP_TREE =
            FEATURES.register("timber_trap_tree", () -> new TimberTrapTreeFeature(NoneFeatureConfiguration.CODEC));

    public static final DeferredHolder<Feature<?>, VortexBloomFeature> VORTEX_BLOOM_CLUSTER =
            FEATURES.register("vortex_bloom_cluster", () -> new VortexBloomFeature(NoneFeatureConfiguration.CODEC));

    public static final DeferredHolder<Feature<?>, CinderbarkTreeFeature> CINDERBARK_TREE =
            FEATURES.register("cinderbark_tree", () -> new CinderbarkTreeFeature(NoneFeatureConfiguration.CODEC));

    public static final DeferredHolder<Feature<?>, AncientCinderbarkTreeFeature> ANCIENT_CINDERBARK_TREE =
            FEATURES.register("ancient_cinderbark_tree", () -> new AncientCinderbarkTreeFeature(NoneFeatureConfiguration.CODEC));

    public static final DeferredHolder<Feature<?>, AncientSpitewoodTreeFeature> ANCIENT_SPITEWOOD_TREE =
            FEATURES.register("ancient_spitewood_tree", () -> new AncientSpitewoodTreeFeature(NoneFeatureConfiguration.CODEC));

    private ModWorldGen() {}
}
