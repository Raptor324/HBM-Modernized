package com.hbm_m.blockentity;

import java.util.List;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.hbm_m.api.energy.ItemEnergyAccess;

import com.hbm_m.interfaces.IEnergyConnector;
import com.hbm_m.interfaces.IEnergyProvider;
import com.hbm_m.interfaces.IEnergyReceiver;
import com.hbm_m.interfaces.IMultiblockController;
import com.hbm_m.platform.ModItemStackHandler;
import com.hbm_m.platform.PlatformHooks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import net.minecraftforge.items.IItemHandler;

//? if forge {
import com.hbm_m.api.energy.PackedEnergyCapabilityProvider;
import com.hbm_m.capability.ModCapabilities;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
//?}

//? if neoforge {
/*import net.neoforged.neoforge.capabilities.Capabilities;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.capability.IFluidHandler;
*///?}

/**
 * Базовый класс для всех машин с энергией.
 * Реализует хранение энергии, инвентарь и синхронизацию.
 */
@SuppressWarnings("UnstableApiUsage")
public abstract class BaseMachineBlockEntity extends BaseHbmBlockEntity implements MenuProvider, IEnergyProvider, IEnergyReceiver {

    // Инвентарь
    protected final ModItemStackHandler inventory;
    // neo-pendant: getHbmCapability-Zweig unten (itemHandler/feLow/feHigh als LazyCap)
    //? if forge {
    
    protected LazyOptional<IItemHandler> itemHandler = LazyOptional.empty();//?}

    // Энергия (long для больших значений)
    protected long energy = 0;
    protected long capacity;
    protected final long maxReceive;
    protected final long maxExtract;

    // Отслеживание изменения энергии (для GUI)
    private long lastEnergy = 0;
    private long energyDelta = 0;

    protected boolean networkInitialized = false;

    // Capability провайдеры (Forge)
    //? if forge {
    private final LazyOptional<IEnergyProvider> hbmProvider = LazyOptional.of(() -> this);
    private final LazyOptional<IEnergyReceiver> hbmReceiver = LazyOptional.of(() -> this);
    private final LazyOptional<IEnergyConnector> hbmConnector = LazyOptional.of(() -> this);
    private final PackedEnergyCapabilityProvider feCapabilityProvider;

    // Fluid-капабилити (Forge). Подклассы регистрируют обработчик через setFluidHandler().
    protected LazyOptional<net.minecraftforge.fluids.capability.IFluidHandler> fluidHandlerOpt = LazyOptional.empty();
    //?}
    //? if neoforge {
    /*// Fluid-капабилити (NeoForge): без LazyOptional, храним сам объект-обработчик.
    protected Object fluidHandlerNeo;
    *///?}


    /** Общий доступ к инвентарю машины (loader-agnostic). */
    public ModItemStackHandler getInventory() {
        return inventory;
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        if (level instanceof ServerLevel serverLevel && !serverLevel.isClientSide()) {
            BlockPos pos = this.getBlockPos();
            // Ставим тик-задачу на СЛЕДУЮЩИЙ тик, а не выполняем прямо сейчас
            serverLevel.getServer().tell(new net.minecraft.server.TickTask(
                    serverLevel.getServer().getTickCount() + 1,
                    () -> {
                        if (serverLevel.isLoaded(pos)) {
                            BlockState state = serverLevel.getBlockState(pos);
                            if (state.getBlock() instanceof IMultiblockController controller) {
                                controller.getStructureHelper().attemptAutoRepair(serverLevel, pos, state, controller);
                            }
                        }
                    }
            ));
        }
    }

    /**
     * Loader-agnostic дроп содержимого инвентаря.
     * Используй это вместо Forge-only доступа через ITEM_HANDLER capability.
     */
    public void dropInventoryContents() {
        dropInventory();
    }

