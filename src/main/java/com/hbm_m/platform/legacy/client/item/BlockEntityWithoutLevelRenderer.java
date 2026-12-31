package com.hbm_m.platform.legacy.client.item;

import net.minecraft.client.renderer.MultiBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * [26.x] Recreation of {@code BlockEntityWithoutLevelRenderer} (1.21.1). In 26.x custom items render via
 * {@code SpecialModelRenderer}; {@link LegacyBewlrSpecialRenderer} invokes the legacy {@link #renderByItem} for items
 * with this renderer (from {@link IClientItemExtensions#getCustomRenderer()}) and forwards the recorded
 * vertices to the {@code SubmitNodeCollector}. Stonecutter redirects the type here (rule {@code mc26_bewlr}).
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
