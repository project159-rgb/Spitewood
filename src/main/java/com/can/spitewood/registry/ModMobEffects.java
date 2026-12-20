package com.can.spitewood.registry;

import com.can.spitewood.SpitewoodMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Custom vanilla-style status effects added by Spitewood.
 */
public final class ModMobEffects {
    public static final DeferredRegister<MobEffect> MOB_EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, SpitewoodMod.MOD_ID);

    public static final DeferredHolder<MobEffect, MobEffect> STEADFAST =
            MOB_EFFECTS.register("steadfast", () -> new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0xA6753B)
                    .addAttributeModifier(
                            Attributes.KNOCKBACK_RESISTANCE,
                            SpitewoodMod.id("effect.steadfast"),
                            0.5D,
                            AttributeModifier.Operation.ADD_VALUE
                    ));

    public static final DeferredHolder<MobEffect, MobEffect> THORNSKIN =
            MOB_EFFECTS.register("thornskin", () -> new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0x7A333E));

    public static final DeferredHolder<MobEffect, MobEffect> UNSTEADY =
            MOB_EFFECTS.register("unsteady", () -> new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x6E8296));

    public static final DeferredHolder<MobEffect, MobEffect> BAIT =
            MOB_EFFECTS.register("bait", () -> new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xC94B2C));

    public static final DeferredHolder<MobEffect, MobEffect> SENTINEL =
            MOB_EFFECTS.register("sentinel", () -> new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0x45C4D4));

    private static final class SimpleMobEffect extends MobEffect {
        public SimpleMobEffect(MobEffectCategory category, int color) {
            super(category, color);
        }
    }

    private ModMobEffects() {}
}
