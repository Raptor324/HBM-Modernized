package com.hbm_m.mixin;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Crash-Fix (Desktop-Log 2026-12-13, 1.20.1 mit Distant Horizons): {@code StructureTemplate.Palette#cache} ist in
 * Vanilla (1.20.1, 1.21.1 und 26.3) eine einfache {@code HashMap}, die {@code blocks(Block)} per
 * {@code computeIfAbsent} befuellt. Die Templates sind ueber den {@code StructureTemplateManager} geteilt; erzeugen
 * mehrere Threads gleichzeitig Strukturen (Jigsaw-Dorfteile, {@code getShuffledJigsawBlocks -> filterBlocks}), wirft
 * die HashMap eine {@code ConcurrentModificationException} und die Chunk-Erzeugung bricht ab.
 * Eine {@link ConcurrentHashMap} verhaelt sich sonst gleich (die Berechnung beruehrt die Map nicht).
 */
@Mixin(StructureTemplate.Palette.class)
public abstract class StructureTemplatePaletteMixin {

    @Shadow @Final @Mutable private Map<Block, List<StructureTemplate.StructureBlockInfo>> cache;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void hbm_m$threadSafeCache(CallbackInfo ci) {
        this.cache = new ConcurrentHashMap<>(this.cache);
    }
}
