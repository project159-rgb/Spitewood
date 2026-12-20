package com.can.spitewood.registry;

import com.can.spitewood.SpitewoodMod;
import com.can.spitewood.block.AmbushTreeCoreBlock;
import com.can.spitewood.block.AxeStumpBlock;
import com.can.spitewood.block.BaitBerryBushBlock;
import com.can.spitewood.block.CatapultShroomBlock;
import com.can.spitewood.block.CinderbarkLogBlock;
import com.can.spitewood.block.CinderbarkPodBlock;
import com.can.spitewood.block.GloomPuffshroomBlock;
import com.can.spitewood.block.HangingGrappleVineBlock;
import com.can.spitewood.block.SlapBushBlock;
import com.can.spitewood.block.SnareVineBlock;
import com.can.spitewood.block.SpiteAppleClusterBlock;
import com.can.spitewood.block.SpitewoodLogBlock;
import com.can.spitewood.block.SpitterBloomBlock;
import com.can.spitewood.block.TimberTrapBaseBlock;
import com.can.spitewood.block.VortexBloomBlock;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

import javax.annotation.Nullable;
import java.util.function.Supplier;

public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SpitewoodMod.MOD_ID);

    public static final DeferredBlock<SpitewoodLogBlock> SPITEWOOD_LOG = BLOCKS.register("spitewood_log",
            () -> new SpitewoodLogBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(2.0F)
                    .sound(SoundType.WOOD)
                    .ignitedByLava()));

    public static final DeferredBlock<LeavesBlock> SPITEWOOD_LEAVES = BLOCKS.register("spitewood_leaves",
            () -> new LeavesBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.PLANT)
                    .strength(0.2F)
                    .randomTicks()
                    .sound(SoundType.GRASS)
                    .noOcclusion()
                    .isValidSpawn((state, level, pos, entityType) ->
                            entityType == EntityType.OCELOT || entityType == EntityType.PARROT)
                    .isSuffocating((state, level, pos) -> false)
                    .isViewBlocking((state, level, pos) -> false)
                    .ignitedByLava()
                    .pushReaction(PushReaction.DESTROY)
                    .isRedstoneConductor((state, level, pos) -> false)));

    public static final DeferredBlock<Block> SPITEWOOD_PLANKS = BLOCKS.register("spitewood_planks",
            () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(2.0F, 3.0F)
                    .sound(SoundType.WOOD)
                    .ignitedByLava()));

    public static final DeferredBlock<SaplingBlock> SPITEWOOD_SAPLING = BLOCKS.register("spitewood_sapling",
            () -> new SaplingBlock(ModWorldGen.SPITEWOOD_TREE_GROWER, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.PLANT)
                    .noCollission()
                    .randomTicks()
                    .instabreak()
                    .sound(SoundType.GRASS)
                    .pushReaction(PushReaction.DESTROY)));

    public static final DeferredBlock<AmbushTreeCoreBlock> AMBUSH_TREE_CORE = BLOCKS.register("ambush_tree_core",
            () -> new AmbushTreeCoreBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(2.8F)
                    .sound(SoundType.WOOD)
                    .ignitedByLava()));

    public static final DeferredBlock<SaplingBlock> AMBUSH_SAPLING = BLOCKS.register("ambush_sapling",
            () -> new SaplingBlock(ModWorldGen.AMBUSH_TREE_GROWER, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.PLANT)
                    .noCollission()
                    .randomTicks()
                    .instabreak()
                    .sound(SoundType.GRASS)
                    .pushReaction(PushReaction.DESTROY)));

    public static final DeferredBlock<CatapultShroomBlock> CATAPULT_SHROOM = BLOCKS.register("catapult_shroom",
            () -> new CatapultShroomBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_RED)
                    .noOcclusion()
                    .strength(0.6F)
                    .sound(SoundType.FUNGUS)
                    .pushReaction(PushReaction.DESTROY)));

    public static final DeferredBlock<SnareVineBlock> SNARE_VINE = BLOCKS.register("snare_vine",
            () -> new SnareVineBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.PLANT)
                    .noCollission()
                    .instabreak()
                    .noOcclusion()
                    .sound(SoundType.VINE)
                    .pushReaction(PushReaction.DESTROY)));

    public static final DeferredBlock<SlapBushBlock> SLAP_BUSH = BLOCKS.register("slap_bush",
            () -> new SlapBushBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.PLANT)
                    .noCollission()
                    .noOcclusion()
                    .strength(0.8F)
                    .sound(SoundType.GRASS)
                    .pushReaction(PushReaction.DESTROY)));

    public static final DeferredBlock<SpitterBloomBlock> SPITTER_BLOOM = BLOCKS.register("spitter_bloom",
            () -> new SpitterBloomBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.PLANT)
                    .noCollission()
                    .noOcclusion()
                    .strength(0.8F)
                    .sound(SoundType.GRASS)
                    .pushReaction(PushReaction.DESTROY)));

    public static final DeferredBlock<BaitBerryBushBlock> BAIT_BERRY_BUSH = BLOCKS.register("bait_berry_bush",
            () -> new BaitBerryBushBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.PLANT)
                    .noCollission()
                    .randomTicks()
                    .instabreak()
                    .sound(SoundType.SWEET_BERRY_BUSH)
                    .pushReaction(PushReaction.DESTROY)
                    .lightLevel(state -> {
                        int age = state.getValue(BaitBerryBushBlock.AGE);
                        return age >= 3 ? 7 : (age == 2 ? 4 : 0);
                    })));

    public static final DeferredBlock<RotatedPillarBlock> STRIPPED_SPITEWOOD_LOG = BLOCKS.register("stripped_spitewood_log",
            () -> new RotatedPillarBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(2.0F)
                    .sound(SoundType.WOOD)
                    .ignitedByLava()));

    public static final DeferredBlock<SpiteAppleClusterBlock> SPITE_APPLE_CLUSTER = BLOCKS.register("spite_apple_cluster",
            () -> new SpiteAppleClusterBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_RED)
                    .noCollission()
                    .noOcclusion()
                    .randomTicks()
                    .instabreak()
                    .sound(SoundType.GRASS)
                    .pushReaction(PushReaction.DESTROY)
                    .lightLevel(state -> state.getValue(SpiteAppleClusterBlock.AGE) >= 2 ? 4 : 0)));

    public static final DeferredBlock<SaplingBlock> SPITE_APPLE_SAPLING = BLOCKS.register("spite_apple_sapling",
            () -> new SaplingBlock(ModWorldGen.SPITE_APPLE_TREE_GROWER, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.PLANT)
                    .noCollission()
                    .randomTicks()
                    .instabreak()
                    .sound(SoundType.GRASS)
                    .pushReaction(PushReaction.DESTROY)));

    public static final DeferredBlock<TimberTrapBaseBlock> TIMBER_TRAP_BASE = BLOCKS.register("timber_trap_base",
            () -> new TimberTrapBaseBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(2.4F)
                    .sound(SoundType.WOOD)
                    .ignitedByLava()));

    public static final DeferredBlock<SaplingBlock> TIMBER_TRAP_SAPLING = BLOCKS.register("timber_trap_sapling",
            () -> new SaplingBlock(ModWorldGen.TIMBER_TRAP_TREE_GROWER, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.PLANT)
                    .noCollission()
                    .randomTicks()
                    .instabreak()
                    .sound(SoundType.GRASS)
                    .pushReaction(PushReaction.DESTROY)));

    public static final DeferredBlock<VortexBloomBlock> VORTEX_BLOOM = BLOCKS.register("vortex_bloom",
            () -> new VortexBloomBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PURPLE)
                    .noCollission()
                    .noOcclusion()
                    .strength(0.9F)
                    .sound(SoundType.GRASS)
                    .pushReaction(PushReaction.DESTROY)));

    public static final DeferredBlock<AxeStumpBlock> AXE_STUMP = BLOCKS.register("axe_stump",
            () -> new AxeStumpBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(2.5F)
                    .sound(SoundType.WOOD)
                    .ignitedByLava()));

    public static final DeferredBlock<CinderbarkLogBlock> CINDERBARK_LOG = BLOCKS.register("cinderbark_log",
            () -> new CinderbarkLogBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BROWN)
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(2.0F)
                    .sound(SoundType.WOOD)
                    .ignitedByLava()));

    public static final DeferredBlock<RotatedPillarBlock> STRIPPED_CINDERBARK_LOG = BLOCKS.register("stripped_cinderbark_log",
            () -> new RotatedPillarBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_ORANGE)
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(2.0F)
                    .sound(SoundType.WOOD)
                    .ignitedByLava()));

    public static final DeferredBlock<Block> CINDERBARK_PLANKS = BLOCKS.register("cinderbark_planks",
            () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_ORANGE)
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(2.0F, 3.0F)
                    .sound(SoundType.WOOD)
                    .ignitedByLava()));

    public static final DeferredBlock<LeavesBlock> CINDERBARK_LEAVES = BLOCKS.register("cinderbark_leaves",
            () -> new LeavesBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_BROWN)
                    .strength(0.2F)
                    .randomTicks()
                    .sound(SoundType.GRASS)
                    .noOcclusion()
                    .isValidSpawn((state, level, pos, entityType) ->
                            entityType == EntityType.OCELOT || entityType == EntityType.PARROT)
                    .isSuffocating((state, level, pos) -> false)
                    .isViewBlocking((state, level, pos) -> false)
                    .ignitedByLava()
                    .pushReaction(PushReaction.DESTROY)
                    .isRedstoneConductor((state, level, pos) -> false)));

    public static final DeferredBlock<SaplingBlock> CINDERBARK_SAPLING = BLOCKS.register("cinderbark_sapling",
            () -> new SaplingBlock(ModWorldGen.CINDERBARK_TREE_GROWER, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_BROWN)
                    .noCollission()
                    .randomTicks()
                    .instabreak()
                    .sound(SoundType.GRASS)
                    .pushReaction(PushReaction.DESTROY)));

    public static final DeferredBlock<CinderbarkPodBlock> CINDERBARK_POD = BLOCKS.register("cinderbark_pod",
            () -> new CinderbarkPodBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BROWN)
                    .noCollission()
                    .noOcclusion()
                    .randomTicks()
                    .instabreak()
                    .sound(SoundType.WOOD)
                    .pushReaction(PushReaction.DESTROY)
                    .lightLevel(state -> state.getValue(CinderbarkPodBlock.AGE) >= 2 ? 3 : 0)));

    public static final DeferredBlock<GloomPuffshroomBlock> GLOOM_PUFFSHROOM = BLOCKS.register("gloom_puffshroom",
            () -> new GloomPuffshroomBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PURPLE)
                    .noCollission()
                    .noOcclusion()
                    .strength(0.6F)
                    .sound(SoundType.FUNGUS)
                    .pushReaction(PushReaction.DESTROY)));

    public static final DeferredBlock<HangingGrappleVineBlock> HANGING_GRAPPLE_VINE = BLOCKS.register("hanging_grapple_vine",
            () -> new HangingGrappleVineBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.PLANT)
                    .noCollission()
                    .noOcclusion()
                    .strength(0.45F)
                    .sound(SoundType.VINE)
                    .pushReaction(PushReaction.DESTROY)));

    // --- Spitewood Building Wood Set ---

    public static final DeferredBlock<RotatedPillarBlock> SPITEWOOD_WOOD = BLOCKS.register("spitewood_wood",
            () -> new StrippablePillarBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(2.0F)
                    .sound(SoundType.WOOD)
                    .ignitedByLava(), () -> ModBlocks.STRIPPED_SPITEWOOD_WOOD.get()));

    public static final DeferredBlock<RotatedPillarBlock> STRIPPED_SPITEWOOD_WOOD = BLOCKS.register("stripped_spitewood_wood",
            () -> new RotatedPillarBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(2.0F)
                    .sound(SoundType.WOOD)
                    .ignitedByLava()));

    public static final DeferredBlock<StairBlock> SPITEWOOD_STAIRS = BLOCKS.register("spitewood_stairs",
            () -> new StairBlock(SPITEWOOD_PLANKS.get().defaultBlockState(), BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(2.0F, 3.0F)
                    .sound(SoundType.WOOD)
                    .ignitedByLava()));

    public static final DeferredBlock<SlabBlock> SPITEWOOD_SLAB = BLOCKS.register("spitewood_slab",
            () -> new SlabBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(2.0F, 3.0F)
                    .sound(SoundType.WOOD)
                    .ignitedByLava()));

    public static final DeferredBlock<FenceBlock> SPITEWOOD_FENCE = BLOCKS.register("spitewood_fence",
            () -> new FenceBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(2.0F, 3.0F)
                    .sound(SoundType.WOOD)
                    .ignitedByLava()));

    public static final DeferredBlock<FenceGateBlock> SPITEWOOD_FENCE_GATE = BLOCKS.register("spitewood_fence_gate",
            () -> new FenceGateBlock(WoodType.SPRUCE, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .forceSolidOn()
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(2.0F, 3.0F)
                    .ignitedByLava()));

    public static final DeferredBlock<DoorBlock> SPITEWOOD_DOOR = BLOCKS.register("spitewood_door",
            () -> new DoorBlock(BlockSetType.SPRUCE, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(3.0F)
                    .noOcclusion()
                    .ignitedByLava()
                    .pushReaction(PushReaction.DESTROY)));

    public static final DeferredBlock<TrapDoorBlock> SPITEWOOD_TRAPDOOR = BLOCKS.register("spitewood_trapdoor",
            () -> new TrapDoorBlock(BlockSetType.SPRUCE, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(3.0F)
                    .noOcclusion()
                    .isValidSpawn((state, level, pos, entityType) -> false)
                    .ignitedByLava()));

    public static final DeferredBlock<ButtonBlock> SPITEWOOD_BUTTON = BLOCKS.register("spitewood_button",
            () -> new ButtonBlock(BlockSetType.SPRUCE, 30, BlockBehaviour.Properties.of()
                    .noCollission()
                    .strength(0.5F)
                    .pushReaction(PushReaction.DESTROY)));

    public static final DeferredBlock<PressurePlateBlock> SPITEWOOD_PRESSURE_PLATE = BLOCKS.register("spitewood_pressure_plate",
            () -> new PressurePlateBlock(BlockSetType.SPRUCE, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .forceSolidOn()
                    .instrument(NoteBlockInstrument.BASS)
                    .noCollission()
                    .strength(0.5F)
                    .ignitedByLava()
                    .pushReaction(PushReaction.DESTROY)));

    // --- Cinderbark Building Wood Set ---

    public static final DeferredBlock<RotatedPillarBlock> CINDERBARK_WOOD = BLOCKS.register("cinderbark_wood",
            () -> new StrippablePillarBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BROWN)
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(2.0F)
                    .sound(SoundType.WOOD)
                    .ignitedByLava(), () -> ModBlocks.STRIPPED_CINDERBARK_WOOD.get()));

    public static final DeferredBlock<RotatedPillarBlock> STRIPPED_CINDERBARK_WOOD = BLOCKS.register("stripped_cinderbark_wood",
            () -> new RotatedPillarBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_ORANGE)
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(2.0F)
                    .sound(SoundType.WOOD)
                    .ignitedByLava()));

    public static final DeferredBlock<StairBlock> CINDERBARK_STAIRS = BLOCKS.register("cinderbark_stairs",
            () -> new StairBlock(CINDERBARK_PLANKS.get().defaultBlockState(), BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_ORANGE)
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(2.0F, 3.0F)
                    .sound(SoundType.WOOD)
                    .ignitedByLava()));

    public static final DeferredBlock<SlabBlock> CINDERBARK_SLAB = BLOCKS.register("cinderbark_slab",
            () -> new SlabBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_ORANGE)
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(2.0F, 3.0F)
                    .sound(SoundType.WOOD)
                    .ignitedByLava()));

    public static final DeferredBlock<FenceBlock> CINDERBARK_FENCE = BLOCKS.register("cinderbark_fence",
            () -> new FenceBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_ORANGE)
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(2.0F, 3.0F)
                    .sound(SoundType.WOOD)
                    .ignitedByLava()));

    public static final DeferredBlock<FenceGateBlock> CINDERBARK_FENCE_GATE = BLOCKS.register("cinderbark_fence_gate",
            () -> new FenceGateBlock(WoodType.DARK_OAK, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_ORANGE)
                    .forceSolidOn()
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(2.0F, 3.0F)
                    .ignitedByLava()));

    public static final DeferredBlock<DoorBlock> CINDERBARK_DOOR = BLOCKS.register("cinderbark_door",
            () -> new DoorBlock(BlockSetType.DARK_OAK, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_ORANGE)
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(3.0F)
                    .noOcclusion()
                    .ignitedByLava()
                    .pushReaction(PushReaction.DESTROY)));

    public static final DeferredBlock<TrapDoorBlock> CINDERBARK_TRAPDOOR = BLOCKS.register("cinderbark_trapdoor",
            () -> new TrapDoorBlock(BlockSetType.DARK_OAK, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_ORANGE)
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(3.0F)
                    .noOcclusion()
                    .isValidSpawn((state, level, pos, entityType) -> false)
                    .ignitedByLava()));

    public static final DeferredBlock<ButtonBlock> CINDERBARK_BUTTON = BLOCKS.register("cinderbark_button",
            () -> new ButtonBlock(BlockSetType.DARK_OAK, 30, BlockBehaviour.Properties.of()
                    .noCollission()
                    .strength(0.5F)
                    .pushReaction(PushReaction.DESTROY)));

    public static final DeferredBlock<PressurePlateBlock> CINDERBARK_PRESSURE_PLATE = BLOCKS.register("cinderbark_pressure_plate",
            () -> new PressurePlateBlock(BlockSetType.DARK_OAK, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_ORANGE)
                    .forceSolidOn()
                    .instrument(NoteBlockInstrument.BASS)
                    .noCollission()
                    .strength(0.5F)
                    .ignitedByLava()
                    .pushReaction(PushReaction.DESTROY)));

    private static final class StrippablePillarBlock extends RotatedPillarBlock {
        private final Supplier<? extends Block> strippedBlock;

        private StrippablePillarBlock(BlockBehaviour.Properties properties, Supplier<? extends Block> strippedBlock) {
            super(properties);
            this.strippedBlock = strippedBlock;
        }

        @Nullable
        @Override
        public BlockState getToolModifiedState(
                BlockState state, UseOnContext context, ItemAbility itemAbility, boolean simulate
        ) {
            if (itemAbility == ItemAbilities.AXE_STRIP) {
                return strippedBlock.get().defaultBlockState().setValue(AXIS, state.getValue(AXIS));
            }
            return super.getToolModifiedState(state, context, itemAbility, simulate);
        }
    }

    private ModBlocks() {}
}
