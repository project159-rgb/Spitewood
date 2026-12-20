package com.can.spitewood.client.render;

import com.can.spitewood.SpitewoodMod;
import com.can.spitewood.entity.SporeProjectile;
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
 * Renders {@link SporeProjectile} as a tumbling 3D toxic spore core wrapped in crossed acid-lime corona tendrils.
 * <p>
 * Strict 1:1 vanilla texel density ({@code 1 model unit = 1 pixel = 1/16 block}) on {@code 16x16}
 * {@code textures/entity/spore_projectile.png}:
 * <ul>
 *   <li>{@code spore_core}: {@code 4x4x4} cube at {@code texOffs(0, 0)} -> UV {@code [0..16, 0..8)}</li>
 *   <li>Two orthogonal {@code 8x8} corona tendril planes -> UV {@code [0..8, 8..16)} and {@code [8..16, 8..16)}</li>
 * </ul>
 * Uses {@link RenderType#entityCutoutNoCull(ResourceLocation)} for full Sodium + Iris compatibility.
 */
public class SporeProjectileRenderer extends EntityRenderer<SporeProjectile> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(SpitewoodMod.id("spore_projectile"), "main");

    private static final ResourceLocation TEXTURE = SpitewoodMod.id("textures/entity/spore_projectile.png");
    private static final float PIXEL_TO_BLOCK = 1.0F / 16.0F;

    private final ModelPart core;

    public SporeProjectileRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.core = context.bakeLayer(LAYER_LOCATION);
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // Exact 4x4x4 3D spore orb mapped 1:1 to [0..16, 0..8) of the 16x16 texture
        root.addOrReplaceChild(
                "spore_core",
                CubeListBuilder.create()
                        .texOffs(0, 0)
                        .addBox(-2.0F, -2.0F, -2.0F, 4.0F, 4.0F, 4.0F),
                PartPose.ZERO
        );

        return LayerDefinition.create(mesh, 16, 16);
    }

    @Override
    public void render(SporeProjectile entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        float age = entity.tickCount + partialTick;
        float spinY = age * 14.0F;
        float spinX = age * 11.0F;
        float pulse = 1.0F + 0.05F * Mth.sin(age * 0.45F);

        VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));

        poseStack.pushPose();
        // Center vertically inside the 0.35x0.35 entity hitbox
        poseStack.translate(0.0F, 0.175F, 0.0F);
        poseStack.scale(pulse, pulse, pulse);

        // 1. Tumbling 3D 4x4x4 spore core
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(spinY));
        poseStack.mulPose(Axis.XP.rotationDegrees(spinX));
        poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
        this.core.render(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY);
        poseStack.popPose();

        // 2. Crossed 8x8 toxic spore tendril corona planes (exact 1:1 texel = 8/16 block)
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-spinY * 0.65F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(spinX * 0.5F));
        poseStack.scale(PIXEL_TO_BLOCK, PIXEL_TO_BLOCK, PIXEL_TO_BLOCK);

        // Plane A (XY plane, UV [0..8, 8..16) / 16) — CCW winding matching (0, 0, +1) normal for Iris
        PoseStack.Pose poseA = poseStack.last();
        vertex(poseA, consumer, -4.0F, 4.0F, 0.0F, 0.0F, 0.5F, 0.0F, 0.0F, 1.0F, packedLight);
        vertex(poseA, consumer, -4.0F, -4.0F, 0.0F, 0.0F, 1.0F, 0.0F, 0.0F, 1.0F, packedLight);
        vertex(poseA, consumer, 4.0F, -4.0F, 0.0F, 0.5F, 1.0F, 0.0F, 0.0F, 1.0F, packedLight);
        vertex(poseA, consumer, 4.0F, 4.0F, 0.0F, 0.5F, 0.5F, 0.0F, 0.0F, 1.0F, packedLight);

        // Plane B (ZY plane, UV [8..16, 8..16) / 16) — CCW winding matching (0, 0, +1) normal for Iris
        poseStack.mulPose(Axis.YP.rotationDegrees(90.0F));
        PoseStack.Pose poseB = poseStack.last();
        vertex(poseB, consumer, -4.0F, 4.0F, 0.0F, 0.5F, 0.5F, 0.0F, 0.0F, 1.0F, packedLight);
        vertex(poseB, consumer, -4.0F, -4.0F, 0.0F, 0.5F, 1.0F, 0.0F, 0.0F, 1.0F, packedLight);
        vertex(poseB, consumer, 4.0F, -4.0F, 0.0F, 1.0F, 1.0F, 0.0F, 0.0F, 1.0F, packedLight);
        vertex(poseB, consumer, 4.0F, 4.0F, 0.0F, 1.0F, 0.5F, 0.0F, 0.0F, 1.0F, packedLight);

        poseStack.popPose();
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
    public ResourceLocation getTextureLocation(SporeProjectile entity) {
        return TEXTURE;
    }
}
