package com.hbm_m.blockentity.machines;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.hbm_m.api.fluids.IFluidStandardReceiverMK2;
import com.hbm_m.api.fluids.IFluidStandardSenderMK2;
import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.interfaces.IEnergyModeHolder;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.inventory.fluid.tank.FluidTank;
import com.hbm_m.inventory.fluid.FluidType;
import com.hbm_m.inventory.fluid.trait.FT_Coolable;
import com.hbm_m.inventory.fluid.trait.FT_Coolable.CoolingType;
import com.hbm_m.sound.ClientSoundBootstrap;
import com.hbm_m.sound.ModSounds;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import com.hbm_m.platform.HbmCap;
import com.hbm_m.platform.LazyCap;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;

/**
 * Industrial Turbine BlockEntity - converts steam to energy (HE).
 * No inventory/GUI - steam arrives exclusively via pipes at the UNIVERSAL_CONNECTOR
 * phantom blocks of the multiblock structure (same principle as Chungus).
 *
 * Steam throughput, output fluid, and energy come from the respective steam's
 * {@code FT_Coolable} trait, as in the original ({@code TileEntityTurbineBase}). Thus the output is
 * the next lower tier, not always spent steam - enabling a cascade: ultra-dense steam to
 * super-dense steam to dense steam to steam to spent steam. The ratios come from there as well
 * (steam converts 100 mB to 1 mB spent steam, the hotter tiers 1 to 10).
 * <p>
 * Consumption per tick: 20% of tank contents ({@code consumptionPercent}), efficiency 1.0.
 * <p>
 * <p><b>The lever</b> cycles the steam tier as in the original - and because this turbine has
 * {@code doesResizeCompressor() == true}, <b>the tanks shrink to one-tenth each step</b>.
 * This is not a side effect, it is the whole point: hotter steam carries much more energy per
 * millibucket, so less volume is needed. When resetting back to regular steam, the tanks
 * expand 1000x again.</p>
 *
 * <p>Switching is only allowed when idle.</p>
 */
