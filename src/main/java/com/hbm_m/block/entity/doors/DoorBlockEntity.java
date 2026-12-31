package com.hbm_m.block.entity.doors;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;


import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import net.minecraft.core.HolderLookup;

import com.hbm_m.api.tile.ILockableTile;
import com.hbm_m.api.tile.LockState;
import com.hbm_m.block.decorations.DoorBlock;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.client.model.variant.DoorModelRegistry;
import com.hbm_m.client.model.variant.DoorModelSelection;
import com.hbm_m.client.model.variant.DoorModelType;
import com.hbm_m.client.model.variant.DoorSkin;
import com.hbm_m.client.overlay.DoorAnimationDelayHelper;
import com.hbm_m.client.render.DoorChunkInvalidationHelper;
import com.hbm_m.interfaces.IMultiblockPart;
import com.hbm_m.interfaces.IMultiblockController;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.multiblock.MultiblockStructureHelper;
import com.hbm_m.multiblock.PartRole;
import com.hbm_m.sound.ClientSoundBootstrap;
import com.hbm_m.platform.PlatformHooks;


import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import java.util.Map;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
// Forge-only model-data / distmarker imports intentionally removed for Fabric compilation.


public class DoorBlockEntity extends com.hbm_m.blockentity.BaseHbmBlockEntity implements IMultiblockPart, ILockableTile, com.hbm_m.interfaces.ILockable, com.hbm_m.interfaces.IRelocatable, com.hbm_m.interfaces.ProjectileDamageableDoor
{
    private int projectileHits;
    @Override public int hbm$getProjectileHits() { return projectileHits; }
    @Override public void hbm$setProjectileHits(int hits) { projectileHits = hits; setChanged(); }

    // 0=закрыта, 1=открыта, 2=закрывается, 3=открывается
    public byte state = 0;
    private int openTicks = 0;
    public int getOpenTicks() { return this.openTicks; }
    /** Значение openTicks на предыдущем тике — для интерполяции по partialTick (порт 1.7.10 prevOpenTicks). */
    private int prevOpenTicks = 0;
    public long animStartTime = 0;
    /** Original TileEntityDoorGeneric extends TileEntityLockableBase: Stiftschloss der Tuer. */
    public final LockState lockState = new LockState();
    private boolean lastRedstoneState = false;

    // ==================== Замок (порт TileEntityLockableBase) ====================
    // Пин/cheesable/lockMod живут ТОЛЬКО в lockState выше (FFA-модель): оба замковых
    // API (FFA ILockableTile и machines ILockable) делегируют в него — см. секцию
    // «Schloss» ниже. Отдельные поля не нужны и в NBT не пишутся.

    /**
     * Текущий выбор модели и скина
     */
    private DoorModelSelection modelSelection = DoorModelSelection.DEFAULT;
    
    /**
     * Кэшированные ModelData для производительности.
     *
     * <p>ВНИМАНИЕ: поле НЕ помечено @OnlyIn(Dist.CLIENT)/@Environment(EnvType.CLIENT).
     * Раньше было, но Forge {@code RuntimeDistCleaner} удаляет @OnlyIn(Dist.CLIENT) ПОЛЯ
     * (а не только методы) на dedicated-сервере → серверный {@code load(CompoundTag)}
     * (m_142466_) падал с {@link NoSuchFieldError} на {@code this.cachedModelData = null;},
     * BlockEntity skipped → Create-disassembly не могла восстановить BlockEntity двери →
     * поезд разбирался наполовину, часть блоков пропадала бесследно. Двойная разборка —
     * первый цикл восстанавливал BE частично (BE null), сущность contraption оставалась
     * живой; второй цикл убивал contraption окончательно, теряя невосстановленные блоки.
     *
     * <p>Plain Object поле безопасно держать и на сервере (null по умолчанию, никто не
     * мутирует на сервере). Все клиент-специфичные методы, которые пишут/читают его,
     * остаются @OnlyIn(Dist.CLIENT) на уровне метода — runtimedistcleaner удаляет только
     * методы, а не поля, поэтому отсутствие @OnlyIn на поле безопасно.
     */
    private Object cachedModelData;

    private String doorDeclId;
    
    // Мультиблок данные
    private BlockPos controllerPos = null;
    private PartRole partRole = PartRole.DEFAULT;

    // ==================== Самолечение после Sable/Create переноса ====================
    // Sable moveBlocks переписывает в NBT только x/y/z; relocate() ремапит controllerPos
    // сразу после загрузки, но если он всё же протух (старый сейв, сработавший не тот
    // путь разбора) — serverTick повторяет релинк. Транзиентные, в NBT не пишутся.
    private boolean pendingRelinkCheck = false;
    private int relinkAttempts = 0;
    private int relinkCooldownTicks = 0;
    private static final int DOOR_RELINK_RETRY_INTERVAL_TICKS = 20;
    private static final int DOOR_RELINK_MAX_ATTEMPTS = 120; // ~2 минуты, как у UniversalMachinePartBlockEntity

    private java.util.Set<Direction> allowedClimbSides = java.util.EnumSet.noneOf(Direction.class);
    // См. комментарий у cachedModelData: @OnlyIn(Dist.CLIENT) на ПОЛЕ ломает загрузку
    // BlockEntity на dedicated-сервере (NoSuchFieldError после RuntimeDistCleaner) и
    // вторично ломает Create-disassembly поезда. Поле держим plain Object (null default).
    private Object loopingSound;

    /** Called from DoorAnimationDelayHelper when delay expires. Client-only. */

    @OnlyIn(Dist.CLIENT)

    public void clearAnimationDelayClient() {
        this.cachedModelData = null;
        // requestModelDataUpdate() is Forge-only (model data system). On Fabric it's a no-op.
    }

    public DoorBlockEntity(BlockPos pos, BlockState state, String doorDeclId) {
        this(ModBlockEntities.DOOR_ENTITY.get(), pos, state, doorDeclId);
    }

