package com.hbm_m.client.render;

import com.hbm_m.lib.RefStrings;
import com.hbm_m.armormod.item.ItemModGasmask;
import com.hbm_m.armormod.util.ArmorModificationHelper;
import com.hbm_m.client.compat.curios.CuriosClientCompat;
import com.hbm_m.client.render.armor.HumanoidBoneTransforms;
import com.hbm_m.item.gasmask.ArmorGasMaskItem;
import com.hbm_m.item.gasmask.IGasMask;
import com.hbm_m.powerarmor.layer.ModModelLayers;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import com.mojang.blaze3d.vertex.PoseStack;

/**
 * Renders a gas mask on the character's head - a worn mask or a mask modification
 * attached to a helmet. Port of getArmorModel/ItemModGasmask.modRender (1.7.10).
 */
public class GasMaskLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {

    private record BakedMasks(ModelPart gasMaskRoot, ModelPart m65Mask, ModelPart m65Filter) {}

    private static volatile BakedMasks baked;

    public GasMaskLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    public static void invalidateCache() {
        baked = null;
    }

    private static BakedMasks ensureBaked() {
        BakedMasks current = baked;
        if (current != null) {
            return current;
        }
        EntityModelSet models = Minecraft.getInstance().getEntityModels();
        ModelPart gasRoot = models.bakeLayer(ModModelLayers.GAS_MASK);
        ModelPart m65Root = models.bakeLayer(ModModelLayers.M65);
        BakedMasks created = new BakedMasks(
                gasRoot.getChild("mask"),
                m65Root.getChild("mask"),
                m65Root.getChild("filter"));
        baked = created;
        return created;
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
            T entity, float limbSwing, float limbSwingAmount, float partialTicks,
            float ageInTicks, float netHeadYaw, float headPitch) {
        ItemStack head = entity.getItemBySlot(EquipmentSlot.HEAD);

        // 1. Worn mask-helmet.
        if (head.getItem() instanceof ArmorGasMaskItem mask) {
            renderVariant(entity, mask.variant, IGasMask.hasFilter(head), poseStack, buffer, packedLight);
        }

        // 1b. Original ArmorHazmatMask/ArmorLiquidator: render the M65 model with the armor texture.
        if (head.getItem() instanceof com.hbm_m.powerarmor.ModArmorFSB fsb && fsb.isObjArmor()
                && (head.getItem() instanceof com.hbm_m.powerarmor.ArmorHazmatMask || head.getItem() instanceof com.hbm_m.powerarmor.ArmorLiquidator)) {
            String tex = fsb.getTexture();
            renderM65(entity, tex.substring(tex.indexOf(':') + 1), IGasMask.hasFilter(head), poseStack, buffer, packedLight);
        }

        // 2. Mask attached to a helmet as a modification (attachment_mask) - peek ID first without parsing other mods.
        if (ArmorModificationHelper.canHaveMods(head)) {
            ArmorModificationHelper.forEachInstalledMod(
                    head,
                    item -> item instanceof ItemModGasmask gm ? gm : null,
                    gm -> true,
                    (gm, modStack) -> renderM65(entity, gm.getModelTexture(), IGasMask.hasFilter(modStack),
                            poseStack, buffer, packedLight));
        }

        // 3. Mask in the Curios face slot (optional) - on top of the helmet.
        ItemStack faceMask = CuriosClientCompat.getFaceMask(entity);
        if (faceMask.getItem() instanceof ArmorGasMaskItem mask) {
            renderVariant(entity, mask.variant, IGasMask.hasFilter(faceMask), poseStack, buffer, packedLight);
        } else if (faceMask.getItem() instanceof ItemModGasmask gasmask) {
            renderM65(entity, gasmask.getModelTexture(), IGasMask.hasFilter(faceMask),
                    poseStack, buffer, packedLight);
        }
    }

    private void renderVariant(T entity, ArmorGasMaskItem.Variant variant, boolean withFilter,
            PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        if (variant == ArmorGasMaskItem.Variant.GAS_MASK) {
            poseStack.pushPose();
            HumanoidBoneTransforms.applyHead(poseStack, getParentModel(), false);
            poseStack.scale(1.15F, 1.15F, 1.15F);
            ensureBaked().gasMaskRoot().render(poseStack, buffer.getBuffer(
                    RenderType.armorCutoutNoCull(texture(variant.modelTexture))), packedLight, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
        } else {
            renderM65(entity, variant.modelTexture, withFilter, poseStack, buffer, packedLight);
        }
    }

    private void renderM65(T entity, String texture, boolean withFilter,
            PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        BakedMasks masks = ensureBaked();
        poseStack.pushPose();
        HumanoidBoneTransforms.applyHead(poseStack, getParentModel(), false);
        // 1.7.10: scale 18/16, then x1.01
        float s = 1.125F * 1.01F;
        poseStack.scale(s, s, s);
        RenderType rt = RenderType.armorCutoutNoCull(texture(texture));
        masks.m65Mask().render(poseStack, buffer.getBuffer(rt), packedLight, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        if (withFilter) {
            masks.m65Filter().render(poseStack, buffer.getBuffer(rt), packedLight, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        }
        poseStack.popPose();
    }

    private static ResourceLocation texture(String path) {
        return ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, path);
    }
}
