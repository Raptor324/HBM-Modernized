package com.hbm_m.platform.legacy.client.entity;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/** [26.x] {@code RenderLayerParent<T, M>} from 1.21.1 for {@link LegacyRenderLayer} (rule {@code mc26_mob_renderer}). */
public interface LegacyRenderLayerParent<T extends Entity, M extends LegacyEntityModel<T>> {

	M getModel();

	ResourceLocation getTextureLocation(T entity);
}