    /**
     * Конструктор с явным BlockEntity-типом: у blast door свой тип
     * ({@code hbm_m:blast_door}) — иначе при загрузке мира NBT восстанавливает
     * базовый DOOR_ENTITY и blast-логика (rising-edge редстоун, tryToggle,
     * BFS-каскад) теряется: в сессии дверь работает, после перезахода «умирает».
     */
    protected DoorBlockEntity(net.minecraft.world.level.block.entity.BlockEntityType<?> type, BlockPos pos, BlockState state, String doorDeclId) {
        super(type, pos, state);
        this.doorDeclId = doorDeclId;
        DoorDecl decl = DoorDeclRegistry.getById(doorDeclId);
        this.modelSelection = decl != null ? decl.getDefaultModelSelection() : DoorModelSelection.DEFAULT;
    }

    public DoorBlockEntity(BlockPos pos, BlockState state) {
        this(pos, state, state.getBlock() instanceof DoorBlock door ? door.getDoorDeclId() : "large_vehicle_door");
    }

    /**
     * Получить текущий выбор модели
     */
    public DoorModelSelection getModelSelection() {
        return modelSelection;
    }

    /**
     * Установить выбор модели
     */
    public void setModelSelection(DoorModelSelection selection) {
        if (!this.modelSelection.equals(selection)) {
            this.modelSelection = selection;
            setChanged();

            // Инвалидируем кэш
            this.cachedModelKey = null;
            if (level != null && level.isClientSide) {
                this.cachedModelData = null;
                // uvRect-рекорды инстансов больше не валидны (общий VBO-ключ без скина):
                // полный пересбор записей рендера с новым rect'ом.
                this.markRenderDirty();
                DoorChunkInvalidationHelper.scheduleChunkInvalidation(worldPosition);
                com.hbm_m.platform.CommonRenderHooks.onDoorSkinChanged(this);
            }

            syncToClient();
        }
    }

    /** Кэш строкового VBO-ключа без скина (doorType_modelType); сбрасывается в setModelSelection. */
    @Nullable
    private transient String cachedModelKey;

    /** Кэшированный ключ VBO-кэша без скина (шеринг скинов, см. MachineDoorRenderer.shareSkins). */
    public String cachedModelKey(String doorTypeKey) {
        String k = cachedModelKey;
        if (k == null) {
            k = doorTypeKey + "_" + modelSelection.getModelType().getId();
            cachedModelKey = k;
        }
        return k;
    }
    
    /**
     * Установить тип модели
     */
    public void setModelType(DoorModelType type) {
        // Сохраняем текущий скин если переключаемся в рамках MODERN
        DoorSkin skin = type.isLegacy() ? DoorSkin.DEFAULT : this.modelSelection.getSkin();
        setModelSelection(new DoorModelSelection(type, skin));
    }
    
    /**
     * Установить скин (только для MODERN модели)
     */
    public void setSkin(DoorSkin skin) {
        setModelSelection(new DoorModelSelection(DoorModelType.MODERN, skin));
    }
    
    /**
     * Быстрое переключение типа модели
     */
    public void toggleModelType() {
        DoorModelType newType = modelSelection.getModelType().isLegacy() 
            ? DoorModelType.MODERN 
            : DoorModelType.LEGACY;
        setModelType(newType);
    }
    
    /**
     * Сбросить к выбору по умолчанию
     */
    public void resetToDefault() {
        if (level != null && level.isClientSide) {
            DoorModelRegistry registry = DoorModelRegistry.getInstance();
            DoorModelSelection defaultSelection = registry.getDefaultSelection(doorDeclId);
            setModelSelection(defaultSelection);
        } else {
            setModelSelection(DoorModelSelection.DEFAULT);
        }
    }

    // ==================== IMultiblockPart ====================

    @Override
    public synchronized void setControllerPos(BlockPos pos) {
        this.controllerPos = pos;
        setChanged();
    }

    @Override
    @Nullable
    public BlockPos getControllerPos() {
        return controllerPos;
    }

    @Override
    public void setPartRole(PartRole role) {
        this.partRole = role;
        setChanged();
    }

    @Override
    public PartRole getPartRole() {
        return partRole;
    }

    public boolean isController() {
        return (controllerPos != null && controllerPos.equals(worldPosition)) || controllerPos == null;
    }

    @Nullable
    public DoorBlockEntity getController() {
        if (level == null) return null;
        if (controllerPos == null) return this;
        BlockEntity be = level.getBlockEntity(controllerPos);
        return be instanceof DoorBlockEntity ? (DoorBlockEntity) be : null;
    }

