package com.hbm_m.blockentity.machines;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;

import javax.annotation.Nullable;

import com.hbm_m.blockentity.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Порт {@code TileEntityMachineRadarScreen} из 1.7.10 с поддержкой карты высот.
 *
 * <p>Дисковое сохранение ({@link #writeNbtData}), загрузка чанка
 * ({@link #writeClientSyncTag}) и инкрементальная рассылка ({@link #getUpdatePacket})
 * разделены: 40 КБ {@code height_map} сохраняются только на диск, при загрузке
 * чанка клиент получает {@code mapFull} без сброса очереди, а в живых обновлениях
 * уходят только реально изменившиеся слайсы ({@code mapDirtyIdx} + {@code mapSlices})
 * либо {@code mapClear}.
 */
public class MachineRadarScreenBlockEntity extends com.hbm_m.blockentity.BaseHbmBlockEntity {

    private static final int MAP_SYNC_MAX_SLICES = 10;
    private boolean fullMapSyncPending = false;
    private boolean clearPulse = false;
    private final BitSet dirtySlices = new BitSet(MachineRadarBlockEntity.MAP_SLICES);
    private int lastSyncedRadarMapRevision = -1;

    public final List<int[]> entries = new ArrayList<>();
    public int refX;
    public int refY;
    public int refZ;
    public int range;
    public boolean linked;
    /** Режим HeightMap, переданный от связанного радара. */
    public boolean showMap;
    /** Карта высот экрана; пустые ячейки остаются прозрачными на клиенте. */
    public byte[] heightMap = new byte[MachineRadarBlockEntity.MAP_LENGTH];
    /** Монотонный счётчик обновлений карты на клиенте/сервере для кэша текстуры. */
    public int mapRevision = 0;

    public MachineRadarScreenBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RADAR_SCREEN_BE.get(), pos, state);
    }

    public boolean receiveFromRadar(List<int[]> sourceEntries, int refX, int refY, int refZ, int range,
                                    boolean showMap, byte[] sourceMap) {
        return receiveFromRadar(sourceEntries, refX, refY, refZ, range, showMap, sourceMap,
                this.lastSyncedRadarMapRevision + 1, null, false);
    }

    public boolean receiveFromRadar(List<int[]> sourceEntries, int refX, int refY, int refZ, int range,
                                    boolean showMap, byte[] sourceMap, int radarMapRevision) {
        return receiveFromRadar(sourceEntries, refX, refY, refZ, range, showMap, sourceMap,
                radarMapRevision, null, false);
    }

    /**
     * Вызывается радаром серверно (раз в 5 тиков): принимает список целей,
     * координаты источника, карту высот и точный набор грязных слайсов.
     */
    public boolean receiveFromRadar(List<int[]> sourceEntries, int refX, int refY, int refZ, int range,
                                    boolean showMap, byte[] sourceMap, int radarMapRevision,
                                    @Nullable BitSet radarDirtySlices, boolean radarCleared) {
        if (level == null || level.isClientSide) {
            return false;
        }

        List<int[]> canon = new ArrayList<>(sourceEntries.size());
        for (int[] e : sourceEntries) {
            if (e != null && e.length >= 5) {
                canon.add(e);
            }
        }
        canon.sort((a, b) -> Integer.compare(a.length >= 7 ? a[6] : -1, b.length >= 7 ? b[6] : -1));

        boolean targetsChanged = canon.size() != this.entries.size();
        if (!targetsChanged) {
            long oldSig = 0, newSig = 0;
            for (int i = 0; i < canon.size(); i++) {
                int[] ne = canon.get(i);
                int[] oe = this.entries.get(i);
                newSig += ne[0] * 31L + ne[1] * 37L + ne[2] * 41L + ne[3] * 43L + ne[4]
                        + (ne.length >= 7 ? ne[6] * 47L : 0);
                oldSig += oe[0] * 31L + oe[1] * 37L + oe[2] * 41L + oe[3] * 43L + oe[4]
                        + (oe.length >= 7 ? oe[6] * 47L : 0);
            }
            targetsChanged = oldSig != newSig;
        }

        if (targetsChanged) {
            this.entries.clear();
            for (int[] e : canon) {
                this.entries.add(e.clone());
            }
        }

        boolean radarRelinked = this.refX != refX
                || this.refY != refY
                || this.refZ != refZ
                || this.range != range;
        boolean persistedChanged = !this.linked || radarRelinked;
        this.refX = refX;
        this.refY = refY;
        this.refZ = refZ;
        this.range = range;
        this.linked = true;

        boolean mapModeChanged = this.showMap != showMap;
        this.showMap = showMap;
        if (mapModeChanged) {
            persistedChanged = true;
        }

        boolean mapDataChanged = false;
        if (heightMap == null || heightMap.length != MachineRadarBlockEntity.MAP_LENGTH) {
            heightMap = new byte[MachineRadarBlockEntity.MAP_LENGTH];
        }

        if (radarCleared) {
            Arrays.fill(heightMap, (byte) 0);
            dirtySlices.clear();
            fullMapSyncPending = false;
            clearPulse = true;
            lastSyncedRadarMapRevision = radarMapRevision;
            mapDataChanged = true;
            mapRevision++;
        } else if (showMap && sourceMap != null && sourceMap.length >= MachineRadarBlockEntity.MAP_LENGTH) {
            if (mapModeChanged || radarRelinked) {
                System.arraycopy(sourceMap, 0, heightMap, 0, MachineRadarBlockEntity.MAP_LENGTH);
                dirtySlices.clear();
                fullMapSyncPending = true;
                lastSyncedRadarMapRevision = radarMapRevision;
                mapDataChanged = true;
                mapRevision++;
            } else if (radarDirtySlices != null && !radarDirtySlices.isEmpty()) {
                for (int s = radarDirtySlices.nextSetBit(0); s >= 0 && s < MachineRadarBlockEntity.MAP_SLICES;
                        s = radarDirtySlices.nextSetBit(s + 1)) {
                    int off = s * MachineRadarBlockEntity.MAP_SLICE_SIZE;
                    System.arraycopy(sourceMap, off, heightMap, off, MachineRadarBlockEntity.MAP_SLICE_SIZE);
                    dirtySlices.set(s);
                }
                lastSyncedRadarMapRevision = radarMapRevision;
                mapDataChanged = true;
                mapRevision++;
            } else if (radarMapRevision != lastSyncedRadarMapRevision) {
                System.arraycopy(sourceMap, 0, heightMap, 0, MachineRadarBlockEntity.MAP_LENGTH);
                dirtySlices.clear();
                fullMapSyncPending = true;
                lastSyncedRadarMapRevision = radarMapRevision;
                mapDataChanged = true;
                mapRevision++;
            }
        } else if (!showMap && mapModeChanged) {
            Arrays.fill(heightMap, (byte) 0);
            dirtySlices.clear();
            fullMapSyncPending = false;
            clearPulse = true;
            lastSyncedRadarMapRevision = -1;
            mapRevision++;
        }

        if (persistedChanged) {
            setChanged();
        }

        if (!isRemoved() && (targetsChanged || mapModeChanged || mapDataChanged || persistedChanged)) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
        return targetsChanged;
    }

    /**
     * Лёгкий сторож разрыва связи: раз в 20 тиков проверяет, что связанный радар
     * всё ещё существует и указывает на этот экран.
     */
    public static void tick(Level level, BlockPos pos, BlockState state, MachineRadarScreenBlockEntity screen) {
        if (level.isClientSide || level.getGameTime() % 20L != 0L) {
            return;
        }
        if (!screen.linked && screen.refX == 0 && screen.refY == 0 && screen.refZ == 0) {
            return;
        }
        BlockPos radarPos = new BlockPos(screen.refX, screen.refY, screen.refZ);
        if (!level.hasChunkAt(radarPos)) {
            return;
        }
        BlockEntity source = level.getBlockEntity(radarPos);
        if (!(source instanceof MachineRadarBlockEntity radar)
                || !pos.equals(radar.getScreenLinkerPos())) {
            screen.unlink();
        }
    }

    /** Разрыв связи с радаром-источником. */
    public void unlink() {
        if (level == null || level.isClientSide) {
            return;
        }
        if (!this.linked && this.entries.isEmpty() && !this.showMap) {
            return;
        }
        this.linked = false;
        this.entries.clear();
        this.range = 0;
        this.refX = 0;
        this.refY = 0;
        this.refZ = 0;
        this.showMap = false;
        this.lastSyncedRadarMapRevision = -1;
        this.dirtySlices.clear();
        this.fullMapSyncPending = false;
        this.clearPulse = true;
        if (heightMap != null) {
            Arrays.fill(heightMap, (byte) 0);
        }
        this.mapRevision++;
        setChanged();
        if (!isRemoved()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    /** Дисковая сериализация (включает полную карту высот). */
    @Override
    protected void writeNbtData(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putBoolean("linked", linked);
        tag.putInt("refX", refX);
        tag.putInt("refY", refY);
        tag.putInt("refZ", refZ);
        tag.putInt("range", range);
        tag.putBoolean("show_map", showMap);
        tag.putInt("count", entries.size());
        for (int i = 0; i < entries.size(); i++) {
            tag.putIntArray("e" + i, entries.get(i));
        }
        if (heightMap != null && heightMap.length == MachineRadarBlockEntity.MAP_LENGTH) {
            tag.putByteArray("height_map", Arrays.copyOf(heightMap, MachineRadarBlockEntity.MAP_LENGTH));
        }
    }

    private void writeBaseSyncFields(CompoundTag tag) {
        tag.putBoolean("linked", linked);
        tag.putInt("refX", refX);
        tag.putInt("refY", refY);
        tag.putInt("refZ", refZ);
        tag.putInt("range", range);
        tag.putBoolean("show_map", showMap);
        tag.putInt("count", entries.size());
        for (int i = 0; i < entries.size(); i++) {
            tag.putIntArray("e" + i, entries.get(i));
        }
    }

    /**
     * Загрузка чанка (вызывается из {@code BaseHbmBlockEntity.getUpdateTag}):
     * отдаёт полную карту новым игрокам, не сбрасывая инкрементальную очередь.
     * Поле {@code height_map} не включается в сетевой пакет.
     */
    @Override
    protected void writeClientSyncTag(CompoundTag tag, HolderLookup.Provider registries) {
        writeBaseSyncFields(tag);
        if (showMap && heightMap != null && heightMap.length == MachineRadarBlockEntity.MAP_LENGTH) {
            tag.putByteArray("mapFull", Arrays.copyOf(heightMap, MachineRadarBlockEntity.MAP_LENGTH));
        }
    }

    private CompoundTag buildIncrementalSyncTag() {
        CompoundTag tag = new CompoundTag();
        writeBaseSyncFields(tag);
        if (clearPulse) {
            tag.putBoolean("mapClear", true);
            clearPulse = false;
        } else if (showMap && heightMap != null && heightMap.length == MachineRadarBlockEntity.MAP_LENGTH) {
            if (fullMapSyncPending) {
                tag.putByteArray("mapFull", Arrays.copyOf(heightMap, MachineRadarBlockEntity.MAP_LENGTH));
                fullMapSyncPending = false;
                dirtySlices.clear();
            } else if (!dirtySlices.isEmpty()) {
                int count = Math.min(dirtySlices.cardinality(), MAP_SYNC_MAX_SLICES);
                int[] indices = new int[count];
                byte[] slices = new byte[count * MachineRadarBlockEntity.MAP_SLICE_SIZE];
                int idx = 0;
                for (int s = dirtySlices.nextSetBit(0); s >= 0 && idx < count; s = dirtySlices.nextSetBit(s + 1)) {
                    indices[idx] = s;
                    System.arraycopy(heightMap, s * MachineRadarBlockEntity.MAP_SLICE_SIZE,
                            slices, idx * MachineRadarBlockEntity.MAP_SLICE_SIZE,
                            MachineRadarBlockEntity.MAP_SLICE_SIZE);
                    dirtySlices.clear(s);
                    idx++;
                }
                tag.putIntArray("mapDirtyIdx", indices);
                tag.putByteArray("mapSlices", slices);
            }
        }
        return tag;
    }

    //? if < 1.21.1 {
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(
                this, be -> ((MachineRadarScreenBlockEntity) be).buildIncrementalSyncTag());
    }
    //?} else {
    /*@Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(
                this, (be, reg) -> ((MachineRadarScreenBlockEntity) be).buildIncrementalSyncTag());
    }
    *///?}

    @Override
    protected void applyClientUpdate(CompoundTag tag, HolderLookup.Provider registries) {
        readNbtData(tag, registries);
    }

    @Override
    protected void readNbtData(CompoundTag tag, HolderLookup.Provider registries) {
        linked = tag.getBoolean("linked");
        refX = tag.getInt("refX");
        refY = tag.getInt("refY");
        refZ = tag.getInt("refZ");
        range = tag.getInt("range");
        boolean prevShowMap = showMap;
        showMap = tag.getBoolean("show_map");
        if (tag.getBoolean("mapClear")) {
            if (heightMap == null || heightMap.length != MachineRadarBlockEntity.MAP_LENGTH) {
                heightMap = new byte[MachineRadarBlockEntity.MAP_LENGTH];
            } else {
                Arrays.fill(heightMap, (byte) 0);
            }
            mapRevision++;
        } else if (tag.contains("mapFull")) {
            byte[] fullMap = tag.getByteArray("mapFull");
            if (fullMap.length == MachineRadarBlockEntity.MAP_LENGTH) {
                if (heightMap == null || heightMap.length != MachineRadarBlockEntity.MAP_LENGTH) {
                    heightMap = new byte[MachineRadarBlockEntity.MAP_LENGTH];
                }
                System.arraycopy(fullMap, 0, heightMap, 0, MachineRadarBlockEntity.MAP_LENGTH);
                mapRevision++;
            }
        } else if (tag.contains("mapDirtyIdx") && tag.contains("mapSlices")) {
            int[] indices = tag.getIntArray("mapDirtyIdx");
            byte[] slices = tag.getByteArray("mapSlices");
            int count = Math.min(indices.length, slices.length / MachineRadarBlockEntity.MAP_SLICE_SIZE);
            if (count > 0) {
                if (heightMap == null || heightMap.length != MachineRadarBlockEntity.MAP_LENGTH) {
                    heightMap = new byte[MachineRadarBlockEntity.MAP_LENGTH];
                }
                for (int i = 0; i < count; i++) {
                    int s = indices[i];
                    if (s >= 0 && s < MachineRadarBlockEntity.MAP_SLICES) {
                        System.arraycopy(slices, i * MachineRadarBlockEntity.MAP_SLICE_SIZE,
                                heightMap, s * MachineRadarBlockEntity.MAP_SLICE_SIZE,
                                MachineRadarBlockEntity.MAP_SLICE_SIZE);
                    }
                }
                mapRevision++;
            }
        } else if (tag.contains("mapSlices")) {
            byte[] slices = tag.getByteArray("mapSlices");
            int start = tag.getInt("mapSliceStart");
            int count = Math.min(tag.getInt("mapSliceCount"),
                    slices.length / MachineRadarBlockEntity.MAP_SLICE_SIZE);
            if (start >= 0 && start < MachineRadarBlockEntity.MAP_SLICES && count > 0) {
                if (heightMap == null || heightMap.length != MachineRadarBlockEntity.MAP_LENGTH) {
                    heightMap = new byte[MachineRadarBlockEntity.MAP_LENGTH];
                }
                for (int i = 0; i < count; i++) {
                    int slice = (start + i) % MachineRadarBlockEntity.MAP_SLICES;
                    System.arraycopy(slices, i * MachineRadarBlockEntity.MAP_SLICE_SIZE,
                            heightMap, slice * MachineRadarBlockEntity.MAP_SLICE_SIZE,
                            MachineRadarBlockEntity.MAP_SLICE_SIZE);
                }
                mapRevision++;
            }
        } else if (!showMap && prevShowMap && heightMap != null) {
            Arrays.fill(heightMap, (byte) 0);
            mapRevision++;
        }
        if (tag.contains("height_map", Tag.TAG_BYTE_ARRAY)) {
            byte[] savedMap = tag.getByteArray("height_map");
            if (savedMap.length == MachineRadarBlockEntity.MAP_LENGTH) {
                heightMap = savedMap.clone();
                mapRevision++;
            }
        }
        entries.clear();
        int count = tag.getInt("count");
        for (int i = 0; i < count; i++) {
            entries.add(tag.getIntArray("e" + i));
        }
    }

    //? if forge {
    @Override
    //?}
    public AABB getRenderBoundingBox() {
        return new AABB(
                worldPosition.getX() - 1,
                worldPosition.getY(),
                worldPosition.getZ() - 1,
                worldPosition.getX() + 2,
                worldPosition.getY() + 2,
                worldPosition.getZ() + 2);
    }
}
