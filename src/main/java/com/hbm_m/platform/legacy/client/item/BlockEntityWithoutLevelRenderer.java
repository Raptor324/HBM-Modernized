package com.hbm_m.platform.legacy.client.item;

import com.hbm_m.platform.legacy.client.MultiBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * [26.x] Nachbau von {@code BlockEntityWithoutLevelRenderer} (1.21.1). In 26.x rendern eigene Items über
 * {@code SpecialModelRenderer}; {@link LegacyBewlrSpecialRenderer} ruft für Items mit diesem Renderer (aus
 * {@link IClientItemExtensions#getCustomRenderer()}) das alte {@link #renderByItem} auf und reicht die aufgezeichneten
 * Vertices an den {@code SubmitNodeCollector} weiter. Stonecutter biegt den Typ hierher um (Regel {@code mc26_bewlr}).
 */
public class BlockEntityWithoutLevelRenderer implements ResourceManagerReloadListener {

	public BlockEntityWithoutLevelRenderer(BlockEntityRenderDispatcher blockEntityRenderDispatcher, EntityModelSet entityModelSet) {
	}

	public void renderByItem(ItemStack stack, ItemDisplayContext displayContext, PoseStack poseStack,
			MultiBufferSource buffers, int packedLight, int packedOverlay) {
	}

	@Override
	public void onResourceManagerReload(ResourceManager resourceManager) {
	}
}
