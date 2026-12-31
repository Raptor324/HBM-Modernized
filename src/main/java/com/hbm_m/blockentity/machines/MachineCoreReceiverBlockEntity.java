package com.hbm_m.blockentity.machines;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.block.machines.MachineCoreReceiverBlock;
import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.interfaces.ILaserable;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.inventory.fluid.tank.FluidTank;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1:1 port of {@code TileEntityCoreReceiver} (1.7.10): the counterpart to the emitter.
 *
 * <p>It receives the laser beam and converts it into grid energy - <b>using the
 * factor {@value #HE_PER_SPK}</b>. That is the entire point of the setup: the emitter
 * turns 5000 energy units into one Spk, the core multiplies that, and here it is converted
 * back into grid energy. Without this factor, a fusion reactor would operate at a net loss.</p>
 *
 * <p><b>Front only.</b> If a beam hits it from the wrong side, it explodes -
 * the original explicitly states this, preventing a receiver from tapping sideways
 * into an existing beam path.</p>
 *
 * <p>Like the emitter, it also requires cryogel: 20 mB per tick while receiving energy. If the tank
 * runs dry, the block turns into flowing lava.</p>
 */
public class MachineCoreReceiverBlockEntity extends BaseMachineBlockEntity
        implements ILaserable, com.hbm_m.api.fluids.IFluidStandardReceiverMK2 {

    /** Original: {@code power = joules * 5000}. */
    public static final long HE_PER_SPK = 5000L;
    /** Original: {@code tank.setFill(tank.getFill() - 20)}. */
    public static final int COOLANT_PER_TICK_MB = 20;
    public static final int COOLANT_CAPACITY_MB = 64_000;

    /**
     * The original has no cap here - {@code getMaxPower()} simply returns the amount just
     * generated, making the receiver a pure pass-through. This port needs a fixed
     * storage upper limit; it is set high enough that it never triggers in normal gameplay.
     */
    public static final long MAX_POWER = 1_000_000_000_000L;

    private final FluidTank coolantTank = new FluidTank(ModFluids.CRYOGEL.getSource(), COOLANT_CAPACITY_MB);

    /** Original: {@code joules} - amount received this tick. */
    private long joules;

    public MachineCoreReceiverBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CORE_RECEIVER_BE.get(), pos, state, 4, MAX_POWER, 0L, MAX_POWER);
    }

    //? if forge {
    @Override
    public @org.jetbrains.annotations.NotNull <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(
            net.minecraftforge.common.capabilities.Capability<T> cap, @Nullable Direction side) {
        if (cap == net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER) {
            return coolantTank.getForgeFluidCapability().cast();
        }
        return super.getCapability(cap, side);
    }
    //?} elif neoforge {
    /*@Override
    public <T> com.hbm_m.platform.LazyCap<T> getHbmCapability(com.hbm_m.platform.HbmCap<T> cap, @org.jetbrains.annotations.Nullable net.minecraft.core.Direction side) {
        if (cap == com.hbm_m.platform.HbmCap.FLUID_HANDLER) {
            return com.hbm_m.platform.LazyCap.ofObj(coolantTank.getCapability()).cast();
        }
        return super.getHbmCapability(cap, side);
    }
    *///?}

    public FluidTank getCoolantTank() { return coolantTank; }
    public long getJoules()           { return joules; }

    /** 1:1-Port von {@code updateEntity}. */
    public static void tick(Level level, BlockPos pos, BlockState state, MachineCoreReceiverBlockEntity be) {
        if (level.isClientSide()) {
            return;
        }

        // A receiver only joins a duct network by subscribing to the pipes next to it.
        if (level.getGameTime() % 20 == 0) {
            for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.values()) {
                be.trySubscribe(be.coolantTank, level, pos.relative(dir), dir);
            }
        }
        be.ensureNetworkInitialized();

        // Original: power = joules * 5000, reset each tick instead of accumulated.
        be.setEnergyStored(Math.min(MAX_POWER, be.joules * HE_PER_SPK));

        if (be.joules > 0) {
            if (be.coolantTank.getFill() >= COOLANT_PER_TICK_MB) {
                be.coolantTank.setFill(be.coolantTank.getFill() - COOLANT_PER_TICK_MB);
            } else {
                level.setBlockAndUpdate(pos, Blocks.LAVA.defaultBlockState());
                return;
            }
        }

        be.joules = 0;
        // P6 sync gate: полный пакет только при реальном изменении видимого клиенту состояния
        // (бак, energy; joules здесь всегда уже 0) — вместо безусловного спама каждый тик.
        long sig = be.energy * 31L + be.joules;
        be.syncIfStateChanged(tankFingerprint(be.coolantTank), sig);
    }

    /** 64-битный фингерпринт танка (тип жидкости + заполнение) для sync-подписи. */
    private static long tankFingerprint(FluidTank tank) {
        net.minecraft.world.level.material.Fluid f = tank.getTankType();
        return (f == null ? 0L : f.hashCode()) * 31L + tank.getFill();
    }

    /**
     * 1:1 port of {@code addEnergy}: only beams from the front are accepted. Anything else
     * blows up the receiver.
     */
    @Override
    public boolean addLaserEnergy(Level level, BlockPos pos, long energy, Direction beamDirection) {

        Direction facing = getBlockState().getValue(MachineCoreReceiverBlock.FACING);

        if (beamDirection.getOpposite() == facing) {
            joules += energy;
            setChanged();
            return true;
        }

        level.destroyBlock(pos, false);
        level.explode(null, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, 2.5F,
                Level.ExplosionInteraction.BLOCK);
        return false;
    }

    // The tank used to be reachable only through a forge-gated getCapability override, so on
    // NeoForge no pipe could ever fill it. The mod's own MK2 interface works on both.
    @Override
    public com.hbm_m.inventory.fluid.tank.FluidTank[] getAllTanks() {
        return new com.hbm_m.inventory.fluid.tank.FluidTank[] { coolantTank };
    }

    @Override
    public com.hbm_m.inventory.fluid.tank.FluidTank[] getReceivingTanks() {
        return new com.hbm_m.inventory.fluid.tank.FluidTank[] { coolantTank };
    }

    @Override
    public boolean isLoaded() {
        return level != null && !isRemoved() && level.isLoaded(worldPosition);
    }

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        coolantTank.writeToNBT(tag, "coolant");
        tag.putLong("joules", joules);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        coolantTank.readFromNBT(tag, "coolant");
        joules = tag.getLong("joules");
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.hbm_m.core_receiver");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return com.hbm_m.inventory.menu.MachineCoreReceiverMenu.create(id, inv, this);
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.hbm_m.core_receiver");
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        return false;
    }
}
