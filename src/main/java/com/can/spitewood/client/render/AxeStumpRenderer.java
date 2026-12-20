package com.can.spitewood.client.render;

import com.can.spitewood.SpitewoodMod;
import com.can.spitewood.block.TrapSentinelHelper;
import com.can.spitewood.blockentity.AxeStumpBlockEntity;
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
import net.minecraft.world.phys.AABB;

/**
 * Renders the concealed wooden branch arm and classic vanilla-style iron axe sweeping a crisp
 * 360-degree arc from the horizontal slit ({@code y = 0.55}) of {@link AxeStumpBlockEntity}.
 * <p>
 * Strict 1:1 vanilla texel density ({@code 1 model unit = 1 pixel = 1/16 block}) on {@code 32x32}
 * {@code textures/entity/axe_stump_arm.png}:
 * <ul>
 *   <li>{@code branch_arm}: {@code 12x3x3} at {@code texOffs(0, 0)} -> UV {@code [0..30, 0..6)}</li>
 *   <li>{@code branch_wrist}: {@code 4x4x4} at {@code texOffs(0, 6)} -> UV {@code [0..16, 6..14)}</li>
 *   <li>{@code axe_socket}: {@code 3x3x3} at {@code texOffs(16, 6)} -> UV {@code [16..28, 6..12)}</li>
 *   <li>{@code axe_handle}: {@code 12x2x2} at {@code texOffs(0, 14)} -> UV {@code [0..28, 14..18)}</li>
 *   <li>{@code axe_head}: {@code 6x6x1} at {@code texOffs(0, 18)} -> UV {@code [0..14, 18..25)}</li>
 *   <li>{@code axe_beard}: {@code 4x2x1} at {@code texOffs(16, 18)} -> UV {@code [16..26, 18..21)}</li>
 * </ul>
 * Uses {@link RenderType#entityCutoutNoCull(ResourceLocation)} for full Sodium + Iris compatibility.
 */
