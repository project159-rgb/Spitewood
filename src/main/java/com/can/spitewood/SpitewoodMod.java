package com.can.spitewood;

import com.can.spitewood.config.SpitewoodConfig;
import com.can.spitewood.entity.CinderBeetleEntity;
import com.can.spitewood.event.ModEvents;
import com.can.spitewood.registry.ModArmorMaterials;
import com.can.spitewood.registry.ModBlockEntities;
import com.can.spitewood.registry.ModBlocks;
import com.can.spitewood.registry.ModCreativeTabs;
import com.can.spitewood.registry.ModEntities;
import com.can.spitewood.registry.ModItems;
import com.can.spitewood.registry.ModMobEffects;
import com.can.spitewood.registry.ModPotions;
import com.can.spitewood.registry.ModWorldGen;
import com.can.spitewood.worldgen.SpitewoodRegion;
import com.can.spitewood.worldgen.SpitewoodSurfaceRules;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import terrablender.api.Regions;
import terrablender.api.SurfaceRuleManager;

@Mod(SpitewoodMod.MOD_ID)
public class SpitewoodMod {
    public static final String MOD_ID = "spitewood";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public SpitewoodMod(IEventBus modEventBus, ModContainer modContainer) {
        ModBlocks.BLOCKS.register(modEventBus);
        ModArmorMaterials.ARMOR_MATERIALS.register(modEventBus);
        ModMobEffects.MOB_EFFECTS.register(modEventBus);
        ModPotions.POTIONS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        ModEntities.ENTITY_TYPES.register(modEventBus);
        ModCreativeTabs.CREATIVE_MODE_TABS.register(modEventBus);
        ModWorldGen.FEATURES.register(modEventBus);

        modContainer.registerConfig(ModConfig.Type.COMMON, SpitewoodConfig.COMMON_SPEC);
        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(this::registerEntityAttributes);
        modEventBus.addListener(this::registerSpawnPlacements);

        NeoForge.EVENT_BUS.register(ModEvents.class);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            int weight = SpitewoodConfig.BIOME_WEIGHT.get();
            Regions.register(new SpitewoodRegion(id("overworld"), weight));
            SurfaceRuleManager.addSurfaceRules(
                    SurfaceRuleManager.RuleCategory.OVERWORLD,
                    MOD_ID,
                    SpitewoodSurfaceRules.makeRules()
            );
            LOGGER.info("Registered Spitewood TerraBlender region (weight={}) and surface rules.", weight);
        });
    }

    private void registerEntityAttributes(EntityAttributeCreationEvent event) {
        event.put(ModEntities.CINDER_BEETLE.get(), CinderBeetleEntity.createAttributes().build());
    }

    private void registerSpawnPlacements(RegisterSpawnPlacementsEvent event) {
        event.register(
                ModEntities.CINDER_BEETLE.get(),
                SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                CinderBeetleEntity::checkCinderBeetleSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE
        );
    }
}
