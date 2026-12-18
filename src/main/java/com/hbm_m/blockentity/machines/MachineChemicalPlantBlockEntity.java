package com.hbm_m.blockentity.machines;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import java.util.List;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.hbm_m.api.fluids.IFluidStandardReceiverMK2;
import com.hbm_m.api.fluids.IFluidStandardTransceiverMK2;
import com.hbm_m.api.fluids.IFluidUserMK2;
import com.hbm_m.block.machines.MachineChemicalPlantBlock;
import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.interfaces.IFrameSupportable;
import com.hbm_m.interfaces.IUpgradeInfoProvider;
import com.hbm_m.multiblock.MultiblockFrameHelper;
import com.hbm_m.multiblock.MultiblockStructureHelper;
import com.hbm_m.inventory.UpgradeManager;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.inventory.fluid.tank.FluidTank;
import com.hbm_m.inventory.menu.MachineChemicalPlantMenu;
import com.hbm_m.item.fekal_electric.ItemCreativeBattery;
import com.hbm_m.item.industrial.ItemMachineUpgrade;
import com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType;
import com.hbm_m.module.machine.MachineModuleChemplant;
import com.hbm_m.recipe.ChemicalPlantRecipe;
import com.hbm_m.sound.ClientSoundBootstrap;

import dev.architectury.fluid.FluidStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
//? if forge {
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidActionResult;
import net.minecraftforge.fluids.FluidUtil;
//?}
import net.minecraftforge.fluids.capability.IFluidHandler;

/**
 * Chemical Plant BlockEntity - порт с 1.7.10.
 * 22 слота, 6 FluidTank (3 input, 3 output), энергия.
 * Логика крафтов - заглушка.
 */
