package com.hbm_m.blockentity.machines;

import com.hbm_m.platform.LazyCap;
import net.minecraft.core.Direction;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;

/** Unsided multiblock access delegates to the same handlers as the two physical ports. */
final class TurbineFluidHandler implements IFluidHandler {
    private final IFluidHandler input;
    private final IFluidHandler output;
    private final LazyCap<IFluidHandler> inlet;
    private final LazyCap<IFluidHandler> outlet;

    TurbineFluidHandler(IFluidHandler input, IFluidHandler output) {
        this.input = input;
        this.output = output;
        inlet = LazyCap.of(() -> input);
        outlet = LazyCap.of(() -> output);
    }

    LazyCap<IFluidHandler> port(Direction side) {
        return side == Direction.UP ? outlet : inlet;
    }

    void invalidate() {
        inlet.invalidate();
        outlet.invalidate();
    }

    @Override public int getTanks() { return 2; }
    @Override public FluidStack getFluidInTank(int tank) {
        return tank == 0 ? input.getFluidInTank(0) : tank == 1 ? output.getFluidInTank(0) : FluidStack.EMPTY;
    }
    @Override public int getTankCapacity(int tank) {
        return tank == 0 ? input.getTankCapacity(0) : tank == 1 ? output.getTankCapacity(0) : 0;
    }
    @Override public boolean isFluidValid(int tank, FluidStack stack) {
        return tank == 0 && input.isFluidValid(0, stack);
    }
    @Override public int fill(FluidStack stack, FluidAction action) { return input.fill(stack, action); }
    @Override public FluidStack drain(FluidStack stack, FluidAction action) { return output.drain(stack, action); }
    @Override public FluidStack drain(int amount, FluidAction action) { return output.drain(amount, action); }
}