    /**
     *  ОСНОВНОЙ КОНСТРУКТОР для машин-потребителей.
     * По умолчанию, maxExtract = 0, потому что нехуй высасывать энергию из того, что не
     * должно её жрать. Машина - не батарейка. Запомни это, или я приду к тебе во сне.
     */
    public BaseMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state,
                                  int inventorySize, long capacity, long receiveRate) {
        this(type, pos, state, inventorySize, capacity, receiveRate, 0L);
    }

    /**
     *  ПОЛНЫЙ КОНСТРУКТОР. Используй это только для тех ебанутых случаев, когда
     * машина должна ВДРУГ начать отдавать энергию. Для батарей, например.
     * Хотя ты же сказал, что они ничего не наследуют. Ну, пусть будет. На всякий.
     */
    public BaseMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state,
                                  int inventorySize, long capacity, long maxReceive, long maxExtract) {
        super(type, pos, state);
        this.inventory = createInventoryHandler(inventorySize);
        this.capacity = capacity;
        this.maxReceive = maxReceive;
        this.maxExtract = maxExtract;
        // neo-pendant: getHbmCapability-Zweig unten (itemHandler/feLow/feHigh als LazyCap)
        //? if forge {
        this.feCapabilityProvider = new PackedEnergyCapabilityProvider(this);//?}
    }

    protected ModItemStackHandler createInventoryHandler(int size) {
        return new ModItemStackHandler(size) {
            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
                if (isCriticalSlot(slot)) sendUpdateToClient();
            }

            @Override
            public boolean isItemValid(int slot, @NotNull ItemStack stack) {
                return isItemValidForSlot(slot, stack);
            }
        };
    }

    // --- Абстрактные методы ---
    protected abstract Component getDefaultName();

    protected abstract boolean isItemValidForSlot(int slot, ItemStack stack);

    protected boolean isCriticalSlot(int slot) {
        return false;
    }

    // --- IEnergyProvider & IEnergyReceiver базовые методы ---
    @Override
    public long getEnergyStored() {
        return this.energy;
    }

    @Override
    public long getMaxEnergyStored() {
        return this.capacity;
    }

    /** Меняет энергетический кап машины (нужно некоторым портам, например химмашине). */
    protected final void setEnergyCapacity(long newCapacity) {
        long cap = Math.max(0L, newCapacity);
        if (cap == this.capacity) return;
        this.capacity = cap;
        if (this.energy > this.capacity) {
            this.energy = this.capacity;
        }
        setChanged();
        sendUpdateToClient();
    }

    @Override
    public void setEnergyStored(long energy) {
        long clamped = Math.max(0, Math.min(this.capacity, energy));
        if (clamped == this.energy) return; // анти-спам: все override'ы обходят super, setChanged() сам не синхронизирует
        this.energy = clamped;
        setChanged();
    }

    @Override
    public long getProvideSpeed() {
        return this.maxExtract;
    }

    @Override
    public long getReceiveSpeed() {
        return this.maxReceive;
    }

    @Override
    public IEnergyReceiver.Priority getPriority() {
        return Priority.NORMAL;
    }

    @Override
    public boolean canConnectEnergy(Direction side) {
        return true;
    }

    // --- IEnergyProvider методы ---
    @Override
    public long extractEnergy(long maxExtract, boolean simulate) {
        if (!canExtract()) return 0;

        long energyExtracted = Math.min(this.energy, Math.min(this.maxExtract, maxExtract));
        if (!simulate && energyExtracted > 0) {
            setEnergyStored(this.energy - energyExtracted);
        }
        return energyExtracted;
    }

    @Override
    public boolean canExtract() {
        return this.maxExtract > 0 && this.energy > 0;
    }

    // --- IEnergyReceiver методы ---
    @Override
    public long receiveEnergy(long maxReceive, boolean simulate) {
        if (!canReceive()) return 0;

        long energyReceived = Math.min(this.capacity - this.energy, Math.min(getReceiveSpeed(), maxReceive));
        if (!simulate && energyReceived > 0) {
            setEnergyStored(this.energy + energyReceived);
        }
        return energyReceived;
    }

    @Override
    public boolean canReceive() {
        return getReceiveSpeed() > 0 && this.energy < this.capacity;
    }

    // --- Отслеживание дельты энергии ---
    protected void updateEnergyDelta(long currentEnergy) {
        this.energyDelta = currentEnergy - this.lastEnergy;
        this.lastEnergy = currentEnergy;
    }

    public long getEnergyDelta() {
        return this.energyDelta;
    }

    // --- Ghost Items (для JEI) ---
    public NonNullList<ItemStack> getGhostItems() {
        return NonNullList.create();
    }

    public static NonNullList<ItemStack> createGhostItemsFromIngredients(List<Ingredient> ingredients) {
        NonNullList<ItemStack> ghostItems = NonNullList.create();
        for (Ingredient ingredient : ingredients) {
            ItemStack[] matchingStacks = ingredient.getItems();
            if (matchingStacks.length > 0) {
                ghostItems.add(matchingStacks[0].copy());
            }
        }
        return ghostItems;
    }

    // --- Настройка Fluid Capability (опционально) ---

    /**
     * Регистрирует обработчик жидкости, который BaseMachineBlockEntity будет отдавать через
     * {@code ForgeCapabilities.FLUID_HANDLER}. Вызывать из {@link #setupFluidCapability()} подкласса.
     * <p>Можно передать:
     * <ul>
     *   <li>HBM {@link com.hbm_m.inventory.fluid.tank.FluidTank} — тогда переиспользуется его
     *       внутренний {@code LazyOptional<IFluidHandler>};</li>
     *   <li>любой {@code net.minecraftforge.fluids.capability.IFluidHandler} — кастомный враппер,
     *       Forge {@code FluidTank} и т.п.</li>
     * </ul>
     */
    protected void setFluidHandler(Object handler) {
        //? if forge {
        if (handler instanceof com.hbm_m.inventory.fluid.tank.FluidTank tank) {
            this.fluidHandlerOpt = (net.minecraftforge.common.util.LazyOptional<net.minecraftforge.fluids.capability.IFluidHandler>) tank.getCapability();
        } else {
            this.fluidHandlerOpt = LazyOptional.of(() -> (net.minecraftforge.fluids.capability.IFluidHandler) handler);
        }
        //?}
        //? if neoforge {
        /*// На NeoForge нет LazyOptional — капабилити это обычный объект.
        // HBM FluidTank отдаёт свой backend напрямую, иначе храним переданный handler как есть.
        if (handler instanceof com.hbm_m.inventory.fluid.tank.FluidTank tank) {
            this.fluidHandlerNeo = tank.getCapability();
        } else {
            this.fluidHandlerNeo = handler;
        }
        *///?}
    }

    protected void setupFluidCapability() {
        if (this instanceof com.hbm_m.api.fluids.IFluidUserMK2 mk2) {
            setFluidHandler(new com.hbm_m.api.fluids.NeoForgeFluidHandlerMK2(mk2));
        }
    }

    // --- NBT ---
    @Override
    protected void writeNbtData(@NotNull CompoundTag tag, @Nullable net.minecraft.core.HolderLookup.Provider registries) {
        tag.put("inventory", inventory.serialize( registries));
        tag.putLong("energy", energy);
        tag.putLong("capacity", capacity);
        tag.putLong("lastEnergy", lastEnergy);
        tag.putLong("energyDelta", energyDelta);
    }

    @Override
    protected void readNbtData(@NotNull CompoundTag tag, @Nullable net.minecraft.core.HolderLookup.Provider registries) {
        CompoundTag inventoryTag = tag.getCompound("inventory");
        if (inventoryTag.contains("Size")) {
            inventoryTag.putInt("Size", inventory.getSlots());
        }
        inventory.deserialize(inventoryTag, registries);
        energy = tag.getLong("energy");
        if (tag.contains("capacity")) {
            capacity = Math.max(0L, tag.getLong("capacity"));
        }
        lastEnergy = tag.getLong("lastEnergy");
        energyDelta = tag.getLong("energyDelta");
    }

    /**
     * Общий гейт синхронизации: setChanged/sendUpdateToClient только при реальном изменении.
     * Миграция ~40 безусловных вызовов на этот хелпер — механическая per-call-site работа.
     */
    protected void syncIf(boolean changed) {
        if (changed) {
            setChanged();
            sendUpdateToClient();
        }
    }

    // ═══════════════════════════ Capabilities ════════════════════════════════

    //? if forge {
    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ModCapabilities.HBM_ENERGY_PROVIDER)  return hbmProvider.cast();
        if (cap == ModCapabilities.HBM_ENERGY_RECEIVER)  return hbmReceiver.cast();
        if (cap == ModCapabilities.HBM_ENERGY_CONNECTOR) return hbmConnector.cast();
        if (cap == ForgeCapabilities.ITEM_HANDLER)        return itemHandler.cast();
        if (cap == ForgeCapabilities.FLUID_HANDLER && fluidHandlerOpt.isPresent()) return fluidHandlerOpt.cast();

        LazyOptional<T> feCap = feCapabilityProvider.getCapability(cap, side);
        if (feCap.isPresent()) return feCap;

        return super.getCapability(cap, side);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        itemHandler = LazyOptional.of(this::getAutomationItemHandler);
        setupFluidCapability();
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        itemHandler.invalidate();
        hbmProvider.invalidate();
        hbmReceiver.invalidate();
        hbmConnector.invalidate();
        feCapabilityProvider.invalidate();
        fluidHandlerOpt.invalidate();
    }
    //?} elif neoforge {
    /*// Spiegel des Forge-getCapability (ModCapabilities meldet das fuer alle eigenen BE-Typen an).
    private final com.hbm_m.platform.LazyCap<IEnergyProvider> hbmProvider = com.hbm_m.platform.LazyCap.of(() -> this);
    private final com.hbm_m.platform.LazyCap<IEnergyReceiver> hbmReceiver = com.hbm_m.platform.LazyCap.of(() -> this);
    private final com.hbm_m.platform.LazyCap<IEnergyConnector> hbmConnector = com.hbm_m.platform.LazyCap.of(() -> this);
    private final com.hbm_m.platform.LazyCap<IEnergyStorage> fe =
            com.hbm_m.platform.LazyCap.of(() -> new com.hbm_m.api.energy.LongEnergyWrapper(this));
    protected com.hbm_m.platform.LazyCap<net.minecraftforge.items.IItemHandler> itemHandler = com.hbm_m.platform.LazyCap.empty();

    @Override
    public <T> com.hbm_m.platform.LazyCap<T> getHbmCapability(com.hbm_m.platform.HbmCap<T> cap, @Nullable Direction side) {
        if (cap == com.hbm_m.platform.HbmCap.HBM_ENERGY_PROVIDER)  return hbmProvider.cast();
        if (cap == com.hbm_m.platform.HbmCap.HBM_ENERGY_RECEIVER)  return hbmReceiver.cast();
        if (cap == com.hbm_m.platform.HbmCap.HBM_ENERGY_CONNECTOR) return hbmConnector.cast();
        if (cap == com.hbm_m.platform.HbmCap.ITEM_HANDLER)         return itemHandler.cast();
        if (cap == com.hbm_m.platform.HbmCap.FLUID_HANDLER && fluidHandlerNeo != null) return com.hbm_m.platform.LazyCap.ofObj(fluidHandlerNeo);

        // PackedEnergyCapabilityProvider: DOWN = obere Bits, sonst untere
        if (cap == com.hbm_m.platform.HbmCap.ENERGY) return fe.cast();

        return super.getHbmCapability(cap, side);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        itemHandler = com.hbm_m.platform.LazyCap.of(this::getAutomationItemHandler);
        setupFluidCapability();
    }

    @Override
    public void invalidateHbmCaps() {
        super.invalidateHbmCaps();
        itemHandler.invalidate();
        hbmProvider.invalidate();
        hbmReceiver.invalidate();
        hbmConnector.invalidate();
        fe.invalidate();
    }
    *///?}

    /**
     * Handler, который видит автоматика (воронки/трубы) через ITEM_HANDLER-капабилити и
     * полиморфный {@link #getItemHandler}. GUI работает с полным инвентарём через
     * {@code ModItemStackHandlerContainer} и ограничений не имеет.
     * Переопределяется машинами с оригинальной slot-логикой автоматизации
     * (аналог {@code getAccessibleSlotsFromSide}/{@code canExtractItem} 1.7.10).
     */
    protected ModItemStackHandler getAutomationItemHandler() {
        return inventory;
    }

    // ═══════════════════════════ Platform-abstracted energy helpers ════════════════════════════════

    /**
     * Извлекает энергию из предмета-батарейки в указанном слоте и заряжает машину.
     * Вся платформенная логика (Forge Capabilities / Fabric Transfer API) скрыта здесь.
     * Конкретные машины просто вызывают {@code chargeFromBatterySlot(BATTERY_SLOT)}.
     */
    protected void chargeFromBatterySlot(int slot) {
        ItemStack batteryStack = inventory.getStackInSlot(slot);
        if (batteryStack.isEmpty()) return;

        long energyNeeded = this.capacity - this.energy;
        if (energyNeeded <= 0) return;
        long maxTransfer = Math.min(energyNeeded, getReceiveSpeed());
        if (maxTransfer <= 0) return;

        boolean transferred = ItemEnergyAccess.getHbmProvider(batteryStack).map(itemEnergy -> {
            if (!itemEnergy.canExtract()) return false;
            long extracted = itemEnergy.extractEnergy(maxTransfer, false);
            if (extracted > 0) {
                setEnergyStored(this.energy + extracted);
                return true;
            }
            return false;
        }).orElse(false);

        if (transferred) return;

        // Чужой FE-предмет: конверсия 5:1 с выравниванием по кванту (ItemEnergyAccess).
        long extractedHe = ItemEnergyAccess.extractHeFromFe(batteryStack, maxTransfer, false);
        if (extractedHe > 0) {
            setEnergyStored(energy + extractedHe);
        }
    }

    /**
     * Передаёт энергию из машины в предмет в указанном слоте (для генераторов).
     * Вся платформенная логика скрыта здесь.
     * Конкретные машины-генераторы вызывают {@code chargeItemInSlot(CHARGE_SLOT)}.
     */
    protected void chargeItemInSlot(int slot) {
        if (this.energy <= 0) return;
        ItemStack itemToCharge = inventory.getStackInSlot(slot);
        if (itemToCharge.isEmpty()) return;

        long toTransfer = Math.min(this.energy, this.maxExtract > 0 ? this.maxExtract : this.maxReceive);
        if (toTransfer <= 0) return;

        chargeStack(itemToCharge, toTransfer);
    }

    /**
     * Заряжает отдельный предмет и вычитает переданную энергию из внутреннего буфера машины.
     * Сначала проверяется HBM-приёмник, затем FE через ItemEnergyAccess (5:1, квант).
     *
     * @return фактически переданная энергия
     */
    protected long chargeStack(ItemStack itemToCharge, long toTransfer) {
        if (itemToCharge == null || itemToCharge.isEmpty() || toTransfer <= 0) return 0L;

        long acceptedHe = ItemEnergyAccess.getHbmReceiver(itemToCharge)
                .filter(target -> target.canReceive())
                .map(target -> target.receiveEnergy(toTransfer, false))
                .orElseGet(() -> ItemEnergyAccess.receiveHeIntoFe(itemToCharge, toTransfer, false));
        if (acceptedHe > 0) {
            setEnergyStored(energy - acceptedHe);
        }
        return acceptedHe;
    }

    /**
     * Проверяет, является ли предмет источником энергии (для валидации батарейного слота).
     * Используй в {@link #isItemValidForSlot} вместо платформенных проверок.
     */
    protected static boolean isEnergyProviderItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return ItemEnergyAccess.getHbmProvider(stack).map(p -> p.canExtract()).orElse(false)
                || ItemEnergyAccess.canForgeExtract(stack);
    }

    /**
     * Проверяет, является ли предмет приёмником энергии (для валидации зарядного слота).
     * Используй в {@link #isItemValidForSlot} вместо платформенных проверок.
     */
    protected static boolean isEnergyReceiverItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return ItemEnergyAccess.getHbmReceiver(stack).isPresent()
                || ItemEnergyAccess.canForgeReceive(stack);
    }

    // ═══════════════════════════ Network initialization ════════════════════════════════

    /**
     * Поддержка подписки на энергосеть (energymk2). Вызывается каждый серверный тик:
     * либо из тика самой машины, либо из централизованного драйвера
     * {@link com.hbm_m.api.energy.EnergySubscriptions#tickAll}.
     * Машина периодически подписывается как receiver/provider к сетям соседних проводников.
     */
    public void ensureNetworkInitialized() {
        if (level != null && !level.isClientSide) {
            // Lazy supplier: массив портов материализуется только после per-tick гейтов
            // внутри EnergySubscriptions.update (dedup/backoff).
            com.hbm_m.api.energy.EnergySubscriptions.update(this, this::getCachedExtraPorts);
        }
    }

    /**
     * Дополнительные позиции портов подписки для мультиблоков.
     * У каждой такой позиции проверяются все 6 граней на предмет проводов.
     * Вызывается также из setRemoved (выгрузка/остановка сервера): доступ к миру
     * только через ChunkSafe, не загружая чанки принудительно.
     */
    protected net.minecraft.core.BlockPos[] getExtraEnergyPorts() {
        return new net.minecraft.core.BlockPos[0];
    }

    // === Кэш портов (дорогой пересбор — раз на изменение структуры, не на каждый тик) ===
    // Инвалидация: setLevel / setRemoved / смена blockstate, плюс 100-тик TTL —
    // любой пропущенный event самолечится в течение 5 с.
    @org.jetbrains.annotations.Nullable
    private net.minecraft.core.BlockPos[] cachedExtraPorts = null;
    private long portsBuiltAtGameTime = Long.MIN_VALUE;
    private static final long PORT_CACHE_TTL_TICKS = 100;

    /** Кэширующая обёртка над {@link #getExtraEnergyPorts()}; используется поставщиком в ensureNetworkInitialized. */
    protected net.minecraft.core.BlockPos[] getCachedExtraPorts() {
        if (level == null || level.isClientSide) return getExtraEnergyPorts();
        long now = level.getGameTime();
        if (cachedExtraPorts == null || now - portsBuiltAtGameTime >= PORT_CACHE_TTL_TICKS) {
            cachedExtraPorts = getExtraEnergyPorts();
            portsBuiltAtGameTime = now;
        }
        return cachedExtraPorts;
    }

    /** Явная инвалидация кэша портов (например, при реллинке capacitor bus). */
    public void invalidateEnergyPortCache() {
        cachedExtraPorts = null;
    }

    @Override
    public void setBlockState(net.minecraft.world.level.block.state.BlockState state) {
        super.setBlockState(state);
        // Сборка/разборка мультиблока меняет blockstate контроллера — порты могли измениться.
        invalidateEnergyPortCache();
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        // Снимаем подписки при удалении, включая порты частей мультиблока
        // (сети сами пересоберутся через recentlyChanged).
        // ПОРЯДОК КРИТИЧЕН: сперва отдаём СТАРЫЙ кэшированный массив в unsubscribeAll —
        // очистка кэша до этого привела бы к отписке от пустых/устаревших портов
        // и утечке receivers в сети.
        if (this.level != null && !this.level.isClientSide) {
            net.minecraft.core.BlockPos[] oldPorts = (cachedExtraPorts != null) ? cachedExtraPorts : getExtraEnergyPorts();
            com.hbm_m.api.energy.EnergySubscriptions.unsubscribeAll(this, oldPorts);
        }
        invalidateEnergyPortCache();
    }

    // И при загрузке/установке блока:
    @Override
    public void setLevel(Level pLevel) {
        super.setLevel(pLevel);
        invalidateEnergyPortCache();
        // Регистрируемся в централизованном драйвере подписок энергосети
        // (setLevel вызывается vanilla и при загрузке чанка, и при установке блока)
        if (pLevel != null && !pLevel.isClientSide) {
            com.hbm_m.api.energy.EnergySubscriptions.register(this);
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════════════════════
    //  Polymorphic Capability Providers (для NeoForge автоматической регистрации)
    // ════════════════════════════════════════════════════════════════════════════════════════════

    @Override
    public @Nullable Object getItemHandler(@Nullable net.minecraft.core.Direction side) {
        return getAutomationItemHandler();
    }

    @Override
    public @Nullable Object getEnergyStorage(@Nullable net.minecraft.core.Direction side) {
        if (!canConnectEnergy(side)) return null;
        //? if neoforge {
        /*return new com.hbm_m.api.energy.LongEnergyWrapper(this);
        *///?} else {
        return null;
        //?}
    }

    @Override
    public @Nullable Object getFluidHandler(@Nullable net.minecraft.core.Direction side) {
        // Если машина реализует IFluidUserMK2 — super вернёт NeoForgeFluidHandlerMK2
        Object superHandler = super.getFluidHandler(side);
        if (superHandler != null) return superHandler;

        // Если у машины есть локальный бак через setFluidHandler
        //? if neoforge {
        /*if (this.fluidHandlerNeo instanceof net.minecraftforge.fluids.capability.IFluidHandler neoHandler) {
            return neoHandler;
        }
        *///?}
        return null;
    }
}