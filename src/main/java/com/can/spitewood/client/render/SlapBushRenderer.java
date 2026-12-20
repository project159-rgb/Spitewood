package com.can.spitewood.client.render;

import com.can.spitewood.SpitewoodMod;
import com.can.spitewood.block.TrapSentinelHelper;
import com.can.spitewood.blockentity.SlapBushBlockEntity;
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
 * Renders the animated thorny club-branch for {@link SlapBushBlockEntity}.
 * <p>
 * Strict 1:1 vanilla texel density ({@code 1 model unit = 1 pixel}, {@code 16 texels = 1 block}) on the
 * {@code 32x16} UV sheet {@code textures/entity/slap_branch.png}:
 * <ul>
 *   <li>{@code branch_arm}: {@code 12x3x3} at {@code texOffs(0, 0)} -> UV {@code [0..30, 0..6)}</li>
 *   <li>{@code club_knot}: {@code 5x5x5} at {@code texOffs(0, 6)} -> UV {@code [0..20, 6..16)}</li>
 *   <li>{@code thorn_1..3}: {@code 3x2x2} at {@code texOffs(20, 6)} -> UV {@code [20..30, 6..10)}</li>
 *   <li>{@code leaf_cuff}: {@code 4x3x2} at {@code texOffs(20, 10)} -> UV {@code [20..32, 10..15)}</li>
 * </ul>
 */
public class SlapBushRenderer implements BlockEntityRenderer<SlapBushBlockEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(SpitewoodMod.id("slap_branch"), "main");

    private static final ResourceLocation TEXTURE = SpitewoodMod.id("textures/entity/slap_branch.png");
    private static final float HALF_PI = (float) (Math.PI * 0.5);

    private final ModelPart root;

    public SlapBushRenderer(BlockEntityRendererProvider.Context context) {
        this.root = context.bakeLayer(LAYER_LOCATION);
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // Model space after Axis.XP.rotationDegrees(180F): -Z points along the branch reach, -Y points UP.
        // Foliage collar anchoring pivot neatly inside the slap_bush base shrub (4x3x2).
        root.addOrReplaceChild(
                "leaf_cuff",
                CubeListBuilder.create()
                        .texOffs(20, 10)
                        .addBox(-2.0F, -1.5F, -2.0F, 4.0F, 3.0F, 2.0F),
                PartPose.ZERO
        );

        // Main gnarled whip-branch arm (12x3x3), rotated +90 deg Y so length extends cleanly from z=-2 to z=-14 without overlapping leaf_cuff.
        root.addOrReplaceChild(
                "branch_arm",
                CubeListBuilder.create()
                        .texOffs(0, 0)
                        .addBox(-6.0F, -1.5F, -1.5F, 12.0F, 3.0F, 3.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -8.0F, 0.0F, HALF_PI, 0.0F)
        );

        // Heavy knobby wooden striking club-knot at the tip (5x5x5, z=-11.5 .. -16.5).
        root.addOrReplaceChild(
                "club_knot",
                CubeListBuilder.create()
                        .texOffs(0, 6)
                        .addBox(-2.5F, -2.5F, -16.5F, 5.0F, 5.0F, 5.0F),
                PartPose.ZERO
        );

        // 3 sharp ivory-tipped thorns jutting off the arm and striking club (3x2x2 each, 1:1 texel).
        root.addOrReplaceChild(
                "thorn_1",
                CubeListBuilder.create()
                        .texOffs(20, 6)
                        .addBox(0.0F, -1.0F, -1.0F, 3.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(1.0F, -0.5F, -7.5F, 0.0F, 0.35F, -0.2F)
        );
        root.addOrReplaceChild(
                "thorn_2",
                CubeListBuilder.create()
                        .texOffs(20, 6)
                        .addBox(0.0F, -1.0F, -1.0F, 3.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(-1.0F, -0.5F, -10.5F, 0.0F, (float) Math.PI - 0.35F, 0.2F)
        );
        root.addOrReplaceChild(
                "thorn_3",
                CubeListBuilder.create()
                        .texOffs(20, 6)
                        .addBox(0.0F, -1.0F, -1.0F, 3.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(1.5F, -1.0F, -14.5F, 0.0F, 0.25F, -0.35F)
        );

        return LayerDefinition.create(mesh, 32, 16);
    }

    @Override
    public void render(SlapBushBlockEntity blockEntity, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        float whipAngle = Mth.lerp(partialTick, blockEntity.getPrevWhipAngle(), blockEntity.getWhipAngle());
        float facingYaw = blockEntity.getFacingYaw();
        boolean active = blockEntity.isWindingOrSlapping() || Math.abs(whipAngle) > 0.5F;

        Level level = blockEntity.getLevel();
        float time = (level != null ? (level.getGameTime() & 0xFFFFL) : 0L) + partialTick;
        float posPhase = (blockEntity.getBlockPos().getX() * 13 + blockEntity.getBlockPos().getZ() * 7) * 0.31F;

        poseStack.pushPose();
        // Pivot tucked cleanly inside the slap_bush shrub body (y = 5.5/16)
        poseStack.translate(0.5F, 0.34375F, 0.5F);

        // Aim +Z horizontally toward victim (vanilla MC yaw convention: Axis.YP(-yaw))
        poseStack.mulPose(Axis.YP.rotationDegrees(-facingYaw));

        // Horizontal whip-sweep: whipAngle goes 0 (idle) -> -55 (windup) -> +95 (slap across victim) -> 0
        float idleSway = active ? 0.0F : Mth.sin(time * 0.08F + posPhase) * 3.5F;
        poseStack.mulPose(Axis.YP.rotationDegrees(-whipAngle + idleSway));

        // Vertical poise: coiled slightly upward at idle (-34 deg), drops flat horizontally when slapping!
        float activeBlend = Mth.clamp(Math.abs(whipAngle) / 25.0F, 0.0F, 1.0F);
        float pitchDeg = Mth.lerp(activeBlend, -34.0F, -6.0F);
        if (whipAngle < 0.0F) {
            // Pull slightly higher during windup tell
            pitchDeg -= Mth.clamp(-whipAngle / 55.0F, 0.0F, 1.0F) * 14.0F;
        }
        poseStack.mulPose(Axis.XP.rotationDegrees(pitchDeg));

        // Slight playful roll torque during the slap impact
        float rollDeg = Mth.clamp(whipAngle * 0.18F, -12.0F, 18.0F);
        poseStack.mulPose(Axis.ZP.rotationDegrees(rollDeg));

        // Align ModelPart (-Y up, -Z forward) cleanly to World (+Y up, +Z forward)
        poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));

        VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        int tint = TrapSentinelHelper.getTintColor(blockEntity.getBlockState());
        this.root.render(poseStack, consumer, packedLight, packedOverlay, tint);

        poseStack.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(SlapBushBlockEntity blockEntity) {
        return new AABB(blockEntity.getBlockPos()).inflate(1.5);
    }
}