@SuppressWarnings("UnstableApiUsage")
public class MachineChemicalPlantBlockEntity extends BaseMachineBlockEntity
        implements IFrameSupportable, IUpgradeInfoProvider, IFluidStandardTransceiverMK2,
        com.hbm_m.api.redstoneoverradio.IRORValueProvider, com.hbm_m.api.redstoneoverradio.IRORInteractive {

    private static final String CHEMICAL_PLANT_SOUND_INSTANCE = "com.hbm_m.sound.ChemicalPlantSoundInstance";

    private static final int SLOT_COUNT = 22;
    private static final int SLOT_BATTERY = 0;
    private static final int SLOT_SCHEMATIC = 1;
    private static final int SLOT_UPGRADE_START = 2;
    private static final int SLOT_UPGRADE_END = 3;
    private static final int SLOT_SOLID_INPUT_START = 4;
    private static final int SLOT_SOLID_INPUT_END = 6;
    private static final int SLOT_SOLID_OUTPUT_START = 7;
    private static final int SLOT_SOLID_OUTPUT_END = 9;
    private static final int SLOT_FLUID_INPUT_START = 10;
    private static final int SLOT_FLUID_INPUT_END = 12;
    private static final int SLOT_FLUID_INPUT_EMPTY_START = 13;
    private static final int SLOT_FLUID_INPUT_EMPTY_END = 15;
    private static final int SLOT_FLUID_OUTPUT_START = 16;
    private static final int SLOT_FLUID_OUTPUT_END = 18;
    private static final int SLOT_FLUID_OUTPUT_EMPTY_START = 19;
    private static final int SLOT_FLUID_OUTPUT_EMPTY_END = 21;

    private static final int TANK_CAPACITY = 24_000;
    private static final long MAX_POWER = 100_000;

    private final FluidTank[] inputTanks = new FluidTank[3];
    private final FluidTank[] outputTanks = new FluidTank[3];
    private boolean tanksDirty = false;

    private MachineModuleChemplant module;
    private final UpgradeManager upgradeManager = new UpgradeManager();

    private static final java.util.Map<UpgradeType, Integer> VALID_UPGRADES = java.util.Map.of(
            UpgradeType.SPEED, 3,
            UpgradeType.POWER, 3,
            UpgradeType.OVERDRIVE, 3
    );

    private float anim = 0.0F;
    private float prevAnim = 0.0F;

    protected final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> module != null ? module.getProgressInt() : 0;
                case 1 -> module != null ? module.getMaxProgress() : 100;
                case 2 -> (int) (getEnergyStored() & 0xFFFFFFFFL);
                case 3 -> (int) ((getEnergyStored() >> 32) & 0xFFFFFFFFL);
                case 4 -> (int) (getMaxEnergyStored() & 0xFFFFFFFFL);
                case 5 -> (int) ((getMaxEnergyStored() >> 32) & 0xFFFFFFFFL);
                case 6 -> module != null && module.getDidProcess() ? 1 : 0;
                default -> 0;
            };
        }
        @Override public void set(int index, int value) {}
        @Override public int getCount() { return 7; }
    };

    @Override
    public void checkForFrame() {
        if (level != null && !level.isClientSide) {
            MultiblockStructureHelper.updateFrameForController(level, worldPosition);
        }
    }

    @Override
    public boolean setFrameVisible(boolean visible) {
        if (level != null && !level.isClientSide) {
            return MultiblockFrameHelper.applyFrameToBlockState(level, worldPosition, visible);
        }
        return false;
    }

    @Override
    public boolean isFrameVisible() {
        return MultiblockFrameHelper.isFrameVisible(getBlockState());
    }

    //? if forge {
    @Override
            //?}
    public AABB getRenderBoundingBox() {
        BlockState state = getBlockState();
        BlockPos p1 = worldPosition.offset(-1, 0, -1);
        BlockPos p2 = worldPosition.offset(2, 3, 2);
        if (!(state.getBlock() instanceof MachineChemicalPlantBlock block)) {
            return new AABB(p1.getX(), p1.getY(), p1.getZ(), p2.getX(), p2.getY(), p2.getZ());
        }
        var structureHelper = block.getStructureHelper();
        var structureMap = structureHelper.getStructureMap();
        if (structureMap == null || structureMap.isEmpty()) {
            return new AABB(p1.getX(), p1.getY(), p1.getZ(), p2.getX(), p2.getY(), p2.getZ());
        }
        int minX = 0, minY = 0, minZ = 0;
        int maxX = 0, maxY = 0, maxZ = 0;
        for (BlockPos offset : structureMap.keySet()) {
            minX = Math.min(minX, offset.getX());
            minY = Math.min(minY, offset.getY());
            minZ = Math.min(minZ, offset.getZ());
            maxX = Math.max(maxX, offset.getX());
            maxY = Math.max(maxY, offset.getY());
            maxZ = Math.max(maxZ, offset.getZ());
        }
        double margin = 1.5;
        return new AABB(
                worldPosition.getX() + minX - margin,
                worldPosition.getY() + minY - margin,
                worldPosition.getZ() + minZ - margin,
                worldPosition.getX() + maxX + 1 + margin,
                worldPosition.getY() + maxY + 1 + margin,
                worldPosition.getZ() + maxZ + 1 + margin
        );
    }

    public MachineChemicalPlantBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CHEMICAL_PLANT_BE.get(), pos, state, SLOT_COUNT, MAX_POWER, MAX_POWER);

        for (int i = 0; i < 3; i++) {
            inputTanks[i] = new FluidTank(TANK_CAPACITY) {
                @Override
                public void onContentsChanged() {
                    setChanged();
                    tanksDirty = true;
                }
            };
            outputTanks[i] = new FluidTank(TANK_CAPACITY) {
                @Override
                public void onContentsChanged() {
                    setChanged();
                    tanksDirty = true;
                }
            };
        }

        this.module = new MachineModuleChemplant(
                this, inventory,
                new int[]{SLOT_SOLID_INPUT_START, SLOT_SOLID_INPUT_START + 1, SLOT_SOLID_INPUT_START + 2},
                new int[]{SLOT_SOLID_OUTPUT_START, SLOT_SOLID_OUTPUT_START + 1, SLOT_SOLID_OUTPUT_START + 2},
                inputTanks, outputTanks,
                this.level);
    }

    /** Original IEnergyReceiverMK2: Ladetempo = Speichergroesse (der Speicher waechst mit dem Rezept). */
    @Override
    public long getReceiveSpeed() {
        return getMaxEnergyStored();
    }

    public static void tick(Level level, BlockPos pos, BlockState state, MachineChemicalPlantBlockEntity entity) {
        entity.prevAnim = entity.anim;

        if (level.isClientSide) {
            // Модуль создаётся в конструкторе с level=null (BE ещё не привязан к миру),
            // на сервере он обновляется каждый тик; на клиенте тоже нужно обновлять,
            // иначе peekRecipe(level) всегда возвращает null и визуал/цвет берётся только из fallback.
            entity.module.setLevel(level);
            if (entity.isChemplantEffectsActive()) {
                entity.anim++;
            }
            entity.clientTick();
            return;
        }

        entity.ensureNetworkInitialized();
        entity.module.setLevel(level);
        ChemicalPlantRecipe capRecipe = entity.module.peekRecipe(level);
        long desiredCap = MAX_POWER;
        if (capRecipe != null) {
            desiredCap = Math.max(desiredCap, capRecipe.getPowerConsumption() * 100L);
        }
        desiredCap = Math.max(desiredCap, entity.getEnergyStored());
        if (desiredCap != entity.getMaxEnergyStored()) {
            entity.setEnergyCapacity(desiredCap);
        }

        entity.chargeFromBattery();
        entity.upgradeManager.checkSlots(entity.inventory, SLOT_UPGRADE_START, SLOT_UPGRADE_END, VALID_UPGRADES);
        entity.transferFluidsFromItems();
        entity.transferFluidsToItems();

        if (level.getGameTime() % 10L == 0L) {
            entity.updateEnergyDelta(entity.getEnergyStored());
        }

        int s = Math.min(entity.upgradeManager.getLevel(UpgradeType.SPEED), 3);
        int p = Math.min(entity.upgradeManager.getLevel(UpgradeType.POWER), 3);
        int o = Math.min(entity.upgradeManager.getLevel(UpgradeType.OVERDRIVE), 3);

        double speed = 1.0 + s / 3.0 + o;
        double pow = 1.0 - 0.25 * p + s + (10.0 / 3.0) * o;

        ItemStack blueprint = entity.inventory.getStackInSlot(SLOT_SCHEMATIC);
        boolean dirty = entity.module.updateAndGetDirty(speed, pow, true, blueprint);

        if (entity.module.getDidProcess()) {
            ItemStack maybeSword = entity.inventory.getStackInSlot(SLOT_BATTERY);
            // Original: meteorite_sword_machined -> meteorite_sword_treated im Batterieplatz
            if (!maybeSword.isEmpty() && maybeSword.is(com.hbm_m.item.ModItems.METEORITE_SWORD_MACHINED.get())) {
                entity.inventory.setStackInSlot(SLOT_BATTERY, new ItemStack(com.hbm_m.item.ModItems.METEORITE_SWORD_TREATED.get()));
                dirty = true;
            }
        }

        if (entity.tanksDirty) {
            dirty = true;
            entity.tanksDirty = false;
        }

        if (dirty) {
            entity.setChanged();
            entity.sendUpdateToClient();
        }
    }

    public MachineModuleChemplant getModule() {
        return module;
    }

    // =====================================================================================
    // IFluidStandardTransceiverMK2 — нативное участие в MK2-сети.
    // Контроллер сам не подписывается на трубы (он живёт внутри мультиблока);
    // подписку выполняет UniversalMachinePartBlockEntity (FLUID_CONNECTOR) в своём тике.
    // =====================================================================================

    @Override
    public FluidTank[] getReceivingTanks() { return inputTanks; }

    @Override
    public FluidTank[] getSendingTanks() { return outputTanks; }

    @Override
    public FluidTank[] getAllTanks() {
        FluidTank[] all = new FluidTank[inputTanks.length + outputTanks.length];
        System.arraycopy(inputTanks, 0, all, 0, inputTanks.length);
        System.arraycopy(outputTanks, 0, all, inputTanks.length, outputTanks.length);
        return all;
    }

    @Override
    public boolean isLoaded() {
        return level != null && !isRemoved() && level.isLoaded(worldPosition);
    }

    @Override
    public java.util.Map<UpgradeType, Integer> getValidUpgrades() {
        return VALID_UPGRADES;
    }

    /**
     * Количество входных fluid-баков, которые реально задаёт текущий рецепт (без этого «лишние» NONE-баки
     * становятся сетевыми стоками и размазывают воду между слотами). 0 если рецепт не выбран или не содержит жидкостей.
     */
    public int getActiveFluidInputSlotCount() {
        if (level == null) return 0;
        ChemicalPlantRecipe r = module.peekRecipe(level);
        if (r == null) return 0;
        return Math.min(3, r.getFluidInputs().size());
    }

    @Override
    public long getDemand(Fluid fluid, int pressure) {
        long amount = 0;
        int n = getActiveFluidInputSlotCount();
        for (int i = 0; i < n; i++) {
            FluidTank t = inputTanks[i];
            if (!IFluidStandardReceiverMK2.receiverTankMatches(t, fluid, pressure)) continue;
            amount += (long) Math.max(0, t.getMaxFill() - t.getFill());
        }
        return amount;
    }

    @Override
    public long transferFluid(Fluid fluid, int pressure, long amount) {
        if (amount <= 0 || fluid == null || fluid == Fluids.EMPTY || fluid == ModFluids.NONE.getSource()) {
            return amount;
        }
        int n = getActiveFluidInputSlotCount();
        int tanksMatching = 0;
        for (int i = 0; i < n; i++) {
            if (IFluidStandardReceiverMK2.receiverTankMatches(inputTanks[i], fluid, pressure)) tanksMatching++;
        }
        long remain = amount;
        if (tanksMatching > 1 && remain > 0) {
            long share = (long) Math.floor((double) remain / tanksMatching);
            for (int i = 0; i < n; i++) {
                FluidTank t = inputTanks[i];
                if (!IFluidStandardReceiverMK2.receiverTankMatches(t, fluid, pressure)) continue;
                long got = IFluidStandardReceiverMK2.receiverFillReceivingTankMb(t, fluid, Math.min(share, remain));
                remain -= got;
                if (remain <= 0) return 0L;
            }
        }
        if (remain > 0) {
            for (int i = 0; i < n; i++) {
                FluidTank t = inputTanks[i];
                if (!IFluidStandardReceiverMK2.receiverTankMatches(t, fluid, pressure)) continue;
                long got = IFluidStandardReceiverMK2.receiverFillReceivingTankMb(t, fluid, remain);
                remain -= got;
                if (remain <= 0) break;
            }
        }
        return remain;
    }

    @Override
    public int[] getReceivingPressureRange(Fluid fluid) {
        int lowest = IFluidUserMK2.HIGHEST_VALID_PRESSURE;
        int highest = 0;
        int n = getActiveFluidInputSlotCount();
        for (int i = 0; i < n; i++) {
            FluidTank t = inputTanks[i];
            if (!IFluidStandardReceiverMK2.receiverTankMatches(t, fluid, t.getPressure())) continue;
            int pr = t.getPressure();
            if (pr < lowest) lowest = pr;
            if (pr > highest) highest = pr;
        }
        return lowest <= highest ? new int[]{ lowest, highest } : IFluidUserMK2.DEFAULT_PRESSURE_RANGE;
    }

    @OnlyIn(Dist.CLIENT)
    private void clientTick() {
        ClientSoundBootstrap.updateSound(this, this.isChemplantEffectsActive(), () -> newChemicalPlantSoundInstance());
    }

    private Object newChemicalPlantSoundInstance() {
        try {
            return Class.forName(CHEMICAL_PLANT_SOUND_INSTANCE).getConstructor(BlockPos.class).newInstance(this.getBlockPos());
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private void chargeFromBattery() {
        ItemStack stack = inventory.getStackInSlot(SLOT_BATTERY);
        if (!stack.isEmpty() && stack.getItem() instanceof ItemCreativeBattery) {
            setEnergyStored(getMaxEnergyStored());
            return;
        }
        chargeFromBatterySlot(SLOT_BATTERY);
    }

    /** Живые ссылки на слоты — для {@link FluidTank#loadTank}, чтобы мутации шли напрямую в инвентарь TE. */
    private ItemStack[] chemPlantInventorySlotBacking() {
        int n = inventory.getSlots();
        ItemStack[] slots = new ItemStack[n];
        for (int s = 0; s < n; s++) {
            slots[s] = inventory.getStackInSlot(s);
        }
        return slots;
    }

    private void transferFluidsFromItems() {
        ItemStack[] slotView = chemPlantInventorySlotBacking();
        for (int i = 0; i < 3; i++) {
            int fullContainerSlot = SLOT_FLUID_INPUT_START + i;
            int emptyContainerSlot = SLOT_FLUID_INPUT_EMPTY_START + i;
            ItemStack fullContainer = inventory.getStackInSlot(fullContainerSlot);
            if (fullContainer.isEmpty()) continue;

            // Бесконечные контейнеры обрабатываются через FluidTank.loadTank / FluidLoaderInfinite
            // и не требуют пустого нижнего слота под «опустошённый» стак Forge.
            // FluidLoaderStandard.emptyItem сам проверит canPlaceItemInSlot и стакаемость.

            if (inputTanks[i].loadTank(fullContainerSlot, emptyContainerSlot, slotView)) {
                inventory.setStackInSlot(fullContainerSlot, slotView[fullContainerSlot]);
                inventory.setStackInSlot(emptyContainerSlot, slotView[emptyContainerSlot]);
                setChanged();
            }
        }
    }

    private void transferFluidsToItems() {
        ItemStack[] slotView = chemPlantInventorySlotBacking();
        for (int i = 0; i < 3; i++) {
            int emptyContainerSlot = SLOT_FLUID_OUTPUT_START + i;
            int filledContainerSlot = SLOT_FLUID_OUTPUT_EMPTY_START + i;

            if (outputTanks[i].unloadTank(emptyContainerSlot, filledContainerSlot, slotView)) {
                inventory.setStackInSlot(emptyContainerSlot, slotView[emptyContainerSlot]);
                inventory.setStackInSlot(filledContainerSlot, slotView[filledContainerSlot]);
                setChanged();
            }
        }
    }

    public void drops() {
        if (level == null) return;
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
            }
        }
    }

    @Override
    protected Component getDefaultName() { return Component.translatable("container.hbm_m.chemical_plant"); }

    @Override
    public Component getDisplayName() { return getDefaultName(); }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (slot == SLOT_BATTERY) {
            if (stack.isEmpty()) return false;
            if (stack.getItem() instanceof ItemCreativeBattery) return true;
            // Original-GUI prueft den Platz nicht; die Schwertkette legt das Schwert hier ab
            if (stack.is(com.hbm_m.item.ModItems.METEORITE_SWORD_MACHINED.get())) return true;
            return isEnergyProviderItem(stack);
        }
        if (slot == SLOT_SCHEMATIC) {
            return stack.getItem() instanceof com.hbm_m.item.industrial.ItemBlueprints;
        }
        if (slot >= SLOT_UPGRADE_START && slot <= SLOT_UPGRADE_END) {
            return stack.getItem() instanceof ItemMachineUpgrade;
        }
        if (slot >= SLOT_SOLID_OUTPUT_START && slot <= SLOT_SOLID_OUTPUT_END) {
            return false;
        }
        if ((slot >= SLOT_FLUID_INPUT_START && slot <= SLOT_FLUID_INPUT_END) ||
            (slot >= SLOT_FLUID_OUTPUT_START && slot <= SLOT_FLUID_OUTPUT_END) ||
            (slot >= SLOT_FLUID_INPUT_EMPTY_START && slot <= SLOT_FLUID_INPUT_EMPTY_END) ||
            (slot >= SLOT_FLUID_OUTPUT_EMPTY_START && slot <= SLOT_FLUID_OUTPUT_EMPTY_END)) {
            return com.hbm_m.api.fluids.FluidItemAccess.isFluidContainer(stack); // auch Registry-Behaelter ohne Capability

        }
        return true;
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new MachineChemicalPlantMenu(containerId, playerInventory, this, data);
    }

    public FluidTank[] getInputTanks() { return inputTanks; }
    public FluidTank[] getOutputTanks() { return outputTanks; }

    public List<ChemicalPlantRecipe> getAvailableRecipes() {
        if (level == null) return List.of();
        ItemStack folder = inventory.getStackInSlot(SLOT_SCHEMATIC);
        String installedPool = com.hbm_m.item.industrial.ItemBlueprints.getBlueprintPool(folder);
        List<ChemicalPlantRecipe> all = com.hbm_m.recipe.index.ModRecipeIndex.of(level.getRecipeManager())
                .getAll(ChemicalPlantRecipe.Type.INSTANCE);
        return all.stream().filter(r -> {
            String pool = r.getBlueprintPool();
            if (pool == null || pool.isEmpty()) return true;
            return installedPool != null && !installedPool.isEmpty() && installedPool.equals(pool);
        }).toList();
    }

    public ItemStack getBlueprintFolder() {
        return inventory.getStackInSlot(SLOT_SCHEMATIC);
    }

    public boolean getDidProcess() {
        return module.getDidProcess();
    }

    /**
     * Клиентский звук BER, приращение {@code anim} и жидкость.
     * Аналог {@code isProgressing} из 1.7.10: эффекты идут только когда крафт
     * реально продвигается в этом тике (didProcess). Прогресс в одиночку не
     * запускает эффекты — иначе при паузе из-за нехватки энергии звук/анимация
     * продолжаются, что противоречит поведению оригинала.
     * Синхронизация didProcess при переходе true→false гарантируется в

     * {@link com.hbm_m.module.machine.MachineModuleChemplant#updateAndGetDirty}.
     */
    public boolean isChemplantEffectsActive() {
        return module.getDidProcess();
    }

    @Nullable
    public ResourceLocation getSelectedRecipeId() {
        return module.getSelectedRecipeId();
    }

    public void setSelectedRecipe(@Nullable ResourceLocation recipeId) {
        module.setSelectedRecipe(recipeId);
        // Original GUI-Auswahl: setRecipe(selection, false) hebt den RoR-Modus auf
        module.restrictedMode = false;
        if (level != null && !level.isClientSide) {
            module.syncTankConfigurationToRecipe(level);
        }
        setChanged();
        if (level != null && !level.isClientSide) {
            sendUpdateToClient();
        }
    }

    public int getProgress() {
        return module.getProgressInt();
    }

    public int getMaxProgress() {
        return module.getMaxProgress();
    }

    public float getAnim(float partialTicks) {
        return prevAnim + (anim - prevAnim) * partialTicks;
    }

    public FluidStack getFluid() {
        if (inputTanks[0].isEmpty()) return FluidStack.create(Fluids.EMPTY, 0L);
        return FluidStack.create(inputTanks[0].getStoredFluid(), (long) inputTanks[0].getFluidAmountMb());
    }

    public float getFluidFillFraction() {
        if (inputTanks[0].getCapacityMb() <= 0) return 0.0F;
        return Math.min(1.0F, Math.max(0.0F, inputTanks[0].getFluidAmountMb() / (float) inputTanks[0].getCapacityMb()));
    }

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        for (int i = 0; i < 3; i++) {
            tag.put("inputTank" + i, inputTanks[i].writeNBT(new CompoundTag()));
            tag.put("outputTank" + i, outputTanks[i].writeNBT(new CompoundTag()));
        }
        tag.putBoolean("didProcess", module.getDidProcess());
        module.writeNBT(tag);
        // anim/prevAnim только на клиенте — не писать в NBT: иначе при каждом sync с сервера (0,0) сбрасывают интерполяцию.
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        for (int i = 0; i < 3; i++) {
            if (tag.contains("inputTank" + i)) inputTanks[i].readNBT(tag.getCompound("inputTank" + i));
            if (tag.contains("outputTank" + i)) outputTanks[i].readNBT(tag.getCompound("outputTank" + i));
        }
        module.readNBT(tag);
        // didProcess хранится отдельно от module.writeNBT(); нужен на клиенте для звука/анимации.
        module.didProcess = tag.getBoolean("didProcess");
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        // Если BE удалили (сломали блок/выгрузили чанк), clientTick больше не вызовется → стопаем loop-звук.
        if (level != null && level.isClientSide) {
            ClientSoundBootstrap.updateSound(this, false, null);
        }
    }

    /** Только горизонтальные грани отдают жидкость — как в forge-фильтре getCapability. */
    @Override
    protected boolean isFluidSideAllowed(@Nullable net.minecraft.core.Direction side) {
        return side == null || side.getAxis().isHorizontal();
    }

    //? if forge {
    private static final LazyOptional<?> EMPTY_CAP = LazyOptional.empty();

    @Override
    protected void setupFluidCapability() {
        setFluidHandler(new CombinedChemPlantFluidHandler(this));
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER && side != null) return sidedItems.get(side).cast(); // Original ISidedInventory
        if (cap == ForgeCapabilities.FLUID_HANDLER) {
            // Только горизонтальные стороны (и null) получают объединённый обработчик;
            // вертикальные стороны ничего не отдают.
            if (side != null && !side.getAxis().isHorizontal()) return (LazyOptional<T>) EMPTY_CAP;
        }
        return super.getCapability(cap, side);
    }

    private static class CombinedChemPlantFluidHandler implements net.minecraftforge.fluids.capability.IFluidHandler {
        private final MachineChemicalPlantBlockEntity be;
        CombinedChemPlantFluidHandler(MachineChemicalPlantBlockEntity be) { this.be = be; }

        @Override public int getTanks() { return 6; }

        @Override
        public net.minecraftforge.fluids.FluidStack getFluidInTank(int tank) {
            FluidTank t = tank < 3 ? be.inputTanks[tank] : be.outputTanks[tank - 3];
            if (t.isEmpty()) return net.minecraftforge.fluids.FluidStack.EMPTY;
            return new net.minecraftforge.fluids.FluidStack(t.getStoredFluid(), t.getFluidAmountMb());
        }

        @Override public int getTankCapacity(int tank) { return TANK_CAPACITY; }

        @Override
        public boolean isFluidValid(int tank, net.minecraftforge.fluids.FluidStack stack) {
            if (tank >= 3) return false;
            if (tank >= be.getActiveFluidInputSlotCount()) return false;
            return true;
        }

        // Естественная фильтрация по рецепту:
        //  - без выбора рецепта / без fluid во входах рецепта — ни один входной бак не примет;
        //  - лишние баки (NONE после setupTanks) не участвуют (иначе они «пылесосят» вторую порцию той же жидкости).
        @Override
        public int fill(net.minecraftforge.fluids.FluidStack resource, FluidAction action) {
            if (resource.isEmpty()) return 0;
            int bound = be.getActiveFluidInputSlotCount();
            for (int i = 0; i < bound; i++) {
                FluidTank tank = be.inputTanks[i];
                Fluid configured = tank.getConfiguredFluid();
                if (configured == Fluids.EMPTY || configured == ModFluids.NONE.getSource()) continue;
                if (!com.hbm_m.api.fluids.VanillaFluidEquivalence.sameSubstance(configured, resource.getFluid())) continue;
                int space = tank.getCapacityMb() - tank.getFluidAmountMb();
                if (space <= 0) continue;
                int toFill = Math.min(resource.getAmount(), space);
                if (action.execute()) {
                    tank.fillMb(resource.getFluid(), toFill);
                    be.setChanged();
                }
                return toFill;
            }
            return 0;
        }

        @Override
        public net.minecraftforge.fluids.FluidStack drain(net.minecraftforge.fluids.FluidStack resource, FluidAction action) {
            if (resource.isEmpty()) return net.minecraftforge.fluids.FluidStack.EMPTY;
            for (int i = 0; i < 3; i++) {
                FluidTank tank = be.outputTanks[i];
                if (tank.isEmpty()) continue;
                if (!com.hbm_m.api.fluids.VanillaFluidEquivalence.sameSubstance(tank.getStoredFluid(), resource.getFluid())) continue;
                int available = tank.getFluidAmountMb();
                int toDrain = Math.min(resource.getAmount(), available);
                if (toDrain <= 0) continue;
                if (action.execute()) {
                    tank.drainMb(toDrain);
                    be.setChanged();
                }
                Fluid normalized = com.hbm_m.api.fluids.VanillaFluidEquivalence.forVanillaContainerFill(tank.getStoredFluid());
                return new net.minecraftforge.fluids.FluidStack(normalized, toDrain);
            }
            return net.minecraftforge.fluids.FluidStack.EMPTY;
        }

        @Override
        public net.minecraftforge.fluids.FluidStack drain(int maxDrain, FluidAction action) {
            if (maxDrain <= 0) return net.minecraftforge.fluids.FluidStack.EMPTY;
            for (int i = 0; i < 3; i++) {
                FluidTank tank = be.outputTanks[i];
                if (tank.isEmpty()) continue;
                int available = tank.getFluidAmountMb();
                int toDrain = Math.min(maxDrain, available);
                if (toDrain <= 0) continue;
                if (action.execute()) {
                    tank.drainMb(toDrain);
                    be.setChanged();
                }
                Fluid normalized = com.hbm_m.api.fluids.VanillaFluidEquivalence.forVanillaContainerFill(tank.getStoredFluid());
                return new net.minecraftforge.fluids.FluidStack(normalized, toDrain);
            }
            return net.minecraftforge.fluids.FluidStack.EMPTY;
        }
    }

    //?} elif neoforge {
    /*private static final com.hbm_m.platform.LazyCap<?> EMPTY_CAP = com.hbm_m.platform.LazyCap.empty();

    @Override
    protected void setupFluidCapability() {
        setFluidHandler(new CombinedChemPlantFluidHandler(this));
    }

    @Override
    public <T> com.hbm_m.platform.LazyCap<T> getHbmCapability(com.hbm_m.platform.HbmCap<T> cap, @org.jetbrains.annotations.Nullable net.minecraft.core.Direction side) {
        if (cap == com.hbm_m.platform.HbmCap.ITEM_HANDLER && side != null) return sidedItems.get(side).cast(); // Original ISidedInventory
        if (cap == com.hbm_m.platform.HbmCap.FLUID_HANDLER) {
            // Только горизонтальные стороны (и null) получают объединённый обработчик;
            // вертикальные стороны ничего не отдают.
            if (side != null && !side.getAxis().isHorizontal()) return (com.hbm_m.platform.LazyCap<T>) EMPTY_CAP;
        }
        return super.getHbmCapability(cap, side);
    }

    private static class CombinedChemPlantFluidHandler implements net.minecraftforge.fluids.capability.IFluidHandler {
        private final MachineChemicalPlantBlockEntity be;
        CombinedChemPlantFluidHandler(MachineChemicalPlantBlockEntity be) { this.be = be; }

        @Override public int getTanks() { return 6; }

        @Override
        public net.minecraftforge.fluids.FluidStack getFluidInTank(int tank) {
            FluidTank t = tank < 3 ? be.inputTanks[tank] : be.outputTanks[tank - 3];
            if (t.isEmpty()) return net.minecraftforge.fluids.FluidStack.EMPTY;
            return new net.minecraftforge.fluids.FluidStack(t.getStoredFluid(), t.getFluidAmountMb());
        }

        @Override public int getTankCapacity(int tank) { return TANK_CAPACITY; }

        @Override
        public boolean isFluidValid(int tank, net.minecraftforge.fluids.FluidStack stack) {
            if (tank >= 3) return false;
            if (tank >= be.getActiveFluidInputSlotCount()) return false;
            return true;
        }

        // Естественная фильтрация по рецепту:
        //  - без выбора рецепта / без fluid во входах рецепта — ни один входной бак не примет;
        //  - лишние баки (NONE после setupTanks) не участвуют (иначе они «пылесосят» вторую порцию той же жидкости).
        @Override
        public int fill(net.minecraftforge.fluids.FluidStack resource, FluidAction action) {
            if (resource.isEmpty()) return 0;
            int bound = be.getActiveFluidInputSlotCount();
            for (int i = 0; i < bound; i++) {
                FluidTank tank = be.inputTanks[i];
                Fluid configured = tank.getConfiguredFluid();
                if (configured == Fluids.EMPTY || configured == ModFluids.NONE.getSource()) continue;
                if (!com.hbm_m.api.fluids.VanillaFluidEquivalence.sameSubstance(configured, resource.getFluid())) continue;
                int space = tank.getCapacityMb() - tank.getFluidAmountMb();
                if (space <= 0) continue;
                int toFill = Math.min(resource.getAmount(), space);
                if (action.execute()) {
                    tank.fillMb(resource.getFluid(), toFill);
                    be.setChanged();
                }
                return toFill;
            }
            return 0;
        }

        @Override
        public net.minecraftforge.fluids.FluidStack drain(net.minecraftforge.fluids.FluidStack resource, FluidAction action) {
            if (resource.isEmpty()) return net.minecraftforge.fluids.FluidStack.EMPTY;
            for (int i = 0; i < 3; i++) {
                FluidTank tank = be.outputTanks[i];
                if (tank.isEmpty()) continue;
                if (!com.hbm_m.api.fluids.VanillaFluidEquivalence.sameSubstance(tank.getStoredFluid(), resource.getFluid())) continue;
                int available = tank.getFluidAmountMb();
                int toDrain = Math.min(resource.getAmount(), available);
                if (toDrain <= 0) continue;
                if (action.execute()) {
                    tank.drainMb(toDrain);
                    be.setChanged();
                }
                Fluid normalized = com.hbm_m.api.fluids.VanillaFluidEquivalence.forVanillaContainerFill(tank.getStoredFluid());
                return new net.minecraftforge.fluids.FluidStack(normalized, toDrain);
            }
            return net.minecraftforge.fluids.FluidStack.EMPTY;
        }

        @Override
        public net.minecraftforge.fluids.FluidStack drain(int maxDrain, FluidAction action) {
            if (maxDrain <= 0) return net.minecraftforge.fluids.FluidStack.EMPTY;
            for (int i = 0; i < 3; i++) {
                FluidTank tank = be.outputTanks[i];
                if (tank.isEmpty()) continue;
                int available = tank.getFluidAmountMb();
                int toDrain = Math.min(maxDrain, available);
                if (toDrain <= 0) continue;
                if (action.execute()) {
                    tank.drainMb(toDrain);
                    be.setChanged();
                }
                Fluid normalized = com.hbm_m.api.fluids.VanillaFluidEquivalence.forVanillaContainerFill(tank.getStoredFluid());
                return new net.minecraftforge.fluids.FluidStack(normalized, toDrain);
            }
            return net.minecraftforge.fluids.FluidStack.EMPTY;
        }
    }

    *///?}

    // Энергопорты мультиблока: позиции фантомов структуры, ранее регистрировавшиеся блоком.
    // Ядро (worldPosition) подписывается в BaseMachineBlockEntity.ensureNetworkInitialized().
    @Override
    protected BlockPos[] getExtraEnergyPorts() {
        if (level == null || level.isClientSide) return new BlockPos[0];
        if (!(getBlockState().getBlock() instanceof com.hbm_m.block.machines.MachineChemicalPlantBlock block)) return new BlockPos[0];

        var helper = block.getStructureHelper();
        Direction facing = getBlockState().getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);

        java.util.List<BlockPos> ports = new java.util.ArrayList<>();
        for (BlockPos localPos : helper.getStructureMap().keySet()) {
            if (block.getPartRole(localPos).canReceiveEnergy()) {
                ports.add(helper.getRotatedPos(worldPosition, localPos, facing));
            }
        }
        return ports.toArray(new BlockPos[0]);
    }
    //? if forge {
    /** Original {@code ISidedInventory}: Slots {4-9}; Feststoffe nach Rezept hinein, Ausgaben 7-9 und verstopfte Eingaenge heraus. */
    private final com.hbm_m.blockentity.SidedItemAccess sidedItems = new com.hbm_m.blockentity.SidedItemAccess(() -> inventory,
            new com.hbm_m.blockentity.SidedItemAccess.Rules() {
                @Override public int[] accessibleSlots(net.minecraft.core.Direction side) { return new int[] { 4, 5, 6, 7, 8, 9 }; }
                @Override public boolean canInsert(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return isItemValidForSlot(slot, stack); }
                @Override public boolean canExtract(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return (slot >= 7 && slot <= 9) || getModule().isSlotClogged(slot); }
            });

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        sidedItems.invalidate();
    }
    //?} elif neoforge {
    /*/^* Original {@code ISidedInventory}: Slots {4-9}; Feststoffe nach Rezept hinein, Ausgaben 7-9 und verstopfte Eingaenge heraus. ^/
    private final com.hbm_m.blockentity.SidedItemAccess sidedItems = new com.hbm_m.blockentity.SidedItemAccess(() -> inventory,
            new com.hbm_m.blockentity.SidedItemAccess.Rules() {
                @Override public int[] accessibleSlots(net.minecraft.core.Direction side) { return new int[] { 4, 5, 6, 7, 8, 9 }; }
                @Override public boolean canInsert(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return isItemValidForSlot(slot, stack); }
                @Override public boolean canExtract(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return (slot >= 7 && slot <= 9) || getModule().isSlotClogged(slot); }
            });

    @Override
    public void invalidateHbmCaps() {
        super.invalidateHbmCaps();
        sidedItems.invalidate();
    }
    *///?}

    // ── Redstone-over-Radio (1:1 TileEntityMachineChemicalPlant) ──

    /** Original {@code chemplantModule.restrictedMode} - blaue Fortschrittsleiste im GUI. */
    public boolean isRestrictedMode() {
        return module != null && module.restrictedMode;
    }

    @Override
    public String[] getFunctionInfo() {
        return new String[] {
                PREFIX_VALUE + "progress",
                PREFIX_VALUE + "recipe",
                PREFIX_VALUE + "active",
                PREFIX_FUNCTION + "setrecipe" + NAME_SEPARATOR + "name",
        };
    }

    @Override
    public String provideRORValue(String name) {
        if ((PREFIX_VALUE + "progress").equals(name)) return "" + (int) Math.round(module.getProgressPercent() * 100);
        if ((PREFIX_VALUE + "recipe").equals(name))   return com.hbm_m.api.redstoneoverradio.RORRecipeNames.name(module.getSelectedRecipeId());
        if ((PREFIX_VALUE + "active").equals(name))   return "" + (module.getDidProcess() ? 1 : 0);
        return null;
    }

    @Override
    public String runRORFunction(String name, String[] params) {
        // Original: params.length == 1; fremde Rezept-IDs ("ns:pfad") zerfallen am Parametertrenner in zwei Teile
        if ((PREFIX_FUNCTION + "setrecipe").equals(name) && (params.length == 1 || params.length == 2)) {
            this.setSelectedRecipe(com.hbm_m.api.redstoneoverradio.RORRecipeNames.parse(params));
            module.restrictedMode = true;
            this.setChanged();
            if (level != null && !level.isClientSide) sendUpdateToClient();
            return null;
        }
        return null;
    }

    //? if forge {
    @Override
    public @org.jetbrains.annotations.Nullable Object getItemHandler(@org.jetbrains.annotations.Nullable net.minecraft.core.Direction side) {
        if (side == null) return this.inventory;
        return sidedItems.get(side);
    }
    //?} elif neoforge {
    /*@Override
    public @org.jetbrains.annotations.Nullable Object getItemHandler(@org.jetbrains.annotations.Nullable net.minecraft.core.Direction side) {
        if (side == null) return this.inventory;
        return sidedItems.get(side).resolve().orElse(null);
    }
    *///?}
}
