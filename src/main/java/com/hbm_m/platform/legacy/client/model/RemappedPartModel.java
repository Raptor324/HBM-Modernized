package com.hbm_m.platform.legacy.client.model;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/**
 * [26.x] Placeholder for {@code client.loader.RemappedPartModel} (legacy loaders are excluded on 26.x; doors
 * go through NMesh). Never instantiated; {@code instanceof} checks therefore always fail.
 */
public interface RemappedPartModel extends BakedModel {

	BakedModel canonical();

	TextureAtlasSprite toSprite();
}
