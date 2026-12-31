package com.hbm_m.test;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.machines.DummyableMachineBlock;
import com.hbm_m.blockentity.machines.LaunchpadSoyuzBlockEntity;
import com.hbm_m.multiblock.MultiblockStructureHelper;
import com.hbm_m.platform.recipe.RecipeHooks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Soyuz launch pad (1:1 {@code LaunchpadSoyuz}): block placeable, entire multiblock including tower and rails stands and
 * is removed again when broken, assembler recipe {@code assembler/launchpadsoyuz} is loaded.
 */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class LaunchpadSoyuzGameTest {

    private LaunchpadSoyuzGameTest() {}

    private static final String BATCH = "launchpad_soyuz";

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    @GameTest(template = "empty5x5x5", batch = BATCH, timeoutTicks = 100)
    public static void placesWholeMultiblock(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos core = h.absolutePos(new BlockPos(2, 1, 2));
        var block = (DummyableMachineBlock) ModBlocks.LAUNCHPAD_SOYUZ.get();
        level.setBlock(core, block.defaultBlockState().setValue(DummyableMachineBlock.FACING, Direction.NORTH), 3);

        check(level.getBlockState(core).is(block), "Soyuz-Startrampe wurde nicht gesetzt");
        check(level.getBlockEntity(core) instanceof LaunchpadSoyuzBlockEntity, "LaunchpadSoyuzBlockEntity fehlt");

        MultiblockStructureHelper helper = block.getStructureHelper();
        BlockPos ctrl = helper.getControllerOffset();
        int parts = 0, maxUp = 0;
        for (BlockPos local : helper.getPartOffsets()) {
            if (local.equals(ctrl)) continue;
            BlockPos world = helper.getRotatedPos(core, local, Direction.NORTH);
            check(!level.getBlockState(world).isAir(), "Teil fehlt bei " + world.toShortString() + " (lokal " + local.toShortString() + ")");
            parts++;
            maxUp = Math.max(maxUp, local.getY() - ctrl.getY());
        }
        // Pad, two 58-long rails, and the tower: well over a thousand parts, tower 50+ high
        check(parts > 1000, "zu wenige Teile: " + parts);
        check(maxUp >= 50, "Versorgungsturm zu niedrig: " + maxUp);

        final int placed = parts;
        level.destroyBlock(core, false);
        h.runAfterDelay(2, () -> {
            check(level.getBlockState(core).isAir(), "Kern muss nach dem Abbau Luft sein");
            for (BlockPos local : helper.getPartOffsets()) {
                if (local.equals(ctrl)) continue;
                BlockPos world = helper.getRotatedPos(core, local, Direction.NORTH);
                check(level.getBlockState(world).isAir(), "Teil " + world.toShortString() + " blieb nach dem Abbau stehen (" + placed + " Teile)");
            }
            h.succeed();
        });
    }

    @GameTest(template = "empty3x3x3", batch = "launchpad_soyuz_recipe")
    public static void assemblerRecipePresent(GameTestHelper h) {
        var rm = h.getLevel().getRecipeManager();
        var recipe = RecipeHooks.getRecipeByKey(rm, ResourceLocation.fromNamespaceAndPath("hbm_m", "assembler/launchpadsoyuz"));
        check(recipe.isPresent() && recipe.get() instanceof com.hbm_m.recipe.AssemblerRecipe, "Rezept hbm_m:assembler/launchpadsoyuz fehlt");
        var out = ((com.hbm_m.recipe.AssemblerRecipe) recipe.get()).getResultItemSafe();
        String got = BuiltInRegistries.ITEM.getKey(out.getItem()).toString();
        check(got.equals("hbm_m:launchpad_soyuz"), "Rezept baut " + got + " statt hbm_m:launchpad_soyuz");
        h.succeed();
    }
}
