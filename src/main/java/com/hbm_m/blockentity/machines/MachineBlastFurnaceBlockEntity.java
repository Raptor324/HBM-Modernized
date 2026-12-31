package com.hbm_m.blockentity.machines;

import com.hbm_m.api.fluids.IFluidStandardTransceiverMK2;
import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.machines.MachineBlastFurnaceBlock;
import com.hbm_m.blockentity.BaseHbmBlockEntity;
import com.hbm_m.blockentity.IMuffleable;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.inventory.fluid.tank.FluidTank;
import com.hbm_m.inventory.menu.MachineBlastFurnaceMenu;
import com.hbm_m.module.ModuleBurnTime;
import com.hbm_m.platform.ModItemStackHandler;
import com.hbm_m.recipe.index.CachedRecipeResolver;
import com.hbm_m.recipe.BlastFurnaceRecipe;
import com.hbm_m.platform.recipe.RecipeInputWrapper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import com.hbm_m.platform.StackNbt;
import com.hbm_m.platform.LevelHooks;

//? if forge {
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
//?}
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;

/**
 * Доменная печь (обновлённая версия из оригинала).
 * Мультиблок 3x7x3 с семью портами, буфер топлива (38400, расход 800 на операцию),
 * бак воздушного дутья (ускорение до 5x) и бак дымовых газов.
 */
public class MachineBlastFurnaceBlockEntity extends BaseHbmBlockEntity implements MenuProvider, IFluidStandardTransceiverMK2, IMuffleable {

    public static final int SLOT_COUNT = 5;
    public static final int FUEL_SLOT = 0;
    public static final int INPUT_SLOT_FIRST = 1;
    public static final int INPUT_SLOT_SECOND = 2;
    public static final int OUTPUT_SLOT_FIRST = 3;
    public static final int OUTPUT_SLOT_SECOND = 4;

    public static final int FUEL_RATE = 800;
    public static final int MAX_FUEL = 38_400;
    public static final int AIR_CAPACITY_MB = 4_000;
    public static final int FLUE_CAPACITY_MB = 1_000;
    /** 1.7.10 {@code FLUE_GAS}: 8 mB Abgas pro Tick Laufzeit, pro Vorgang also 8 * Dauer / Tempo. */
    public static final int FLUE_GAS = 8;

    /** 1.7.10 {@code burnModule}: wood gives 0 heat, all other non-container furnace fuels work. */
    public static final ModuleBurnTime BURN_MODULE = new ModuleBurnTime()
            .setWoodHeatMod(0D);

    private boolean muffled = false;

    @Override public boolean isMuffled() { return muffled; }
    @Override public void setMuffled(boolean muffled) { this.muffled = muffled; setChanged(); }

