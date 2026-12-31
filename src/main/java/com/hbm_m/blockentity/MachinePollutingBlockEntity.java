package com.hbm_m.blockentity;

import com.hbm_m.api.fluids.IFluidStandardSenderMK2;
import com.hbm_m.inventory.fluid.tank.FluidTank;
import com.hbm_m.inventory.fluid.trait.FluidTrait.FluidReleaseType;
import com.hbm_m.inventory.fluid.trait.PollutionType;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 1:1 port of {@code com.hbm.tileentity.TileEntityMachinePolluting} (1.7.10): base for all
 * machines that do not vent their exhaust straight into the world, but first fill three smoke
 * tanks and push it into the pipe network from there.
 *
 * <p>The actual tank logic lives in {@link SmokeTankSet} - as a separate class because not every
 * smoking machine in the port fits under this base (see comment there).</p>
 */
public abstract class MachinePollutingBlockEntity extends BaseMachineBlockEntity
        implements IFluidStandardSenderMK2 {

    protected final SmokeTankSet smokeTanks;

    protected final FluidTank smoke;
    protected final FluidTank smokeLeaded;
    protected final FluidTank smokePoison;

    protected MachinePollutingBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state,
                                          int inventorySize, long capacity, long maxReceive, long maxExtract,
                                          int smokeBuffer) {
        super(type, pos, state, inventorySize, capacity, maxReceive, maxExtract);
        this.smokeTanks = new SmokeTankSet(smokeBuffer);
        this.smoke = smokeTanks.smoke;
        this.smokeLeaded = smokeTanks.smokeLeaded;
        this.smokePoison = smokeTanks.smokePoison;
    }

    // ═══════════════════════════════ Ausstoss ═══════════════════════════════

    /** Original: {@code pollute(PollutionType, float)}. */
    public void pollute(PollutionType type, float amount) {
        smokeTanks.pollute(level, worldPosition, type, amount);
    }

    /** Original: {@code pollute(FluidType, FluidReleaseType, float)}. */
    public void pollute(Fluid fluid, FluidReleaseType release, float amount) {
        smokeTanks.pollute(level, worldPosition, fluid, release, amount);
    }

    // ═══════════════════════════ Output to network ═══════════════════════════

    /** Original: {@code sendSmoke} - offers each filled smoke tank in the given direction. */
    public void sendSmoke(Level level, BlockPos pipePos, Direction dirFromMeToPipe) {
        for (FluidTank tank : getSmokeTanks()) {
            if (tank.getFill() > 0) {
                tryProvide(tank, level, pipePos, dirFromMeToPipe);
            }
        }
    }

    /** Offers smoke in all six directions - the usual call in the machine tick. */
    public void sendSmokeAllDirections() {
        if (level == null || level.isClientSide()) return;

        for (Direction dir : Direction.values()) {
            sendSmoke(level, worldPosition.relative(dir), dir);
        }
    }

    public FluidTank[] getSmokeTanks() {
        return smokeTanks.tanks();
    }

    @Override
    public FluidTank[] getSendingTanks() {
        return getSmokeTanks();
    }

    /**
     * Default for machines without their own fluid tanks. Machines that have some must override
     * and include the smoke tanks - otherwise they are invisible to the network.
     */
    @Override
    public FluidTank[] getAllTanks() {
        return getSmokeTanks();
    }

    @Override
    public boolean isLoaded() {
        return level != null && !isRemoved() && level.isLoaded(worldPosition);
    }

    // ═══════════════════════════════ NBT ═══════════════════════════════

    @Override
    protected void writeNbtData(@NotNull CompoundTag tag, @Nullable net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        smokeTanks.writeToNBT(tag);
    }

    @Override
    protected void readNbtData(@NotNull CompoundTag tag, @Nullable net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        smokeTanks.readFromNBT(tag);
    }
}
