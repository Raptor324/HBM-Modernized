package com.hbm_m.mixin;

//? if neoforge && <26.1 {
/*import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import java.util.List;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(targets = "net.minecraft.world.level.levelgen.SurfaceRules$SequenceRule")
public abstract class SurfaceListMixin {
    @Shadow @Final private List<net.minecraft.world.level.levelgen.SurfaceRules.SurfaceRule> rules;

    @WrapMethod(method = "tryApply", require = 1)
    private BlockState hbm$indexed(int x, int y, int z, Operation<BlockState> original) {
        if (!(rules instanceof com.google.common.collect.ImmutableList<?>))
            return original.call(x,y,z);
        for (int i = 0, size = rules.size(); i < size; i++) {
            BlockState result = rules.get(i).tryApply(x,y,z);
            if (result != null) return result;
        }
        return null;
    }
}
*///?}
