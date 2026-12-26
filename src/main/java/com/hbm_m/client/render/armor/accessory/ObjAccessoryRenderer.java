package com.hbm_m.client.render.armor.accessory;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.client.render.armor.ArmorAccessoryRenderer;
import com.hbm_m.client.render.armor.ArmorObjModel;
import com.hbm_m.client.render.armor.ArmorRenderSpec;
import com.hbm_m.client.render.armor.HumanoidBoneTransforms;
import com.hbm_m.client.render.armor.PlayerAccessoryRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Data-driven renderer for static Wavefront/NMesh OBJ accessories bound to a single humanoid bone.
 * Reused by ashglasses, hat, back Tesla coil, and player tail accessories.
 */
public final class ObjAccessoryRenderer implements ArmorAccessoryRenderer, PlayerAccessoryRenderer {

    private final ArmorRenderSpec.Bone bone;
    private final ResourceLocation objLocation;
    private final @Nullable String partName;
    private final ResourceLocation texture;

    public ObjAccessoryRenderer(ArmorRenderSpec.Bone bone, ResourceLocation objLocation,
                                @Nullable String partName, ResourceLocation texture) {
        this.bone = bone;
        this.objLocation = objLocation;
        this.partName = partName;
        this.texture = texture;
    }

    @Override
    public boolean requiresModStack() {
        return false;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int light,
                       LivingEntity entity, HumanoidModel<?> parentModel,
                       EquipmentSlot slot, ItemStack stack, float partialTick) {
        draw(pose, buffer, light, parentModel);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int light,
                       Player player, HumanoidModel<?> parentModel, float partialTick) {
        draw(pose, buffer, light, parentModel);
    }

    private void draw(PoseStack pose, MultiBufferSource buffer, int light, HumanoidModel<?> parentModel) {
        pose.pushPose();
        HumanoidBoneTransforms.applyBone(pose, parentModel, bone, true, false);
        ArmorObjModel model = ArmorObjModel.get(objLocation);
        VertexConsumer vc = buffer.getBuffer(RenderType.armorCutoutNoCull(texture));
        if (partName == null) {
            model.renderAll(pose, vc, light, 1.0F, 1.0F, 1.0F, 1.0F);
        } else {
            model.renderPart(partName, pose, vc, light, 1.0F, 1.0F, 1.0F, 1.0F);
        }
        pose.popPose();
    }
}
