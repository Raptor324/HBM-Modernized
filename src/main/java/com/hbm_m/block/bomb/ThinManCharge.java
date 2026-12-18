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
 * to the detonation.
 *
 * <p>The shares follow the mod's own recipes: reactor grade is crafted from two parts Pu-239 and one
 * part Pu-240, and plain plutonium separates into Pu-238 and reactor grade (6 of 9 nuggets).</p>
 *
 * <p><b>Why every charge is a gamble.</b> The real Thin Man was a plutonium gun: one piece fired into
 * another. Pu-240 fissions spontaneously and sends out neutrons all the time; if one arrives while the
 * gun is still closing the gap (around a millisecond), the chain reaction starts too early and the core
 * blows itself apart at a small fraction of its yield - a fizzle. Seaborg had warned that reactor-bred
 * plutonium would pick up Pu-240, Segre's group measured a spontaneous fission rate far too high for a
 * gun in spring 1944, and the design was dropped in July 1944 in favour of the Fat Man implosion.
 * When that stray neutron comes is pure chance, so a plutonium gun mostly fizzles but is never a sure
 * thing either way.</p>
 *
 * <p><b>How the dice work.</b> Every detonation first draws its own success chance as a whole percent,
 * then rolls against it, so no two detonations have the same odds and none is ever 0 or 100 %.</p>
 * <ul>
 *   <li>A charge of pure Pu-239 draws evenly from {@link #PU239_MIN_PERCENT} to
 *       {@link #PU239_MAX_PERCENT} %: on average 37.5 %, the best odds the Thin Man gets.</li>
 *   <li>Anything with more Pu-240 draws {@code 1 + 98 * u^k} with {@code u} uniform in [0, 1): it can land
 *       anywhere from 1 % to 99 %, but a larger {@code k} pushes most draws towards the bottom.
 *       {@code k} = {@link #BASE_SKEW} + {@link #SKEW_PER_SHARE} * share, and the average success is about
 *       {@code 1 + 98 / (k + 1)} percent: plain plutonium (22 % Pu-240, k = 7.2) 13 %, reactor grade
 *       (33 %, k = 9.6) 10 %, pure Pu-240 (k = 23.6) 5 %, with one draw in thirty still above 50 %.</li>
 * </ul>
 * <p>These are gameplay values: the Thin Man should mostly fizzle, but every charge stays a gamble.</p>
 */
public final class ThinManCharge {

    /** Pu-240 share counted for a Pu-239 billet. */
    public static final float PU239_SHARE = 0.01F;
    /** Success chance range of a pure Pu-239 charge, in percent. */
    public static final int PU239_MIN_PERCENT = 25;
    public static final int PU239_MAX_PERCENT = 50;
    /** Lowest and highest success chance any other charge can draw, in percent. */
    public static final int MIN_PERCENT = 1;
    public static final int MAX_PERCENT = 99;
    /** Skew of the draw for plutonium without any Pu-240. */
    public static final float BASE_SKEW = 2.56F;
    /** Extra skew per unit of Pu-240 share. */
    public static final float SKEW_PER_SHARE = 21F;

    private ThinManCharge() {}

    /** Pu-240 share (0..1) of a billet, or -1 if the bomb does not take the item. */
    public static float pu240Share(ItemStack stack) {
        if (isBillet(stack, ModMaterials.PLUTONIUM239)) return PU239_SHARE;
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

    /** True for a charge of nothing but Pu-239. */
    private static boolean isPurePu239(float share) {
        return share <= PU239_SHARE + 1.0E-4F;
    }

    /** How strongly the draw leans towards bad odds for this Pu-240 share. */
    public static float skew(float share) {
        return BASE_SKEW + SKEW_PER_SHARE * Math.max(0F, Math.min(1F, share));
    }

    /** Draws the success chance of one detonation, in whole percent. Server side only. */
    public static int drawSuccessPercent(float share, RandomSource random) {
        if (isPurePu239(share)) {
            return PU239_MIN_PERCENT + random.nextInt(PU239_MAX_PERCENT - PU239_MIN_PERCENT + 1);
        }
        double u = random.nextDouble();
        long percent = Math.round(MIN_PERCENT + (MAX_PERCENT - MIN_PERCENT) * Math.pow(u, skew(share)));
        return (int) Math.max(MIN_PERCENT, Math.min(MAX_PERCENT, percent));
    }

    /** Average chance (over all draws) that a charge with this Pu-240 share fizzles; for the GUI. */
    public static float fizzleChance(float share) {
        float averageSuccess = isPurePu239(share)
                ? (PU239_MIN_PERCENT + PU239_MAX_PERCENT) / 2F
                : MIN_PERCENT + (MAX_PERCENT - MIN_PERCENT) / (skew(share) + 1F);
        return 1F - averageSuccess / 100F;
    }

    /** Draws this detonation's odds, then rolls against them. Server side only. */
    public static boolean rollFizzle(float share, RandomSource random) {
        return random.nextInt(100) >= drawSuccessPercent(share, random);
    }

    /** Full yield sits halfway between Little Boy and Fat Man, whatever the config says. */
    public static int fullRadius() {
        ModClothConfig cfg = ModClothConfig.get();
        return Math.round((cfg.boyRadius + cfg.manRadius) / 2F);
    }
}
