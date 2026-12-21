package com.hbm_m.mixin.client;

import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.atsuishio.superbwarfare.entity.vehicle.TurretWreckEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import com.hbm_m.client.compat.sbw.Brdm2NucleusRenderer;

@Pseudo
@Mixin(targets="com.atsuishio.superbwarfare.client.renderer.entity.TurretWreckRenderer", remap=false)
public abstract class MixinSbwWreck {
    @Inject(require = 0, method = "renderWreck(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/atsuishio/superbwarfare/entity/vehicle/TurretWreckEntity;Lnet/minecraft/client/renderer/MultiBufferSource;FII)V",
            at = @At("HEAD"), cancellable = true)
    private void hbm$wreck(PoseStack ps, TurretWreckEntity wreck, MultiBufferSource buffers,
                           float partial, int light, int overlay, CallbackInfo ci) {
        if ("hbm_m:brdm_2".equals(wreck.getVehicleName())) {
            Brdm2NucleusRenderer.wreck(ps, buffers, light, wreck.getXRot());
            ci.cancel();
        }
    }
}
