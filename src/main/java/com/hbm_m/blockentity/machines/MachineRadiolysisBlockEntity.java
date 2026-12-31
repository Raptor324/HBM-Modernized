package com.hbm_m.blockentity.machines;

import com.hbm_m.platform.PlatformHooks;

import com.hbm_m.platform.StackNbt;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.hbm_m.api.fluids.IFluidStandardTransceiverMK2;
import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.fluid.tank.FluidTank;
import com.hbm_m.inventory.menu.MachineRadiolysisMenu;
import com.hbm_m.recipe.CrackingTowerRecipe;
import com.hbm_m.recipe.RadiolysisRecipe;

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
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import com.hbm_m.platform.ItemHooks;

/**
 * Radiolysis Collector: direct port of the fluid-cracking core mechanic from
 * {@code TileEntityMachineRadiolysis} (1.7.10 original).
 * <p>
 * <p>All of its output comes from ten
 * {@link com.hbm_m.item.machine.ItemRTGPellet RTG pellets}: their heat becomes energy
 * ({@code heat * 10} per tick) <b>and</b> determines how fast cracking occurs. Nothing runs at all
 * below heat 100, and the hotter it is, the shorter the interval - from thirty ticks
 * down to five. Anyone who wants to crack quickly must therefore burn expensive pellets.</p>
 *
 * Power and fluids connect at the four ports two blocks from the core; the fluid identifier (slot 10/11) sets
 * the input type. Starting at heat 200, every 100 ticks one contaminated item ({@code ntmContagion}) is
 * decontaminated, destroying food (except pancakes) in the process. The actual fluid-cracking logic (100mB input -&gt; two output fluids every
 * {@code CRACK_INTERVAL} ticks) is ported 1:1 from the original, including reusing the
 * cracking tower recipe table as in the original: dedicated {@link RadiolysisRecipe} entries first,
 * then fallback to {@link CrackingTowerRecipe}.
 */
public class MachineRadiolysisBlockEntity extends BaseMachineBlockEntity implements IFluidStandardTransceiverMK2 {

    /** Original: {@code slot_rtg = {0..9}} - die zehn Pelletplaetze. */
    public static final int[] SLOTS_RTG = { 0, 1, 2, 3, 4, 5, 6, 7, 8, 9 };
    /** Original: slots 10 and 11 are input and output for the fluid identifier. */
    public static final int SLOT_FLUID_ID = 10;
    public static final int SLOT_FLUID_ID_OUT = 11;
    /** Original: slots 12 and 13 irradiate items - no effect here, see Javadoc. */
    public static final int SLOT_IRRADIATE_IN = 12;
    public static final int SLOT_IRRADIATE_OUT = 13;
    /** Original: {@code chargeItemsFromTE(slots, 14, ...)} - charges a battery here. */
    public static final int SLOT_BATTERY = 14;
    private static final int SLOT_COUNT = 15;

    private static final long MAX_POWER = 1_000_000L;
    /** Original: {@code power += heat * 10}. */
    private static final int ENERGY_PER_HEAT = 10;
    /** Original: cracking only starts at this heat threshold. */
    private static final int CRACK_HEAT_MIN = 100;

    /** Original: {@code heat} - the sum of pellet heat. */
    private int heat = 0;

    private final FluidTank[] tanks = new FluidTank[3];

