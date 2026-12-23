package com.hbm_m.platform.legacy.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * [26.x] Ein Chunk-Abschnitt merkt sich hier alle Block-Entities, auch die ohne Renderer (bis 1.21.x fielen sie schon
 * beim Bauen heraus), und {@code LevelExtractor} geht die Liste in jedem Bild durch. Die unsichtbaren Füllblöcke
 * unserer Multiblöcke stellen dort das Zigfache der Maschinen selbst. Nur eigene Typen, fremde Mods bleiben unberührt.
 */
@Mixin(SectionCompiler.class)
public abstract class SectionCompilerFillerMixin {

	@Inject(method = "handleBlockEntity", at = @At("HEAD"), cancellable = true)
	private void hbm_m$skipFillers(SectionCompiler.Results results, BlockEntity blockEntity, CallbackInfo ci) {
		if (blockEntity.getClass().getName().startsWith("com.hbm_m.")
				&& Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(blockEntity) == null) {
			ci.cancel();
		}
	}
}
