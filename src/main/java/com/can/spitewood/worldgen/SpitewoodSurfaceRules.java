package com.can.spitewood.worldgen;

import com.can.spitewood.registry.ModWorldGen;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Noises;
import net.minecraft.world.level.levelgen.SurfaceRules;

public final class SpitewoodSurfaceRules {
    private static final SurfaceRules.RuleSource GRASS_BLOCK = makeStateRule(Blocks.GRASS_BLOCK);
    private static final SurfaceRules.RuleSource PODZOL = makeStateRule(Blocks.PODZOL);
    private static final SurfaceRules.RuleSource COARSE_DIRT = makeStateRule(Blocks.COARSE_DIRT);
    private static final SurfaceRules.RuleSource MOSS_BLOCK = makeStateRule(Blocks.MOSS_BLOCK);
    private static final SurfaceRules.RuleSource DIRT = makeStateRule(Blocks.DIRT);

    public static SurfaceRules.RuleSource makeRules() {
        SurfaceRules.ConditionSource isAboveWater = SurfaceRules.waterBlockCheck(-1, 0);
        SurfaceRules.ConditionSource isNotDeepUnderwater = SurfaceRules.waterStartCheck(-6, -1);

        // Consistent raw Noises.SURFACE thresholds across all floor rules
        SurfaceRules.RuleSource floorSurface = SurfaceRules.sequence(
                SurfaceRules.ifTrue(
                        SurfaceRules.noiseCondition(Noises.SURFACE, 0.20, Double.MAX_VALUE),
                        COARSE_DIRT
                ),
                SurfaceRules.ifTrue(
                        SurfaceRules.noiseCondition(Noises.SURFACE, 0.067, Double.MAX_VALUE),
                        PODZOL
                ),
                SurfaceRules.ifTrue(
                        SurfaceRules.noiseCondition(Noises.SURFACE, -0.26, -0.10),
                        MOSS_BLOCK
                ),
                GRASS_BLOCK
        );

        SurfaceRules.RuleSource spitewoodSurface = SurfaceRules.sequence(
                SurfaceRules.ifTrue(
                        SurfaceRules.ON_FLOOR,
                        SurfaceRules.ifTrue(isAboveWater, floorSurface)
                ),
                SurfaceRules.ifTrue(
                        isNotDeepUnderwater,
                        SurfaceRules.ifTrue(SurfaceRules.UNDER_FLOOR, DIRT)
                )
        );

        // Contiguous raw Noises.SURFACE bands for Ancient Spitewood:
        // [0.16, +inf) Coarse Dirt, [-0.15, 0.16) Podzol, [-0.55, -0.15) Moss, (-inf, -0.55) Grass
        SurfaceRules.RuleSource ancientFloorSurface = SurfaceRules.sequence(
                SurfaceRules.ifTrue(
                        SurfaceRules.noiseCondition(Noises.SURFACE, 0.16, Double.MAX_VALUE),
                        COARSE_DIRT
                ),
                SurfaceRules.ifTrue(
                        SurfaceRules.noiseCondition(Noises.SURFACE, -0.15, Double.MAX_VALUE),
                        PODZOL
                ),
                SurfaceRules.ifTrue(
                        SurfaceRules.noiseCondition(Noises.SURFACE, -0.55, -0.15),
                        MOSS_BLOCK
                ),
                GRASS_BLOCK
        );

        SurfaceRules.RuleSource ancientSpitewoodSurface = SurfaceRules.sequence(
                SurfaceRules.ifTrue(
                        SurfaceRules.ON_FLOOR,
                        SurfaceRules.ifTrue(isAboveWater, ancientFloorSurface)
                ),
                SurfaceRules.ifTrue(
                        isNotDeepUnderwater,
                        SurfaceRules.ifTrue(SurfaceRules.UNDER_FLOOR, DIRT)
                )
        );

        return SurfaceRules.ifTrue(
                SurfaceRules.abovePreliminarySurface(),
                SurfaceRules.sequence(
                        SurfaceRules.ifTrue(
                                SurfaceRules.isBiome(ModWorldGen.SPITEWOOD_BIOME),
                                spitewoodSurface
                        ),
                        SurfaceRules.ifTrue(
                                SurfaceRules.isBiome(ModWorldGen.ANCIENT_SPITEWOOD_BIOME),
                                ancientSpitewoodSurface
                        )
                )
        );
    }

    private static SurfaceRules.RuleSource makeStateRule(Block block) {
        return SurfaceRules.state(block.defaultBlockState());
    }

    private SpitewoodSurfaceRules() {}
}
