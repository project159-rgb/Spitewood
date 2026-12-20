package com.can.spitewood.client.render;

import com.can.spitewood.SpitewoodMod;
import com.can.spitewood.entity.CinderBeetleEntity;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Renders {@link CinderBeetleEntity} as a chunky, stylized, non-phobic wooden-acorn armored beetle.
 * <p>
 * Strict 1:1 vanilla texel density ({@code 1 model unit = 1 pixel = 1/16 block}) on {@code 64x32}
 * {@code textures/entity/cinder_beetle.png} with ZERO overlapping UVs:
 * <ul>
 *   <li>{@code shell} ({@code 10x6x12}) at {@code texOffs(0, 0)} -> UV {@code [0..44, 0..18)}</li>
 *   <li>{@code head} ({@code 6x4x4}) at {@code texOffs(0, 18)} -> UV {@code [0..20, 18..26)}</li>
 *   <li>{@code horn} ({@code 2x3x2}) at {@code texOffs(20, 18)} -> UV {@code [20..28, 18..23)}</li>
 *   <li>{@code shell_crest} ({@code 8x1x8}) at {@code texOffs(28, 18)} -> UV {@code [28..60, 18..27)}</li>
 *   <li>{@code foot_fl/fr/bl/br} (4 stubby {@code 2x2x2} block nub feet) at {@code texOffs(0/8/16/24, 27)} -> UV {@code [0..32, 27..31)}</li>
 * </ul>
 * Uses {@link MobRenderer} + {@link HierarchicalModel} ({@code RenderType::entityCutoutNoCull})
 * for full Sodium + Iris compatibility and vanilla hurt/death overlays.
 */
