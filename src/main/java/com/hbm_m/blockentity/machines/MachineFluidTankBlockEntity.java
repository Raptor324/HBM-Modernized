package com.hbm_m.blockentity.machines;

import java.util.List;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.hbm_m.api.fluids.ConnectionPriority;
import com.hbm_m.api.fluids.IFluidStandardTransceiverMK2;
import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.machines.BarrelTankBlock;
import com.hbm_m.block.machines.FluidDuctBlock;
import com.hbm_m.block.machines.MachineFluidTankBlock;
import com.hbm_m.blockentity.BaseHbmBlockEntity;
import com.hbm_m.blockentity.IPersistentNBT;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.interfaces.IMultiblockSidedIO;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.inventory.fluid.tank.FluidTank;
import com.hbm_m.inventory.fluid.trait.FT_Corrosive;
import com.hbm_m.inventory.fluid.trait.FT_Flammable;
import com.hbm_m.inventory.fluid.FluidType;
import com.hbm_m.inventory.fluid.trait.FluidTraitSimple.FT_Amat;
import com.hbm_m.inventory.fluid.trait.FluidTraitSimple.FT_Gaseous;
import com.hbm_m.inventory.fluid.trait.FluidTraitSimple.FT_Gaseous_ART;
import com.hbm_m.inventory.menu.MachineFluidTankMenu;
import com.hbm_m.item.liquids.FluidIdentifierItem;
import com.hbm_m.item.liquids.InfiniteFluidItem;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.multiblock.MultiblockStructureHelper;
import com.hbm_m.platform.ModItemStackHandler;
import com.hbm_m.platform.PlatformHooks;
import com.hbm_m.platform.FluidHooks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.Level.ExplosionInteraction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import com.hbm_m.platform.MobHooks;
//? if forge {
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
//?}
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;

