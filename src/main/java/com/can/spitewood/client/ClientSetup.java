package com.can.spitewood.client;

import com.can.spitewood.SpitewoodMod;
import com.can.spitewood.block.TrapAlignment;
import com.can.spitewood.block.TrapSentinelHelper;
import com.can.spitewood.client.render.AmbushTreeRenderer;
import com.can.spitewood.client.render.AxeStumpRenderer;
import com.can.spitewood.client.render.CinderBeetleRenderer;
import com.can.spitewood.client.render.FallingTimberRenderer;
import com.can.spitewood.client.render.HomingAppleRenderer;
import com.can.spitewood.client.render.SlapBushRenderer;
import com.can.spitewood.client.render.SpitterBloomRenderer;
import com.can.spitewood.client.render.SplinterProjectileRenderer;
import com.can.spitewood.client.render.SporeProjectileRenderer;
import com.can.spitewood.client.render.VortexBloomRenderer;
import com.can.spitewood.registry.ModBlockEntities;
import com.can.spitewood.registry.ModBlocks;
import com.can.spitewood.registry.ModEntities;
import com.can.spitewood.registry.ModItems;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/**
 * Client-only renderer and model layer registration for Spitewood.
 * <p>
 * All cutout blocks declare {@code "render_type": "cutout"} directly in their block model JSONs
 * (NeoForge 1.21.1 standard), ensuring full Sodium + Iris compatibility without deprecated
 * {@code ItemBlockRenderTypes} calls.
 */
@EventBusSubscriber(modid = SpitewoodMod.MOD_ID, value = Dist.CLIENT)
public final class ClientSetup {

    @SubscribeEvent
    public static void onRegisterLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(AmbushTreeRenderer.LAYER_LOCATION, AmbushTreeRenderer::createBodyLayer);
        event.registerLayerDefinition(SlapBushRenderer.LAYER_LOCATION, SlapBushRenderer::createBodyLayer);
        event.registerLayerDefinition(SpitterBloomRenderer.LAYER_LOCATION, SpitterBloomRenderer::createBodyLayer);
        event.registerLayerDefinition(SporeProjectileRenderer.LAYER_LOCATION, SporeProjectileRenderer::createBodyLayer);
        event.registerLayerDefinition(HomingAppleRenderer.LAYER_LOCATION, HomingAppleRenderer::createBodyLayer);
        event.registerLayerDefinition(VortexBloomRenderer.LAYER_LOCATION, VortexBloomRenderer::createBodyLayer);
        event.registerLayerDefinition(AxeStumpRenderer.LAYER_LOCATION, AxeStumpRenderer::createBodyLayer);
        event.registerLayerDefinition(CinderBeetleRenderer.LAYER_LOCATION, CinderBeetleRenderer::createBodyLayer);
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.AMBUSH_TREE.get(), AmbushTreeRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SLAP_BUSH.get(), SlapBushRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SPITTER_BLOOM.get(), SpitterBloomRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.VORTEX_BLOOM.get(), VortexBloomRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.AXE_STUMP.get(), AxeStumpRenderer::new);

        event.registerEntityRenderer(ModEntities.SPLINTER_PROJECTILE.get(), SplinterProjectileRenderer::new);
        event.registerEntityRenderer(ModEntities.SPORE_PROJECTILE.get(), SporeProjectileRenderer::new);
        event.registerEntityRenderer(ModEntities.HOMING_APPLE.get(), HomingAppleRenderer::new);
        event.registerEntityRenderer(ModEntities.FALLING_TIMBER.get(), FallingTimberRenderer::new);
        event.registerEntityRenderer(ModEntities.CINDER_BEETLE.get(), CinderBeetleRenderer::new);
    }

    @SubscribeEvent
    public static void onRegisterBlockColors(RegisterColorHandlersEvent.Block event) {
        event.register(
                (state, level, pos, tintIndex) -> TrapSentinelHelper.getTintColor(state),
                ModBlocks.SLAP_BUSH.get(),
                ModBlocks.SPITTER_BLOOM.get(),
                ModBlocks.VORTEX_BLOOM.get(),
                ModBlocks.SNARE_VINE.get(),
                ModBlocks.CATAPULT_SHROOM.get(),
                ModBlocks.GLOOM_PUFFSHROOM.get(),
                ModBlocks.AXE_STUMP.get(),
                ModBlocks.HANGING_GRAPPLE_VINE.get()
        );
    }

    @SubscribeEvent
    public static void onRegisterItemColors(RegisterColorHandlersEvent.Item event) {
        event.register(
                (stack, tintIndex) -> TrapSentinelHelper.isPermanentItem(stack)
                        ? TrapAlignment.PERMANENT.getTintColor()
                        : 0xFFFFFFFF,
                ModItems.SLAP_BUSH.get(),
                ModItems.SPITTER_BLOOM.get(),
                ModItems.VORTEX_BLOOM.get(),
                ModItems.SNARE_VINE.get(),
                ModItems.CATAPULT_SHROOM.get(),
                ModItems.GLOOM_PUFFSHROOM.get(),
                ModItems.AXE_STUMP.get(),
                ModItems.HANGING_GRAPPLE_VINE.get()
        );
    }

    private ClientSetup() {}
}
