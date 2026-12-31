package com.hbm_m.platform.legacy.client.item;

/**
 * [26.x] {@code IClientItemExtensions} with {@link #getCustomRenderer()} from 1.21.1. Extends the 26.x interface so
 * instances can still be registered with {@code RegisterClientExtensionsEvent}. Stonecutter redirects the type
 * here (rule {@code mc26_client_item_extensions}).
 */
// Spaces in the name: the fully qualified NeoForge name would otherwise be matched by mc26_client_item_extensions.
public interface IClientItemExtensions extends net.neoforged.neoforge.client.extensions.common. IClientItemExtensions {

	/** Custom item renderer (1.21.1); wired up in 26.x via {@link LegacyBewlrSpecialRenderer}. */
	default BlockEntityWithoutLevelRenderer getCustomRenderer() {
		return null;
	}

	/**
	 * 1.21.1-style helmet overlay ({@code renderHelmetOverlay}); 26.x invokes {@link #renderFirstPersonOverlay} per slot,
	 * forwarded here for the head only.
	 */
	default void renderHelmetOverlay(net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.player.Player player,
			net.minecraft.client.gui.GuiGraphics gui, net.minecraft.client.DeltaTracker delta) {
	}

	@Override
	default void renderFirstPersonOverlay(net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.EquipmentSlot slot,
			net.minecraft.world.entity.player.Player player, net.minecraft.client.gui.GuiGraphics gui, net.minecraft.client.DeltaTracker delta) {
		if (slot == net.minecraft.world.entity.EquipmentSlot.HEAD) renderHelmetOverlay(stack, player, gui, delta);
	}

	/**
	 * 1.21.1-style model swap. Unused in 26.x: armor with a custom
	 * model is hidden by {@link LegacyArmorTextures#hidden} in the vanilla layer.
	 */
	default net.minecraft.client.model.HumanoidModel<?> getHumanoidArmorModel(net.minecraft.world.entity.LivingEntity living,
			net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.EquipmentSlot slot, net.minecraft.client.model.HumanoidModel<?> original) {
		return original;
	}

	@Override
	default net.minecraft.resources.ResourceLocation getArmorTexture(net.minecraft.world.item.ItemStack stack,
			net.minecraft.client.resources.model.EquipmentClientInfo.LayerType type,
			net.minecraft.client.resources.model.EquipmentClientInfo.Layer layer, net.minecraft.resources.ResourceLocation fallback) {
		return LegacyArmorTextures.texture(stack,
				type == net.minecraft.client.resources.model.EquipmentClientInfo.LayerType.HUMANOID_LEGGINGS, layer);
	}

	@Override
	default int getArmorLayerTintColor(net.minecraft.world.item.ItemStack stack,
			net.minecraft.client.resources.model.EquipmentClientInfo.Layer layer, int layerIdx, int fallbackColor) {
		return LegacyArmorTextures.hidden(stack, layer) ? 0
				: net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer.getColorForLayer(layer, fallbackColor);
	}
}