    /**
     * Вызывается после формирования структуры
     */
    public void onStructureFormed() {
        // Инициализация после создания мультиблока
        this.state = 0;
        this.openTicks = 0;
        this.animStartTime = System.currentTimeMillis();
        if (level != null && level.isClientSide) {
            initModelSelection(true); // Новая дверь - применить default из конфига
        }
        syncToClient();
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

    // ==================== Публичные методы ====================

    @Nullable
    private transient DoorDecl cachedDoorDecl;

    public DoorDecl getDoorDecl() {
        if (cachedDoorDecl != null) {
            return cachedDoorDecl;
        }
        // Если ID потерян, используем fallback
        if (doorDeclId == null || doorDeclId.isEmpty()) {
            if (getBlockState().getBlock() instanceof DoorBlock db) {
                cachedDoorDecl = DoorDeclRegistry.getById(db.getDoorDeclId());
                return cachedDoorDecl;
            }
            cachedDoorDecl = DoorDecl.LARGE_VEHICLE_DOOR;
            return cachedDoorDecl;
        }
        cachedDoorDecl = DoorDeclRegistry.getById(doorDeclId);
        return cachedDoorDecl;
    }
    
    // Для серверной логики используем строковый ID
    public String getDoorDeclId() {
        return doorDeclId;
    }

    public Direction getFacing() {
        BlockState state = getBlockState();
        return state.hasProperty(DoorBlock.FACING)
            ? state.getValue(DoorBlock.FACING)
            : Direction.NORTH;
    }

    public void checkRedstonePower() {
        if (level == null || level.isClientSide) return;
    
        BlockState blockState = getBlockState();
        if (!(blockState.getBlock() instanceof DoorBlock doorBlock)) return;
    
        MultiblockStructureHelper helper = doorBlock.getStructureHelper();
        Direction facing = blockState.getValue(DoorBlock.FACING);
        
        // Проверяем сам контроллер
        boolean isPowered = level.hasNeighborSignal(worldPosition);
    
        // Если контроллер не запитан, проверяем все фантомы
        if (!isPowered) {
            for (BlockPos partPos : helper.getAllPartPositions(worldPosition, facing)) {
                if (level.hasNeighborSignal(partPos)) {
                    isPowered = true;
                    break;
                }
            }
        }
    
        // Передаем итоговый результат в логику обработки
        updateRedstoneState(isPowered);
    }

    /**
     * Логика обработки редстоун-импульсов
     */
    private void updateRedstoneState(boolean powered) {
        if (powered == this.lastRedstoneState) return;
        this.lastRedstoneState = powered;
        if (isLocked() && lockState.lock != -1) return;

        if (powered) {
            // Паритет 1.7.10: авто-открытие только из полностью закрытого состояния
            if (state == 0) {
                open();
            }
        } else {
            // Сигнал пропал: авто-закрытие только из полностью открытого состояния
            if (state == 1) {
                close();
            }
        }
        setChanged();
    }
 

    private int getServerOpenTime() {
        DoorDecl decl = getDoorDecl();
        return decl != null ? decl.getOpenTime() : 60;
    }

    // ОБНОВИТЕ существующий метод getOpenProgress(float):
    public float getOpenProgress(float partialTick) {
        int openTime = getServerOpenTime();
        if (openTime <= 0) return state == 1 || state == 3 ? 1f : 0f;

        // Тиковая анимация с интерполяцией по partialTick (как в 1.7.10):
        // openTicks двигается клиентским тикером синхронно с серверным, без wall-clock.
        // openTicks ВСЕГДА = текущая позиция створки (0=закрыто, openTime=открыто)
        // для обоих направлений, поэтому формула единая.
        float ticks = prevOpenTicks + (openTicks - prevOpenTicks) * partialTick;
        return Math.max(0f, Math.min(1f, ticks / openTime));
    }

    /**
     * Получает прогресс открытия БЕЗ партиальных тиков (для серверного использования).
     * @return прогресс от 0.0 до 1.0
     */
    public float getOpenProgress() {
        return getOpenProgress(0f); // Используем 0 партиальных тиков для сервера
    }
    
    public byte getState() {
        return this.state;
    }

    public long getAnimStartTime() {
        return animStartTime;
    }

    public int getSkinIndex() {
        DoorDecl decl = getDoorDecl();
        if (decl == null || !decl.hasSkins()) return 0;
        DoorSkin[] skins = decl.getSkins();
        if (skins == null || skins.length == 0) return 0;
        DoorSkin current = this.modelSelection.getSkin();
        for (int i = 0; i < skins.length; i++) {
            if (skins[i].getId().equals(current.getId())) {
                return i;
            }
        }
        return 0;
    }

    public boolean cycleSkinIndex() {
        DoorDecl decl = getDoorDecl();
        if (decl == null || !decl.hasSkins()) return false;
        DoorSkin[] skins = decl.getSkins();
        if (skins == null || skins.length == 0) return false;
        int nextIdx = (getSkinIndex() + 1) % skins.length;
        setSkin(skins[nextIdx]);
        return true;
    }

    // ==================== State Management ====================

    public void open() {
        if (state == 0 || state == 2) {
            setState((byte) 3);
        }
    }

    public void close() {
        if (state == 1 || state == 3) {
            setState((byte) 2);
        }
    }

    public void toggle() {
        tryToggle(null);
    }

    /**
     * Порт {@code TileEntityDoorGeneric.tryToggle(EntityPlayer)}: запертая дверь не
     * отвечает на редстоун/взрыв (player == null) и на руку без доступа; закрытая
     * запитанная дверь не открывается рукой (как железная в ваниле).
     */
    public boolean tryToggle(@Nullable net.minecraft.world.entity.player.Player player) {
        if (isLocked() && player == null) return false;
        if (state == 2 || state == 3) {
            return false; // Дверь в процессе движения - переключение невозможно
        }
        if (state == 0 && lastRedstoneState) {
            return false; // Запитанная закрытая дверь вручную не открывается
        }

        if (state == 0) {
            if (level != null && !level.isClientSide) {
                if (canAccess(player)) {
                    open();
                } else {
                    notifyLocked(player);
                }
            }
            return true;
        } else if (state == 1) {
            if (level != null && !level.isClientSide) {
                if (canAccess(player)) {
                    close();
                } else {
                    notifyLocked(player);
                }
            }
            return true;
        }
        return false;
    }

    /** Поп-ап над хотбаром при отказе доступа (ключ не подошёл, взлом не удался). */
    private void notifyLocked(@Nullable net.minecraft.world.entity.player.Player player) {
        if (player != null) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.hbm_m.door_locked"), true);
        }
    }

    /**
     * Проверяет, находится ли дверь в процессе движения.
     * На клиенте: включает задержку + grace period после полного открытия/закрытия -
     * анимированная часть остаётся видимой, пока baked model не пересоберётся.
     */
    public boolean isMoving() {
        if (state == 2 || state == 3) return true;
        if (level != null && level.isClientSide && DoorAnimationDelayHelper.isInDelayPeriod(this)) {
            return true;
        }
        return false;
    }

