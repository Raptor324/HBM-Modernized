package com.hbm_m.blockentity.machines;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.hbm_m.interfaces.IEnergyConnector;
import com.hbm_m.interfaces.IEnergyProvider;
import com.hbm_m.interfaces.IEnergyReceiver;
import com.hbm_m.interfaces.IMultiblockPart;
import com.hbm_m.multiblock.PartRole;
import com.hbm_m.api.fluids.FluidNetProvider;
import com.hbm_m.api.fluids.FluidNode;
import com.hbm_m.api.fluids.ForgeFluidHandlerAdapter;
import com.hbm_m.api.fluids.IFluidConnectorMK2;
import com.hbm_m.api.fluids.IFluidProviderMK2;
import com.hbm_m.api.fluids.IFluidReceiverMK2;
import com.hbm_m.api.fluids.IFluidStandardReceiverMK2;
import com.hbm_m.api.fluids.IFluidStandardSenderMK2;
import com.hbm_m.api.fluids.IFluidUserMK2;
import com.hbm_m.api.network.NodeDirPos;
import com.hbm_m.api.network.UniNodespace;
import com.hbm_m.inventory.fluid.tank.FluidTank;
import com.hbm_m.platform.PlatformHooks;
import com.hbm_m.block.UniversalMachinePartBlock;
import com.hbm_m.multiblock.MultiblockStructureHelper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import com.hbm_m.blockentity.BaseHbmBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.block.machines.FluidDuctBlock;
import com.hbm_m.platform.BlockHooks;
import com.hbm_m.platform.LazyCap;
import com.hbm_m.platform.HbmCap;
import com.hbm_m.api.fluids.NeoForgeFluidHandlerMK2;

import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;

//? if forge {
import com.hbm_m.capability.ModCapabilities;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
//?}


