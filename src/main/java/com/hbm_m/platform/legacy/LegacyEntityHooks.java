package com.hbm_m.platform.legacy;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/**
 * [26.x] Alte {@code Entity}-Methoden ohne {@code ServerLevel}-Parameter (1.21.1).
 *
 * <p>Per Interface-Injection ({@code aw/26.3.interfaces.json}) sieht der Compiler dieses Interface auf {@code Entity};
 * zur Laufzeit hängt es {@link com.hbm_m.platform.legacy.mixin.EntityLegacySaveDataMixin} an. Auf dem Client
 * (kein {@code ServerLevel}) liefern die Methoden wie in 1.21.1 {@code null}.
 */
public interface LegacyEntityHooks {

	private Entity hbm_m$self() {
		return (Entity) (Object) this;
	}

	default ItemEntity spawnAtLocation(ItemLike item) {
		return spawnAtLocation(new ItemStack(item), 0.0F);
	}

	default ItemEntity spawnAtLocation(ItemLike item, int yOffset) {
		return spawnAtLocation(new ItemStack(item), (float) yOffset);
	}

	default ItemEntity spawnAtLocation(ItemStack stack) {
		return spawnAtLocation(stack, 0.0F);
	}

	/**
	 * Ersatz für das entfernte Feld {@code Entity#noCulling} (Regel {@code mc26_no_culling}). Ausgewertet von
	 * {@link com.hbm_m.platform.legacy.mixin.client.EntityRendererNoCullingMixin} in {@code affectedByCulling}.
	 */
	default void hbm_mSetNoCulling(boolean noCulling) {
		NoCulling.set(hbm_m$self(), noCulling);
	}

	/** {@code Player#drop(stack, includeThrowerName)} aus 1.21.1 (nur auf Spielern sinnvoll). */
	default ItemEntity drop(ItemStack stack, boolean includeThrowerName) {
		return hbm_m$self() instanceof net.minecraft.world.entity.player.Player player
				? player.drop(stack, includeThrowerName, net.minecraft.util.Prediction.SERVER_ONLY)
				: null;
	}

	/** {@code LivingEntity#swing(hand)} aus 1.21.1. */
	default void swing(net.minecraft.world.InteractionHand hand) {
		swing(hand, false);
	}

	default void swing(net.minecraft.world.InteractionHand hand, boolean updateSelf) {
		if (hbm_m$self() instanceof net.minecraft.world.entity.LivingEntity living) {
			living.swing(hand, net.minecraft.world.item.component.SwingAnimation.DEFAULT, updateSelf);
		}
	}

	default ItemEntity spawnAtLocation(ItemStack stack, float yOffset) {
		Entity self = hbm_m$self();
		return self.level() instanceof ServerLevel serverLevel ? self.spawnAtLocation(serverLevel, stack, yOffset) : null;
	}

	/**
	 * {@code lerpTo(x, y, z, yRot, xRot, steps[, teleport])} aus 1.21.1/1.20.1. 26.x interpoliert über
	 * {@code InterpolationHandler}; die alten Overrides werden per Regel {@code mc26_lerp_to} hierauf umbenannt und
	 * kompilieren weiter, werden aber (noch) nicht aufgerufen – es gilt die Vanilla-Interpolation.
	 */
	default void hbm_mLerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {}

	default void hbm_mLerpTo(double x, double y, double z, float yRot, float xRot, int steps) {}

	/** {@code LivingEntity#getArmorSlots()} aus 1.21.1 (Füße … Kopf); in 26.x liegt die Rüstung in {@code EntityEquipment}. */
	default Iterable<ItemStack> getArmorSlots() {
		if (!((Object) this instanceof net.minecraft.world.entity.LivingEntity living)) return java.util.List.of();
		return java.util.List.of(living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET),
				living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.LEGS),
				living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST),
				living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD));
	}
}
