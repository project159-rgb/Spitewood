package com.can.spitewood.registry;

import com.can.spitewood.SpitewoodMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, SpitewoodMod.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN =
            CREATIVE_MODE_TABS.register("main", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.spitewood.main"))
                    .icon(() -> new ItemStack(ModItems.AMBUSH_TREE_CORE.get()))
                    .displayItems((params, output) -> {
                        // Spitewood wood set
                        output.accept(ModItems.SPITEWOOD_LOG.get());
                        output.accept(ModItems.SPITEWOOD_WOOD.get());
                        output.accept(ModItems.STRIPPED_SPITEWOOD_LOG.get());
                        output.accept(ModItems.STRIPPED_SPITEWOOD_WOOD.get());
                        output.accept(ModItems.SPITEWOOD_PLANKS.get());
                        output.accept(ModItems.SPITEWOOD_STAIRS.get());
                        output.accept(ModItems.SPITEWOOD_SLAB.get());
                        output.accept(ModItems.SPITEWOOD_FENCE.get());
                        output.accept(ModItems.SPITEWOOD_FENCE_GATE.get());
                        output.accept(ModItems.SPITEWOOD_DOOR.get());
                        output.accept(ModItems.SPITEWOOD_TRAPDOOR.get());
                        output.accept(ModItems.SPITEWOOD_PRESSURE_PLATE.get());
                        output.accept(ModItems.SPITEWOOD_BUTTON.get());
                        output.accept(ModItems.SPITEWOOD_LEAVES.get());
                        output.accept(ModItems.SPITEWOOD_SAPLING.get());

                        // Cinderbark wood set
                        output.accept(ModItems.CINDERBARK_LOG.get());
                        output.accept(ModItems.CINDERBARK_WOOD.get());
                        output.accept(ModItems.STRIPPED_CINDERBARK_LOG.get());
                        output.accept(ModItems.STRIPPED_CINDERBARK_WOOD.get());
                        output.accept(ModItems.CINDERBARK_PLANKS.get());
                        output.accept(ModItems.CINDERBARK_STAIRS.get());
                        output.accept(ModItems.CINDERBARK_SLAB.get());
                        output.accept(ModItems.CINDERBARK_FENCE.get());
                        output.accept(ModItems.CINDERBARK_FENCE_GATE.get());
                        output.accept(ModItems.CINDERBARK_DOOR.get());
                        output.accept(ModItems.CINDERBARK_TRAPDOOR.get());
                        output.accept(ModItems.CINDERBARK_PRESSURE_PLATE.get());
                        output.accept(ModItems.CINDERBARK_BUTTON.get());
                        output.accept(ModItems.CINDERBARK_LEAVES.get());
                        output.accept(ModItems.CINDERBARK_SAPLING.get());

                        // Tree & canopy traps
                        output.accept(ModItems.AMBUSH_TREE_CORE.get());
                        output.accept(ModItems.AMBUSH_SAPLING.get());
                        output.accept(ModItems.SPITE_APPLE_CLUSTER.get());
                        output.accept(ModItems.SPITE_APPLE_SAPLING.get());
                        output.accept(ModItems.TIMBER_TRAP_BASE.get());
                        output.accept(ModItems.TIMBER_TRAP_SAPLING.get());
                        output.accept(ModItems.CINDERBARK_POD.get());

                        // Ground & vine traps
                        output.accept(ModItems.CATAPULT_SHROOM.get());
                        output.accept(ModItems.SNARE_VINE.get());
                        output.accept(ModItems.HANGING_GRAPPLE_VINE.get());
                        output.accept(ModItems.SLAP_BUSH.get());
                        output.accept(ModItems.SPITTER_BLOOM.get());
                        output.accept(ModItems.GLOOM_PUFFSHROOM.get());
                        output.accept(ModItems.VORTEX_BLOOM.get());
                        output.accept(ModItems.AXE_STUMP.get());
                        output.accept(ModItems.BAIT_BERRY_BUSH.get());

                        // Rewards, food & entities
                        output.accept(ModItems.BAIT_BERRY.get());
                        output.accept(ModItems.CARAPACE_SHARD.get());
                        output.accept(ModItems.BARK_BOOTS.get());
                        output.accept(ModItems.CINDER_BEETLE_SPAWN_EGG.get());
                    })
                    .build());

    private ModCreativeTabs() {}
}
