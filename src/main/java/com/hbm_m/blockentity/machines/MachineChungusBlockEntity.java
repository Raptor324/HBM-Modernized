package com.hbm_m.blockentity.machines;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.hbm_m.api.fluids.IFluidStandardReceiverMK2;
import com.hbm_m.api.fluids.IFluidStandardSenderMK2;
import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.inventory.fluid.tank.FluidTank;
import com.hbm_m.inventory.fluid.FluidType;
import com.hbm_m.inventory.fluid.trait.FT_Coolable;
import com.hbm_m.inventory.fluid.trait.FT_Coolable.CoolingType;
import com.hbm_m.interfaces.IEnergyModeHolder;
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
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import com.hbm_m.platform.HbmCap;
import com.hbm_m.platform.LazyCap;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;

/**
 * Chungus / Leviathan Steam Turbine BlockEntity - the endgame upgrade to the Industrial Turbine.
 * No inventory/GUI (as in the original) - steam enters exclusively via pipes at the
 * UNIVERSAL_CONNECTOR phantom blocks of the multiblock structure, and power exits via the
 * ENERGY_CONNECTOR phantom block. Unlike the Industrial Turbine, consumes 100% of available
 * steam per tick; as in the original ({@code TileEntityTurbineBase}), there is no energy buffer,
 * and each tick's output power is emitted in the same tick.
 *
 * <p>
 * Steam conversion ratio, output fluid, and energy come from the {@code FT_Coolable} trait as
 * in the original ({@code TileEntityTurbineBase}); the output is the next lower steam tier.
 * <p><b>The lever</b> cycles the steam tier as in the original: steam, hot steam,
 * superheated, ultra-hot, and back again. The output always follows one tier below.
 * Nothing can be switched while the turbine is running - you must let it drain first.</p>
 *
 * <p>{@code operational} is <b>not a toggle</b>, but a result: the turbine is considered
 * running as long as steam is actually being processed.</p>
 */
