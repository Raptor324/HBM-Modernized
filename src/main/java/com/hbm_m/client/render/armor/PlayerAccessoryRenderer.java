package com.hbm_m.client.render.armor;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.player.Player;

/**
 * Functional renderer for player-specific back accessories (e.g. {@code ShadyUtil} wings,
 * Pheo AxePack, tail) rendered when the player has no chestplate and is not invisible.
 */
@FunctionalInterface
public interface PlayerAccessoryRenderer {

    void render(PoseStack pose, MultiBufferSource buffer, int light,
                Player player, HumanoidModel<?> parentModel, float partialTick);
}
