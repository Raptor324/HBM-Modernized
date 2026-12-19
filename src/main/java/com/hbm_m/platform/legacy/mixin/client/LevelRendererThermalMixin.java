package com.hbm_m.platform.legacy.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.hbm_m.powerarmor.overlay.HbmThermalHandler;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * [26.x] Wärmebild: Statt der Umriss-Kette ({@code minecraft:entity_outline}) läuft {@code hbm_m:thermal}, das die
 * Silhouetten aus dem Umriss-Puffer und das Bild aus {@code minecraft:main} zum Wärmebild verrechnet.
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
