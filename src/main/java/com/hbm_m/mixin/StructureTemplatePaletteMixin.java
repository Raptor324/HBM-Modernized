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
 * Crash fix (Desktop log 2026-12-13, 1.20.1 with Distant Horizons): {@code StructureTemplate.Palette#cache} is a
 * plain {@code HashMap} in vanilla (1.20.1, 1.21.1, and 26.3) populated by {@code blocks(Block)} via
 * {@code computeIfAbsent}. Templates are shared via {@code StructureTemplateManager}; when multiple threads generate
 * structures concurrently (jigsaw village pieces, {@code getShuffledJigsawBlocks -> filterBlocks}), the HashMap throws
 * {@code ConcurrentModificationException} and chunk generation aborts.
 * A {@link ConcurrentHashMap} behaves identically otherwise (the computation does not touch the map).
 */
@Mixin(StructureTemplate.Palette.class)
public abstract class StructureTemplatePaletteMixin {

    @Shadow @Final @Mutable private Map<Block, List<StructureTemplate.StructureBlockInfo>> cache;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void hbm_m$threadSafeCache(CallbackInfo ci) {
        this.cache = new ConcurrentHashMap<>(this.cache);
    }
}
