package com.can.spitewood.client.render;

import com.can.spitewood.SpitewoodMod;
import com.can.spitewood.blockentity.AmbushTreeBlockEntity;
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
 * Renders the telescoping wooden blunderbuss/crossbow barrel emerging from {@link AmbushTreeBlockEntity}.
 * <p>
 * Strict 1:1 vanilla texel density ({@code 1 model unit = 1 pixel}, {@code 16 texels = 1 block}) on the
 * {@code 32x16} UV sheet {@code textures/entity/ambush_barrel.png}:
 * <ul>
 *   <li>{@code barrel_shaft}: {@code 10x4x4} at {@code texOffs(0, 0)} -> UV {@code [0..28, 0..8)}</li>
 *   <li>{@code muzzle_flare}: {@code 6x6x2} at {@code texOffs(0, 8)} -> UV {@code [0..16, 8..16)}</li>
 *   <li>{@code limb_left} / {@code limb_right}: {@code 6x2x2} at {@code texOffs(16, 8)} -> UV {@code [16..32, 8..12)}</li>
 *   <li>{@code trigger_sight}: {@code 4x2x2} at {@code texOffs(16, 12)} -> UV {@code [16..28, 12..16)}</li>
 * </ul>
 */
public class AmbushTreeRenderer implements BlockEntityRenderer<AmbushTreeBlockEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(SpitewoodMod.id("ambush_barrel"), "main");

    private static final ResourceLocation TEXTURE = SpitewoodMod.id("textures/entity/ambush_barrel.png");
    private static final float HALF_PI = (float) (Math.PI * 0.5);

    private final ModelPart root;
    private final ModelPart triggerSight;

    public AmbushTreeRenderer(BlockEntityRendererProvider.Context context) {
        this.root = context.bakeLayer(LAYER_LOCATION);
        this.triggerSight = this.root.getChild("trigger_sight");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // Model space after Axis.XP.rotationDegrees(180F): -Z points forward at target, -Y points UP.
        // Main wooden barrel (10x4x4), rotated +90 deg Y so +X (muzzle face) points straight along -Z.
        root.addOrReplaceChild(
                "barrel_shaft",
                CubeListBuilder.create()
                        .texOffs(0, 0)
                        .addBox(-5.0F, -2.0F, -2.0F, 10.0F, 4.0F, 4.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -5.0F, 0.0F, HALF_PI, 0.0F)
        );

        // Flared blunderbuss iron muzzle collar (6x6x2), north face (-Z) displays the 4x4 dark bore.
        root.addOrReplaceChild(
                "muzzle_flare",
                CubeListBuilder.create()
                        .texOffs(0, 8)
                        .addBox(-3.0F, -3.0F, -12.0F, 6.0F, 6.0F, 2.0F),
                PartPose.ZERO
        );

        // Swept crossbow prod limbs flanking the barrel tip (6x2x2 each, exact 1:1 texels).
        root.addOrReplaceChild(
                "limb_left",
                CubeListBuilder.create()
                        .texOffs(16, 8)
                        .addBox(-6.0F, -1.0F, -1.0F, 6.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(-2.0F, 0.0F, -9.0F, 0.0F, 0.32F, 0.0F)
        );
        root.addOrReplaceChild(
                "limb_right",
                CubeListBuilder.create()
                        .texOffs(16, 8)
                        .addBox(0.0F, -1.0F, -1.0F, 6.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(2.0F, 0.0F, -9.0F, 0.0F, -0.32F, 0.0F)
        );

        // Cocked crimson/iron top trigger sight (4x2x2), rotated +90 deg Y to run along the barrel spine.
        root.addOrReplaceChild(
                "trigger_sight",
                CubeListBuilder.create()
                        .texOffs(16, 12)
                        .addBox(-2.0F, -1.0F, -1.0F, 4.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(0.0F, -3.0F, -5.0F, 0.0F, HALF_PI, 0.0F)
        );

        return LayerDefinition.create(mesh, 32, 16);
    }

    @Override
    public void render(AmbushTreeBlockEntity blockEntity, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        float extension = Mth.clamp(
                Mth.lerp(partialTick, blockEntity.getPrevBarrelExtension(), blockEntity.getBarrelExtension()),
                0.0F, 1.0F
        );

        if (!blockEntity.isArmedVisual() && extension <= 0.01F) {
            return;
        }

        float yaw = Mth.rotLerp(partialTick, blockEntity.getPrevAimYaw(), blockEntity.getAimYaw());
        float pitch = Mth.lerp(partialTick, blockEntity.getPrevAimPitch(), blockEntity.getAimPitch());
        boolean alarm = blockEntity.isAlarmActive();

        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);

        // Vanilla entity yaw/pitch convention: Axis.YP(-yaw) then Axis.XP(pitch) aims +Z straight at target.
        poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));

        // Subtle frantic vibration during Bait Berry global alarm salvo
        if (alarm && extension > 0.25F) {
            Level level = blockEntity.getLevel();
            float time = (level != null ? (level.getGameTime() & 0xFFFFL) : 0L) + partialTick;
            float jitterYaw = Mth.sin(time * 2.4F + blockEntity.getBlockPos().getX()) * 1.1F;
            float jitterPitch = Mth.cos(time * 2.9F + blockEntity.getBlockPos().getZ()) * 0.9F;
            poseStack.mulPose(Axis.YP.rotationDegrees(jitterYaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(jitterPitch));
        }

        // Telescope cleanly from hidden inside trunk (ext=0 -> muzzle at +0.40) to emerged (ext=1 -> muzzle at +0.95)
        float slideZ = Mth.lerp(extension, -0.35F, 0.20F);
        poseStack.translate(0.0F, 0.0F, slideZ);

        // Pure SO(3) 180-deg X rotation aligns ModelPart (-Y up, -Z forward) to World (+Y up, +Z forward)
        poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));

        // Raise trigger sight slightly higher when alarm salvo is active
        this.triggerSight.y = alarm ? -3.6F : -3.0F;

        VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        this.root.render(poseStack, consumer, packedLight, packedOverlay);

        poseStack.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(AmbushTreeBlockEntity blockEntity) {
        return new AABB(blockEntity.getBlockPos()).inflate(1.25);
    }
}
