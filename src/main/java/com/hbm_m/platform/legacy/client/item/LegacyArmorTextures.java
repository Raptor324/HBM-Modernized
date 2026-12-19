package com.hbm_m.platform.legacy.client.item;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.hbm_m.lib.RefStrings;
import net.minecraft.world.item.ArmorItem;
import com.hbm_m.powerarmor.ArmorModel;
import com.hbm_m.powerarmor.ModArmorFSB;
import com.hbm_m.powerarmor.ModPowerArmorItem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * [26.x] Texturen flacher Rüstungen. Die Equipment-Assets ({@code assets/hbm_m/equipment}) melden nur, dass es eine
 * Schicht gibt; die Textur liefert wie früher {@link ArmorItem#getArmorTexture}, sonst
 * {@code textures/models/armor/<material>_layer_1|2.png}. Rüstungen mit eigenem Modell (OBJ, Brillen, Umhänge) zeichnen
 * ihre Render-Layer; für sie bleibt die Vanilla-Schicht leer.
 */
public final class LegacyArmorTextures {

	private static final Map<ResourceLocation, Boolean> EXISTS = new ConcurrentHashMap<>();

	private LegacyArmorTextures() {}

	/** {@code null}: nicht zuständig, Vanilla-Textur. */
	public static ResourceLocation texture(ItemStack stack, boolean leggings, EquipmentClientInfo.Layer layer) {
		if (!(stack.getItem() instanceof ArmorItem armor)) return null;
		ResourceLocation own = armor.getArmorTexture(stack, null, armor.getEquipmentSlot(), null, leggings);
		if (own != null) return own;
		return ResourceLocation.fromNamespaceAndPath(RefStrings.MODID,
				"textures/models/armor/" + layer.textureId().getPath() + (leggings ? "_layer_2.png" : "_layer_1.png"));
	}

	public static boolean hidden(ItemStack stack, EquipmentClientInfo.Layer layer) {
		if (!(stack.getItem() instanceof ArmorItem armor)) return false;
		if (armor instanceof ModPowerArmorItem || armor instanceof ArmorModel) return true;
		if (armor instanceof ModArmorFSB fsb && fsb.isObjArmor()) return true;
		ResourceLocation texture = texture(stack, armor.getType() == ArmorItem.Type.LEGGINGS, layer);
		return texture != null && !EXISTS.computeIfAbsent(texture,
				id -> Minecraft.getInstance().getResourceManager().getResource(id).isPresent());
	}
}
