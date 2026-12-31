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
 * [26.x] Textures of flat armor. The equipment assets ({@code assets/hbm_m/equipment}) only declare that a layer
 * exists; as before, the texture is provided by {@link ArmorItem#getArmorTexture}, otherwise
 * {@code textures/models/armor/<material>_layer_1|2.png}. Armor with a custom model (OBJ, goggles, capes) draws
 * its render layers; for them the vanilla layer remains empty.
 */
public final class LegacyArmorTextures {

	private static final Map<ResourceLocation, Boolean> EXISTS = new ConcurrentHashMap<>();

	private LegacyArmorTextures() {}

	/** {@code null}: not responsible, vanilla texture. */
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
