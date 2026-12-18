package com.hbm_m.blockentity.machines;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.hbm_m.block.machines.MachineAdvancedAssemblerBlock;
import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.capability.ModCapabilities;
import com.hbm_m.interfaces.IClientTicker;
import com.hbm_m.interfaces.IFrameSupportable;
import com.hbm_m.interfaces.IMultiblockSidedIO;
import com.hbm_m.interfaces.IUpgradeInfoProvider;
import com.hbm_m.inventory.UpgradeManager;
import com.hbm_m.inventory.fluid.tank.FluidTank;
import com.hbm_m.inventory.menu.MachineAdvancedAssemblerMenu;
import com.hbm_m.item.fekal_electric.ItemCreativeBattery;
import com.hbm_m.item.industrial.ItemMachineUpgrade;
import com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType;
import com.hbm_m.module.machine.MachineModuleAdvancedAssembler;
import com.hbm_m.multiblock.MultiblockFrameHelper;
import com.hbm_m.multiblock.MultiblockStructureHelper;
import com.hbm_m.recipe.AssemblerRecipe;
import com.hbm_m.sound.ModSounds;
import com.hbm_m.platform.PlatformHooks;
import com.hbm_m.platform.recipe.RecipeHooks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
//? if forge {
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
//?}
import net.minecraftforge.fluids.capability.IFluidHandler;

/**
 * Advanced Assembler Block Entity:
 * - Наследование от BaseMachineBlockEntity
 * - Полная логика мультиблока, GUI, анимации и рецептов перенесена из старой системы
 * - Энергосистема остается long-ориентированной с совместимостью Forge Energy
 */
