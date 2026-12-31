package com.hbm_m.blockentity.machines.albion;

import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.item.machine.ItemPACoil;
import com.hbm_m.item.machine.ItemPACoil.CoilType;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1:1 port of {@code TileEntityPADipole} (1.7.10): the bending magnet - the ring's switch.
 *
 * <p>It sends the particle in one of three configurable directions: below {@link #threshold}
 * to {@link #dirLower}, otherwise to {@link #dirUpper} - or to {@link #dirRedstone} when
 * redstone is powered. This lets players build switches that keep the beam circling the ring
 * or divert it to the detector depending on momentum.</p>
 *
 * <p>If the particle passes straight through ({@code isInline}), it only costs base power and
 * the distance counter continues. If deflected, the distance resets to zero - and deflecting
 * too early ({@code diDistMin}) or being too slow ({@code diMin}) costs tenfold.</p>
 * <p><b>It is a multiblock.</b> As in the original, the particle never lands on the core, but
 * on one of its dummy cells; the core is looked up from there. This results in jumps of two
 * to five blocks - and thus the actual size of a ring.</p>
 */
public class PADipoleBlockEntity extends CooledMachineBlockEntity implements IParticleUser, com.hbm_m.api.tile.IControlReceiver,
        com.hbm_m.api.redstoneoverradio.IRORValueProvider, com.hbm_m.api.redstoneoverradio.IRORInteractive {

    public static final int SLOT_BATTERY = 0;
    public static final int SLOT_COIL = 1;
    public static final int INVENTORY_SIZE = 2;

    /** Original: {@code usage = 100_000}. */
    private static final long USAGE = 100_000L;
    /** Original {@code getMaxPower() = 2_500_000}. */
    private static final long MAX_POWER = 2_500_000L;
    /** Original: passing straight through counts three blocks of distance. */
    private static final int DISTANCE_INLINE = 3;
    /** Chained operation: one block further (see class comment). */
    /** Original: {@code offset(particle.dir, 2)} - behind the dummy cell in the exit direction. */
    private static final int EXIT_OFFSET = 2;

    /** Direction below the threshold. Original: {@code dirLower}. */
    private Direction dirLower = Direction.NORTH;
    /** Direction above the threshold. Original: {@code dirUpper}. */
    private Direction dirUpper = Direction.NORTH;
    /** Direction when redstone is powered. Original: {@code dirRedstone}. */
    private Direction dirRedstone = Direction.NORTH;
    /** Momentum threshold between lower and upper direction. */
    private int threshold = 0;

    public PADipoleBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PA_DIPOLE_BE.get(), pos, state, INVENTORY_SIZE, MAX_POWER, MAX_POWER);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, PADipoleBlockEntity be) {
        if (level.isClientSide()) return;

        be.ensureNetworkInitialized();
        be.chargeFromBatterySlot(SLOT_BATTERY);
        be.tickCooling(level, pos);

        int extraHash = be.dirLower.ordinal() * 1000 + be.dirUpper.ordinal() * 100
                + be.dirRedstone.ordinal() * 10 + be.threshold;
        be.syncIfChanged(extraHash);
    }

    /**
     * Original: the dipole accepts the particle from all four cardinal directions - it is the
     * switch, not the pipe.
     */
    @Override
    public boolean canParticleEnter(Particle particle, Direction dir, int x, int y, int z) {
        // 1:1 port: it accepts from any horizontal direction - the particle only needs to be at
        // the same height and on one of the core's two axes.
        return worldPosition.getY() == y && (worldPosition.getX() == x || worldPosition.getZ() == z);
    }

    /** Original: {@code getExitDir} - threshold, redstone, otherwise the upper direction. */
    public Direction getExitDir(Particle particle) {
        if (particle.momentum < threshold) return dirLower;
        return hasRedstoneSignal() ? dirRedstone : dirUpper;
    }

    private boolean hasRedstoneSignal() {
        if (level == null) return false;
        if (level.hasNeighborSignal(worldPosition)) return true;
        for (BlockPos port : getCachedExtraPorts()) {
            if (level.hasNeighborSignal(port)) return true;
        }
        return false;
    }

    @Override
    public void onEnter(Particle particle, Direction dir) {
        CoilType type = ItemPACoil.typeOf(getInventory().getStackInSlot(SLOT_COIL));
        boolean isInline = dir == getExitDir(particle);

        int mult = 1;
        if (type != null) {
            if (type.diMin > particle.momentum) mult *= 10;
            if (type.diDistMin > particle.distanceTraveled) mult *= 10;
            // Going straight always costs only the base power.
            if (isInline) mult = 1;
        }

        if (!isCool())                        particle.crash(PAState.CRASH_NOCOOL);
        if (getEnergyStored() < USAGE * mult) particle.crash(PAState.CRASH_NOPOWER);
        if (type == null)                     particle.crash(PAState.CRASH_NOCOIL);
        if (type != null && type.diMax < particle.momentum && !isInline) {
            particle.crash(PAState.CRASH_OVERSPEED);
        }

        if (particle.invalid) return;

        if (isInline) {
            particle.addDistance(DISTANCE_INLINE);
        } else {
            particle.resetDistance();
        }

        setEnergyStored(getEnergyStored() - USAGE * mult);
    }

    @Override
    public BlockPos getExitPos(Particle particle) {
        particle.dir = getExitDir(particle);
        return worldPosition.relative(particle.dir, EXIT_OFFSET);
    }

    // ── Settings ────────────────────────────────────────────────────────────

    public Direction getDirLower()    { return dirLower; }
    public Direction getDirUpper()    { return dirUpper; }
    public Direction getDirRedstone() { return dirRedstone; }
    public int getThreshold()         { return threshold; }

    /** Original {@code receiveControl}: cycle directions (N, E, S, W), set threshold. */
    @Override
    public void receiveControl(net.minecraft.nbt.CompoundTag data) {
        if (data.contains("lower")) this.dirLower = this.dirLower.getClockWise();
        if (data.contains("upper")) this.dirUpper = this.dirUpper.getClockWise();
        if (data.contains("redstone")) this.dirRedstone = this.dirRedstone.getClockWise();
        if (data.contains("threshold")) this.threshold = net.minecraft.util.Mth.clamp(data.getInt("threshold"), 0, 999_999_999);
        setChanged();
    }

    @Override
    public boolean hasPermission(net.minecraft.world.entity.player.Player player) {
        return player.distanceToSqr(worldPosition.getX() + 0.5D, worldPosition.getY() + 0.5D, worldPosition.getZ() + 0.5D) <= 256.0D;
    }

    /** Original {@code usage} - for the readiness indicator in the GUI. */
    public static long getUsage() { return USAGE; }
    public void configure(Direction lower, Direction upper, Direction redstone, int threshold) {
        this.dirLower = lower;
        this.dirUpper = upper;
        this.dirRedstone = redstone;
        this.threshold = Math.max(0, threshold);
        setChanged();
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (slot == SLOT_COIL) return stack.getItem() instanceof ItemPACoil;
        if (slot == SLOT_BATTERY) return isEnergyProviderItem(stack);
        return false;
    }

    //? if forge {
    @Override
    public @org.jetbrains.annotations.NotNull <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(@org.jetbrains.annotations.NotNull net.minecraftforge.common.capabilities.Capability<T> cap, @org.jetbrains.annotations.Nullable Direction side) {
        if (cap == net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER && side != null) {
            return net.minecraftforge.common.util.LazyOptional.empty();
        }
        return super.getCapability(cap, side);
    }
    //?} elif neoforge {
    /*@Override
    public <T> com.hbm_m.platform.LazyCap<T> getHbmCapability(com.hbm_m.platform.HbmCap<T> cap, @org.jetbrains.annotations.Nullable net.minecraft.core.Direction side) {
        if (cap == com.hbm_m.platform.HbmCap.ITEM_HANDLER && side != null) {
            return com.hbm_m.platform.LazyCap.empty();
        }
        return super.getHbmCapability(cap, side);
    }
    *///?}

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putInt("dirLower", dirLower.get2DDataValue());
        tag.putInt("dirUpper", dirUpper.get2DDataValue());
        tag.putInt("dirRedstone", dirRedstone.get2DDataValue());
        tag.putInt("threshold", threshold);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        setEnergyCapacity(MAX_POWER); // old worlds: previous stored value
        dirLower = tag.contains("dirLower") ? Direction.from2DDataValue(tag.getInt("dirLower")) : Direction.NORTH;
        dirUpper = tag.contains("dirUpper") ? Direction.from2DDataValue(tag.getInt("dirUpper")) : Direction.NORTH;
        dirRedstone = tag.contains("dirRedstone") ? Direction.from2DDataValue(tag.getInt("dirRedstone")) : Direction.NORTH;
        threshold = tag.getInt("threshold");
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("block.hbm_m.dipole");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new com.hbm_m.inventory.menu.PADipoleMenu(id, inv, this);
    }
    // ── Redstone-over-Radio (1:1 TileEntityPADipole) ──

    @Override
    public String[] getFunctionInfo() {
        return new String[] {
            PREFIX_VALUE + "temperature",
            PREFIX_VALUE + "pfmcold",
            PREFIX_VALUE + "pfm",
            PREFIX_FUNCTION + "setthreshold" + NAME_SEPARATOR + "threshold"
        };
    }

    @Override
    public String provideRORValue(String name) {
        if ((PREFIX_VALUE + "temperature").equals(name)) return "" + (int) this.temperature;
        if ((PREFIX_VALUE + "pfmcold").equals(name))     return "" + coolantTanks[0].getFill();
        if ((PREFIX_VALUE + "pfm").equals(name))         return "" + coolantTanks[1].getFill();
        return null;
    }

    @Override
    public String runRORFunction(String name, String[] params) {
        if ((PREFIX_FUNCTION + "setthreshold").equals(name) && params.length > 0) {
            this.threshold = com.hbm_m.api.redstoneoverradio.IRORInteractive.parseInt(params[0], 0, 999_999_999);
            this.setChanged();
            this.sendUpdateToClient();
        }
        return null;
    }
}
