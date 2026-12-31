package com.hbm_m.blockentity.machines;

import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.fluid.tank.FluidTank;
import com.hbm_m.inventory.menu.MachineArcWelderMenu;
import com.hbm_m.recipe.ArcWelderRecipe;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import com.hbm_m.platform.ModItemStackHandler;

public class MachineArcWelderBlockEntity extends BaseMachineBlockEntity implements com.hbm_m.api.fluids.IFluidStandardReceiverMK2, com.hbm_m.interfaces.IConditionalInvAccess, com.hbm_m.interfaces.IUpgradeInfoProvider, com.hbm_m.interfaces.IFluidCopiable {

    /** Original {@code setInventorySlotContents}: inserting an upgrade plays the plug-in sound. */
    @Override
    protected com.hbm_m.platform.ModItemStackHandler createInventoryHandler(int size) {
        return new com.hbm_m.platform.ModItemStackHandler(size) {
            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
                if (isCriticalSlot(slot)) sendUpdateToClient();
                net.minecraft.world.item.ItemStack stack = getStackInSlot(slot);
                if (level != null && !level.isClientSide && slot >= 6 && slot <= 7
                        && stack.getItem() instanceof com.hbm_m.item.industrial.ItemMachineUpgrade) {
                    level.playSound(null, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5,
                            com.hbm_m.sound.HbmSoundsNT.get("hbm:item.upgradePlug"), net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
                }
            }

            @Override
            public boolean isItemValid(int slot, @org.jetbrains.annotations.NotNull net.minecraft.world.item.ItemStack stack) {
                return isItemValidForSlot(slot, stack);
            }
        };
    }


    // ─── Slot map ─────────────────────────────────────────────────────────────
    public static final int SLOTS      = 8;
    public static final int SLOT_IN1   = 0, SLOT_IN2 = 1, SLOT_IN3 = 2;
    public static final int SLOT_OUT   = 3;
    public static final int SLOT_BAT   = 4;
    public static final int SLOT_FLUID = 5;   // Fluid-ID item (identifies accepted fluid)
    public static final int SLOT_UPG1  = 6, SLOT_UPG2 = 7;

    // ─── Energy constants ─────────────────────────────────────────────────────
    /** Original: {@code maxPower = 2_000}, without recipe {@code consumption = 100}; with recipe {@code maxPower = consumption * 20}. */
    public static final long MAX_ENERGY  = 2_000L;
    public static final long CONSUMPTION =   100L;
    /** Original nimmt beliebig viel an (bis maxPower). */
    private static final long RECEIVE_RATE = 1_000_000_000_000L;

    private static final java.util.Map<com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType, Integer> VALID_UPGRADES = java.util.Map.of(
            com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.SPEED, 3,
            com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.POWER, 3,
            com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.OVERDRIVE, 3);
    private final com.hbm_m.inventory.UpgradeManager upgradeManager = new com.hbm_m.inventory.UpgradeManager();

    // ─── Processing state ─────────────────────────────────────────────────────
    /** Original {@code display}: matching recipe result, synced for rendering only. */
    public ItemStack display = ItemStack.EMPTY;
    public int  progress    = 0;
    public int  processTime = 1;        // Original initial value; set by the recipe
    public long consumption = CONSUMPTION;

    // ─── Fluid tank ───────────────────────────────────────────────────────────
    /** Welding fluid (e.g. water, coolant). Capacity 24,000 mb as in the original. */
    public final FluidTank tank = new FluidTank(24_000);

    // ─── Constructor ──────────────────────────────────────────────────────────

