package com.hbm_m.block.bomb;

import java.util.List;

import com.hbm_m.config.ModClothConfig;
import com.hbm_m.item.material.MaterialShape;
import com.hbm_m.item.material.ModMaterialItems;
import com.hbm_m.item.material.ModMaterials;

import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

/**
 * Game rules of the Thin Man: how much Pu-240 each plutonium billet counts for, and what that does
 * to the detonation. Gameplay numbers only.
 *
 * <p>The shares follow the mod's own recipes: reactor grade is crafted from two parts Pu-239 and one
 * part Pu-240, and plain plutonium separates into Pu-238 and reactor grade (6 of 9 nuggets).</p>
 */
public final class ThinManCharge {

    /** Up to this share the bomb always works. */
    public static final float SAFE_SHARE = 0.07F;
    /** From this share on it always fizzles; in between the odds rise linearly. */
    public static final float FIZZLE_SHARE = 0.20F;

    private ThinManCharge() {}

    /** Pu-240 share (0..1) of a billet, or -1 if the bomb does not take the item. */
    public static float pu240Share(ItemStack stack) {
        if (isBillet(stack, ModMaterials.PLUTONIUM239)) return 0.01F;
        if (isBillet(stack, ModMaterials.PLUTONIUM)) return 2F / 9F;
        if (isBillet(stack, ModMaterials.PU_MIX)) return 1F / 3F;
        if (isBillet(stack, ModMaterials.PLUTONIUM240)) return 1F;
        return -1F;
    }

    private static boolean isBillet(ItemStack stack, ModMaterials material) {
        var item = ModMaterialItems.item(material, MaterialShape.BILLET);
        return item != null && stack.is(item);
    }

    /** Average Pu-240 share of the plutonium in {@code stacks}; -1 if there is none. */
    public static float averageShare(List<ItemStack> stacks) {
        float sum = 0F;
        int count = 0;
        for (ItemStack stack : stacks) {
            float share = pu240Share(stack);
            if (share < 0F) continue;
            sum += share;
            count++;
        }
        return count == 0 ? -1F : sum / count;
    }

    /** Probability (0..1) that a charge with this Pu-240 share fizzles. */
    public static float fizzleChance(float share) {
        if (share <= SAFE_SHARE) return 0F;
        if (share >= FIZZLE_SHARE) return 1F;
        return (share - SAFE_SHARE) / (FIZZLE_SHARE - SAFE_SHARE);
    }

    /** Server side only. */
    public static boolean rollFizzle(float share, RandomSource random) {
        return random.nextFloat() < fizzleChance(share);
    }

    /** Full yield sits halfway between Little Boy and Fat Man, whatever the config says. */
    public static int fullRadius() {
        ModClothConfig cfg = ModClothConfig.get();
        return Math.round((cfg.boyRadius + cfg.manRadius) / 2F);
    }
}
