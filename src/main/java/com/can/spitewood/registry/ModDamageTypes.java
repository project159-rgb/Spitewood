package com.can.spitewood.registry;

import com.can.spitewood.SpitewoodMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;

/**
 * Custom {@link DamageType} keys for Spitewood hazards so entity-less block/projectile traps
 * always format clean localized death messages (instead of vanilla {@code death.attack.mob}
 * printing raw {@code %1$s, %2$s} placeholders when the causing entity is {@code null}).
 */
public final class ModDamageTypes {
    public static final ResourceKey<DamageType> SPLINTER =
            ResourceKey.create(Registries.DAMAGE_TYPE, SpitewoodMod.id("splinter"));
    public static final ResourceKey<DamageType> SPORE =
            ResourceKey.create(Registries.DAMAGE_TYPE, SpitewoodMod.id("spore"));
    public static final ResourceKey<DamageType> HOMING_APPLE =
            ResourceKey.create(Registries.DAMAGE_TYPE, SpitewoodMod.id("homing_apple"));
    public static final ResourceKey<DamageType> FALLING_TIMBER =
            ResourceKey.create(Registries.DAMAGE_TYPE, SpitewoodMod.id("falling_timber"));
    public static final ResourceKey<DamageType> AXE_STUMP =
            ResourceKey.create(Registries.DAMAGE_TYPE, SpitewoodMod.id("axe_stump"));
    public static final ResourceKey<DamageType> SLAP_BUSH =
            ResourceKey.create(Registries.DAMAGE_TYPE, SpitewoodMod.id("slap_bush"));
    public static final ResourceKey<DamageType> BAIT_BERRY =
            ResourceKey.create(Registries.DAMAGE_TYPE, SpitewoodMod.id("bait_berry"));
    public static final ResourceKey<DamageType> GRAPPLE_VINE =
            ResourceKey.create(Registries.DAMAGE_TYPE, SpitewoodMod.id("grapple_vine"));

    private ModDamageTypes() {}
}
