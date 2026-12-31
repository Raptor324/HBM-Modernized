package com.hbm_m.blockentity.machines;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.inventory.fluid.tank.FluidTank;
import com.hbm_m.inventory.menu.MachineCoreInjectorMenu;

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
 * Port of {@code TileEntityCoreInjector} (1.7.10). Original: holds deuterium (tank 0, 128000mB)
 * and tritium (tank 1, 128000mB) and fires them via laser beam as fusion reactor ignition
 * into a {@code TileEntityCore} (fusion reactor core).
 * <p>
 * <b>Retrofitted:</b> the core now exists
 * ({@link com.hbm_m.blockentity.machines.dfc.DFCCoreBlockEntity}), so the injector feeds into it
 * again as in the original - see {@link #injectIntoCore}. It can still be filled via
 * pump or pipe through {@link CoreInjectorFluidHandler}.
 */
public class MachineCoreInjectorBlockEntity extends BaseMachineBlockEntity implements com.hbm_m.api.fluids.IFluidStandardReceiverMK2 {

    public static final int TANK_DEUTERIUM = 0;
    public static final int TANK_TRITIUM = 1;

    private static final int TANK_CAPACITY_MB = 128_000;

    private final FluidTank[] tanks = new FluidTank[] {
            new FluidTank(ModFluids.DEUTERIUM.getSource(), TANK_CAPACITY_MB),
            new FluidTank(ModFluids.TRITIUM.getSource(), TANK_CAPACITY_MB)
    };

    public MachineCoreInjectorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CORE_INJECTOR_BE.get(), pos, state, 4, 2_000_000L, 40_000L);
    }

    // ==================== IFluidUserMK2 / MK2-ÑÐµÑÑ ====================
    // ÐÑÐ¸Ð²ÑÐ·ÐºÐ° Ð¾Ð±ÑÐ°Ð±Ð¾ÑÑÐ¸ÐºÐ° Ð¶Ð¸Ð´ÐºÐ¾ÑÑÐ¸ Ð½Ð¸Ð¶Ðµ Ð¶Ð¸Ð²ÑÑ Ð² //? if forge, Ð° BaseMachineBlockEntity
    // Ð¾ÑÐ´Ð°ÑÑ NeoForge-Ð¾Ð±ÑÑÑÐºÑ ÑÐ¾Ð»ÑÐºÐ¾ ÑÐµÐ°Ð»Ð¸Ð·Ð°ÑÐ¸ÑÐ¼ IFluidUserMK2 â Ð±ÐµÐ· ÑÑÐ¾Ð³Ð¾ Ñ Ð¼Ð°ÑÐ¸Ð½Ñ
    // Ð½Ð° NeoForge Ð½Ðµ Ð±ÑÐ»Ð¾ fluid-ÐºÐ°Ð¿Ð°Ð±Ð¸Ð»Ð¸ÑÐ¸ Ð²Ð¾Ð¾Ð±ÑÐµ, Ð¸ ÑÑÑÐ±Ñ Ðº Ð½ÐµÐ¹ Ð½Ðµ Ð¿Ð¾Ð´ÐºÐ»ÑÑÐ°Ð»Ð¸ÑÑ.

    @Override
    public FluidTank[] getAllTanks() { return tanks; }

    @Override
    public FluidTank[] getReceivingTanks() { return tanks; }

    @Override
    public boolean isLoaded() {
        return level != null && !isRemoved() && level.isLoaded(worldPosition);
    }

    @Override
    public boolean canConnect(net.minecraft.world.level.material.Fluid fluid, net.minecraft.core.Direction fromDir) {
        return fromDir != null;
    }


    //? if forge {
    @Override
    public @org.jetbrains.annotations.NotNull <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(
            net.minecraftforge.common.capabilities.Capability<T> cap, @Nullable Direction side) {
        if (cap == net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER) {
            return net.minecraftforge.common.util.LazyOptional.of(() -> new CoreInjectorFluidHandler(this)).cast();
        }
        return super.getCapability(cap, side);
    }
    //?} elif neoforge {
    /*@Override
    public <T> com.hbm_m.platform.LazyCap<T> getHbmCapability(com.hbm_m.platform.HbmCap<T> cap, @org.jetbrains.annotations.Nullable net.minecraft.core.Direction side) {
        if (cap == com.hbm_m.platform.HbmCap.FLUID_HANDLER) {
            return com.hbm_m.platform.LazyCap.of(() -> new CoreInjectorFluidHandler(this)).cast();
        }
        return super.getHbmCapability(cap, side);
    }
    *///?}

    /** Original: {@code range = 15}. */
    public static final int RANGE = 15;

    /** How far the beam reached last tick - for display only. */
    private int beam;

    public int getBeam() {
        return beam;
    }

    public static void tick(Level level, BlockPos pos, BlockState state, MachineCoreInjectorBlockEntity be) {
        if (level.isClientSide()) {
            return;
        }
        be.ensureNetworkInitialized();
        if (level.getGameTime() % 10L == 0L) {
            for (FluidTank tank : be.tanks) {
                for (Direction dir : Direction.values()) {
                    be.trySubscribe(tank.getTankType(), level, pos.relative(dir), dir);
                }
            }
        }
        be.applyIdentifiers();
        be.injectIntoCore(level, pos, state);
        // Original networkPackNT: beam length and tanks are synced to the client every tick (RenderCoreComponent)
        if (be.probeDue(5)) be.sendUpdateToClient();
    }

    /**
     * 1:1 port of the injection loop from {@code TileEntityCoreInjector.updateEntity}: the injector
     * searches along its facing direction for the first core and transfers its fuel into it.
     *
     * <p>Per tank: if the fuel matches what is already in the core, it tops it up. If the
     * core tank is <b>empty</b>, it adopts the injector's fluid type - allowing the injector
     * to dictate which fuel the core runs on.</p>
     */
    private void injectIntoCore(Level level, BlockPos pos, BlockState state) {
        beam = 0;

        // Нечего впрыскивать — 15-блочный марш до ядра не запускаем (каждый тик по 15 BE-чтений).
        if (tanks[TANK_DEUTERIUM].getFill() == 0 && tanks[TANK_TRITIUM].getFill() == 0) {
            return;
        }

        // Original: ForgeDirection.getOrientation(getBlockMetadata()) - the facing direction of the block.
        // The port block uses the full six-direction FACING (DFCOrientation) for this.
        net.minecraft.core.Direction dir;
        if (state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING)) {
            dir = state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING);
        } else if (state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING)) {
            dir = state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING);
        } else {
            dir = net.minecraft.core.Direction.NORTH;
        }
        for (int i = 1; i <= RANGE; i++) {
            BlockPos at = pos.relative(dir, i);
            net.minecraft.world.level.block.entity.BlockEntity te = level.getBlockEntity(at);

            if (te instanceof com.hbm_m.blockentity.machines.dfc.DFCCoreBlockEntity core) {
                FluidTank[] coreTanks = core.getTanks();

                for (int t = 0; t < 2 && t < coreTanks.length; t++) {
                    FluidTank own = tanks[t];
                    FluidTank target = coreTanks[t];

                    if (target.getTankType() != own.getTankType()) {
                        // Only an empty core tank can be reassigned.
                        if (target.getFill() != 0) continue;
                        target.setTankType(own.getTankType());
                    }

                    int moved = Math.min(own.getFill(), target.getMaxFill() - target.getFill());
                    if (moved <= 0) continue;

                    own.setFill(own.getFill() - moved);
                    target.setFill(target.getFill() + moved);
                    core.setChanged();
                }

                beam = i;
                setChanged();
                return;
            }

            // Original: a solid block stops the beam.
            if (!level.getBlockState(at).isAir()) return;
        }
    }

    /** Original: {@code tanks[0].setType(0, 1, slots); tanks[1].setType(2, 3, slots);} - fluid identifier in (0/2), out (1/3). */
    private void applyIdentifiers() {
        ItemStack[] slots = new ItemStack[4];
        for (int i = 0; i < 4; i++) slots[i] = inventory.getStackInSlot(i);
        boolean changed = tanks[TANK_DEUTERIUM].setType(0, 1, slots);
        changed |= tanks[TANK_TRITIUM].setType(2, 3, slots);
        if (changed) {
            for (int i = 0; i < 4; i++) inventory.setStackInSlot(i, slots[i] == null ? ItemStack.EMPTY : slots[i]);
            setChanged();
        }
    }

    @Nullable
    public FluidTank getTank(int index) {
        if (index < 0 || index >= tanks.length) return null;
        return tanks[index];
    }

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tanks[TANK_DEUTERIUM].writeToNBT(tag, "deuterium");
        tanks[TANK_TRITIUM].writeToNBT(tag, "tritium");
        tag.putInt("beam", beam);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        tanks[TANK_DEUTERIUM].readFromNBT(tag, "deuterium");
        tanks[TANK_TRITIUM].readFromNBT(tag, "tritium");
        beam = tag.getInt("beam");
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.hbm_m.core_injector");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return MachineCoreInjectorMenu.create(id, inv, this);
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.hbm_m.core_injector");
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        // Original: inputs 0/2 (fluid ID), 1/3 extract-only (SlotCraftingOutput)
        return slot == 0 || slot == 2;
    }

    /** 1:1 TileEntityCoreInjector.getRenderBoundingBox (render migration: Raptor's path culls by this box, whereas the old BER always rendered). */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return com.hbm_m.platform.RenderBounds.INFINITE;
    }
}
