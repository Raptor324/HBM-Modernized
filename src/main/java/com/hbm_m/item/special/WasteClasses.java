package com.hbm_m.item.special;

import java.util.List;

import com.hbm_m.item.PartTabMetaItems;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 1:1 port of both {@code WasteClass} tables from {@code ItemWasteLong} and
 * {@code ItemWasteShort} (1.7.10).
 *
 * <p>The waste class identifies which fuel a piece of waste originates from - and thus how much
 * liquid and gaseous waste is produced during decay in a storage drum. That is the actual
 * reason why all the waste varieties are tracked separately: thorium waste releases
 * practically nothing on decay, whereas plutonium-241 and above each release a full bucket of gas. A
 * drum storage setup is therefore designed not generically, but around the dirtiest fuel you plan to
 * run.</p>
 *
 * <p>Where the original stores the class in item metadata, this port has already expanded them into
 * separate items ({@link PartTabMetaItems}, groups {@code nw_long}, {@code nw_short}, and
 * the corresponding {@code _dep} groups). The order of these groups matches the exact
 * order of the enum values here - list index {@code i} is class {@code i}.</p>
 */
public final class WasteClasses {

    private WasteClasses() {}

    /** 1:1 aus {@code ItemWasteLong.WasteClass}. */
    public enum Long {
        URANIUM235("Uranium-235", 0, 0),
        URANIUM233("Uranium-233", 0, 50),
        NEPTUNIUM("Neptunium-237", 0, 100),
        THORIUM("Thorium-232", 0, 0),
        SCHRABIDIUM("Schrabidium-326", 0, 250);

        public final String label;
        /** Liquid waste per decay, in millibuckets. */
        public final int liquid;
        /** Gaseous waste per decay, in millibuckets. */
        public final int gas;

        Long(String label, int liquid, int gas) {
            this.label = label;
            this.liquid = liquid;
            this.gas = gas;
        }
    }

    /** 1:1 aus {@code ItemWasteShort.WasteClass}. */
    public enum Short {
        URANIUM235("Uranium-235", 0, 100),
        URANIUM233("Uranium-233", 50, 100),
        NEPTUNIUM("Neptunium-237", 150, 500),
        PLUTONIUM239("Plutonium-239", 250, 1000),
        PLUTONIUM240("Plutonium-240", 350, 1000),
        PLUTONIUM241("Plutonium-241", 500, 1000),
        AMERICIUM242("Americium-242", 750, 1000),
        SCHRABIDIUM("Schrabidium-326", 1000, 1000);

        public final String label;
        public final int liquid;
        public final int gas;

        Short(String label, int liquid, int gas) {
            this.label = label;
            this.liquid = liquid;
            this.gas = gas;
        }
    }

    /**
     * A decay path: which group decays into which, how much is produced, and how often it
     * happens.
     *
     * @param fresh   the fresh waste group
     * @param spent   the depleted waste group, same list index
     * @param liquid  liquid per class, in millibuckets
     * @param gas     gas per class, in millibuckets
     */
    public record DecayPath(String fresh, String spent, int[] liquid, int[] gas, boolean tiny) {

        /**
         * The list index of the stack in this group, or {@code -1} if it does not belong to it.
         */
        public int indexOf(ItemStack stack) {
            List<Item> items = PartTabMetaItems.group(fresh);
            for (int i = 0; i < items.size(); i++) {
                if (items.get(i) == stack.getItem()) return i;
            }
            return -1;
        }

        /** The depleted counterpart at list index {@code index}. */
        public ItemStack spentStack(int index) {
            List<Item> items = PartTabMetaItems.group(spent);
            return index < items.size() ? new ItemStack(items.get(index)) : ItemStack.EMPTY;
        }

        /** Original: small chunks yield one tenth. */
        public int liquidAt(int index) {
            int base = index < liquid.length ? liquid[index] : 0;
            return tiny ? base / 10 : base;
        }

        public int gasAt(int index) {
            int base = index < gas.length ? gas[index] : 0;
            return tiny ? base / 10 : base;
        }
    }

    private static int[] liquids(Long[] classes) {
        int[] out = new int[classes.length];
        for (int i = 0; i < classes.length; i++) out[i] = classes[i].liquid;
        return out;
    }

    private static int[] gases(Long[] classes) {
        int[] out = new int[classes.length];
        for (int i = 0; i < classes.length; i++) out[i] = classes[i].gas;
        return out;
    }

    private static int[] liquids(Short[] classes) {
        int[] out = new int[classes.length];
        for (int i = 0; i < classes.length; i++) out[i] = classes[i].liquid;
        return out;
    }

    private static int[] gases(Short[] classes) {
        int[] out = new int[classes.length];
        for (int i = 0; i < classes.length; i++) out[i] = classes[i].gas;
        return out;
    }

    /** The four decay paths of the storage drum, 1:1 in the original's order. */
    public static final List<DecayPath> LONG_PATHS = List.of(
            new DecayPath("nw_long", "nw_long_dep",
                    liquids(Long.values()), gases(Long.values()), false),
            new DecayPath("nw_long_tiny", "nw_long_dep_tiny",
                    liquids(Long.values()), gases(Long.values()), true));

    public static final List<DecayPath> SHORT_PATHS = List.of(
            new DecayPath("nw_short", "nw_short_dep",
                    liquids(Short.values()), gases(Short.values()), false),
            new DecayPath("nw_short_tiny", "nw_short_dep_tiny",
                    liquids(Short.values()), gases(Short.values()), true));
}
