package com.hbm_m.test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Crash vom 2026-12-13 (Distant Horizons): {@code StructureTemplate.Palette#cache} wurde von mehreren
 * Worldgen-Threads gleichzeitig befuellt ({@code ConcurrentModificationException}). Der Test fragt dasselbe geteilte
 * Dorf-Template von 8 Threads mit vielen verschiedenen Bloecken ab, wie es parallele Jigsaw-Erzeugung tut.
 */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class StructurePaletteThreadGameTest {

    private StructurePaletteThreadGameTest() {}

    @GameTest(template = "empty3x3x3", batch = "structure_palette", timeoutTicks = 400)
    public static void paletteCacheThreadSafe(GameTestHelper h) throws Exception {
        //? if >= 26.1 {
        /*var manager = h.getLevel().getStructureTemplateManager();
        *///?} else {
        var manager = h.getLevel().getStructureManager();
        //?}
        StructureTemplate template = manager
                .getOrCreate(ResourceLocation.fromNamespaceAndPath("minecraft", "village/plains/houses/plains_small_house_1"));
        List<Block> blocks = new ArrayList<>();
        for (Block b : BuiltInRegistries.BLOCK) blocks.add(b);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<?>> jobs = new ArrayList<>();
            for (int t = 0; t < 8; t++) {
                final int offset = t;
                jobs.add(pool.submit(() -> {
                    for (int i = 0; i < blocks.size(); i++) {
                        Block b = blocks.get((i + offset * 97) % blocks.size());
                        try {
                            template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), b);
                        } catch (java.util.ConcurrentModificationException e) {
                            throw e;
                        } catch (RuntimeException ignored) {
                            // Vanilla-Eigenheit einzelner Bloecke (z. B. Jigsaw-Drehung auf 1.21.1), nicht der Cache
                        }
                    }
                }));
            }
            for (Future<?> f : jobs) {
                try {
                    f.get();
                } catch (java.util.concurrent.ExecutionException e) {
                    throw new GameTestAssertException("Palette-Cache nicht threadsicher: " + e.getCause());
                }
            }
        } finally {
            pool.shutdownNow();
        }
        check(paletteCacheIsConcurrent(template), "StructureTemplatePaletteMixin greift nicht: Palette-Cache ist keine ConcurrentHashMap");
        h.succeed();
    }

    /** Sucht per Typ (namensunabhaengig) die Paletten-Liste und darin die Cache-Map. */
    private static boolean paletteCacheIsConcurrent(StructureTemplate template) throws IllegalAccessException {
        for (java.lang.reflect.Field f : StructureTemplate.class.getDeclaredFields()) {
            if (!List.class.isAssignableFrom(f.getType())) continue;
            f.setAccessible(true);
            Object v = f.get(template);
            if (!(v instanceof List<?> list) || list.isEmpty() || !(list.get(0) instanceof StructureTemplate.Palette palette)) continue;
            for (java.lang.reflect.Field pf : StructureTemplate.Palette.class.getDeclaredFields()) {
                if (!java.util.Map.class.isAssignableFrom(pf.getType())) continue;
                pf.setAccessible(true);
                return pf.get(palette) instanceof java.util.concurrent.ConcurrentHashMap;
            }
        }
        return false;
    }

    private static void check(boolean ok, String msg) {
        if (!ok) throw new GameTestAssertException(msg);
    }
}
