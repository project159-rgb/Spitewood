package com.can.spitewood.client.render;

import com.can.spitewood.SpitewoodMod;
import com.can.spitewood.block.TrapSentinelHelper;
import com.can.spitewood.blockentity.SpitterBloomBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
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
 * Renders the aiming, swelling carnivore flower head for {@link SpitterBloomBlockEntity}.
 * <p>
 * Strict 1:1 vanilla texel density ({@code 1 model unit = 1 pixel}, {@code 16 texels = 1 block}) on the
 * {@code 32x32} UV atlas {@code textures/entity/spitter_head.png}:
 * <ul>
 *   <li>{@code bulb_head}: {@code 8x7x8} at {@code texOffs(0, 0)} -> UV {@code [0..32, 0..15)}</li>
 *   <li>{@code snout_mouth}: {@code 6x6x3} at {@code texOffs(0, 15)} -> UV {@code [0..18, 15..24)}</li>
 *   <li>{@code petal_*} (4 flared collar petals): {@code 6x4x1} at {@code texOffs(18, 15)} -> UV {@code [18..32, 15..20)}</li>
 *   <li>{@code neck_stem}: {@code 4x4x4} at {@code texOffs(0, 24)} -> UV {@code [0..16, 24..32)}</li>
 *   <li>{@code venom_sac}: {@code 4x2x2} at {@code texOffs(18, 21)} -> UV {@code [18..30, 21..25)}</li>
 * </ul>
 */
