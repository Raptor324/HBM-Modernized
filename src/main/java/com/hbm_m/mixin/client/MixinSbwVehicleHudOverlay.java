package com.hbm_m.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.hbm_m.compat.sbw.SbwCompat;

/**
 * Lifts SuperbWarfare's bottom-left passenger/seat list when riding the BRDM-2 so it
 * never overlaps the fuel label or overheat/low-fuel warning above the yellow fuel bar.
 */
@Pseudo
@Mixin(targets = "com.atsuishio.superbwarfare.client.overlay.VehicleHudOverlay", remap = false)
public class MixinSbwVehicleHudOverlay {

    @ModifyVariable(require = 0, method = "renderPassengerInfo(Lnet/minecraft/client/gui/GuiGraphics;Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;II)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 1, remap = false)
    private int hbm$liftPassengerList(int h) {
        int lift = SbwCompat.getBrdmPassengerHudLift();
        return lift > 0 ? h - lift : h;
    }
}