    protected void setState(byte newState) {
        this.state = newState;
        this.animStartTime = System.currentTimeMillis();
        if (newState == 3) {
            this.openTicks = 0;
        } else if (newState == 2) {
            this.openTicks = getServerOpenTime(); // Используем серверный метод
        }
        this.prevOpenTicks = this.openTicks;
        // Обновляем BlockState с DOOR_MOVING и OPEN при изменении состояния
        if (level != null && !level.isClientSide) {
            boolean isMoving = newState == 2 || newState == 3;
            boolean isOpen = newState == 1;
            BlockState currentState = getBlockState();
            if (currentState.getBlock() instanceof DoorBlock) {
                boolean needsUpdate = false;
                BlockState newBlockState = currentState;
                if (currentState.hasProperty(DoorBlock.DOOR_MOVING)
                        && currentState.getValue(DoorBlock.DOOR_MOVING) != isMoving) {
                    newBlockState = newBlockState.setValue(DoorBlock.DOOR_MOVING, isMoving);
                    needsUpdate = true;
                }
                if (currentState.hasProperty(DoorBlock.OPEN)
                        && (newState == 0 || newState == 1)
                        && currentState.getValue(DoorBlock.OPEN) != isOpen) {
                    newBlockState = newBlockState.setValue(DoorBlock.OPEN, isOpen);
                    needsUpdate = true;
                }
                if (needsUpdate) {
                    level.setBlock(worldPosition, newBlockState, 3);
                }
            }
        }
        // Инвалидируем кэш ModelData при изменении состояния движения
        if (level != null && level.isClientSide) {
            this.cachedModelData = null;
            DoorChunkInvalidationHelper.scheduleChunkInvalidation(worldPosition);
        }
        syncToClient();
    }

    public boolean isOpen() { return state == 1; }
    public void setLocked(boolean locked) {
        if (locked) lock(); else unlock();
    }

    // ==================== Schloss (Original TileEntityLockableBase / TileEntityDoorGeneric) ====================
    // Дверь несёт ОБА замковых API: FFA {@code api/tile.ILockableTile} — его требуют
    // навесные замки ({@code ItemLock} PADLOCK*, {@code ItemCounterfeitKeys} key_kit,
    // worldgen {@code LogicBlockActions}) — и machines {@code interfaces.ILockable} —
    // его использует порт canAccess/tryPick (default-методы интерфейса) и каскад
    // BlastDoorBlockEntity. Состояние одно — lockState; machines-имена делегируют в него.

    @Override public com.hbm_m.api.tile.LockState getLockState() { return lockState; }
    @Override public boolean isLocked() { return lockState.isLocked; }

    @Override
    public void lock() {
        lockState.lock(this);
        setChanged();
        syncToClient();
    }

    @Override public void unlock() { lockState.isLocked = false; setChanged(); syncToClient(); }
    @Override public void setPins(int pins) { lockState.lock = pins; setChanged(); }
    @Override public int getPins() { return lockState.lock; }
    @Override public void setMod(double mod) { lockState.lockMod = mod; setChanged(); }
    @Override public double getMod() { return lockState.lockMod; }
    @Override public boolean isCheesable() { return lockState.cheesable; }
    @Override public void setCheesable(boolean cheesable) { lockState.cheesable = cheesable; setChanged(); }

    /** ILockable (machines): базовый шанс взлома — те же данные, machines-имя. */
    @Override public double getLockMod() { return lockState.lockMod; }
    @Override public void setLockMod(double mod) { lockState.lockMod = mod; setChanged(); }
    @Override public net.minecraft.core.BlockPos getLockPos() { return worldPosition; }
    @Override public net.minecraft.world.level.Level getLockLevel() { return level; }

    /**
     * Sable отдаёт свой точный transform блока при переносе (сборка/разборка корабля).
     * Ремапим controllerPos сразу после загрузки NBT — до первого тика, иначе дверь
     * на платформе «не открывается» (getController() == null) и рвёт структуру.
     */
    @Override
    public void relocate(java.util.function.UnaryOperator<BlockPos> transform) {
        if (this.controllerPos != null) {
            this.controllerPos = transform.apply(this.controllerPos).immutable();
        }
    }

    /** Проверка живости ссылки на контроллер (для самолечения после переноса). */
    private boolean controllerLinkStale(Level level) {
        if (this.controllerPos == null) return false; // контроллер сам по себе
        return !(level.getBlockEntity(this.controllerPos) instanceof DoorBlockEntity);
    }

    // ==================== Server Tick ====================

    public static void serverTick(Level level, BlockPos pos, BlockState state, DoorBlockEntity be) {
        be.tickRelinkSelfHeal(level, pos);
        int openTime = be.getServerOpenTime();
        boolean shouldSync = false;
        be.prevOpenTicks = be.openTicks;

        if (be.state == 3) { // Opening
            be.openTicks++;
            if (be.openTicks >= openTime) {
                be.state = 1;
                be.openTicks = openTime;
                shouldSync = true;
                // Обновляем BlockState OPEN для baked-геометрии
                if (state.hasProperty(DoorBlock.OPEN)) {
                    level.setBlock(pos, state.setValue(DoorBlock.DOOR_MOVING, false).setValue(DoorBlock.OPEN, true), 3);
                }
                be.notifyNeighborsOfStateChange(level, pos);
            }
        } else if (be.state == 2) { // Closing
            be.openTicks--;
            if (be.openTicks <= 0) {
                be.state = 0;
                be.openTicks = 0;
                shouldSync = true;
                // Обновляем BlockState OPEN для baked-геометрии
                if (state.hasProperty(DoorBlock.OPEN)) {
                    level.setBlock(pos, state.setValue(DoorBlock.DOOR_MOVING, false).setValue(DoorBlock.OPEN, false), 3);
                }
                be.notifyNeighborsOfStateChange(level, pos);
            }
        }

        if (be.state == 2 || be.state == 3) {
            DoorDecl decl = be.getDoorDecl();
            if (decl != null) {
                decl.onTick(be);
            }
        }
    
        if (shouldSync) {
            be.syncToClient();
        }
    }

