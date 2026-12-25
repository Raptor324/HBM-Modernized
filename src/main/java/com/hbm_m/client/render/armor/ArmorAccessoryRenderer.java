package com.hbm_m.client.render.armor;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * Functional renderer for a worn 3D armor accessory or installed armor modification
 * dispatched by {@link ArmorAccessoryLayer}.
 */
@FunctionalInterface
public interface ArmorAccessoryRenderer {

    void render(PoseStack pose, MultiBufferSource buffer, int light,
                LivingEntity entity, HumanoidModel<?> parentModel,
                EquipmentSlot slot, ItemStack stack, float partialTick);

    /**
     * When {@code false} and rendering an installed armor modification, {@link ArmorAccessoryLayer}
     * skips {@code StackNbt.parse(...)} and passes {@link ItemStack#EMPTY}.
     */
    default boolean requiresModStack() {
        return true;
    }
}
