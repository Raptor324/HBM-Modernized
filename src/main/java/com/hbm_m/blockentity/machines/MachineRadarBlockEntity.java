package com.hbm_m.blockentity.machines;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import api.hbm_m.entity.IRadarDetectable;
import com.hbm_m.api.energy.ItemEnergyAccess;
import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.IRadarCommandReceiver;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.capability.ModCapabilities;
import com.hbm_m.interfaces.IMultiblockController;
import com.hbm_m.inventory.menu.MachineRadarMenu;
import com.hbm_m.item.fekal_electric.ItemCreativeBattery;
import com.hbm_m.multiblock.MultiblockStructureHelper;
import com.hbm_m.multiblock.PartRole;
import com.hbm_m.sound.ModSounds;
import com.hbm_m.entity.missile.MissileBaseEntity;
import com.hbm_m.platform.PlatformHooks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import com.hbm_m.platform.StackNbt;
//? if forge {
import net.minecraftforge.common.capabilities.ForgeCapabilities;
//?}

public class MachineRadarBlockEntity extends BaseMachineBlockEntity {

    /**
     * Раскладка слотов как в {@code TileEntityMachineRadarNT} / {@code ContainerMachineRadarNT}:
     *   слоты 0..7 — линк-слоты команд (radar_linker на пусковую / designator / sat_relay);
     *   слот 0 также заряжает батарею (chargeTEFromItems(slots, 0, ...));
     *   слот 8   — radar_linker, связывающий радар с блоком Radar Screen;
     *   слот 9   — батарея (chargeTEFromItems(slots, 9, ...)).
     */
    private static final int SLOT_COUNT = 10;
    public static final int SLOT_BATTERY_PRIMARY = 0;
    public static final int SLOT_BATTERY_SECONDARY = 9;
    /** Первый линк-слот команды (всего 8: 0..7). */
    public static final int SLOT_LINK_FIRST = 0;
    public static final int SLOT_LINK_LAST = 7;
    /** Слот radar linker'а для связи с Radar Screen (порт slots[8]). */
    public static final int SLOT_SCREEN_LINKER = 8;

    // Порт значений 1.7.10 TileEntityMachineRadarNT: radarRange=1000, radarBuffer=30, radarAltitude=55.
    public static final int RADAR_RANGE = 1_000;
    public static final int RADAR_LARGE_RANGE = 3_000;
    public static final int RADAR_BUFFER = 30;
    public static final int RADAR_ALTITUDE = 55;
    /** Потребление за тик (порт {@code TileEntityMachineRadarNT.consumption} = 500). */
    public static final long ENERGY_CONSUMPTION = 500L;
    private static final long ENERGY_DRAIN_PER_TICK = ENERGY_CONSUMPTION;
    private static final int MAX_CONTACTS = 64;
    private static final int DEFAULT_MAX_PROGRESS = 200;
    private static final int SONAR_PING_INTERVAL = 80;
    /** Сканирование сущностей не должно выполняться 20 раз в секунду для огромного AABB. */
    private static final int RADAR_SCAN_INTERVAL = 5;

    /** Размер карты высот радара (200x200), как TileEntityMachineRadarNT.map. */
    public static final int MAP_DIM = 200;
    public static final int MAP_LENGTH = MAP_DIM * MAP_DIM; // 40_000
    /** Сколько пикселей карты генерируется/синхронизируется за тик (порт 1.7.10: 100 за тик). */
    static final int MAP_SLICE_SIZE = 100;
    static final int MAP_SLICES = MAP_LENGTH / MAP_SLICE_SIZE; // 400
    /** Интервал построения слайса HeightMap. Один слайс всё равно содержит 100 точек. */
    private static final int MAP_UPDATE_INTERVAL = 5;
    /** Максимум последовательных слайсов в одном сетевом пакете. */
    private static final int MAP_SYNC_MAX_SLICES = 20;
    /** На сколько тиков вперёд запускать фоновое чтение heightmap из region-файлов. */
    private static final int PREFETCH_TICKS = 8;
    /** Максимум одновременных фоновых IO-запросов на чтение region-файлов. */
    private static final int MAX_READS_IN_FLIGHT = 256;
    /** Лимит кэша сохранённых карт высот (полный радиус 1000 м ~ 15.6k чанков). */
    private static final int MAX_SAVED_CHUNK_CACHE = 16_384;
    /** Маркер для чанка, который никогда не сохранялся на диск. */
    private static final int[] NEVER_SAVED = new int[0];
    /** AABB-скан локальных сущностей (джаммеры). Игроки сканируются через
     *  serverLevel.players() на полный радиус, а ракеты — через MissileTrackBroadcaster. */
    private static final int LOCAL_SCAN_RANGE = 200;

    private int progress = 0;
    private int maxProgress = DEFAULT_MAX_PROGRESS;
    private int pingTimer = 0;
    private boolean active = false;

    /** Клиентская анимация тарелки (порт {@code TileEntityMachineRadarNT}). */
    public float prevRotation;
    public float rotation;

    public boolean scanMissiles = true;
    public boolean scanShells = true;
    public boolean scanPlayers = false;
    public boolean smartMode = true;
    public boolean redMode = true;
    /** Показывать карту высот (порт TileEntityMachineRadarNT.showMap). */
    public boolean showMap = false;
    public boolean jammed = false;

