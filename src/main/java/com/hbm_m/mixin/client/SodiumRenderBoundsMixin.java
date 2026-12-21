package com.hbm_m.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import com.hbm_m.client.render.NucleusDispatcherBypass;
import com.hbm_m.client.render.RenderBoundsCache;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

/** Embeddium 0.3.31 uses invokevirtual on BlockEntity in both culling loops.
 * Older forks can call the Forge extension interface instead. */
@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer", remap = false)
public class SodiumRenderBoundsMixin {

    // The public renderBlockEntities overload delegates to the private culling loop.
    @WrapOperation(method = {"renderBlockEntities*", "renderGlobalBlockEntities"},
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/entity/BlockEntity;getRenderBoundingBox()Lnet/minecraft/world/phys/AABB;"),
            remap = false, require = 0)
    private AABB hbm$cachedRenderBounds(BlockEntity be, Operation<AABB> original) {
        return NucleusDispatcherBypass.isManagedType(be.getType()) ? RenderBoundsCache.get(be) : original.call(be);
    }

    @WrapOperation(method = "renderBlockEntities*",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraftforge/common/extensions/IForgeBlockEntity;getRenderBoundingBox()Lnet/minecraft/world/phys/AABB;"),
            remap = false, require = 0)
    private AABB hbm$cachedInterfaceBounds(@Coerce Object receiver, Operation<AABB> original) {
        return receiver instanceof BlockEntity be && NucleusDispatcherBypass.isManagedType(be.getType())
                ? RenderBoundsCache.get(be) : original.call(receiver);
    }
}
