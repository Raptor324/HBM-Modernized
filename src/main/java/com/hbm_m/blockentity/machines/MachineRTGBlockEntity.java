package com.hbm_m.blockentity.machines;

import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.interfaces.IEnergyModeHolder;
import com.hbm_m.inventory.menu.MachineRTGMenu;
import com.hbm_m.item.machine.ItemRTGPellet;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

/**
 * 1:1 port of {@code TileEntityMachineRTG} (1.7.10): fifteen slots for RTG pellets,
 * whose heat sums up and converts into energy.
 *
 * <p>The original formula is remarkably concise: {@code heat} is the sum of pellet heat,
 * capped at {@link #HEAT_MAX}, and each tick {@code heat * 5} energy is added. The
 * generator has neither a recipe nor progress - it simply runs as long as pellets are inside.</p>
 *
 * <p>The pellets <b>decay</b> in the process: each tick subtracts one from their lifetime, the
 * heat output decreases with remaining lifetime, and at the end the depleted pellet remains.
 * A lead pellet heats at 600 and burns out in minutes, a radium pellet heats at 3 and lasts
 * for years - see {@link ItemRTGPellet}.</p>
 */
public class MachineRTGBlockEntity extends BaseMachineBlockEntity implements IEnergyModeHolder {

    /** Original: {@code slots = new ItemStack[15]}. */
    public static final int INVENTORY_SIZE = 15;

    /** Original: {@code heatMax = rtgDecay() ? 600 : 200}. */
    private static final int HEAT_MAX = com.hbm_m.config.VersatileConfig.rtgDecay() ? 600 : 200;
    /** Original: {@code powerMax = 100000}. */
    private static final long MAX_POWER = 100_000L;
    /** Original: {@code power += heat * 5}. */
    private static final int ENERGY_PER_HEAT = 5;

    /** All fifteen slots - in the original {@code slot_io}. */
    private static final int[] ALL_SLOTS = java.util.stream.IntStream.range(0, INVENTORY_SIZE).toArray();

    private int heat = 0;

    protected final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> heat;
                case 1 -> HEAT_MAX;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) { }

        @Override
        public int getCount() {
            return 2;
        }
    };

    public MachineRTGBlockEntity(BlockPos pos, BlockState state) {
        // Pure generator: accepts nothing, outputs everything.
        super(ModBlockEntities.MACHINE_RTG_BE.get(), pos, state, INVENTORY_SIZE, MAX_POWER, 0L, MAX_POWER);
    }

    @Override
    public int getCurrentMode() {
        return 2; // Output only - the power network treats the block as a generator.
    }

    public static void tick(Level level, BlockPos pos, BlockState state, MachineRTGBlockEntity be) {
        if (level.isClientSide()) return;

        be.ensureNetworkInitialized();

        // 1:1: RTGUtil.updateRTGs sums the heat and ages each pellet in the process.
        int heat = ItemRTGPellet.updateRTGs(be.inventory, ALL_SLOTS);

        be.heat = Math.min(heat, HEAT_MAX);

        if (be.heat > 0) {
            be.setEnergyStored(Math.min(be.getMaxEnergyStored(),
                    be.getEnergyStored() + (long) be.heat * ENERGY_PER_HEAT));
        }

        // P6: голый setChanged()+sendUpdateToClient убран — setEnergyStored больше не синхронизирует
        // сам; пакет уходит только когда изменилась отрисовываемая пара (энергия, heat). Полный RTG
        // с выгоревшими (heat == 0) и заполненным буфером полностью замолкает.
        be.syncIfStateChanged(be.getEnergyStored(), be.heat);
    }

    public int getHeat() {
        return heat;
    }

    /** Original: {@code getHeatScaled} / {@code getPowerScaled}. */
    public int getHeatScaled(int scale) {
        return HEAT_MAX <= 0 ? 0 : (heat * scale) / HEAT_MAX;
    }

    public long getPowerScaled(int scale) {
        long max = getMaxEnergyStored();
        return max <= 0 ? 0 : (getEnergyStored() * scale) / max;
    }

    public ContainerData getContainerData() {
        return data;
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        // Original: isItemValidForSlot akzeptiert ausschliesslich ItemRTGPellet.
        return stack.getItem() instanceof ItemRTGPellet;
    }

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putInt("heat", heat);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        heat = tag.getInt("heat");
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.hbm_m.machine_rtg");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new MachineRTGMenu(id, inv, this);
    }

    /** Original {@code ISidedInventory}: all 15 slots; neither insertion nor extraction via automation. */
    @Override
    protected com.hbm_m.blockentity.SidedItemAccess.Rules createSidedItemRules() {
        return new com.hbm_m.blockentity.SidedItemAccess.Rules() {
            @Override public int[] accessibleSlots(net.minecraft.core.Direction side) { return com.hbm_m.blockentity.SidedItemAccess.range(0, 14); }
            @Override public boolean canInsert(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return false; }
            @Override public boolean canExtract(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return false; }
        };
    }
}