    public MachineRadiolysisBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RADIOLYSIS_BE.get(), pos, state, SLOT_COUNT, MAX_POWER, 0L, MAX_POWER);
        tanks[0] = new FluidTank(2_000);
        tanks[1] = new FluidTank(2_000);
        tanks[2] = new FluidTank(2_000);
    }

    public FluidTank[] getTanks() { return tanks; }

    /** The accumulated pellet heat - displayed by the GUI. */
    public int getHeat() { return heat; }

    public static void tick(Level level, BlockPos pos, BlockState state, MachineRadiolysisBlockEntity be) {
        if (level.isClientSide()) return;

        // 1:1: the pellets supply heat and age in the process; energy is generated from that.
        be.heat = com.hbm_m.item.machine.ItemRTGPellet.updateRTGs(be.inventory, SLOTS_RTG);
        be.setEnergyStored(Math.min(be.getMaxEnergyStored(),
                be.getEnergyStored() + (long) be.heat * ENERGY_PER_HEAT));

        // Original: chargeItemsFromTE - the slot outputs energy instead of drawing it.
        be.chargeItemInSlot(SLOT_BATTERY);

        // Original: tanks[0].setType(10, 11, slots) and setupTanks()
        ItemStack[] slots = new ItemStack[be.inventory.getSlots()];
        for (int i = 0; i < slots.length; i++) slots[i] = be.inventory.getStackInSlot(i);
        if (be.tanks[0].setType(SLOT_FLUID_ID, SLOT_FLUID_ID_OUT, slots)) {
            for (int i = 0; i < slots.length; i++) be.inventory.setStackInSlot(i, slots[i]);
        }
        be.setupTanks();

        // 1:1: {@code crackTime = max(-0.1 * (heat - 100) + 30, 5)} - the hotter, the more often.
        if (be.heat > CRACK_HEAT_MIN) {
            int crackTime = (int) Math.max(-0.1D * (be.heat - CRACK_HEAT_MIN) + 30D, 5D);
            if (level.getGameTime() % crackTime == 0) be.crack();

            if (be.heat >= 200 && level.getGameTime() % 100 == 0) be.sterilize();
        }

        if (level instanceof net.minecraft.server.level.ServerLevel world) {
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                BlockPos con = pos.relative(dir, 2);
                be.tryProvide(world, con.getX(), con.getY(), con.getZ(), dir);
                be.trySubscribe(be.tanks[0].getTankType(), level, con, dir);
                if (be.tanks[1].getFill() > 0) be.tryProvide(be.tanks[1], level, con, dir);
                if (be.tanks[2].getFill() > 0) be.tryProvide(be.tanks[2], level, con, dir);
            }
        }

        be.setChanged();
        be.sendUpdateToClient();
    }

    /** Результат радиолиза/крекинга: (жидкость A, mB, жидкость B, mB) — общий для обоих рецептов. */
    private record CrackResult(net.minecraft.world.level.material.Fluid outA, int amountA,
                               net.minecraft.world.level.material.Fluid outB, int amountB) {}

    /**
     * Data-driven поиск: сначала собственный RadiolysisRecipe (вода → пероксид+водород),
     * затем делегирование в CrackingTowerRecipe — как оригинальный RadiolysisRecipes
     * делегировал в CrackingRecipes.
     */
    @org.jetbrains.annotations.Nullable
    private CrackResult findCrackRecipe() {
        if (level == null) return null;
        RadiolysisRecipe own = RadiolysisRecipe.getRecipe(level, tanks[0].getTankType());
        if (own != null) {
            return new CrackResult(own.getOutputA(), own.getOutputAMb(),
                    own.getOutputB() != null ? own.getOutputB() : own.getOutputA(),
                    own.getOutputBMb());
        }
        CrackingTowerRecipe fallback = CrackingTowerRecipe.getRecipe(level, tanks[0].getTankType());
        if (fallback != null) {
            return new CrackResult(fallback.getOutputA(), fallback.getOutputAMb(),
                    fallback.getOutputB() != null ? fallback.getOutputB() : fallback.getOutputA(),
                    fallback.getOutputBMb());
        }
        return null;
    }

    private void crack() {
        CrackResult recipe = findCrackRecipe();
        if (recipe == null) return;

        int left = recipe.amountA();
        int right = recipe.amountB();

        if (tanks[0].getFill() >= 100 && hasSpace(left, right)) {
            tanks[0].drainMb(100);
            if (left > 0) tanks[1].fillMb(recipe.outA(), left);
            if (right > 0) tanks[2].fillMb(recipe.outB(), right);
        }
    }

    private void setupTanks() {
        CrackResult recipe = findCrackRecipe();
        net.minecraft.world.level.material.Fluid none = com.hbm_m.inventory.fluid.ModFluids.NONE.getSource();
        if (recipe != null) {
            tanks[1].setTankType(recipe.outA());
            tanks[2].setTankType(recipe.outB());
        } else {
            tanks[0].setTankType(none);
            tanks[1].setTankType(none);
            tanks[2].setTankType(none);
        }
    }

    /** Original {@code sterilize}: food burns up, contaminated items are moved decontaminated to slot 13. */
    private void sterilize() {
        ItemStack in = inventory.getStackInSlot(SLOT_IRRADIATE_IN);
        if (in.isEmpty()) return;

        if (ItemHooks.isEdible(in.getItem()) && in.getItem() != com.hbm_m.item.ModItems.PANCAKE.get()) {
            in = in.copy();
            in.shrink(1);
            inventory.setStackInSlot(SLOT_IRRADIATE_IN, in);
        }

        if (!checkIfValid()) return;

        in = inventory.getStackInSlot(SLOT_IRRADIATE_IN);
        ItemStack output = in.copy();
        output.setCount(1);
        StackNbt.removeKey(output, "ntmContagion");

        ItemStack out = inventory.getStackInSlot(SLOT_IRRADIATE_OUT);
        if (out.isEmpty()) {
            ItemStack rest = in.copy();
            rest.shrink(1);
            inventory.setStackInSlot(SLOT_IRRADIATE_IN, rest);
            inventory.setStackInSlot(SLOT_IRRADIATE_OUT, output);
        } else if (out.getItem() == output.getItem() && out.getCount() + 1 <= out.getMaxStackSize()) {
            ItemStack rest = in.copy();
            rest.shrink(1);
            inventory.setStackInSlot(SLOT_IRRADIATE_IN, rest);
            ItemStack grown = out.copy();
            grown.grow(1);
            StackNbt.removeKey(grown, "ntmContagion");
            inventory.setStackInSlot(SLOT_IRRADIATE_OUT, grown);
        }
    }

    private boolean checkIfValid() {
        ItemStack in = inventory.getStackInSlot(SLOT_IRRADIATE_IN);
        return !in.isEmpty() && StackNbt.has(in) && StackNbt.read(in).getBoolean("ntmContagion");
    }

    private boolean hasSpace(int left, int right) {
        return tanks[1].getFill() + left <= tanks[1].getMaxFill() && tanks[2].getFill() + right <= tanks[2].getMaxFill();
    }

    // ==================== IFluidUserMK2 / MK2-Netz ====================

    @Override
    public FluidTank[] getAllTanks() { return tanks; }

    @Override
    public FluidTank[] getSendingTanks() { return new FluidTank[] { tanks[1], tanks[2] }; }

    @Override
    public FluidTank[] getReceivingTanks() { return new FluidTank[] { tanks[0] }; }

    @Override
    public boolean isLoaded() {
        return level != null && !isRemoved() && level.isLoaded(worldPosition);
    }

    @Override
    public boolean canConnect(Fluid fluid, Direction fromDir) {
        return fromDir != null && fromDir != Direction.DOWN;
    }

    // ==================== NBT ====================

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tanks[0].writeToNBT(tag, "tank0");
        tanks[1].writeToNBT(tag, "tank1");
        tanks[2].writeToNBT(tag, "tank2");
        tag.putInt("heat", heat);
    }

    /** Original: 3x3x3 around the core. */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return new net.minecraft.world.phys.AABB(worldPosition.getX() - 1, worldPosition.getY(), worldPosition.getZ() - 1,
                worldPosition.getX() + 2, worldPosition.getY() + 3, worldPosition.getZ() + 2);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        tanks[0].readFromNBT(tag, "tank0");
        tanks[1].readFromNBT(tag, "tank1");
        tanks[2].readFromNBT(tag, "tank2");
        heat = tag.getInt("heat");
    }

    // ==================== GUI ====================

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.hbm_m.radiolysis");
    }

    @Override
    public @NotNull Component getDisplayName() {
        return getDefaultName();
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (slot >= SLOTS_RTG[0] && slot <= SLOTS_RTG[SLOTS_RTG.length - 1]) {
            return stack.getItem() instanceof com.hbm_m.item.machine.ItemRTGPellet;
        }
        return switch (slot) {
            case SLOT_FLUID_ID -> true;
            // Original: the output slot accepts nothing, it only outputs.
            case SLOT_FLUID_ID_OUT, SLOT_IRRADIATE_OUT -> false;
            case SLOT_IRRADIATE_IN -> true;
            case SLOT_BATTERY -> isEnergyReceiverItem(stack);
            default -> false;
        };
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return MachineRadiolysisMenu.create(id, inv, this);
    }

    /** Original {@code ISidedInventory}: slots {0-9, 12, 13}; pellets and items to irradiate in, depleted pellets and result out. */
    @Override
    protected com.hbm_m.blockentity.SidedItemAccess.Rules createSidedItemRules() {
        return new com.hbm_m.blockentity.SidedItemAccess.Rules() {
            @Override public int[] accessibleSlots(net.minecraft.core.Direction side) { return new int[] { 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 12, 13 }; }
            @Override public boolean canInsert(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return slot == 12 || (slot < 10 && stack.getItem() instanceof com.hbm_m.item.machine.ItemRTGPellet); }
            @Override public boolean canExtract(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return (slot < 10 && stack.getItem() instanceof com.hbm_m.item.machine.ItemRTGPelletDepleted) || slot == 13; }
        };
    }
}
