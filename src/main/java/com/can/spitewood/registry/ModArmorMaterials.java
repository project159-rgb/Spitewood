package com.can.spitewood.registry;

import com.can.spitewood.SpitewoodMod;
import net.minecraft.Util;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumMap;
import java.util.List;

public final class ModArmorMaterials {
    public static final DeferredRegister<ArmorMaterial> ARMOR_MATERIALS =
            DeferredRegister.create(Registries.ARMOR_MATERIAL, SpitewoodMod.MOD_ID);

    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> BARK =
            ARMOR_MATERIALS.register("bark", () -> new ArmorMaterial(
                    Util.make(new EnumMap<>(ArmorItem.Type.class), map -> {
                        map.put(ArmorItem.Type.BOOTS, 2);
                        map.put(ArmorItem.Type.LEGGINGS, 4);
                        map.put(ArmorItem.Type.CHESTPLATE, 5);
                        map.put(ArmorItem.Type.HELMET, 2);
                        map.put(ArmorItem.Type.BODY, 4);
                    }),
                    12,
                    SoundEvents.ARMOR_EQUIP_TURTLE,
                    () -> Ingredient.of(ModItems.CARAPACE_SHARD.get()),
                    List.of(new ArmorMaterial.Layer(SpitewoodMod.id("bark"))),
                    0.5F,
                    0.05F
            ));

    private ModArmorMaterials() {}
}