@SuppressWarnings("UnstableApiUsage")
public class UniversalMachinePartBlockEntity extends BaseHbmBlockEntity implements IMultiblockPart, IEnergyConnector,
        com.hbm_m.interfaces.IEnergyReceiver, com.hbm_m.interfaces.IEnergyProvider, IFluidConnectorMK2,
        com.hbm_m.api.block.ICrucibleAcceptor, com.hbm_m.interfaces.IRelocatable, com.hbm_m.interfaces.IHeatSource {

    // Виртуальные узлы жидкостной сети на позиции коннектора, по одному на тип жидкости контроллера.
    // Используется для "коннектор-к-коннектору" без труб: переносы делает FluidNet,
    // как если бы между ними стояла обычная труба.
    //
    // Раньше тут был ровно один узел с "первым непустым" типом. Это ломало мультижидкостные мультиблоки
    // (хим. установка с 6 баками): сеть видела только один тип за раз. Теперь по узлу на тип
    // (UniNodespace различает узлы по NodeKey = (BlockPos, INetworkProvider)).
    private final java.util.Map<Fluid, FluidNode> fluidNodes = new java.util.HashMap<>();

    private BlockPos controllerPos;
    private PartRole role = PartRole.DEFAULT;

    /**
     * Локальный оффсет этой части относительно контроллера в сетке структуры
     * (до поворота {@code facing}). Не зависит от того, как структура повёрнута в мире,
     * поэтому сохраняется в NBT как вращение-инвариантный «адрес» части.
     *
     * <p>Когда contraption (Create / Aeronautics / Sable) разбирается и часть оказывается
     * в мире на новых координатах, часть детерминированно вычисляет, где обязан стоять
     * её контроллер:
     * <pre>{@code
     *   controllerPos = partWorldPos - rotate(localOffsetFromController, partFacing)
     * }</pre>
     * где {@code partFacing} — это FACING фантомного блока (он же FACING структуры).
     *
     * <p>Это работает потому, что Create ({@code StructureTransform}) и Sable вращают и позиции,
     * и blockstate одним и тем же Y-осевым поворотом R — FACING наших блоков при этом поворачивает
     * {@code BlockFacingRotationMixin}, сами они {@code Block.rotate} не переопределяют, а Y-осевые
     * повороты коммутативны: {@code R(rotate(v, F)) = rotate(v, R(F))}.
     *
     * <p>Для контрапшенов с наклоном/креном (Aeronautics pitch/roll) формула может
     * дать неверный результат — тогда работает fallback: радиус-поиск в
     * {@link com.hbm_m.multiblock.MultiblockStructureHelper#relinkOrphanedPart}.
     *
     * <p>{@code null} = не задано (старый NBT до этой правки, или часть не из структуры).
     */
    private BlockPos localOffsetFromController;

    /**
     * Одноразовый флаг самолечения для осиротевших частей (Create / Sable disassembly recovery).
     * <p>Устанавливается в true после {@link #readNbtData}, чтобы на первом server-tick часть
     * перепроверила свою ссылку на контроллер. Если {@code controllerPos} невалиден (Create
     * восстановил BE из старого NBT, переписав только собственные x/y/z), часть сама ищет
     * ближайший подходящий контроллер и перепривязывается (см.
     * {@link com.hbm_m.multiblock.MultiblockStructureHelper#relinkOrphanedPart}).
     * Потребляется за один тик; для здоровых частей — сбрасывается сразу, сканирование
     * не повторяется каждый тик (нулевая стоимость в steady state).
     */
    private boolean pendingRelinkCheck = true;

    /**
     * Retry-механизм самолечения: одноразовой проверки недостаточно, потому что
     * сразу после разборки контрапшена (Create/Sable) контроллер может быть ещё
     * не установлен на своё место, когда часть тикает первый раз. Часть повторяет
     * детерминированную проверку каждые {@link #RELINK_RETRY_INTERVAL_TICKS}
     * тиков до {@link #RELINK_MAX_ATTEMPTS} попыток (~2 минуты), после чего
     * сдаётся (контроллера действительно нет — часть осиротела навсегда).
     * Оба поля транзиентные (не сохраняются в NBT).
     */
    private static final int RELINK_RETRY_INTERVAL_TICKS = 20;
    private static final int RELINK_MAX_ATTEMPTS = 60;
    private int relinkAttempts;
    private int relinkCooldownTicks;
    private java.util.Set<Direction> allowedClimbSides = java.util.EnumSet.noneOf(Direction.class);
    /** Мировые стороны энергоподключения; пусто = не задано (для коннектора - все стороны). */
    private java.util.Set<Direction> allowedEnergySides = java.util.EnumSet.noneOf(Direction.class);
    /** Мировые стороны жидкостного подключения; пусто = не задано (для коннектора - все стороны). */
    private java.util.Set<Direction> allowedFluidSides = java.util.EnumSet.noneOf(Direction.class);

    //? if forge {
    /**
     * Pure connectivity marker for EVERY part of the structure (including DEFAULT phantom blocks), NOT
     * delegated to the connector roles. Nodespace#PowerNode immediately rejects nodes without
     * ModCapabilities.hasEnergyComponent() (PowerNode#isValid) - without this marker
     * DEFAULT blocks would never be registered as nodes, and the controller could never form a
     * physical chain to distant connectors (e.g., Chungus's energy connector 10 blocks
     * away). canConnectEnergy() remains independently role-based - cables still only attach
     * visually to actual connector roles.
     */
    private final net.minecraftforge.common.util.LazyOptional<IEnergyConnector> selfEnergyConnector =
            net.minecraftforge.common.util.LazyOptional.of(() -> this);
    //?} elif neoforge {
    /*/^*
     * Reiner Konnektivitäts-Marker für JEDEN Teil der Struktur (auch DEFAULT-Phantomblöcke), NICHT
     * an die Connector-Rollen delegiert. Nodespace#PowerNode lehnt Knoten ohne
     * ModCapabilities.hasEnergyComponent() sofort ab (PowerNode#isValid) - ohne diesen Marker
     * würden DEFAULT-Blöcke nie als Knoten registriert, und der Controller könnte nie eine
     * physische Kette zu weit entfernten Connectoren (z.B. Chungus' Energie-Connector 10 Blöcke
     * entfernt) bilden. canConnectEnergy() bleibt unabhängig rollenbasiert - Kabel docken weiterhin
     * nur visuell an echten Connector-Rollen an.
     ^/
    private final com.hbm_m.platform.LazyCap<IEnergyConnector> selfEnergyConnector =
            com.hbm_m.platform.LazyCap.of(() -> this);
    *///?}

    public UniversalMachinePartBlockEntity(BlockPos pPos, BlockState pBlockState) {
        super(ModBlockEntities.UNIVERSAL_MACHINE_PART_BE.get(), pPos, pBlockState);
    }

    @Override
    public void setRemoved() {
        if (level instanceof ServerLevel sl) {
            destroyAllFluidNodes(sl);
        } else if (level != null && level.isClientSide()) {
            BlockPos ctrlPos = this.controllerPos;
            if (ctrlPos == null && this.localOffsetFromController != null) {
                Direction facing = getBlockState().hasProperty(UniversalMachinePartBlock.FACING)
                        ? getBlockState().getValue(UniversalMachinePartBlock.FACING)
                        : Direction.NORTH;
                ctrlPos = worldPosition.subtract(MultiblockStructureHelper.rotate(this.localOffsetFromController, facing));
                com.hbm_m.multiblock.TeardownTrace.log("part setRemoved: controllerPos fell back from localOffset -> {}",
                        ctrlPos.toShortString());
            }
            if (ctrlPos != null) {
                com.hbm_m.multiblock.TeardownTrace.trace("part setRemoved: CLIENT channel B2 fire, part={} -> controller={}",
                        worldPosition.toShortString(), ctrlPos.toShortString());
                com.hbm_m.platform.CommonRenderHooks.onMultiblockPartRemoved(level, worldPosition, ctrlPos);
            } else {
                com.hbm_m.multiblock.TeardownTrace.trace(
                        "part setRemoved: CLIENT ctrlPos UNRESOLVED (field null AND localOffset null) - channel B2 dead for part {}",
                        worldPosition.toShortString());
            }
        }
        // Энергия: снимаем все подписки части, чтобы пересобралась сеть.
        com.hbm_m.api.energy.EnergySubscriptions.unsubscribeAll(this);
        super.setRemoved();
    }

    private boolean allowsDownConnections() {
        if (level == null || controllerPos == null) return false;
        // canConnect зовётся сетями по сохранённым позициям: без загрузки чанка контроллера.
        BlockEntity ctrl = com.hbm_m.platform.LevelHooks.getLoadedBlockEntity(level, controllerPos);
        return ctrl instanceof CompactLauncherBlockEntity
                || ctrl instanceof com.hbm_m.blockentity.machines.albion.CooledMachineBlockEntity;
    }

    @Override
    public boolean canConnect(Fluid fluid, Direction fromDir) {
        if (fromDir == null || (fromDir == Direction.DOWN && !allowsDownConnections())) return false;
        if (!isFluidConnector(this.role)) return false;
        // Если grid-side ограничен у коннектора, проверяем разрешённые стороны.
        if (allowedFluidSides != null && !allowedFluidSides.isEmpty() && !allowedFluidSides.contains(fromDir)) {
            return false;
        }
        // 1:1 TileEntityProxyCombo#canConnect -> TileEntityFireboxBase#canConnect:
        // fireboxes and heating ovens only accept smoke ducts on horizontal sides.
        if (level != null && controllerPos != null) {
            BlockEntity ctrl = com.hbm_m.platform.LevelHooks.getLoadedBlockEntity(level, controllerPos);
            if (ctrl instanceof MachineFireboxBaseBlockEntity firebox) {
                return firebox.canConnect(fluid, fromDir);
            }
        }
        return true;
    }

    @Override
    public synchronized void setControllerPos(BlockPos pos) {
        this.controllerPos = pos;
        if (level != null && !level.isClientSide && pos != null && level.hasChunkAt(pos)) {
            Block owner = level.getBlockState(pos).getBlock();
            if ((owner instanceof com.hbm_m.block.decorations.DoorBlock
                    || owner instanceof com.hbm_m.block.machines.TransitionSealBlock)
                    && !getBlockState().is(UniversalMachinePartBlock.doorPart(owner).getBlock())) {
                pendingRelinkCheck = true;
            }
            syncDoorResistance(owner);
        }
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
        //? if neoforge {
        /*invalidateCapabilities(); // NeoForge-Capability-Cache: Seiten/Rolle geaendert
        *///?}
    }

    @Override
    public void setPartRole(PartRole role) {
        if (this.role != role) {
            boolean wasEnergy = this.role.canReceiveEnergy() || this.role.canSendEnergy();
            boolean isEnergy = role.canReceiveEnergy() || role.canSendEnergy();
            boolean wasFluid = isFluidConnector(this.role);
            boolean isFluid  = isFluidConnector(role);
            if (wasFluid && !isFluid) delegateHandler.invalidate();
            this.role = role;
            this.setChanged();
            if (level != null && !level.isClientSide()) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
                // Уведомляем соседей при смене роли, влияющей на соединения (провода, трубы, etc.)
                if (wasEnergy || isEnergy || wasFluid || isFluid) {
                    level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
                }
            }
        }
        //? if neoforge {
        /*invalidateCapabilities(); // NeoForge-Capability-Cache: Seiten/Rolle geaendert
        *///?}
    }

    private static boolean isFluidConnector(PartRole r) {
        return r.canConnectFluid();
    }

    private void syncDoorResistance(Block controller) {
        BlockState state = getBlockState();
        BlockState updated = UniversalMachinePartBlock.withDoorResistance(state, controller);
        if (updated != state && level.getBlockState(worldPosition) == state) {
            level.setBlock(worldPosition, updated, Block.UPDATE_CLIENTS);
        }
    }

    public static void tick(Level level, BlockPos pos, BlockState state, UniversalMachinePartBlockEntity be) {
        if (level.isClientSide) {
            return;
        }

        // Самолечение осиротевших частей (Create/Sable disassembly): один раз после загрузки
        // проверяем, валиден ли сохранённый ControllerPos. Если нет — перепривязываемся.
        // Ограничено pendingRelinkCheck (not-per-tick) → нулевая стоимость в steady state.
        //
        // ПЕРВИЧНЫЙ путь (детерминированный): если у части сохранён localOffsetFromController,
        // вычисляем контроллера по формуле controllerPos = partPos - rotate(offset, facing)
        // без радиус-поиска. Это работает для любого размера мультиблока и не путается
        // между двумя соседними одинаковыми машинами.
        //
        // FALLBACK: если localOffsetFromController == null (старый NBT) или вычисленная
        // позиция не содержит контроллер (контрапшен с наклоном/креном, или структура
        // повёрнута нестандартно) — откатываемся к радиус-поиску relinkOrphanedPart.
        if (be.pendingRelinkCheck) {
            // Retry: сразу после разборки контрапшена контроллер может быть ещё
            // не на месте — повторяем детерминированную проверку, пока не найдём.
            if (be.relinkCooldownTicks > 0) {
                be.relinkCooldownTicks--;
            } else {
                boolean stale = (be.controllerPos == null);
                if (!stale) {
                    BlockState ctrlState = level.getBlockState(be.controllerPos);
                    stale = !(ctrlState.getBlock() instanceof com.hbm_m.interfaces.IMultiblockController);
                    if (!stale) {
                        Block owner = ctrlState.getBlock();
                        if (owner instanceof com.hbm_m.block.decorations.DoorBlock
                                || owner instanceof com.hbm_m.block.machines.TransitionSealBlock) {
                            BlockState target = UniversalMachinePartBlock.doorPart(owner);
                            if (!state.is(target.getBlock())) {
                                // Upgrade legacy parts without losing ownership, orientation or open state.
                                CompoundTag saved = new CompoundTag();
                                be.writeNbtData(saved, level.registryAccess());
                                target = target.setValue(UniversalMachinePartBlock.FACING, state.getValue(UniversalMachinePartBlock.FACING))
                                        .setValue(UniversalMachinePartBlock.PASSABLE, state.getValue(UniversalMachinePartBlock.PASSABLE));
                                if (level.setBlock(pos, target, Block.UPDATE_CLIENTS)
                                        && level.getBlockEntity(pos) instanceof UniversalMachinePartBlockEntity replacement) {
                                    replacement.readNbtData(saved, level.registryAccess());
                                    replacement.setChanged();
                                    level.sendBlockUpdated(pos, target, target, Block.UPDATE_CLIENTS);
                                }
                                return;
                            }
                        }
                        be.syncDoorResistance(owner);
                    }
                }
                if (!stale) {
                    // Здоровая часть — самолечение завершено.
                    be.pendingRelinkCheck = false;
                    be.relinkAttempts = 0;
                } else if (be.relinkAttempts < RELINK_MAX_ATTEMPTS) {
                    be.relinkAttempts++;
                    be.relinkCooldownTicks = RELINK_RETRY_INTERVAL_TICKS;
                    // 1) Детерминированный путь: пробуем вычислить контроллера из localOffset.
                    com.hbm_m.multiblock.MultiblockStructureHelper
                            .relinkOrphanedPartDeterministic(level, pos, be);
                    // 2) relinkOrphanedPartDeterministic сам вызывает fallback relinkOrphanedPart
                    //    при необходимости — отдельный вызов здесь НЕ нужен (двойной поиск).
                } else {
                    // Попытки исчерпаны: контроллера действительно нет рядом.
                    be.pendingRelinkCheck = false;
                    be.relinkAttempts = 0;

                    // A phantom part with no machine is litter: it renders as nothing, drops
                    // nothing and breaks in one hit. Sable/Create moves used to take the
                    // controller and leave whole footprints of these behind, so clean them up
                    // instead of leaving them in the world for good. The move window is checked
                    // because during it the controller is legitimately absent for a few ticks.
                    if (!com.hbm_m.multiblock.ContraptionAssemblyGuard.isMoving()) {
                        com.hbm_m.main.MainRegistry.LOGGER.debug(
                                "[HBM] Осиротевшая часть мультиблока удалена: {}", pos.toShortString());
                        com.hbm_m.multiblock.MultiblockStructureHelper.runOrphanCleanup(
                                () -> level.removeBlock(pos, false));
                        return;
                    }
                }
            }
        }

        // Энергия: часть — ПАССИВНАЯ цель Direct Provision (реализует IEnergyReceiver/Provider
        // с делегированием в контроллер, паритет TileEntityProxyPower 1.7.10). Самоподписка
        // здесь не нужна и вредна: провода у коннекторов уже подписывает контроллер через
        // getExtraEnergyPorts — вторая подписка от части задваивала бы спрос приёмника.

        if (!isFluidConnector(be.role) || be.controllerPos == null) {
            return;
        }

        // Коннекторы вплотную НЕ делают прямую перекачку.
        // Создаём виртуальный узел на позиции коннектора и подписываем контроллер в сеть.
        if (level instanceof ServerLevel serverLevel) {
            be.tickFluidConnector(serverLevel);
        }

    }

    /**
     * Тик жидкостного коннектора: 1.7.10-философия для 1.20.1.
     *
     * Делает две вещи:
     *  1) Создаёт по виртуальному {@link FluidNode} на каждый уникальный тип жидкости контроллера —
     *     это решает проблему мультижидкостных контроллеров (хим. установка 6 баков), где раньше
     *     виден был только "первый непустой" тип.
     *  2) Подписывает контроллер в сети — нативно, если контроллер реализует MK2-интерфейсы,
     *     иначе через {@link ForgeFluidHandlerAdapter} (совместимость со сторонними машинами).
     *
     * Аналог 1.7.10: контроллер сам обходит {@code getConPos()} и делает {@code trySubscribe}/
     * {@code tryProvide}. У нас контроллер скрыт за мультиблоком; роль "посредника" играет коннектор.
     */
    private void tickFluidConnector(ServerLevel serverLevel) {
        // Прямой пуш отправляющих баков контроллера в соседние трубы — КАЖДЫЙ тик:
        // вторая ветка tryProvide — прямой перенос в соседний приёмник, гейт делил бы
        // пропускную способность мультиблока. Регистрация (шаги 1-5 ниже) остаётся на 4 Гц.
        provideSendingTanksPerTick(serverLevel);

        // Троттлинг дорогой секции до 4 Гц (%5): сбор типов контроллера, диф узлов,
        // построение соединений. FluidNet отбрасывает подписки по таймауту 3 с
        // (FluidNet.TIMEOUT), а шаги 4-5 (addReceiver/addProvider/trySubscribe)
        // остаются ВНУТРИ этого же гейта — их timestamp'и обновляются 4 раза в секунду,
        // что на порядок выше требуемых 0.33 Гц: части не выпадают из жидкостных сетей.
        if (serverLevel.getGameTime() % 5 != 0) return;

        BlockEntity controllerBe = cachedController(serverLevel);
        if (controllerBe == null || controllerBe.isRemoved()) {
            destroyAllFluidNodes(serverLevel);
            return;
        }
        // Original IProxyDelegateProvider: some cells forward only a subset of the tanks
        Object controller = controllerBe;
        if (controllerBe instanceof com.hbm_m.interfaces.IFluidPartDelegateProvider dp) {
            Object delegate = dp.getFluidDelegateForPart(worldPosition);
            if (delegate != null) controller = delegate;
        }

        // Позиционная дифференциация портов (аналог Delegate* из 1.7.10, напр. DelegateChemicalFactoy):
        // контроллер может выдать для конкретного коннектора урезанный трансивер
        // (у Chemical Factory торцы — только контур охлаждения вода/спент-стим).
        IFluidUserMK2 mk2 = null;
        if (controller instanceof com.hbm_m.api.fluids.IPositionalFluidTransceiver p) {
            mk2 = p.getFluidTransceiverFor(worldPosition);
        } else if (controller instanceof IFluidUserMK2 m) {
            mk2 = m;
        }

        // 1) Собираем уникальные типы жидкостей, которые контроллер хочет видеть в сетях.
        //    Для MK2-контроллеров — все его баки; для обычных — обходим Forge IFluidHandler.
        java.util.Set<Fluid> activeTypes = collectControllerFluidTypes(controller, mk2);

        if (activeTypes.isEmpty()) {
            destroyAllFluidNodes(serverLevel);
            lastActiveFluidTypes = java.util.Set.of();
            return;
        }

        // Гард: набор типов не изменился с прошлого прогона — диф/пересборку узлов
        // пропускаем; подписки (шаги 4-5) ниже всё равно выполняются для refreshing timestamp'ов.
        if (!activeTypes.equals(lastActiveFluidTypes)) {
            lastActiveFluidTypes = new java.util.LinkedHashSet<>(activeTypes);

            // 2) Удалить узлы для типов, которые больше неактуальны.
            java.util.Iterator<java.util.Map.Entry<Fluid, FluidNode>> it = fluidNodes.entrySet().iterator();
            while (it.hasNext()) {
                java.util.Map.Entry<Fluid, FluidNode> entry = it.next();
                Fluid f = entry.getKey();
                FluidNode n = entry.getValue();
                if (!activeTypes.contains(f) || n == null || n.isExpired()) {
                    if (n != null && !n.isExpired()) UniNodespace.destroyNode(serverLevel, n);
                    it.remove();
                }
            }

            // 3) Создать недостающие узлы.
            NodeDirPos[] connections = buildFluidNodeConnections();
            for (Fluid type : activeTypes) {
                if (fluidNodes.containsKey(type)) continue;
                FluidNode node = new FluidNode(FluidNetProvider.forFluid(type), worldPosition)
                        .setConnections(connections);
                UniNodespace.createNode(serverLevel, node);
                fluidNodes.put(type, node);
            }
        }

        // 4) Подписать контроллер (или его позиционный делегат) в каждой сети (per fluid type).
        boolean ctrlMk2 = mk2 != null;
        boolean ctrlReceiver = mk2 instanceof IFluidStandardReceiverMK2;

        for (Fluid type : activeTypes) {
            var nodeRef = UniNodespace.getNode(serverLevel, worldPosition, FluidNetProvider.forFluid(type));
            if (!(nodeRef instanceof FluidNode fn) || fn.net == null) continue;

            if (ctrlMk2) {
                // Нативный MK2: регистрируем трансивер прямо в сети.
                // FluidNet.update() сам разруливает (type, pressure) через get*Tanks().
                if (mk2 instanceof IFluidProviderMK2 prov) fn.net.addProvider(prov);
                if (mk2 instanceof IFluidReceiverMK2 rec)  fn.net.addReceiver(rec);
            } else {
                // Совместимость: оборачиваем в Forge-адаптер (pressure=0).
                ForgeFluidHandlerAdapter adapter = new ForgeFluidHandlerAdapter(serverLevel, worldPosition, null, type);
                fn.net.addProvider(adapter);
                fn.net.addReceiver(adapter);
            }
        }

        // 5) Если контроллер MK2 — попросим его trySubscribe ещё и в трубы соседей,
        //    чтобы сети, в которых нет наших виртуальных узлов (например, чужая труба соседнего
        //    мультиблока), увидели контроллер. Это аналог 1.7.10 getConPos()-обхода.
        //    tryProvide здесь НЕТ — он выполняется каждый тик выше
        //    (provideSendingTanksPerTick): гейт делит пропускную способность прямой выдачи.
        if (ctrlMk2 && mk2 != null) {
            for (Direction dir : Direction.values()) {
                if (dir == Direction.DOWN && !allowsDownConnections()) continue;
                if (allowedFluidSides != null && !allowedFluidSides.isEmpty() && !allowedFluidSides.contains(dir)) {
                    continue;
                }
                BlockPos pipePos = worldPosition.relative(dir);
                BlockEntity pipeBe = serverLevel.getBlockEntity(pipePos);
                // Подписываемся только в IFluidConnectorMK2 (трубы/коннекторы).
                // Прочие соседи (обычные машины) — не цель: для них всё ещё работает legacy-путь
                // через FluidDuctBlockEntity → ForgeFluidHandlerAdapter, если они вообще через трубу.
                if (!(pipeBe instanceof IFluidConnectorMK2)) continue;

                if (ctrlReceiver) {
                    IFluidStandardReceiverMK2 rec = (IFluidStandardReceiverMK2) mk2;
                    for (FluidTank t : rec.getReceivingTanks()) {
                        Fluid type = t.getTankType();
                        if (type == null || type == Fluids.EMPTY) continue;
                        if (type == com.hbm_m.inventory.fluid.ModFluids.NONE.getSource()) continue;
                        rec.trySubscribe(type, pipeBe, serverLevel, pipePos, dir);
                    }
                }
            }
        }
    }

    /**
     * Прямой пуш отправляющих баков контроллера в соседние трубы — каждый тик.
     * Вторая ветка {@code tryProvide} — прямой перенос в соседний IFluidReceiverMK2 без сети:
     * если держать её внутри 4 Гц-гейта коннектора, пропускная способность выдачи мультиблока
     * делится на 5. Регистрация в сетях (trySubscribe/addReceiver) остаётся в гейте.
     * Fill-проверка не даёт зондировать соседей, пока все отправляющие баки пусты.
     */
    private void provideSendingTanksPerTick(ServerLevel serverLevel) {
        BlockEntity controllerBe = cachedController(serverLevel);
        if (controllerBe == null || controllerBe.isRemoved()) return;

        Object controller = controllerBe;
        if (controllerBe instanceof com.hbm_m.interfaces.IFluidPartDelegateProvider dp) {
            Object delegate = dp.getFluidDelegateForPart(worldPosition);
            if (delegate != null) controller = delegate;
        }

        IFluidUserMK2 mk2 = null;
        if (controller instanceof com.hbm_m.api.fluids.IPositionalFluidTransceiver p) {
            mk2 = p.getFluidTransceiverFor(worldPosition);
        } else if (controller instanceof IFluidUserMK2 m) {
            mk2 = m;
        }
        if (!(mk2 instanceof IFluidStandardSenderMK2 snd)) return;

        boolean hasFill = false;
        for (FluidTank t : snd.getSendingTanks()) {
            if (t.getFill() > 0) { hasFill = true; break; }
        }
        if (!hasFill) return;

        for (Direction dir : Direction.values()) {
            if (dir == Direction.DOWN && !allowsDownConnections()) continue;
            if (allowedFluidSides != null && !allowedFluidSides.isEmpty() && !allowedFluidSides.contains(dir)) {
                continue;
            }
            BlockPos pipePos = worldPosition.relative(dir);
            BlockEntity pipeBe = serverLevel.getBlockEntity(pipePos);
            if (!(pipeBe instanceof IFluidConnectorMK2)) continue;
            for (FluidTank t : snd.getSendingTanks()) {
                if (t.getFill() <= 0) continue;
                snd.tryProvide(t.getTankType(), t.getPressure(), pipeBe, serverLevel, pipePos, dir);
            }
        }
    }

    /**
     * Возвращает множество уникальных типов жидкостей, которые контроллер представлен в сети
     * на данном коннекторе.
     */
    private java.util.Set<Fluid> collectControllerFluidTypes(Object controllerObj, IFluidUserMK2 mk2) {
        java.util.Set<Fluid> result = new java.util.LinkedHashSet<>();
        if (mk2 != null) {
            if (mk2 instanceof IFluidStandardReceiverMK2 rec) {
                for (FluidTank tank : rec.getReceivingTanks()) {
                    Fluid type = tank.getTankType();
                    if (type != null && type != Fluids.EMPTY
                            && type != com.hbm_m.inventory.fluid.ModFluids.NONE.getSource()) {
                        result.add(type);
                    }
                }
            }
            if (mk2 instanceof IFluidStandardSenderMK2 snd) {
                for (FluidTank tank : snd.getSendingTanks()) {
                    if (tank.getFill() <= 0) continue;
                    Fluid type = tank.getTankType();
                    if (type != null && type != Fluids.EMPTY
                            && type != com.hbm_m.inventory.fluid.ModFluids.NONE.getSource()) {
                        result.add(type);
                    }
                }
            }
            return result;
        }
        if (controllerObj instanceof IFluidUserMK2 userMk2) {
            for (FluidTank tank : userMk2.getAllTanks()) {
                Fluid type = tank.getTankType();
                if (type != null && type != Fluids.EMPTY
                        && type != com.hbm_m.inventory.fluid.ModFluids.NONE.getSource()) {
                    result.add(type);
                }
            }
            return result;
        }
        if (!(controllerObj instanceof BlockEntity controller)) return result;
        if (controller instanceof MachineFluidTankBlockEntity tank) {
            Fluid type = tank.getFluidTank().getTankType();
            if (type != null && type != Fluids.EMPTY
                    && type != com.hbm_m.inventory.fluid.ModFluids.NONE.getSource()) {
                result.add(type);
            }
            return result;
        }
        //? if forge {
        IFluidHandler handler = controller.getCapability(ForgeCapabilities.FLUID_HANDLER, null).resolve().orElse(null);
        if (handler != null) {
            for (int i = 0; i < handler.getTanks(); i++) {
                FluidStack fs = handler.getFluidInTank(i);
                if (fs != null && !fs.isEmpty()) result.add(fs.getFluid());
            }
        }
        //?} elif neoforge {
        /*net.minecraftforge.fluids.capability.IFluidHandler handler = (controller instanceof BaseHbmBlockEntity hbm)
                ? (net.minecraftforge.fluids.capability.IFluidHandler) hbm.getFluidHandler(null)
                : null;
        if (handler != null) {
            for (int i = 0; i < handler.getTanks(); i++) {
                net.minecraftforge.fluids.FluidStack fs = handler.getFluidInTank(i);
                if (fs != null && !fs.isEmpty()) result.add(fs.getFluid());
            }
        }
        *///?}
        return result;
    }

    // Кэш контроллера и набора типов: повторный getBlockEntity только при null/isRemoved/
    // смене controllerPos; набор типов — для гарда "не изменился — не пересобираем узлы".
    private @Nullable BlockEntity cachedControllerBE = null;
    private @Nullable BlockPos cachedControllerAt = null;
    private java.util.Set<Fluid> lastActiveFluidTypes = java.util.Set.of();

    private @Nullable BlockEntity cachedController(ServerLevel serverLevel) {
        if (controllerPos == null) return null;
        if (cachedControllerBE != null && cachedControllerAt != null
                && cachedControllerAt.equals(controllerPos) && !cachedControllerBE.isRemoved()) {
            return cachedControllerBE;
        }
        cachedControllerBE = serverLevel.getBlockEntity(controllerPos);
        cachedControllerAt = controllerPos;
        return cachedControllerBE;
    }

    private NodeDirPos[] buildFluidNodeConnections() {
        if (allowedFluidSides == null || allowedFluidSides.isEmpty()) {
            if (allowsDownConnections()) {
                return new NodeDirPos[] {
                        new NodeDirPos(worldPosition.relative(Direction.EAST),  Direction.EAST),
                        new NodeDirPos(worldPosition.relative(Direction.WEST),  Direction.WEST),
                        new NodeDirPos(worldPosition.relative(Direction.UP),    Direction.UP),
                        new NodeDirPos(worldPosition.relative(Direction.DOWN),  Direction.DOWN),
                        new NodeDirPos(worldPosition.relative(Direction.SOUTH), Direction.SOUTH),
                        new NodeDirPos(worldPosition.relative(Direction.NORTH), Direction.NORTH),
                };
            }
            return new NodeDirPos[] {
                    new NodeDirPos(worldPosition.relative(Direction.EAST),  Direction.EAST),
                    new NodeDirPos(worldPosition.relative(Direction.WEST),  Direction.WEST),
                    new NodeDirPos(worldPosition.relative(Direction.UP),    Direction.UP),
                    new NodeDirPos(worldPosition.relative(Direction.SOUTH), Direction.SOUTH),
                    new NodeDirPos(worldPosition.relative(Direction.NORTH), Direction.NORTH),
            };
        }
        java.util.ArrayList<NodeDirPos> cons = new java.util.ArrayList<>();
        for (Direction d : Direction.values()) {
            if ((d != Direction.DOWN || allowsDownConnections()) && allowedFluidSides.contains(d)) {
                cons.add(new NodeDirPos(worldPosition.relative(d), d));
            }
        }
        return cons.toArray(new NodeDirPos[0]);
    }

    private void destroyAllFluidNodes(ServerLevel serverLevel) {
        for (FluidNode n : fluidNodes.values()) {
            if (n != null && !n.isExpired()) UniNodespace.destroyNode(serverLevel, n);
        }
        fluidNodes.clear();
    }

    // ── Heat forwarding (Original TileEntityProxyCombo.heatSource) ──────────────────────────────────
    // Only if the core is IHeatSource and providesHeatThroughPart(offset) returns true (HBM cores: never) -> else 0.
    // Consumers treat "source with 0" as "no source" (cooling down), so behavior-neutral without addon.
    @Nullable
    private com.hbm_m.interfaces.IHeatSource heatCore() {
        if (level == null || controllerPos == null) return null;
        BlockEntity ctrl = level.getBlockEntity(controllerPos);
        if (ctrl instanceof com.hbm_m.interfaces.IHeatSource src && ctrl != this
                && src.providesHeatThroughPart(localOffsetFromController)) return src;
        return null;
    }

    @Override
    public int getHeatStored() {
        com.hbm_m.interfaces.IHeatSource src = heatCore();
        return src != null ? src.getHeatStored() : 0;
    }

    @Override
    public int getMaxHeatStored() {
        com.hbm_m.interfaces.IHeatSource src = heatCore();
        return src != null ? src.getMaxHeatStored() : 0;
    }

    @Override
    public void useUpHeat(int amount) {
        com.hbm_m.interfaces.IHeatSource src = heatCore();
        if (src != null) src.useUpHeat(amount);
    }

    @Override
    public BlockPos getControllerPos() {
        return this.controllerPos;
    }

    // ───────────────────────── ICrucibleAcceptor (прокси налива) ─────────────────────────
    // Порт TileEntityProxyCombo.moltenMetal: фантомная часть мультиблока пробрасывает
    // налив расплава в контроллер, если тот принимает ({@code ICrucibleAcceptor}).

    private @Nullable com.hbm_m.api.block.ICrucibleAcceptor castingController() {
        BlockPos ctrl = getControllerPos();
        if (ctrl == null || level == null) return null;
        BlockEntity be = level.getBlockEntity(ctrl);
        return be instanceof com.hbm_m.api.block.ICrucibleAcceptor acc ? acc : null;
    }

    @Override
    public boolean canAcceptPartialPour(net.minecraft.world.level.Level level, BlockPos pos, double dX, double dY, double dZ, net.minecraft.core.Direction side, com.hbm_m.inventory.material.Mats.MaterialStack stack) {
        com.hbm_m.api.block.ICrucibleAcceptor acc = castingController();
        return acc != null && acc.canAcceptPartialPour(level, pos, dX, dY, dZ, side, stack);
    }

    @Override
    public @Nullable com.hbm_m.inventory.material.Mats.MaterialStack pour(net.minecraft.world.level.Level level, BlockPos pos, double dX, double dY, double dZ, net.minecraft.core.Direction side, com.hbm_m.inventory.material.Mats.MaterialStack stack) {
        com.hbm_m.api.block.ICrucibleAcceptor acc = castingController();
        return acc == null ? stack : acc.pour(level, pos, dX, dY, dZ, side, stack);
    }

    @Override
    public boolean canAcceptPartialFlow(net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.core.Direction side, com.hbm_m.inventory.material.Mats.MaterialStack stack) {
        com.hbm_m.api.block.ICrucibleAcceptor acc = castingController();
        return acc != null && acc.canAcceptPartialFlow(level, pos, side, stack);
    }

    @Override
    public @Nullable com.hbm_m.inventory.material.Mats.MaterialStack flow(net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.core.Direction side, com.hbm_m.inventory.material.Mats.MaterialStack stack) {
        com.hbm_m.api.block.ICrucibleAcceptor acc = castingController();
        return acc == null ? stack : acc.flow(level, pos, side, stack);
    }

    @Override
    public BlockPos getLocalOffsetFromController() {
        return this.localOffsetFromController;
    }

    @Override
    public void setLocalOffsetFromController(BlockPos offset) {
        this.localOffsetFromController = offset == null ? null : offset.immutable();
        this.setChanged();
    }

    @Override
    public PartRole getPartRole() {
        return this.role;
    }

    @Override
    public void setAllowedClimbSides(java.util.Set<Direction> sides) {
        // EnumSet.copyOf(Collection) бросает IllegalArgumentException на пустой коллекции
        // (не может вывести enum-класс). Используем defensive-копию с явным EnumSet.noneOf.
        this.allowedClimbSides = copyDirectionSet(sides);
        this.setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public java.util.Set<Direction> getAllowedClimbSides() {
        return this.allowedClimbSides;
    }

    @Override
    public void setAllowedEnergySides(java.util.Set<Direction> sides) {
        this.allowedEnergySides = copyDirectionSet(sides);
        if (!allowsDownConnections()) {
            this.allowedEnergySides.remove(Direction.DOWN);
        }
        this.setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        }
        //? if neoforge {
        /*invalidateCapabilities(); // NeoForge-Capability-Cache: Seiten/Rolle geaendert
        *///?}
    }

    @Override
    public java.util.Set<Direction> getAllowedEnergySides() {
        return this.allowedEnergySides;
    }

    @Override
    public void setAllowedFluidSides(java.util.Set<Direction> sides) {
        this.allowedFluidSides = copyDirectionSet(sides);
        if (!allowsDownConnections()) {
            this.allowedFluidSides.remove(Direction.DOWN);
        }
        this.setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        }
        //? if neoforge {
        /*invalidateCapabilities(); // NeoForge-Capability-Cache: Seiten/Rolle geaendert
        *///?}
    }

    /**
     * Безопасная defensive-копия {@link java.util.Set<Direction>} в {@link EnumSet}.
     * <p>{@code EnumSet.copyOf(Collection)} бросает {@link IllegalArgumentException} на пустой
     * коллекции (не может вывести enum-класс). Этот helper всегда возвращает валидный
     * {@code EnumSet} — пустой ли, нет — и принимает {@code null} как пустое множество.
     * Используется всеми {@code setAllowed*Sides}-сеттерами в мультиблок-частях и контроллерах.
     */
    private static java.util.EnumSet<Direction> copyDirectionSet(java.util.Set<Direction> sides) {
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

    // ═════════════ Энергия: делегирование в контроллер (Direct Provision) ═════════════
    // Паритет 1.7.10 TileEntityProxyPower: энергоприёмник/поставщик соседней машины,
    // приложенный к клетке-коннектору мультиблока, видит часть как полноценный
    // IEnergyReceiver/IEnergyProvider — вся логика (режимы, приоритет, скорость)
    // живёт в контроллере. Роль-гейт: только коннекторные роли участвуют.

    private @Nullable IEnergyReceiver controllerReceiver() {
        if (level == null || controllerPos == null || !this.role.canReceiveEnergy()) return null;
        BlockEntity be = level.getBlockEntity(controllerPos);
        if (be instanceof NetworkSeparatorBlockEntity sep) {
            return sep.isInputPart(worldPosition) ? sep : null;
        }
        return be instanceof IEnergyReceiver r ? r : null;
    }

    private @Nullable IEnergyProvider controllerProvider() {
        if (level == null || controllerPos == null || !this.role.canSendEnergy()) return null;
        BlockEntity be = level.getBlockEntity(controllerPos);
        if (be instanceof NetworkSeparatorBlockEntity sep) {
            return sep.isOutputPart(worldPosition) ? sep : null;
        }
        return be instanceof IEnergyProvider p ? p : null;
    }

    @Override
    public long getEnergyStored() {
        IEnergyReceiver r = controllerReceiver();
        if (r != null) return r.getEnergyStored();
        IEnergyProvider p = controllerProvider();
        return p == null ? 0L : p.getEnergyStored();
    }

    @Override
    public long getMaxEnergyStored() {
        IEnergyReceiver r = controllerReceiver();
        if (r != null) return r.getMaxEnergyStored();
        IEnergyProvider p = controllerProvider();
        return p == null ? 0L : p.getMaxEnergyStored();
    }

    @Override
    public void setEnergyStored(long energy) {
        IEnergyReceiver r = controllerReceiver();
        if (r != null) { r.setEnergyStored(energy); return; }
        IEnergyProvider p = controllerProvider();
        if (p != null) p.setEnergyStored(energy);
    }

    @Override
    public long getReceiveSpeed() {
        IEnergyReceiver r = controllerReceiver();
        return r == null ? 0L : r.getReceiveSpeed();
    }

    @Override
    public long receiveEnergy(long maxReceive, boolean simulate) {
        IEnergyReceiver r = controllerReceiver();
        return r == null ? 0L : r.receiveEnergy(maxReceive, simulate);
    }

    @Override
    public boolean canReceive() {
        IEnergyReceiver r = controllerReceiver();
        return r != null && r.canReceive();
    }

    @Override
    public IEnergyReceiver.Priority getPriority() {
        IEnergyReceiver r = controllerReceiver();
        return r == null ? IEnergyReceiver.Priority.NORMAL : r.getPriority();
    }

    /** Через receiveEnergy (а не setEnergyStored): сохраняются режимы и лимиты контроллера. */
    @Override
    public long transferPower(long power) {
        if (power <= 0) return power;
        long accepted = receiveEnergy(power, false);
        return power - accepted;
    }

    @Override
    public long getProvideSpeed() {
        IEnergyProvider p = controllerProvider();
        return p == null ? 0L : p.getProvideSpeed();
    }

    @Override
    public long extractEnergy(long maxExtract, boolean simulate) {
        IEnergyProvider p = controllerProvider();
        return p == null ? 0L : p.extractEnergy(maxExtract, simulate);
    }

    @Override
    public boolean canExtract() {
        IEnergyProvider p = controllerProvider();
        return p != null && p.canExtract();
    }

    /**
     * Как Forge {@code getCapability(HBM_ENERGY_*)}: часть с ролью коннектора участвует в визуале проводов и
     * {@link com.hbm_m.capability.ModCapabilities#hasEnergyComponent} на Fabric ({@code instanceof}).
     */
    @Override
    public boolean canConnectEnergy(@Nullable Direction side) {
        if (side == Direction.DOWN && !allowsDownConnections()) {
            return false;
        }
        if (!this.role.canReceiveEnergy() && !this.role.canSendEnergy()) {
            return false;
        }
        if (side == null) {
            return true;
        }
        if (allowedEnergySides.isEmpty()) {
            return true;
        }
        return allowedEnergySides.contains(side);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        // При загрузке мира роль восстанавливается из NBT, минуя setPartRole.
        // Уведомляем соседей, чтобы трубы/провода обновили визуальные соединения.
        // Только для чанка в памяти: при ленивом продвижении BE во время сохранения
        // выгружаемого чанка updateNeighbors синхронно грузил его и соседей обратно.
        if (level != null && !level.isClientSide()
                && com.hbm_m.platform.LevelHooks.isChunkLoadedNow(level, worldPosition)
                && (isFluidConnector(role) || role.canReceiveEnergy() || role.canSendEnergy())) {
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        }
        // Клиент: после перезахода трубы могут визуально "не увидеть" коннектор до первого апдейта.
        // Пересчитаем соединения вокруг части, чтобы рукава не отлипали/не липли к контроллеру случайно.
        if (level != null && level.isClientSide && (isFluidConnector(role) || role.canReceiveEnergy() || role.canSendEnergy())) {
            FluidDuctBlock.refreshAdjacentDucts(level, worldPosition);
        }
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        if (this.level instanceof ServerLevel sl) {
            destroyAllFluidNodes(sl);
        }
        com.hbm_m.api.energy.EnergySubscriptions.unsubscribeAll(this);
    }

    private IFluidUserMK2 cachedFluidDelegate;
    private LazyCap<IFluidHandler> delegateHandler = LazyCap.empty();

    // TileEntityProxyDyn resolves the controller's delegate before any fluid operation.
    private LazyCap<IFluidHandler> partFluidHandler(BlockEntity controller) {
        IFluidUserMK2 user = null;
        if (controller instanceof com.hbm_m.interfaces.IFluidPartDelegateProvider provider
                && provider.getFluidDelegateForPart(worldPosition) instanceof IFluidUserMK2 delegate) {
            user = delegate;
        } else if (controller instanceof com.hbm_m.api.fluids.IPositionalFluidTransceiver positional) {
            user = positional.getFluidTransceiverFor(worldPosition);
        }
        if (user != cachedFluidDelegate || (user != null && !delegateHandler.isPresent())) {
            delegateHandler.invalidate();
            cachedFluidDelegate = user;
            if (user == null) return delegateHandler = LazyCap.empty();
            var handle = LazyCap.<IFluidHandler>ofObj(new NeoForgeFluidHandlerMK2(user));
            if (controller instanceof BaseHbmBlockEntity owner) {
                owner.getHbmCapability(HbmCap.FLUID_HANDLER, null).addListener(ignored -> handle.invalidate());
            }
            delegateHandler = handle;
        }
        return delegateHandler;
    }

    // getCapability/invalidateCaps below are Forge-only: NeoForge 1.21.1 removed
    // BlockEntity.getCapability entirely. Only the two lifecycle hooks above apply to both.
    //? if forge {

    @NotNull
    @Override
    public <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (side == Direction.DOWN && !allowsDownConnections()) {
            return super.getCapability(cap, side);
        }
        var level = this.level;
        if (this.controllerPos == null || level == null) {
            return super.getCapability(cap, side);
        }

        BlockEntity controllerBE = level.getBlockEntity(this.controllerPos);
        if (controllerBE == null) {
            return super.getCapability(cap, side);
        }

        // === ДЕЛЕГИРОВАНИЕ ЭНЕРГИИ ===
        // ENERGY_CONNECTOR и UNIVERSAL_CONNECTOR оба принимают/отдают энергию (PartRole.canReceiveEnergy/canSendEnergy)
        if (this.role.canReceiveEnergy() || this.role.canSendEnergy()) {
            boolean energySideOk = side == null
                    || allowedEnergySides.isEmpty()
                    || allowedEnergySides.contains(side);
            if (energySideOk) {
                // HBM API (Provider, Receiver, Connector)
                if (cap == ModCapabilities.HBM_ENERGY_PROVIDER ||
                        cap == ModCapabilities.HBM_ENERGY_RECEIVER ||
                        cap == ModCapabilities.HBM_ENERGY_CONNECTOR)
                {
                    return controllerBE.getCapability(cap, null);
                }

                // Forge Energy API (как и было)
                if (cap == ForgeCapabilities.ENERGY) {
                    return controllerBE.getCapability(cap, null);
                }
            }
        }

        // Pure connectivity marker for ALL roles (including DEFAULT) - see Javadoc on
        // selfEnergyConnector. Only applies if the block above did NOT already delegate
        // to the controller as a real connector role.
        if (cap == ModCapabilities.HBM_ENERGY_CONNECTOR) {
            return selfEnergyConnector.cast();
        }

        // === ДЕЛЕГИРОВАНИЕ ПРЕДМЕТОВ ===
        if (cap == ForgeCapabilities.ITEM_HANDLER && this.role.canConnectItems()) {
            // Original IConditionalInvAccess: access depends on this cell
            if (controllerBE instanceof com.hbm_m.interfaces.IConditionalInvAccess cond) {
                net.minecraftforge.items.IItemHandler h = cond.getConditionalItemHandler(this.worldPosition, side);
                return h == null ? LazyOptional.empty() : LazyOptional.of(() -> h).cast();
            }
            // MachineAssemblerBlockEntity вернет специальный proxy-handler
            if (controllerBE instanceof MachineAssemblerBlockEntity assembler && this.role != PartRole.UNIVERSAL_CONNECTOR) {
                return assembler.getItemHandlerForPart(this.role).cast();
            }
            if (controllerBE instanceof MachineBlastFurnaceBlockEntity furnace) {
                return controllerBE.getCapability(cap, side);
            }

            // Для других машин (если появятся) можно делегировать напрямую
            return controllerBE.getCapability(cap, side);
        }

        // === ДЕЛЕГИРОВАНИЕ ЖИДКОСТЕЙ ===
        if (cap == ForgeCapabilities.FLUID_HANDLER && isFluidConnector(this.role)) {
            boolean fluidSideOk = side == null
                    || allowedFluidSides.isEmpty()
                    || allowedFluidSides.contains(side);
            if (!fluidSideOk) {
                return super.getCapability(cap, side);
            }
            var delegated = partFluidHandler(controllerBE);
            if (delegated.isPresent()) return delegated.toForge().cast();
            return controllerBE.getCapability(cap, null);
        }

        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        selfEnergyConnector.invalidate();
        delegateHandler.invalidate();
        cachedFluidDelegate = null;
    }
    //?} elif neoforge {
    /*@NotNull
    @Override
    public <T> com.hbm_m.platform.LazyCap<T> getHbmCapability(com.hbm_m.platform.HbmCap<T> cap, @org.jetbrains.annotations.Nullable net.minecraft.core.Direction side) {
        if (side == net.minecraft.core.Direction.DOWN && !allowsDownConnections()) {
            return super.getHbmCapability(cap, side);
        }
        var level = this.level;
        if (this.controllerPos == null || level == null) {
            return super.getHbmCapability(cap, side);
        }

        BlockEntity controllerBE = level.getBlockEntity(this.controllerPos);
        if (controllerBE == null) {
            return super.getHbmCapability(cap, side);
        }

        // === ДЕЛЕГИРОВАНИЕ ЭНЕРГИИ ===
        // ENERGY_CONNECTOR и UNIVERSAL_CONNECTOR оба принимают/отдают энергию (PartRole.canReceiveEnergy/canSendEnergy)
        if (this.role.canReceiveEnergy() || this.role.canSendEnergy()) {
            boolean energySideOk = side == null
                    || allowedEnergySides.isEmpty()
                    || allowedEnergySides.contains(side);
            if (energySideOk) {
                // HBM API (Provider, Receiver, Connector)
                if (cap == com.hbm_m.platform.HbmCap.HBM_ENERGY_PROVIDER ||
                        cap == com.hbm_m.platform.HbmCap.HBM_ENERGY_RECEIVER ||
                        cap == com.hbm_m.platform.HbmCap.HBM_ENERGY_CONNECTOR)
                {
                    return com.hbm_m.platform.HbmCaps.get(controllerBE, cap, null);
                }

                // Forge Energy API (как и было)
                if (cap == com.hbm_m.platform.HbmCap.ENERGY) {
                    return com.hbm_m.platform.HbmCaps.get(controllerBE, cap, null);
                }
            }
        }

        // Reiner Konnektivitäts-Marker für ALLE Rollen (auch DEFAULT) - siehe Javadoc bei
        // selfEnergyConnector. Greift nur, wenn der Block oben NICHT schon als echte
        // Connector-Rolle an den Controller delegiert hat.
        if (cap == com.hbm_m.platform.HbmCap.HBM_ENERGY_CONNECTOR) {
            return selfEnergyConnector.cast();
        }

        // === ДЕЛЕГИРОВАНИЕ ПРЕДМЕТОВ ===
        if (cap == com.hbm_m.platform.HbmCap.ITEM_HANDLER && this.role.canConnectItems()) {
            // Original IConditionalInvAccess: Zugriff haengt von dieser Zelle ab
            if (controllerBE instanceof com.hbm_m.interfaces.IConditionalInvAccess cond) {
                net.minecraftforge.items.IItemHandler h = cond.getConditionalItemHandler(this.worldPosition, side);
                return h == null ? com.hbm_m.platform.LazyCap.empty() : com.hbm_m.platform.LazyCap.of(() -> h).cast();
            }
            // MachineAssemblerBlockEntity вернет специальный proxy-handler
            if (controllerBE instanceof MachineAssemblerBlockEntity assembler && this.role != PartRole.UNIVERSAL_CONNECTOR) {
                // NeoForge: getItemHandlerForPart liefert hier den rohen IItemHandler (forge: LazyOptional)
                net.minecraftforge.items.IItemHandler partHandler = assembler.getItemHandlerForPart(this.role);
                return partHandler == null ? com.hbm_m.platform.LazyCap.empty() : com.hbm_m.platform.LazyCap.of(() -> partHandler).cast();
            }
            if (controllerBE instanceof MachineBlastFurnaceBlockEntity furnace) {
                return com.hbm_m.platform.HbmCaps.get(controllerBE, cap, side);
            }

            // Для других машин (если появятся) можно делегировать напрямую
            return com.hbm_m.platform.HbmCaps.get(controllerBE, cap, side);
        }

        // === ДЕЛЕГИРОВАНИЕ ЖИДКОСТЕЙ ===
        if (cap == com.hbm_m.platform.HbmCap.FLUID_HANDLER && isFluidConnector(this.role)) {
            boolean fluidSideOk = side == null
                    || allowedFluidSides.isEmpty()
                    || allowedFluidSides.contains(side);
            if (!fluidSideOk) {
                return super.getHbmCapability(cap, side);
            }
            var delegated = partFluidHandler(controllerBE);
            if (delegated.isPresent()) return delegated.cast();
            return com.hbm_m.platform.HbmCaps.get(controllerBE, cap, null);
        }

        return super.getHbmCapability(cap, side);
    }

    @Override
    public void invalidateHbmCaps() {
        super.invalidateHbmCaps();
        selfEnergyConnector.invalidate();
        delegateHandler.invalidate();
        cachedFluidDelegate = null;
    }
    *///?}

    private static int sideMask(java.util.Set<Direction> sides) {
        int mask = 0;
        for (Direction dir : sides) mask |= (1 << dir.get3DDataValue());
        return mask;
    }

    private static void readSideMask(CompoundTag tag, String key, java.util.Set<Direction> target) {
        target.clear();
        if (!tag.contains(key)) return;
        int mask = tag.getInt(key);
        for (Direction dir : Direction.values()) {
            if ((mask & (1 << dir.get3DDataValue())) != 0) target.add(dir);
        }
    }

    @Override
    protected void writeNbtData(@NotNull CompoundTag pTag, @Nullable HolderLookup.Provider registries) {
        super.writeNbtData(pTag, registries);
        if (this.controllerPos != null) {
            com.hbm_m.platform.BlockHooks.writeBlockPos(pTag, "ControllerPos", this.controllerPos);
        }
        pTag.putString("PartRole", this.role.name());

        // Локальный оффсет от контроллера — вращение-инвариантный «адрес» части.
        // Сохраняем всегда (даже если controllerPos null), чтобы после contraption
        // disassembly часть могла детерминированно вычислить новый controllerPos.
        // См. javadoc у localOffsetFromController.
        if (this.localOffsetFromController != null) {
            pTag.putLong("LocalOffset", this.localOffsetFromController.asLong());
        }

        // Written unconditionally: an empty set used to write nothing, and the reader only
        // overwrites when the key is present, so loading onto a live instance (the client update
        // tag, or loadCustomOnly during controller migration) kept the previous sides forever.
        pTag.putInt("ClimbSides", sideMask(allowedClimbSides));
        pTag.putInt("EnergySides", sideMask(allowedEnergySides));
        pTag.putInt("FluidSides", sideMask(allowedFluidSides));
    }

    /** Sable hands over its exact block transform; the retry relink below then finds nothing to do. */
    @Override
    public void relocate(java.util.function.UnaryOperator<BlockPos> transform) {
        if (this.controllerPos != null) {
            this.controllerPos = transform.apply(this.controllerPos).immutable();
        }
    }

    @Override
    protected void readNbtData(@NotNull CompoundTag pTag, @Nullable HolderLookup.Provider registries) {
        super.readNbtData(pTag, registries);
        if (pTag.contains("ControllerPos")) {
            this.controllerPos = com.hbm_m.platform.BlockHooks.readBlockPos(pTag, "ControllerPos");
        } else {
            this.controllerPos = null;
        }
        // Восстанавливаем локальный оффсет от контроллера (вращение-инвариантный).
        // Create/Sable disassembly сохраняет этот тег как есть (он не зависит от worldPos),
        // поэтому после разборки часть «помнит», на каком месте сетки она стояла.
        if (pTag.contains("LocalOffset")) {
            this.localOffsetFromController = BlockPos.of(pTag.getLong("LocalOffset"));
        } else {
            this.localOffsetFromController = null;
        }
        // Create/Sable disassembly восстанавливает BE из старого NBT, переписывая только x/y/z,
        // но НЕ ControllerPos. Активируем самолечение на следующем server-tick.
        this.pendingRelinkCheck = true;
        if (pTag.contains("PartRole")) {
            try {
                this.role = PartRole.valueOf(pTag.getString("PartRole"));
            } catch (IllegalArgumentException e) {
                this.role = PartRole.DEFAULT;
            }
        }
        readSideMask(pTag, "ClimbSides", allowedClimbSides);
        readSideMask(pTag, "EnergySides", allowedEnergySides);
        readSideMask(pTag, "FluidSides", allowedFluidSides);
    }

    @Override
    protected void applyClientUpdate(@NotNull CompoundTag tag, @Nullable HolderLookup.Provider registries) {
        super.applyClientUpdate(tag, registries);
        //? if neoforge {
        /*invalidateCapabilities();
        *///?}
        if (level != null && level.isClientSide && (isFluidConnector(role) || role.canReceiveEnergy() || role.canSendEnergy())) {
            FluidDuctBlock.refreshAdjacentDucts(level, worldPosition);
        }
    }

    // ═════════════════════════════════════════════════════════════════════════════════════════════
    //  Polymorphic Capability Delegation (для NeoForge автоматической регистрации)
    // ═════════════════════════════════════════════════════════════════════════════════════════════

    /** Часть делегирует capability контроллеру, поэтому авто-дроп у части отключён:
     *  иначе при разборке мультиблока контроллерный инвентарь выпадал бы из КАЖДОЙ части. */
    @Override
    protected boolean dropInventoryOnRemove() { return false; }

    @Override
    public @Nullable Object getItemHandler(@Nullable net.minecraft.core.Direction side) {
        if (side == net.minecraft.core.Direction.DOWN) return null;
        if (level == null || controllerPos == null) return null;
        if (!this.role.canConnectItems()) return null;

        BlockEntity ctrl = level.getBlockEntity(controllerPos);
        if (ctrl instanceof MachineAssemblerBlockEntity) {
            //? if forge {
            return ((MachineAssemblerBlockEntity) ctrl).getItemHandlerForPart(this.role).resolve().orElse(null);
            //?} elif neoforge {
            /*return ((MachineAssemblerBlockEntity) ctrl).getItemHandlerForPart(this.role);
             *///?}
        }
        if (ctrl instanceof BaseHbmBlockEntity hbm) {
            return hbm.getItemHandler(side);
        }
        return null;
    }

    @Override
    public @Nullable Object getFluidHandler(@Nullable net.minecraft.core.Direction side) {
        if (side == net.minecraft.core.Direction.DOWN && !allowsDownConnections()) return null;
        if (level == null || controllerPos == null) return null;
        if (!this.role.canConnectFluid()) return null;
        if (allowedFluidSides != null && !allowedFluidSides.isEmpty() && !allowedFluidSides.contains(side)) return null;

        BlockEntity ctrl = level.getBlockEntity(controllerPos);
        var delegated = partFluidHandler(ctrl);
        if (delegated.isPresent()) return delegated.orElse(null);
        if (ctrl instanceof BaseHbmBlockEntity hbm) {
            return hbm.getFluidHandler(null);
        }
        return null;
    }

    @Override
    public @Nullable Object getEnergyStorage(@Nullable net.minecraft.core.Direction side) {
        if (side == net.minecraft.core.Direction.DOWN && !allowsDownConnections()) return null;
        if (level == null || controllerPos == null) return null;
        if (!this.role.canReceiveEnergy() && !this.role.canSendEnergy()) return null;
        if (allowedEnergySides != null && !allowedEnergySides.isEmpty() && !allowedEnergySides.contains(side)) return null;

        BlockEntity ctrl = level.getBlockEntity(controllerPos);
        if (ctrl instanceof BaseHbmBlockEntity hbm) {
            return hbm.getEnergyStorage(null);
        }
        return null;
    }
}
