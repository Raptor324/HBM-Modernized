package com.hbm_m.platform.legacy.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm_m.platform.legacy.client.item.LegacyBewlrSpecialRenderer;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.SpecialModelWrapper;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** [26.x] Passes the display context through to {@link LegacyBewlrSpecialRenderer#extractArgument}. */
@Mixin(SpecialModelWrapper.class)
public abstract class SpecialModelWrapperContextMixin {

	@Inject(method = "update", at = @At("HEAD"))
	private void hbm_m$captureContext(ItemStackRenderState state, ItemStack stack, ItemModelResolver resolver,
			ItemDisplayContext context, ClientLevel level, ItemOwner owner, int seed, CallbackInfo ci) {
		LegacyBewlrSpecialRenderer.setCurrentContext(context);
	}

	@Inject(method = "update", at = @At("RETURN"))
	private void hbm_m$clearContext(ItemStackRenderState state, ItemStack stack, ItemModelResolver resolver,
			ItemDisplayContext context, ClientLevel level, ItemOwner owner, int seed, CallbackInfo ci) {
		LegacyBewlrSpecialRenderer.setCurrentContext(null);
	}
}