@SuppressWarnings("UnstableApiUsage")
public class MachineChungusBlockEntity extends BaseMachineBlockEntity
        implements IEnergyModeHolder, IFluidStandardReceiverMK2, IFluidStandardSenderMK2,
        com.hbm_m.api.redstoneoverradio.IRORValueProvider, com.hbm_m.api.tile.IRepairable,
        com.hbm_m.world.gen.nbt.INBTTileEntityTransformable, com.hbm_m.api.block.IPersistentNBT {

    /**
     * E9 (Fork, Space addon only): damaged (from NBT structures or after an explosion). Remains idle until
     * repaired with a blowtorch. Without the addon, this field is never set.
     */
    public boolean damaged;
    public net.minecraft.world.level.Explosion lastExplosion;

    // Original TileEntityTurbineBase: no storage - powerBuffer is this tick's output power (getMaxPower == powerBuffer)
    private static final long ENERGY_CAPACITY = 0L;
    private static final long ENERGY_EXTRACT_RATE = Long.MAX_VALUE;
    // 1:1 with TileEntityChungus.inputTankSize/outputTankSize. For the Leviathan, the size is
    // intentional, not arbitrary: consumptionPercent() is 1.0, so the turbine drains its input
    // tank completely every tick ("consumes all availible steam per tick") and therefore must be
    // able to hold an entire steam surge at once. The port used to have 1_024_000 here - roughly
    // a thousandth of that.
    private static final int STEAM_CAPACITY = 1_000_000_000;
    private static final int SPENT_STEAM_CAPACITY = 1_000_000_000;

    // Conversion constants
    private static final double CONSUMPTION_PERCENT = 1.0D; // Original: consumptionPercent() = 1D (everything per tick)
    private static final double EFFICIENCY = 0.85D;         // Original: efficiency-Feld, Default 0.85

    // Original TileEntityChungus: no flywheel (only the industrial turbine has one), instead a rotor with spin-up curve
    public long powerBuffer;
    private int turnTimer;
    public float rotor;
    public float lastRotor;
    public float fanAcceleration = 0F;
    private final float audioDesync = new java.util.Random().nextFloat() * 0.05F;

    // Fluid tanks
    private final FluidTank steamTank;
    private final FluidTank spentSteamTank;

    private TurbineFluidHandler ports;

    /**
     * Result, not a toggle: recalculated every tick in {@link #processTurbine} from actual
     * throughput ({@code operational = ops > 0}), exactly as in
     * {@code TileEntityTurbineBase.updateEntity}.
     */
    private boolean operational = false;

    public MachineChungusBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MACHINE_CHUNGUS_BE.get(), pos, state,
              0, ENERGY_CAPACITY, 0L, ENERGY_EXTRACT_RATE);

        // Defaults to normal steam (just like spentSteamTank to SPENTSTEAM) so the fluid network
        // recognizes the tank immediately rather than only after the first manual fill
        // (UniversalMachinePartBlockEntity#collectControllerFluidTypes ignores untyped tanks).
        this.steamTank = new FluidTank(ModFluids.STEAM.getSource(), STEAM_CAPACITY);
        this.spentSteamTank = new FluidTank(ModFluids.SPENTSTEAM.getSource(), SPENT_STEAM_CAPACITY);

    }

    public static void tick(Level level, BlockPos pos, BlockState state, MachineChungusBlockEntity be) {

        if (level.isClientSide()) {
            be.onClientTick(level, pos);
            return;
        }

        be.ensureNetworkInitialized();

        boolean wasTurning = be.turnTimer > 0;

        be.powerBuffer = 0;
        if (be.damaged) {
            // E9: Space TileEntityChungus - only sync damaged state
            be.capacity = 0;
            be.energy = 0;
            be.operational = false;
            be.turnTimer = 0;
            if (wasTurning) { be.setChanged(); be.sendUpdateToClient(); }
            return;
        }

        be.processTurbine();
        be.onServerTick();

        // getPower() == getMaxPower() == powerBuffer
        be.capacity = be.powerBuffer;
        be.energy = be.powerBuffer;

        be.exchangeFluids(level);

        if (level.getGameTime() % 10L == 0L) {
            be.updateEnergyDelta(be.getEnergyStored());
        }

        if (wasTurning != (be.turnTimer > 0)) {
            be.setChanged();
            be.sendUpdateToClient();
        }
    }

    /** Original {@code onServerTick}. */
    private void onServerTick() {
        turnTimer--;
        if (operational) turnTimer = 25;
    }

    /** Original {@code onClientTick}: rotor accelerates with random offset, exhaust steam plume, pitch/sound by RPM. */
    private void onClientTick(Level level, BlockPos pos) {

        this.lastRotor = this.rotor;
        this.rotor += this.fanAcceleration;

        if (this.rotor >= 360) {
            this.rotor -= 360;
            this.lastRotor -= 360;
        }

        if (turnTimer > 0) {
            this.fanAcceleration = Math.max(0F, Math.min(25F, this.fanAcceleration += 0.075F + audioDesync));
            spawnExhaust(level, pos);
        } else {
            this.fanAcceleration = Math.max(0F, Math.min(25F, this.fanAcceleration -= 0.1F));
        }

        ClientSoundBootstrap.updateSound(this, this.fanAcceleration > 0,
                () -> createLoopingSoundReflect(ModSounds.CHUNGUS_TURBINE.get()));

    }

    /**
     * 1:1 port of {@code onLeverPull}: cycles to the next steam tier. Input and output advance
     * together so the output is always one tier below.
     *
     * @return false if currently running - nothing changes in that case
     */
    public boolean pullLever() {
        if (operational) return false;

        var in = steamTank.getTankType();

        if (in == ModFluids.STEAM.getSource()) {
            steamTank.setTankType(ModFluids.HOTSTEAM.getSource());
            spentSteamTank.setTankType(ModFluids.STEAM.getSource());
        } else if (in == ModFluids.HOTSTEAM.getSource()) {
            steamTank.setTankType(ModFluids.SUPERHOTSTEAM.getSource());
            spentSteamTank.setTankType(ModFluids.HOTSTEAM.getSource());
        } else if (in == ModFluids.SUPERHOTSTEAM.getSource()) {
            steamTank.setTankType(ModFluids.ULTRAHOTSTEAM.getSource());
            spentSteamTank.setTankType(ModFluids.SUPERHOTSTEAM.getSource());
        } else {
            // Ultra-hot and anything unknown fall back to regular steam.
            steamTank.setTankType(ModFluids.STEAM.getSource());
            spentSteamTank.setTankType(ModFluids.SPENTSTEAM.getSource());
        }

        setChanged();
        sendUpdateToClient();
        return true;
    }

    /** Legacy: manually toggled operation. Kept for the caller in the block class. */
    public boolean toggleOperational() {
        this.operational = !this.operational;
        setChanged();
        sendUpdateToClient();
        return this.operational;
    }

    public boolean isOperational() {
        return operational;
    }

    private void processTurbine() {
        // 1. Consume steam (100% of tank contents/tick, only while operational) and charge energy
        // potential into the flywheel.
        //
        // 1:1 from TileEntityTurbineBase: conversion ratio, output fluid, and energy come from the
        // steam's FT_Coolable trait. Thus the output is the next lower steam tier (coolsTo),
        // not always spent steam.
        // 1:1: operational is derived from throughput, it is not a toggle.
        operational = false;
        FT_Coolable trait = FluidType.getTrait(steamTank.getTankType(), FT_Coolable.class);

        if (trait != null && trait.amountReq > 0 && trait.amountProduced > 0) {
            double eff = trait.getEfficiency(CoolingType.TURBINE) * EFFICIENCY;

            if (eff > 0) {
                spentSteamTank.setTankType(trait.coolsTo);

                int available = steamTank.getFill();
                int inputOps = (int) (Math.min(Math.ceil(available * CONSUMPTION_PERCENT), available) / trait.amountReq);
                int outputOps = (spentSteamTank.getMaxFill() - spentSteamTank.getFill()) / trait.amountProduced;
                int ops = Math.min(inputOps, outputOps);

                if (ops > 0) {
                    operational = true;
                    steamTank.drainMb(ops * trait.amountReq);
                    spentSteamTank.fillMb(trait.coolsTo, ops * trait.amountProduced);

                    // Original generatePower: powerBuffer += power
                    powerBuffer += (long) (ops * trait.heatEnergy * eff);
                }
            }
        }

    }

    /**
     * Fluid handler acceptance check. Must enforce the same condition as processing since it
     * now uses {@link FT_Coolable} - otherwise the turbine would accept steam it cannot
     * subsequently process.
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
        return Component.translatable("block.hbm_m.machine_chungus");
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
        return null; // No GUI, as in the original (look-overlay HUD only, replaced here by a chat message)
    }

    @Override
    public int getCurrentMode() {
        return 2; // OUTPUT only, so the energy network treats this as a generator.
    }

    /**
     * Exhaust steam plume in front of the turbine, 1:1 from {@code TileEntityChungus.onClientTick}:
     * ten cloud particles per tick, Gaussian-distributed laterally, with slight drift back toward
     * the machine. Was missing entirely - visually a running turbine was indistinguishable from an
     * idle one.
     */
    private void spawnExhaust(Level level, BlockPos pos) {
        net.minecraft.core.Direction dir = getBlockState()
                .getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);
        net.minecraft.core.Direction side = dir.getClockWise();
        net.minecraft.util.RandomSource rand = level.random;

        for (int i = 0; i < 10; i++) {
            level.addParticle(net.minecraft.core.particles.ParticleTypes.CLOUD,
                    pos.getX() + 0.5 + dir.getStepX() * (rand.nextDouble() + 1.25)
                            + rand.nextGaussian() * side.getStepX() * 0.65,
                    pos.getY() + 2.5 + rand.nextGaussian() * 0.65,
                    pos.getZ() + 0.5 + dir.getStepZ() * (rand.nextDouble() + 1.25)
                            + rand.nextGaussian() * side.getStepZ() * 0.65,
                    -dir.getStepX() * 0.2, 0, -dir.getStepZ() * 0.2);
        }
    }

    /**
     * Structure connection points where the turbine communicates with the fluid network: every
     * UNIVERSAL_/FLUID_CONNECTOR phantom block, plus adjacent positions not belonging to the
     * structure itself. Computed once per BlockEntity (position and facing no longer change).
     */
    private java.util.List<com.mojang.datafixers.util.Pair<BlockPos, net.minecraft.core.Direction>> fluidPorts;

    private java.util.List<com.mojang.datafixers.util.Pair<BlockPos, net.minecraft.core.Direction>> getFluidPorts() {
        if (fluidPorts != null) return fluidPorts;

        java.util.List<com.mojang.datafixers.util.Pair<BlockPos, net.minecraft.core.Direction>> ports =
                new java.util.ArrayList<>();
        if (getBlockState().getBlock() instanceof com.hbm_m.block.machines.MachineChungusBlock block) {
            var helper = block.getStructureHelper();
            net.minecraft.core.Direction facing = getBlockState()
                    .getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);

            java.util.Set<BlockPos> occupied = new java.util.HashSet<>();
            for (BlockPos localPos : helper.getStructureMap().keySet())
                occupied.add(helper.getRotatedPos(worldPosition, localPos, facing));

            for (BlockPos localPos : helper.getStructureMap().keySet()) {
                com.hbm_m.multiblock.PartRole role = helper.resolvePartRole(localPos, block);
                if (!role.canConnectFluid()) continue;

                BlockPos connector = helper.getRotatedPos(worldPosition, localPos, facing);
                for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                    BlockPos neighbour = connector.relative(d);
                    if (occupied.contains(neighbour)) continue;
                    ports.add(com.mojang.datafixers.util.Pair.of(neighbour, d));
                }
            }
        }
        fluidPorts = ports;
        return ports;
    }

    /**
     * 1:1 with the end of {@code TileEntityTurbineBase.updateEntity}, which iterates over all
     * {@code getConPos()} every tick and does <b>both</b>: {@code tryProvide(tanks[1], ...)} and
     * {@code trySubscribe(tanks[0].getTankType(), ...)}.
     * <p>
     * That exact logic was completely missing here - the turbine neither requested steam nor
     * pushed spent steam, passively waiting to be served instead. As a result, the spent steam
     * tank filled up, and because {@code outputOps = (maxFill - fill) / amountProduced} caps
     * throughput, {@code ops} dropped to 0: the turbine stopped consuming steam altogether.
     * With hot steam this is immediately noticeable because 1 mB input produces 10 mB output - so
     * the output tank fills ten times faster than the input drains. This is the root cause of
     * "unable to release steam because the Leviathan turbines aren't working".
     * <p>
     * The RBMK boiler and steam vent already do the same in this port
     * ({@code RBMKBoilerBlockEntity.exchangeFluids}) - the turbine was the exception.
     */
    private void exchangeFluids(Level level) {
        var ports = getFluidPorts();
        if (ports.isEmpty()) return;

        net.minecraft.world.level.material.Fluid intake = steamTank.getTankType();
        boolean hasSpent = spentSteamTank.getFill() > 0;

        for (var port : ports) {
            trySubscribe(intake, level, port.getFirst(), port.getSecond());
            if (hasSpent) tryProvide(spentSteamTank, level, port.getFirst(), port.getSecond());
        }
    }

    // --- MK2 Fluid Network (UNIVERSAL_CONNECTOR phantom blocks of the multiblock structure) ---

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
        return turnTimer > 0;
    }

    /** Original {@code fanAcceleration / 25}: 0 = standstill, 1 = full speed (sound). */
    public double getSpin() {
        return fanAcceleration / 25F;
    }


    @OnlyIn(Dist.CLIENT)

    private Object createLoopingSoundReflect(SoundEvent sound) {
        // РљР»РёРµРЅС‚СЃРєР°СЏ loop-С„Р°Р±СЂРёРєР° С‡РµСЂРµР· Р·РІСѓРєРѕРІРѕР№ РјРѕСЃС‚ (Р±РµР· СЂРµС„Р»РµРєСЃРёРё).
        return com.hbm_m.sound.ClientSoundBootstrap.createChungusLoop(this, sound);
    }

    /** Rotor angle in degrees (Original {@code lastRotor + (rotor - lastRotor) * interp}). */
    public float getAnim(float partialTicks) {
        return lastRotor + (rotor - lastRotor) * partialTicks;
    }

    // --- NBT ---

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        steamTank.writeToNBT(tag, "steam");
        spentSteamTank.writeToNBT(tag, "spent");
        tag.putBoolean("operational", operational);
        tag.putLong("power", powerBuffer);
        tag.putInt("turnTimer", turnTimer);
        if (damaged) tag.putBoolean("damaged", true);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        steamTank.readFromNBT(tag, "steam");
        spentSteamTank.readFromNBT(tag, "spent");
        operational = tag.getBoolean("operational");
        powerBuffer = tag.getLong("power");
        turnTimer = tag.getInt("turnTimer");
        damaged = tag.getBoolean("damaged");
    }

    // ==================== E9: Damage / Repair (Space fork) ====================

    @Override
    public boolean isDamaged() { return damaged; }

    private final java.util.List<RepairStack> repair = new java.util.ArrayList<>();

    @Override
    public java.util.List<RepairStack> getRepairMaterials() {
        if (!repair.isEmpty()) return repair;
        repair.add(new RepairStack(net.minecraft.world.item.crafting.Ingredient.of(com.hbm_m.item.material.ModMaterialItems.item(com.hbm_m.item.material.ModMaterials.STEEL, com.hbm_m.item.material.MaterialShape.PLATE_WELDED)), 6));
        repair.add(new RepairStack(net.minecraft.world.item.crafting.Ingredient.of(com.hbm_m.item.ModItems.PIPE_STEEL.get()), 8));
        repair.add(new RepairStack(net.minecraft.world.item.crafting.Ingredient.of(com.hbm_m.item.material.ModMaterialItems.item(com.hbm_m.item.material.ModMaterials.TCALLOY, com.hbm_m.item.material.MaterialShape.INGOT), com.hbm_m.item.material.ModMaterialItems.item(com.hbm_m.item.material.ModMaterials.CDALLOY, com.hbm_m.item.material.MaterialShape.INGOT)), 8));
        repair.add(new RepairStack(net.minecraft.world.item.crafting.Ingredient.of(com.hbm_m.item.material.ModMaterialItems.item(com.hbm_m.item.material.ModMaterials.GOLD, com.hbm_m.item.material.MaterialShape.WIRE_DENSE)), 24));
        repair.add(new RepairStack(net.minecraft.world.item.crafting.Ingredient.of(com.hbm_m.item.ModItems.FLYWHEEL_BERYLLIUM.get()), 1));
        return repair;
    }

    @Override
    public void repair() {
        damaged = false;
        setChanged();
        sendUpdateToClient();
    }

    @Override
    public void tryExtinguish(Level world, BlockPos pos, EnumExtinguishType type) { }

    /** Space: always damaged when loaded from NBT structures - addon only. */
    @Override
    public void transformTE(net.minecraft.world.level.LevelAccessor world, int coordBaseMode) {
        if (com.hbm_m.api.space.SpaceApi.forkActive()) damaged = true;
    }

    /** Space {@code writeNBT}: only the damage flag is saved into the drop. */
    @Override
    public void writeNBT(CompoundTag nbt) {
        if (damaged) nbt.putBoolean("damaged", true);
    }

    /** Space {@code onBlockExploded}: first hit damages. */
    public void markDamaged() {
        damaged = true;
        setChanged();
        sendUpdateToClient();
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
        private final MachineChungusBlockEntity be;

        SteamInputHandler(MachineChungusBlockEntity be) {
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
        private final MachineChungusBlockEntity be;

        SpentSteamOutputHandler(MachineChungusBlockEntity be) {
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


    @Override
    public AABB getRenderBoundingBox() {
        // Structure extends (depending on direction) up to 10 blocks backward, 4-5 forward/sideways,
        // and 5 upward - generously estimated symmetrically, independent of facing direction.
        return new AABB(worldPosition).inflate(12.0, 0.0, 12.0).expandTowards(0.0, 5.0, 0.0);
    }

    // Р­РЅРµСЂРіРѕРїРѕСЂС‚С‹ РјСѓР»СЊС‚РёР±Р»РѕРєР°: РїРѕР·РёС†РёРё С„Р°РЅС‚РѕРјРѕРІ СЃС‚СЂСѓРєС‚СѓСЂС‹, СЂР°РЅРµРµ СЂРµРіРёСЃС‚СЂРёСЂРѕРІР°РІС€РёРµСЃСЏ Р±Р»РѕРєРѕРј.
    // РЇРґСЂРѕ (worldPosition) РїРѕРґРїРёСЃС‹РІР°РµС‚СЃСЏ РІ BaseMachineBlockEntity.ensureNetworkInitialized().
    @Override
    protected BlockPos[] getExtraEnergyPorts() {
        if (level == null || level.isClientSide) return new BlockPos[0];
        if (!(getBlockState().getBlock() instanceof com.hbm_m.block.machines.MachineChungusBlock block)) return new BlockPos[0];

        var helper = block.getStructureHelper();
        Direction facing = getBlockState().getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);

        java.util.List<BlockPos> ports = new java.util.ArrayList<>();
        for (BlockPos localPos : helper.getStructureMap().keySet()) {
            if (true) {
                ports.add(helper.getRotatedPos(worldPosition, localPos, facing));
            }
        }
        return ports.toArray(new BlockPos[0]);
    }
    // в”Ђв”Ђ Redstone-over-Radio (1:1 TileEntityChungus) в”Ђв”Ђ

    @Override
    public String[] getFunctionInfo() {
        return new String[] {
                PREFIX_VALUE + "output"
        };
    }

    @Override
    public String provideRORValue(String name) {
        if ((PREFIX_VALUE + "output").equals(name)) return "" + (int) this.powerBuffer;
        return null;
    }
}

