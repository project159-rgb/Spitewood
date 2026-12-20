package com.can.spitewood.client.render;

import com.can.spitewood.entity.FallingTimberEntity;
import com.can.spitewood.registry.ModBlocks;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Renders {@link FallingTimberEntity} as a stacked column of exact 1:1 {@code spitewood_log} blocks
 * tipping smoothly from its base pivot ({@code 0 deg -> 90 deg}) along {@link FallingTimberEntity#getFallYaw()}.
 * <p>
 * Rotation convention matches {@link FallingTimberEntity}: {@code Axis.YP.rotationDegrees(-fallYaw)}
 * aims local {@code +Z} directly along {@code (-sin(fallYaw), 0, cos(fallYaw))}, then
 * {@code Axis.XP.rotationDegrees(90F * fallProgress)} tips the vertical {@code +Y} trunk straight onto {@code +Z}.
 */
public class FallingTimberRenderer extends EntityRenderer<FallingTimberEntity> {

    private final BlockRenderDispatcher blockRenderer;

    public FallingTimberRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.blockRenderer = context.getBlockRenderDispatcher();
        this.shadowRadius = 0.0F;
    }

    @Override
    public boolean shouldRender(FallingTimberEntity entity, Frustum camera, double camX, double camY, double camZ) {
        if (!entity.shouldRender(camX, camY, camZ)) {
            return false;
        }
        if (entity.noCulling) {
            return true;
        }
        // Expand frustum culling box by trunk length + canopy width so nothing clips as it tips
        double reach = Math.max(4.0, entity.getLogCount() + 3.5);
        AABB expanded = entity.getBoundingBoxForCulling().inflate(reach);
        return camera.isVisible(expanded);
    }

    @Override
    public void render(FallingTimberEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        int logCount = Mth.clamp(entity.getLogCount(), 1, 6);
        float fallYaw = entity.getFallYaw();
        float fallProgress = Mth.clamp(entity.getFallProgress(partialTick), 0.0F, 1.0F);
        BlockState logState = ModBlocks.SPITEWOOD_LOG.get().defaultBlockState();
        BlockState leafState = ModBlocks.SPITEWOOD_LEAVES.get().defaultBlockState();
        int[] packedLeaves = entity.getPackedLeafOffsets();

        poseStack.pushPose();

        // Hinge smoothly around the front cut edge so trunk logs and world-aligned canopy leaves tip as one tree
        poseStack.mulPose(Axis.YP.rotationDegrees(-fallYaw));
        poseStack.translate(0.0F, -fallProgress, 0.5F);
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F * fallProgress));
        poseStack.translate(0.0F, 0.0F, -0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(fallYaw));

        for (int i = 0; i < logCount; i++) {
            poseStack.pushPose();
            poseStack.translate(-0.5F, (float) i, -0.5F);
            this.blockRenderer.renderSingleBlock(
                    logState,
                    poseStack,
                    bufferSource,
                    packedLight,
                    OverlayTexture.NO_OVERLAY
            );
            poseStack.popPose();
        }

        for (int packed : packedLeaves) {
            int dx = FallingTimberEntity.unpackLeafX(packed);
            int dy = FallingTimberEntity.unpackLeafY(packed);
            int dz = FallingTimberEntity.unpackLeafZ(packed);
            poseStack.pushPose();
            poseStack.translate(dx - 0.5F, (float) dy, dz - 0.5F);
            this.blockRenderer.renderSingleBlock(
                    leafState,
                    poseStack,
                    bufferSource,
                    packedLight,
                    OverlayTexture.NO_OVERLAY
            );
            poseStack.popPose();
        }

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(FallingTimberEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