    /** Карта высот 200x200 (порт TileEntityMachineRadarNT.map). */
    public byte[] map = new byte[MAP_LENGTH];
    /** Монотонный счётчик изменений карты (для быстрого обновления текстуры в GUI и на экране). */
    public int mapRevision = 0;
    /** Кэш асинхронно прочитанных heightmap выгруженных чанков (без загрузки/генерации). */
    private final java.util.Map<Long, java.util.concurrent.CompletableFuture<int[]>> savedChunks =
            new java.util.LinkedHashMap<>(1024, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<Long, java.util.concurrent.CompletableFuture<int[]>> eldest) {
                    return size() > MAX_SAVED_CHUNK_CACHE && eldest.getValue().isDone();
                }
            };
    private final java.util.concurrent.atomic.AtomicInteger readsInFlight = new java.util.concurrent.atomic.AtomicInteger();
    /** Локальный кэш наличия джаммера (проверяется раз в 20 тиков). */
    private boolean localJammerPresent = false;
    /** Флаг отправки последнего непустого списка контактов для мгновенной очистки на клиенте. */
    private boolean hadContactsLastSync = false;
    /** Сигнатура последнего набора контактов для пропуска избыточных пакетов. */
    private long lastContactsSig = 0L;
    private boolean contactsChanged = false;
    /** Серверный флаг очистки карты (порт TileEntityMachineRadarNT.clearFlag). */
    public boolean clearFlag = false;
    /** Индекс текущего слайса карты для инкрементальной генерации/синхронизации. */
    private int mapSliceIndex = 0;
    /** Точный набор грязных слайсов для инкрементального сетевого синка (не теряет несмежные). */
    private final java.util.BitSet dirtyMapSlices = new java.util.BitSet(MAP_SLICES);
    /** Точный набор грязных слайсов для передачи связанному настенному экрану. */
    private final java.util.BitSet pendingScreenDirtySlices = new java.util.BitSet(MAP_SLICES);
    private boolean pendingScreenClear = false;
    /** Транзитный импульс очистки карты для клиентского синка (сбрасывается после отправки). */
    public boolean clearPulse = false;
    /** Флаг полной отправки карты клиенту (например, при включении showMap). */
    private boolean fullMapSyncPending = false;

    private int lastRedPower = 0;

    private final List<Entity> trackedEntities = new ArrayList<>();
    public final List<int[]> nearbyMissiles = new ArrayList<>();
    public final java.util.Map<Integer, String> contactCustomNames = new java.util.HashMap<>();

    public MachineRadarBlockEntity(BlockPos pos, BlockState state) {
        // Original: maxPower = 100_000, Annahme bis zum vollen Speicher
        super(ModBlockEntities.RADAR_BE.get(), pos, state, SLOT_COUNT, 100_000L, 100_000L, 0L);
    }

    /**
     * Базовый setEnergyStored() помечает чанк грязным при КАЖДОМ изменении энергии.
     * Радар тратит/получает энергию каждый тик — чанк становится перманентно
     * dirty, и сервер обязан сериализовать 40 КБ карты в NBT при каждом
     * автосейве/выгрузке. Точное значение заряда не обязано переживать рестарт
     * с точностью до тика, поэтому dirty-флаг взводим редко (раз в ~10 секунд)
     * или при пересечении нуля (нужен записанный флаг active на диске).
     */
    @Override
    public void setEnergyStored(long energy) {
        long clamped = Math.max(0, Math.min(getMaxEnergyStored(), energy));
        long prev = getEnergyStored();
        if (clamped == prev) {
            return;
        }
        // Пишем в protected-поле напрямую, минуя setChanged() базового сеттера.
        this.energy = clamped;
        if (prev == 0 || clamped == 0
                || (level != null && level.getGameTime() % 200L == 0L)) {
            setChanged();
        }
    }

    public boolean isLargeRadar() {
        return getBlockState().is(ModBlocks.LARGE_RADAR.get());
    }

    public int getRange() {
        return isLargeRadar() ? RADAR_LARGE_RANGE : RADAR_RANGE;
    }

    @Override
    public AABB getRenderBoundingBox() {
        if (isLargeRadar()) {
            // Порт TileEntityMachineRadarLarge.getRenderBoundingBox()
            return new AABB(
                    worldPosition.getX() - 5,
                    worldPosition.getY(),
                    worldPosition.getZ() - 5,
                    worldPosition.getX() + 6,
                    worldPosition.getY() + 10,
                    worldPosition.getZ() + 6
            );
        }
        return super.getRenderBoundingBox();
    }

    public static void tick(Level level, BlockPos pos, BlockState state, MachineRadarBlockEntity blockEntity) {
        if (level.isClientSide) {
            blockEntity.clientTick();
            return;
        }
        blockEntity.serverTick();
    }

    private void clientTick() {
        prevRotation = rotation;
        if (active || getEnergyStored() > 0) {
            rotation += 5.0F;
            if (rotation >= 360.0F) {
                rotation -= 360.0F;
                prevRotation -= 360.0F;
            }
        }
    }

    private void serverTick() {
        ensureNetworkInitialized();
        chargeFromBatterySlot(SLOT_BATTERY_SECONDARY);
        chargeFromBatterySlot(SLOT_BATTERY_PRIMARY);
        chargeFromAdjacentBlocks();

        boolean wasActive = active;
        boolean wasJammed = jammed;
        active = getEnergyStored() > 0;

        if (worldPosition.getY() < RADAR_ALTITUDE) {
            clearScanData();
            if (lastRedPower != 0) {
                lastRedPower = 0;
                notifyRedstoneNeighbors();
            }
        } else if (active) {
            if (level.getGameTime() % RADAR_SCAN_INTERVAL == 0) {
                performRadarScan();
            }

            if (level.getGameTime() % 20 == 0) {
                com.hbm_m.satellite.RayScanEvents.reportEvent(level, worldPosition, com.hbm_m.satellite.RayScanEvents.INFO_RADAR, 200);
                com.hbm_m.satellite.DetectorEvents.reportEvent(level, com.hbm_m.satellite.DetectorEvents.DURATION_MEDIUM,
                        com.hbm_m.satellite.DetectorEvents.BurstIntensity.MEDIUM, worldPosition.getX(), worldPosition.getZ());
            }
            setEnergyStored(Math.max(0L, getEnergyStored() - ENERGY_DRAIN_PER_TICK));
            active = getEnergyStored() > 0;
            if (!active) {
                clearScanData();
            }
        } else {
            clearScanData();
        }

        com.hbm_m.server.radar.RadarGuidanceRegistry.updateRadar(this);

        progress = (progress + 1) % Math.max(1, maxProgress);

        pingTimer++;
        if (getEnergyStored() > 0 && pingTimer >= SONAR_PING_INTERVAL) {
            level.playSound(null, worldPosition, ModSounds.SONAR_PING.get(), SoundSource.BLOCKS, 5.0F, 1.0F);
            pingTimer = 0;
        }

        int redPower = getRedPower();
        if (redPower != lastRedPower) {
            lastRedPower = redPower;
            notifyRedstoneNeighbors();
        }

        // Генерация карты высот (порт TileEntityMachineRadarNT.showMap-блока).
        // В оригинале 100 точек считались КАЖДЫЙ тик. Ограничиваем только частоту
        // сетевого пакета, а не сам scan, иначе на клиенте появляются редкие полосы.
        if (showMap && active) {
            generateHeightmapSlice();
        }

        // Очистка карты (clearFlag поднимается кнопкой «clear»). Импульс уходит клиентам
        // в ближайшем getUpdateTag, затем сбрасывается.
        if (clearFlag) {
            if (map == null || map.length != MAP_LENGTH) {
                map = new byte[MAP_LENGTH];
            } else {
                Arrays.fill(map, (byte) 0);
            }
            savedChunks.clear();
            mapRevision++;
            mapSliceIndex = 0;
            dirtyMapSlices.clear();
            pendingScreenDirtySlices.clear();
            pendingScreenClear = true;
            clearFlag = false;
            clearPulse = true;
            setChanged();
            sendUpdateToClient();
        }

        // Линковка к Radar Screen (раз в 5 тиков, как частота скана — без дублирования каждый тик).
        boolean scanTick = level.getGameTime() % RADAR_SCAN_INTERVAL == 0;
        if (scanTick || pendingScreenClear) {
            pushDataToRadarScreen();
        }

        // Сетевой синк: только при смене active/jammed, наличии новых слайсов карты, изменении контактов
        // или наличии живых контактов (простаивающий радар с готовой картой шлёт 0 пакетов/сек).
        boolean periodicTick = level.getGameTime() % MAP_UPDATE_INTERVAL == 0;
        boolean hasContacts = !nearbyMissiles.isEmpty();
        if (wasActive != active
                || wasJammed != jammed
                || (periodicTick && ((showMap && (!dirtyMapSlices.isEmpty() || fullMapSyncPending)) || hasContacts || hadContactsLastSync || contactsChanged))) {
            hadContactsLastSync = hasContacts;
            contactsChanged = false;
            sendUpdateToClient();
        }
    }

    /**
     * Декодирует упакованный массив Heightmap (MC 1.18+) в 256 абсолютных Y-значений.
     */
    @org.jetbrains.annotations.Nullable
    public static int[] unpackHeightmap(long[] raw, int levelHeight, int minBuildHeight) {
        if (raw == null || levelHeight <= 0) {
            return null;
        }
        int bits = net.minecraft.util.Mth.ceillog2(levelHeight + 1);
        if (bits <= 0 || bits > 32) {
            return null;
        }
        int perLong = 64 / bits;
        int expectedLongs = (256 + perLong - 1) / perLong;
        if (raw.length != expectedLongs) {
            return null;
        }
        long mask = (1L << bits) - 1L;
        int[] out = new int[256];
        for (int i = 0; i < 256; i++) {
            long val = raw[i / perLong];
            int shift = (i % perLong) * bits;
            out[i] = (int) ((val >>> shift) & mask) + minBuildHeight;
        }
        return out;
    }

    private static long packChunkKey(int cx, int cz) {
        return ((long) cx & 0xFFFFFFFFL) | (((long) cz & 0xFFFFFFFFL) << 32);
    }

    private void startSavedHeightRead(net.minecraft.server.level.ServerLevel server, int cx, int cz, long key) {
        readsInFlight.incrementAndGet();
        final int levelHeight = server.getHeight();
        final int minBuildHeight = server.getMinBuildHeight();
        try {
            java.util.concurrent.CompletableFuture<int[]> future = server.getChunkSource().chunkMap
                    .read(new net.minecraft.world.level.ChunkPos(cx, cz))
                    .thenApply(opt -> {
                        if (opt == null || opt.isEmpty()) {
                            return NEVER_SAVED;
                        }
                        CompoundTag nbt = opt.get();
                        if (!nbt.contains("Heightmaps", Tag.TAG_COMPOUND)) {
                            return NEVER_SAVED;
                        }
                        CompoundTag heightmaps = nbt.getCompound("Heightmaps");
                        long[] raw = heightmaps.getLongArray("MOTION_BLOCKING");
                        if (raw == null || raw.length == 0) {
                            raw = heightmaps.getLongArray("WORLD_SURFACE");
                        }
                        int[] unpacked = unpackHeightmap(raw, levelHeight, minBuildHeight);
                        return unpacked != null ? unpacked : NEVER_SAVED;
                    })
                    .exceptionally(ex -> NEVER_SAVED)
                    .whenComplete((h, err) -> readsInFlight.decrementAndGet());
            savedChunks.put(key, future);
        } catch (Throwable t) {
            readsInFlight.decrementAndGet();
            savedChunks.put(key, java.util.concurrent.CompletableFuture.completedFuture(NEVER_SAVED));
        }
    }

    @org.jetbrains.annotations.Nullable
    private int[] savedHeights(net.minecraft.server.level.ServerLevel server, int cx, int cz) {
        long key = packChunkKey(cx, cz);
        java.util.concurrent.CompletableFuture<int[]> read = savedChunks.get(key);
        if (read == null) {
            if (readsInFlight.get() < MAX_READS_IN_FLIGHT) {
                startSavedHeightRead(server, cx, cz, key);
            }
            return null;
        }
        if (!read.isDone()) {
            return null;
        }
        int[] heights = read.getNow(NEVER_SAVED);
        return heights.length == 256 ? heights : NEVER_SAVED;
    }

    private void prefetchHeightmapSlot(net.minecraft.server.level.ServerLevel server, int slot) {
        int range = getRange();
        int radarX = worldPosition.getX();
        int radarZ = worldPosition.getZ();
        int baseIndex = slot * MAP_SLICE_SIZE;
        long previous = Long.MIN_VALUE;

        for (int i = 0; i < MAP_SLICE_SIZE; i++) {
            int index = baseIndex + i;
            if (map[index] != 0) {
                continue;
            }
            int iX = (index % MAP_DIM) * range * 2 / MAP_DIM;
            int iZ = (index / MAP_DIM) * range * 2 / MAP_DIM;
            int x = radarX - range + iX;
            int z = radarZ - range + iZ;
            int cx = x >> 4;
            int cz = z >> 4;
            long key = packChunkKey(cx, cz);
            if (key == previous) {
                continue;
            }
            previous = key;
            if (server.hasChunk(cx, cz) || savedChunks.containsKey(key)) {
                continue;
            }
            if (readsInFlight.get() >= MAX_READS_IN_FLIGHT) {
                return;
            }
            startSavedHeightRead(server, cx, cz, key);
        }
    }

    /**
     * Инкрементальная генерация карты высот: 100 пикселей за тик.
     * Для загруженных чанков читает живую высоту поверхности.
     * Для выгруженных чанков асинхронно подгружает сохранённые heightmap из region-файлов
     * (никогда не загружает и не генерирует чанки). Никогда не генерированные чанки
     * помечаются значением 50 (чёрный цвет).
     */
    private void generateHeightmapSlice() {
        if (level == null || level.isClientSide || !(level instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
            return;
        }

        int range = getRange();
        int radarX = worldPosition.getX();
        int radarZ = worldPosition.getZ();
        int slice = mapSliceIndex;
        int baseIndex = slice * MAP_SLICE_SIZE;
        boolean sliceChanged = false;

        for (int i = 0; i < MAP_SLICE_SIZE; i++) {
            int index = baseIndex + i;
            int iX = (index % MAP_DIM) * range * 2 / MAP_DIM;
            int iZ = (index / MAP_DIM) * range * 2 / MAP_DIM;
            int x = radarX - range + iX;
            int z = radarZ - range + iZ;
            int cx = x >> 4;
            int cz = z >> 4;

            if (serverLevel.hasChunk(cx, cz)) {
                net.minecraft.world.level.chunk.LevelChunk chunk = serverLevel.getChunk(cx, cz);
                int h = chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15);
                byte next = (byte) net.minecraft.util.Mth.clamp(h, 50, 128);
                if (map[index] != next) {
                    map[index] = next;
                    sliceChanged = true;
                }
            } else if (map[index] == 0) {
                int[] heights = savedHeights(serverLevel, cx, cz);
                if (heights == null) {
                    continue;
                }
                byte next;
                if (heights == NEVER_SAVED) {
                    next = 50;
                } else {
                    int h = heights[(x & 15) + (z & 15) * 16];
                    next = (byte) net.minecraft.util.Mth.clamp(h, 50, 128);
                }
                if (map[index] != next) {
                    map[index] = next;
                    sliceChanged = true;
                }
            }
        }

        if (sliceChanged) {
            dirtyMapSlices.set(slice);
            pendingScreenDirtySlices.set(slice);
            mapRevision++;
        }
        mapSliceIndex = (slice + 1) % MAP_SLICES;
        prefetchHeightmapSlot(serverLevel, (slice + PREFETCH_TICKS) % MAP_SLICES);
    }

    /**
     * Запоминает позицию экрана, связанного через radar linker в слоте SLOT_SCREEN_LINKER.
     * Нужен для корректного разрыва связи: если линкер убран, радар должен послать
     * экрану unlink(), иначе screen.linked останется true (баг: экран продолжает
     * «смотреть живым» после удаления linker'а).
     */
    private BlockPos lastScreenLinkerPos = null;

    /**
     * Передаёт список целей на связанный Radar Screen
     * (порт {@code TileEntityMachineRadarNT.updateEntity}: slots[8]==radar_linker → screen).
     * Если radar linker убран из слота — разрывает связь с предыдущим экраном.
     */
    private void pushDataToRadarScreen() {
        if (level == null || level.isClientSide) {
            return;
        }
        BlockPos screenPos = getScreenLinkerPos();
        if (screenPos == null) {
            // Линкер убран (или никогда не было) — разорвать связь с предыдущим экраном.
            if (lastScreenLinkerPos != null) {
                // hasChunkAt обязателен: level.getBlockEntity() в 1.20.1 синхронно
                // ЗАГРУЖАЕТ чанк, в отличие от worldObj.getTileEntity() в 1.7.10.
                if (level.hasChunkAt(lastScreenLinkerPos)
                        && level.getBlockEntity(lastScreenLinkerPos)
                                instanceof MachineRadarScreenBlockEntity screen) {
                    screen.unlink();
                }
                lastScreenLinkerPos = null;
            }
            pendingScreenClear = false;
            pendingScreenDirtySlices.clear();
            return;
        }
        lastScreenLinkerPos = screenPos;
        // Экран в выгруженном чанке просто не получает данные (порт поведения
        // 1.7.10, где getTileEntity() для незагруженного чанка возвращал null).
        if (!level.hasChunkAt(screenPos)) {
            return;
        }
        BlockEntity be = level.getBlockEntity(screenPos);
        if (be instanceof MachineRadarScreenBlockEntity screen) {
            screen.receiveFromRadar(nearbyMissiles,
                    worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), getRange(),
                    showMap, map, mapRevision,
                    pendingScreenDirtySlices.isEmpty() ? null : (java.util.BitSet) pendingScreenDirtySlices.clone(),
                    pendingScreenClear);
            pendingScreenDirtySlices.clear();
            pendingScreenClear = false;
        }
    }

    /**
     * Точки подключения кабеля (порт {@code TileEntityMachineRadarNT.getConPos()} /
     * {@code TileEntityMachineRadarLarge.getConPos()}).
     */
    private BlockPos[] getConnectionPositions() {
        int offset = isLargeRadar() ? 2 : 1;
        return new BlockPos[] {
                worldPosition.offset(offset, 0, 0),
                worldPosition.offset(-offset, 0, 0),
                worldPosition.offset(0, 0, offset),
                worldPosition.offset(0, 0, -offset),
        };
    }

    private void chargeFromAdjacentBlocks() {
        if (level == null || !canReceive()) {
            return;
        }

        // 6 прямых соседей — раз в 20 тиков (probeDue, фаза размазана по позиции),
        // как и прежний ежетиковый обход, гарантирующий подзарядку буфера.
        if (probeDue(20)) {
            for (Direction dir : Direction.values()) {
                tryPullEnergyFromPos(worldPosition.relative(dir), dir.getOpposite());
                if (!canReceive()) {
                    return;
                }
            }
        }

        if (level.getGameTime() % 20 != 0) {
            return;
        }

        for (BlockPos connPos : getConnectionPositions()) {
            for (Direction dir : Direction.values()) {
                tryPullEnergyFromPos(connPos, dir);
                if (!canReceive()) {
                    return;
                }
            }
        }
    }

    private void tryPullEnergyFromPos(BlockPos sourcePos, Direction side) {
        if (level == null || !canReceive()) {
            return;
        }

        BlockEntity source = level.getBlockEntity(sourcePos);
        if (source == null) {
            return;
        }

        long needed = Math.min(getMaxEnergyStored() - getEnergyStored(), getReceiveSpeed());
        if (needed <= 0) {
            return;
        }
        final long pullLimit = needed;

        //? if forge {
        source.getCapability(ModCapabilities.HBM_ENERGY_PROVIDER, side).ifPresent(provider -> {
            if (!provider.canExtract()) {
                return;
            }
            long toPull = Math.min(pullLimit, provider.getProvideSpeed());
            long extracted = provider.extractEnergy(toPull, false);
            if (extracted > 0) {
                receiveEnergy(extracted, false);
            }
        });

        if (!canReceive()) {
            return;
        }
        long feNeeded = Math.min(getMaxEnergyStored() - getEnergyStored(), getReceiveSpeed());
        if (feNeeded <= 0) {
            return;
        }
        final int fePullLimit = (int) Math.min(Integer.MAX_VALUE, feNeeded);

        source.getCapability(ForgeCapabilities.ENERGY, side).ifPresent(fe -> {
            if (!fe.canExtract()) {
                return;
            }
            if (fePullLimit <= 0) {
                return;
            }
            int extracted = fe.extractEnergy(fePullLimit, false);
            if (extracted > 0) {
                receiveEnergy(extracted, false);
            }
        });
        //?} elif neoforge {
        /*com.hbm_m.platform.HbmCaps.get(source, com.hbm_m.platform.HbmCap.HBM_ENERGY_PROVIDER, side).ifPresent(provider -> {
            if (!provider.canExtract()) {
                return;
            }
            long toPull = Math.min(pullLimit, provider.getProvideSpeed());
            long extracted = provider.extractEnergy(toPull, false);
            if (extracted > 0) {
                receiveEnergy(extracted, false);
            }
        });

        if (!canReceive()) {
            return;
        }
        long feNeeded = Math.min(getMaxEnergyStored() - getEnergyStored(), getReceiveSpeed());
        if (feNeeded <= 0) {
            return;
        }
        final int fePullLimit = (int) Math.min(Integer.MAX_VALUE, feNeeded);

        com.hbm_m.platform.HbmCaps.get(source, com.hbm_m.platform.HbmCap.ENERGY, side).ifPresent(fe -> {
            if (!fe.canExtract()) {
                return;
            }
            if (fePullLimit <= 0) {
                return;
            }
            int extracted = fe.extractEnergy(fePullLimit, false);
            if (extracted > 0) {
                receiveEnergy(extracted, false);
            }
        });
        *///?}
    }

    private void performRadarScan() {
        if (level == null || level.isClientSide || !(level instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
            return;
        }

        nearbyMissiles.clear();
        contactCustomNames.clear();
        trackedEntities.clear();
        jammed = false;

        // Проверка джаммеров локально раз в 20 тиков вместо тяжёлого AABB-скана каждые 5 тиков.
        if (level.getGameTime() % 20L == 0L) {
            AABB area = new AABB(
                    worldPosition.getX() + 0.5D - LOCAL_SCAN_RANGE,
                    level.getMinBuildHeight(),
                    worldPosition.getZ() + 0.5D - LOCAL_SCAN_RANGE,
                    worldPosition.getX() + 0.5D + LOCAL_SCAN_RANGE,
                    level.getMaxBuildHeight() + 256.0D,
                    worldPosition.getZ() + 0.5D + LOCAL_SCAN_RANGE
            );
            localJammerPresent = false;
            List<LivingEntity> mobs = level.getEntitiesOfClass(LivingEntity.class, area,
                    e -> e.isAlive() && !(e instanceof Player));
            for (LivingEntity mob : mobs) {
                if (isJammingEntity(mob)) {
                    localJammerPresent = true;
                    break;
                }
            }
        }

        if (localJammerPresent) {
            jammed = true;
            return;
        }

        // Игроки детектятся на ПОЛНЫЙ радиус радара через список игроков измерения (O(N), без AABB).
        if (scanPlayers) {
            double cx = worldPosition.getX() + 0.5D;
            double cz = worldPosition.getZ() + 0.5D;
            int scan = getRange();
            for (net.minecraft.server.level.ServerPlayer player : serverLevel.players()) {
                if (nearbyMissiles.size() >= MAX_CONTACTS) {
                    break;
                }
                if (!player.isAlive()) {
                    continue;
                }
                if (Math.abs(player.getX() - cx) > scan || Math.abs(player.getZ() - cz) > scan) {
                    continue;
                }
                nearbyMissiles.add(createContact(player, getTargetTypeIndex(player)));
                trackedEntities.add(player);
            }
        }

        // Ракеты и артиллерийские снаряды — ТОЛЬКО через глобальный реестр
        // (порт IRadarDetectableNT — оригинал видел ракеты через глобальный реестр).
        // Реестр не привязан к загрузке чанков и работает за O(число ракет).
        scanGlobalTrackedMissiles();
        scanGlobalTrackedShells();

        long sig = nearbyMissiles.size() * 1009L;
        for (int[] c : nearbyMissiles) {
            if (c != null && c.length >= 5) {
                sig = sig * 31L + c[0] * 3L + c[1] * 5L + c[2] * 7L + c[4]
                        + (c.length >= 7 ? c[6] * 13L : 0L);
            }
        }
        if (sig != lastContactsSig) {
            lastContactsSig = sig;
            contactsChanged = true;
        }
    }

    /**
     * Сканирует глобальный реестр активных ракет (MissileTrackBroadcaster),
     * не привязанный к загрузке чанков. Добавляет ракеты в радиусе, которые
     * AABB-скан пропустил (находятся в выгруженных чанках).
     */
    private void scanGlobalTrackedMissiles() {
        if (level == null || level.isClientSide || !(level instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
            return;
        }
        if (!scanMissiles) {
            return;
        }
        // Уже детектированные ID (индекс 6 в массиве контакта) — чтобы не дублировать.
        java.util.Set<Integer> detected = new java.util.HashSet<>();
        for (int[] c : nearbyMissiles) {
            if (c != null && c.length >= 7) {
                detected.add(c[6]);
            }
        }
        double cx = worldPosition.getX() + 0.5D;
        double cz = worldPosition.getZ() + 0.5D;
        int scan = getRange();
        for (com.hbm_m.entity.missile.MissileBaseEntity missile
                : com.hbm_m.server.missile.MissileTrackBroadcaster.getActiveMissiles(serverLevel)) {
            if (nearbyMissiles.size() >= MAX_CONTACTS) {
                break;
            }
            if (missile.isRemoved()) {
                continue;
            }
            int eid = missile.getId();
            if (detected.contains(eid)) {
                continue;
            }
            if (Math.abs(missile.getX() - cx) > scan || Math.abs(missile.getZ() - cz) > scan) {
                continue;
            }
            if (missile.getY() < worldPosition.getY() + RADAR_BUFFER) {
                continue;
            }
            if (!missile.canBeSeenBy(this)) {
                continue;
            }
            int type = getTargetTypeIndex(missile);
            nearbyMissiles.add(createContact(missile, type));
            detected.add(eid);
            if (type != IRadarDetectable.RadarTargetType.MISSILE_AB.ordinal()) {
                if (smartMode) {
                    Vec3 motion = missile.getDeltaMovement();
                    if (motion.y < 0.0D) {
                        trackedEntities.add(missile);
                    }
                } else {
                    trackedEntities.add(missile);
                }
            }
        }
    }

    private void scanGlobalTrackedShells() {
        if (level == null || level.isClientSide || !(level instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
            return;
        }
        if (!scanShells) {
            return;
        }
        double cx = worldPosition.getX() + 0.5D;
        double cz = worldPosition.getZ() + 0.5D;
        int scan = getRange();
        for (Entity shell : com.hbm_m.entity.projectile.ArtilleryChunkLoader.getActiveArtillery(serverLevel)) {
            if (nearbyMissiles.size() >= MAX_CONTACTS) {
                break;
            }
            if (!(shell instanceof IRadarDetectable detectable)) {
                continue;
            }
            if (Math.abs(shell.getX() - cx) > scan || Math.abs(shell.getZ() - cz) > scan) {
                continue;
            }
            if (shell.getY() < worldPosition.getY() + RADAR_BUFFER) {
                continue;
            }
            if (!detectable.canBeSeenBy(this)) {
                continue;
            }
            int type = getTargetTypeIndex(shell);
            nearbyMissiles.add(createContact(shell, type));
            if (smartMode) {
                if (shell.getDeltaMovement().y < 0.0D) {
                    trackedEntities.add(shell);
                }
            } else {
                trackedEntities.add(shell);
            }
        }
    }

    private boolean isMissileLike(Entity entity) {
        if (entity instanceof MissileBaseEntity) {
            return true;
        }
        if (entity instanceof IRadarDetectable detectable) {
            return detectable.getTargetType() != IRadarDetectable.RadarTargetType.PLAYER;
        }
        String name = entity.getType().toString().toLowerCase(java.util.Locale.ROOT);
        return name.contains("missile")
                || name.contains("rocket")
                || name.contains("airstrike")
                || name.contains("bomb")
                || name.contains("nuke");
    }

    private boolean isJammingEntity(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        String path = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(living.getType()).getPath();
        return path.contains("digamma") || path.contains("jam");
    }

    /**
     * Порт IRadarDetectableNT.ARTY: артиллерийские/снарядные снаряды.
     * В 1.7.10 это AbstractEntityArtillery/Shell; здесь ловим по имени типа,
     * пока нет выделенного интерфейса.
     */
    private boolean isArtilleryShell(Entity entity) {
        if (entity instanceof MissileBaseEntity) {
            return false;
        }
        String name = entity.getType().toString().toLowerCase(java.util.Locale.ROOT);
        return name.contains("shell")
                || name.contains("artillery")
                || name.contains("mortar")
                || name.contains("howitzer");
    }

    private int[] createContact(Entity entity, int type) {
        return createContact(entity, type, false);
    }

    private int[] createContact(Entity entity, int type, boolean mobContact) {
        // Порт RadarEntry: добавлен entityID (индекс 6) — без него невозможен клик-перехват
        // конкретной ракеты через sendCommandEntity (1.7.10 RadarEntry.entityID).
        if (entity instanceof Player player) {
            contactCustomNames.put(entity.getId(), player.getGameProfile().getName());
        }
        return new int[] {
                (int) entity.getX(),
                (int) entity.getY(),
                (int) entity.getZ(),
                getVelocity(entity),
                type,
                mobContact ? 1 : 0,
                entity.getId()
        };
    }

    private int getVelocity(Entity entity) {
        Vec3 motion = entity.getDeltaMovement();
        return (int) (Math.sqrt(motion.x * motion.x + motion.y * motion.y + motion.z * motion.z) * 20.0D);
    }

    public boolean isGuidanceCapable() {
        return !this.isRemoved()
                && this.active
                && !this.jammed
                && this.worldPosition.getY() >= RADAR_ALTITUDE;
    }

    public boolean isLinkedToPos(BlockPos pos) {
        if (pos == null) {
            return false;
        }
        for (int slot = SLOT_LINK_FIRST; slot <= SLOT_LINK_LAST; slot++) {
            if (pos.equals(getLinkerPos(slot))) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void setRemoved() {
        com.hbm_m.server.radar.RadarGuidanceRegistry.unregister(this);
        savedChunks.clear();
        super.setRemoved();
    }

    private int getTargetTypeIndex(Entity entity) {
        if (entity instanceof IRadarDetectable detectable) {
            return detectable.getTargetType().ordinal();
        }
        if (entity instanceof Player) {
            return IRadarDetectable.RadarTargetType.PLAYER.ordinal();
        }
        return 0;
    }

    public String getTargetTypeName(int index) {
        IRadarDetectable.RadarTargetType[] values = IRadarDetectable.RadarTargetType.values();
        if (index < 0 || index >= values.length) {
            return IRadarDetectable.RadarTargetType.MISSILE_TIER0.name;
        }
        return values[index].name;
    }

    public Component getTargetTypeComponent(int index) {
        IRadarDetectable.RadarTargetType[] values = IRadarDetectable.RadarTargetType.values();
        if (index < 0 || index >= values.length) {
            return Component.translatable(IRadarDetectable.RadarTargetType.MISSILE_TIER0.translationKey);
        }
        return Component.translatable(values[index].translationKey);
    }

    public @org.jetbrains.annotations.Nullable String getContactCustomName(int entityId) {
        return contactCustomNames.get(entityId);
    }

    public long getPowerScaled(int scale) {
        if (getMaxEnergyStored() <= 0) {
            return 0;
        }
        return getEnergyStored() * scale / getMaxEnergyStored();
    }

    // Действия для GUI радара (порт GUIMachineRadarNT.receiveControl).
    // Используются UpdateRadarC2SPacket: buttonId < ACTION_OFFSET — toggles,
    // buttonId == ACTION_LAUNCH_* — команды пуска через radar linker.
    public static final int ACTION_TOGGLE_MISSILES = 0;
    public static final int ACTION_TOGGLE_SHELLS = 1;
    public static final int ACTION_TOGGLE_PLAYERS = 2;
    public static final int ACTION_TOGGLE_SMART = 3;
    public static final int ACTION_TOGGLE_RED = 4;
    /** Показать/скрыть карту высот (порт receiveControl["map"]). */
    public static final int ACTION_TOGGLE_MAP = 6;
    /** Открыть GUI слотов (порт receiveControl["gui1"] ↔ GUIMachineRadarNTSlots). */
    public static final int ACTION_OPEN_SLOTS = 5;
    /** Очистить карту высот (порт receiveControl["clear"]). */
    public static final int ACTION_CLEAR_MAP = 7;
    /** Вернуться из GUI слотов в главный экран радара. */
    public static final int ACTION_OPEN_MAIN = 8;
    public static final int ACTION_OFFSET = 10;
    public static final int ACTION_LAUNCH_AT_ENTITY = 10;
    public static final int ACTION_LAUNCH_AT_COORDS = 11;

    public void handleButtonPress(int buttonId) {
        switch (buttonId) {
            case ACTION_TOGGLE_MISSILES -> scanMissiles = !scanMissiles;
            case ACTION_TOGGLE_SHELLS -> scanShells = !scanShells;
            case ACTION_TOGGLE_PLAYERS -> scanPlayers = !scanPlayers;
            case ACTION_TOGGLE_SMART -> smartMode = !smartMode;
            case ACTION_TOGGLE_RED -> redMode = !redMode;
            case ACTION_TOGGLE_MAP -> {
                showMap = !showMap;
                dirtyMapSlices.clear();
                fullMapSyncPending = showMap;
            }
            case ACTION_CLEAR_MAP -> clearFlag = true;
            default -> {
                return;
            }
        }

        setChanged();
        sendUpdateToClient();
    }

    /**
     * Команда пуска на связанную radar linker'ом пусковую установку
     * (порт TileEntityMachineRadarNT.receiveControl: слот[8]=radar_linker → IRadarCommandReceiver).
     *
     * @param action   ACTION_LAUNCH_AT_ENTITY или ACTION_LAUNCH_AT_COORDS
     * @param targetId entityID цели (для LAUNCH_AT_ENTITY), иначе -1
     * @param x        целевые X (для LAUNCH_AT_COORDS)
     * @param z        целевые Z (для LAUNCH_AT_COORDS)
     * @return true если команда принята установкой
     */
    /**
     * Команда пуска через radar linker в одном из линк-слотов 0..7
     * (порт {@code TileEntityMachineRadarNT.receiveControl}: {@code link=id} → slots[id]).
     *
     * @param linkSlot индекс слота 0..7 (клавиши 1-8 → слоты 0-7)
     * @param action   ACTION_LAUNCH_AT_ENTITY или ACTION_LAUNCH_AT_COORDS
     * @param targetId entityID цели (для LAUNCH_AT_ENTITY), иначе -1
     * @param x        целевые X (для LAUNCH_AT_COORDS)
     * @param z        целевые Z (для LAUNCH_AT_COORDS)
     * @return true если команда принята установкой
     */
    public boolean handleLaunchCommand(int linkSlot, int action, int targetId, int x, int z) {
        return handleLaunchCommand(null, linkSlot, action, targetId, x, z);
    }

    public boolean handleLaunchCommand(@org.jetbrains.annotations.Nullable net.minecraft.world.entity.player.Player player,
                                       int linkSlot, int action, int targetId, int x, int z) {
        if (level == null || level.isClientSide) {
            return false;
        }
        if (linkSlot < SLOT_LINK_FIRST || linkSlot > SLOT_LINK_LAST) {
            return false;
        }

        // 1:1 TileEntityMachineRadarNT.receiveControl: ein Relais-Satellitenchip im Linkplatz schickt die
        // Koordinaten (y = 60) als onCoordAction an den Satelliten seiner Frequenz.
        net.minecraft.world.item.ItemStack linkStack = inventory.getStackInSlot(linkSlot);
        if (!linkStack.isEmpty() && linkStack.is(com.hbm_m.item.ModItems.SAT_RELAY.get())) {
            if (action == ACTION_LAUNCH_AT_COORDS && player != null && level instanceof net.minecraft.server.level.ServerLevel server) {
                com.hbm_m.satellite.Satellite sat = com.hbm_m.satellite.SatelliteManager.get(server)
                        .getSatFromFreq(com.hbm_m.item.ISatChip.getFreqS(linkStack));
                int y = 60; //one day I will make radars transmit Y coordinate as well and you will be butchered alhamdulila
                level.playSound(null, player.getX(), player.getY(), player.getZ(), com.hbm_m.sound.ModSounds.TOOL_TECH_BLEEP.get(),
                        SoundSource.PLAYERS, 1.0F, 1.0F);
                if (sat != null) sat.onCoordAction(server, player, x, y, z);
                return true;
            }
            return false;
        }

        BlockPos receiverPos = getLinkerPos(linkSlot);
        if (receiverPos == null) {
            return false;
        }

        BlockEntity be = level.getBlockEntity(receiverPos);
        if (!(be instanceof IRadarCommandReceiver receiver)) {
            return false;
        }

        boolean ok;
        if (action == ACTION_LAUNCH_AT_ENTITY && targetId >= 0) {
            Entity target = level.getEntity(targetId);
            if (target == null) {
                return false;
            }
            if (be instanceof LaunchPadBaseBlockEntity pad) {
                ok = pad.launchToEntity(target, this.worldPosition);
            } else {
                ok = receiver.sendCommandEntity(target);
            }
        } else if (action == ACTION_LAUNCH_AT_COORDS) {
            ok = receiver.sendCommandPosition(new BlockPos(x, worldPosition.getY(), z));
        } else {
            return false;
        }

        if (ok) {
            level.playSound(null, worldPosition, com.hbm_m.sound.ModSounds.TOOL_TECH_BLEEP.get(),
                    SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        return ok;
    }

    /**
     * Читает BlockPos из NBT radar linker'а в линк-слоте 0..7
     * (порт slots[id] == radar_linker + ItemCoordinateBase.getPosition).
     */
    @org.jetbrains.annotations.Nullable
    public BlockPos getLinkerPos(int linkSlot) {
        if (linkSlot < SLOT_LINK_FIRST || linkSlot > SLOT_LINK_LAST) {
            return null;
        }
        return readLinkerPos(inventory.getStackInSlot(linkSlot));
    }

    /**
     * Читает BlockPos Radar Screen из NBT radar linker'а в слоте SLOT_SCREEN_LINKER
     * (порт slots[8] == radar_linker → TileEntityMachineRadarScreen).
     */
    @org.jetbrains.annotations.Nullable
    public BlockPos getScreenLinkerPos() {
        return readLinkerPos(inventory.getStackInSlot(SLOT_SCREEN_LINKER));
    }

    @org.jetbrains.annotations.Nullable
    private BlockPos readLinkerPos(ItemStack linker) {
        if (linker.isEmpty()) {
            return null;
        }
        net.minecraft.nbt.CompoundTag tag = StackNbt.read(linker);
        if (tag == null || !tag.contains("xCoord")) {
            return null;
        }
        return new BlockPos(
                tag.getInt("xCoord"),
                tag.getInt("yCoord"),
                tag.getInt("zCoord"));
    }

    public int getRedPower() {
        if (trackedEntities.isEmpty()) {
            return 0;
        }

        if (redMode) {
            double maxRange = getRange() * Math.sqrt(2.0D);
            int powerOut = 0;

            for (Entity entity : trackedEntities) {
                double dx = entity.getX() - worldPosition.getX();
                double dz = entity.getZ() - worldPosition.getZ();
                double dist = Math.sqrt(dx * dx + dz * dz);

                int p = 15 - (int) Math.floor(dist / maxRange * 15.0D);
                if (p > powerOut) {
                    powerOut = p;
                }
            }

            return Math.max(0, Math.min(15, powerOut));
        }

        int powerOut = 0;
        for (Entity entity : trackedEntities) {
            int typeIndex = getTargetTypeIndex(entity);
            int levelValue;
            if (typeIndex == IRadarDetectable.RadarTargetType.DOOMSDAY.ordinal()) {
                levelValue = IRadarDetectable.RadarTargetType.MISSILE_TIER4.ordinal() + 1;
            } else if (typeIndex == IRadarDetectable.RadarTargetType.SHUTTLE.ordinal()) {
                levelValue = IRadarDetectable.RadarTargetType.MISSILE_TIER3.ordinal() + 1;
            } else {
                levelValue = typeIndex + 1;
            }
            powerOut = Math.max(powerOut, levelValue);
        }
        return Math.max(0, Math.min(15, powerOut));
    }

    private void clearScanData() {
        jammed = false;
        localJammerPresent = false;
        lastContactsSig = 0L;
        nearbyMissiles.clear();
        contactCustomNames.clear();
        trackedEntities.clear();
        com.hbm_m.server.radar.RadarGuidanceRegistry.unregister(this);
    }

    private void notifyRedstoneNeighbors() {
        if (level == null || level.isClientSide) {
            return;
        }

        BlockState state = getBlockState();
        level.updateNeighborsAt(worldPosition, state.getBlock());
        level.updateNeighbourForOutputSignal(worldPosition, state.getBlock());

        if (!isLargeRadar() || !(state.getBlock() instanceof IMultiblockController controller)) {
            return;
        }

        MultiblockStructureHelper helper = controller.getStructureHelper();
        Direction facing = state.getValue(HorizontalDirectionalBlock.FACING);

        for (BlockPos localPos : helper.getStructureMap().keySet()) {
            if (helper.resolvePartRole(localPos, controller) != PartRole.ENERGY_CONNECTOR) {
                continue;
            }
            BlockPos worldPos = helper.getRotatedPos(worldPosition, localPos, facing);
            level.updateNeighborsAt(worldPos, ModBlocks.UNIVERSAL_MACHINE_PART.get());
            level.updateNeighbourForOutputSignal(worldPos, ModBlocks.UNIVERSAL_MACHINE_PART.get());
        }
    }

    public int getProgressScaled(int scale) {
        if (maxProgress <= 0) {
            return 0;
        }
        return progress * scale / maxProgress;
    }

    public int getProgress() {
        return progress;
    }

    public int getMaxProgress() {
        return maxProgress;
    }

    public boolean isActive() {
        return active;
    }

    
    // (кастомный лёгкий getUpdateTag/handleUpdateTag ниже сохранён как есть)
    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        // Никакого snapshot.copy()/merge: в 1.20.1 chunk NBT собирается на главном
        // потоке, а побайтная запись уже уходит в IOWorker. Глубокое копирование
        // 40 КБ дерева и побайтный merge обратно — чистый расход главного потока.
        super.writeNbtData(tag, registries);
        tag.putInt("progress", progress);
        tag.putInt("max_progress", maxProgress);
        tag.putBoolean("active", active);
        tag.putBoolean("scan_missiles", scanMissiles);
        tag.putBoolean("scan_shells", scanShells);
        tag.putBoolean("scan_players", scanPlayers);
        // Позиция экрана, связанного через radar linker (для разрыва связи при удалении линкера).
        if (lastScreenLinkerPos != null) {
            tag.putInt("lastScreenX", lastScreenLinkerPos.getX());
            tag.putInt("lastScreenY", lastScreenLinkerPos.getY());
            tag.putInt("lastScreenZ", lastScreenLinkerPos.getZ());
        }
        tag.putBoolean("smart_mode", smartMode);
        tag.putBoolean("red_mode", redMode);
        tag.putBoolean("show_map", showMap);
        tag.putBoolean("jammed", jammed);
        // Карта высот сохраняется на диск целиком (порт nbt.setByteArray("map", map)).
        // В сетевой пакет (getUpdateTag) попадает только инкрементальный слайс.
        // Одного copyOf массива достаточно, чтобы не отдать живой массив.
        if (map == null || map.length != MAP_LENGTH) {
            map = new byte[MAP_LENGTH];
        }
        tag.putByteArray("map", Arrays.copyOf(map, MAP_LENGTH));
        // rotation/prevRotation НЕ сохраняем: это чисто клиентское состояние анимации.

        ListTag contacts = new ListTag();
        for (int[] entry : nearbyMissiles) {
            if (entry == null || entry.length < 5) {
                continue;
            }
            CompoundTag contactTag = new CompoundTag();
            contactTag.putInt("x", entry[0]);
            contactTag.putInt("y", entry[1]);
            contactTag.putInt("z", entry[2]);
            contactTag.putInt("v", entry[3]);
            contactTag.putInt("t", entry[4]);
            contactTag.putInt("m", entry.length >= 6 ? entry[5] : 0);
            int eid = entry.length >= 7 ? entry[6] : -1;
            contactTag.putInt("eid", eid);
            String customName = contactCustomNames.get(eid);
            if (customName != null && !customName.isEmpty()) {
                contactTag.putString("name", customName);
            }
            contacts.add(contactTag);
        }
        tag.put("contacts", contacts);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        setEnergyCapacity(100_000L); // alte Welten: frueher 250000

        progress = tag.getInt("progress");
        maxProgress = tag.getInt("max_progress");
        if (maxProgress <= 0) {
            maxProgress = DEFAULT_MAX_PROGRESS;
        }
        active = tag.getBoolean("active");
        scanMissiles = !tag.contains("scan_missiles") || tag.getBoolean("scan_missiles");
        scanShells = !tag.contains("scan_shells") || tag.getBoolean("scan_shells");
        scanPlayers = tag.getBoolean("scan_players");
        if (tag.contains("lastScreenX")) {
            lastScreenLinkerPos = new BlockPos(
                    tag.getInt("lastScreenX"),
                    tag.getInt("lastScreenY"),
                    tag.getInt("lastScreenZ"));
        }
        smartMode = tag.getBoolean("smart_mode");
        redMode = tag.getBoolean("red_mode");
        showMap = tag.getBoolean("show_map");
        jammed = tag.getBoolean("jammed");

        // Полная карта с диска
        if (tag.contains("map")) {
            byte[] saved = tag.getByteArray("map");
            if (saved != null && saved.length == MAP_LENGTH) {
                if (map == null || map.length != MAP_LENGTH) {
                    map = new byte[MAP_LENGTH];
                }
                map = saved.clone();
                mapRevision++;
            }
        }
        
        // Синхронизация слайсов карты по сети (поддержка пакетов обоих версий)
        if (tag.contains("mapSlices")) {
            int start = tag.getInt("mapSliceStart");
            byte[] slices = tag.getByteArray("mapSlices");
            int count = Math.min(tag.getInt("mapSliceCount"), slices.length / MAP_SLICE_SIZE);
            if (start >= 0 && start < MAP_SLICES && count > 0) {
                if (map == null || map.length != MAP_LENGTH) {
                    map = new byte[MAP_LENGTH];
                }
                for (int i = 0; i < count; i++) {
                    int slice = (start + i) % MAP_SLICES;
                    System.arraycopy(slices, i * MAP_SLICE_SIZE, map, slice * MAP_SLICE_SIZE, MAP_SLICE_SIZE);
                }
                mapRevision++;
            }
        } else if (tag.contains("mapSliceIdx")) {
            int idx = tag.getInt("mapSliceIdx");
            byte[] slice = tag.getByteArray("mapSlice");
            if (slice != null && idx >= 0 && idx * MAP_SLICE_SIZE + slice.length <= MAP_LENGTH) {
                if (map == null || map.length != MAP_LENGTH) {
                    map = new byte[MAP_LENGTH];
                }
                System.arraycopy(slice, 0, map, idx * MAP_SLICE_SIZE, slice.length);
                mapRevision++;
            }
        }

        if (tag.getBoolean("mapClear")) {
            if (map == null || map.length != MAP_LENGTH) {
                map = new byte[MAP_LENGTH];
            } else {
                Arrays.fill(map, (byte) 0);
            }
            mapRevision++;
        }

        nearbyMissiles.clear();
        contactCustomNames.clear();
        ListTag contacts = tag.getList("contacts", Tag.TAG_COMPOUND);
        for (int i = 0; i < contacts.size(); i++) {
            CompoundTag contactTag = contacts.getCompound(i);
            int eid = contactTag.getInt("eid");
            if (contactTag.contains("name")) {
                contactCustomNames.put(eid, contactTag.getString("name"));
            }
            nearbyMissiles.add(new int[] {
                    contactTag.getInt("x"),
                    contactTag.getInt("y"),
                    contactTag.getInt("z"),
                    contactTag.getInt("v"),
                    contactTag.getInt("t"),
                    contactTag.getInt("m"),
                    eid
            });
        }
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.hbm_m.radar");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    /**
     * Лёгкий сетевой синк: без инвентаря и полной карты (40 КБ).
     * Карта — несколько последовательных инкрементальных слайсов по 100 байт.
     */
    private void writeBaseSyncFields(CompoundTag tag) {
        tag.putLong("energy", getEnergyStored());
        tag.putBoolean("active", active);
        tag.putBoolean("scan_missiles", scanMissiles);
        tag.putBoolean("scan_shells", scanShells);
        tag.putBoolean("scan_players", scanPlayers);
        tag.putBoolean("smart_mode", smartMode);
        tag.putBoolean("red_mode", redMode);
        tag.putBoolean("show_map", showMap);
        tag.putBoolean("jammed", jammed);

        ListTag contacts = new ListTag();
        for (int[] entry : nearbyMissiles) {
            if (entry == null || entry.length < 5) {
                continue;
            }
            CompoundTag contactTag = new CompoundTag();
            contactTag.putInt("x", entry[0]);
            contactTag.putInt("y", entry[1]);
            contactTag.putInt("z", entry[2]);
            contactTag.putInt("v", entry[3]);
            contactTag.putInt("t", entry[4]);
            contactTag.putInt("m", entry.length >= 6 ? entry[5] : 0);
            int eid = entry.length >= 7 ? entry[6] : -1;
            contactTag.putInt("eid", eid);
            String customName = contactCustomNames.get(eid);
            if (customName != null && !customName.isEmpty()) {
                contactTag.putString("name", customName);
            }
            contacts.add(contactTag);
        }
        tag.put("contacts", contacts);
    }

    /**
     * Загрузка чанка (вызывается из {@code BaseHbmBlockEntity.getUpdateTag}):
     * отдаёт полную карту новым игрокам, не сбрасывая инкрементальную очередь слайсов.
     */
    @Override
    protected void writeClientSyncTag(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        writeBaseSyncFields(tag);
        if (showMap && map != null && map.length == MAP_LENGTH) {
            tag.putByteArray("map", Arrays.copyOf(map, MAP_LENGTH));
        }
    }

    private CompoundTag buildIncrementalSyncTag() {
        CompoundTag tag = new CompoundTag();
        writeBaseSyncFields(tag);
        if (clearPulse) {
            tag.putBoolean("mapClear", true);
            clearPulse = false;
            fullMapSyncPending = false;
        } else if (fullMapSyncPending && showMap && map != null && map.length == MAP_LENGTH) {
            tag.putByteArray("map", Arrays.copyOf(map, MAP_LENGTH));
            fullMapSyncPending = false;
            dirtyMapSlices.clear();
        } else if (showMap && level != null && !level.isClientSide && !dirtyMapSlices.isEmpty() && map != null) {
            int count = Math.min(dirtyMapSlices.cardinality(), MAP_SYNC_MAX_SLICES);
            int[] indices = new int[count];
            byte[] slices = new byte[count * MAP_SLICE_SIZE];
            int idx = 0;
            for (int s = dirtyMapSlices.nextSetBit(0); s >= 0 && idx < count; s = dirtyMapSlices.nextSetBit(s + 1)) {
                indices[idx] = s;
                System.arraycopy(map, s * MAP_SLICE_SIZE, slices, idx * MAP_SLICE_SIZE, MAP_SLICE_SIZE);
                dirtyMapSlices.clear(s);
                idx++;
            }
            tag.putIntArray("mapDirtyIdx", indices);
            tag.putByteArray("mapSlices", slices);
        }
        return tag;
    }

    //? if < 1.21.1 {
    @Override
    public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(
                this, be -> ((MachineRadarBlockEntity) be).buildIncrementalSyncTag());
    }
    //?} else {
    /*@Override
    public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(
                this, (be, reg) -> ((MachineRadarBlockEntity) be).buildIncrementalSyncTag());
    }
    *///?}

    /**
     * Общий клиентский обработчик для Forge (<1.21.1) и NeoForge (>=1.21.1).
     * Намеренно НЕ вызывает {@code super.readNbtData}, чтобы частичные пакеты
     * синхронизации никогда не обнуляли клиентский инвентарь.
     */
    @Override
    protected void applyClientUpdate(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        if (tag.contains("energy")) {
            setEnergyStored(tag.getLong("energy"));
        }
        if (tag.contains("active")) active = tag.getBoolean("active");
        if (tag.contains("scan_missiles")) scanMissiles = tag.getBoolean("scan_missiles");
        if (tag.contains("scan_shells")) scanShells = tag.getBoolean("scan_shells");
        if (tag.contains("scan_players")) scanPlayers = tag.getBoolean("scan_players");
        if (tag.contains("smart_mode")) smartMode = tag.getBoolean("smart_mode");
        if (tag.contains("red_mode")) redMode = tag.getBoolean("red_mode");
        if (tag.contains("show_map")) showMap = tag.getBoolean("show_map");
        if (tag.contains("jammed")) jammed = tag.getBoolean("jammed");

        if (tag.contains("contacts")) {
            nearbyMissiles.clear();
            contactCustomNames.clear();
            ListTag contacts = tag.getList("contacts", Tag.TAG_COMPOUND);
            for (int i = 0; i < contacts.size(); i++) {
                CompoundTag ct = contacts.getCompound(i);
                int eid = ct.getInt("eid");
                if (ct.contains("name")) {
                    contactCustomNames.put(eid, ct.getString("name"));
                }
                nearbyMissiles.add(new int[] {
                        ct.getInt("x"), ct.getInt("y"), ct.getInt("z"),
                        ct.getInt("v"), ct.getInt("t"), ct.getInt("m"), eid
                });
            }
        }

        if (tag.getBoolean("mapClear")) {
            if (map == null || map.length != MAP_LENGTH) {
                map = new byte[MAP_LENGTH];
            } else {
                Arrays.fill(map, (byte) 0);
            }
            mapRevision++;
        } else if (tag.contains("map", Tag.TAG_BYTE_ARRAY)) {
            byte[] fullMap = tag.getByteArray("map");
            if (fullMap != null && fullMap.length == MAP_LENGTH) {
                if (map == null || map.length != MAP_LENGTH) {
                    map = new byte[MAP_LENGTH];
                }
                System.arraycopy(fullMap, 0, map, 0, MAP_LENGTH);
                mapRevision++;
            }
        } else if (tag.contains("mapDirtyIdx") && tag.contains("mapSlices")) {
            int[] indices = tag.getIntArray("mapDirtyIdx");
            byte[] slices = tag.getByteArray("mapSlices");
            int count = Math.min(indices.length, slices.length / MAP_SLICE_SIZE);
            if (count > 0) {
                if (map == null || map.length != MAP_LENGTH) {
                    map = new byte[MAP_LENGTH];
                }
                for (int i = 0; i < count; i++) {
                    int s = indices[i];
                    if (s >= 0 && s < MAP_SLICES) {
                        System.arraycopy(slices, i * MAP_SLICE_SIZE, map, s * MAP_SLICE_SIZE, MAP_SLICE_SIZE);
                    }
                }
                mapRevision++;
            }
        } else if (tag.contains("mapSlices")) {
            int start = tag.getInt("mapSliceStart");
            byte[] slices = tag.getByteArray("mapSlices");
            int count = Math.min(tag.getInt("mapSliceCount"), slices.length / MAP_SLICE_SIZE);
            if (start >= 0 && start < MAP_SLICES && count > 0) {
                if (map == null || map.length != MAP_LENGTH) {
                    map = new byte[MAP_LENGTH];
                }
                for (int i = 0; i < count; i++) {
                    int slice = (start + i) % MAP_SLICES;
                    System.arraycopy(slices, i * MAP_SLICE_SIZE, map, slice * MAP_SLICE_SIZE, MAP_SLICE_SIZE);
                }
                mapRevision++;
            }
        } else if (tag.contains("mapSliceIdx")) {
            int idx = tag.getInt("mapSliceIdx");
            byte[] slice = tag.getByteArray("mapSlice");
            if (slice != null && idx >= 0) {
                int from = idx * MAP_SLICE_SIZE;
                if (from + slice.length <= MAP_LENGTH) {
                    if (map == null || map.length != MAP_LENGTH) {
                        map = new byte[MAP_LENGTH];
                    }
                    System.arraycopy(slice, 0, map, from, slice.length);
                    mapRevision++;
                }
            }
        }
    }

    /** Публичная обёртка над {@link #isItemValidForSlot} для слотов меню. */
    public boolean canPlaceItemInSlot(int slot, ItemStack stack) {
        return isItemValidForSlot(slot, stack);
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        // Слот 8 — radar linker для связи с Radar Screen (порт slots[8] == radar_linker).
        if (slot == SLOT_SCREEN_LINKER) {
            return stack.getItem() instanceof com.hbm_m.item.tool.ItemRadarLinker;
        }
        // Слот 9 — только батарея.
        if (slot == SLOT_BATTERY_SECONDARY) {
            return isBattery(stack);
        }
        // Слоты 0..7 — линк-слоты: radar_linker, designator/sat_relay ИЛИ батарея
        // (слот 0 двойной: батарея + линк, как chargeTEFromItems(slots, 0, ...) в 1.7.10).
        if (slot >= SLOT_LINK_FIRST && slot <= SLOT_LINK_LAST) {
            return stack.getItem() instanceof com.hbm_m.item.tool.ItemRadarLinker
                    || stack.getItem() instanceof com.hbm_m.api.item.IDesignatorItem
                    || stack.is(com.hbm_m.item.ModItems.SAT_RELAY.get())
                    || isBattery(stack);
        }
        return false;
    }

    private boolean isBattery(ItemStack stack) {
        if (stack.getItem() instanceof ItemCreativeBattery) {
            return true;
        }
        if (ItemEnergyAccess.getHbmProvider(stack).isPresent()) {
            return true;
        }
        //? if forge {
        return com.hbm_m.api.energy.ItemEnergyAccess.getForgeEnergy(stack).isPresent();
        //?}
        //? if neoforge {
        /*return stack.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.ITEM) != null;
        *///?}
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return MachineRadarMenu.create(id, inventory, this);
    }

    // Большой радар (MachineLargeRadarBlock) регистрировал ENERGY-части структуры;
    // обычный радар узлов частей не создавал. Ядро подписывается базовым классом.
    @Override
    protected BlockPos[] getExtraEnergyPorts() {
        if (level == null || level.isClientSide) return new BlockPos[0];
        if (!(getBlockState().getBlock() instanceof com.hbm_m.block.machines.MachineLargeRadarBlock block)) {
            return new BlockPos[0];
        }
        var helper = block.getStructureHelper();
        Direction facing = getBlockState().getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);

        java.util.List<BlockPos> ports = new java.util.ArrayList<>();
        for (BlockPos localPos : helper.getStructureMap().keySet()) {
            if (block.getPartRole(localPos).canReceiveEnergy()) {
                ports.add(helper.getRotatedPos(worldPosition, localPos, facing));
            }
        }
        return ports.toArray(new BlockPos[0]);
    }}
