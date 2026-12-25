package com.hbm_m.client.render.armor.accessory;

import com.hbm_m.client.render.armor.ArmorAccessoryRenderer;
import com.hbm_m.client.render.armor.ArmorObjModel;
import com.hbm_m.client.render.armor.HumanoidBoneTransforms;
import com.hbm_m.client.render.shader.RawHeadlampLight;
import com.hbm_m.client.render.shader.ShaderCompatibilityDetector;
import com.hbm_m.main.MainRegistry;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * Original {@code ModelNo9}: Helmet, Insignia, and emissive unlit Flame integrated with
 * {@link RawHeadlampLight} dynamic headlamp tracking.
 */
public final class No9HelmetRenderer implements ArmorAccessoryRenderer {

    private static final int FULLBRIGHT = 0x00F000F0;

    private static final ResourceLocation OBJ_NO9 =
            ResourceLocation.fromNamespaceAndPath(MainRegistry.MOD_ID, "models/armor/no9.obj");
    private static final ResourceLocation TEX_NO9 =
            ResourceLocation.fromNamespaceAndPath(MainRegistry.MOD_ID, "textures/armor/no9.png");
    private static final ResourceLocation TEX_NO9_INSIGNIA =
            ResourceLocation.fromNamespaceAndPath(MainRegistry.MOD_ID, "textures/armor/no9_insignia.png");
    private static final ResourceLocation TEX_WHITE =
            ResourceLocation.fromNamespaceAndPath(MainRegistry.MOD_ID, "textures/misc/white.png");

    public static final No9HelmetRenderer INSTANCE = new No9HelmetRenderer();

    private No9HelmetRenderer() {}

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int light,
                       LivingEntity entity, HumanoidModel<?> parentModel,
                       EquipmentSlot slot, ItemStack stack, float partialTick) {
        ArmorObjModel model = ArmorObjModel.get(OBJ_NO9);
        pose.pushPose();
        HumanoidBoneTransforms.applyHead(pose, parentModel, true);
        model.renderPart("Helmet", pose, buffer.getBuffer(RenderType.armorCutoutNoCull(TEX_NO9)),
                light, 1.0F, 1.0F, 1.0F, 1.0F);
        model.renderPart("Insignia", pose, buffer.getBuffer(RenderType.armorCutoutNoCull(TEX_NO9_INSIGNIA)),
                light, 1.0F, 1.0F, 1.0F, 1.0F);
        if (RawHeadlampLight.isHelmetOn(entity, stack)) {
            RawHeadlampLight.recordRenderedHelmet(entity, pose.last().pose());
            if (!ShaderCompatibilityDetector.isRenderingShadowPass()) {
                model.renderPart("Flame", pose, buffer.getBuffer(RenderType.eyes(TEX_WHITE)),
                        FULLBRIGHT, 1.0F, 1.0F, 0.8F, 1.0F);
            }
        }
        pose.popPose();
    }
}
