package com.hbm_m.platform.legacy.client.item;

/**
 * [26.x] {@code IClientItemExtensions} mit {@link #getCustomRenderer()} aus 1.21.1. Erweitert das 26.x-Interface, damit
 * Instanzen weiter bei {@code RegisterClientExtensionsEvent} angemeldet werden können. Stonecutter biegt den Typ hierher
 * um (Regel {@code mc26_client_item_extensions}).
 */
// Leerzeichen im Namen: der voll qualifizierte NeoForge-Name würde sonst von mc26_client_item_extensions getroffen.
public interface IClientItemExtensions extends net.neoforged.neoforge.client.extensions.common. IClientItemExtensions {

	/** Eigener Item-Renderer (1.21.1); in 26.x über {@link LegacyBewlrSpecialRenderer} angebunden. */
	default BlockEntityWithoutLevelRenderer getCustomRenderer() {
		return null;
	}

	/**
	 * Helm-Overlay im Stil von 1.21.1 ({@code renderHelmetOverlay}); 26.x ruft {@link #renderFirstPersonOverlay} je Slot,
	 * hier nur für den Kopf weitergereicht.
	 */
	default void renderHelmetOverlay(net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.player.Player player,
			net.minecraft.client.gui.GuiGraphicsExtractor gui, net.minecraft.client.DeltaTracker delta) {
	}

	@Override
	default void renderFirstPersonOverlay(net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.EquipmentSlot slot,
			net.minecraft.world.entity.player.Player player, net.minecraft.client.gui.GuiGraphicsExtractor gui, net.minecraft.client.DeltaTracker delta) {
		if (slot == net.minecraft.world.entity.EquipmentSlot.HEAD) renderHelmetOverlay(stack, player, gui, delta);
	}

	/**
	 * Modelltausch im Stil von 1.21.1. In 26.x unbenutzt: Rüstungen mit eigenem
	 * Modell blendet {@link LegacyArmorTextures#hidden} in der Vanilla-Schicht aus.
	 */
	default net.minecraft.client.model.HumanoidModel<?> getHumanoidArmorModel(net.minecraft.world.entity.LivingEntity living,
			net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.EquipmentSlot slot, net.minecraft.client.model.HumanoidModel<?> original) {
		return original;
	}

	@Override
	default net.minecraft.resources.Identifier getArmorTexture(net.minecraft.world.item.ItemStack stack,
			net.minecraft.client.resources.model.EquipmentClientInfo.LayerType type,
			net.minecraft.client.resources.model.EquipmentClientInfo.Layer layer, net.minecraft.resources.Identifier fallback) {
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
