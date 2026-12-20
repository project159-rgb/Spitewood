package com.can.spitewood.registry;

import com.can.spitewood.SpitewoodMod;
import com.can.spitewood.blockentity.AmbushTreeBlockEntity;
import com.can.spitewood.blockentity.AxeStumpBlockEntity;
import com.can.spitewood.blockentity.CinderbarkPodBlockEntity;
import com.can.spitewood.blockentity.GloomPuffshroomBlockEntity;
import com.can.spitewood.blockentity.HangingGrappleVineBlockEntity;
import com.can.spitewood.blockentity.SlapBushBlockEntity;
import com.can.spitewood.blockentity.SpiteAppleClusterBlockEntity;
import com.can.spitewood.blockentity.SpitterBloomBlockEntity;
import com.can.spitewood.blockentity.TimberTrapBlockEntity;
import com.can.spitewood.blockentity.VortexBloomBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SpitewoodMod.MOD_ID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AmbushTreeBlockEntity>> AMBUSH_TREE =
            BLOCK_ENTITIES.register("ambush_tree", () -> BlockEntityType.Builder.of(
                    AmbushTreeBlockEntity::new,
                    ModBlocks.AMBUSH_TREE_CORE.get()
            ).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SlapBushBlockEntity>> SLAP_BUSH =
            BLOCK_ENTITIES.register("slap_bush", () -> BlockEntityType.Builder.of(
                    SlapBushBlockEntity::new,
                    ModBlocks.SLAP_BUSH.get()
            ).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SpitterBloomBlockEntity>> SPITTER_BLOOM =
            BLOCK_ENTITIES.register("spitter_bloom", () -> BlockEntityType.Builder.of(
                    SpitterBloomBlockEntity::new,
                    ModBlocks.SPITTER_BLOOM.get()
            ).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SpiteAppleClusterBlockEntity>> SPITE_APPLE_CLUSTER =
            BLOCK_ENTITIES.register("spite_apple_cluster", () -> BlockEntityType.Builder.of(
                    SpiteAppleClusterBlockEntity::new,
                    ModBlocks.SPITE_APPLE_CLUSTER.get()
            ).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TimberTrapBlockEntity>> TIMBER_TRAP =
            BLOCK_ENTITIES.register("timber_trap", () -> BlockEntityType.Builder.of(
                    TimberTrapBlockEntity::new,
                    ModBlocks.TIMBER_TRAP_BASE.get()
            ).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<VortexBloomBlockEntity>> VORTEX_BLOOM =
            BLOCK_ENTITIES.register("vortex_bloom", () -> BlockEntityType.Builder.of(
                    VortexBloomBlockEntity::new,
                    ModBlocks.VORTEX_BLOOM.get()
            ).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AxeStumpBlockEntity>> AXE_STUMP =
            BLOCK_ENTITIES.register("axe_stump", () -> BlockEntityType.Builder.of(
                    AxeStumpBlockEntity::new,
                    ModBlocks.AXE_STUMP.get()
            ).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CinderbarkPodBlockEntity>> CINDERBARK_POD =
            BLOCK_ENTITIES.register("cinderbark_pod", () -> BlockEntityType.Builder.of(
                    CinderbarkPodBlockEntity::new,
                    ModBlocks.CINDERBARK_POD.get()
            ).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GloomPuffshroomBlockEntity>> GLOOM_PUFFSHROOM =
            BLOCK_ENTITIES.register("gloom_puffshroom", () -> BlockEntityType.Builder.of(
                    GloomPuffshroomBlockEntity::new,
                    ModBlocks.GLOOM_PUFFSHROOM.get()
            ).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HangingGrappleVineBlockEntity>> HANGING_GRAPPLE_VINE =
            BLOCK_ENTITIES.register("hanging_grapple_vine", () -> BlockEntityType.Builder.of(
                    HangingGrappleVineBlockEntity::new,
                    ModBlocks.HANGING_GRAPPLE_VINE.get()
            ).build(null));

    private ModBlockEntities() {}
}
