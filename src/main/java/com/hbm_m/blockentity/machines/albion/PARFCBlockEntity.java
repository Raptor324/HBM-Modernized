package com.hbm_m.blockentity.machines.albion;

import com.hbm_m.blockentity.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1:1 port of {@code TileEntityPARFC} (1.7.10): the accelerator cavity (Radio Frequency Cavity).
 *
 * <p>It is the only component that adds momentum to the particle - {@link #MOMENTUM_GAIN} per
 * pass. In return, it defocuses the beam by the same amount, so enough quadrupoles must follow
 * each cavity or the beam will crash.</p>
 *
 * <p>With nine blocks of distance gained, it is the highest-yield component in the ring.</p>
 * <p><b>It is a multiblock.</b> As in the original, the particle never lands on the core, but
 * on one of its dummy cells; the core is looked up from there. This results in jumps of two
 * to five blocks - and thus the actual size of a ring.</p>
 */
public class PARFCBlockEntity extends CooledMachineBlockEntity implements IParticleUser, com.hbm_m.api.redstoneoverradio.IRORValueProvider {

    public static final int SLOT_BATTERY = 0;
    public static final int INVENTORY_SIZE = 1;

    /** Original: {@code usage = 250_000}. */
    private static final long USAGE = 250_000L;
    /** Original: {@code momentumGain = 100}. */
    private static final int MOMENTUM_GAIN = 100;
    /** Original: {@code defocusGain = 100}. */
    private static final int DEFOCUS_GAIN = 100;
    /** Original {@code getMaxPower() = 1_000_000}. */
    private static final long MAX_POWER = 1_000_000L;
    /** Original: {@code addDistance(9)}. */
    private static final int DISTANCE = 9;
    /** Chained operation: one block further (see class comment). */
    /** Original: {@code offset(rfcDir, -4)} - the cavity is nine blocks long. */
    private static final int ENTRY_OFFSET = -4;
    /** Original: {@code offset(beamlineDir, 5)}. */
    private static final int EXIT_OFFSET = 5;

    public PARFCBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PA_RFC_BE.get(), pos, state, INVENTORY_SIZE, MAX_POWER, MAX_POWER);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, PARFCBlockEntity be) {
        if (level.isClientSide()) return;

        be.ensureNetworkInitialized();
        be.chargeFromBatterySlot(SLOT_BATTERY);
        be.tickCooling(level, pos);

        be.syncIfChanged(0);
    }

    private Direction beamAxis() {
        return PAOrientation.beamAxis(getBlockState());
    }

    @Override
    public boolean canParticleEnter(Particle particle, Direction dir, int x, int y, int z) {
        // 1:1 port: the entry cell is four blocks ahead of the core.
        BlockPos input = worldPosition.relative(beamAxis(), ENTRY_OFFSET);
        return input.getX() == x && input.getY() == y && input.getZ() == z && beamAxis() == dir;
    }

    @Override
    public void onEnter(Particle particle, Direction dir) {
        if (!isCool())                     particle.crash(PAState.CRASH_NOCOOL);
        if (getEnergyStored() < USAGE)     particle.crash(PAState.CRASH_NOPOWER);

        if (particle.invalid) return;

        particle.addDistance(DISTANCE);
        particle.momentum += MOMENTUM_GAIN;
        particle.defocus(DEFOCUS_GAIN);
        setEnergyStored(getEnergyStored() - USAGE);
    }

    @Override
    public BlockPos getExitPos(Particle particle) {
        return worldPosition.relative(beamAxis(), EXIT_OFFSET);
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        return slot == SLOT_BATTERY && isEnergyProviderItem(stack);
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
    protected Component getDefaultName() {
        return Component.translatable("block.hbm_m.rfc");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new com.hbm_m.inventory.menu.PARFCMenu(id, inv, this);
    }
    @Override
    protected void readNbtData(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        setEnergyCapacity(MAX_POWER); // old worlds: previous stored value
    }

    // ── Redstone-over-Radio (1:1 TileEntityPARFC) ──

    @Override
    public String[] getFunctionInfo() {
        return new String[] {
            PREFIX_VALUE + "temperature",
            PREFIX_VALUE + "pfmcold",
            PREFIX_VALUE + "pfm"
        };
    }

    @Override
    public String provideRORValue(String name) {
        if ((PREFIX_VALUE + "temperature").equals(name)) return "" + (int) this.temperature;
        if ((PREFIX_VALUE + "pfmcold").equals(name))     return "" + coolantTanks[0].getFill();
        if ((PREFIX_VALUE + "pfm").equals(name))         return "" + coolantTanks[1].getFill();
        return null;
    }
}
