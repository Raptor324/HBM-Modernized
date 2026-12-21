package com.hbm_m.client.compat.curios;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import com.hbm_m.compat.curios.CuriosCompat;

/**
 * Client entry point for Curios face-slot mask integration, used by
 * {@link com.hbm_m.client.render.GasMaskLayer} and
 * {@link com.hbm_m.client.overlay.OverlayGasMask}.
 * Safe to call when Curios is absent (returns {@link ItemStack#EMPTY}).
 */
public final class CuriosClientCompat {

    private CuriosClientCompat() {
    }

    public static ItemStack getFaceMask(LivingEntity entity) {
        return CuriosCompat.getFaceMask(entity);
    }
}