    public MachineArcWelderBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ARC_WELDER_BE.get(), pos, state, SLOTS, MAX_ENERGY, RECEIVE_RATE);
    }

    /** Exposes the machine inventory for SlotItemHandler in the menu. */
    public com.hbm_m.platform.ModItemStackHandler getItemHandler() { return inventory; }

    // ─── Tick ─────────────────────────────────────────────────────────────────

    public static void tick(Level level, BlockPos pos, BlockState state, MachineArcWelderBlockEntity be) {
        if (level.isClientSide) return;

        // Original: power and fluid ports around the base
        be.ensureNetworkInitialized();
        if (level.getGameTime() % 20 == 0) be.subscribeFluid(level);

        // Charge from battery slot (extract energy from battery item in SLOT_BAT)
        com.hbm_m.api.energy.ItemEnergyAccess.getHbmProvider(
                be.inventory.getStackInSlot(SLOT_BAT)).ifPresent(provider -> {
            long want = be.capacity - be.energy;
            long got  = provider.extractEnergy(want, false);
            if (got > 0) be.energy += got;
        });

        // Original: tank.setType(5, slots) - fluid ID in slot 5 sets the fluid type
        ItemStack[] slotArr = new ItemStack[SLOTS];
        for (int i = 0; i < SLOTS; i++) slotArr[i] = be.inventory.getStackInSlot(i);
        be.tank.setType(SLOT_FLUID, slotArr);

        // Data-driven поиск рецепта: итерируем ArcWelderRecipe из RecipeManager (заменяет статику ArcWelderRecipes).
        ArcWelderRecipe recipe = be.findArcWelderRecipe(level);
        // Original serialize: the recipe output is sent to the client as display (renderer shows it on the table)
        be.display = recipe != null ? recipe.getOutput() : ItemStack.EMPTY;
        long intendedMaxPower;

        // 1:1 original: speed (red), efficiency (blue), overdrive (black)
        be.upgradeManager.checkSlots(be.inventory, SLOT_UPG1, SLOT_UPG2, VALID_UPGRADES);
        int redLevel = be.upgradeManager.getLevel(com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.SPEED);
        int blueLevel = be.upgradeManager.getLevel(com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.POWER);
        int blackLevel = be.upgradeManager.getLevel(com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.OVERDRIVE);

        if (recipe != null) {
            int duration = recipe.getDuration();
            long cons = recipe.getConsumption();
            be.processTime  = duration - (duration * redLevel / 6) + (duration * blueLevel / 3);
            be.consumption  = cons + (cons * redLevel) - (cons * blueLevel / 6);
            be.consumption *= (long) Math.pow(2, blackLevel);
            intendedMaxPower = be.consumption * 20;
        } else {
            be.progress = 0;
            be.consumption = CONSUMPTION;
            intendedMaxPower = MAX_ENERGY;
        }
        // Original: maxPower = max(intendedMaxPower, power)
        be.setEnergyCapacity(Math.max(intendedMaxPower, be.energy));
        // matchesFluid на ArcWelderRecipe заменяет прежний recipe.fluid.satisfiedBy(tank) (теперь FluidStack-based).
        boolean hasRecipe  = recipe != null && recipe.matchesFluid(be.tank);
        boolean canProcess = hasRecipe && be.energy >= be.consumption
                && be.canOutput(recipe.getOutput());

        if (canProcess) {
            be.progress += (1 + blackLevel);
            be.energy = Math.max(0, be.energy - be.consumption);

            // 1:1 port: a burst of sparks above the weld spot every two ticks, every
            // twentieth one as a full arc.
            if (level.getGameTime() % 2 == 0 && level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
                net.minecraft.core.Direction dir = state.hasProperty(
                        com.hbm_m.block.machines.MachineArcWelderBlock.FACING)
                        ? state.getValue(com.hbm_m.block.machines.MachineArcWelderBlock.FACING)
                        : net.minecraft.core.Direction.NORTH;

                net.minecraft.nbt.CompoundTag dPart = new net.minecraft.nbt.CompoundTag();
                dPart.putString("type", level.getGameTime() % 20 == 0 ? "tau" : "hadron");
                dPart.putByte("count", (byte) 5);

                com.hbm_m.particle.helper.IParticleCreator.sendPacket(serverLevel,
                        pos.getX() + 0.5 - dir.getStepX() * 0.5,
                        pos.getY() + 1.25,
                        pos.getZ() + 0.5 - dir.getStepZ() * 0.5,
                        25, dPart);
            }

            if (be.progress >= be.processTime) {
                be.progress = 0;
                be.processRecipe(recipe);
                be.setChanged();
            }
        } else {
            // Original: progress = 0 as soon as the recipe cannot run
            be.progress = 0;
        }

        // Anti-sync-spam: полный BE-пакет только при изменении отрисовываемого состояния
        // (энергия, ёмкость, потребление, прогресс/время крафта, отображаемый предмет, бак).
        long syncLo = com.hbm_m.recipe.index.CachedRecipeResolver.sign(7,
                be.energy,
                be.capacity,
                be.consumption,
                be.progress);
        long syncHi = com.hbm_m.recipe.index.CachedRecipeResolver.sign(8,
                be.processTime,
                com.hbm_m.platform.StackNbt.fingerprint(be.display),
                be.tank.getTankType() == null ? 0L : be.tank.getTankType().hashCode(),
                be.tank.getFill());
        be.syncIfStateChanged(syncLo, syncHi);
    }

    /** Consumes the matching input slots + fluid if applicable and places the result in SLOT_OUT. */
    private void processRecipe(ArcWelderRecipe recipe) {
        int[] inputSlots = { SLOT_IN1, SLOT_IN2, SLOT_IN3 };
        // Поглощение зеркалит matchesInputs: каждый требуемый ингредиент снимается со своего слота.
        boolean[] consumed = new boolean[recipe.getInputs().length];

        for (int slot : inputSlots) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            for (int i = 0; i < recipe.getInputs().length; i++) {
                if (consumed[i]) continue;
                if (recipe.getInputs()[i].test(stack) && stack.getCount() >= recipe.getInputCount(i)) {
                    inventory.extractItem(slot, recipe.getInputCount(i), false);
                    consumed[i] = true;
                    break;
                }
            }
        }

        recipe.consumeFluid(tank);

        ItemStack result = recipe.getOutput();
        ItemStack existing = inventory.getStackInSlot(SLOT_OUT);
        if (existing.isEmpty()) {
            inventory.setStackInSlot(SLOT_OUT, result);
        } else if (com.hbm_m.platform.StackNbt.sameItemSameTags(existing, result)) {
            existing.grow(result.getCount());
        }
    }

    public boolean canOutput() {
        return canOutput(null);
    }

    /** Empty output slot is always fine; a filled one must match the pending recipe's result and have room to grow. */
    private boolean canOutput(ItemStack result) {
        ItemStack out = inventory.getStackInSlot(SLOT_OUT);
        if (out.isEmpty()) return true;
        if (result == null) return false;
        return com.hbm_m.platform.StackNbt.sameItemSameTags(out, result) && out.getCount() + result.getCount() <= out.getMaxStackSize();
    }

    /** Кэшированный скан рецептов: подпись — фингерпринты значений трёх входных стаков (P4, value-keyed). */
    private final com.hbm_m.recipe.index.CachedRecipeResolver<ArcWelderRecipe> recipeResolver =
            new com.hbm_m.recipe.index.CachedRecipeResolver<>();

    /** Data-driven поиск ArcWelderRecipe по 3 входным слотам (заменяет статический ArcWelderRecipes.getRecipe). */
    @org.jetbrains.annotations.Nullable
    private ArcWelderRecipe findArcWelderRecipe(Level level) {
        ItemStack s0 = inventory.getStackInSlot(SLOT_IN1);
        ItemStack s1 = inventory.getStackInSlot(SLOT_IN2);
        ItemStack s2 = inventory.getStackInSlot(SLOT_IN3);
        long signature = com.hbm_m.recipe.index.CachedRecipeResolver.sign(6,
                com.hbm_m.platform.StackNbt.fingerprint(s0),
                com.hbm_m.platform.StackNbt.fingerprint(s1),
                com.hbm_m.platform.StackNbt.fingerprint(s2));
        return recipeResolver.resolve(level, ArcWelderRecipe.Type.INSTANCE, signature, (lvl, all) -> {
            // CONTRACT 1: сканер — только матч по входам; matchesFluid/canOutput/energy — per-tick вне сканера.
            for (ArcWelderRecipe recipe : all) {
                if (recipe.matchesInputs(s0, s1, s2)) return recipe;
            }
            return null;
        });
    }

    // ─── Progress helpers (for GUI) ───────────────────────────────────────────

    public int getProgressScaled(int scale) {
        return processTime > 0 ? progress * scale / processTime : 0;
    }

    public int getProgress()    { return progress;    }
    public int getMaxProgress() { return processTime; }

    // ─── Slot validation ──────────────────────────────────────────────────────

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        return slot != SLOT_OUT; // output is extraction-only
    }

    // ─── MenuProvider ─────────────────────────────────────────────────────────

    @Override
    protected Component getDefaultName() { return Component.translatable("block.hbm_m.arc_welder"); }
    @Override
    public Component getDisplayName()    { return getDefaultName(); }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return MachineArcWelderMenu.create(id, inv, this);
    }

    // ─── NBT ──────────────────────────────────────────────────────────────────

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        if (!display.isEmpty()) tag.put("display", com.hbm_m.platform.StackNbt.save(display, new CompoundTag(), registries));
        tag.putLong("consumption", consumption);
        tag.putInt("progress",    progress);
        tag.putInt("processTime", processTime);
        tank.writeToNBT(tag, "tank");
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        display = tag.contains("display") ? com.hbm_m.platform.StackNbt.parse(tag.getCompound("display"), registries) : ItemStack.EMPTY;
        consumption = tag.contains("consumption") ? tag.getLong("consumption") : CONSUMPTION;
        progress    = tag.getInt("progress");
        processTime = tag.getInt("processTime");
        if (processTime <= 0) processTime = 1;
        tank.readFromNBT(tag, "tank");
    }

    // ─── Ports (Original getConPos: power and fluid around the base) ──────────────────────────────────────

    private net.minecraft.core.BlockPos[] structureCells = null;

    /** All cells of the bottom layer; cables and pipes on any side of them count as a connection. */
    private net.minecraft.core.BlockPos[] baseCells() {
        if (structureCells != null) return structureCells;
        java.util.List<net.minecraft.core.BlockPos> cells = new java.util.ArrayList<>();
        cells.add(worldPosition);
        if (getBlockState().getBlock() instanceof com.hbm_m.interfaces.IMultiblockController ctrl
                && getBlockState().hasProperty(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING)) {
            net.minecraft.core.Direction facing = getBlockState().getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);
            var helper = ctrl.getStructureHelper();
            for (net.minecraft.core.BlockPos local : helper.getStructureMap().keySet()) {
                if (local.getY() == 0) cells.add(helper.getRotatedPos(worldPosition, local, facing));
            }
        }
        structureCells = cells.toArray(new net.minecraft.core.BlockPos[0]);
        return structureCells;
    }

    @Override
    protected net.minecraft.core.BlockPos[] getExtraEnergyPorts() {
        if (level == null || level.isClientSide) return new net.minecraft.core.BlockPos[0];
        return baseCells();
    }

    /** Original: {@code trySubscribe(tank.getTankType(), ...)} at all ports, every 20 ticks. */
    private void subscribeFluid(Level level) {
        if (tank.getTankType() == com.hbm_m.inventory.fluid.ModFluids.NONE.getSource()
                || tank.getTankType() == net.minecraft.world.level.material.Fluids.EMPTY) return;
        java.util.Set<net.minecraft.core.BlockPos> cells = new java.util.HashSet<>(java.util.Arrays.asList(baseCells()));
        for (net.minecraft.core.BlockPos cell : cells) {
            for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                net.minecraft.core.BlockPos n = cell.relative(dir);
                if (!cells.contains(n)) trySubscribe(tank.getTankType(), level, n, dir);
            }
        }
    }

    @Override public com.hbm_m.inventory.fluid.tank.FluidTank[] getAllTanks() { return new com.hbm_m.inventory.fluid.tank.FluidTank[] { tank }; }
    @Override public com.hbm_m.inventory.fluid.tank.FluidTank[] getReceivingTanks() { return new com.hbm_m.inventory.fluid.tank.FluidTank[] { tank }; }
    @Override public com.hbm_m.inventory.fluid.tank.FluidTank getTankToPaste() { return tank; }

    @Override
    public boolean canProvideInfo(com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType type, int level, boolean extendedInfo) {
        return type == com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.SPEED
                || type == com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.POWER
                || type == com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.OVERDRIVE;
    }

    @Override
    public void provideInfo(com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType type, int level,
                            java.util.List<Component> info, boolean extendedInfo) {
        info.add(com.hbm_m.interfaces.IUpgradeInfoProvider.getStandardLabel(com.hbm_m.block.ModBlocks.ARC_WELDER.get()));
        if (type == com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.SPEED) {
            info.add(Component.translatable(KEY_DELAY, "-" + (level * 100 / 6) + "%").withStyle(net.minecraft.ChatFormatting.GREEN));
            info.add(Component.translatable(KEY_CONSUMPTION, "+" + (level * 100) + "%").withStyle(net.minecraft.ChatFormatting.RED));
        }
        if (type == com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.POWER) {
            info.add(Component.translatable(KEY_CONSUMPTION, "-" + (level * 100 / 6) + "%").withStyle(net.minecraft.ChatFormatting.GREEN));
            info.add(Component.translatable(KEY_DELAY, "+" + (level * 100 / 3) + "%").withStyle(net.minecraft.ChatFormatting.RED));
        }
        if (type == com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.OVERDRIVE) {
            boolean blink = (System.currentTimeMillis() / 500L) % 2L == 0L;
            info.add(Component.literal("YES").withStyle(blink ? net.minecraft.ChatFormatting.RED : net.minecraft.ChatFormatting.DARK_GRAY));
        }
    }

    @Override
    public java.util.Map<com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType, Integer> getValidUpgrades() {
        return VALID_UPGRADES;
    }

    @Override
    public boolean isLoaded() {
        return level != null && !isRemoved() && level.isLoaded(worldPosition);
    }

    // ─── Original IConditionalInvAccess: red/yellow/green port cells on the base ────────────────────

    /** Original: red slot 0, yellow slot 1, green slot 2 (each plus output 3); all other cells have no access. */
    @Override
    public net.minecraftforge.items.IItemHandler getConditionalItemHandler(net.minecraft.core.BlockPos part, @org.jetbrains.annotations.Nullable net.minecraft.core.Direction side) {
        net.minecraft.world.level.block.state.BlockState state = getBlockState();
        net.minecraft.core.Direction dir = state.hasProperty(com.hbm_m.block.machines.MachineArcWelderBlock.FACING)
                ? state.getValue(com.hbm_m.block.machines.MachineArcWelderBlock.FACING) : net.minecraft.core.Direction.NORTH;
        net.minecraft.core.Direction rot = dir.getClockWise(); // ForgeDirection.getRotation(UP)
        net.minecraft.core.BlockPos c = worldPosition;

        // Rot
        if (part.equals(c.relative(rot)) || part.equals(c.relative(rot.getOpposite()).relative(dir.getOpposite())))
            return itemAccess(new int[] {0, 3});
        // Gelb
        if (part.equals(c.relative(dir.getOpposite())))
            return itemAccess(new int[] {1, 3});
        // Gruen
        if (part.equals(c.relative(rot.getOpposite())) || part.equals(c.relative(rot).relative(dir.getOpposite())))
            return itemAccess(new int[] {2, 3});

        return itemAccess(new int[] { });
    }

    @Override
    protected com.hbm_m.blockentity.SidedItemAccess.Rules createSidedItemRules() {
        return new com.hbm_m.blockentity.SidedItemAccess.Rules() {
            @Override public int[] accessibleSlots(net.minecraft.core.Direction side) { return new int[] { 1, 3 }; }
            @Override public boolean canInsert(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return slot < 3; }
            @Override public boolean canExtract(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return slot == SLOT_OUT; }
        };
    }

    private net.minecraftforge.items.IItemHandler itemAccess(int[] slots) {
        return com.hbm_m.blockentity.SidedItemAccess.fixed(() -> inventory, slots, (slot, stack) -> slot < 3, (slot, stack) -> slot == SLOT_OUT);
    }

    /** 1:1 TileEntityMachineArcWelder.getRenderBoundingBox (render migration: Raptor's path culls by this box, the old BER always rendered). */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return new net.minecraft.world.phys.AABB(worldPosition.getX() - 1, worldPosition.getY(), worldPosition.getZ() - 1, worldPosition.getX() + 2, worldPosition.getY() + 3, worldPosition.getZ() + 2);
    }
}