    /**
     * Самолечение осиротевшей части двери после Sable/Create разбора: повторяем
     * релинк каждые {@link #DOOR_RELINK_RETRY_INTERVAL_TICKS} тиков, пока контроллер
     * не появится на своём месте (порядок переноса блоков не гарантирован). В отличие
     * от UniversalMachinePartBlockEntity НЕ удаляем дверь при исчерпании попыток —
     * ложное срабатывание снесло бы постройку игрока; часть остаётся просто отвязанной.
     */
    private void tickRelinkSelfHeal(Level level, BlockPos pos) {
        if (!pendingRelinkCheck) return;
        // Во время окна сборки контроллер легитимно отсутствует — попытку не тратим.
        if (com.hbm_m.multiblock.ContraptionAssemblyGuard.isMoving()) return;

        if (relinkCooldownTicks > 0) {
            relinkCooldownTicks--;
            return;
        }

        if (!controllerLinkStale(level)) {
            pendingRelinkCheck = false;
            relinkAttempts = 0;
            return;
        }

        if (relinkAttempts < DOOR_RELINK_MAX_ATTEMPTS) {
            relinkAttempts++;
            relinkCooldownTicks = DOOR_RELINK_RETRY_INTERVAL_TICKS;
            MultiblockStructureHelper.relinkOrphanedPart(level, pos);
            // Здоровая ссылка после релинка — сбрасываем сразу, не ждём следующего ретрая.
            if (!controllerLinkStale(level)) {
                pendingRelinkCheck = false;
                relinkAttempts = 0;
            }
        } else {
            pendingRelinkCheck = false;
            relinkAttempts = 0;
        }
    }

    /**
     * Клиентский тикер: двигает openTicks синхронно с сервером (порт механики
     * 1.7.10, где TE тикал на обеих сторонах). Без синков и block updates.
     * В терминальных состояниях (0/1) "добегает" до концевого положения, чтобы
     * финальный sync-пакет (приходящий на 1-2 тика раньше локального счётчика)
     * не телепортировал створку в конец анимации.
     */
    public static void clientTick(Level level, BlockPos pos, BlockState state, DoorBlockEntity be) {
        be.prevOpenTicks = be.openTicks;
        int openTime = be.getServerOpenTime();
        if (openTime <= 0) return;

        switch (be.state) {
            case 3, 1 -> { if (be.openTicks < openTime) be.openTicks++; } // открытие/добегание до открытой
            case 2, 0 -> { if (be.openTicks > 0) be.openTicks--; }        // закрытие/добегание до закрытой
        }
    }

    private void notifyNeighborsOfStateChange(Level level, BlockPos controllerPos) {
        BlockState blockState = getBlockState();
        if (!(blockState.getBlock() instanceof DoorBlock doorBlock)) return;
        
        Direction facing = blockState.getValue(DoorBlock.FACING);
        MultiblockStructureHelper structureHelper = doorBlock.getStructureHelper();
        boolean isOpen = this.state != 0;
        
        // Контроллер: флаг 2 (NOTIFY_CLIENTS) - оповещаем клиентов о смене блокстейта.
        // updateNeighborsAt только для контроллера (редстоун и т.д.), не для каждого блока двери.
        BlockState controllerState = level.getBlockState(controllerPos);
        level.sendBlockUpdated(controllerPos, controllerState, controllerState, 2);
        level.updateNeighborsAt(controllerPos, controllerState.getBlock());
        level.getLightEngine().checkBlock(controllerPos);

        for (BlockPos partPos : structureHelper.getAllPartPositions(controllerPos, facing)) {
            BlockState partState = level.getBlockState(partPos);
            if (partState.hasProperty(com.hbm_m.block.UniversalMachinePartBlock.PASSABLE)) {
                boolean currentPassable = partState.getValue(com.hbm_m.block.UniversalMachinePartBlock.PASSABLE);
                if (currentPassable != isOpen) {
                    level.setBlock(partPos, partState.setValue(com.hbm_m.block.UniversalMachinePartBlock.PASSABLE, isOpen), 2);
                }
            }
            partState = level.getBlockState(partPos);
            level.sendBlockUpdated(partPos, partState, partState, 2);
            level.getLightEngine().checkBlock(partPos);
        }
    }

    public DoorDecl getServerDoorDecl() {
        return DoorDeclRegistry.getById(this.doorDeclId);
    }

    // ==================== Пошаговая коллизия (порт 1.7.10) ====================

    /**
     * Прогресс открытия для коллизии: {@code openTicks / openTime}. Тиковый (без
     * partialTick — getCollisionShape не получает частичные тики), шаг = 1 тик,
     * как в 1.7.10, где extras переставлялись раз в тик.
     */
    public float getCollisionProgress() {
        int openTime = getServerOpenTime();
        if (openTime <= 0) return state == 0 ? 0.0f : 1.0f;
        float progress = Math.max(0.0f, Math.min(1.0f, openTicks / (float) openTime));
        DoorDecl decl = getDoorDecl();
        if (decl == null) return progress;
        // Двери без «частичной» коллизии: проходимость переключается по окончании
        // анимации (открытия ИЛИ закрытия), а не по клику.
        if (decl.flipsPassabilityAtAnimationEnd()) {
            return (state == 1 || state == 2) ? 1.0f : 0.0f;
        }
        return decl.getCollisionProgress(state, progress);
    }

    /**
     * Карта «локальная позиция схемы → коллизия клетки» на текущий тик.
     * Кэш по тику: пересборка не чаще раза в тик на дверь.
     *
     * <p>ВАЖНО: ваниль опрашивает коллизию ПОКЛЕТОЧНО — форма, возвращённая
     * контроллером, учитывается только если позиция контроллера попала в зону
     * запроса. Поэтому коллизия раздаётся каждой клетке отдельно
     * (DoorBlock — клетка ZERO, UniversalMachinePartBlock — своя), а не одним
     * объединённым шейпом на контроллер.
     *
     * @return null ТОЛЬКО если у двери нет символьной схемы (легаси-фоллбэк).
     *         Пустая карта = все клетки ретрактнулись (дверь полностью открыта) —
     *         это НЕ повод уходить в легаси!
     */
    @Nullable
    public Map<BlockPos, VoxelShape> getProgressCollisionShapes() {
        // Ключ кэша: тик + состояние (фейсинг на карту не влияет — она в локальных координатах)
        int key = openTicks | (state << 16);
        if (cachedProgressShapesValid && key == cachedProgressShapesKey) {
            return cachedProgressShapes;
        }

        DoorDecl decl = getDoorDecl();
        Map<BlockPos, VoxelShape> shapes = decl != null && decl.getStructureDefinition() != null
                ? decl.getCollisionShapesAt(getCollisionProgress())
                : null;
        cachedProgressShapesKey = key;
        cachedProgressShapes = shapes;
        cachedProgressShapesValid = true;
        return shapes;
    }

