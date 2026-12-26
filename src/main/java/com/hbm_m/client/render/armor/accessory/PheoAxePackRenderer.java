package com.hbm_m.client.render.armor.accessory;

import org.joml.Matrix4f;

import com.hbm_m.client.ClientRenderHandler;
import com.hbm_m.client.render.armor.ArmorObjModel;
import com.hbm_m.client.render.armor.HumanoidBoneTransforms;
import com.hbm_m.client.render.armor.PlayerAccessoryRenderer;
import com.hbm_m.client.render.shader.ShaderCompatibilityDetector;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.platform.RenderHooks;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/**
 * Original {@code ModelArmorWingsPheo}: axepack on body plus shadow-gated, non-culled
 * additive double-cone nozzle flames bound to the body transform.
 */
public final class PheoAxePackRenderer implements PlayerAccessoryRenderer {

    private static final float PX = HumanoidBoneTransforms.PX;

    private static final ResourceLocation OBJ_WINGS_PHEO =
            ResourceLocation.fromNamespaceAndPath(MainRegistry.MOD_ID, "models/armor/wings_pheo.obj");
    private static final ResourceLocation TEX_AXEPACK =
            ResourceLocation.fromNamespaceAndPath(MainRegistry.MOD_ID, "textures/armor/axepack.png");

    private static final float FLAME_W = 0.0625F;
    private static final float FLAME_S2 = (float) (Math.sqrt(2.0D) / 2.0D * FLAME_W);
    private static final float[][] FLAME_RING = {
            {  FLAME_W,  0.0F      },
            {  FLAME_S2,  FLAME_S2 },
            {  0.0F,      FLAME_W  },
            { -FLAME_S2,  FLAME_S2 },
            { -FLAME_W,  0.0F      },
            { -FLAME_S2, -FLAME_S2 },
            {  0.0F,     -FLAME_W  },
            {  FLAME_S2, -FLAME_S2 }
    };

    public static final PheoAxePackRenderer INSTANCE = new PheoAxePackRenderer();

    private PheoAxePackRenderer() {}

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int light,
                       Player player, HumanoidModel<?> parentModel, float partialTick) {
        pose.pushPose();
        HumanoidBoneTransforms.applyBody(pose, parentModel, false);

        pose.pushPose();
        pose.scale(PX, PX, PX);
        ArmorObjModel.get(OBJ_WINGS_PHEO).renderPart("Wings", pose,
                buffer.getBuffer(RenderType.armorCutoutNoCull(TEX_AXEPACK)),
                light, 1.0F, 1.0F, 1.0F, 1.0F);
        pose.popPose();

        if (!ShaderCompatibilityDetector.isRenderingShadowPass()) {
            VertexConsumer vc = buffer.getBuffer(ClientRenderHandler.CustomRenderTypes.ADDITIVE_TRIANGLES_NOCULL);
            double pixel = 0.0625D;

            // Center nozzle (rendered twice as in 1.7.10 ModelArmorWingsPheo for identical additive intensity)
            pose.pushPose();
            pose.translate(0.0D, pixel * 15.0D, pixel * 5.5D);
            renderFlame(pose, vc);
            renderFlame(pose, vc);
            pose.popPose();

            // Left & right nozzle clusters
            renderWingFlames(pose, vc, pixel, -25.0F, -90.0F);
            renderWingFlames(pose, vc, pixel, 25.0F, 90.0F);
        }

        pose.popPose();
    }

    private static void renderWingFlames(PoseStack pose, VertexConsumer vc, double pixel, float yawDeg, float rollDeg) {
        pose.pushPose();
        pose.translate(0.0D, pixel * 3.0D, pixel * 5.5D);
        HumanoidBoneTransforms.rotateYDeg(pose, yawDeg);
        HumanoidBoneTransforms.rotateZDeg(pose, rollDeg);
        pose.translate(0.0D, pixel * 5.0D, 0.0D);
        renderFlame(pose, vc);

        pose.pushPose();
        pose.translate(0.0D, -pixel * 5.0D, 0.0D);
        HumanoidBoneTransforms.rotateZDeg(pose, 45.0F);
        pose.translate(-pixel, pixel * 5.5D, 0.0D);
        renderFlame(pose, vc);
        pose.popPose();

        pose.pushPose();
        pose.translate(0.0D, -pixel * 5.0D, 0.0D);
        HumanoidBoneTransforms.rotateZDeg(pose, -45.0F);
        pose.translate(pixel, pixel * 5.5D, 0.0D);
        renderFlame(pose, vc);
        pose.popPose();

        pose.popPose();
    }

    /** Original {@code ModelArmorWingsPheo.renderFlame}: eight-sided double cone; base gray, middle cyan, tip transparent black. */
    private static void renderFlame(PoseStack pose, VertexConsumer vc) {
        Matrix4f mat = pose.last().pose();
        float b = 0.125F;
        float t = 0.375F;
        for (int k = 0; k < 2; k++) {
            float tipY = k == 0 ? 0.0F : t;
            int tip = k == 0 ? 0x80 : 0x00; // colorBase 0x808080 / colorTip 0x000000
            int tipAlpha = k == 0 ? 255 : 0; // fade cleanly on shaderpack alpha-blend fallbacks
            for (int i = 0; i < 8; i++) {
                float[] a = FLAME_RING[i];
                float[] c = FLAME_RING[(i + 1) & 7];
                RenderHooks.vertexColor(vc, mat, 0.0F, tipY, 0.0F, tip, tip, tip, tipAlpha);
                RenderHooks.vertexColor(vc, mat, a[0], b, a[1], 0x00, 0x40, 0x40, 255);
                RenderHooks.vertexColor(vc, mat, c[0], b, c[1], 0x00, 0x40, 0x40, 255);
            }
        }
    }
}
