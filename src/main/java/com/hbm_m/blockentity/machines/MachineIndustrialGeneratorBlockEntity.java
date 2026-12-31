package com.hbm_m.blockentity.machines;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.api.fluids.IFluidStandardReceiverMK2;
import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.fluid.tank.FluidTank;
import com.hbm_m.inventory.menu.MachineIndustrialGeneratorMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;

/**
 * Industrial Generator - port of {@code TileEntityMachineIGenerator} (1.7.10 original). In the
 * original, all of {@code updateEntity()} is commented out and the tooltip is an inside joke
 * ("In memory of all that we have lost") - the block was effectively dead/non-functional in the
 * original. By explicit request, the COMMENTED-OUT original logic (solid fuel + liquid fuel +
 * water/lubricant multipliers) is implemented here as working behavior, 1:1 following the formula
 * left in the source (never active):
 * {@code output = baseRate * genMult}, {@code genMult = 0.5 + (water present ? 0.5 : 0) +
 * (lubricant present ? 0.25 : 0)}.
 * <p>
 * <p><b>Warning, special case:</b> in the original, this machine's entire logic is
 * <b>commented out</b> ({@code TileEntityMachineIGenerator.updateEntity}, lines 87 to 210) - it
 * simply does nothing there. Thus there is no live reference to verify 1:1 against; what is
 * implemented here is a working version using the values left commented out in the original.</p>
 *
 * <p>Omitted from the commented-out reference: the spin model ({@code spin}), the ten RTG
 * slots with factor {@code rtgHeatMult = 0.15}, and per-fuel burn bonuses ({@code coal *1.1},
 * {@code solid_fuel_presto *1.1}, etc.). Anyone wanting to add those will find the numbers there -
 * though doing so does not replicate any live original behavior because none exists.
 */
public class MachineIndustrialGeneratorBlockEntity extends BaseMachineBlockEntity implements IFluidStandardReceiverMK2, com.hbm_m.interfaces.IEnergyModeHolder {

    public static final int SLOT_BATTERY = 0;
    private static final int FUEL_SLOT_START = 1;
    private static final int FUEL_SLOT_COUNT = 4;
    private static final int SLOT_COUNT = 5;

    private static final long MAX_POWER = 1_000_000L;
    private static final long BASE_RATE = 100L;
    private static final int LIQUID_FUEL_PER_TICK_MB = 10;
    private static final int TANK_CAPACITY_WATER = 16_000;
    private static final int TANK_CAPACITY_LUBRICANT = 4_000;
    private static final int TANK_CAPACITY_FUEL = 16_000;

    private final FluidTank waterTank = new FluidTank(TANK_CAPACITY_WATER);
    private final FluidTank lubricantTank = new FluidTank(TANK_CAPACITY_LUBRICANT);
    private final FluidTank fuelTank = new FluidTank(TANK_CAPACITY_FUEL);

    private int burnTime = 0;
    private int maxBurnTime = 1;

    public MachineIndustrialGeneratorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.INDUSTRIAL_GENERATOR_BE.get(), pos, state, SLOT_COUNT, MAX_POWER, 0L, MAX_POWER);
    }

    //? if forge {
    @Override
    public @org.jetbrains.annotations.NotNull <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(
            net.minecraftforge.common.capabilities.Capability<T> cap, @Nullable Direction side) {
        if (cap == net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER) {
            return fuelTank.getForgeFluidCapability().cast();
        }
        return super.getCapability(cap, side);
    }
    //?} elif neoforge {
    /*@Override
    public <T> com.hbm_m.platform.LazyCap<T> getHbmCapability(com.hbm_m.platform.HbmCap<T> cap, @org.jetbrains.annotations.Nullable net.minecraft.core.Direction side) {
        if (cap == com.hbm_m.platform.HbmCap.FLUID_HANDLER) {
            return com.hbm_m.platform.LazyCap.ofObj(fuelTank.getCapability()).cast();
        }
        return super.getHbmCapability(cap, side);
    }
    *///?}

    public static void tick(Level level, BlockPos pos, BlockState state, MachineIndustrialGeneratorBlockEntity be) {
        if (level.isClientSide()) return;
        be.serverTick(level, pos);
    }

    private void serverTick(Level level, BlockPos pos) {
        chargeItemInSlot(SLOT_BATTERY);

        if (level.getGameTime() % 20 == 0) {
            for (Direction dir : Direction.values()) {
                trySubscribe(waterTank, level, pos.relative(dir), dir);
                trySubscribe(lubricantTank, level, pos.relative(dir), dir);
                trySubscribe(fuelTank, level, pos.relative(dir), dir);
            }
        }
        if (burnTime <= 0) {
            tryConsumeSolidFuel();
        }

        double genMult = 0.5D
                + (waterTank.getFill() > 0 ? 0.5D : 0.0D)
                + (lubricantTank.getFill() > 0 ? 0.25D : 0.0D);

        boolean burningSolid = burnTime > 0;
        boolean burningLiquid = !burningSolid && fuelTank.getFill() >= LIQUID_FUEL_PER_TICK_MB;

        if (burningSolid || burningLiquid) {
            long output = (long) (BASE_RATE * genMult);
            if (getEnergyStored() < getMaxEnergyStored()) {
                setEnergyStored(Math.min(getMaxEnergyStored(), getEnergyStored() + output));

            }

            if (burningSolid) {
                burnTime--;
            } else {
                fuelTank.drainMb(LIQUID_FUEL_PER_TICK_MB);
            }
        }

        // P6: пакет клиенту только при изменении состояния (энергия, горение, топливо, вода, смазка)
        syncIfStateChanged(getEnergyStored(),
                ((burnTime * 31L + maxBurnTime) * 31L + fp(fuelTank)) * 31L + fp(waterTank) * 31L + fp(lubricantTank));
    }

    /** Подпись бака: тип жидкости + уровень заполнения. */
    private static long fp(FluidTank tank) {
        return tank.getTankType().hashCode() * 31L + tank.getFill();
    }

    private void tryConsumeSolidFuel() {
        for (int i = 0; i < FUEL_SLOT_COUNT; i++) {
            ItemStack stack = inventory.getStackInSlot(FUEL_SLOT_START + i);
            if (stack.isEmpty()) continue;
            int burnValue = AbstractFurnaceBlockEntity.getFuel().getOrDefault(stack.getItem(), 0);
            if (burnValue <= 0) continue;

            stack.shrink(1);
            maxBurnTime = burnValue;
            burnTime = burnValue;
            return;
        }
    }

    // ==================== IFluidUserMK2 / MK2-Netz ====================

    @Override
    public FluidTank[] getAllTanks() {
        return new FluidTank[] { waterTank, lubricantTank, fuelTank };
    }

    @Override
    public FluidTank[] getReceivingTanks() {
        return new FluidTank[] { waterTank, lubricantTank, fuelTank };
    }

    @Override
    public boolean isLoaded() {
        return level != null && !isRemoved() && level.isLoaded(worldPosition);
    }

    @Override
    public boolean canConnect(Fluid fluid, Direction fromDir) {
        return fromDir != null;
    }

    // ==================== NBT ====================

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        // BaseMachineBlockEntity stores the inventory and the energy here; without the super call
        // both were dropped on every save, so the machine came back empty and discharged.
        super.writeNbtData(tag, registries);
        tag.putInt("burn_time", burnTime);
        tag.putInt("max_burn_time", maxBurnTime);
        waterTank.writeToNBT(tag, "tank_water");
        lubricantTank.writeToNBT(tag, "tank_lubricant");
        fuelTank.writeToNBT(tag, "tank_fuel");
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        burnTime = tag.getInt("burn_time");
        maxBurnTime = tag.contains("max_burn_time") ? Math.max(1, tag.getInt("max_burn_time")) : 1;
        waterTank.readFromNBT(tag, "tank_water");
        lubricantTank.readFromNBT(tag, "tank_lubricant");
        fuelTank.readFromNBT(tag, "tank_fuel");
    }

    // ==================== GETTERS / MENU ====================

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.hbm_m.industrial_generator");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    @Override
    public int getCurrentMode() {
        return 2; // OUTPUT only, so the energy network treats this as a generator.
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (slot == SLOT_BATTERY) return isEnergyReceiverItem(stack);
        if (slot >= FUEL_SLOT_START && slot < FUEL_SLOT_START + FUEL_SLOT_COUNT) {
            return AbstractFurnaceBlockEntity.getFuel().getOrDefault(stack.getItem(), 0) > 0;
        }
        return false;
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new MachineIndustrialGeneratorMenu(containerId, playerInventory, this);
    }

    public FluidTank getWaterTank() { return waterTank; }
    public FluidTank getLubricantTank() { return lubricantTank; }
    public FluidTank getFuelTank() { return fuelTank; }

    public int getBurnTimeScaled(int scale) {
        return maxBurnTime <= 0 ? 0 : (burnTime * scale) / maxBurnTime;
    }

    public boolean isActive() {
        return burnTime > 0 || fuelTank.getFill() >= LIQUID_FUEL_PER_TICK_MB;
    }
}
