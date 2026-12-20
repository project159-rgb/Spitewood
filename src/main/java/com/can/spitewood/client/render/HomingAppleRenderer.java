package com.can.spitewood.client.render;

import com.can.spitewood.SpitewoodMod;
import com.can.spitewood.entity.HomingAppleEntity;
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
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Renders {@link HomingAppleEntity} as a tumbling, swelling, white-red flashing explosive Spite Apple.
 * <p>
 * Strict 1:1 vanilla texel density ({@code 1 model unit = 1 pixel = 1/16 block}) on {@code 32x16}
 * {@code textures/entity/homing_apple.png}:
 * <ul>
 *   <li>{@code apple_body}: {@code 6x6x6} at {@code texOffs(0, 0)} -> UV {@code [0..24, 0..12)}</li>
 *   <li>{@code fuse_stem}: {@code 2x3x2} at {@code texOffs(24, 0)} -> UV {@code [24..32, 0..5)}</li>
 *   <li>{@code apple_leaf}: {@code 3x2x1} at {@code texOffs(24, 6)} -> UV {@code [24..32, 6..9)}</li>
 * </ul>
 * Uses {@link RenderType#entityCutoutNoCull(ResourceLocation)} for full Sodium + Iris compatibility.
 */
public class HomingAppleRenderer extends EntityRenderer<HomingAppleEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(SpitewoodMod.id("homing_apple"), "main");

    private static final ResourceLocation TEXTURE = SpitewoodMod.id("textures/entity/homing_apple.png");
    private static final float BASE_RADIUS = 3.0F / 16.0F;

    private final ModelPart root;

    public HomingAppleRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.root = context.bakeLayer(LAYER_LOCATION);
        this.shadowRadius = 0.22F;
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // Model space after Axis.XP.rotationDegrees(180F): -Z points forward (angry face), -Y points UP (fuse stem).
        // Glossy crimson 6x6x6 chasing apple cube with menacing slit eyes on the -Z face.
        root.addOrReplaceChild(
                "apple_body",
                CubeListBuilder.create()
                        .texOffs(0, 0)
                        .addBox(-3.0F, -3.0F, -3.0F, 6.0F, 6.0F, 6.0F),
                PartPose.ZERO
        );

        // Burning woody fuse stem jutting from top dimple (2x3x2).
        root.addOrReplaceChild(
                "fuse_stem",
                CubeListBuilder.create()
                        .texOffs(24, 0)
                        .addBox(-1.0F, -6.0F, -1.0F, 2.0F, 3.0F, 2.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -0.14F)
        );

        // Tiny tilted Spitewood leaf beside the burning fuse (3x2x1).
        root.addOrReplaceChild(
                "apple_leaf",
                CubeListBuilder.create()
                        .texOffs(24, 6)
                        .addBox(0.5F, -5.0F, -0.5F, 3.0F, 2.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.16F, 0.22F, -0.24F)
        );

        return LayerDefinition.create(mesh, 32, 16);
    }

    @Override
    public void render(HomingAppleEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        float progress = Mth.clamp(entity.getFuseProgress(partialTick), 0.0F, 1.0F);
        float rollAngle = entity.getRollAngle(partialTick);
        boolean flashing = entity.isFlashing(partialTick);
        float yaw = Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());

        // Swells progressively 1.0 -> 1.25 as fuse burns down, with urgent heartbeat pulse when flashing
        float swell = 1.0F + progress * 0.25F;
        float scaleXZ = swell * (flashing ? (1.0F + 0.06F * progress) : 1.0F);
        float scaleY = swell * (flashing ? (1.0F - 0.04F * progress) : 1.0F);

        poseStack.pushPose();

        // Keep bottom of the swelling apple grounded inside the 0.45x0.45 hitbox
        poseStack.translate(0.0F, BASE_RADIUS * scaleY, 0.0F);

        // Vanilla entity yaw convention: Axis.YP(-yaw) aligns +Z directly toward chase target
        poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));

        // Tumble forward along +Z as the apple rolls and hops
        poseStack.mulPose(Axis.XP.rotationDegrees(rollAngle));

        poseStack.scale(scaleXZ, scaleY, scaleXZ);

        // Pure SO(3) 180-deg X rotation aligns ModelPart (-Y up, -Z front) to World (+Y up, +Z forward)
        poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));

        // Escalating Creeper-style white flash transitioning into urgent white-red detonation strobe
        int overlay;
        if (flashing) {
            float flash = Mth.clamp(0.65F + 0.35F * progress, 0.0F, 1.0F);
            boolean redStrobe = progress >= 0.72F && ((entity.tickCount & 2) != 0);
            overlay = OverlayTexture.pack(OverlayTexture.u(flash), redStrobe ? 3 : 10);
        } else {
            overlay = OverlayTexture.NO_OVERLAY;
        }

        VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        this.root.render(poseStack, consumer, packedLight, overlay);

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(HomingAppleEntity entity) {
        return TEXTURE;
    }
}
