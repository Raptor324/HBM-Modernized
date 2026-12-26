package com.hbm_m.client.render.armor.accessory;

import com.hbm_m.client.render.armor.ArmorAccessoryModels;
import com.hbm_m.client.render.armor.ArmorAccessoryRegistry;
import com.hbm_m.client.render.armor.ArmorAccessoryRenderer;
import com.hbm_m.client.render.armor.ArmorRenderSpec.Bone;
import com.hbm_m.client.render.armor.HumanoidBoneTransforms;
import com.hbm_m.main.MainRegistry;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * Data-driven baked cuboid accessory renderer ({@code ModelGoggles}, {@code ModelJetPack}, etc.).
 * Each instance owns its own {@code volatile} cached {@link ModelPart} invalidated on resource reload.
 */
public final class CuboidAccessoryRenderer implements ArmorAccessoryRenderer {

    public static final CuboidAccessoryRenderer GOGGLES = new CuboidAccessoryRenderer(
            Bone.HEAD,
            ArmorAccessoryModels.GOGGLES,
            "google",
            ResourceLocation.fromNamespaceAndPath(MainRegistry.MOD_ID, "textures/models/goggles.png"));

    private final Bone bone;
    private final ModelLayerLocation layer;
    private final String rootChild;
    private final ResourceLocation texture;

    private volatile ModelPart cachedPart;

    public CuboidAccessoryRenderer(Bone bone, ModelLayerLocation layer, String rootChild, ResourceLocation texture) {
        this.bone = bone;
        this.layer = layer;
        this.rootChild = rootChild;
        this.texture = texture;
        ArmorAccessoryRegistry.registerCacheInvalidator(this::invalidate);
    }

    public static CuboidAccessoryRenderer jetpack(ResourceLocation texture) {
        return new CuboidAccessoryRenderer(Bone.BODY, ArmorAccessoryModels.JETPACK, "jetpack", texture);
    }

    public void invalidate() {
        cachedPart = null;
    }

    private ModelPart getPart() {
        ModelPart part = cachedPart;
        if (part == null) {
            part = Minecraft.getInstance().getEntityModels().bakeLayer(layer).getChild(rootChild);
            cachedPart = part;
        }
        return part;
    }

    @Override
    public boolean requiresModStack() {
        return false;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int light,
                       LivingEntity entity, HumanoidModel<?> parentModel,
                       EquipmentSlot slot, ItemStack stack, float partialTick) {
        pose.pushPose();
        HumanoidBoneTransforms.applyBone(pose, parentModel, bone, false, false);
        getPart().render(pose, buffer.getBuffer(RenderType.armorCutoutNoCull(texture)),
                light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
}