@SuppressWarnings("UnstableApiUsage")
public class MachineAdvancedAssemblerBlockEntity extends BaseMachineBlockEntity implements IFrameSupportable, IMultiblockSidedIO,
        IUpgradeInfoProvider, com.hbm_m.api.redstoneoverradio.IRORValueProvider, com.hbm_m.api.redstoneoverradio.IRORInteractive {

    private static final int SLOT_COUNT = 17;
    private static final int ENERGY_SLOT = 0;
    private static final int BLUEPRINT_FOLDER_SLOT = 1;
    private static final int UPGRADE_SLOT_START = 2;
    private static final int UPGRADE_SLOT_END = 3;
    private static final int INPUT_SLOT_START = 4;
    private static final int INPUT_SLOT_END = 15;
    private static final int OUTPUT_SLOT = 16;

    private static final Map<UpgradeType, Integer> VALID_UPGRADES = new EnumMap<>(UpgradeType.class);
    static {
        VALID_UPGRADES.put(UpgradeType.SPEED, 3);
        VALID_UPGRADES.put(UpgradeType.POWER, 3);
        VALID_UPGRADES.put(UpgradeType.OVERDRIVE, 3);
    }
    public final UpgradeManager upgradeManager = new UpgradeManager();


    // Флюиды
    private final FluidTank inputTank = new FluidTank(4000) {
        @Override
        public void onContentsChanged() {
            setChanged();
        }
    };
    private final FluidTank outputTank = new FluidTank(4000) {
        @Override
        public void onContentsChanged() {
            setChanged();
        }
    };

    /** Разрешённые стороны прямого подключения к контроллеру (пусто = все). */
    private java.util.Set<Direction> allowedEnergySides = java.util.EnumSet.noneOf(Direction.class);
    /** Разрешённые стороны жидкости. Если {@link #fluidSidesFromMultiblockStructure} — пусто может означать «ни одной»; иначе пусто = все. */
    private java.util.Set<Direction> allowedFluidSides = java.util.EnumSet.noneOf(Direction.class);
    private boolean fluidSidesFromMultiblockStructure = false;

    // Выбор рецепта и кеш
    @Nullable private ResourceLocation selectedRecipeId = null;
    @Nullable private AssemblerRecipe cachedRecipe = null;
    private boolean recipeCacheDirty = false;

    // Модуль крафта
    @Nullable private MachineModuleAdvancedAssembler assemblerModule = null;

    // Крафт состояние на клиенте
    private boolean clientIsCrafting = false;
    public long lastUseTick = 0;

    private boolean needsClientSync = false;
    private int ticksSinceLastSync = 0;

    /**
     * Клиентское состояние-тикер (звуки, кольцо, руки). Создаётся через
     * {@link com.hbm_m.util.ClientTickerRegistry} (фабрика регистрируется в
     * ClientSetup) — общий механизм фабрики, без рефлексии; на dedicated
     * сервере реестр пуст и тикер null.
     */
    @Nullable
    private IClientTicker clientTicker = null;

    /** Клиентский тикер для рендерера (null на сервере и до первого клиентского тика). */
    @Nullable
    @OnlyIn(Dist.CLIENT)
    public IClientTicker getClientTicker() {
        return clientTicker;
    }

    // ContainerData: упаковываем long как два int через LongDataPacker
    protected final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                // Только прогресс (индексы 0 и 1)
                case 0 -> assemblerModule != null ? assemblerModule.getProgressInt() : 0;
                case 1 -> assemblerModule != null ? assemblerModule.getMaxProgress() : 0;
                // Все индексы с энергией (2-7) удалены
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) { /* read-only on client */ }

        @Override
        public int getCount() {
            return 2;
        }
    };

    public MachineAdvancedAssemblerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ADVANCED_ASSEMBLY_MACHINE_BE.get(), pos, state, SLOT_COUNT, 100_000L, 100_000L);
    }

    public boolean isCrafting() {
        if (level != null && level.isClientSide) {
            return clientIsCrafting;
        }
        return assemblerModule != null && assemblerModule.isProcessing();
    }

    public boolean isClientCrafting() {
        return this.clientIsCrafting;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.hbm_m.advanced_assembly_machine");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    @Override
    protected void setupFluidCapability() {
        //? if forge {
        // Экспонируем входной бак (inputTank) через базовый fluidHandlerOpt.
        setFluidHandler(inputTank);
        //?}
    }

    // Ограничиваем валидность слотов
    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (slot == ENERGY_SLOT) {
            // Original-GUI: meteorite_sword_alloyed -> meteorite_sword_machined im Batterieplatz
            if (stack.is(com.hbm_m.item.ModItems.METEORITE_SWORD_ALLOYED.get())) return true;
            return isEnergyProviderItem(stack);
        }
        if (slot == BLUEPRINT_FOLDER_SLOT) {
            return stack.getItem() instanceof com.hbm_m.item.industrial.ItemBlueprints;
        }
        if (slot >= UPGRADE_SLOT_START && slot <= UPGRADE_SLOT_END) {
            return stack.getItem() instanceof ItemMachineUpgrade;
        }
        if (slot >= INPUT_SLOT_START && slot <= INPUT_SLOT_END) {
            return assemblerModule == null || assemblerModule.isItemValidForSlot(slot, stack);
        }
        return false;
    }

    // Крупный AABB под анимации и структуру.
    //
    // Делегирует MultiblockStructureHelper, который кэширует AABB по facing на
    // ВЕСЬ helper (а не на каждый BE) - один computeIfAbsent на 4 направления и
    // дальше O(1) lookup. Раньше мы каждый раз перебирали structureMap.keySet()
    // вручную и не учитывали facing rotation, что давало неправильный bbox при
    // несимметричных структурах и постоянно слегка путало occlusion culler.
    // 1.5-блочный inflate сохранён - дальние Spike-части анимации руки
    // вылезают за статическую footprint structure'ы.
    public AABB getRenderBoundingBox() {
        BlockState state = getBlockState();
        if (!(state.getBlock() instanceof MachineAdvancedAssemblerBlock block)) {
            BlockPos min = worldPosition.offset(-2, -1, -2);
            BlockPos max = worldPosition.offset(3, 4, 3);
            return new AABB(min.getX(), min.getY(), min.getZ(), max.getX(), max.getY(), max.getZ());
        }
        Direction facing = state.getValue(MachineAdvancedAssemblerBlock.FACING);
        return block.getStructureHelper().getRenderBoundingBox(worldPosition, facing, 1.5);
    }

    // GUI
    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        sendUpdateToClient();
        return new MachineAdvancedAssemblerMenu(containerId, playerInventory, this, this.data);
    }

    // Рамка мультиблока: централизованный вызов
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

    // Tick-хуки
    public static void tick(Level level, BlockPos pos, BlockState state, MachineAdvancedAssemblerBlockEntity entity) {
        if (level.isClientSide) {
            if (entity.clientTicker == null) {
                entity.clientTicker = com.hbm_m.util.ClientTickerRegistry.create(entity);
                if (entity.clientTicker == null) {
                    // Клиентский сетап ещё не добежал (или тип без тикера) —
                    // следующий тик повторит попытку.
                    return;
                }
            }
            entity.clientTicker.clientTick();
        } else {
            entity.serverTick();
        }
    }


    /** Original IEnergyReceiverMK2: Ladetempo = Speichergroesse (der Speicher waechst mit dem Rezept). */
    @Override
    public long getReceiveSpeed() {
        return getMaxEnergyStored();
    }

    private void serverTick() {

        ensureNetworkInitialized();

        long gameTime = level.getGameTime();

        AssemblerRecipe currentRecipeForCap = assemblerModule != null ? assemblerModule.getCurrentRecipe() : null;
        if (currentRecipeForCap == null) currentRecipeForCap = getCachedRecipe();
        long targetMaxPower = currentRecipeForCap != null ? (long) currentRecipeForCap.getPowerConsumption() * 100L : getMaxEnergyStored();
        targetMaxPower = Math.max(Math.max(getEnergyStored(), targetMaxPower), 100_000L);
        if (targetMaxPower != getMaxEnergyStored()) {
            setEnergyCapacity(targetMaxPower);
        }

        if (gameTime % 5 == 0) {
            chargeMachineFromBattery();
        }
        if (gameTime % 10 == 0) {
            updateEnergyDelta(this.getEnergyStored());
        }
        upgradeManager.checkSlots(inventory, UPGRADE_SLOT_START, UPGRADE_SLOT_END, VALID_UPGRADES);

        if (assemblerModule == null && level != null) {
            // Передаем 'this' как IEnergyReceiver
            assemblerModule = new MachineModuleAdvancedAssembler(0, this, inventory, level).setFluidTanks(inputTank, outputTank);
        }
        if (assemblerModule != null) {
            boolean wasCrafting = assemblerModule.isProcessing();
            ItemStack blueprintStack = inventory.getStackInSlot(BLUEPRINT_FOLDER_SLOT);

            if (selectedRecipeId != null && (recipeCacheDirty || gameTime % 20 == 0)) {
                AssemblerRecipe currentRecipe = getCachedRecipe();
                if (currentRecipe != null && wasCrafting) {
                    String recipePool = currentRecipe.getBlueprintPool();
                    if (recipePool != null && !recipePool.isEmpty()) {
                        String currentPool = com.hbm_m.item.industrial.ItemBlueprints.getBlueprintPool(blueprintStack);
                        if (!recipePool.equals(currentPool)) {
                            selectedRecipeId = null;
                            cachedRecipe = null;
                            assemblerModule.setPreferredRecipe(null);
                            assemblerModule.resetProgress();
                            level.playSound(null, worldPosition, ModSounds.ASSEMBLER_STOP.get(),
                                    SoundSource.BLOCKS, 0.5f, 1.0f);
                            needsClientSync = true;
                            // return;
                        }
                    }
                }
                recipeCacheDirty = false;
            }

            if (selectedRecipeId != null && assemblerModule.getPreferredRecipe() == null) {
                AssemblerRecipe recipe = getCachedRecipe();
                if (recipe != null) {
                    assemblerModule.setPreferredRecipe(recipe);
                }
            }

            // Original TileEntityMachineAssemblyMachine: maxPower = max(power, recipe.power * 100, 100 000)
            AssemblerRecipe capRecipe = assemblerModule.getCurrentRecipe() != null ? assemblerModule.getCurrentRecipe() : assemblerModule.getPreferredRecipe();
            long desiredCap = 100_000L;
            if (capRecipe != null) desiredCap = Math.max(desiredCap, capRecipe.getPowerConsumption() * 100L);
            desiredCap = Math.max(desiredCap, getEnergyStored());
            if (desiredCap != getMaxEnergyStored()) setEnergyCapacity(desiredCap);

            double speed = 1D;
            double pow = 1D;

            speed += Math.min(upgradeManager.getLevel(UpgradeType.SPEED), 3) / 3D;
            speed += Math.min(upgradeManager.getLevel(UpgradeType.OVERDRIVE), 3);

            pow -= Math.min(upgradeManager.getLevel(UpgradeType.POWER), 3) * 0.25D;
            pow += Math.min(upgradeManager.getLevel(UpgradeType.SPEED), 3) * 1D;
            pow += Math.min(upgradeManager.getLevel(UpgradeType.OVERDRIVE), 3) * 10D / 3D;

            assemblerModule.update(speed, pow, true, blueprintStack);
            boolean isCraftingNow = assemblerModule.isProcessing();

            // Original TileEntityMachineAssemblyMachine: meteorite_sword_alloyed -> meteorite_sword_machined im Batterieplatz
            if (isCraftingNow
                    && inventory.getStackInSlot(ENERGY_SLOT).is(com.hbm_m.item.ModItems.METEORITE_SWORD_ALLOYED.get())) {
                inventory.setStackInSlot(ENERGY_SLOT, new ItemStack(com.hbm_m.item.ModItems.METEORITE_SWORD_MACHINED.get()));
            }

            if (isCraftingNow && assemblerModule.getPreferredRecipe() != null) {
                ResourceLocation autoSelectedRecipeId = RecipeHooks.recipeId(level.getRecipeManager(), AssemblerRecipe.Type.INSTANCE, assemblerModule.getPreferredRecipe());
                if (selectedRecipeId == null || !selectedRecipeId.equals(autoSelectedRecipeId)) {
                    selectedRecipeId = autoSelectedRecipeId;
                    cachedRecipe = assemblerModule.getPreferredRecipe();
                    recipeCacheDirty = false;
                    needsClientSync = true;
                }
            }

            if (assemblerModule.getCurrentRecipe() != null) {
                ResourceLocation currentRecipeId = RecipeHooks.recipeId(level.getRecipeManager(), AssemblerRecipe.Type.INSTANCE, assemblerModule.getCurrentRecipe());
                if (selectedRecipeId == null || !selectedRecipeId.equals(currentRecipeId)) {
                    selectedRecipeId = currentRecipeId;
                    cachedRecipe = assemblerModule.getCurrentRecipe();
                    recipeCacheDirty = false;
                    needsClientSync = true;
                }
            }

            if (wasCrafting && !isCraftingNow) {
                level.playSound(null, worldPosition, ModSounds.ASSEMBLER_STOP.get(),
                        SoundSource.BLOCKS, 0.5f, 1.0f);
            }

            if (wasCrafting != isCraftingNow) {
                needsClientSync = true;
            } else if (isCraftingNow) {
                ticksSinceLastSync++;
                if (ticksSinceLastSync >= 40) {
                    needsClientSync = true;
                }
            }

            if (needsClientSync) {
                setChanged();
                sendUpdateToClient();
                needsClientSync = false;
                ticksSinceLastSync = 0;
            }
        }
    }

    private void chargeMachineFromBattery() {
        ItemStack energySourceStack = inventory.getStackInSlot(ENERGY_SLOT);
        if (energySourceStack.isEmpty()) return;

        // Креативная батарея
        if (energySourceStack.getItem() instanceof ItemCreativeBattery) {
            this.setEnergyStored(this.getMaxEnergyStored());
            return;
        }

        //? if forge {
        energySourceStack.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ENERGY).ifPresent(itemEnergy -> {
            long energyNeeded = this.getMaxEnergyStored() - this.getEnergyStored();
            if (energyNeeded <= 0) return;

            int maxTransfer = (int) Math.min(Integer.MAX_VALUE, Math.min(energyNeeded, this.getReceiveSpeed()));
            int extracted = itemEnergy.extractEnergy(maxTransfer, false);

            if (extracted > 0) {
                this.setEnergyStored(this.getEnergyStored() + extracted);
                setChanged();
            }
        });
        //?}


        //? if neoforge {
        /*var itemEnergy = energySourceStack.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.ITEM);
        if (itemEnergy == null) return;

        long energyNeeded = this.getMaxEnergyStored() - this.getEnergyStored();
        if (energyNeeded <= 0) return;

        int maxTransfer = (int) Math.min(Integer.MAX_VALUE, Math.min(energyNeeded, this.getReceiveSpeed()));
        if (maxTransfer <= 0) return;

        int extracted = itemEnergy.extractEnergy(maxTransfer, false);
        if (extracted > 0) {
            this.setEnergyStored(this.getEnergyStored() + extracted);
            setChanged();
        }
        *///?}
    }

    // Рецепты и ghost-предметы
    @Nullable
    private AssemblerRecipe getCachedRecipe() {
        if (selectedRecipeId == null || level == null) {
            cachedRecipe = null;
            return null;
        }
        if (cachedRecipe == null || recipeCacheDirty) {
            cachedRecipe = RecipeHooks.getRecipeByKey(level.getRecipeManager(), selectedRecipeId)
                    .filter(recipe -> recipe instanceof AssemblerRecipe)
                    .map(recipe -> (AssemblerRecipe) recipe)
                    .orElse(null);
            recipeCacheDirty = false;
        }
        return cachedRecipe;
    }

    public List<AssemblerRecipe> getAvailableRecipes() {
        if (level == null) return List.of();
        ItemStack folderStack = getBlueprintFolder();
        String activePool = com.hbm_m.item.industrial.ItemBlueprints.getBlueprintPool(folderStack);
        List<AssemblerRecipe> allRecipes = com.hbm_m.recipe.index.ModRecipeIndex.of(level.getRecipeManager())
                .getAll(AssemblerRecipe.Type.INSTANCE);
        return allRecipes.stream()
                .filter(recipe -> {
                    String recipePool = recipe.getBlueprintPool();
                    if (recipePool == null || recipePool.isEmpty()) {
                        return true;
                    }
                    return activePool != null && !activePool.isEmpty() && activePool.equals(recipePool);
                })
                .toList();
    }

    public void setSelectedRecipe(ResourceLocation recipeId) {
        boolean wasCrafting = assemblerModule != null && assemblerModule.isProcessing();
        this.selectedRecipeId = recipeId;
        this.recipeCacheDirty = true;
        this.cachedRecipe = null;
        if (assemblerModule != null && level != null) {
            AssemblerRecipe recipe = getCachedRecipe();
            assemblerModule.setPreferredRecipe(recipe);
            assemblerModule.resetProgress();
            // Original GUI-Auswahl: setRecipe(selection, false) hebt den RoR-Modus auf
            assemblerModule.restrictedMode = false;
            if (wasCrafting) {
                level.playSound(null, worldPosition, ModSounds.ASSEMBLER_STOP.get(),
                        SoundSource.BLOCKS, 0.5f, 1.0f);
            }
        }
        setChanged();
        if (level != null && !level.isClientSide) {
            sendUpdateToClient();
        }
    }

    @Nullable
    public AssemblerRecipe getSelectedRecipe() {
        return getCachedRecipe();
    }

    public ResourceLocation getSelectedRecipeId() {
        return selectedRecipeId;
    }

    @Override
    public NonNullList<ItemStack> getGhostItems() {
        AssemblerRecipe recipe = null;

        // 1. Сначала пытаемся получить рецепт из работающего модуля
        if (assemblerModule != null && assemblerModule.getPreferredRecipe() != null) {
            recipe = assemblerModule.getPreferredRecipe();
        }

        // 2. Если не вышло (или модуль не запущен), берем выбранный рецепт из кэша
        if (recipe == null && selectedRecipeId != null && level != null) {
            recipe = getCachedRecipe();
        }

        // 3. Если у нас есть *хоть какой-то* рецепт, ИСПОЛЬЗУЕМ "СТАКАЮЩУЮ" ЛОГИКУ
        if (recipe != null) {
            // Этот метод (из BaseMachineBlockEntity) должен стакать ингредиенты
            return BaseMachineBlockEntity.createGhostItemsFromIngredients(recipe.getIngredients());
        }

        // 4. Иначе возвращаем пустой список
        return NonNullList.create();
    }

    /** Original {@code inputTank}/{@code outputTank} - fuer die GUI-Anzeige. */
    public FluidTank getInputTank() { return inputTank; }
    public FluidTank getOutputTank() { return outputTank; }

    public ItemStack getBlueprintFolder() {
        return inventory.getStackInSlot(BLUEPRINT_FOLDER_SLOT);
    }

    public int getProgress() {
        return assemblerModule != null ? assemblerModule.getProgressInt() : 0;
    }

    public int getMaxProgress() {
        return assemblerModule != null ? assemblerModule.getMaxProgress() : 100;
    }


    @Override
    protected boolean isCriticalSlot(int slot) {
        // Ускоренная синхронизация для слотов ввода (обновление ghost items)
        return slot >= INPUT_SLOT_START && slot <= INPUT_SLOT_END;
    }

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.put("input_tank", inputTank.writeNBT(new CompoundTag()));
        tag.put("output_tank", outputTank.writeNBT(new CompoundTag()));
        tag.putLong("last_use_tick", lastUseTick);
        // Frame хранится в BlockState (FRAME property)
        tag.putBoolean("HasRecipe", selectedRecipeId != null);
        if (selectedRecipeId != null) {
            tag.putString("SelectedRecipe", selectedRecipeId.toString());
        }
        if (assemblerModule != null) {
            CompoundTag moduleTag = new CompoundTag();
            assemblerModule.writeToNBT(moduleTag);
            tag.put("AssemblerModule", moduleTag);
        }
        tag.putBoolean("is_crafting", isCrafting());

        if (!allowedEnergySides.isEmpty()) {
            int mask = 0;
            for (Direction dir : allowedEnergySides) mask |= (1 << dir.get3DDataValue());
            tag.putInt("AllowedEnergySides", mask);
        }
        if (fluidSidesFromMultiblockStructure) {
            tag.putBoolean("FluidSidesFromMbStructure", true);
            int mask = 0;
            for (Direction dir : allowedFluidSides) {
                mask |= (1 << dir.get3DDataValue());
            }
            tag.putInt("AllowedFluidSides", mask);
        } else if (!allowedFluidSides.isEmpty()) {
            int mask = 0;
            for (Direction dir : allowedFluidSides) mask |= (1 << dir.get3DDataValue());
            tag.putInt("AllowedFluidSides", mask);
        }
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);

        inputTank.readNBT(tag.getCompound("input_tank"));
        outputTank.readNBT(tag.getCompound("output_tank"));
        lastUseTick = tag.getLong("last_use_tick");
        // Миграция: старые сохранения имели FrameVisible в NBT - синхронизируем в BlockState
        if (tag.contains("FrameVisible") && level != null && !level.isClientSide) {
            MultiblockFrameHelper.applyFrameToBlockState(level, worldPosition, tag.getBoolean("FrameVisible"));
        }
        clientIsCrafting = tag.getBoolean("is_crafting");
        if (tag.contains("HasRecipe") && tag.getBoolean("HasRecipe")) {
            selectedRecipeId = ResourceLocation.tryParse(tag.getString("SelectedRecipe"));
            recipeCacheDirty = true;
        } else {
            selectedRecipeId = null;
            cachedRecipe = null;
        }

        if (tag.contains("AssemblerModule") && level != null) {
            if (assemblerModule == null) {
                assemblerModule = new MachineModuleAdvancedAssembler(0, this, inventory, level).setFluidTanks(inputTank, outputTank);
            }
            assemblerModule.readFromNBT(tag.getCompound("AssemblerModule"));
        }

        if (tag.contains("AllowedEnergySides")) {
            int mask = tag.getInt("AllowedEnergySides");
            allowedEnergySides.clear();
            for (Direction dir : Direction.values()) {
                if ((mask & (1 << dir.get3DDataValue())) != 0) {
                    allowedEnergySides.add(dir);
                }
            }
        }
        if (tag.contains("AllowedFluidSides")) {
            int mask = tag.getInt("AllowedFluidSides");
            allowedFluidSides.clear();
            for (Direction dir : Direction.values()) {
                if ((mask & (1 << dir.get3DDataValue())) != 0) {
                    allowedFluidSides.add(dir);
                }
            }
        }
        if (tag.contains("FluidSidesFromMbStructure")) {
            fluidSidesFromMultiblockStructure = tag.getBoolean("FluidSidesFromMbStructure");
        }
    }

    // Пакеты синхронизации
    // (кастомный onDataPacket сохранён: readNbtData с реальным Provider, если level доступен)
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt) {
        CompoundTag tag = pkt.getTag();
        if (tag != null) {
            readNbtData(tag, level != null ? level.registryAccess() : null);
        }
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        // Минимальная совместимость по сигнатуре
        return ClientboundBlockEntityDataPacket.create(this);
    }

    // Capability: используем базовые item/energy/fluids, плюс локальные хэндлеры флюидов
    //? if forge {
    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER && side != null) return sidedItems.get(side).cast(); // Original ISidedInventory
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            return itemHandler.cast();
        }

        // === Sided IO для контроллера ===
        if (side != null) {
            boolean wantsEnergy =
                    cap == ModCapabilities.HBM_ENERGY_PROVIDER ||
                            cap == ModCapabilities.HBM_ENERGY_RECEIVER ||
                            cap == ModCapabilities.HBM_ENERGY_CONNECTOR ||
                            cap == ForgeCapabilities.ENERGY;
            if (wantsEnergy && !allowedEnergySides.isEmpty() && !allowedEnergySides.contains(side)) {
                return LazyOptional.empty();
            }
            if (cap == ForgeCapabilities.FLUID_HANDLER && side != null) {
                if (fluidSidesFromMultiblockStructure) {
                    if (!allowedFluidSides.contains(side)) {
                        return LazyOptional.empty();
                    }
                } else if (!allowedFluidSides.isEmpty() && !allowedFluidSides.contains(side)) {
                    return LazyOptional.empty();
                }
            }
        }

        // FLUID_HANDLER для разрешённых сторон отдаёт базовый fluidHandlerOpt (см. setupFluidCapability).
        return super.getCapability(cap, side);
    }
    //?} elif neoforge {
    /*@Override
    public <T> com.hbm_m.platform.LazyCap<T> getHbmCapability(com.hbm_m.platform.HbmCap<T> cap, @org.jetbrains.annotations.Nullable net.minecraft.core.Direction side) {
        if (cap == com.hbm_m.platform.HbmCap.ITEM_HANDLER && side != null) return sidedItems.get(side).cast(); // Original ISidedInventory
        if (cap == com.hbm_m.platform.HbmCap.ITEM_HANDLER) {
            return itemHandler.cast();
        }

        // === Sided IO для контроллера ===
        if (side != null) {
            boolean wantsEnergy =
                    cap == com.hbm_m.platform.HbmCap.HBM_ENERGY_PROVIDER ||
                            cap == com.hbm_m.platform.HbmCap.HBM_ENERGY_RECEIVER ||
                            cap == com.hbm_m.platform.HbmCap.HBM_ENERGY_CONNECTOR ||
                            cap == com.hbm_m.platform.HbmCap.ENERGY;
            if (wantsEnergy && !allowedEnergySides.isEmpty() && !allowedEnergySides.contains(side)) {
                return com.hbm_m.platform.LazyCap.empty();
            }
            if (cap == com.hbm_m.platform.HbmCap.FLUID_HANDLER && side != null) {
                if (fluidSidesFromMultiblockStructure) {
                    if (!allowedFluidSides.contains(side)) {
                        return com.hbm_m.platform.LazyCap.empty();
                    }
                } else if (!allowedFluidSides.isEmpty() && !allowedFluidSides.contains(side)) {
                    return com.hbm_m.platform.LazyCap.empty();
                }
            }
        }

        // FLUID_HANDLER для разрешённых сторон отдаёт базовый fluidHandlerOpt (см. setupFluidCapability).
        return super.getHbmCapability(cap, side);
    }
    *///?}


    @Override
    public void setAllowedEnergySides(java.util.Set<Direction> sides) {
        // Безопасная defensive-копия: EnumSet.copyOf бросает IAE на пустой коллекции.
        this.allowedEnergySides = safeCopyDirectionSet(sides);
        setChanged();
        sendUpdateToClient();
        //? if neoforge {
        /*invalidateCapabilities(); // NeoForge-Capability-Cache: Seiten/Rolle geaendert
        *///?}
    }

    @Override
    public java.util.Set<Direction> getAllowedEnergySides() {
        return this.allowedEnergySides;
    }

    @Override
    public void setAllowedFluidSidesFromMultiblockStructure(java.util.Set<Direction> sides) {
        this.allowedFluidSides = safeCopyDirectionSet(sides);
        this.fluidSidesFromMultiblockStructure = true;
        setChanged();
        sendUpdateToClient();
    }

    @Override
    public void setAllowedFluidSides(java.util.Set<Direction> sides) {
        this.allowedFluidSides = safeCopyDirectionSet(sides);
        this.fluidSidesFromMultiblockStructure = false;
        setChanged();
        sendUpdateToClient();
        //? if neoforge {
        /*invalidateCapabilities(); // NeoForge-Capability-Cache: Seiten/Rolle geaendert
        *///?}
    }

    /**
     * Безопасная defensive-копия Set<Direction> в EnumSet. EnumSet.copyOf(Collection)
     * бросает IllegalArgumentException на пустой коллекции; здесь всегда возвращаем
     * валидный EnumSet (пустой ли, нет) и принимаем null как пустое множество.
     */
    private static java.util.EnumSet<Direction> safeCopyDirectionSet(java.util.Set<Direction> sides) {
        java.util.EnumSet<Direction> out = java.util.EnumSet.noneOf(Direction.class);
        if (sides != null && !sides.isEmpty()) {
            out.addAll(sides);
        }
        return out;
    }

    @Override
    public java.util.Set<Direction> getAllowedFluidSides() {
        return this.allowedFluidSides;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide && assemblerModule == null) {
            this.assemblerModule = new MachineModuleAdvancedAssembler(0, this, this.inventory, this.level).setFluidTanks(inputTank, outputTank);
        }
    }

    //? if forge {
    @Override
    public void invalidateCaps() {
        sidedItems.invalidate();
        super.invalidateCaps();
    }
    //?} elif neoforge {
    /*@Override
    public void invalidateHbmCaps() {
        sidedItems.invalidate();
        super.invalidateHbmCaps();
    }
    *///?}

    @Override
    public void setRemoved() {
        if (level != null && level.isClientSide && clientTicker != null) {
            clientTicker.onRemoved();
        }
        super.setRemoved();
    }


    @Nullable
    private ResourceLocation clientRecipeIconCacheId;

    private ItemStack clientRecipeIconCache = ItemStack.EMPTY;

    /** Cached recipe output icon for BER; refreshed when {@link #selectedRecipeId} changes. */
    @OnlyIn(Dist.CLIENT)
    public ItemStack getClientRecipeIcon() {
        ResourceLocation id = selectedRecipeId;
        if (id == null) {
            clientRecipeIconCacheId = null;
            clientRecipeIconCache = ItemStack.EMPTY;
            return ItemStack.EMPTY;
        }
        if (id.equals(clientRecipeIconCacheId)) {
            return clientRecipeIconCache;
        }
        clientRecipeIconCacheId = id;
        Level level = getLevel();
        if (level == null) {
            clientRecipeIconCache = ItemStack.EMPTY;
            return ItemStack.EMPTY;
        }
        clientRecipeIconCache = RecipeHooks.getRecipeByKey(level.getRecipeManager(), id)
                .filter(r -> r instanceof AssemblerRecipe)
                .map(r -> ((AssemblerRecipe) r).getResultItemSafe())
                .orElse(ItemStack.EMPTY);
        return clientRecipeIconCache;
    }

    @Override
    protected BlockPos[] getExtraEnergyPorts() {
        if (level == null || level.isClientSide) return new BlockPos[0];
        if (!(getBlockState().getBlock() instanceof MachineAdvancedAssemblerBlock block)) return new BlockPos[0];

        MultiblockStructureHelper helper = block.getStructureHelper();
        Direction facing = getBlockState().getValue(MachineAdvancedAssemblerBlock.FACING);

        java.util.List<BlockPos> ports = new java.util.ArrayList<>();
        for (BlockPos localPos : helper.getStructureMap().keySet()) {
            // Порты подписки — коннекторы мультиблока. Структура этого сборщика использует
            // роль UNIVERSAL_CONNECTOR ('B'), а не ENERGY_CONNECTOR: фильтр строго по
            // ENERGY_CONNECTOR давал пустой список портов, и машина не могла
            // подписаться на сеть через свои коннекторы (энергия не передавалась).
            com.hbm_m.multiblock.PartRole role = block.getPartRole(localPos);
            if (role.canReceiveEnergy() || role.canSendEnergy()) {
                ports.add(helper.getRotatedPos(worldPosition, localPos, facing));
            }
        }
        return ports.toArray(new BlockPos[0]);
    }

    //? if forge {
    /** Original {@code ISidedInventory}: Slots {4-16}; Zutaten nach Rezept hinein, Ausgabe 16 und verstopfte Eingaenge heraus. */
    private final com.hbm_m.blockentity.SidedItemAccess sidedItems = new com.hbm_m.blockentity.SidedItemAccess(() -> inventory,
            new com.hbm_m.blockentity.SidedItemAccess.Rules() {
                @Override public int[] accessibleSlots(net.minecraft.core.Direction side) { return com.hbm_m.blockentity.SidedItemAccess.range(4, 16); }
                @Override public boolean canInsert(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return isItemValidForSlot(slot, stack); }
                @Override public boolean canExtract(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return slot == 16 || (assemblerModule != null && assemblerModule.isSlotClogged(slot)); }
            });
    //?} elif neoforge {
    /*/^* Original {@code ISidedInventory}: Slots {4-16}; Zutaten nach Rezept hinein, Ausgabe 16 und verstopfte Eingaenge heraus. ^/
    private final com.hbm_m.blockentity.SidedItemAccess sidedItems = new com.hbm_m.blockentity.SidedItemAccess(() -> inventory,
            new com.hbm_m.blockentity.SidedItemAccess.Rules() {
                @Override public int[] accessibleSlots(net.minecraft.core.Direction side) { return com.hbm_m.blockentity.SidedItemAccess.range(4, 16); }
                @Override public boolean canInsert(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return isItemValidForSlot(slot, stack); }
                @Override public boolean canExtract(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return slot == 16 || (assemblerModule != null && assemblerModule.isSlotClogged(slot)); }
            });
    *///?}

    // ── Redstone-over-Radio (1:1 TileEntityMachineAssemblyMachine) ──

    /** Original {@code assemblerModule.restrictedMode} - blaue Fortschrittsleiste im GUI. */
    public boolean isRestrictedMode() {
        return assemblerModule != null && assemblerModule.restrictedMode;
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
        if ((PREFIX_VALUE + "progress").equals(name)) return "" + (assemblerModule != null ? (int) Math.round(assemblerModule.getProgressPercent() * 100) : 0);
        if ((PREFIX_VALUE + "recipe").equals(name))   return com.hbm_m.api.redstoneoverradio.RORRecipeNames.name(selectedRecipeId);
        if ((PREFIX_VALUE + "active").equals(name))   return "" + (assemblerModule != null && assemblerModule.isProcessing() ? 1 : 0);
        return null;
    }

    @Override
    public String runRORFunction(String name, String[] params) {
        // Original: params.length == 1; fremde Rezept-IDs ("ns:pfad") zerfallen am Parametertrenner in zwei Teile
        if ((PREFIX_FUNCTION + "setrecipe").equals(name) && (params.length == 1 || params.length == 2)) {
            this.setSelectedRecipe(com.hbm_m.api.redstoneoverradio.RORRecipeNames.parse(params));
            if (assemblerModule != null) assemblerModule.restrictedMode = true;
            this.setChanged();
            if (level != null && !level.isClientSide) sendUpdateToClient();
            return null;
        }
        return null;
    }

    @Override
    public @org.jetbrains.annotations.Nullable Object getItemHandler(@org.jetbrains.annotations.Nullable net.minecraft.core.Direction side) {
        if (side == null) return this.inventory;
        return sidedItems.get(side);
    }

    // ==================== Upgrades (1:1 TileEntityMachineAssemblyMachine) ====================

    @Override
    public boolean canProvideInfo(UpgradeType type, int level, boolean extendedInfo) {
        return type == UpgradeType.SPEED || type == UpgradeType.POWER || type == UpgradeType.OVERDRIVE;
    }

    @Override
    public void provideInfo(UpgradeType type, int level, List<Component> info, boolean extendedInfo) {
        info.add(com.hbm_m.interfaces.IUpgradeInfoProvider.getStandardLabel(getBlockState().getBlock()));
        if (type == UpgradeType.SPEED) {
            info.add(Component.translatable(com.hbm_m.interfaces.IUpgradeInfoProvider.KEY_SPEED, "+" + (level * 33) + "%"));
            info.add(Component.translatable(com.hbm_m.interfaces.IUpgradeInfoProvider.KEY_CONSUMPTION, "+" + (level * 100) + "%"));
        }
        if (type == UpgradeType.POWER) {
            info.add(Component.translatable(com.hbm_m.interfaces.IUpgradeInfoProvider.KEY_CONSUMPTION, "-" + (level * 25) + "%"));
        }
        if (type == UpgradeType.OVERDRIVE) {
            info.add(Component.translatable(com.hbm_m.interfaces.IUpgradeInfoProvider.KEY_SPEED, "+" + (level * 100) + "%"));
            info.add(Component.translatable(com.hbm_m.interfaces.IUpgradeInfoProvider.KEY_CONSUMPTION, "+" + Math.round(level * 333.33) + "%"));
        }
    }

    @Override
    public Map<UpgradeType, Integer> getValidUpgrades() {
        return VALID_UPGRADES;
    }
}