public class SpitterBloomRenderer implements BlockEntityRenderer<SpitterBloomBlockEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(SpitewoodMod.id("spitter_head"), "main");

    private static final ResourceLocation TEXTURE = SpitewoodMod.id("textures/entity/spitter_head.png");
    private static final float HALF_PI = (float) (Math.PI * 0.5);

    private final ModelPart neckStem;
    private final ModelPart headPivot;
    private final ModelPart petalTop;
    private final ModelPart petalBottom;
    private final ModelPart petalLeft;
    private final ModelPart petalRight;
    private final ModelPart venomSac;

    public SpitterBloomRenderer(BlockEntityRendererProvider.Context context) {
        ModelPart root = context.bakeLayer(LAYER_LOCATION);
        this.neckStem = root.getChild("neck_stem");
        this.headPivot = root.getChild("head_pivot");
        this.petalTop = this.headPivot.getChild("petal_top");
        this.petalBottom = this.headPivot.getChild("petal_bottom");
        this.petalLeft = this.headPivot.getChild("petal_left");
        this.petalRight = this.headPivot.getChild("petal_right");
        this.venomSac = this.headPivot.getChild("venom_sac");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // Model space after Axis.XP.rotationDegrees(180F): -Z points forward at target, -Y points UP.
        // Ribbed green/purple stem collar bridging the spitter_bloom cross stalk into the head (4x4x4).
        root.addOrReplaceChild(
                "neck_stem",
                CubeListBuilder.create()
                        .texOffs(0, 24)
                        .addBox(-2.0F, -2.0F, -2.0F, 4.0F, 4.0F, 4.0F),
                PartPose.ZERO
        );

        // Aiming & inflating bulbous carnivore head assembly (centered at y = -4 model units = +0.25 blocks above neck)
        PartDefinition head = root.addOrReplaceChild(
                "head_pivot",
                CubeListBuilder.create()
                        .texOffs(0, 0)
                        .addBox(-4.0F, -3.5F, -4.0F, 8.0F, 7.0F, 8.0F)
                        .texOffs(0, 15)
                        .addBox(-3.0F, -3.0F, -6.98F, 6.0F, 6.0F, 3.0F),
                PartPose.ZERO
        );

        // Inner glowing acid-lime venom gland visible inside the gaping mouth cavity (4x2x2)
        head.addOrReplaceChild(
                "venom_sac",
                CubeListBuilder.create()
                        .texOffs(18, 21)
                        .addBox(-2.0F, -1.0F, -1.0F, 4.0F, 2.0F, 2.0F),
                PartPose.offset(0.0F, 0.5F, -5.2F)
        );

        // 4 flared spotted carnivore petals framing the snout collar (6x4x1 each, exact 1:1 texel).
        // ModelPart applies X before Z (rotationZYX), so identical +xRot cups all 4 petals symmetrically forward!
        // Offset slightly outward (±3.05) with -0.02F inset deformation to prevent coplanar exterior Z-fighting against snout_mouth walls.
        CubeDeformation petalInset = new CubeDeformation(-0.02F);
        head.addOrReplaceChild(
                "petal_top",
                CubeListBuilder.create()
                        .texOffs(18, 15)
                        .addBox(-3.0F, -4.0F, -0.5F, 6.0F, 4.0F, 1.0F, petalInset),
                PartPose.offsetAndRotation(0.0F, -3.05F, -4.2F, 0.52F, 0.0F, 0.0F)
        );
        head.addOrReplaceChild(
                "petal_bottom",
                CubeListBuilder.create()
                        .texOffs(18, 15)
                        .addBox(-3.0F, -4.0F, -0.5F, 6.0F, 4.0F, 1.0F, petalInset),
                PartPose.offsetAndRotation(0.0F, 3.05F, -4.2F, 0.52F, 0.0F, (float) Math.PI)
        );
        head.addOrReplaceChild(
                "petal_left",
                CubeListBuilder.create()
                        .texOffs(18, 15)
                        .addBox(-3.0F, -4.0F, -0.5F, 6.0F, 4.0F, 1.0F, petalInset),
                PartPose.offsetAndRotation(-3.05F, 0.0F, -4.2F, 0.52F, 0.0F, -HALF_PI)
        );
        head.addOrReplaceChild(
                "petal_right",
                CubeListBuilder.create()
                        .texOffs(18, 15)
                        .addBox(-3.0F, -4.0F, -0.5F, 6.0F, 4.0F, 1.0F, petalInset),
                PartPose.offsetAndRotation(3.05F, 0.0F, -4.2F, 0.52F, 0.0F, HALF_PI)
        );

        return LayerDefinition.create(mesh, 32, 32);
    }

    @Override
    public void render(SpitterBloomBlockEntity blockEntity, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        float headYaw = Mth.rotLerp(partialTick, blockEntity.getPrevHeadYaw(), blockEntity.getHeadYaw());
        float headPitch = Mth.lerp(partialTick, blockEntity.getPrevHeadPitch(), blockEntity.getHeadPitch());
        float inflation = Mth.clamp(
                Mth.lerp(partialTick, blockEntity.getPrevInflation(), blockEntity.getInflation()),
                0.0F, 1.0F
        );

        Level level = blockEntity.getLevel();
        float time = (level != null ? (level.getGameTime() & 0xFFFFL) : 0L) + partialTick;
        float posPhase = (blockEntity.getBlockPos().getX() * 17 + blockEntity.getBlockPos().getZ() * 11) * 0.27F;

        VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        int tint = TrapSentinelHelper.getTintColor(blockEntity.getBlockState());

        // 1. Render grounded neck stem collar rotating smoothly in yaw above the base stalk
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5625F, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-headYaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
        this.neckStem.render(poseStack, consumer, packedLight, packedOverlay, tint);
        poseStack.popPose();

        // 2. Render aiming + swelling bulbous carnivore head aligned to SpitterBloomBlockEntity.getHeadPos() (~0.81..0.85)
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.8125F, 0.5F);

        // Gentle idle head breathing bob + tense quiver right before spitting!
        float bobY = Mth.sin(time * 0.1F + posPhase) * 0.015F * (1.0F - inflation);
        poseStack.translate(0.0F, bobY, 0.0F);

        poseStack.mulPose(Axis.YP.rotationDegrees(-headYaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(headPitch));

        if (inflation > 0.55F) {
            float quiverStrength = (inflation - 0.55F) / 0.45F;
            float quiver = Mth.sin(time * 2.7F + posPhase) * 2.2F * quiverStrength;
            poseStack.mulPose(Axis.ZP.rotationDegrees(quiver));
        }

        // Swelling tell (1.0 exact 1:1 resting scale -> puffs out comically to ~1.34x XZ / 1.24x Y at inflation=1.0)
        float swellXZ = 1.0F + 0.34F * inflation;
        float swellY = 1.0F + 0.24F * inflation;
        poseStack.scale(swellXZ, swellY, swellXZ);

        // Pure SO(3) 180-deg X rotation aligns ModelPart (-Y up, -Z forward) to World (+Y up, +Z forward)
        poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));

        // Cupped forward at rest (+0.52 rad), then fling wide open (-0.18 rad) as pressure builds
        float petalTilt = Mth.lerp(inflation, 0.52F, -0.18F);
        this.petalTop.xRot = petalTilt;
        this.petalBottom.xRot = petalTilt;
        this.petalLeft.xRot = petalTilt;
        this.petalRight.xRot = petalTilt;
        this.venomSac.z = -5.2F - 1.2F * inflation;

        this.headPivot.render(poseStack, consumer, packedLight, packedOverlay, tint);
        poseStack.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(SpitterBloomBlockEntity blockEntity) {
        return new AABB(blockEntity.getBlockPos()).inflate(1.25);
    }
}