public class AxeStumpRenderer implements BlockEntityRenderer<AxeStumpBlockEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(SpitewoodMod.id("axe_stump_arm"), "main");

    private static final ResourceLocation TEXTURE = SpitewoodMod.id("textures/entity/axe_stump_arm.png");
    private static final float HALF_PI = (float) (Math.PI * 0.5);
    private static final float PI = (float) Math.PI;

    private final ModelPart armPivot;
    private final ModelPart axePivot;

    public AxeStumpRenderer(BlockEntityRendererProvider.Context context) {
        ModelPart root = context.bakeLayer(LAYER_LOCATION);
        this.armPivot = root.getChild("arm_pivot");
        this.axePivot = root.getChild("axe_pivot");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // Model space after Axis.XP.rotationDegrees(180F):
        //   -Z = outward radial reach away from stump center (World +Z)
        //   -Y = UP (World +Y)
        //   -X = leading cutting direction of Axis.YP(-swingAngle) sweep (World -X)
        PartDefinition armPivot = root.addOrReplaceChild("arm_pivot", CubeListBuilder.create(), PartPose.ZERO);

        // Gnarled Spitewood wooden branch arm (12x3x3), rotated +90 deg Y to extend along z = 0 .. -12
        armPivot.addOrReplaceChild(
                "branch_arm",
                CubeListBuilder.create()
                        .texOffs(0, 0)
                        .addBox(-6.0F, -1.5F, -1.5F, 12.0F, 3.0F, 3.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -6.0F, 0.0F, HALF_PI, 0.0F)
        );

        // Knotted wooden fist/wrist gripping the axe handle at z = -12 (4x4x4)
        armPivot.addOrReplaceChild(
                "branch_wrist",
                CubeListBuilder.create()
                        .texOffs(0, 6)
                        .addBox(-2.0F, -2.0F, -2.0F, 4.0F, 4.0F, 4.0F),
                PartPose.offset(0.0F, 0.0F, -12.0F)
        );

        // Classic vanilla-style iron axe assembly anchored at the wrist pivot (0, 0, 0 in axe_pivot local space)
        PartDefinition axePivot = root.addOrReplaceChild("axe_pivot", CubeListBuilder.create(), PartPose.ZERO);

        // Oak axe handle (12x2x2), rotated +90 deg Y to extend outward from z = +1 (pommel) to z = -11 (head)
        axePivot.addOrReplaceChild(
                "axe_handle",
                CubeListBuilder.create()
                        .texOffs(0, 14)
                        .addBox(-6.0F, -1.0F, -1.0F, 12.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -5.0F, 0.0F, HALF_PI, 0.0F)
        );

        // Forged dark-iron head socket clamping the handle tip at z = -9 (3x3x3)
        axePivot.addOrReplaceChild(
                "axe_socket",
                CubeListBuilder.create()
                        .texOffs(16, 6)
                        .addBox(-1.5F, -1.5F, -1.5F, 3.0F, 3.0F, 3.0F),
                PartPose.offset(0.0F, 0.0F, -9.0F)
        );

        // Beveled 6x6x1 steel iron axe head lying flat horizontally in the sweeping XZ plane:
        // yRot=PI then xRot=+HALF_PI maps box (+X razor edge) -> ModelPart (-X leading sweep edge!),
        // box (Y blade height) -> ModelPart (Z along handle), box (1px Z thickness) -> ModelPart (Y vertical).
        axePivot.addOrReplaceChild(
                "axe_head",
                CubeListBuilder.create()
                        .texOffs(0, 18)
                        .addBox(0.0F, -3.0F, -0.5F, 6.0F, 6.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -9.0F, HALF_PI, PI, 0.0F)
        );

        // Curved lower steel axe beard sweeping slightly back toward the handle (4x2x1)
        axePivot.addOrReplaceChild(
                "axe_beard",
                CubeListBuilder.create()
                        .texOffs(16, 18)
                        .addBox(0.0F, -5.0F, -0.5F, 4.0F, 2.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -9.0F, HALF_PI, PI, 0.0F)
        );

        return LayerDefinition.create(mesh, 32, 32);
    }

    @Override
    public void render(AxeStumpBlockEntity blockEntity, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        float extension = Mth.clamp(blockEntity.getArmExtension(partialTick), 0.0F, 1.0F);
        if (!blockEntity.isArmVisible() && extension <= 0.01F) {
            return;
        }

        float swingAngle = blockEntity.getSwingAngle(partialTick);
        VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        int tint = TrapSentinelHelper.getTintColor(blockEntity.getBlockState());

        poseStack.pushPose();

        // Deploy right out of the horizontal slit halfway up axe_stump_side (y = 0.55)
        poseStack.translate(0.5F, 0.55F, 0.5F);

        // Sweep full 360-degree horizontal arc around stump center
        poseStack.mulPose(Axis.YP.rotationDegrees(-swingAngle));

        // Subtle menacing blade cant while fully extended & sweeping
        float sweepCant = -5.5F * extension;
        poseStack.mulPose(Axis.ZP.rotationDegrees(sweepCant));

        // Stage 1: Telescoping wooden branch arm emerges cleanly from center without rear poke-through
        poseStack.pushPose();
        float armScaleZ = Mth.clamp(extension, 0.02F, 1.0F);
        float armScaleXY = Mth.lerp(Mth.clamp(extension * 2.0F, 0.0F, 1.0F), 0.4F, 1.0F);
        poseStack.scale(armScaleXY, armScaleXY, armScaleZ);
        poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
        this.armPivot.render(poseStack, consumer, packedLight, packedOverlay, tint);
        poseStack.popPose();

        // Stage 2: Classic 1:1 vanilla iron axe unsheathes from the wrist and locks at exact 1:1 scale during full sweep
        if (extension > 0.12F) {
            float axeUnfold = Mth.clamp((extension - 0.12F) / 0.68F, 0.0F, 1.0F);
            float wristWorldZ = 0.75F * extension;

            poseStack.pushPose();
            poseStack.translate(0.0F, 0.0F, wristWorldZ);
            // Unfold slightly from tucked wrist angle into dead-straight horizontal cutting alignment
            float wristCockYaw = Mth.lerp(axeUnfold, 48.0F, 0.0F);
            poseStack.mulPose(Axis.YP.rotationDegrees(wristCockYaw));
            poseStack.scale(axeUnfold, axeUnfold, axeUnfold);
            poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
            this.axePivot.render(poseStack, consumer, packedLight, packedOverlay, tint);
            poseStack.popPose();
        }

        poseStack.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(AxeStumpBlockEntity blockEntity) {
        return new AABB(blockEntity.getBlockPos()).inflate(1.75);
    }
}
