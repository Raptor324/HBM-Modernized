package com.hbm_m.item.machine;

import com.hbm_m.item.ModItems;
import com.hbm_m.item.machine.ItemPileRodMK2.EnumPileRod;

import net.minecraft.world.item.Item;

/**
 * Lookup table for the Chicago Pile fuel rods.
 *
 * <p>In the original, these are nine metadata variants of <b>one</b> item, and {@code turnsInto}
 * simply points to the next metadata index. This port registers nine separate items, so
 * this mapping is needed to retrieve the item from the enum.</p>
 */
public final class ModPileRods {

    private ModPileRods() {}

    public static Item of(EnumPileRod rod) {
        return switch (rod) {
            case RA226BE -> ModItems.PILE_ROD_RA226BE.get();
            case PO210BE -> ModItems.PILE_ROD_PO210BE.get();
            case ZR      -> ModItems.PILE_ROD_ZR.get();
            case NU      -> ModItems.PILE_ROD_NU.get();
            case PU239   -> ModItems.PILE_ROD_MK2_PU239.get();
            case RGP     -> ModItems.PILE_ROD_RGP.get();
            case WASTE   -> ModItems.PILE_ROD_WASTE.get();
            case THORIUM -> ModItems.PILE_ROD_THORIUM.get();
            case THORIUM_FUEL -> ModItems.PILE_ROD_THORIUM_FUEL.get();
        };
    }
}