@SuppressWarnings("UnstableApiUsage")
public class MachineIndustrialTurbineBlockEntity extends BaseMachineBlockEntity
        implements IEnergyModeHolder, IFluidStandardReceiverMK2, IFluidStandardSenderMK2,
        com.hbm_m.api.redstoneoverradio.IRORValueProvider {

    // Original TileEntityTurbineBase: no storage, powerBuffer is this tick's output
    private static final long ENERGY_CAPACITY = 0L;
    private static final long ENERGY_EXTRACT_RATE = Long.MAX_VALUE;
    /** Original {@code inputTankSize} / {@code outputTankSize}. */
    private static final int STEAM_CAPACITY = 750_000;
    private static final int SPENT_STEAM_CAPACITY = 3_000_000;

    // Conversion constants
    private static final double CONSUMPTION_PERCENT = 0.2D; // Fraction of tank contents consumed per tick
    /** Original: {@code TileEntityMachineIndustrialTurbine.efficiency = 1D}. */
    private static final double EFFICIENCY = 1.0D;

    // Original flywheel: FLYWHEEL_MAX_ENERGY = 0.5e8 ("aka flywheel mass")
    private static final double FLYWHEEL_MAX_ENERGY = 0.5e8;
    private double spin = 0.0;
    private long flywheelEnergy = 0L;
    private long maxPower = 0L;
    public long lastPowerTarget = 0L;
    public long powerBuffer = 0L;
    public float rotor;
    public float lastRotor;

    // Fluid tanks
    private final FluidTank steamTank;
    private final FluidTank spentSteamTank;

    private TurbineFluidHandler ports;


    private boolean isActive = false;
    private float anim = 0.0F;
    private float prevAnim = 0.0F;

    public MachineIndustrialTurbineBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.INDUSTRIAL_TURBINE_BE.get(), pos, state,
              0, ENERGY_CAPACITY, 0L, ENERGY_EXTRACT_RATE);

        // Configured to normal steam by default (just like spentSteamTank to SPENTSTEAM) so the
        // fluid network recognizes the tank immediately rather than only after the first manual fill
        // (UniversalMachinePartBlockEntity#collectControllerFluidTypes ignores untyped tanks).
        this.steamTank = new FluidTank(ModFluids.STEAM.getSource(), STEAM_CAPACITY);
        this.spentSteamTank = new FluidTank(ModFluids.SPENTSTEAM.getSource(), SPENT_STEAM_CAPACITY);

    }

    public static void tick(Level level, BlockPos pos, BlockState state, MachineIndustrialTurbineBlockEntity be) {
        be.prevAnim = be.anim;

        if (level.isClientSide()) {
            // Original onClientTick: rotational speed from flywheel
            be.lastRotor = be.rotor;
            float speed = be.spin >= 0.5 ? 30 : (float) (Math.pow(be.spin * 2, 0.5) * 30);
            be.rotor += speed;
            if (be.rotor >= 360) {
                be.lastRotor -= 360;
                be.rotor -= 360;
            }
            ClientSoundBootstrap.updateSound(be, be.spin > 0.001D,
                    () -> be.createLoopingSoundReflect(ModSounds.LARGE_TURBINE.get()));
            return;
        }

        be.ensureNetworkInitialized();

        be.processTurbine();

        // Push energy to network
        if (be.energy > 0 && level.getGameTime() % 10L == 0L) {
            be.updateEnergyDelta(be.getEnergyStored());
        }
    }

    /**
     * 1:1 port of {@code onLeverPull} with {@code doesResizeCompressor() == true}: advances to the
     * next steam tier and scales tank capacities accordingly.
     *
     * @return false if currently operating
     */
    public boolean pullLever() {
        if (operational) return false;

        var in = steamTank.getTankType();

        if (in == ModFluids.STEAM.getSource()) {
            steamTank.setTankType(ModFluids.HOTSTEAM.getSource());
            spentSteamTank.setTankType(ModFluids.STEAM.getSource());
            shrinkTanks();
        } else if (in == ModFluids.HOTSTEAM.getSource()) {
            steamTank.setTankType(ModFluids.SUPERHOTSTEAM.getSource());
            spentSteamTank.setTankType(ModFluids.HOTSTEAM.getSource());
            shrinkTanks();
        } else if (in == ModFluids.SUPERHOTSTEAM.getSource()) {
            steamTank.setTankType(ModFluids.ULTRAHOTSTEAM.getSource());
            spentSteamTank.setTankType(ModFluids.SUPERHOTSTEAM.getSource());
            shrinkTanks();
        } else if (in == ModFluids.ULTRAHOTSTEAM.getSource()) {
            steamTank.setTankType(ModFluids.STEAM.getSource());
            spentSteamTank.setTankType(ModFluids.SPENTSTEAM.getSource());
            // Original: times 1000 - back to full size.
            steamTank.changeTankSize(steamTank.getMaxFill() * 1000);
            spentSteamTank.changeTankSize(spentSteamTank.getMaxFill() * 1000);
        } else {
            steamTank.setTankType(ModFluids.STEAM.getSource());
            spentSteamTank.setTankType(ModFluids.SPENTSTEAM.getSource());
        }

        setChanged();
        sendUpdateToClient();
        return true;
    }

    /** Original: {@code changeTankSize(getMaxFill() / 10)} on each step up. */
    private void shrinkTanks() {
        steamTank.changeTankSize(Math.max(1, steamTank.getMaxFill() / 10));
        spentSteamTank.changeTankSize(Math.max(1, spentSteamTank.getMaxFill() / 10));
    }

    /** Original: {@code operational} - not a toggle, indicates whether steam is currently being processed. */
    private boolean operational = false;

    public boolean isOperational() { return operational; }

    private void processTurbine() {
        operational = false;
        // 1. Consume steam (20% of current tank contents/tick) and charge energy potential into the flywheel.
        //
        // 1:1 from TileEntityTurbineBase: conversion ratio, output fluid, and energy come from the
        // steam's FT_Coolable trait. Thus the output is the next lower steam tier (coolsTo), not
        // always spent steam - enabling a turbine cascade (ultra-dense -> super-dense -> dense -> steam -> spent steam).
        FT_Coolable trait = FluidType.getTrait(steamTank.getTankType(), FT_Coolable.class);
        boolean valid = false;

        if (trait != null && trait.amountReq > 0 && trait.amountProduced > 0) {
            double eff = trait.getEfficiency(CoolingType.TURBINE) * EFFICIENCY;

            if (eff > 0) {
                valid = true;
                spentSteamTank.setTankType(trait.coolsTo);

                int available = steamTank.getFill();
                int inputOps = (int) (Math.min(Math.ceil(available * CONSUMPTION_PERCENT), available) / trait.amountReq);
                int outputOps = (spentSteamTank.getMaxFill() - spentSteamTank.getFill()) / trait.amountProduced;
                int ops = Math.min(inputOps, outputOps);

                if (ops > 0) {
                    operational = true;
                    steamTank.drainMb(ops * trait.amountReq);
                    spentSteamTank.fillMb(trait.coolsTo, ops * trait.amountProduced);

                    // Original generatePower: target power from full tank capacity, flywheel += yield
                    int maxOps = (int) Math.ceil((steamTank.getMaxFill() * CONSUMPTION_PERCENT) / trait.amountReq);
                    maxPower = (long) (maxOps * trait.heatEnergy * eff);
                    flywheelEnergy += (long) (ops * trait.heatEnergy * eff);
                }
            }
        }

        if (!valid) {
            spentSteamTank.setTankType(ModFluids.NONE.getSource());
        }

        // Original onServerTick
        boolean wasSpinning = spin > 0;
        spin = (double) flywheelEnergy / FLYWHEEL_MAX_ENERGY;
        lastPowerTarget = Math.min((long) (Math.max(spin, 0.05) * maxPower), flywheelEnergy);
        flywheelEnergy -= lastPowerTarget;
        powerBuffer = lastPowerTarget;

        // getPower() == getMaxPower() == powerBuffer
        this.capacity = powerBuffer;
        this.energy = powerBuffer;

        isActive = spin > 0;
        // P6: РїР°РєРµС‚ РєР»РёРµРЅС‚Сѓ С‚РѕР»СЊРєРѕ РїСЂРё РёР·РјРµРЅРµРЅРёРё РѕС‚СЂРёСЃРѕРІС‹РІР°РµРјРѕРіРѕ СЃРѕСЃС‚РѕСЏРЅРёСЏ (РІРєР»СЋС‡Р°СЏ Р±Р°РєРё РґР»СЏ ILookOverlay)
        long tankHash = (((long) steamTank.getFill() * 31L + steamTank.getMaxFill()) * 31L + steamTank.getTankType().hashCode())
                ^ (((long) spentSteamTank.getFill() * 31L + spentSteamTank.getMaxFill()) * 31L + spentSteamTank.getTankType().hashCode());
        syncIfStateChanged(powerBuffer,
                Double.doubleToLongBits(spin) ^ (isActive ? 0x1L : 0L) ^ (operational ? 0x2L : 0L) ^ tankHash);
    }

    /**
     * Acceptance check for the fluid handler. Must enforce the same condition as processing
     * since switching to {@link FT_Coolable} - otherwise the turbine accepts steam that it
     * cannot subsequently process.
     */
    private boolean acceptsAsSteam(net.minecraft.world.level.material.Fluid fluid) {
        FT_Coolable trait = FluidType.getTrait(fluid, FT_Coolable.class);
        return trait != null
                && trait.amountReq > 0
                && trait.amountProduced > 0
                && trait.getEfficiency(CoolingType.TURBINE) > 0;
    }

    public void drops() {
        // No inventory - nothing to drop.
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.hbm_m.industrial_turbine");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        return false;
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return null; // No GUI - steam flows exclusively via pipe connections.
    }

    @Override
    public int getCurrentMode() {
        return 2; // OUTPUT only, so the energy network treats this as a generator.
    }

    // --- MK2 fluid network (UNIVERSAL_CONNECTOR phantom blocks of the multiblock structure) ---

    @Override
    public FluidTank[] getAllTanks() {
        return new FluidTank[]{ steamTank, spentSteamTank };
    }

    @Override
    public FluidTank[] getReceivingTanks() {
        return new FluidTank[]{ steamTank };
    }

    @Override
    public FluidTank[] getSendingTanks() {
        return new FluidTank[]{ spentSteamTank };
    }

    @Override
    public boolean isLoaded() {
        return level != null && !isRemoved();
    }

    // --- Accessors ---

    public FluidTank getSteamTank() {
        return steamTank;
    }

    public FluidTank getSpentSteamTank() {
        return spentSteamTank;
    }

    public boolean isActive() {
        return isActive;
    }

    /** 0.0 = flywheel stopped, 1.0 = full speed. Controls sound pitch/volume and animation speed. */
    public double getSpin() {
        return spin;
    }


    @OnlyIn(Dist.CLIENT)
    private Object createLoopingSoundReflect(SoundEvent sound) {
        // РљР»РёРµРЅС‚СЃРєР°СЏ loop-С„Р°Р±СЂРёРєР° С‡РµСЂРµР· Р·РІСѓРєРѕРІРѕР№ РјРѕСЃС‚ (Р±РµР· СЂРµС„Р»РµРєСЃРёРё).
        return com.hbm_m.sound.ClientSoundBootstrap.createTurbineLoop(this, sound);
    }

    public float getAnim(float partialTicks) {
        return prevAnim + (anim - prevAnim) * partialTicks;
    }

    /** Rotor angle in degrees (Original RenderIndustrialTurbine). */
    public float getRotor(float partialTicks) {
        return lastRotor + (rotor - lastRotor) * partialTicks;
    }

    // --- NBT ---

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        steamTank.writeToNBT(tag, "steam");
        spentSteamTank.writeToNBT(tag, "spent");
        tag.putBoolean("active", isActive);
        tag.putFloat("anim", anim);
        tag.putFloat("prevAnim", prevAnim);
        tag.putLong("flywheelEnergy", flywheelEnergy);
        tag.putLong("maxPower", maxPower);
        tag.putDouble("spin", spin);
        tag.putLong("power", powerBuffer);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        steamTank.readFromNBT(tag, "steam");
        spentSteamTank.readFromNBT(tag, "spent");
        isActive = tag.getBoolean("active");
        anim = tag.getFloat("anim");
        prevAnim = tag.getFloat("prevAnim");
        flywheelEnergy = tag.getLong("flywheelEnergy");
        maxPower = tag.getLong("maxPower");
        spin = tag.getDouble("spin");
        powerBuffer = tag.getLong("power");
    }

    // --- Capabilities ---

    @Override
    protected void setupFluidCapability() {
        ports = new TurbineFluidHandler(new SteamInputHandler(this), new SpentSteamOutputHandler(this));
        setFluidHandler(ports);
    }

    @Override
    public <T> LazyCap<T> getHbmCapability(HbmCap<T> cap, @Nullable Direction side) {
        if (cap == HbmCap.FLUID_HANDLER && side != null && ports != null) return ports.port(side).cast();
        return super.getHbmCapability(cap, side);
    }

    @Override
    public @Nullable Object getFluidHandler(@Nullable Direction side) {
        if (side != null && ports != null) return ports.port(side).orElse(null);
        return super.getFluidHandler(side);
    }

    @Override
    public void invalidateHbmCaps() {
        super.invalidateHbmCaps();
        if (ports != null) ports.invalidate();
        ports = null;
    }

    private static class SteamInputHandler implements IFluidHandler {
        private final MachineIndustrialTurbineBlockEntity be;

        SteamInputHandler(MachineIndustrialTurbineBlockEntity be) {
            this.be = be;
        }

        @Override
        public int getTanks() { return 1; }

        @Override
        public @NotNull net.minecraftforge.fluids.FluidStack getFluidInTank(int tank) {
            return new net.minecraftforge.fluids.FluidStack(be.steamTank.getTankType(), be.steamTank.getFill());
        }

        @Override
        public int getTankCapacity(int tank) {
            return be.steamTank.getMaxFill();
        }

        @Override
        public boolean isFluidValid(int tank, @NotNull net.minecraftforge.fluids.FluidStack stack) {
            return be.acceptsAsSteam(stack.getFluid());
        }

        @Override
        public int fill(net.minecraftforge.fluids.FluidStack resource, FluidAction action) {
            if (resource.isEmpty() || !be.acceptsAsSteam(resource.getFluid())) return 0;
            if (be.steamTank.getFill() > 0 && be.steamTank.getTankType() != resource.getFluid()) return 0;
            int space = be.steamTank.getMaxFill() - be.steamTank.getFill();
            int toFill = Math.min(space, resource.getAmount());
            if (toFill <= 0) return 0;
            if (action.execute()) {
                be.steamTank.setTankType(resource.getFluid());
                be.steamTank.fill(be.steamTank.getFill() + toFill);
            }
            return toFill;
        }

        @Override
        public @NotNull net.minecraftforge.fluids.FluidStack drain(net.minecraftforge.fluids.FluidStack resource, FluidAction action) {
            return net.minecraftforge.fluids.FluidStack.EMPTY;
        }

        @Override
        public @NotNull net.minecraftforge.fluids.FluidStack drain(int maxDrain, FluidAction action) {
            return net.minecraftforge.fluids.FluidStack.EMPTY;
        }
    }

    private static class SpentSteamOutputHandler implements IFluidHandler {
        private final MachineIndustrialTurbineBlockEntity be;

        SpentSteamOutputHandler(MachineIndustrialTurbineBlockEntity be) {
            this.be = be;
        }

        @Override
        public int getTanks() { return 1; }

        @Override
        public @NotNull net.minecraftforge.fluids.FluidStack getFluidInTank(int tank) {
            return new net.minecraftforge.fluids.FluidStack(be.spentSteamTank.getTankType(), be.spentSteamTank.getFill());
        }

        @Override
        public int getTankCapacity(int tank) {
            return be.spentSteamTank.getMaxFill();
        }

        @Override
        public boolean isFluidValid(int tank, @NotNull net.minecraftforge.fluids.FluidStack stack) {
            return false;
        }

        @Override
        public int fill(net.minecraftforge.fluids.FluidStack resource, FluidAction action) {
            return 0;
        }

        @Override
        public @NotNull net.minecraftforge.fluids.FluidStack drain(net.minecraftforge.fluids.FluidStack resource, FluidAction action) {
            if (resource.isEmpty() || be.spentSteamTank.getFill() <= 0) return net.minecraftforge.fluids.FluidStack.EMPTY;
            if (resource.getFluid() != be.spentSteamTank.getTankType()) return net.minecraftforge.fluids.FluidStack.EMPTY;
            int toDrain = Math.min(resource.getAmount(), be.spentSteamTank.getFill());
            net.minecraftforge.fluids.FluidStack drained = new net.minecraftforge.fluids.FluidStack(be.spentSteamTank.getTankType(), toDrain);
            if (action.execute()) {
                be.spentSteamTank.fill(be.spentSteamTank.getFill() - toDrain);
            }
            return drained;
        }

        @Override
        public @NotNull net.minecraftforge.fluids.FluidStack drain(int maxDrain, FluidAction action) {
            if (maxDrain <= 0 || be.spentSteamTank.getFill() <= 0) return net.minecraftforge.fluids.FluidStack.EMPTY;
            int toDrain = Math.min(maxDrain, be.spentSteamTank.getFill());
            net.minecraftforge.fluids.FluidStack drained = new net.minecraftforge.fluids.FluidStack(be.spentSteamTank.getTankType(), toDrain);
            if (action.execute()) {
                be.spentSteamTank.fill(be.spentSteamTank.getFill() - toDrain);
            }
            return drained;
        }
    }



    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return new net.minecraft.world.phys.AABB(
            worldPosition.getX() - 3, worldPosition.getY(), worldPosition.getZ() - 3,
            worldPosition.getX() + 4, worldPosition.getY() + 3, worldPosition.getZ() + 4
        );
    }

    // Р­РЅРµСЂРіРѕРїРѕСЂС‚С‹ РјСѓР»СЊС‚РёР±Р»РѕРєР°: РїРѕР·РёС†РёРё С„Р°РЅС‚РѕРјРѕРІ СЃС‚СЂСѓРєС‚СѓСЂС‹, СЂР°РЅРµРµ СЂРµРіРёСЃС‚СЂРёСЂРѕРІР°РІС€РёРµСЃСЏ Р±Р»РѕРєРѕРј.
    // РЇРґСЂРѕ (worldPosition) РїРѕРґРїРёСЃС‹РІР°РµС‚СЃСЏ РІ BaseMachineBlockEntity.ensureNetworkInitialized().
    @Override
    protected BlockPos[] getExtraEnergyPorts() {
        if (level == null || level.isClientSide) return new BlockPos[0];
        if (!(getBlockState().getBlock() instanceof com.hbm_m.block.machines.MachineIndustrialTurbineBlock block)) return new BlockPos[0];

        var helper = block.getStructureHelper();
        Direction facing = getBlockState().getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);

        java.util.List<BlockPos> ports = new java.util.ArrayList<>();
        for (BlockPos localPos : helper.getStructureMap().keySet()) {
            if (helper.resolvePartRole(localPos, block).canReceiveEnergy()) {
                ports.add(helper.getRotatedPos(worldPosition, localPos, facing));
            }
        }
        return ports.toArray(new BlockPos[0]);
    }
    // в”Ђв”Ђ Redstone-over-Radio (1:1 TileEntityMachineIndustrialTurbine) в”Ђв”Ђ

    @Override
    public String[] getFunctionInfo() {
        return new String[] {
                PREFIX_VALUE + "output",
                PREFIX_VALUE + "flywheel"
        };
    }

    @Override
    public String provideRORValue(String name) {
        if ((PREFIX_VALUE + "output").equals(name))   return "" + (int) this.powerBuffer;
        if ((PREFIX_VALUE + "flywheel").equals(name)) return "" + (int) (spin * 100);
        return null;
    }
}
