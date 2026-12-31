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
 * [26.x] Sets the item ID from {@link RegistrationContext} before the item constructor reads it
 * ("Item id not set"). Items with a same-named block receive {@code useBlockDescriptionPrefix()} just like
 * in vanilla ({@code Items.registerBlock}), so translations continue to resolve under {@code block.hbm_m.*}.
 *
 * <p>Also on {@code effectiveDescriptionId}: the {@code descriptionId} field is read there before
 * {@code itemIdOrThrow} runs - so the prefix must be set beforehand.</p>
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
		if (BuiltInRegistries.BLOCK.containsKey(key.location())) {
			useBlockDescriptionPrefix();
		}
	}
}
