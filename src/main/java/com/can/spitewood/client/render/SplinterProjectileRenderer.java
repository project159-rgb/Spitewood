package com.can.spitewood.client.render;

import com.can.spitewood.SpitewoodMod;
import com.can.spitewood.entity.SplinterProjectile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Renders {@link SplinterProjectile} as a crisp vanilla-style crossed wooden splinter dart.
 * <p>
 * Strict 1:1 vanilla texel density ({@code 1 model unit = 1 pixel = 1/16 block}):
 * <ul>
 *   <li>Two crossed longitudinal planes ({@code 16x7} model units) -> UV {@code (0..16, 0..7) / 16}</li>
 *   <li>Rear fletching cross-section quad ({@code 5x5} model units) -> UV {@code (0..5, 9..14) / 16}</li>
 * </ul>
 * Uses {@link RenderType#entityCutoutNoCull(ResourceLocation)} for full Sodium + Iris compatibility.
 */
public class SplinterProjectileRenderer extends EntityRenderer<SplinterProjectile> {

    private static final ResourceLocation TEXTURE = SpitewoodMod.id("textures/entity/splinter_projectile.png");
    private static final float PIXEL_TO_BLOCK = 1.0F / 16.0F;

    private static final float SIDE_V0 = 0.0F;
    private static final float SIDE_V1 = 7.0F / 16.0F;

    private static final float TAIL_U0 = 0.0F;
    private static final float TAIL_U1 = 5.0F / 16.0F;
    private static final float TAIL_V0 = 9.0F / 16.0F;
    private static final float TAIL_V1 = 14.0F / 16.0F;

    public SplinterProjectileRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(SplinterProjectile entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        poseStack.pushPose();

        // Center vertically inside the 0.3x0.3 entity hitbox
        poseStack.translate(0.0F, 0.15F, 0.0F);

        // Match Projectile.shoot / updateRotation convention: +X tip points straight along flight vector
        float yRot = Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
        float xRot = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
        poseStack.mulPose(Axis.YP.rotationDegrees(yRot - 90.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(xRot));

        // Roll 45 degrees so the crossed fins form an X-profile
        poseStack.mulPose(Axis.XP.rotationDegrees(45.0F));

        // Exact 1:1 vanilla texel scale (1 model unit = 1 pixel = 1/16 block)
        poseStack.scale(PIXEL_TO_BLOCK, PIXEL_TO_BLOCK, PIXEL_TO_BLOCK);

        VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        PoseStack.Pose pose = poseStack.last();

        // Perpendicular rear tail cross-section (5x5 model units at x = -6)
        vertex(pose, consumer, -6.0F, -2.5F, -2.5F, TAIL_U0, TAIL_V0, -1.0F, 0.0F, 0.0F, packedLight);
        vertex(pose, consumer, -6.0F, -2.5F, 2.5F, TAIL_U1, TAIL_V0, -1.0F, 0.0F, 0.0F, packedLight);
        vertex(pose, consumer, -6.0F, 2.5F, 2.5F, TAIL_U1, TAIL_V1, -1.0F, 0.0F, 0.0F, packedLight);
        vertex(pose, consumer, -6.0F, 2.5F, -2.5F, TAIL_U0, TAIL_V1, -1.0F, 0.0F, 0.0F, packedLight);

        // Two orthogonal longitudinal dart planes (16x7 model units -> tip at x = +8, tail at x = -8)
        // CCW vertex winding matching (0, 0, +1) geometric normal for Iris shaderpack lighting
        for (int i = 0; i < 2; i++) {
            PoseStack.Pose planePose = poseStack.last();
            vertex(planePose, consumer, -8.0F, 3.5F, 0.0F, 0.0F, SIDE_V0, 0.0F, 0.0F, 1.0F, packedLight);
            vertex(planePose, consumer, -8.0F, -3.5F, 0.0F, 0.0F, SIDE_V1, 0.0F, 0.0F, 1.0F, packedLight);
            vertex(planePose, consumer, 8.0F, -3.5F, 0.0F, 1.0F, SIDE_V1, 0.0F, 0.0F, 1.0F, packedLight);
            vertex(planePose, consumer, 8.0F, 3.5F, 0.0F, 1.0F, SIDE_V0, 0.0F, 0.0F, 1.0F, packedLight);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
        }

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer consumer,
                               float x, float y, float z, float u, float v,
                               float nx, float ny, float nz, int packedLight) {
        consumer.addVertex(pose, x, y, z)
                .setColor(255, 255, 255, 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(packedLight)
                .setNormal(pose, nx, ny, nz);
    }

    @Override
    public ResourceLocation getTextureLocation(SplinterProjectile entity) {
        return TEXTURE;
    }
}
