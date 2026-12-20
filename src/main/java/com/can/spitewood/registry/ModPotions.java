package com.can.spitewood.registry;

import com.can.spitewood.SpitewoodMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.alchemy.Potion;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Custom vanilla-style potions brewed from Spitewood ingredients.
 * <p>
 * Supports vanilla Splash Potions, Lingering Potions, and Tipped Arrows automatically across
 * all five Spitewood potion lines: Steadfast, Unsteady, Thornskin, Bait, and Sentinel.
 */
public final class ModPotions {
    public static final DeferredRegister<Potion> POTIONS =
            DeferredRegister.create(Registries.POTION, SpitewoodMod.MOD_ID);

    public static final DeferredHolder<Potion, Potion> STEADFAST =
            POTIONS.register("steadfast", () -> new Potion(
                    "spitewood_steadfast",
                    new MobEffectInstance(ModMobEffects.STEADFAST, 3600, 0)
            ));

    public static final DeferredHolder<Potion, Potion> LONG_STEADFAST =
            POTIONS.register("long_steadfast", () -> new Potion(
                    "spitewood_steadfast",
                    new MobEffectInstance(ModMobEffects.STEADFAST, 9600, 0)
            ));

    public static final DeferredHolder<Potion, Potion> STRONG_STEADFAST =
            POTIONS.register("strong_steadfast", () -> new Potion(
                    "spitewood_steadfast",
                    new MobEffectInstance(ModMobEffects.STEADFAST, 1800, 1)
            ));

    public static final DeferredHolder<Potion, Potion> UNSTEADY =
            POTIONS.register("unsteady", () -> new Potion(
                    "spitewood_unsteady",
                    new MobEffectInstance(ModMobEffects.UNSTEADY, 1800, 0)
            ));

    public static final DeferredHolder<Potion, Potion> LONG_UNSTEADY =
            POTIONS.register("long_unsteady", () -> new Potion(
                    "spitewood_unsteady",
                    new MobEffectInstance(ModMobEffects.UNSTEADY, 4800, 0)
            ));

    public static final DeferredHolder<Potion, Potion> STRONG_UNSTEADY =
            POTIONS.register("strong_unsteady", () -> new Potion(
                    "spitewood_unsteady",
                    new MobEffectInstance(ModMobEffects.UNSTEADY, 900, 1)
            ));

    public static final DeferredHolder<Potion, Potion> THORNSKIN =
            POTIONS.register("thornskin", () -> new Potion(
                    "spitewood_thornskin",
                    new MobEffectInstance(ModMobEffects.THORNSKIN, 3600, 0)
            ));

    public static final DeferredHolder<Potion, Potion> LONG_THORNSKIN =
            POTIONS.register("long_thornskin", () -> new Potion(
                    "spitewood_thornskin",
                    new MobEffectInstance(ModMobEffects.THORNSKIN, 9600, 0)
            ));

    public static final DeferredHolder<Potion, Potion> STRONG_THORNSKIN =
            POTIONS.register("strong_thornskin", () -> new Potion(
                    "spitewood_thornskin",
                    new MobEffectInstance(ModMobEffects.THORNSKIN, 1800, 1)
            ));

    public static final DeferredHolder<Potion, Potion> BAIT =
            POTIONS.register("bait", () -> new Potion(
                    "spitewood_bait",
                    new MobEffectInstance(ModMobEffects.BAIT, 400, 0)
            ));

    public static final DeferredHolder<Potion, Potion> LONG_BAIT =
            POTIONS.register("long_bait", () -> new Potion(
                    "spitewood_bait",
                    new MobEffectInstance(ModMobEffects.BAIT, 800, 0)
            ));

    public static final DeferredHolder<Potion, Potion> SENTINEL =
            POTIONS.register("sentinel", () -> new Potion(
                    "spitewood_sentinel",
                    new MobEffectInstance(ModMobEffects.SENTINEL, 400, 0)
            ));

    public static final DeferredHolder<Potion, Potion> LONG_SENTINEL =
            POTIONS.register("long_sentinel", () -> new Potion(
                    "spitewood_sentinel",
                    new MobEffectInstance(ModMobEffects.SENTINEL, 800, 0)
            ));

    private ModPotions() {}
}
