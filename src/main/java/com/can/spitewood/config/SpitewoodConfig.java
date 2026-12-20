package com.can.spitewood.config;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class SpitewoodConfig {
    public static final ModConfigSpec COMMON_SPEC;

    public static final ModConfigSpec.IntValue BIOME_WEIGHT;

    public static final ModConfigSpec.DoubleValue AMBUSH_RANGE;
    public static final ModConfigSpec.DoubleValue AMBUSH_SOUND_RANGE;
    public static final ModConfigSpec.DoubleValue AMBUSH_SPLINTER_DAMAGE;
    public static final ModConfigSpec.IntValue AMBUSH_SHIELD_RELOAD_TICKS;

    public static final ModConfigSpec.DoubleValue CATAPULT_LAUNCH_VELOCITY;

    public static final ModConfigSpec.IntValue SNARE_DURATION_TICKS;
    public static final ModConfigSpec.IntValue SNARE_IMMUNITY_TICKS;

    public static final ModConfigSpec.DoubleValue SLAP_RANGE;
    public static final ModConfigSpec.DoubleValue SLAP_KNOCKBACK;
    public static final ModConfigSpec.DoubleValue SLAP_DAMAGE;

    public static final ModConfigSpec.DoubleValue SPITTER_RANGE;
    public static final ModConfigSpec.DoubleValue SPITTER_DAMAGE;

    public static final ModConfigSpec.DoubleValue BAIT_BITE_DAMAGE;
    public static final ModConfigSpec.DoubleValue BAIT_ALARM_RANGE;
    public static final ModConfigSpec.IntValue BAIT_ALARM_DURATION_TICKS;

    public static final ModConfigSpec.DoubleValue APPLE_TRIGGER_RANGE;
    public static final ModConfigSpec.IntValue HOMING_APPLE_FUSE_TICKS;
    public static final ModConfigSpec.DoubleValue HOMING_APPLE_DAMAGE;

    public static final ModConfigSpec.DoubleValue TIMBER_TRIGGER_RANGE;
    public static final ModConfigSpec.DoubleValue TIMBER_CRUSH_DAMAGE;

    public static final ModConfigSpec.DoubleValue VORTEX_RANGE;
    public static final ModConfigSpec.DoubleValue VORTEX_PULL_STRENGTH;
    public static final ModConfigSpec.IntValue VORTEX_CLOSED_TICKS;

    public static final ModConfigSpec.DoubleValue AXE_STUMP_DAMAGE;
    public static final ModConfigSpec.IntValue AXE_STUMP_COOLDOWN_TICKS;

    public static final ModConfigSpec.DoubleValue CINDERBARK_POD_SOUND_RANGE;

    public static final ModConfigSpec.DoubleValue CINDER_BEETLE_HEALTH;
    public static final ModConfigSpec.DoubleValue CINDER_BEETLE_DAMAGE;

    public static final ModConfigSpec.DoubleValue GLOOM_PUFFSHROOM_RANGE;
    public static final ModConfigSpec.IntValue GLOOM_PUFFSHROOM_BLINDNESS_TICKS;

    public static final ModConfigSpec.IntValue GRAPPLE_VINE_HOLD_TICKS;
    public static final ModConfigSpec.DoubleValue GRAPPLE_VINE_DAMAGE;

    public static final ModConfigSpec.DoubleValue BIOME_BONEMEAL_TRAP_CHANCE;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.push("worldgen");
        BIOME_WEIGHT = b
                .comment("TerraBlender Overworld region weight for Spitewood Forest (higher = more frequent).")
                .defineInRange("biomeWeight", 3, 1, 32);
        b.pop();

        b.push("ambush_tree");
        AMBUSH_RANGE = b
                .comment("Maximum firing range in blocks when an Ambush Tree is provoked directly.")
                .defineInRange("ambushRange", 22.0, 8.0, 64.0);
        AMBUSH_SOUND_RANGE = b
                .comment("Close-range radius in blocks within which loud vibrations/sounds provoke a single warning splinter.")
                .defineInRange("ambushSoundRange", 5.5, 2.0, 12.0);
        AMBUSH_SPLINTER_DAMAGE = b
                .comment("Damage dealt by an Ambush Tree wood splinter projectile.")
                .defineInRange("ambushSplinterDamage", 4.0, 0.5, 20.0);
        AMBUSH_SHIELD_RELOAD_TICKS = b
                .comment("Reload cooldown in ticks forced on an Ambush Tree when its splinter is blocked with a Shield.")
                .defineInRange("ambushShieldReloadTicks", 50, 10, 200);
        b.pop();

        b.push("catapult_shroom");
        CATAPULT_LAUNCH_VELOCITY = b
                .comment("Vertical launch velocity applied by Catapult Shroom (~1.32 launches roughly 10 blocks high).")
                .defineInRange("catapultLaunchVelocity", 1.32, 0.5, 2.5);
        b.pop();

        b.push("snare_vine");
        SNARE_DURATION_TICKS = b
                .comment("Root/stun duration in ticks applied by Snare Vine (50 = 2.5 seconds).")
                .defineInRange("snareDurationTicks", 50, 10, 200);
        SNARE_IMMUNITY_TICKS = b
                .comment("Immunity window in ticks granted after escaping or breaking a Snare Vine (60 = 3 seconds).")
                .defineInRange("snareImmunityTicks", 60, 10, 200);
        b.pop();

        b.push("slap_bush");
        SLAP_RANGE = b
                .comment("Trigger radius in blocks for Slap Bush.")
                .defineInRange("slapRange", 2.6, 1.0, 6.0);
        SLAP_KNOCKBACK = b
                .comment("Horizontal knockback strength dealt by Slap Bush.")
                .defineInRange("slapKnockback", 1.65, 0.4, 4.0);
        SLAP_DAMAGE = b
                .comment("Damage dealt by a Slap Bush whip.")
                .defineInRange("slapDamage", 2.0, 0.0, 20.0);
        b.pop();

        b.push("spitter_bloom");
        SPITTER_RANGE = b
                .comment("Target detection and firing range in blocks for Spitter Bloom.")
                .defineInRange("spitterRange", 10.0, 4.0, 24.0);
        SPITTER_DAMAGE = b
                .comment("Direct hit damage dealt by a Spitter Bloom toxic spore.")
                .defineInRange("spitterDamage", 2.0, 0.0, 20.0);
        b.pop();

        b.push("bait_berry");
        BAIT_BITE_DAMAGE = b
                .comment("Bite damage dealt when harvesting or breaking a ripe Bait Berry Bush.")
                .defineInRange("baitBiteDamage", 3.0, 0.0, 20.0);
        BAIT_ALARM_RANGE = b
                .comment("Radius in blocks within which harvesting a Bait Berry wakes all loaded Ambush Trees.")
                .defineInRange("baitAlarmRange", 64.0, 16.0, 128.0);
        BAIT_ALARM_DURATION_TICKS = b
                .comment("Duration in ticks of the Ambush Tree alarm salvo triggered by Bait Berry (80 = 4 seconds).")
                .defineInRange("baitAlarmDurationTicks", 80, 20, 240);
        b.pop();

        b.push("spite_apple");
        APPLE_TRIGGER_RANGE = b
                .comment("Detection radius in blocks within which a ripe Spite Apple Cluster drops and chases targets.")
                .defineInRange("appleTriggerRange", 5.0, 2.0, 12.0);
        HOMING_APPLE_FUSE_TICKS = b
                .comment("Fuse duration in ticks before a Homing Apple detonates (90 = 4.5 seconds).")
                .defineInRange("homingAppleFuseTicks", 90, 30, 200);
        HOMING_APPLE_DAMAGE = b
                .comment("Explosion damage dealt by a Homing Apple (non-destructive explosion).")
                .defineInRange("homingAppleDamage", 5.0, 0.5, 20.0);
        b.pop();

        b.push("timber_trap");
        TIMBER_TRIGGER_RANGE = b
                .comment("Proximity trigger radius in blocks for a Timber Trap Tree.")
                .defineInRange("timberTriggerRange", 4.2, 2.0, 10.0);
        TIMBER_CRUSH_DAMAGE = b
                .comment("Crush damage dealt when a Falling Timber trunk lands on a target.")
                .defineInRange("timberCrushDamage", 8.0, 1.0, 30.0);
        b.pop();

        b.push("vortex_bloom");
        VORTEX_RANGE = b
                .comment("Suction radius in blocks for Vortex Bloom.")
                .defineInRange("vortexRange", 5.8, 2.5, 12.0);
        VORTEX_PULL_STRENGTH = b
                .comment("Per-tick inward pull acceleration applied by Vortex Bloom.")
                .defineInRange("vortexPullStrength", 0.085, 0.02, 0.25);
        VORTEX_CLOSED_TICKS = b
                .comment("Duration in ticks that Vortex Bloom stays shut after being punched (80 = 4 seconds).")
                .defineInRange("vortexClosedTicks", 80, 20, 200);
        b.pop();

        b.push("axe_stump");
        AXE_STUMP_DAMAGE = b
                .comment("Slash damage dealt by an Axe Stump 360-degree sweep.")
                .defineInRange("axeStumpDamage", 5.0, 1.0, 20.0);
        AXE_STUMP_COOLDOWN_TICKS = b
                .comment("Cooldown in ticks between Axe Stump swings (50 = 2.5 seconds).")
                .defineInRange("axeStumpCooldownTicks", 50, 10, 200);
        b.pop();

        b.push("cinderbark");
        CINDERBARK_POD_SOUND_RANGE = b
                .comment("Close-range radius in blocks within which loud vibrations/sounds drop a ripe Cinderbark Pod.")
                .defineInRange("cinderbarkPodSoundRange", 5.5, 2.0, 12.0);
        b.pop();

        b.push("cinder_beetle");
        CINDER_BEETLE_HEALTH = b
                .comment("Maximum health of a Cinder Beetle (10.0 = 5 hearts).")
                .defineInRange("cinderBeetleHealth", 10.0, 2.0, 20.0);
        CINDER_BEETLE_DAMAGE = b
                .comment("Contact/charge damage dealt by a Cinder Beetle.")
                .defineInRange("cinderBeetleDamage", 3.0, 0.5, 12.0);
        b.pop();

        b.push("gloom_puffshroom");
        GLOOM_PUFFSHROOM_RANGE = b
                .comment("Proximity detection radius in blocks for Gloom Puffshroom.")
                .defineInRange("gloomPuffshroomRange", 2.6, 1.2, 6.0);
        GLOOM_PUFFSHROOM_BLINDNESS_TICKS = b
                .comment("Blindness duration in ticks applied by Gloom Puffshroom spore cloud (65 = 3.25 seconds).")
                .defineInRange("gloomPuffshroomBlindnessTicks", 65, 20, 200);
        b.pop();

        b.push("hanging_grapple_vine");
        GRAPPLE_VINE_HOLD_TICKS = b
                .comment("Suspension hold duration in ticks for Hanging Grapple Vine (45 = 2.25 seconds).")
                .defineInRange("grappleVineHoldTicks", 45, 15, 120);
        GRAPPLE_VINE_DAMAGE = b
                .comment("Light thorn-snag damage dealt when Hanging Grapple Vine grabs a target (2.0 = 1 heart).")
                .defineInRange("grappleVineDamage", 2.0, 0.0, 10.0);
        b.pop();

        b.push("biome_bonemeal");
        BIOME_BONEMEAL_TRAP_CHANCE = b
                .comment("Chance for using bone meal on a Grass Block inside Spitewood biomes to sprout a nearby natural biome trap.")
                .defineInRange("biomeBonemealTrapChance", 0.22, 0.0, 1.0);
        b.pop();

        COMMON_SPEC = b.build();
    }

    private SpitewoodConfig() {}
}