    @Nullable
    private Map<BlockPos, VoxelShape> cachedProgressShapes;
    private int cachedProgressShapesKey = Integer.MIN_VALUE;
    private boolean cachedProgressShapesValid = false;

    /**
     * ЕДИНАЯ рамка выделения двери в текущий момент: объединение форм всех частей
     * по прогрессу, повёрнутое по FACING. Используется ТОЛЬКО для выделения
     * (getShape) — коллизия раздаётся поклеточно (см. getProgressCollisionShapes).
     *
     * @return null, если у двери нет символьной схемы (fallback-структуры) —
     *         вызывающий код откатывается на старый дискретный путь.
     */
    @Nullable
    public VoxelShape getUnifiedSelectionShape() {
        Direction facing = getFacing();
        DoorDecl decl = getDoorDecl();
        boolean staticSelection = decl != null && decl.hasStaticSelectionShape();
        // Статичная рамка: ключ без тиков — считается один раз
        int key = staticSelection ? 0 : (openTicks | (state << 16)) | (facing.get3DDataValue() << 20);
        if (key == cachedUnifiedSelectionKey && cachedUnifiedSelection != null) {
            return cachedUnifiedSelection;
        }

        if (decl == null || decl.getStructureDefinition() == null) {
            return null;
        }
        Map<BlockPos, VoxelShape> localShapes = decl.getCollisionShapesAt(
                staticSelection ? 0.0f : getCollisionProgress());
        if (localShapes.isEmpty()) {
            return null;
        }

        VoxelShape combined = net.minecraft.world.phys.shapes.Shapes.empty();
        for (Map.Entry<BlockPos, VoxelShape> entry : localShapes.entrySet()) {
            BlockPos rotatedPos = MultiblockStructureHelper.rotate(entry.getKey(), facing);
            VoxelShape rotatedShape = MultiblockStructureHelper.rotateShape(entry.getValue(), facing);
            combined = net.minecraft.world.phys.shapes.Shapes.or(combined,
                    rotatedShape.move(rotatedPos.getX(), rotatedPos.getY(), rotatedPos.getZ()));
        }
        cachedUnifiedSelectionKey = key;
        cachedUnifiedSelection = combined.optimize();
        return cachedUnifiedSelection;
    }

    @Nullable
    private VoxelShape cachedUnifiedSelection;
    private int cachedUnifiedSelectionKey = Integer.MIN_VALUE;

    // private void updatePhantomBlocks(Level level, BlockPos controllerPos, int openTime) {
    //     Direction facing = getFacing();
        
    //     // ИСПРАВЛЕНО: Используем фиксированные значения для сервера
    //     // Для клиента можно получить из DoorDecl, но для сервера используем стандартные
    //     int[][] ranges = {
    //         {0, 0, 0, -5, 6, 2},  // Левая створка
    //         {0, 0, 0, 4, 6, 2}    // Правая створка
    //     };
        
    //     for (int i = 0; i < ranges.length; i++) {
    //         int[] range = ranges[i];
    //         float time = getDoorRangeOpenTime(openTicks, openTime);
            
    //         for (int j = 0; j < Math.abs(range[3]); j++) {
    //             float threshold = (float) j / Math.max(1, Math.abs(range[3] - 1));
    //             if (state == 3 && threshold > time) break;
    //             if (state == 2 && threshold < time) continue;
                
    //             for (int k = 0; k < range[4]; k++) {
    //                 BlockPos offset = calculateOffset(range, j, k, facing);
    //                 BlockPos targetPos = controllerPos.offset(offset.getX(), offset.getY(), offset.getZ());
                    
    //                 if (!targetPos.equals(controllerPos)) {
    //                     BlockState currentState = level.getBlockState(targetPos);
    //                     if (currentState.hasProperty(DoorBlock.OPEN)) {
    //                         boolean shouldOpen = (state == 3);
    //                         level.setBlock(targetPos,
    //                             currentState.setValue(DoorBlock.OPEN, shouldOpen), 3);
    //                     }
    //                 }
    //             }
    //         }
    //     }
    // }

    // private float getDoorRangeOpenTime(int currentTick, int maxTime) {
    //     if (maxTime == 0) return 0;
    //     return Math.max(0, Math.min(1, (float) currentTick / maxTime));
    // }

    // private BlockPos calculateOffset(int[] range, int j, int k, Direction facing) {
    //     BlockPos add = BlockPos.ZERO;
    //     switch (range[5]) {
    //         case 0: add = new BlockPos(0, k, (int) Math.signum(range[3]) * j); break;
    //         case 1: add = new BlockPos(k, (int) Math.signum(range[3]) * j, 0); break;
    //         case 2: add = new BlockPos((int) Math.signum(range[3]) * j, k, 0); break;
    //     }
        
    //     BlockPos startPos = new BlockPos(range[0], range[1], range[2]);
    //     return rotatePos(startPos.offset(add), facing);
    // }

    // private BlockPos rotatePos(BlockPos pos, Direction facing) {
    //     return switch (facing) {
    //         case NORTH -> pos;
    //         case SOUTH -> new BlockPos(-pos.getX(), pos.getY(), -pos.getZ());
    //         case WEST -> new BlockPos(-pos.getZ(), pos.getY(), pos.getX());
    //         case EAST -> new BlockPos(pos.getZ(), pos.getY(), -pos.getX());
    //         default -> pos;
    //     };
    // }