public class CinderBeetleRenderer extends MobRenderer<CinderBeetleEntity, CinderBeetleRenderer.CinderBeetleModel> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(SpitewoodMod.id("cinder_beetle"), "main");

    private static final ResourceLocation TEXTURE = SpitewoodMod.id("textures/entity/cinder_beetle.png");

    public CinderBeetleRenderer(EntityRendererProvider.Context context) {
        super(context, new CinderBeetleModel(context.bakeLayer(LAYER_LOCATION)), 0.42F);
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // Center body pivot at y=19 (5 model units above ground y=24) for clean 180-deg stun roll.
        PartDefinition body = root.addOrReplaceChild(
                "body",
                CubeListBuilder.create()
                        // Rounded chunky chestnut-bark carapace shell (10x6x12) with warm cedar belly
                        .texOffs(0, 0)
                        .addBox(-5.0F, -3.0F, -6.0F, 10.0F, 6.0F, 12.0F)
                        // Chunky wooden-acorn top dome ridge (8x1x8)
                        .texOffs(28, 18)
                        .addBox(-4.0F, -4.0F, -4.0F, 8.0F, 1.0F, 8.0F),
                PartPose.offset(0.0F, 19.0F, 0.0F)
        );

        // Compact front head (6x4x4) with warm amber eyes
        PartDefinition head = body.addOrReplaceChild(
                "head",
                CubeListBuilder.create()
                        .texOffs(0, 18)
                        .addBox(-3.0F, -2.0F, -4.0F, 6.0F, 4.0F, 4.0F),
                PartPose.offset(0.0F, 0.5F, -6.0F)
        );

        // Tiny blunt stubby rhino-beetle bumper horn (2x3x2), tilted slightly forward
        head.addOrReplaceChild(
                "horn",
                CubeListBuilder.create()
                        .texOffs(20, 18)
                        .addBox(-1.0F, -3.0F, -1.0F, 2.0F, 3.0F, 2.0F),
                PartPose.offsetAndRotation(0.0F, -1.5F, -3.5F, 0.38F, 0.0F, 0.0F)
        );

        // ONLY 4 tiny stubby 2x2x2 block nub feet underneath (cute sturdy waddle, zero spindly legs)
        body.addOrReplaceChild(
                "foot_fl",
                CubeListBuilder.create()
                        .texOffs(0, 27)
                        .addBox(-1.0F, 0.0F, -1.0F, 2.0F, 2.0F, 2.0F),
                PartPose.offset(-3.0F, 3.0F, -3.0F)
        );

        body.addOrReplaceChild(
                "foot_fr",
                CubeListBuilder.create()
                        .texOffs(8, 27)
                        .addBox(-1.0F, 0.0F, -1.0F, 2.0F, 2.0F, 2.0F),
                PartPose.offset(3.0F, 3.0F, -3.0F)
        );

        body.addOrReplaceChild(
                "foot_bl",
                CubeListBuilder.create()
                        .texOffs(16, 27)
                        .addBox(-1.0F, 0.0F, -1.0F, 2.0F, 2.0F, 2.0F),
                PartPose.offset(-3.0F, 3.0F, 3.0F)
        );

        body.addOrReplaceChild(
                "foot_br",
                CubeListBuilder.create()
                        .texOffs(24, 27)
                        .addBox(-1.0F, 0.0F, -1.0F, 2.0F, 2.0F, 2.0F),
                PartPose.offset(3.0F, 3.0F, 3.0F)
        );

        return LayerDefinition.create(mesh, 64, 32);
    }

    @Override
    public ResourceLocation getTextureLocation(CinderBeetleEntity entity) {
        return TEXTURE;
    }

    public static final class CinderBeetleModel extends HierarchicalModel<CinderBeetleEntity> {
        private final ModelPart root;
        private final ModelPart body;
        private final ModelPart head;
        private final ModelPart footFl;
        private final ModelPart footFr;
        private final ModelPart footBl;
        private final ModelPart footBr;

        private float chargeProgress;
        private float stunProgress;
        private boolean windingUp;
        private boolean charging;

        public CinderBeetleModel(ModelPart root) {
            this.root = root;
            this.body = root.getChild("body");
            this.head = this.body.getChild("head");
            this.footFl = this.body.getChild("foot_fl");
            this.footFr = this.body.getChild("foot_fr");
            this.footBl = this.body.getChild("foot_bl");
            this.footBr = this.body.getChild("foot_br");
        }

        @Override
        public ModelPart root() {
            return this.root;
        }

        @Override
        public void prepareMobModel(CinderBeetleEntity entity, float limbSwing, float limbSwingAmount, float partialTick) {
            this.chargeProgress = entity.getChargeAnimProgress(partialTick);
            this.stunProgress = entity.getStunRollProgress(partialTick);
            this.windingUp = entity.isWindingUp();
            this.charging = entity.isCharging();
        }

        @Override
        public void setupAnim(
                CinderBeetleEntity entity,
                float limbSwing,
                float limbSwingAmount,
                float ageInTicks,
                float netHeadYaw,
                float headPitch
        ) {
            this.root.getAllParts().forEach(ModelPart::resetPose);

            float stunEase = this.stunProgress * this.stunProgress * (3.0F - 2.0F * this.stunProgress);
            float uprightFactor = 1.0F - stunEase;
            float walkAmt = Math.min(limbSwingAmount, 1.0F) * uprightFactor;

            // 1. Smooth chunky waddle walk + gentle idle breathing
            float stepWave = Mth.cos(limbSwing * 1.15F);
            float stepOpp = -stepWave;
            float strideAngle = 0.65F * walkAmt;

            this.footFl.xRot = stepWave * strideAngle;
            this.footBr.xRot = stepWave * strideAngle;
            this.footFr.xRot = stepOpp * strideAngle;
            this.footBl.xRot = stepOpp * strideAngle;

            this.footFl.y -= Math.max(0.0F, stepWave) * 0.45F * walkAmt;
            this.footBr.y -= Math.max(0.0F, stepWave) * 0.45F * walkAmt;
            this.footFr.y -= Math.max(0.0F, stepOpp) * 0.45F * walkAmt;
            this.footBl.y -= Math.max(0.0F, stepOpp) * 0.45F * walkAmt;

            this.body.zRot = Mth.sin(limbSwing * 1.15F) * 0.085F * walkAmt;
            this.body.y += (-Math.abs(Mth.sin(limbSwing * 1.15F)) * 0.35F * walkAmt)
                    + (Mth.sin(ageInTicks * 0.14F) * 0.10F * uprightFactor);

            // Subtle head look when not charging or stunned
            float lookWeight = uprightFactor * (1.0F - this.chargeProgress);
            this.head.yRot = Mth.clamp(netHeadYaw, -35.0F, 35.0F) * Mth.DEG_TO_RAD * 0.5F * lookWeight;
            this.head.xRot = Mth.clamp(headPitch, -25.0F, 25.0F) * Mth.DEG_TO_RAD * 0.4F * lookWeight;

            // 2. Windup click-clack hunch & lowered-horn charge lean
            if (this.chargeProgress > 0.001F && uprightFactor > 0.001F) {
                float cp = this.chargeProgress * uprightFactor;
                if (this.windingUp) {
                    // Hunker back, rattle eagerly, lower horn and paw the ground
                    this.body.z += 0.9F * cp;
                    this.body.y += 0.55F * cp;
                    this.body.xRot += 0.15F * cp;
                    this.body.zRot += Mth.sin(ageInTicks * 2.5F) * 0.08F * cp;
                    this.head.xRot += 0.44F * cp;

                    float paw = Mth.sin(ageInTicks * 1.9F) * 0.75F * cp;
                    this.footFl.xRot = paw;
                    this.footFr.xRot = -paw;
                } else {
                    // Charging lunge (or smooth ease-out right after impact)
                    float lungeScale = this.charging ? 1.0F : 0.65F;
                    this.body.z -= 1.25F * cp * lungeScale;
                    this.body.y += 0.35F * cp;
                    this.body.xRot += 0.22F * cp;
                    this.head.xRot += 0.56F * cp;

                    if (this.charging) {
                        float sprint = Mth.cos(ageInTicks * 2.3F) * 0.85F * cp;
                        this.footFl.xRot = sprint;
                        this.footBr.xRot = sprint;
                        this.footFr.xRot = -sprint;
                        this.footBl.xRot = -sprint;
                    }
                }
            }

            // 3. Flipped-on-back belly-wobble stun animation (Shield counterplay!)
            if (stunEase > 0.001F || entity.isStunned()) {
                // Rest top crest cleanly on ground y=24 when rolled 180 degrees
                this.body.y += 1.0F * stunEase;

                float wobble = Mth.sin(ageInTicks * 0.55F) * 0.26F * stunEase;
                this.body.zRot = this.body.zRot * uprightFactor + (stunEase * Mth.PI) + wobble;
                this.body.xRot = this.body.xRot * uprightFactor + Mth.cos(ageInTicks * 0.42F) * 0.08F * stunEase;

                // Head tucks gently while rocking on shell
                this.head.xRot = this.head.xRot * uprightFactor - 0.22F * stunEase;

                // All 4 stubby nub feet kick playfully in the air
                float kick1 = Mth.sin(ageInTicks * 0.95F) * 0.58F * stunEase;
                float kick2 = Mth.sin(ageInTicks * 0.95F + 1.8F) * 0.58F * stunEase;
                float kick3 = Mth.sin(ageInTicks * 0.95F + 3.4F) * 0.58F * stunEase;
                float kick4 = Mth.sin(ageInTicks * 0.95F + 5.0F) * 0.58F * stunEase;

                this.footFl.xRot = this.footFl.xRot * uprightFactor + kick1;
                this.footFr.xRot = this.footFr.xRot * uprightFactor + kick2;
                this.footBl.xRot = this.footBl.xRot * uprightFactor + kick3;
                this.footBr.xRot = this.footBr.xRot * uprightFactor + kick4;

                this.footFl.zRot = -0.22F * stunEase + Mth.cos(ageInTicks * 0.85F) * 0.16F * stunEase;
                this.footFr.zRot = 0.22F * stunEase - Mth.cos(ageInTicks * 0.85F + 1.2F) * 0.16F * stunEase;
                this.footBl.zRot = -0.22F * stunEase + Mth.cos(ageInTicks * 0.85F + 2.4F) * 0.16F * stunEase;
                this.footBr.zRot = 0.22F * stunEase - Mth.cos(ageInTicks * 0.85F + 3.6F) * 0.16F * stunEase;
            }
        }
    }
}
