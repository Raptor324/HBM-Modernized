package com.hbm_m.mixin;

import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.hbm_m.compat.sbw.SbwTrace;
//? if <1.21.1 {
import net.minecraftforge.event.entity.living.*;
//?} else {
/*import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
*///?}

@Pseudo
@Mixin(targets="com.atsuishio.superbwarfare.event.LivingEventHandler", remap=false)
public abstract class MixinSbwCrew {
    @Inject(method="onEntityAttacked", at=@At("HEAD"), cancellable=true)
    //? if <1.21.1 {
    private void hbm$attack(LivingAttackEvent e, CallbackInfo ci) {
    //?} else {
    /*private void hbm$attack(LivingIncomingDamageEvent e, CallbackInfo ci) {
    *///?}
        if (SbwTrace.allowed(e.getEntity(), e.getSource())) ci.cancel();
    }

    @Inject(method="handleVehicleHurt", at=@At("HEAD"), cancellable=true)
    //? if <1.21.1 {
    private void hbm$hurt(LivingHurtEvent e, CallbackInfo ci) {
    //?} else {
    /*private void hbm$hurt(LivingIncomingDamageEvent e, CallbackInfo ci) {
    *///?}
        if (SbwTrace.allowed(e.getEntity(), e.getSource())) ci.cancel();
    }
}