    // ==================== Client Sound Handling ====================
    @OnlyIn(Dist.CLIENT)

    private void handleNewState(byte oldState, byte newState) {
        if (oldState == newState) return;
        if (!isController()) return;
        
        DoorDecl decl = getDoorDecl();
        if (decl == null) return;
        
        if (oldState == 0 && newState == 3) { // Начинает открываться
            handleSoundTransition(decl.getOpenSoundStart(), decl.getOpenSoundLoop(), decl.getSoundLoop2());
            
        } else if (oldState == 1 && newState == 2) { // Начинает закрываться
            handleSoundTransition(decl.getCloseSoundStart(), decl.getCloseSoundLoop(), decl.getSoundLoop2());
            
        } else if (oldState == 3 && newState == 1) { // Полностью открылась
            handleSoundEnd(decl.getOpenSoundEnd());
            
        } else if (oldState == 2 && newState == 0) { // Полностью закрылась
            handleSoundEnd(decl.getCloseSoundEnd());
            
        } else {
            ClientSoundBootstrap.stopSound(level, worldPosition);
        }
    }
    @OnlyIn(Dist.CLIENT)

    private void handleSoundTransition(SoundEvent startSound, SoundEvent loopSound, SoundEvent loopSound2) {
        // 1. Разовый звук старта
        if (startSound != null) {
            ClientSoundBootstrap.playOneShotSound(level, worldPosition, startSound, getDoorDecl().getSoundVolume());
        }
        
        // 2. Первый цикл (основной)
        if (loopSound != null) {
            ClientSoundBootstrap.updateDoorSoundRaw(level, worldPosition, "loop1", true, () -> createLoopingSoundReflect(loopSound));
        }
        
        // 3. Второй цикл (дополнительный, например сирена)
        if (loopSound2 != null) {
            ClientSoundBootstrap.updateDoorSoundRaw(level, worldPosition, "loop2", true, () -> createLoopingSoundReflect(loopSound2));
        }
    }
    @OnlyIn(Dist.CLIENT)

    private void handleSoundEnd(SoundEvent endSound) {
        // Останавливаем ОБА цикла
        ClientSoundBootstrap.stopSpecificSound(level, worldPosition, "loop1");
        ClientSoundBootstrap.stopSpecificSound(level, worldPosition, "loop2");
        
        // Воспроизводим звук финиша
        if (endSound != null) {
            ClientSoundBootstrap.playOneShotSound(level, worldPosition, endSound, getDoorDecl().getSoundVolume());
        }
    }

