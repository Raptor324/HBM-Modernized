package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm_m.platform.legacy.RegistrationContext;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;

/**
 * [26.x] Setzt die Item-ID aus {@link RegistrationContext}, bevor der Item-Konstruktor sie liest
 * ("Item id not set"). Items mit gleichnamigem Block bekommen wie in Vanilla ({@code Items.registerBlock})
 * {@code useBlockDescriptionPrefix()}, damit die Uebersetzungen weiter unter {@code block.hbm_m.*} greifen.
 *
 * <p>Auch an {@code effectiveDescriptionId}: dort wird das Feld {@code descriptionId} gelesen, bevor
 * {@code itemIdOrThrow} laeuft - der Praefix muss also vorher gesetzt sein.</p>
 */
@Mixin(Item.Properties.class)
public abstract class ItemPropertiesAutoIdMixin {

	@Shadow private ResourceKey<Item> id;

	@Shadow
	public abstract Item.Properties useBlockDescriptionPrefix();

	@Inject(method = {"itemIdOrThrow", "effectiveDescriptionId"}, at = @At("HEAD"))
	private void hbm_m$assignRegistrationId(CallbackInfoReturnable<?> cir) {
		ResourceKey<Item> key = RegistrationContext.current(Registries.ITEM);
		if (key == null || !RegistrationContext.shouldAssign(this, this.id, key)) return;
		this.id = key;
		RegistrationContext.markAutoAssigned(this);
		if (BuiltInRegistries.BLOCK.containsKey(key.identifier())) {
			useBlockDescriptionPrefix();
		}
	}
}
