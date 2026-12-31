package com.hbm_m.platform.legacy.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.hbm_m.powerarmor.overlay.HbmThermalHandler;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * [26.x] Thermal vision: instead of the outline chain ({@code minecraft:entity_outline}), {@code hbm_m:thermal}
 * runs, combining the silhouettes from the outline buffer and the image from {@code minecraft:main} into the thermal image.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererThermalMixin {

	@ModifyArg(method = "render", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/ShaderManager;getPostChain(Lnet/minecraft/resources/ResourceLocation;Ljava/util/Set;)Lnet/minecraft/client/renderer/PostChain;"),
			index = 0, require = 0)
	private ResourceLocation hbm_m$thermalChain(ResourceLocation id) {
		return HbmThermalHandler.isThermalShaderModeActive() && "entity_outline".equals(id.getPath())
				&& "minecraft".equals(id.getNamespace()) ? HbmThermalHandler.THERMAL_CHAIN : id;
	}
}
