package com.hbm_m.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.hbm_m.entity.projectile.EntityBulletBaseMK4;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** MK4 uses its own segment collision and does not inherit vanilla Projectile. */
@Pseudo
@Mixin(targets="com.atsuishio.superbwarfare.entity.vehicle.utils.VehicleMotionUtils", remap=false)
public abstract class MixinSbwMotion {
    @Inject(method = "handleEntityObbCollision(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"), cancellable = true)
    private void hbm$skipBullet(VehicleEntity vehicle, Entity entity, CallbackInfo ci) {
        if (entity instanceof EntityBulletBaseMK4) ci.cancel();
    }
}
