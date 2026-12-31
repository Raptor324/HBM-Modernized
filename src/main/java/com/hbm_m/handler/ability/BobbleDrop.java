package com.hbm_m.handler.ability;

import java.util.function.Function;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Loot of weapon ability {@link IWeaponAbility#BOBBLE}: in the original
 * {@code new ItemStack(ModBlocks.bobblehead, 1, rand.nextInt(BobbleType.values().length - 1) + 1)}.
 * The bobblehead block ({@code BlockBobble} with tile entity, renderer, and GUI) is not ported yet;
 * once it exists, it will register its random selection here.
 */
public final class BobbleDrop {

    private BobbleDrop() {}

    private static Function<Level, ItemStack> factory = level -> com.hbm_m.item.TrinketBlockItem.make(
            com.hbm_m.block.ModBlocks.BOBBLEHEAD.get().asItem(),
            level.getRandom().nextInt(com.hbm_m.block.decorations.TrinketTypes.BobbleType.values().length - 1) + 1);

    public static void setFactory(Function<Level, ItemStack> f) {
        factory = f;
    }

    public static ItemStack randomBobblehead(Level level) {
        return factory.apply(level);
    }
}