    private Object createLoopingSoundReflect(SoundEvent sound) {
        // Клиентская loop-фабрика через звуковой мост (без рефлексии); на сервере
        // мост не установлен и сапплаер не вызывается (updateDoorSoundRaw гейтится).
        // Только common-код внутри — @OnlyIn не нужен (как в machines).
        return com.hbm_m.sound.ClientSoundBootstrap.createDoorLoop(this, sound);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && level.isClientSide) {
            ClientSoundBootstrap.stopSound(level, worldPosition);
            com.hbm_m.platform.CommonRenderHooks.onDoorRemoved(this);
        }
    }

    // ==================== NBT & Sync ====================
    
    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        if (projectileHits > 0) tag.putInt("SbwProjectileHits", projectileHits);
        tag.putByte("state", state);
        tag.putInt("openTicks", openTicks);
        tag.putLong("animStartTime", animStartTime);
        tag.putString("doorDeclId", doorDeclId);
        lockState.write(tag);
        tag.putBoolean("redstoneState", lastRedstoneState);
        modelSelection.save(tag);
        if (controllerPos != null) {
            tag.putLong("controllerPos", controllerPos.asLong());
        }
        if (!allowedClimbSides.isEmpty()) {
            int mask = 0;
            for (Direction dir : allowedClimbSides) mask |= (1 << dir.get3DDataValue());
            tag.putInt("climbSides", mask);
        }
        tag.putString("partRole", partRole.name());
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        projectileHits = tag.getInt("SbwProjectileHits");
        byte oldState = this.state; // Запоминаем старое состояние
        
        this.state = tag.getByte("state");
        this.openTicks = tag.getInt("openTicks");
        this.animStartTime = tag.getLong("animStartTime");
        if (tag.contains("lockMod")) {
            lockState.read(tag);
        } else {
            lockState.isLocked = tag.getBoolean("locked");
            lockState.lock = tag.getInt("lock");
        }
        this.lastRedstoneState = tag.getBoolean("redstoneState");

        boolean hadModelSelectionInNbt = tag.contains("modelType");
        if (hadModelSelectionInNbt) {
            this.modelSelection = DoorModelSelection.load(tag);
        } else {
            // Совместимость со старыми сохранениями
            this.modelSelection = DoorModelSelection.DEFAULT;
        }
        this.cachedModelData = null;
        
        if (tag.contains("controllerPos")) {
            this.controllerPos = BlockPos.of(tag.getLong("controllerPos"));
        }
        // BE восстановлен из NBT (загрузка мира или перенос Sable/Create) — на первом
        // серверном тике проверяем живость ссылки на контроллер (см. tickRelinkSelfHeal).
        this.pendingRelinkCheck = true;

        // The shared block entity factory used to save a vehicle door ID on unrelated doors.
        // The block owns the geometry. Only the model variant and skin come from the save.
        String declaration = getBlockState().getBlock() instanceof DoorBlock door
                ? door.getDoorDeclId() : tag.getString("doorDeclId");
        if (!declaration.isEmpty() && !declaration.equals(this.doorDeclId)) {
            this.doorDeclId = declaration;
            this.cachedDoorDecl = null;
        }
        this.cachedModelKey = null;
        
        if (tag.contains("partRole")) {
            try {
                this.partRole = PartRole.valueOf(tag.getString("partRole"));
            } catch (IllegalArgumentException e) {
                this.partRole = PartRole.DEFAULT;
            }
        }
        
        if (tag.contains("climbSides")) {
            int mask = tag.getInt("climbSides");
            allowedClimbSides.clear();
            for (Direction dir : Direction.values()) {
                if ((mask & (1 << dir.get3DDataValue())) != 0) {
                    allowedClimbSides.add(dir);
                }
            }
        }

        if (level != null && level.isClientSide) {
            initModelSelection(!hadModelSelectionInNbt);
            handleNewState(oldState, this.state);
            // Тиковая анимация: при получении движущегося состояния начинаем
            // интерполяцию с текущего openTicks (без скачка от устаревшего prev).
            if (this.state == 2 || this.state == 3) {
                this.prevOpenTicks = this.openTicks;
            }
            // Задержка: при переходе из moving (2/3) в static (0/1) - анимированная часть остаётся ещё 500ms
            if ((oldState == 2 || oldState == 3) && (this.state == 0 || this.state == 1)) {
                DoorAnimationDelayHelper.addToQueue(this, 500);
            }
        }
    }
    // Forge-only ModelData hook removed for Fabric compilation.

    /**
     * Инициализирует выбор модели на основе конфигурации.
     * Вызывается только для старых сохранений (без modelType в NBT).
     * Если hadModelSelectionInNbt=false - применить default из JSON (MODERN и т.д.).
     * Если hadModelSelectionInNbt=true - не перезаписывать: значение уже загружено из NBT
     * (в т.ч. явный выбор LEGACY, который равен DoorModelSelection.DEFAULT).
     */

    @OnlyIn(Dist.CLIENT)

    public void initModelSelection(boolean applyConfigDefault) {
        if (!applyConfigDefault) {
            return; // Значение из NBT - не перезаписывать
        }
        
        DoorModelRegistry registry = DoorModelRegistry.getInstance();
        if (registry.isInitialized()) {
            DoorModelSelection defaultSelection = registry.getDefaultSelection(doorDeclId);
            if (defaultSelection != null && !defaultSelection.equals(DoorModelSelection.DEFAULT)) {
                this.modelSelection = defaultSelection;
                this.cachedModelData = null;
                MainRegistry.LOGGER.debug("Initialized model selection for door {}: {}", 
                    doorDeclId, defaultSelection);
            }
        }
    }

    // getUpdateTag: удалён — BaseHbmBlockEntity уже делает super + writeNbtData.
    @Override
    protected void applyClientUpdate(@NotNull CompoundTag tag, @Nullable HolderLookup.Provider registries) {
        byte prevState = this.state;
        DoorModelSelection prevSelection = this.modelSelection;
        readNbtData(tag, registries);
        if (level != null && level.isClientSide) {
            boolean skinChanged = !prevSelection.equals(this.modelSelection);
            boolean visibleChange = isVisibleStateChange(prevState, this.state) || skinChanged;
            if (skinChanged) {
                this.cachedModelKey = null;
                this.cachedModelData = null;
                markRenderDirty();
                com.hbm_m.platform.CommonRenderHooks.onDoorSkinChanged(this);
            }
            if (visibleChange) {
                DoorChunkInvalidationHelper.scheduleChunkInvalidation(worldPosition);
            }
        }
    }

    //? if forge {
    @Override
    public void handleUpdateTag(CompoundTag tag) {
        super.handleUpdateTag(tag);
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection net, ClientboundBlockEntityDataPacket pkt) {
        super.onDataPacket(net, pkt);
    }
    //?}

    /** Возвращает true только при переходах DOOR_MOVING или OPEN - то, что видит игрок. */
    private static boolean isVisibleStateChange(byte oldS, byte newS) {
        boolean wasMoving = oldS == 2 || oldS == 3;
        boolean isMoving  = newS == 2 || newS == 3;
        boolean wasOpen   = oldS == 1;
        boolean isOpen    = newS == 1;
        return wasMoving != isMoving || wasOpen != isOpen;
    }

    private void syncToClient() {
        if (level != null && !level.isClientSide && level instanceof ServerLevel serverLevel) {
            // sendBlockUpdated() убрано: вызывало 3 события на клиенте за один sync -
            // ClientboundBlockUpdatePacket + broadcastBlockEntityData + явный пакет ниже.
            // Изменения BlockState (OPEN, DOOR_MOVING) отправляются через level.setBlock() в setState().
            // Изменения остальных данных (ModelData, скины) - через явный BE-пакет.
            setChanged();
            var packet = ClientboundBlockEntityDataPacket.create(this);
            // На Sable-платформе BE живёт в plot-grid (миллионы блоков от игрока) —
            // проверку дистанции делаем по спроецированной в мир позиции, иначе
            // пакет не получает никто и анимация на корабле не идёт.
            net.minecraft.world.phys.Vec3 center = com.hbm_m.compat.sable.SableCompat
                    .blockCenterInWorld(serverLevel, worldPosition);
            for (ServerPlayer player : serverLevel.players()) {
                if (player.distanceToSqr(center.x, center.y, center.z) < 64 * 64) {
                    player.connection.send(packet);
                }
            }
        }
    }
    //? if forge {
    @Override
    //?}
    public AABB getRenderBoundingBox() {
        double radius = 8.0; // Fallback
        if (level != null && level.isClientSide) {
            DoorDecl decl = getDoorDecl();
            if (decl != null) {
                radius = decl.getRenderRadius();
            }
        }
        return new AABB(worldPosition).inflate(radius);
    }

    @Override
    public void setAllowedClimbSides(java.util.Set<Direction> sides) {
        // Безопасная defensive-копия: EnumSet.copyOf бросает IAE на пустой коллекции.
        java.util.EnumSet<Direction> out = java.util.EnumSet.noneOf(Direction.class);
        if (sides != null && !sides.isEmpty()) {
            out.addAll(sides);
        }
        this.allowedClimbSides = out;
        this.setChanged();
    }

    @Override
    public java.util.Set<Direction> getAllowedClimbSides() {
        return this.allowedClimbSides;
    }
}
