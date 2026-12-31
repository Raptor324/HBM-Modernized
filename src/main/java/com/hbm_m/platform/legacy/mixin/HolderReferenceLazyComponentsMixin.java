package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm_m.platform.legacy.LazyComponentMap;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentMap;

/**
 * [26.x] {@code Holder.Reference#components()} throws "Components not bound yet" before binding. Instead, a
 * {@link LazyComponentMap} is returned, which delegates to the real components after {@code bindComponents}.
 * {@code areComponentsBound()} remains unchanged (reads the field), so vanilla checks behave as before.
 */
@Mixin(Holder.Reference.class)
public abstract class HolderReferenceLazyComponentsMixin {

	@Shadow private DataComponentMap components;

	@Unique private LazyComponentMap hbm_m$lazyComponents;

	@Inject(method = "components", at = @At("HEAD"), cancellable = true)
	private void hbm_m$lazyComponents(CallbackInfoReturnable<DataComponentMap> cir) {
		if (this.components == null) {
			if (hbm_m$lazyComponents == null) hbm_m$lazyComponents = new LazyComponentMap();
			cir.setReturnValue(hbm_m$lazyComponents);
		}
	}

	@Inject(method = "bindComponents", at = @At("TAIL"))
	private void hbm_m$bindLazyComponents(DataComponentMap map, CallbackInfo ci) {
		if (hbm_m$lazyComponents != null && map != null) {
			hbm_m$lazyComponents.bind(map);
			this.components = hbm_m$lazyComponents;
		}
	}
}
