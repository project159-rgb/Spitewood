package com.can.spitewood.registry;

import com.can.spitewood.SpitewoodMod;
import com.can.spitewood.entity.CinderBeetleEntity;
import com.can.spitewood.entity.FallingTimberEntity;
import com.can.spitewood.entity.HomingAppleEntity;
import com.can.spitewood.entity.SplinterProjectile;
import com.can.spitewood.entity.SporeProjectile;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, SpitewoodMod.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<SplinterProjectile>> SPLINTER_PROJECTILE =
            ENTITY_TYPES.register("splinter_projectile", () -> EntityType.Builder
                    .<SplinterProjectile>of(SplinterProjectile::new, MobCategory.MISC)
                    .sized(0.3F, 0.3F)
                    .clientTrackingRange(6)
                    .updateInterval(2)
                    .build("splinter_projectile"));

    public static final DeferredHolder<EntityType<?>, EntityType<SporeProjectile>> SPORE_PROJECTILE =
            ENTITY_TYPES.register("spore_projectile", () -> EntityType.Builder
                    .<SporeProjectile>of(SporeProjectile::new, MobCategory.MISC)
                    .sized(0.35F, 0.35F)
                    .clientTrackingRange(6)
                    .updateInterval(2)
                    .build("spore_projectile"));

    public static final DeferredHolder<EntityType<?>, EntityType<HomingAppleEntity>> HOMING_APPLE =
            ENTITY_TYPES.register("homing_apple", () -> EntityType.Builder
                    .<HomingAppleEntity>of(HomingAppleEntity::new, MobCategory.MISC)
                    .sized(0.45F, 0.45F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("homing_apple"));

    public static final DeferredHolder<EntityType<?>, EntityType<FallingTimberEntity>> FALLING_TIMBER =
            ENTITY_TYPES.register("falling_timber", () -> EntityType.Builder
                    .<FallingTimberEntity>of(FallingTimberEntity::new, MobCategory.MISC)
                    .sized(1.0F, 1.0F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("falling_timber"));

    public static final DeferredHolder<EntityType<?>, EntityType<CinderBeetleEntity>> CINDER_BEETLE =
            ENTITY_TYPES.register("cinder_beetle", () -> EntityType.Builder
                    .<CinderBeetleEntity>of(CinderBeetleEntity::new, MobCategory.MONSTER)
                    .sized(0.75F, 0.55F)
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build("cinder_beetle"));

    private ModEntities() {}
}
