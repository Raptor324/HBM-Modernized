package com.hbm_m.platform.legacy.mixin;

import java.util.function.Supplier;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm_m.platform.legacy.RegistrationContext;

import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;

/**
 * [26.x] Haengt jedem Architectury-{@code DeferredRegister}-Eintrag den Registrierungskontext an: waehrend
 * Architectury den Supplier aufruft (RegisterEvent), kennt {@link RegistrationContext} den Schluessel des
 * Eintrags, damit Block/Item-Properties ihre Pflicht-ID automatisch bekommen.
 */
@Mixin(targets = "dev.architectury.registry.registries.DeferredRegister$Entry")
public abstract class DeferredRegisterEntryIdMixin {

	@Shadow @Final private ResourceLocation id;

	@SuppressWarnings("rawtypes")
	@Shadow @Final @Mutable private Supplier supplier;

	@SuppressWarnings("unchecked")
	@Inject(method = "<init>", at = @At("RETURN"))
	private void hbm_m$attachRegistrationContext(CallbackInfo ci) {
		Object self = this;
		ResourceLocation entryId = this.id;
		this.supplier = RegistrationContext.wrap(this.supplier,
				() -> ResourceKey.create(ResourceKey.createRegistryKey(((RegistrySupplier<?>) self).getRegistryId()), entryId));
	}
}
