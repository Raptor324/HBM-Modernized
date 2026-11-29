package com.hbm_m.platform.legacy.client.model;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/**
 * [26.x] Platzhalter für {@code client.loader.RemappedPartModel} (die alten Loader sind für 26.x ausgeschlossen, Türen
 * laufen über NMesh). Wird nie instanziiert; {@code instanceof}-Prüfungen schlagen daher immer fehl.
 */
public interface RemappedPartModel extends BakedModel {

	BakedModel canonical();

	TextureAtlasSprite toSprite();
}
