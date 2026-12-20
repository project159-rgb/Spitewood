package com.can.spitewood.registry;

import com.can.spitewood.SpitewoodMod;
import com.can.spitewood.block.TrapSentinelHelper;
import com.can.spitewood.item.BarkBootsItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DoubleHighBlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SpitewoodMod.MOD_ID);

    public static final DeferredItem<BlockItem> SPITEWOOD_LOG =
            ITEMS.registerSimpleBlockItem("spitewood_log", ModBlocks.SPITEWOOD_LOG);
    public static final DeferredItem<BlockItem> SPITEWOOD_LEAVES =
            ITEMS.registerSimpleBlockItem("spitewood_leaves", ModBlocks.SPITEWOOD_LEAVES);
    public static final DeferredItem<BlockItem> SPITEWOOD_PLANKS =
            ITEMS.registerSimpleBlockItem("spitewood_planks", ModBlocks.SPITEWOOD_PLANKS);
    public static final DeferredItem<BlockItem> SPITEWOOD_SAPLING =
            ITEMS.registerSimpleBlockItem("spitewood_sapling", ModBlocks.SPITEWOOD_SAPLING);

    public static final DeferredItem<BlockItem> AMBUSH_TREE_CORE =
            registerTooltipBlockItem("ambush_tree_core", ModBlocks.AMBUSH_TREE_CORE, "tooltip.spitewood.ambush_tree_core");
    public static final DeferredItem<BlockItem> AMBUSH_SAPLING =
            registerTooltipBlockItem("ambush_sapling", ModBlocks.AMBUSH_SAPLING, "tooltip.spitewood.ambush_sapling");
    public static final DeferredItem<BlockItem> CATAPULT_SHROOM =
            registerTooltipBlockItem("catapult_shroom", ModBlocks.CATAPULT_SHROOM, "tooltip.spitewood.catapult_shroom");
    public static final DeferredItem<BlockItem> SNARE_VINE =
            registerTooltipBlockItem("snare_vine", ModBlocks.SNARE_VINE, "tooltip.spitewood.snare_vine");
    public static final DeferredItem<BlockItem> SLAP_BUSH =
            registerTooltipBlockItem("slap_bush", ModBlocks.SLAP_BUSH, "tooltip.spitewood.slap_bush");
    public static final DeferredItem<BlockItem> SPITTER_BLOOM =
            registerTooltipBlockItem("spitter_bloom", ModBlocks.SPITTER_BLOOM, "tooltip.spitewood.spitter_bloom");
    public static final DeferredItem<BlockItem> BAIT_BERRY_BUSH =
            registerTooltipBlockItem("bait_berry_bush", ModBlocks.BAIT_BERRY_BUSH, "tooltip.spitewood.bait_berry_bush");

    public static final DeferredItem<Item> BAIT_BERRY = ITEMS.register("bait_berry",
            () -> new TooltipItem(new Item.Properties().food(
                    new FoodProperties.Builder()
                            .nutrition(4)
                            .saturationModifier(0.4F)
                            .build()
            ), "tooltip.spitewood.bait_berry"));

    public static final DeferredItem<BlockItem> STRIPPED_SPITEWOOD_LOG =
            ITEMS.registerSimpleBlockItem("stripped_spitewood_log", ModBlocks.STRIPPED_SPITEWOOD_LOG);
    public static final DeferredItem<BlockItem> SPITE_APPLE_CLUSTER =
            registerTooltipBlockItem("spite_apple_cluster", ModBlocks.SPITE_APPLE_CLUSTER, "tooltip.spitewood.spite_apple_cluster");
    public static final DeferredItem<BlockItem> SPITE_APPLE_SAPLING =
            registerTooltipBlockItem("spite_apple_sapling", ModBlocks.SPITE_APPLE_SAPLING, "tooltip.spitewood.spite_apple_sapling");
    public static final DeferredItem<BlockItem> TIMBER_TRAP_BASE =
            registerTooltipBlockItem("timber_trap_base", ModBlocks.TIMBER_TRAP_BASE, "tooltip.spitewood.timber_trap_base");
    public static final DeferredItem<BlockItem> TIMBER_TRAP_SAPLING =
            registerTooltipBlockItem("timber_trap_sapling", ModBlocks.TIMBER_TRAP_SAPLING, "tooltip.spitewood.timber_trap_sapling");
    public static final DeferredItem<BlockItem> VORTEX_BLOOM =
            registerTooltipBlockItem("vortex_bloom", ModBlocks.VORTEX_BLOOM, "tooltip.spitewood.vortex_bloom");
    public static final DeferredItem<BlockItem> AXE_STUMP =
            registerTooltipBlockItem("axe_stump", ModBlocks.AXE_STUMP, "tooltip.spitewood.axe_stump");

    public static final DeferredItem<BlockItem> CINDERBARK_LOG =
            ITEMS.registerSimpleBlockItem("cinderbark_log", ModBlocks.CINDERBARK_LOG);
    public static final DeferredItem<BlockItem> STRIPPED_CINDERBARK_LOG =
            ITEMS.registerSimpleBlockItem("stripped_cinderbark_log", ModBlocks.STRIPPED_CINDERBARK_LOG);
    public static final DeferredItem<BlockItem> CINDERBARK_PLANKS =
            ITEMS.registerSimpleBlockItem("cinderbark_planks", ModBlocks.CINDERBARK_PLANKS);
    public static final DeferredItem<BlockItem> CINDERBARK_LEAVES =
            ITEMS.registerSimpleBlockItem("cinderbark_leaves", ModBlocks.CINDERBARK_LEAVES);
    public static final DeferredItem<BlockItem> CINDERBARK_SAPLING =
            ITEMS.registerSimpleBlockItem("cinderbark_sapling", ModBlocks.CINDERBARK_SAPLING);
    public static final DeferredItem<BlockItem> CINDERBARK_POD =
            registerTooltipBlockItem("cinderbark_pod", ModBlocks.CINDERBARK_POD, "tooltip.spitewood.cinderbark_pod");
    public static final DeferredItem<BlockItem> GLOOM_PUFFSHROOM =
            registerTooltipBlockItem("gloom_puffshroom", ModBlocks.GLOOM_PUFFSHROOM, "tooltip.spitewood.gloom_puffshroom");
    public static final DeferredItem<BlockItem> HANGING_GRAPPLE_VINE =
            registerTooltipBlockItem("hanging_grapple_vine", ModBlocks.HANGING_GRAPPLE_VINE, "tooltip.spitewood.hanging_grapple_vine");

    public static final DeferredItem<DeferredSpawnEggItem> CINDER_BEETLE_SPAWN_EGG = ITEMS.register("cinder_beetle_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.CINDER_BEETLE, 0x3E2B22, 0xB57C3C, new Item.Properties()));

    // --- Spitewood Building Wood Set ---

    public static final DeferredItem<BlockItem> SPITEWOOD_WOOD =
            ITEMS.registerSimpleBlockItem("spitewood_wood", ModBlocks.SPITEWOOD_WOOD);
    public static final DeferredItem<BlockItem> STRIPPED_SPITEWOOD_WOOD =
            ITEMS.registerSimpleBlockItem("stripped_spitewood_wood", ModBlocks.STRIPPED_SPITEWOOD_WOOD);
    public static final DeferredItem<BlockItem> SPITEWOOD_STAIRS =
            ITEMS.registerSimpleBlockItem("spitewood_stairs", ModBlocks.SPITEWOOD_STAIRS);
    public static final DeferredItem<BlockItem> SPITEWOOD_SLAB =
            ITEMS.registerSimpleBlockItem("spitewood_slab", ModBlocks.SPITEWOOD_SLAB);
    public static final DeferredItem<BlockItem> SPITEWOOD_FENCE =
            ITEMS.registerSimpleBlockItem("spitewood_fence", ModBlocks.SPITEWOOD_FENCE);
    public static final DeferredItem<BlockItem> SPITEWOOD_FENCE_GATE =
            ITEMS.registerSimpleBlockItem("spitewood_fence_gate", ModBlocks.SPITEWOOD_FENCE_GATE);
    public static final DeferredItem<BlockItem> SPITEWOOD_DOOR =
            ITEMS.register("spitewood_door", () -> new DoubleHighBlockItem(ModBlocks.SPITEWOOD_DOOR.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> SPITEWOOD_TRAPDOOR =
            ITEMS.registerSimpleBlockItem("spitewood_trapdoor", ModBlocks.SPITEWOOD_TRAPDOOR);
    public static final DeferredItem<BlockItem> SPITEWOOD_BUTTON =
            ITEMS.registerSimpleBlockItem("spitewood_button", ModBlocks.SPITEWOOD_BUTTON);
    public static final DeferredItem<BlockItem> SPITEWOOD_PRESSURE_PLATE =
            ITEMS.registerSimpleBlockItem("spitewood_pressure_plate", ModBlocks.SPITEWOOD_PRESSURE_PLATE);

    // --- Cinderbark Building Wood Set ---

    public static final DeferredItem<BlockItem> CINDERBARK_WOOD =
            ITEMS.registerSimpleBlockItem("cinderbark_wood", ModBlocks.CINDERBARK_WOOD);
    public static final DeferredItem<BlockItem> STRIPPED_CINDERBARK_WOOD =
            ITEMS.registerSimpleBlockItem("stripped_cinderbark_wood", ModBlocks.STRIPPED_CINDERBARK_WOOD);
    public static final DeferredItem<BlockItem> CINDERBARK_STAIRS =
            ITEMS.registerSimpleBlockItem("cinderbark_stairs", ModBlocks.CINDERBARK_STAIRS);
    public static final DeferredItem<BlockItem> CINDERBARK_SLAB =
            ITEMS.registerSimpleBlockItem("cinderbark_slab", ModBlocks.CINDERBARK_SLAB);
    public static final DeferredItem<BlockItem> CINDERBARK_FENCE =
            ITEMS.registerSimpleBlockItem("cinderbark_fence", ModBlocks.CINDERBARK_FENCE);
    public static final DeferredItem<BlockItem> CINDERBARK_FENCE_GATE =
            ITEMS.registerSimpleBlockItem("cinderbark_fence_gate", ModBlocks.CINDERBARK_FENCE_GATE);
    public static final DeferredItem<BlockItem> CINDERBARK_DOOR =
            ITEMS.register("cinderbark_door", () -> new DoubleHighBlockItem(ModBlocks.CINDERBARK_DOOR.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> CINDERBARK_TRAPDOOR =
            ITEMS.registerSimpleBlockItem("cinderbark_trapdoor", ModBlocks.CINDERBARK_TRAPDOOR);
    public static final DeferredItem<BlockItem> CINDERBARK_BUTTON =
            ITEMS.registerSimpleBlockItem("cinderbark_button", ModBlocks.CINDERBARK_BUTTON);
    public static final DeferredItem<BlockItem> CINDERBARK_PRESSURE_PLATE =
            ITEMS.registerSimpleBlockItem("cinderbark_pressure_plate", ModBlocks.CINDERBARK_PRESSURE_PLATE);

    // --- Phase 4 Traps & Rewards ---


    public static final DeferredItem<Item> CARAPACE_SHARD =
            registerTooltipItem("carapace_shard", "tooltip.spitewood.carapace_shard");

    public static final DeferredItem<BarkBootsItem> BARK_BOOTS =
            ITEMS.register("bark_boots", BarkBootsItem::new);

    private static DeferredItem<BlockItem> registerTooltipBlockItem(
            String name,
            DeferredBlock<? extends Block> block,
            String tooltipKey
    ) {
        return ITEMS.register(name, () -> new TooltipBlockItem(block.get(), new Item.Properties(), tooltipKey));
    }

    private static DeferredItem<Item> registerTooltipItem(String name, String tooltipKey) {
        return ITEMS.register(name, () -> new TooltipItem(new Item.Properties(), tooltipKey));
    }

    private static final class TooltipBlockItem extends BlockItem {
        private final String tooltipKey;

        private TooltipBlockItem(Block block, Properties properties, String tooltipKey) {
            super(block, properties);
            this.tooltipKey = tooltipKey;
        }

        @Override
        public void appendHoverText(
                ItemStack stack,
                Item.TooltipContext context,
                List<Component> tooltipComponents,
                TooltipFlag tooltipFlag
        ) {
            super.appendHoverText(stack, context, tooltipComponents, tooltipFlag);
            tooltipComponents.add(Component.translatable(tooltipKey).withStyle(ChatFormatting.GRAY));
            if (TrapSentinelHelper.isPermanentItem(stack)) {
                tooltipComponents.add(Component.translatable("tooltip.spitewood.sentinel_aligned").withStyle(ChatFormatting.AQUA));
            }
        }
    }

    private static final class TooltipItem extends Item {
        private final String tooltipKey;

        private TooltipItem(Properties properties, String tooltipKey) {
            super(properties);
            this.tooltipKey = tooltipKey;
        }

        @Override
        public void appendHoverText(
                ItemStack stack,
                Item.TooltipContext context,
                List<Component> tooltipComponents,
                TooltipFlag tooltipFlag
        ) {
            super.appendHoverText(stack, context, tooltipComponents, tooltipFlag);
            tooltipComponents.add(Component.translatable(tooltipKey).withStyle(ChatFormatting.GRAY));
        }
    }

    private ModItems() {}
}