    private final ModItemStackHandler itemHandler = new ModItemStackHandler(SLOT_COUNT) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return switch (slot) {
                case FUEL_SLOT -> isFuel(stack);
                case OUTPUT_SLOT_FIRST, OUTPUT_SLOT_SECOND -> false;
                case INPUT_SLOT_FIRST -> {
                    ItemStack other = itemHandler.getStackInSlot(INPUT_SLOT_SECOND);
                    yield other.isEmpty() || !StackNbt.sameItemSameTags(other, stack);
                }
                case INPUT_SLOT_SECOND -> {
                    ItemStack other = itemHandler.getStackInSlot(INPUT_SLOT_FIRST);
                    yield other.isEmpty() || !StackNbt.sameItemSameTags(other, stack);
                }
                default -> false;
            };
        }
    };

    private final FluidTank airTank = new FluidTank(ModFluids.AIRBLAST.getSource(), AIR_CAPACITY_MB);
    private final FluidTank flueTank = new FluidTank(ModFluids.FLUE.getSource(), FLUE_CAPACITY_MB);

    private double progress;
    private double speed;
    private int fuel;
    private boolean progressing;

    private static final int DATA_COUNT = 7;
    private static final int DATA_PROGRESS = 0;
    private static final int DATA_SPEED = 1;
    private static final int DATA_FUEL_LO = 2;
    private static final int DATA_FUEL_HI = 3;
    private static final int DATA_AIR = 4;
    private static final int DATA_FLUE = 5;
    private static final int DATA_PROGRESSING = 6;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                // Scaled to 10_000 (not 1_000_000) so it fits in 16-bit signed short DataSlot sync.
                case DATA_PROGRESS -> (int) Math.round(progress * 10_000D);
                case DATA_SPEED -> (int) Math.round(speed * 1_000D);
                // Split 32-bit fuel (up to 38_400 > Short.MAX_VALUE) across two 16-bit slots.
                case DATA_FUEL_LO -> fuel & 0xFFFF;
                case DATA_FUEL_HI -> (fuel >>> 16) & 0xFFFF;
                case DATA_AIR -> airTank.getFluidAmountMb();
                case DATA_FLUE -> flueTank.getFluidAmountMb();
                case DATA_PROGRESSING -> progressing ? 1 : 0;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            switch (index) {
                case DATA_PROGRESS -> progress = Mth.clamp(value / 10_000D, 0D, 1D);
                case DATA_SPEED -> speed = value / 1_000D;
                case DATA_FUEL_LO -> fuel = (fuel & 0xFFFF0000) | (value & 0xFFFF);
                case DATA_FUEL_HI -> fuel = (fuel & 0x0000FFFF) | ((value & 0xFFFF) << 16);
                case DATA_AIR -> airTank.setFluid(ModFluids.AIRBLAST.getSource(), Math.max(0, value));
                case DATA_FLUE -> flueTank.setFluid(ModFluids.FLUE.getSource(), Math.max(0, value));
                case DATA_PROGRESSING -> progressing = value != 0;
            }
        }

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    };

    public MachineBlastFurnaceBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MACHINE_BLAST_FURNACE_BE.get(), pos, state);
    }

    public ModItemStackHandler getInventory() {
        return itemHandler;
    }

    public FluidTank getAirTank() {
        return airTank;
    }

    public FluidTank getFlueTank() {
        return flueTank;
    }

    public double getProgress() {
        return progress;
    }

    public double getSpeed() {
        return speed;
    }

    public int getFuel() {
        return fuel;
    }

    public boolean isProgressing() {
        return progressing;
    }

    public ContainerData getData() {
        return data;
    }

    /**
     * Sided automation handler matching 1.7.10 {@code TileEntityMachineBlastFurnace}:
     * slots 0/1/2 insert-only (with repetition prevention and NT recipe ingredient check on 1/2),
     * slots 3/4 extract-only.
     */
    private final class AutomationItemHandler implements IItemHandler {
        @Override public int getSlots() { return itemHandler.getSlots(); }
        @Override public @NotNull ItemStack getStackInSlot(int slot) { return itemHandler.getStackInSlot(slot); }
        @Override public int getSlotLimit(int slot) { return itemHandler.getSlotLimit(slot); }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            if (!itemHandler.isItemValid(slot, stack)) return false;
            if (slot == INPUT_SLOT_FIRST || slot == INPUT_SLOT_SECOND) {
                return matchesAnyNtRecipeInput(stack);
            }
            return slot == FUEL_SLOT;
        }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            if (!isItemValid(slot, stack)) return stack;
            return itemHandler.insertItem(slot, stack, simulate);
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (slot != OUTPUT_SLOT_FIRST && slot != OUTPUT_SLOT_SECOND) return ItemStack.EMPTY;
            return itemHandler.extractItem(slot, amount, simulate);
        }
    }

    private final AutomationItemHandler automationItemHandler = new AutomationItemHandler();

    private boolean matchesAnyNtRecipeInput(ItemStack stack) {
        if (stack.isEmpty() || level == null) return false;
        for (BlastFurnaceRecipe recipe : com.hbm_m.recipe.index.ModRecipeIndex.of(level.getRecipeManager())
                .getAll(BlastFurnaceRecipe.Type.INSTANCE)) {
            if (!recipe.isNT()) continue;
            for (var ing : recipe.getIngredients()) {
                if (ing.test(stack)) return true;
            }
        }
        return false;
    }

    //? if forge {
    private LazyOptional<IFluidHandler> lazyFluidHandler = LazyOptional.empty();
    private LazyOptional<IItemHandler> lazyItemHandler = LazyOptional.empty();

    @Override
    public void onLoad() {
        super.onLoad();
        lazyFluidHandler = LazyOptional.of(() -> new CombinedFluidHandler());
        lazyItemHandler = LazyOptional.of(() -> automationItemHandler);
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.FLUID_HANDLER) {
            return lazyFluidHandler.cast();
        }
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            return lazyItemHandler.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        lazyFluidHandler.invalidate();
        lazyItemHandler.invalidate();
    }

    /** Заполнение - только дутьё, слив - только дымовые газы (как в оригинале). */
    private class CombinedFluidHandler implements IFluidHandler {
        @Override public int getTanks() { return 2; }
        @Override public FluidStack getFluidInTank(int tank) {
            if (tank == 0 && !airTank.isEmpty()) return new FluidStack(airTank.getStoredFluid(), airTank.getFluidAmountMb());
            if (tank == 1 && !flueTank.isEmpty()) return new FluidStack(flueTank.getStoredFluid(), flueTank.getFluidAmountMb());
            return FluidStack.EMPTY;
        }
        @Override public int getTankCapacity(int tank) { return tank == 0 ? AIR_CAPACITY_MB : tank == 1 ? FLUE_CAPACITY_MB : 0; }
        @Override public boolean isFluidValid(int tank, FluidStack stack) {
            return tank == 0 && !stack.isEmpty() && stack.getFluid() == ModFluids.AIRBLAST.getSource();
        }
        @Override public int fill(FluidStack resource, FluidAction action) {
            if (resource.isEmpty() || resource.getFluid() != ModFluids.AIRBLAST.getSource()) return 0;
            return airTank.fillMb(resource.getFluid(), resource.getAmount(), action.simulate());
        }
        @Override public FluidStack drain(FluidStack resource, FluidAction action) {
            if (resource.isEmpty() || resource.getFluid() != flueTank.getStoredFluid()) return FluidStack.EMPTY;
            return drain(resource.getAmount(), action);
        }
        @Override public FluidStack drain(int maxDrain, FluidAction action) {
            int drained = flueTank.drainMb(maxDrain, action.simulate());
            if (drained <= 0) return FluidStack.EMPTY;
            return new FluidStack(ModFluids.FLUE.getSource(), drained);
        }
    }
    //?} elif neoforge {
    /*private com.hbm_m.platform.LazyCap<net.minecraftforge.fluids.capability.IFluidHandler> lazyFluidHandler = com.hbm_m.platform.LazyCap.empty();
    private com.hbm_m.platform.LazyCap<IItemHandler> lazyItemHandler = com.hbm_m.platform.LazyCap.empty();

    @Override
    public void onLoad() {
        super.onLoad();
        lazyFluidHandler = com.hbm_m.platform.LazyCap.of(() -> new CombinedFluidHandler());
        lazyItemHandler = com.hbm_m.platform.LazyCap.of(() -> automationItemHandler);
    }

    @Override
    public <T> com.hbm_m.platform.LazyCap<T> getHbmCapability(com.hbm_m.platform.HbmCap<T> cap, @org.jetbrains.annotations.Nullable net.minecraft.core.Direction side) {
        if (cap == com.hbm_m.platform.HbmCap.FLUID_HANDLER) {
            return lazyFluidHandler.cast();
        }
        if (cap == com.hbm_m.platform.HbmCap.ITEM_HANDLER) {
            return lazyItemHandler.cast();
        }
        return super.getHbmCapability(cap, side);
    }

    @Override
    public void invalidateHbmCaps() {
        super.invalidateHbmCaps();
        lazyFluidHandler.invalidate();
        lazyItemHandler.invalidate();
    }

    /^* Заполнение - только дутьё, слив - только дымовые газы (как в оригинале). ^/
    private class CombinedFluidHandler implements net.minecraftforge.fluids.capability.IFluidHandler {
        @Override public int getTanks() { return 2; }
        @Override public net.minecraftforge.fluids.FluidStack getFluidInTank(int tank) {
            if (tank == 0 && !airTank.isEmpty()) return new net.minecraftforge.fluids.FluidStack(airTank.getStoredFluid(), airTank.getFluidAmountMb());
            if (tank == 1 && !flueTank.isEmpty()) return new net.minecraftforge.fluids.FluidStack(flueTank.getStoredFluid(), flueTank.getFluidAmountMb());
            return net.minecraftforge.fluids.FluidStack.EMPTY;
        }
        @Override public int getTankCapacity(int tank) { return tank == 0 ? AIR_CAPACITY_MB : tank == 1 ? FLUE_CAPACITY_MB : 0; }
        @Override public boolean isFluidValid(int tank, net.minecraftforge.fluids.FluidStack stack) {
            return tank == 0 && !stack.isEmpty() && stack.getFluid() == ModFluids.AIRBLAST.getSource();
        }
        @Override public int fill(net.minecraftforge.fluids.FluidStack resource, FluidAction action) {
            if (resource.isEmpty() || resource.getFluid() != ModFluids.AIRBLAST.getSource()) return 0;
            return airTank.fillMb(resource.getFluid(), resource.getAmount(), action.simulate());
        }
        @Override public net.minecraftforge.fluids.FluidStack drain(net.minecraftforge.fluids.FluidStack resource, FluidAction action) {
            if (resource.isEmpty() || resource.getFluid() != flueTank.getStoredFluid()) return net.minecraftforge.fluids.FluidStack.EMPTY;
            return drain(resource.getAmount(), action);
        }
        @Override public net.minecraftforge.fluids.FluidStack drain(int maxDrain, FluidAction action) {
            int drained = flueTank.drainMb(maxDrain, action.simulate());
            if (drained <= 0) return net.minecraftforge.fluids.FluidStack.EMPTY;
            return new net.minecraftforge.fluids.FluidStack(ModFluids.FLUE.getSource(), drained);
        }
    }
    *///?}

    @Override
    public @Nullable Object getItemHandler(@Nullable Direction side) {
        return side == null ? itemHandler : automationItemHandler;
    }

    @Override
    public @Nullable Object getFluidHandler(@Nullable Direction side) {
        //? if forge {
        return lazyFluidHandler.resolve().orElse(null);
        //?} else {
        /*return new com.hbm_m.api.fluids.NeoForgeFluidHandlerMK2(this);
         *///?}
    }

    // ==================== IFluidUserMK2 ====================

    @Override
    public com.hbm_m.inventory.fluid.tank.FluidTank[] getAllTanks() {
        return new com.hbm_m.inventory.fluid.tank.FluidTank[] { airTank, flueTank };
    }

    @Override
    public com.hbm_m.inventory.fluid.tank.FluidTank[] getReceivingTanks() {
        return new com.hbm_m.inventory.fluid.tank.FluidTank[] { airTank };
    }

    @Override
    public com.hbm_m.inventory.fluid.tank.FluidTank[] getSendingTanks() {
        return new com.hbm_m.inventory.fluid.tank.FluidTank[] { flueTank };
    }

    @Override
    public boolean isLoaded() {
        return level != null && !isRemoved() && level.isLoaded(worldPosition);
    }

    @Override
    public boolean canConnect(Fluid fluid, Direction fromDir) {
        if (fromDir == null) return false;
        return fluid == ModFluids.AIRBLAST.getSource() || fluid == ModFluids.FLUE.getSource();
    }

    @Override
    public long getProviderSpeed(Fluid fluid, int pressure) {
        return Math.max(flueTank.getFluidAmountMb() * 50L / FLUE_CAPACITY_MB, 8L);
    }

    // ==================== TICK ====================

    @Override public int getFloorCount() { return 2 * 2; }
    @Override public BlockPos getFloorPosFromIndex(int index) { return this.standardFloor3x3(index); }

    public static void tick(Level level, BlockPos pos, BlockState state, MachineBlastFurnaceBlockEntity entity) {
        if (level.isClientSide()) {
            entity.clientTick(level, pos);
        } else {
            entity.serverTick((ServerLevel) level, pos, state);
        }
    }

    private void serverTick(ServerLevel level, BlockPos pos, BlockState state) {
        // 1.7.10 setupFluidPorts(getPorts()): 4 base sides, 2 front blast-air ports (y+3, y+5), 1 top chimney (y+6)
        Direction facing = state.hasProperty(MachineBlastFurnaceBlock.FACING)
                ? state.getValue(MachineBlastFurnaceBlock.FACING) : Direction.NORTH;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos neighbor = pos.relative(side, 2);
            trySubscribe(ModFluids.AIRBLAST.getSource(), level, neighbor, side);
            if (flueTank.getFill() > 0) tryProvide(flueTank, level, neighbor, side);
        }
        BlockPos front3 = pos.relative(facing, 2).above(3);
        trySubscribe(ModFluids.AIRBLAST.getSource(), level, front3, facing);
        if (flueTank.getFill() > 0) tryProvide(flueTank, level, front3, facing);

        BlockPos front5 = pos.relative(facing, 2).above(5);
        trySubscribe(ModFluids.AIRBLAST.getSource(), level, front5, facing);
        if (flueTank.getFill() > 0) tryProvide(flueTank, level, front5, facing);

        BlockPos top = pos.above(7);
        trySubscribe(ModFluids.AIRBLAST.getSource(), level, top, Direction.UP);
        if (flueTank.getFill() > 0) tryProvide(flueTank, level, top, Direction.UP);

        this.checkTilt(TiltType.CONFIG, false);
        loadFuel();

        boolean wasProgressing = progressing;
        speed = 0D;
        BlastFurnaceRecipe recipe = findRecipe();
        // NTM Space: && breatheAir(1) - ohne Space-Addon immer true
        if (!this.tilted && recipe != null && canProcess(recipe) && breatheAir(1)) {
            speed = Mth.clamp(1D + airTank.getFluidAmountMb() * 8D / AIR_CAPACITY_MB, 1D, 5D);
            progressing = true;
            progress += speed / recipe.getDuration();
            if (progress >= 1D) {
                process(recipe);
                progress = 0D;
            }
            if (level.random.nextInt(10) == 0 && !this.muffled) {
                LevelHooks.playSound(level, pos, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS,
                        1.0F, 0.5F + level.random.nextFloat() * 0.25F);
            }
        } else {
            progressing = false;
            progress = 0D;
        }

        // Воздушное дутьё рассеивается (5% в тик)
        if (!airTank.isEmpty()) {
            int remaining = (int) (airTank.getFluidAmountMb() * 0.95D);
            if (remaining > 0) {
                airTank.setFluid(ModFluids.AIRBLAST.getSource(), remaining);
            } else {
                airTank.setFluid(null, 0);
            }
        }

        if (wasProgressing != progressing) {
            level.setBlock(pos, state.setValue(MachineBlastFurnaceBlock.LIT, progressing), 3);
        }

        // Anti-sync-spam: setChanged + полный BE-пакет только при изменении отрисовываемого
        // состояния (прогресс/скорость/топливо/баки/прогресс = isLit). Подпись покрывает всё,
        // что пишет writeNbtData, кроме инвентаря — слоты сами зовут setChanged через
        // onContentsChanged и меняются только вместе с прогрессом.
        long lo = (int) Math.round(progress * 1_000_000D);
        lo = lo * 31L + (int) Math.round(speed * 1_000D);
        lo = lo * 31L + fuel;
        long hi = progressing ? 1L : 0L;
        hi = hi * 31L + airTank.getFluidAmountMb();
        hi = hi * 31L + flueTank.getFluidAmountMb();
        syncIfStateChanged(lo, hi);
    }

    private void clientTick(Level level, BlockPos pos) {
        if (!progressing) return;
        if (!level.getBlockState(pos.above(7)).isAir()) return;
        if ((level.getGameTime() & 1L) == 0L) {
            level.addParticle(ParticleTypes.LAVA,
                    pos.getX() + 0.25D + level.random.nextDouble() * 0.5D,
                    pos.getY() + 7.25D,
                    pos.getZ() + 0.25D + level.random.nextDouble() * 0.5D,
                    0D, 0D, 0D);
            if (flueTank.getFluidAmountMb() >= FLUE_CAPACITY_MB) {
                level.addParticle(ParticleTypes.LARGE_SMOKE,
                        pos.getX() + 0.5D + (level.random.nextDouble() - 0.5D) * 0.25D,
                        pos.getY() + 7D,
                        pos.getZ() + 0.5D + (level.random.nextDouble() - 0.5D) * 0.25D,
                        0D, 0.1D, 0D);
            }
        }
    }

    // ==================== FUEL ====================

    private void loadFuel() {
        ItemStack stack = itemHandler.getStackInSlot(FUEL_SLOT);
        if (stack.isEmpty()) return;
        int value = getFuelValue(stack);
        if (value <= 0 || value > MAX_FUEL - fuel) return;
        fuel += value;

        Item remaining = stack.getItem().getCraftingRemainingItem();
        ItemStack remainder = remaining != null ? new ItemStack(remaining) : ItemStack.EMPTY;
        stack.shrink(1);
        if (stack.isEmpty()) {
            itemHandler.setStackInSlot(FUEL_SLOT, remainder);
        }
        setChanged();
    }

    public static boolean isFuel(ItemStack stack) {
        return getFuelValue(stack) > 0;
    }

    /** 1.7.10 {@code TileEntityMachineBlastFurnace.getBurnTime}: ModuleBurnTime (wood=0), rejects container items. */
    private static int getFuelValue(ItemStack stack) {
        if (stack.isEmpty() || stack.hasCraftingRemainingItem()) return 0;
        int baseTime = BURN_MODULE.getBurnTime(stack);
        if (baseTime <= 0) return 0;
        return BURN_MODULE.getBurnHeat(baseTime, stack);
    }

    // ==================== PROCESSING ====================

    /** Кэшированный скан рецептов: подпись — оба входных слота. */
    private final CachedRecipeResolver<BlastFurnaceRecipe> recipeResolver = new CachedRecipeResolver<>();

    /** Data-driven поиск BlastFurnaceRecipe по обоим входным слотам (NT-рецепты нового Hochofens). */
    @Nullable
    private BlastFurnaceRecipe findRecipe() {
        Level level = getLevel();
        if (level == null) return null;
        long signature = CachedRecipeResolver.sign(1,
                StackNbt.fingerprint(itemHandler.getStackInSlot(INPUT_SLOT_FIRST)),
                StackNbt.fingerprint(itemHandler.getStackInSlot(INPUT_SLOT_SECOND)));
        return recipeResolver.resolve(level, BlastFurnaceRecipe.Type.INSTANCE, signature, (lvl, all) -> {
            if (itemHandler.getStackInSlot(INPUT_SLOT_FIRST).isEmpty()
                    && itemHandler.getStackInSlot(INPUT_SLOT_SECOND).isEmpty()) {
                return null;
            }
            SimpleContainer inventory = new SimpleContainer(itemHandler.getSlots());
            for (int i = 0; i < itemHandler.getSlots(); i++) {
                inventory.setItem(i, itemHandler.getStackInSlot(i));
            }
            RecipeInputWrapper wrapper = new RecipeInputWrapper(inventory);
            for (BlastFurnaceRecipe recipe : all) {
                if (recipe.isNT() && recipe.matchesRecipe(wrapper, lvl)) {
                    return recipe;
                }
            }
            return null;
        });
    }

    private boolean canProcess(BlastFurnaceRecipe recipe) {
        if (fuel < FUEL_RATE) return false;
        if (!canAcceptOutput(OUTPUT_SLOT_FIRST, recipe.getResultItemSafe())) return false;
        return canAcceptOutput(OUTPUT_SLOT_SECOND, recipe.getSecondaryOutputSafe());
    }

    private boolean canAcceptOutput(int slot, ItemStack output) {
        if (output.isEmpty()) return true;
        ItemStack existing = itemHandler.getStackInSlot(slot);
        if (existing.isEmpty()) return true;
        if (!StackNbt.sameItemSameTags(existing, output)) return false;
        return existing.getCount() + output.getCount() <= existing.getMaxStackSize();
    }

    private void process(BlastFurnaceRecipe recipe) {
        ItemStack primary = recipe.getResultItemSafe();
        ItemStack secondary = recipe.getSecondaryOutputSafe();

        addOutput(OUTPUT_SLOT_FIRST, primary);
        addOutput(OUTPUT_SLOT_SECOND, secondary);

        // Mengen des Rezepts (z. B. 2 Eisenbarren + 1 Sand), Zutaten in beliebiger Reihenfolge
        int[] use = recipe.getConsumption(itemHandler.getStackInSlot(INPUT_SLOT_FIRST), itemHandler.getStackInSlot(INPUT_SLOT_SECOND));
        if (use == null) use = new int[] {1, 1};
        if (use[0] > 0) itemHandler.extractItem(INPUT_SLOT_FIRST, use[0], false);
        if (use[1] > 0) itemHandler.extractItem(INPUT_SLOT_SECOND, use[1], false);

        fuel -= FUEL_RATE;

        // 1.7.10: Abgas 8 mB/t ueber die Laufzeit; was nicht in den Tank passt, wird freigesetzt
        // (FluidTrait.onRelease SPILL -> Russ im Verschmutzungsraster).
        int flue = flueTank.getFluidAmountMb() + (int) (FLUE_GAS * (recipe.getDuration() / speed));
        int spill = flue - FLUE_CAPACITY_MB;
        flueTank.setFluid(ModFluids.FLUE.getSource(), Math.min(flue, FLUE_CAPACITY_MB));
        if (spill > 0 && !level.isClientSide()) {
            com.hbm_m.inventory.fluid.trait.FluidTrait.onRelease(level, worldPosition, ModFluids.FLUE.getSource(), flueTank,
                    com.hbm_m.inventory.fluid.trait.FluidTrait.FluidReleaseType.SPILL, spill);
            ((ServerLevel) level).sendParticles(ParticleTypes.LARGE_SMOKE,
                    worldPosition.getX() + 0.5D, worldPosition.getY() + 7D, worldPosition.getZ() + 0.5D,
                    Math.max(1, spill / 20), 0.2D, 0.2D, 0.2D, 0.01D);
        }

        setChanged();
    }

    private void addOutput(int slot, ItemStack output) {
        if (output.isEmpty()) return;
        ItemStack existing = itemHandler.getStackInSlot(slot);
        if (existing.isEmpty()) {
            itemHandler.setStackInSlot(slot, output.copy());
        } else {
            existing.grow(output.getCount());
            itemHandler.setStackInSlot(slot, existing);
        }
    }

    // ==================== INVENTORY / MENU ====================

    public void drops() {
        SimpleContainer inventory = new SimpleContainer(itemHandler.getSlots());
        for (int i = 0; i < itemHandler.getSlots(); i++) {
            inventory.setItem(i, itemHandler.getStackInSlot(i));
        }
        Containers.dropContents(this.level, this.worldPosition, inventory);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.hbm_m.machine_blast_furnace");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new MachineBlastFurnaceMenu(containerId, playerInventory, this, this.data);
    }

    // ==================== NBT ====================

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        tag.put("inventory", itemHandler.serialize( registries));
        tag.putDouble("bf_progress", progress);
        tag.putDouble("bf_speed", speed);
        tag.putInt("bf_fuel", fuel);
        tag.putBoolean("bf_progressing", progressing);
        tag.putBoolean("muffled", muffled);
        airTank.writeToNBT(tag, "tank_air");
        flueTank.writeToNBT(tag, "tank_flue");
        super.writeNbtData(tag, registries);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        itemHandler.deserialize(tag.getCompound("inventory"), registries);
        progress = Mth.clamp(tag.getDouble("bf_progress"), 0D, 1D);
        speed = tag.getDouble("bf_speed");
        fuel = Mth.clamp(tag.getInt("bf_fuel"), 0, MAX_FUEL);
        progressing = tag.getBoolean("bf_progressing");
        muffled = tag.getBoolean("muffled");
        airTank.readFromNBT(tag, "tank_air");
        flueTank.readFromNBT(tag, "tank_flue");
    }

    //? if forge {
    @Override
    //?}
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return new net.minecraft.world.phys.AABB(
                worldPosition.getX() - 1, worldPosition.getY(), worldPosition.getZ() - 1,
                worldPosition.getX() + 2, worldPosition.getY() + 7, worldPosition.getZ() + 2);
    }
}
