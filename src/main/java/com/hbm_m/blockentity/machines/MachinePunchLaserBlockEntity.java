package com.hbm_m.blockentity.machines;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.inventory.fluid.tank.FluidTank;
import com.hbm_m.inventory.menu.MachinePunchLaserMenu;
import com.hbm_m.platform.recipe.RecipeHooks;
import com.hbm_m.recipe.PressRecipe;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * PL-5000 Stanz-Laser-Anlage: kombinierte Stanz- und Laserschneidmaschine mit Belader und Entladung.
 *
 * <p>Arbeitet die Pressen-Rezepte ab ({@code hbm_m:press}): im Werkzeugslot steckt ein Stempel, der hier nicht
 * verschleisst (Revolverwerkzeug statt Handpresse). Jeder Durchgang verbraucht Strom, Stickstoff als Schneidgas und
 * etwas CO2 als Lasergas - wie die echte CO2-Laseranlage. Ohne beide Gase steht die Maschine.</p>
 */
public class MachinePunchLaserBlockEntity extends BaseMachineBlockEntity
        implements com.hbm_m.api.fluids.IFluidStandardReceiverMK2, com.hbm_m.interfaces.IConditionalInvAccess {

    // ─── Slots ────────────────────────────────────────────────────────────────
    public static final int SLOTS = 6;
    public static final int SLOT_TOOL = 0, SLOT_IN = 1, SLOT_OUT = 2, SLOT_BAT = 3, SLOT_UPG1 = 4, SLOT_UPG2 = 5;

    // ─── Kenndaten ────────────────────────────────────────────────────────────
    public static final int BASE_DURATION = 60;          // Ticks je Teil
    public static final long BASE_CONSUMPTION = 300L;    // HE/Tick
    public static final long MAX_ENERGY = 100_000L;
    public static final int N2_PER_OP = 100;             // mB Stickstoff (Schneidgas) je Teil
    public static final int CO2_PER_OP = 10;             // mB CO2 (Lasergas) je Teil
    /** Schnellster Animationsdurchgang in Ticks; kuerzere Bearbeitungszeiten laufen optisch nicht mit. */
    private static final int MIN_CYCLE = 40;
    private static final long RECEIVE_RATE = 1_000_000_000_000L;

    private static final java.util.Map<com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType, Integer> VALID_UPGRADES = java.util.Map.of(
            com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.SPEED, 3,
            com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.POWER, 3,
            com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.OVERDRIVE, 3);
    private final com.hbm_m.inventory.UpgradeManager upgradeManager = new com.hbm_m.inventory.UpgradeManager();

    public final FluidTank nitrogen = new FluidTank(ModFluids.NITROGEN.getSource(), 16_000);
    public final FluidTank co2 = new FluidTank(ModFluids.CARBONDIOXIDE.getSource(), 8_000);

    public int progress = 0;
    public int processTime = BASE_DURATION;
    public long consumption = BASE_CONSUMPTION;
    /** Laeuft gerade ein Teil (fuer Renderer und GUI synchronisiert). */
    public boolean working = false;

    /** Fortschritt je Tick (Uebertakter), fuer den Animationstakt synchronisiert. */
    private int progressStep = 1;

    // Client: Animationsdurchgang 0..1 (0 = Ruhelage), prevCycle kann nach dem Umlauf negativ sein
    private float cycle = 0F, prevCycle = 0F;

    public MachinePunchLaserBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PUNCH_LASER_BE.get(), pos, state, SLOTS, MAX_ENERGY, RECEIVE_RATE);
    }

    @Override
    protected com.hbm_m.platform.ModItemStackHandler createInventoryHandler(int size) {
        return new com.hbm_m.platform.ModItemStackHandler(size) {
            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
                if (isCriticalSlot(slot)) sendUpdateToClient();
            }

            @Override
            public boolean isItemValid(int slot, @org.jetbrains.annotations.NotNull ItemStack stack) {
                return isItemValidForSlot(slot, stack);
            }
        };
    }

    public com.hbm_m.platform.ModItemStackHandler getItemHandler() { return inventory; }

    // ─── Tick ─────────────────────────────────────────────────────────────────

    public static void tick(Level level, BlockPos pos, BlockState state, MachinePunchLaserBlockEntity be) {
        if (level.isClientSide) {
            be.clientTick();
            return;
        }

        be.ensureNetworkInitialized();
        if (level.getGameTime() % 20 == 0) be.subscribeFluids(level);

        com.hbm_m.api.energy.ItemEnergyAccess.getHbmProvider(be.inventory.getStackInSlot(SLOT_BAT)).ifPresent(provider -> {
            long got = provider.extractEnergy(be.capacity - be.energy, false);
            if (got > 0) be.energy += got;
        });

        be.upgradeManager.checkSlots(be.inventory, SLOT_UPG1, SLOT_UPG2, VALID_UPGRADES);
        int red = be.upgradeManager.getLevel(com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.SPEED);
        int blue = be.upgradeManager.getLevel(com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.POWER);
        int black = be.upgradeManager.getLevel(com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.OVERDRIVE);
        be.processTime = Math.max(5, BASE_DURATION - (BASE_DURATION * red / 4) + (BASE_DURATION * blue / 3));
        be.consumption = (BASE_CONSUMPTION + BASE_CONSUMPTION * red - BASE_CONSUMPTION * blue / 6) * (long) Math.pow(2, black);

        PressRecipe recipe = be.findRecipe(level);
        boolean canProcess = recipe != null
                && be.energy >= be.consumption
                && be.nitrogen.getFill() >= N2_PER_OP
                && be.co2.getFill() >= CO2_PER_OP
                && be.canOutput(recipe.getResultItemSafe());

        if (canProcess) {
            be.working = true;
            be.progressStep = 1 + black;
            be.progress += be.progressStep;
            be.energy -= be.consumption;
            if (be.progress >= be.processTime) {
                be.progress = 0;
                be.inventory.extractItem(SLOT_IN, 1, false);
                be.nitrogen.setFill(be.nitrogen.getFill() - N2_PER_OP);
                be.co2.setFill(be.co2.getFill() - CO2_PER_OP);
                ItemStack result = recipe.getResultItemSafe().copy();
                ItemStack out = be.inventory.getStackInSlot(SLOT_OUT);
                if (out.isEmpty()) be.inventory.setStackInSlot(SLOT_OUT, result);
                else out.grow(result.getCount());
                be.setChanged();
            }
        } else {
            be.working = false;
            be.progress = 0;
        }

        long syncLo = be.energy * 31L + be.progress;
        long syncHi = com.hbm_m.recipe.index.CachedRecipeResolver.sign(11,
                be.processTime, be.working ? 1 : 0, be.nitrogen.getFill(), be.co2.getFill());
        be.syncIfStateChanged(syncLo, syncHi);
    }

    // ─── Rezepte ──────────────────────────────────────────────────────────────

    private long recipeKey = Long.MIN_VALUE;
    @Nullable private PressRecipe cachedRecipe;

    /** Pressen-Rezept zu Stempel (Werkzeugslot) und Material; Ergebnis gecacht, bis sich einer der beiden Slots aendert. */
    @Nullable
    private PressRecipe findRecipe(Level level) {
        ItemStack tool = inventory.getStackInSlot(SLOT_TOOL);
        ItemStack in = inventory.getStackInSlot(SLOT_IN);
        if (tool.isEmpty() || in.isEmpty()) return null;
        long key = com.hbm_m.recipe.index.CachedRecipeResolver.sign(12,
                com.hbm_m.platform.StackNbt.fingerprint(tool), com.hbm_m.platform.StackNbt.fingerprint(in));
        if (key != recipeKey) {
            recipeKey = key;
            cachedRecipe = null;
            for (PressRecipe r : RecipeHooks.getAllRecipes(level, PressRecipe.Type.INSTANCE)) {
                var ing = r.getIngredients();
                if (ing.size() >= 2 && ing.get(0).test(tool) && ing.get(1).test(in)) {
                    cachedRecipe = r;
                    break;
                }
            }
        }
        return cachedRecipe;
    }

    /** Werkzeugslot nimmt nur Stempel, die in mindestens einem Pressen-Rezept vorkommen. */
    private boolean isTool(ItemStack stack) {
        if (level == null) return true;
        for (PressRecipe r : RecipeHooks.getAllRecipes(level, PressRecipe.Type.INSTANCE)) {
            var ing = r.getIngredients();
            if (!ing.isEmpty() && ing.get(0).test(stack)) return true;
        }
        return false;
    }

    private boolean canOutput(ItemStack result) {
        ItemStack out = inventory.getStackInSlot(SLOT_OUT);
        if (out.isEmpty()) return true;
        return com.hbm_m.platform.StackNbt.sameItemSameTags(out, result)
                && out.getCount() + result.getCount() <= out.getMaxStackSize();
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        return switch (slot) {
            case SLOT_TOOL -> isTool(stack);
            case SLOT_OUT -> false;
            case SLOT_BAT -> com.hbm_m.api.energy.ItemEnergyAccess.isEnergySource(stack);
            case SLOT_UPG1, SLOT_UPG2 -> stack.getItem() instanceof com.hbm_m.item.industrial.ItemMachineUpgrade;
            default -> true;
        };
    }

    // ─── GUI-/Renderer-Hilfen ─────────────────────────────────────────────────

    public int getProgressScaled(int scale) { return processTime > 0 ? progress * scale / processTime : 0; }

    /**
     * Ein Animationsdurchgang je Teil, im Takt des Fortschritts. Steht die Maschine, laeuft der angefangene Durchgang
     * noch zu Ende, damit Greifer und Blech nicht auf halbem Weg haengen bleiben.
     */
    private void clientTick() {
        prevCycle = cycle;
        if (!working && cycle <= 0F) return;

        float ticks = (float) processTime / progressStep;
        cycle += 1F / Math.max(MIN_CYCLE, ticks);
        if (working && ticks >= MIN_CYCLE) {
            // sanft an den Fortschritt heranziehen, auf dem kuerzeren Weg um den Umlauf herum; nie rueckwaerts
            float error = (float) progress / processTime - cycle;
            error -= Math.round(error);
            cycle = Math.max(prevCycle, cycle + error * 0.1F);
        }
        if (cycle >= 1F) {
            prevCycle -= 1F;
            cycle = working ? cycle - 1F : 0F;
        }
    }

    /** Stand des Animationsdurchgangs 0..1, 0 = Ruhelage (nur Client). */
    public float getCycle(float partialTick) {
        float c = prevCycle + (cycle - prevCycle) * partialTick;
        return c < 0F ? c + 1F : c;
    }

    /** Bleche im Eingang, fuer den Stapel im Renderer. */
    public int getInputCount() { return inventory.getStackInSlot(SLOT_IN).getCount(); }

    public int getInputMax() { return inventory.getStackInSlot(SLOT_IN).getMaxStackSize(); }

    /** Der Blechstapel im Renderer haengt am Eingang, auch wenn die Maschine steht. */
    @Override
    protected boolean isCriticalSlot(int slot) { return slot == SLOT_IN; }

    @Override protected Component getDefaultName() { return Component.translatable("block.hbm_m.punch_laser"); }
    @Override public Component getDisplayName() { return getDefaultName(); }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new MachinePunchLaserMenu(id, inv, this);
    }

    // ─── NBT ──────────────────────────────────────────────────────────────────

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putInt("progress", progress);
        tag.putInt("processTime", processTime);
        tag.putInt("progressStep", progressStep);
        tag.putBoolean("working", working);
        nitrogen.writeToNBT(tag, "n2");
        co2.writeToNBT(tag, "co2");
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        progress = tag.getInt("progress");
        processTime = Math.max(1, tag.getInt("processTime"));
        progressStep = Math.max(1, tag.getInt("progressStep"));
        working = tag.getBoolean("working");
        nitrogen.readFromNBT(tag, "n2");
        co2.readFromNBT(tag, "co2");
    }

    // ─── Anschluesse: Strom und beide Gase an jeder Zelle der unteren Lage ──────

    private BlockPos[] structureCells = null;

    private BlockPos[] baseCells() {
        if (structureCells != null) return structureCells;
        java.util.List<BlockPos> cells = new java.util.ArrayList<>();
        cells.add(worldPosition);
        if (getBlockState().getBlock() instanceof com.hbm_m.interfaces.IMultiblockController ctrl
                && getBlockState().hasProperty(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING)) {
            net.minecraft.core.Direction facing = getBlockState().getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);
            var helper = ctrl.getStructureHelper();
            for (BlockPos local : helper.getStructureMap().keySet()) {
                if (local.getY() == 0) cells.add(helper.getRotatedPos(worldPosition, local, facing));
            }
        }
        structureCells = cells.toArray(new BlockPos[0]);
        return structureCells;
    }

    @Override
    protected BlockPos[] getExtraEnergyPorts() {
        if (level == null || level.isClientSide) return new BlockPos[0];
        return baseCells();
    }

    private void subscribeFluids(Level level) {
        java.util.Set<BlockPos> cells = new java.util.HashSet<>(java.util.Arrays.asList(baseCells()));
        for (BlockPos cell : cells) {
            for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                BlockPos n = cell.relative(dir);
                if (cells.contains(n)) continue;
                trySubscribe(nitrogen.getTankType(), level, n, dir);
                trySubscribe(co2.getTankType(), level, n, dir);
            }
        }
    }

    @Override public FluidTank[] getAllTanks() { return new FluidTank[] { nitrogen, co2 }; }
    @Override public FluidTank[] getReceivingTanks() { return new FluidTank[] { nitrogen, co2 }; }

    @Override
    public boolean isLoaded() {
        return level != null && !isRemoved() && level.isLoaded(worldPosition);
    }

    // ─── Item-Zugriff: Rohmaterial rein (Belader), Fertigteile raus (Entladung) ─────────────────────────

    //? if forge {
    @Override
    public net.minecraftforge.items.IItemHandler getConditionalItemHandler(BlockPos part, @Nullable net.minecraft.core.Direction side) {
        return itemAccess();
    }

    @Override
    public @org.jetbrains.annotations.NotNull <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(@org.jetbrains.annotations.NotNull net.minecraftforge.common.capabilities.Capability<T> cap, @Nullable net.minecraft.core.Direction side) {
        if (cap == net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER && side != null) {
            net.minecraftforge.items.IItemHandler h = itemAccess();
            return net.minecraftforge.common.util.LazyOptional.of(() -> h).cast();
        }
        return super.getCapability(cap, side);
    }

    private net.minecraftforge.items.IItemHandler itemAccess() {
        return com.hbm_m.blockentity.SidedItemAccess.fixed(() -> inventory, new int[] { SLOT_IN, SLOT_OUT },
                (slot, stack) -> slot == SLOT_IN, (slot, stack) -> slot == SLOT_OUT);
    }
    //?} elif neoforge {
    /*@Override
    public net.minecraftforge.items.IItemHandler getConditionalItemHandler(BlockPos part, @Nullable net.minecraft.core.Direction side) {
        return itemAccess();
    }

    @Override
    public <T> com.hbm_m.platform.LazyCap<T> getHbmCapability(com.hbm_m.platform.HbmCap<T> cap, @Nullable net.minecraft.core.Direction side) {
        if (cap == com.hbm_m.platform.HbmCap.ITEM_HANDLER && side != null) {
            net.minecraftforge.items.IItemHandler h = itemAccess();
            return com.hbm_m.platform.LazyCap.of(() -> h).cast();
        }
        return super.getHbmCapability(cap, side);
    }

    private net.minecraftforge.items.IItemHandler itemAccess() {
        return com.hbm_m.blockentity.SidedItemAccess.fixed(() -> inventory, new int[] { SLOT_IN, SLOT_OUT },
                (slot, stack) -> slot == SLOT_IN, (slot, stack) -> slot == SLOT_OUT);
    }
    *///?}

    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return new net.minecraft.world.phys.AABB(worldPosition.getX() - 8, worldPosition.getY(), worldPosition.getZ() - 8,
                worldPosition.getX() + 9, worldPosition.getY() + 5, worldPosition.getZ() + 9);
    }
}
