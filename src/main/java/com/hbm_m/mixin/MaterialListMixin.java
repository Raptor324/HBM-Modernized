package com.hbm_m.mixin;

//? if neoforge && <26.1 {
/*import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import java.util.List;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(targets = "net.minecraft.world.level.levelgen.material.MaterialRuleList")
public abstract class MaterialListMixin {
    @Shadow @Final private List<net.minecraft.world.level.levelgen.NoiseChunk.BlockStateFiller> materialRuleList;

    @WrapMethod(method = "calculate", require = 1)
    private BlockState hbm$indexed(net.minecraft.world.level.levelgen.DensityFunction.FunctionContext ctx, Operation<BlockState> original) {
        if (!(materialRuleList instanceof com.google.common.collect.ImmutableList<?>))
            return original.call(ctx);
        for (int i = 0, size = materialRuleList.size(); i < size; i++) {
            BlockState result = materialRuleList.get(i).calculate(ctx);
            if (result != null) return result;
        }
        return null;
    }
}
*///?}
