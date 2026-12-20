package com.can.spitewood.client.render;

import com.can.spitewood.SpitewoodMod;
import com.can.spitewood.block.TrapSentinelHelper;
import com.can.spitewood.blockentity.VortexBloomBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * Renders the spinning 3D violet funnel petal blades, pulsing abyssal core, and swirling vortex disc
 * for {@link VortexBloomBlockEntity}.
 * <p>
 * Strict 1:1 vanilla texel density ({@code 1 model unit = 1 pixel = 1/16 block}) on {@code 32x32}
 * {@code textures/entity/vortex_funnel.png}:
 * <ul>
 *   <li>{@code abyss_core}: {@code 4x4x4} at {@code texOffs(0, 0)} -> UV {@code [0..16, 0..8)}</li>
 *   <li>{@code petal_blade} (x6): {@code 6x7x1} at {@code texOffs(16, 0)} -> UV {@code [16..30, 0..8)}</li>
 *   <li>{@code collar_ring}: {@code 6x3x6} at {@code texOffs(0, 8)} -> UV {@code [0..24, 8..17)}</li>
 *   <li>{@code outer_whorl} (x4): {@code 5x5x1} at {@code texOffs(0, 18)} -> UV {@code [0..12, 18..24)}</li>
 *   <li>{@code swirl_disc}: {@code 8x8} cutout horizontal vortex plane -> UV {@code [16..24, 18..26) / 32}</li>
 * </ul>
 * Uses {@link RenderType#entityCutoutNoCull(ResourceLocation)} for full Sodium + Iris compatibility.
 */
public class VortexBloomRenderer implements BlockEntityRenderer<VortexBloomBlockEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(SpitewoodMod.id("vortex_funnel"), "main");

    private static final ResourceLocation TEXTURE = SpitewoodMod.id("textures/entity/vortex_funnel.png");
    private static final float PIXEL_TO_BLOCK = 1.0F / 16.0F;
    private static final int PETAL_COUNT = 6;
    private static final int WHORL_COUNT = 4;

    private static final float SWIRL_U0 = 16.0F / 32.0F;
    private static final float SWIRL_U1 = 24.0F / 32.0F;
    private static final float SWIRL_V0 = 18.0F / 32.0F;
    private static final float SWIRL_V1 = 26.0F / 32.0F;

    private final ModelPart collarRing;
    private final ModelPart abyssCore;
    private final ModelPart petalSpinner;
    private final ModelPart[] petalBlades = new ModelPart[PETAL_COUNT];
    private final ModelPart whorlSpinner;
    private final ModelPart[] outerWhorls = new ModelPart[WHORL_COUNT];

    public VortexBloomRenderer(BlockEntityRendererProvider.Context context) {
        ModelPart root = context.bakeLayer(LAYER_LOCATION);
        this.collarRing = root.getChild("collar_ring");
        this.abyssCore = root.getChild("abyss_core");
        this.petalSpinner = root.getChild("petal_spinner");
        for (int i = 0; i < PETAL_COUNT; i++) {
            this.petalBlades[i] = this.petalSpinner.getChild("petal_arm_" + i).getChild("petal_blade");
        }
        this.whorlSpinner = root.getChild("whorl_spinner");
        for (int i = 0; i < WHORL_COUNT; i++) {
            this.outerWhorls[i] = this.whorlSpinner.getChild("whorl_arm_" + i).getChild("outer_whorl");
        }
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // Model space after Axis.XP.rotationDegrees(180F): -Y points UP, +Z points radially outward along each arm.
        // Ribbed dark-violet and mossy-sepal cup collar anchoring the funnel above the block stalk (6x3x6).
        root.addOrReplaceChild(
                "collar_ring",
                CubeListBuilder.create()
                        .texOffs(0, 8)
                        .addBox(-3.0F, -1.5F, -3.0F, 6.0F, 3.0F, 6.0F),
                PartPose.ZERO
        );

        // Pulsing dark indigo-black void heart nestled inside the funnel throat (4x4x4).
        root.addOrReplaceChild(
                "abyss_core",
                CubeListBuilder.create()
                        .texOffs(0, 0)
                        .addBox(-2.0F, -2.0F, -2.0F, 4.0F, 4.0F, 4.0F),
                PartPose.ZERO
        );

        // 6 swirling funnel petal blades nested under radial Y-rotated arms so -xRot flares them symmetrically outward
        // while zRot adds a clean turbine spiral cant (inner -Z face carries glowing lavender spiral veins!).
        PartDefinition petalSpinner = root.addOrReplaceChild("petal_spinner", CubeListBuilder.create(), PartPose.ZERO);
        for (int i = 0; i < PETAL_COUNT; i++) {
            float armYaw = (float) (i * (Math.PI * 2.0 / PETAL_COUNT));
            PartDefinition arm = petalSpinner.addOrReplaceChild(
                    "petal_arm_" + i,
                    CubeListBuilder.create(),
                    PartPose.rotation(0.0F, armYaw, 0.0F)
            );
            arm.addOrReplaceChild(
                    "petal_blade",
                    CubeListBuilder.create()
                            .texOffs(16, 0)
                            .addBox(-3.0F, -7.0F, -0.5F, 6.0F, 7.0F, 1.0F),
                    PartPose.offsetAndRotation(0.0F, 0.0F, 2.5F, -0.85F, 0.0F, 0.24F)
            );
        }

        // 4 wider outer vortex crest whorls counter-offset to amplify the spinning suction silhouette (5x5x1 each).
        PartDefinition whorlSpinner = root.addOrReplaceChild("whorl_spinner", CubeListBuilder.create(), PartPose.ZERO);
        for (int i = 0; i < WHORL_COUNT; i++) {
            float armYaw = (float) (i * (Math.PI * 0.5) + 0.39);
            PartDefinition arm = whorlSpinner.addOrReplaceChild(
                    "whorl_arm_" + i,
                    CubeListBuilder.create(),
                    PartPose.rotation(0.0F, armYaw, 0.0F)
            );
            arm.addOrReplaceChild(
                    "outer_whorl",
                    CubeListBuilder.create()
                            .texOffs(0, 18)
                            .addBox(-2.5F, -5.0F, -0.5F, 5.0F, 5.0F, 1.0F),
                    PartPose.offsetAndRotation(0.0F, -1.0F, 3.2F, -1.08F, 0.0F, 0.30F)
            );
        }

        return LayerDefinition.create(mesh, 32, 32);
    }

    @Override
    public void render(VortexBloomBlockEntity blockEntity, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        float openProgress = Mth.clamp(blockEntity.getOpenProgress(partialTick), 0.0F, 1.0F);
        if (openProgress <= 0.02F) {
            // Completely shut bud is already rendered crisply by vortex_bloom_closed.json
            return;
        }

        float spinAngle = blockEntity.getSpinAngle(partialTick);
        boolean sucking = blockEntity.isSucking();

        Level level = blockEntity.getLevel();
        float time = (level != null ? (level.getGameTime() & 0xFFFFL) : 0L) + partialTick;
        float posPhase = (blockEntity.getBlockPos().getX() * 19 + blockEntity.getBlockPos().getZ() * 13) * 0.23F;

        VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        int tint = TrapSentinelHelper.getTintColor(blockEntity.getBlockState());

        // 1. Grounded sepal/violet cup collar anchoring funnel cleanly onto the block cross stem
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.36F, 0.5F);
        float collarScale = Mth.lerp(openProgress, 0.65F, 1.0F);
        poseStack.scale(collarScale, collarScale, collarScale);
        poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
        this.collarRing.render(poseStack, consumer, packedLight, packedOverlay, tint);
        poseStack.popPose();

        // 2. Pulsing abyssal void core hovering right inside the open mouth
        float pulseAmp = sucking ? 0.14F : 0.05F;
        float corePulse = (1.0F + Mth.sin(time * (sucking ? 0.55F : 0.22F) + posPhase) * pulseAmp) * openProgress;
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.56F + Mth.sin(time * 0.18F + posPhase) * 0.025F, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-spinAngle * 1.35F));
        poseStack.mulPose(Axis.XP.rotationDegrees(Mth.sin(time * 0.25F + posPhase) * 14.0F));
        poseStack.scale(corePulse, corePulse, corePulse);
        poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
        this.abyssCore.render(poseStack, consumer, packedLight, packedOverlay, tint);
        poseStack.popPose();

        // 3. Spinning 6-blade main violet funnel petals (fold shut at open=0, flare wide open at open=1!)
        float petalFlare = Mth.lerp(openProgress, 0.12F, sucking ? 0.94F : 0.80F);
        float petalBreath = sucking ? Mth.sin(time * 0.42F + posPhase) * 0.06F : 0.0F;
        for (int i = 0; i < PETAL_COUNT; i++) {
            this.petalBlades[i].xRot = -(petalFlare + petalBreath);
        }

        poseStack.pushPose();
        poseStack.translate(0.5F, 0.44F, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(spinAngle));
        float funnelScale = Mth.lerp(openProgress, 0.45F, 1.0F);
        poseStack.scale(funnelScale, funnelScale, funnelScale);
        poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
        this.petalSpinner.render(poseStack, consumer, packedLight, packedOverlay, tint);
        poseStack.popPose();

        // 4. Outer swirling petal whorls spinning faster when actively pulling targets
        if (openProgress > 0.25F) {
            float whorlBlend = Mth.clamp((openProgress - 0.25F) / 0.75F, 0.0F, 1.0F);
            float whorlFlare = Mth.lerp(whorlBlend, 0.45F, sucking ? 1.18F : 1.02F);
            for (int i = 0; i < WHORL_COUNT; i++) {
                this.outerWhorls[i].xRot = -whorlFlare;
            }

            poseStack.pushPose();
            poseStack.translate(0.5F, 0.50F, 0.5F);
            poseStack.mulPose(Axis.YP.rotationDegrees(spinAngle * 1.45F));
            poseStack.scale(whorlBlend, whorlBlend, whorlBlend);
            poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
            this.whorlSpinner.render(poseStack, consumer, packedLight, packedOverlay, tint);
            poseStack.popPose();
        }

        // 5. Horizontal 8x8 cutout swirl disc spinning directly inside the gaping funnel throat (1:1 texel scale)
        if (openProgress > 0.20F) {
            float discScale = Mth.clamp((openProgress - 0.20F) / 0.80F, 0.0F, 1.0F) * PIXEL_TO_BLOCK;
            poseStack.pushPose();
            poseStack.translate(0.5F, 0.62F, 0.5F);
            poseStack.mulPose(Axis.YP.rotationDegrees(-spinAngle * 2.1F));
            poseStack.scale(discScale, discScale, discScale);

            PoseStack.Pose pose = poseStack.last();
            // CCW vertex winding matching (0, +1, 0) geometric normal for Iris shaderpack lighting
            vertex(pose, consumer, -4.0F, 0.0F, -4.0F, SWIRL_U0, SWIRL_V0, packedLight, packedOverlay, tint);
            vertex(pose, consumer, -4.0F, 0.0F, 4.0F, SWIRL_U0, SWIRL_V1, packedLight, packedOverlay, tint);
            vertex(pose, consumer, 4.0F, 0.0F, 4.0F, SWIRL_U1, SWIRL_V1, packedLight, packedOverlay, tint);
            vertex(pose, consumer, 4.0F, 0.0F, -4.0F, SWIRL_U1, SWIRL_V0, packedLight, packedOverlay, tint);
            poseStack.popPose();
        }
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer consumer,
                               float x, float y, float z, float u, float v,
                               int packedLight, int packedOverlay, int tint) {
        consumer.addVertex(pose, x, y, z)
                .setColor((tint >> 16) & 0xFF, (tint >> 8) & 0xFF, tint & 0xFF, 255)
                .setUv(u, v)
                .setOverlay(packedOverlay)
                .setLight(packedLight)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    @Override
    public AABB getRenderBoundingBox(VortexBloomBlockEntity blockEntity) {
        return new AABB(blockEntity.getBlockPos()).inflate(1.25);
    }
}
