package com.hbm_m.platform.legacy.client.model;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;

/**
 * [26.x] Replacement for the legacy {@code net.minecraft.client.resources.model.Material} (atlas + texture).
 * 26.x has {@code sprite.Material} without an atlas, while armor layers still need {@link #sprite()}.
 */
public record Material(ResourceLocation atlasLocation, ResourceLocation texture) {

    public TextureAtlasSprite sprite() {
        return Minecraft.getInstance().getModelManager().getAtlas(atlasId()).getSprite(texture);
    }

    /** Map legacy atlas texture paths ({@code textures/atlas/blocks.png}) to 26.x atlas IDs. */
    private ResourceLocation atlasId() {
        String p = atlasLocation.getPath();
        if (p.startsWith("textures/atlas/") && p.endsWith(".png")) {
            return ResourceLocation.fromNamespaceAndPath(atlasLocation.getNamespace(),
                    p.substring("textures/atlas/".length(), p.length() - 4));
        }
        return atlasLocation;
    }
}