@SuppressWarnings("UnstableApiUsage")
public class MachineFluidTankBlockEntity extends BaseHbmBlockEntity
        implements MenuProvider, IMultiblockSidedIO, IFluidStandardTransceiverMK2, IPersistentNBT,
                com.hbm_m.api.redstoneoverradio.IRORValueProvider,
                com.hbm_m.api.redstoneoverradio.IRORInteractive,
                com.hbm_m.api.tile.IOverpressurable,
                com.hbm_m.api.tile.IRepairable {

    public static final int SLOT_ID_IN = 0;
    /** Серверный пересчёт соединений труб вокруг мультиблока, отложенный из {@link #onLoad()} до первого тика. */
    private boolean ductRefreshPending;
    public static final int SLOT_ID_OUT = 1;
    public static final int SLOT_LOAD_IN = 2;
    public static final int SLOT_LOAD_OUT = 3;
    public static final int SLOT_UNLOAD_IN = 4;
    public static final int SLOT_UNLOAD_OUT = 5;

    public static final int MODES = 4;
    private static final int TANK_CAPACITY = 256000;

    /** Port of {@code BlockEntityBarrel.ROR} (NEXT): value/function registry for ROR torches. */
    private static final String[] ROR = new String[] {
            com.hbm_m.api.redstoneoverradio.IRORInfo.PREFIX_VALUE + "type",
            com.hbm_m.api.redstoneoverradio.IRORInfo.PREFIX_VALUE + "fill",
            com.hbm_m.api.redstoneoverradio.IRORInfo.PREFIX_VALUE + "fillpercent",
            com.hbm_m.api.redstoneoverradio.IRORInfo.PREFIX_FUNCTION + "setmode"
                    + com.hbm_m.api.redstoneoverradio.IRORInteractive.NAME_SEPARATOR + "mode (0-3)",
            com.hbm_m.api.redstoneoverradio.IRORInfo.PREFIX_FUNCTION + "setmode"
                    + com.hbm_m.api.redstoneoverradio.IRORInteractive.NAME_SEPARATOR + "mode"
                    + com.hbm_m.api.redstoneoverradio.IRORInteractive.PARAM_SEPARATOR + "fallback (0-3)",
    };

    /**
     * Режим ввода/вывода.
     * Паритет 1.7.10: дефолт 0 ("приём только"), как в оригинальном TileEntityBarrel/TileEntityMachineFluidTank.
     */
    private short mode = 0;
    public boolean hasExploded = false;
    /** Guards against one blast calling into every block of the tank in turn. */
    public Object lastExplosion = null;
    public boolean onFire = false;
    private byte lastRedstone = 0;
    private int age = 0;
    /** Last (type, fill) pushed to clients — NEXT syncs mode+tank every tick (networkPackNT(50)); MK2 movement bypasses the inventory-processing sync, so we re-send on change here. */
    private Fluid lastSyncedType;
    private int lastSyncedFill;

    private final FluidTank fluidTank;
    private final ModItemStackHandler itemHandler;
    protected final ContainerData data;

    //? if forge {
    private final LazyOptional<IItemHandler> lazyItemHandler;
    private final LazyOptional<IItemHandler> lazyAutomationItemHandler;
    private final LazyOptional<IFluidHandler> lazyFluidHandler;
    //?}

    /** Разрешённые стороны прямого подключения к контроллеру. Если {@link #fluidSidesFromMultiblockStructure} — пусто допустимо (= ни одной стороны); иначе пусто = все стороны. */
    private java.util.Set<Direction> allowedFluidSides = java.util.EnumSet.noneOf(Direction.class);
    /** Набор из tuple fluidSideMap символа контроллера при постройке мультиблока. */
    private boolean fluidSidesFromMultiblockStructure = false;

    public MachineFluidTankBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.FLUID_TANK_BE.get(), pos, state, TANK_CAPACITY);
    }

    /**
     * Used by subclasses (e.g. BAT9000) that reuse this class's logic wholesale with a different
     * registered {@link net.minecraft.world.level.block.entity.BlockEntityType} and capacity.
     */
    protected MachineFluidTankBlockEntity(net.minecraft.world.level.block.entity.BlockEntityType<?> type, BlockPos pos, BlockState state, int capacity) {
        super(type, pos, state);

        this.fluidTank = new FluidTank(ModFluids.NONE.getSource(), capacity);

        this.itemHandler = new ModItemStackHandler(6) {
            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
            }
            // Паритет NEXT BlockEntityBarrel.canPlaceItem: в слот 0 — только идентификатор
            // жидкости; в 2 — контейнер с содержимым, которое бак примет; в 4 — контейнер
            // с местом под жидкость бака; выходы 1/3/5 закрыты всегда.
            @Override
            public boolean isItemValid(int slot, @NotNull ItemStack stack) {
                return canPlaceItem(slot, stack);
            }
        };

        this.data = new ContainerData() {
            @Override
            public int get(int index) {
                switch (index) {
                    case 0: return fluidTank.getFill();
                    case 1: return BuiltInRegistries.FLUID.getId(fluidTank.getTankType());
                    case 2: return mode;
                    case 3: return hasExploded ? 1 : 0;
                    case 4: return onFire ? 1 : 0;
                    case 5: return fluidTank.getPressure();
                    default: return 0;
                }
            }
            @Override
            public void set(int index, int value) {
                switch (index) {
                    case 2: mode = (short) value; break;
                    case 3: hasExploded = value == 1; break;
                    case 4: onFire = value == 1; break;
                }
            }
            @Override
            public int getCount() { return 6; }
        };

        //? if forge {
        this.lazyItemHandler = LazyOptional.of(() -> itemHandler);
        this.lazyAutomationItemHandler = LazyOptional.of(this::getAutomationItemHandler);
        this.lazyFluidHandler = LazyOptional.of(() -> new NetworkFluidHandlerWrapper(this));
        //?}
    }

    @Override
    public void onLoad() {
        super.onLoad();
        // Важно: при загрузке чанка load(NBT) может отработать до установки level у BE,
        // поэтому refreshAdjacentFluidDuctConnections() там иногда пропускается.
        // Дёргаем повторно здесь, чтобы визуальные соединения труб всегда пересчитались после перезахода.
        if (level == null) return;
        if (level.isClientSide) {
            refreshAdjacentFluidDuctConnections();
            return;
        }
        // Сервер: onLoad приходит и при ленивом продвижении BE во время СОХРАНЕНИЯ чанка
        // (ChunkSerializer.write -> promotePendingBlockEntity), когда чанк уже выгружается.
        // getBlockState/updateNeighborsAt там синхронно возвращали его и соседей в память
        // (managedBlock на серверном потоке). Пересчёт отложен до первого тика машины.
        ductRefreshPending = true;
    }

    // =====================================================================================
    // IFluidStandardTransceiverMK2 — нативное участие в MK2-сети.
    // Mode (1:1 с 1.7.10 TileEntityMachineFluidTank): 0=fill only (приём из сети),
    // 1=fill+drain буфер, 2=drain only (отдача в сеть), 3=lock.
    // Совпадает с gui.hbm_m.fluid_tank.mode.*: 0 Input only, 2 Output only.
    // Приоритет: режим 1 (буфер) → LOW, чтобы обычные приёмники забирали жидкость первыми
    // (как 1.7.10 TileEntityMachineFluidTank#getFluidPriority).
    // =====================================================================================

    private static final FluidTank[] EMPTY_TANKS = new FluidTank[0];
    private static final long BASE_NETWORK_SPEED_MB_PER_TICK = 1_000_000_000L;

    @Override
    public FluidTank[] getAllTanks() { return new FluidTank[]{ fluidTank }; }

    /** В сеть сливаем, если режим разрешает drain (1/2) и взорванный — нет. */
    @Override
    public FluidTank[] getSendingTanks() {
        if (hasExploded || mode == 0 || mode == 3) return EMPTY_TANKS;
        return new FluidTank[]{ fluidTank };
    }

    /** Из сети принимаем, если режим разрешает fill (0/1) и взорванный — нет. */
    @Override
    public FluidTank[] getReceivingTanks() {
        if (hasExploded || mode == 2 || mode == 3) return EMPTY_TANKS;
        return new FluidTank[]{ fluidTank };
    }

    @Override
    public long getProviderSpeed(Fluid fluid, int pressure) {
        if (hasExploded || mode == 0 || mode == 3) return 0L;
        if (isBarrelFamily()) {
            // Паритет NEXT BlockEntityBarrel.getProviderSpeed (Long.MAX_VALUE — вся бочка
            // уходит за один проход сети): полупроизводных ограничений нет.
            return fluidTank.getDynamicNetworkSpeedMb(BASE_NETWORK_SPEED_MB_PER_TICK, true);
        }
        // Паритет NEXT BlockEntityMachineFluidTank.getProviderSpeed: max(500, fill/100) mB/t.
        return Math.max(500L, fluidTank.getFill() / 100L);
    }

    @Override
    public long getReceiverSpeed(Fluid fluid, int pressure) {
        if (hasExploded || mode == 2 || mode == 3) return 0L;
        if (isBarrelFamily()) {
            // Паритет NEXT BlockEntityBarrel.getReceiverSpeed: весь объём за такт.
            return fluidTank.getDynamicNetworkSpeedMb(BASE_NETWORK_SPEED_MB_PER_TICK, false);
        }
        // Паритет NEXT BlockEntityMachineFluidTank.getReceiverSpeed: max(500, (max-fill)/100) mB/t.
        return Math.max(500L, (fluidTank.getMaxFill() - fluidTank.getFill()) / 100L);
    }

    /**
     * Разделение ролей этого базового класса. В NEXT это два класса: BlockEntityMachineFluidTank
     * (универсальный бак 5x3x3: визуальный amat-взрыв без разрушений, ремонтопригодный wreck,
     * ограниченная скорость сети) и BlockEntityBarrel (собственно бочки, а также bigass tank и
     * Orbus — в NEXT оба наследуют BlockEntityBarrel: разрушение с терра-взрывом, вся ёмкость за
     * проход сети). В Modernized обе роли играет этот класс; семейство бочек определяется
     * блоком {@link BarrelTankBlock} (все они на нём сидят).
     */
    private boolean isBarrelFamily() {
        return getBlockState().getBlock() instanceof BarrelTankBlock;
    }

    @Override
    public boolean isLoaded() {
        return level != null && !isRemoved() && level.isLoaded(worldPosition);
    }

    @Override
    public ConnectionPriority getFluidPriority() {
        // mode == 1 → буфер: заливать в последнюю очередь (LOW), как 1.7.10.
        if (!hasExploded && mode == 1) return ConnectionPriority.LOW;
        return ConnectionPriority.NORMAL;
    }

    @Override
    public boolean canConnect(Fluid fluid, Direction fromDir) {
        if (fromDir == null || hasExploded) return false;
        // Если стороны заданы (через мультиблок-структуру или вручную) — фильтруем.
        if (!isFluidSideAllowed(fromDir)) return false;
        // Принимаем подключение либо по совпадению типа, либо если бак ещё пуст и тип не зафиксирован.
        Fluid current = fluidTank.getTankType();
        if (current == null || current == Fluids.EMPTY || current == ModFluids.NONE.getSource()) {
            return true;
        }
        return com.hbm_m.api.fluids.VanillaFluidEquivalence.sameSubstance(current, fluid);
    }

    /**
     * Бесконечный источник, если в инвентаре лежит {@link InfiniteFluidItem} c instant-режимом
     * (порт fluid_barrel_infinite из 1.7.10).
     */
    @Override
    public boolean isInfiniteNetworkSource(Fluid fluid) {
        if (hasExploded || mode == 0 || mode == 3) return false;
        if (!com.hbm_m.api.fluids.VanillaFluidEquivalence.sameSubstance(fluid, fluidTank.getTankType())) return false;
        return hasInstantInfiniteBarrel();
    }

    /** Бесконечный сток-утилизатор по тем же критериям. */
    @Override
    public boolean isInfiniteNetworkSink(Fluid fluid) {
        if (hasExploded || mode == 2 || mode == 3) return false;
        if (!com.hbm_m.api.fluids.VanillaFluidEquivalence.sameSubstance(fluid, fluidTank.getTankType())) return false;
        return hasInstantInfiniteBarrel();
    }

    private boolean hasInstantInfiniteBarrel() {
        for (int i = 0; i < itemHandler.getSlots(); i++) {
            ItemStack stack = itemHandler.getStackInSlot(i);
            if (stack.isEmpty()) continue;
            if (stack.getItem() instanceof InfiniteFluidItem inf && inf.isInstantNetwork()) {
                return true;
            }
        }
        return false;
    }

    public static void tick(Level level, BlockPos pos, BlockState state, MachineFluidTankBlockEntity entity) {
        if (level.isClientSide) return;

        if (entity.ductRefreshPending) {
            entity.ductRefreshPending = false;
            entity.refreshAdjacentFluidDuctConnections();
        }

        entity.updateTilt();

        // 1.7.10-стиль: подписываемся на трубы у разрешённых сторон.
        // FluidDuctBlockEntity#tick сам по себе нас не подключит, потому что мы IFluidConnectorMK2
        // (это сделано умышленно — нативный MK2-путь даёт давление/приоритет/per-(fluid,pressure)).
        Fluid mk2Type = entity.fluidTank.getTankType();
        // Neighbor-scan (6 направлений: getBlockEntity + trySubscribe/tryProvide).
        // trySubscribe — раз в 5 тиков (probeDue, фаза размазана по позиции; покрывает все
        // наследники barrel/steel/tcalloy/BAT9000/Orbus/BAT) — регистрация идемпотентна.
        // tryProvide — каждый тик: его вторая ветка — прямой пуш в соседний приёмник, гейт
        // делил бы пропускную способность выдачи. Fill-проверка не даёт сканировать соседей,
        // пока бак пуст или режим — только приём.
        boolean mk2Ready = mk2Type != null && mk2Type != Fluids.EMPTY && mk2Type != ModFluids.NONE.getSource();
        boolean subscribeDue = mk2Ready && entity.probeDue(5);
        boolean provideNow = mk2Ready && !entity.hasExploded && entity.mode != 0 && entity.mode != 3
                && entity.fluidTank.getFill() > 0;
        if (subscribeDue || provideNow) {
            for (Direction dir : Direction.values()) {
                if (!entity.isFluidSideAllowed(dir)) continue;
                BlockPos pipePos = pos.relative(dir);
                BlockEntity pipeBe = level.getBlockEntity(pipePos);
                // Подписываемся только в HBM-трубы/коннекторы; на чужие машины (или Forge IFluidHandler-машины)
                // продолжит работать классический путь через Forge capability.
                if (!(pipeBe instanceof com.hbm_m.api.fluids.IFluidConnectorMK2)) continue;

                // mode != 2/3 → принимаем
                if (subscribeDue && !entity.hasExploded && entity.mode != 2 && entity.mode != 3) {
                    entity.trySubscribe(mk2Type, pipeBe, level, pipePos, dir);
                }
                // mode != 0/3 и есть содержимое → отдаём
                if (provideNow) {
                    entity.tryProvide(entity.fluidTank.getTankType(), entity.fluidTank.getPressure(), pipeBe, level, pipePos, dir);
                }
            }
        }

        if (!entity.hasExploded) {
            entity.age++;
            if (entity.age >= 20) {
                entity.age = 0;
                entity.setChanged();
                // Паритет NEXT networkPackNT(50): движение жидкости через MK2-сеть не проходит
                // через inventory-processing, поэтому клиент (NFPA-ромбы/ниппели рендера, GUI)
                // не видел изменений. Шлём апдейт при изменении типа/уровня, не чаще раза в секунду.
                Fluid syncType = entity.fluidTank.getTankType();
                int syncFill = entity.fluidTank.getFill();
                if (entity.lastSyncedType != syncType || entity.lastSyncedFill != syncFill) {
                    entity.lastSyncedType = syncType;
                    entity.lastSyncedFill = syncFill;
                    level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS | Block.UPDATE_IMMEDIATE);
                }
            }

            // Original TileEntityBarrel: "For when Tom's firestorm hits a barrel full of water"
            // (FFA merge loss restore): полная водяная бочка под открытым небом во время
            // файрсторма взрывается.
            if (entity.fluidTank.getTankType() == ModFluids.WATER.getSource() && level instanceof ServerLevel sl
                    && com.hbm_m.saveddata.TomSaveData.forWorld(sl).fire > 1e-5) {
                int light = level.getBrightness(net.minecraft.world.level.LightLayer.SKY, pos);
                if (light > 7) {
                    level.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 5F, true, Level.ExplosionInteraction.BLOCK);
                }
            }

            if (entity.fluidTank.getFill() > 0) {
                Fluid type = entity.fluidTank.getTankType();
                FluidType ftype = FluidType.forFluid(type);
                if (ftype.isAntimatter() && !entity.canStoreAntimatter()) {
                    if (entity.isBarrelFamily()) {
                        // Паритет NEXT BlockEntityBarrel.checkFluidInteraction: ветка FT_Amat стоит
                        // ПЕРЕД ветками по материалам бочки (в т.ч. пластик) и НЕ заходит в
                        // переопределяемый обработчик — любая не-antimatter бочка уничтожается
                        // без дропа, затем взрыв power 5 с огнём; BE после этого удалён — выходим.
                        entity.fluidTank.fill(0);
                        level.destroyBlock(pos, false);
                        level.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 5F, true, Level.ExplosionInteraction.BLOCK);
                    } else {
                        // Паритет NEXT BlockEntityMachineFluidTank.tickServer: ТОЛЬКО визуальный
                        // amat-взрыв (без разрушения блоков), бак переходит в ремонтопригодный
                        // wreck и опустошается — блок выживает.
                        entity.spawnAntimatterBlast();
                        entity.explode();
                        entity.fluidTank.setFill(0);
                    }
                    return;
                } else if (ftype.isCorrosive()) {
                    FT_Corrosive corrosive = ftype.getTrait(FT_Corrosive.class);
                    boolean highly = corrosive != null && corrosive.isHighlyCorrosive();
                    boolean incompatible = highly ? !entity.canStoreHighlyCorrosive() : !entity.canStoreCorrosive();
                    if (incompatible) {
                        if (entity.handleIncompatibleFluid(ftype)) return;
                    }
                } else if (ftype.isHot() && !entity.canStoreHot()) {
                    if (entity.handleIncompatibleFluid(ftype)) return;
                }
            }

            if (entity.hasExploded) {
                entity.updateLeak(entity.calculateLeakAmount());
                return;
            }

            // --- ОБРАБОТКА ИНВЕНТАРЯ ---
            // Сначала идентификатор: тип бака должен быть известен до loadTank (ведра, InfiniteFluidItem в том же тике).
            boolean changed = false;
            ItemStack[] slotsArray = entity.getSlotsArray();

            if (entity.fluidTank.setType(SLOT_ID_IN, SLOT_ID_OUT, slotsArray)) {
                changed = true;
            }

            if (entity.fluidTank.loadTank(SLOT_LOAD_IN, SLOT_LOAD_OUT, slotsArray)) {
                changed = true;
            }

            // TANK -> ITEM
            if (entity.fluidTank.unloadTank(SLOT_UNLOAD_IN, SLOT_UNLOAD_OUT, slotsArray)) {
                changed = true;
            }

            if (changed) {
                // Применяем изменения слотов обратно в Handler, так как FluidTank работает с массивом
                entity.applySlotsArray(slotsArray);
                entity.setChanged();
                	level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS | Block.UPDATE_IMMEDIATE);
                entity.refreshAdjacentFluidDuctConnections();
            }

        } else {
            if (entity.fluidTank.getFill() > 0) {
                entity.updateLeak(entity.calculateLeakAmount());
            }
        }

        byte comp = entity.getComparatorPower();
        if (comp != entity.lastRedstone) {
            entity.lastRedstone = comp;
            level.updateNeighborsAt(pos, state.getBlock());
            entity.setChanged();
        }
    }

    @Override
    protected void applyClientUpdate(@NotNull CompoundTag tag, @org.jetbrains.annotations.Nullable net.minecraft.core.HolderLookup.Provider registries) {
        // Применяем NBT (аналог старого handleUpdateTag → load/readNbtData)
        super.applyClientUpdate(tag, registries);
        if (level != null && level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_IMMEDIATE);
            refreshAdjacentFluidDuctConnections();
        }
    }

    /**
     * Уведомляет соседей (в т.ч. multipart-трубы) о смене доступности/типа жидкости: все блоки мультиблока,
     * чтобы обновились соединения у лиц коннекторов.
     */
    public void refreshAdjacentFluidDuctConnections() {
        Level level = this.level;
        if (level == null) return;
        if (level.isClientSide) {
            refreshFluidDuctVisualsAroundMultiblock();
            return;
        }
        BlockState st = getBlockState();
        Block blk = st.getBlock();
        if (blk instanceof MachineFluidTankBlock tankBlock) {
            Direction facing = st.getValue(MachineFluidTankBlock.FACING);
            MultiblockStructureHelper helper = tankBlock.getStructureHelper();
            for (BlockPos p : helper.getAllPartPositions(worldPosition, facing)) {
                // Часть мультиблока за границей незагруженного чанка: без загрузки чанка.
                if (!com.hbm_m.platform.LevelHooks.isChunkLoadedNow(level, p)) continue;
                Block at = level.getBlockState(p).getBlock();
                level.updateNeighborsAt(p, at);
            }
        } else {
            level.updateNeighborsAt(worldPosition, blk);
        }
    }

    /**
     * На клиенте {@link Level#updateNeighborsAt} не дергает пересчёт multipart у труб — после синка сторон жидкости
     * рукава остаются как до постройки. Пересчитываем состояние каждой соседней трубы у всех блоков мультиблока.
     */
    private void refreshFluidDuctVisualsAroundMultiblock() {
        Level level = this.level;
        if (level == null || !level.isClientSide) return;
        BlockState st = getBlockState();
        if (!(st.getBlock() instanceof MachineFluidTankBlock tankBlock)) {
            for (Direction d : Direction.values()) {
                BlockPos n = worldPosition.relative(d);
                BlockState bs = level.getBlockState(n);
                if (bs.getBlock() instanceof FluidDuctBlock duct) {
                    BlockState next = duct.getConnectionState(level, n);
                    if (!next.equals(bs)) {
                        level.setBlock(n, next, Block.UPDATE_CLIENTS);
                    }
                }
            }
            return;
        }
        Direction facing = st.getValue(MachineFluidTankBlock.FACING);
        MultiblockStructureHelper helper = tankBlock.getStructureHelper();
        for (BlockPos p : helper.getAllPartPositions(worldPosition, facing)) {
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                BlockState bs = level.getBlockState(n);
                if (bs.getBlock() instanceof FluidDuctBlock duct) {
                    BlockState next = duct.getConnectionState(level, n);
                    if (!next.equals(bs)) {
                        level.setBlock(n, next, Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
    }

    public ResourceLocation getTankTextureLocation() {
        Fluid fluid = fluidTank.getTankType();

        if (fluid == null || fluid == Fluids.EMPTY || fluid == ModFluids.NONE.getSource()) {
            return ResourceLocation.fromNamespaceAndPath(MainRegistry.MOD_ID, "block/tank/tank_none");
        }

        ResourceLocation typeId = BuiltInRegistries.FLUID.getKey(fluid);
        String fluidName = typeId != null ? typeId.getPath() : "none";

        return ResourceLocation.fromNamespaceAndPath(MainRegistry.MOD_ID, "block/tank/tank_" + fluidName);
    }

    /** true fuer die Faesser (barrel_*), false fuer die grossen Tanks. */
    public boolean isBarrel() {
        return this instanceof BarrelIronBlockEntity || this instanceof BarrelSteelBlockEntity || this instanceof BarrelPlasticBlockEntity
                || this instanceof BarrelCorrodedBlockEntity || this instanceof BarrelTcalloyBlockEntity || this instanceof BarrelAntimatterBlockEntity;
    }

    /**
     * E3 (Fork, nur mit Addon): Faesser sind {@code IOverpressurable} (Space {@code TileEntityBarrel}). Ohne Addon
     * (Master) nehmen weder Faesser noch grosse Tanks teil - RBMK-Ueberdruck entfernt und sprengt sie wie bisher.
     */
    @Override
    public boolean handlesOverpressure() {
        return isBarrel() && com.hbm_m.api.space.SpaceApi.forkActive();
    }

    /** Space {@code TileEntityBarrel.explode}: {@code hasExploded} wird dort nie gesetzt -> nur {@code setChanged}. */
    @Override
    public void explode(net.minecraft.world.level.Level world, net.minecraft.core.BlockPos pos) {
        this.setChanged();
    }

    public void explode() {
        if (this.hasExploded) return;
        this.hasExploded = true;
        this.onFire = FluidType.forFluid(fluidTank.getTankType()).hasTrait(FT_Flammable.class);
        this.setChanged();
        syncExplodedState();
    }
    /**
     * Pushes {@code hasExploded} into the blockstate so the wrecked model is used. The state is
     * the single source of truth for rendering; the field stays authoritative for behaviour.
     */
    private void syncExplodedState() {
        if (level == null || level.isClientSide) return;
        net.minecraft.world.level.block.state.BlockState state = getBlockState();
        if (!state.hasProperty(com.hbm_m.block.machines.MachineFluidTankBlock.EXPLODED)) return;
        if (state.getValue(com.hbm_m.block.machines.MachineFluidTankBlock.EXPLODED) == this.hasExploded) return;
        level.setBlock(worldPosition, state.setValue(com.hbm_m.block.machines.MachineFluidTankBlock.EXPLODED, this.hasExploded), 3);
    }

    // ═══════════════════════════ IRepairable (порт 1.7.10) ═══════════════════════════
    // Оригинал: TileEntityMachineFluidTank реализует IRepairable; ремонт запускает
    // блок по клику газовой горелкой (onScrew/TORCH), материалы списываются с игрока.

    /** 1.7.10 {@code IRepairable.isDamaged()}. */
    @Override
    public boolean isDamaged() {
        return this.hasExploded;
    }

    /** 1.7.10 {@code IRepairable.getRepairMaterials()}: 6 стальных пластин. */
    @Override
    public java.util.List<com.hbm_m.api.tile.IRepairable.RepairStack> getRepairMaterials() {
        return java.util.List.of(new com.hbm_m.api.tile.IRepairable.RepairStack(
                net.minecraft.world.item.crafting.Ingredient.of(com.hbm_m.item.material.ModMaterialItems.item(
                        com.hbm_m.item.material.ModMaterials.STEEL, com.hbm_m.item.material.MaterialShape.PLATE)), 6));
    }

    /** Original {@code repair}: nur die Beschaedigung, ein Brand brennt weiter. */
    @Override
    public void repair() {
        this.hasExploded = false;
        this.setChanged();
        syncExplodedState();
    }

    /** 1:1 {@code tryExtinguish}: Wasser auf brennende Fluessigkeit laesst den Tank explodieren (FFA merge loss restore). */
    @Override
    public void tryExtinguish(net.minecraft.world.level.Level world, net.minecraft.core.BlockPos pos,
                              com.hbm_m.api.tile.IRepairable.EnumExtinguishType type) {
        if (!this.hasExploded || !this.onFire) return;

        if (type == com.hbm_m.api.tile.IRepairable.EnumExtinguishType.WATER) {
            // extinguishing oil with water is a terrible idea!
            if (FluidType.forFluid(fluidTank.getTankType()).hasTrait(com.hbm_m.inventory.fluid.trait.FluidTraitSimple.FT_Liquid.class)) {
                world.explode(null, worldPosition.getX() + 0.5, worldPosition.getY() + 1.5, worldPosition.getZ() + 0.5, 5F, true, net.minecraft.world.level.Level.ExplosionInteraction.BLOCK);
            } else {
                this.onFire = false;
                this.setChanged();
                return;
            }
        }

        if (type == com.hbm_m.api.tile.IRepairable.EnumExtinguishType.FOAM || type == com.hbm_m.api.tile.IRepairable.EnumExtinguishType.CO2) {
            this.onFire = false;
            this.setChanged();
        }
    }

    // ═══════════════════════════ IPersistentNBT (порт 1.7.10) ═══════════════════════════
    // Дроп несёт жидкость (тип + количество), режим и состояние взрыва под ключом
    // "persistent"; пустой целый бак дропается чистым предметом без NBT — как в оригинале.

    @Override
    public void writeNBT(CompoundTag nbt) {
        if (fluidTank.getFill() == 0 && !this.hasExploded) return;
        CompoundTag data = new CompoundTag();
        this.fluidTank.writeToNBT(data, "tank");
        data.putShort("mode", mode);
        data.putBoolean("hasExploded", hasExploded);
        data.putBoolean("onFire", onFire);
        // Вместо _max из подтега tank оригинала: наш FluidTank не пишет ёмкость,
        // а тултип предмета восстанавливает "x/y mB" без блок-сущности.
        data.putInt("tank_max", fluidTank.getMaxFill());
        nbt.put(IPersistentNBT.NBT_PERSISTENT_KEY, data);
    }

    @Override
    public void readNBT(CompoundTag nbt) {
        CompoundTag data = nbt.getCompound(IPersistentNBT.NBT_PERSISTENT_KEY);
        this.fluidTank.readFromNBT(data, "tank");
        this.mode = data.contains("mode") ? data.getShort("mode") : 0;
        this.hasExploded = data.getBoolean("hasExploded");
        this.onFire = data.getBoolean("onFire");
        setChanged();
    }

    // ═══════════════════════════ Material fluid-storage capability (barrel tiers) ════════════════
    // Defaults match this base tank's pre-existing behavior: tolerates regular corrosive fluids and
    // hot fluids fine, but not highly corrosive or antimatter. Subclasses (barrel material variants)
    // override to widen/narrow this per the original mod's per-material tooltip ("Can/cannot store
    // hot/corrosive/highly corrosive fluids/antimatter").

    protected boolean canStoreHot() { return true; }
    protected boolean canStoreCorrosive() { return true; }
    protected boolean canStoreHighlyCorrosive() { return false; }
    protected boolean canStoreAntimatter() { return false; }

    /**
     * Called when the currently-stored fluid exceeds this tank's material capability (see above).
     * Default behavior matches the pre-existing generic tank damage: mark {@link #hasExploded} and
     * start slowly leaking in place. Subclasses may instead replace the block/BlockEntity entirely
     * (e.g. Iron Barrel turning into a Corroded Barrel) - return {@code true} in that case so the
     * caller (the static {@link #tick}) stops touching this now-stale BlockEntity instance.
     */
    protected boolean handleIncompatibleFluid(FluidType ftype) {
        explode();
        return false;
    }

    protected int calculateLeakAmount() {
        Fluid type = fluidTank.getTankType();
        FluidType ftype = FluidType.forFluid(type);
        int max = fluidTank.getMaxFill();
        int current = fluidTank.getFill();
        
        if (ftype.isAntimatter()) {
            return current;
        } else if (ftype.hasTrait(FT_Gaseous.class) || ftype.hasTrait(FT_Gaseous_ART.class)) {
            // Паритет NEXT BlockEntityMachineFluidTank.gaseous(): газообразность = FT_Gaseous
            // ИЛИ FT_Gaseous_ART (водород/кислород несут только ART) — иначе утечка в 100 раз
            // медленнее оригинала. Прецедент в репо: MachineFlareStackBlockEntity.
            return Math.min(current, max / 100);
        } else {
            return Math.min(current, max / 10000);
        }
    }

    protected void updateLeak(int amount) {
        if (!hasExploded || amount <= 0) return;

        fluidTank.fill(Math.max(0, fluidTank.getFill() - amount));
        Fluid type = fluidTank.getTankType();
        FluidType ftype = FluidType.forFluid(type);
        if (ftype.isAntimatter()) {
            if (isBarrelFamily()) {
                // Паритет NEXT BlockEntityBarrel: amat уничтожает бочку (F5 — ветка коррозии
                // для barrel_corroded до amat-ветки в Modernized не доходит: hasExploded=true).
                level.destroyBlock(worldPosition, false);
                level.explode(null, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, 5F, true, ExplosionInteraction.BLOCK);
            } else {
                // Паритет NEXT BlockEntityMachineFluidTank.updateLeak: antimatterBlast() —
                // только визуал, блок-руина ремонтируется дальше.
                spawnAntimatterBlast();
            }
        } else if (ftype.hasTrait(FT_Flammable.class) && onFire) {
            // Entity-query (поджог сущностей в радиусе утечки) раз в 10 тиков; частицы — каждый тик.
            if (probeDue(10)) {
                AABB fireBox = new AABB(worldPosition).inflate(2.5, 5.0, 2.5);
                List<LivingEntity> affected = level.getEntitiesOfClass(LivingEntity.class, fireBox);
                for (LivingEntity e : affected) {
                    MobHooks.setSecondsOnFire(e, 5);
                }
            }
            if (level instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(ParticleTypes.FLAME, worldPosition.getX() + level.random.nextDouble(), worldPosition.getY() + 0.5 + level.random.nextDouble(), worldPosition.getZ() + level.random.nextDouble(), 3, 0.1, 0.1, 0.1, 0.05);
            }
        } else if (ftype.hasTrait(FT_Gaseous.class) || ftype.hasTrait(FT_Gaseous_ART.class)) {
            // Та же газообразность, что в calculateLeakAmount (FT_Gaseous + FT_Gaseous_ART).
            if (level.getGameTime() % 5 == 0 && level instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, worldPosition.getX() + 0.5, worldPosition.getY() + 1, worldPosition.getZ() + 0.5, 5, 0.2, 0.5, 0.2, 0.05);
            }
        }
    }

    /**
     * Паритет NEXT BlockEntityMachineFluidTank.antimatterBlast: ExplosionVNT с
     * setBlockAllocator(null).setBlockProcessor(null) поверх makeAmat — БЕЗ разрушения
     * блоков, только обработка сущностей (rangeMod 2, как в оригинале; самого
     * CustomDamageHandlerAmat в Modernized нет — см. отчёт, микроколебание по типу урона).
     */
    private void spawnAntimatterBlast() {
        if (level == null || level.isClientSide) return;
        new com.hbm_m.explosion.vanillant.ExplosionVNT(level,
                worldPosition.getX() + 0.5, worldPosition.getY() + 1.5, worldPosition.getZ() + 0.5, 5F)
                .setBlockAllocator(null)
                .setBlockProcessor(null)
                .setEntityProcessor(new com.hbm_m.explosion.vanillant.standard.EntityProcessorStandard().withRangeMod(2F))
                .explode();
    }

    /** Hook fuer {@code checkTilt} vor dem eigentlichen Tick (Original: BigAssTank vor super.updateEntity). */
    protected void updateTilt() { }

    public byte getComparatorPower() {
        if (fluidTank.getFill() == 0) return 0;
        double frac = (double) fluidTank.getFill() / (double) fluidTank.getMaxFill() * 15D;
        return (byte) (Mth.clamp((int) frac + 1, 0, 15));
    }

    public void handleModeButton() {
        mode = (short) ((mode + 1) % MODES);
        setChanged();
    }

    // ═══════════════ Redstone over Radio (порт BlockEntityBarrel: values + setmode) ═══════════════

    @Override
    public String[] getFunctionInfo() {
        return ROR;
    }

    @Override
    public String provideRORValue(String name) {
        String p = com.hbm_m.api.redstoneoverradio.IRORInfo.PREFIX_VALUE;
        if ((p + "type").equals(name)) {
            // NEXT: NTMFluids.legacyName(tank.getTankType()) — внутреннее имя жидкости HBM,
            // пустой бак -> "NONE" (NTMFluids.java:405-407).
            Fluid tankFluid = fluidTank.getTankType();
            if (tankFluid == null || tankFluid == Fluids.EMPTY || tankFluid == ModFluids.NONE.getSource()) {
                return "NONE";
            }
            String hbmName = com.hbm_m.api.fluids.HbmFluidRegistry.getFluidName(tankFluid);
            return hbmName != null ? hbmName : BuiltInRegistries.FLUID.getKey(tankFluid).getPath();
        }
        if ((p + "fill").equals(name)) return "" + fluidTank.getFill();
        if ((p + "fillpercent").equals(name)) return "" + (fluidTank.getFill() * 100 / fluidTank.getMaxFill());
        return null;
    }

    @Override
    public String runRORFunction(String name, String[] params) {
        if ((com.hbm_m.api.redstoneoverradio.IRORInfo.PREFIX_FUNCTION + "setmode").equals(name) && params.length > 0) {
            int next = RorModes.select(mode, params);
            if (next != mode) {
                mode = (short) next;
                setChanged();
            }
        }
        return null;
    }

    public short getMode() { return mode; }
    public void setMode(short mode) {
        this.mode = (short) Math.floorMod(mode, MODES);
        setChanged();
    }
    public FluidTank getFluidTank() { return fluidTank; }
    public com.hbm_m.platform.ModItemStackHandler getItemHandler() { return itemHandler; }

    // ═══════════════ Gate слотов 0/2/4 (паритет NEXT BlockEntityBarrel.canPlaceItem) ═══════════════
    // Общий для GUI (mayPlace меню — в NEXT слоты plain и гейтятся container.canPlaceItem)
    // и автоматизации (isItemValid handler'а выше).

    /**
     * NEXT canPlaceItem: слот 0 — только идентификатор; слот 2 — контейнер, содержащий
     * жидкость, которую бак примет (NEXT FluidTankNTM.containerContent, при неустановленном
     * типе бака — всегда отказ); слот 4 — контейнер с местом под жидкость бака
     * (NEXT containerRoom). Остальные слоты закрыты.
     */
    public boolean canPlaceItem(int slot, @NotNull ItemStack stack) {
        // Взрывной бак/руина (взорванный tank, проржавевшая бочка) предметы НЕ принимает:
        // у corroded dropInventoryOnRemove()=false — вложенное до поломки молча удалилось бы
        // (путь потери предметов, которого в NEXT нет — там barrel_corroded без BE).
        // Извлечение не ограничено.
        if (hasExploded) return false;
        return switch (slot) {
            case SLOT_ID_IN -> stack.getItem() instanceof com.hbm_m.interfaces.IItemFluidIdentifier;
            case SLOT_LOAD_IN -> containerHasContent(stack);
            case SLOT_UNLOAD_IN -> containerHasRoom(stack);
            default -> false;
        };
    }

    private boolean containerHasContent(@NotNull ItemStack stack) {
        Fluid type = fluidTank.getTankType();
        if (!FluidTank.isFluidTypeExplicitlySet(type)) return false;
        if (com.hbm_m.api.fluids.FluidItemAccess.isFluidContainer(stack, type)) return true;
        FluidHooks.FluidExtraction sim = FluidHooks.extractFluidFromItem(stack, Integer.MAX_VALUE, true);
        return sim.amount() > 0 && com.hbm_m.api.fluids.VanillaFluidEquivalence.sameSubstance(type, sim.fluid());
    }

    private boolean containerHasRoom(@NotNull ItemStack stack) {
        Fluid type = fluidTank.getTankType();
        if (!FluidTank.isFluidTypeExplicitlySet(type)) return false;
        if (com.hbm_m.inventory.FluidContainerRegistry.getFullContainer(stack, type) != null) return true;
        if (stack.getItem() instanceof com.hbm_m.api.fluids.IFillableItem fillable && fillable.acceptsFluid(type, stack)) return true;
        if (com.hbm_m.armormod.util.ArmorModificationHelper.hasMods(stack)) {
            ItemStack plateMod = com.hbm_m.armormod.util.ArmorModificationHelper.pryMod(stack, com.hbm_m.armormod.util.ArmorModificationHelper.plate_only);
            if (plateMod != null && plateMod.getItem() instanceof com.hbm_m.api.fluids.IFillableItem modFillable && modFillable.acceptsFluid(type, plateMod)) {
                return true;
            }
        }
        // fillItem льёт forVanillaContainerFill(stored) — проверяем место под тот же флюид.
        Fluid forContainer = com.hbm_m.api.fluids.VanillaFluidEquivalence.forVanillaContainerFill(type);
        return FluidHooks.insertFluidIntoItem(stack, forContainer, fluidTank.getMaxFill(), true).amountInserted() > 0;
    }

    // ═══════════════ Автоматизация (паритет NEXT getSlotsForFace/canTakeItemThroughFace) ═══════════════
    // Автоматика видит только слоты {2,3,4,5}: вставка в 2/4 (грузовые), извлечение только из 3/5.
    // Слоты 0/1 (идентификатор) автоматике недоступны. side == null → полный handler:
    // через него идёт дроп инвентаря при разрушении (BaseHbmBlockEntity.dropInventory).

    /** Automation-exposed slot indices, in exposure order (NEXT ACCESSIBLE_SLOTS). */
    private static final int[] AUTOMATION_SLOTS = { SLOT_LOAD_IN, SLOT_LOAD_OUT, SLOT_UNLOAD_IN, SLOT_UNLOAD_OUT };

    private ModItemStackHandler automationHandler;

    private ModItemStackHandler getAutomationItemHandler() {
        if (automationHandler == null) {
            automationHandler = new ModItemStackHandler(AUTOMATION_SLOTS.length) {
                @Override public int getSlots() { return AUTOMATION_SLOTS.length; }
                @Override public ItemStack getStackInSlot(int slot) { return itemHandler.getStackInSlot(realSlot(slot)); }
                @Override public void setStackInSlot(int slot, @NotNull ItemStack stack) { itemHandler.setStackInSlot(realSlot(slot), stack); }
                @Override public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                    int real = realSlot(slot);
                    if (real == SLOT_LOAD_OUT || real == SLOT_UNLOAD_OUT) return stack;
                    return itemHandler.insertItem(real, stack, simulate);
                }
                @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                    int real = realSlot(slot);
                    if (real == SLOT_LOAD_IN || real == SLOT_UNLOAD_IN) return ItemStack.EMPTY;
                    return itemHandler.extractItem(real, amount, simulate);
                }
                @Override public int getSlotLimit(int slot) { return itemHandler.getSlotLimit(realSlot(slot)); }
                @Override public boolean isItemValid(int slot, @NotNull ItemStack stack) { return itemHandler.isItemValid(realSlot(slot), stack); }
                private int realSlot(int exposed) { return AUTOMATION_SLOTS[Math.max(0, Math.min(AUTOMATION_SLOTS.length - 1, exposed))]; }
            };
        }
        return automationHandler;
    }

    @Override
    public @Nullable Object getItemHandler(@Nullable net.minecraft.core.Direction side) {
        // Иначе на NeoForge ItemHandler.BLOCK-провайдер возвращает null: не дропается инвентарь
        // при ломании, не работают воронки/предметные трубы.
        // Sided-запрос (воронки/трубы) получает фильтрованный handler, null (дроп) — полный.
        return side == null ? itemHandler : getAutomationItemHandler();
    }

    
    private ItemStack[] getSlotsArray() {
        ItemStack[] arr = new ItemStack[6];
        for (int i = 0; i < 6; i++) arr[i] = itemHandler.getStackInSlot(i);
        return arr;
    }

    private void applySlotsArray(ItemStack[] arr) {
        for (int i = 0; i < 6; i++) itemHandler.setStackInSlot(i, arr[i]);
    }

    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(3.0D);
    }

    @Override
    protected void readNbtData(@NotNull CompoundTag tag, @Nullable HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        itemHandler.deserialize(tag.getCompound("Inventory"), registries);
        fluidTank.readFromNBT(tag, "tank");
        // Старые миры могли не иметь этого поля — по умолчанию нужен режим, который умеет и fill и drain.
        mode = tag.contains("mode") ? tag.getShort("mode") : 0;
        hasExploded = tag.getBoolean("exploded");
        onFire = tag.getBoolean("onFire");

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
        
        if (level != null) {
            refreshAdjacentFluidDuctConnections();
        }
    }

    @Override
    protected void writeNbtData(@NotNull CompoundTag tag, @Nullable HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.put("Inventory", itemHandler.serialize( registries));
        fluidTank.writeToNBT(tag, "tank");
        tag.putShort("mode", mode);
        tag.putBoolean("exploded", hasExploded);
        tag.putBoolean("onFire", onFire);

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

    //? if forge {
    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            return (side == null ? lazyItemHandler : lazyAutomationItemHandler).cast();
        }
            if (cap == ForgeCapabilities.FLUID_HANDLER) {
                if (!isFluidSideAllowed(side)) {
                    return LazyOptional.empty();
                }
                return lazyFluidHandler.cast();
            }
        return super.getCapability(cap, side);
    }
    //?}

    /**
     * Разрешена ли сторона для жидкостных подключений (порты 'F' мультиблока).
     * Единая проверка для Forge {@code getCapability} и NeoForge {@code getFluidHandler} —
     * на neo раньше фильтр не применялся вовсе.
     */
    public boolean isFluidSideAllowed(@Nullable Direction side) {
        if (side == null) return true;
        if (fluidSidesFromMultiblockStructure) {
            return allowedFluidSides.contains(side);
        }
        return allowedFluidSides.isEmpty() || allowedFluidSides.contains(side);
    }

    /** NeoForge-путь капабилити: до базовой обёртки MK2 — фильтр сторон, как на Forge. */
    @Override
    public @Nullable Object getFluidHandler(@Nullable Direction side) {
        if (!isFluidSideAllowed(side)) return null;
        return super.getFluidHandler(side);
    }


    @Override
    public void setAllowedFluidSidesFromMultiblockStructure(java.util.Set<Direction> sides) {
        this.allowedFluidSides = safeCopyDirectionSet(sides);
        this.fluidSidesFromMultiblockStructure = true;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    public void setAllowedFluidSides(java.util.Set<Direction> sides) {
        this.allowedFluidSides = safeCopyDirectionSet(sides);
        this.fluidSidesFromMultiblockStructure = false;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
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
    public void setRemoved() {
        super.setRemoved();
        //? if forge {
        lazyItemHandler.invalidate();
        lazyAutomationItemHandler.invalidate();
        lazyFluidHandler.invalidate();
        //?}
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable(ModBlocks.FLUID_TANK.get().getDescriptionId().toString());
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new MachineFluidTankMenu(id, inventory, this, this.data);
    }


    // Shift+ПКМ идентификатором по цистерне - 1:1 с оригиналом (MachineFluidTank.onBlockActivated):
    // tank.setTankType(type), ранний выход при том же типе, слив при смене.

    /**
     * Паритет NEXT BlockFluidBarrel.Functional.useItemOn (:122-123): пустой/нерезолвимый
     * идентификатор -> setTankTypeByIdentifier(null) — тип бака СБРАСЫВАЕТСЯ (бак опустошается),
     * а не игнорируется. assignTypeAndZeroFluid(NONE) даёт несетовый тип (isFluidTypeExplicitlySet
     * = false) — эквивалент null у NEXT.
     */
    public void setTankTypeFromIdentifier(ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        Fluid resolved;
        if (stack.getItem() instanceof FluidIdentifierItem) {
            // resolvePrimaryForTank возвращает NONE для незаданного первичного — сброс типа.
            resolved = FluidIdentifierItem.resolvePrimaryForTank(stack);
            if (resolved == null) {
                resolved = ModFluids.NONE.getSource();
            }
        } else if (stack.getItem() instanceof com.hbm_m.interfaces.IItemFluidIdentifier idItem) {
            Fluid t = idItem.getType(level, worldPosition, stack);
            // NEXT: target == Fluids.EMPTY ? null : target — пустой идентификатор сбрасывает тип.
            resolved = (t == null || t == Fluids.EMPTY) ? ModFluids.NONE.getSource() : t;
        } else {
            return;
        }

        // Если тип уже совпадает — ничего не делаем (не сливаем бак), как setTankType в 1.7.10.
        if (com.hbm_m.api.fluids.VanillaFluidEquivalence.sameSubstance(resolved, fluidTank.getTankType())) {
            return;
        }

        fluidTank.assignTypeAndZeroFluid(resolved);
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_IMMEDIATE);
            refreshAdjacentFluidDuctConnections();
        }
    }

    @Nullable
    @Override
    public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    //? if forge {
    private class NetworkFluidHandlerWrapper implements IFluidHandler {
        private final MachineFluidTankBlockEntity entity;
        private IFluidHandler internal;

        public NetworkFluidHandlerWrapper(MachineFluidTankBlockEntity entity) {
            this.entity = entity;
            this.internal = (IFluidHandler) FluidHooks.getRawFluidHandler(entity.fluidTank.getCapability());
        }

        @Override
        public int getTanks() { return internal.getTanks(); }

        @Override
        public net.minecraftforge.fluids.FluidStack getFluidInTank(int tank) { return internal.getFluidInTank(tank); }

        @Override
        public int getTankCapacity(int tank) { return internal.getTankCapacity(tank); }

        @Override
        public boolean isFluidValid(int tank, @NotNull net.minecraftforge.fluids.FluidStack stack) {
            return internal.isFluidValid(tank, stack);
        }

        @Override
        public int fill(net.minecraftforge.fluids.FluidStack resource, FluidAction action) {
            if (entity.hasExploded || entity.mode == 2 || entity.mode == 3) return 0;
            return internal.fill(resource, action);
        }

        @NotNull
        @Override
        public net.minecraftforge.fluids.FluidStack drain(net.minecraftforge.fluids.FluidStack resource, FluidAction action) {
            if (entity.hasExploded || entity.mode == 0 || entity.mode == 3) return net.minecraftforge.fluids.FluidStack.EMPTY;
            return internal.drain(resource, action);
        }

        @NotNull
        @Override
        public net.minecraftforge.fluids.FluidStack drain(int maxDrain, FluidAction action) {
            if (entity.hasExploded || entity.mode == 0 || entity.mode == 3) return net.minecraftforge.fluids.FluidStack.EMPTY;
            return internal.drain(maxDrain, action);
        }
    }
    //?}
}