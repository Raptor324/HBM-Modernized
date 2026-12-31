package com.hbm_m.client.render.armor;

import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/**
 * Resolves a custom player cape texture (e.g. HBM developer/contributor capes from
 * 1.7.10 {@code RenderAccessoryUtility.getCloakFromPlayer}).
 */
@FunctionalInterface
public interface PlayerCapeProvider {

    @Nullable
    ResourceLocation getCape(Player player);
}
