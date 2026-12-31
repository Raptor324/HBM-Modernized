// SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
// SPDX-FileCopyrightText: 2026 mlbv <51232730+mlbv@users.noreply.github.com>
// SPDX-License-Identifier: LGPL-3.0-only
// Ported from the NTM Next project (MK5 crater generation system).
package com.hbm_m.entity.effect;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.generic.BlockFallout;
import com.hbm_m.config.FalloutConfigJSON;
import com.hbm_m.config.ModClothConfig;
import com.hbm_m.entity.logic.EntityExplosionChunkloading;
import com.hbm_m.explosion.BlastChunkUtil;
import com.hbm_m.radiation.ChunkRadiationManager;
import com.hbm_m.util.WorldUtil;
import com.hbm_m.world.biome.ModBiomes;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.hbm_m.platform.BlockHooks;

public class EntityFalloutRain extends EntityExplosionChunkloading {

    private static final EntityDataAccessor<Integer> SCALE = SynchedEntityData.defineId(EntityFalloutRain.class, EntityDataSerializers.INT);

    private static final int WORK_RADIUS = 0;
    // Vanilla physics is needed only for columns that cannot be settled directly.
    private static final TicketType<ChunkPos> FALLING_LOAD =
            TicketType.create("hbm_m_fallout_physics", Comparator.comparingLong(ChunkPos::toLong), 100);
    private static final TicketType<ChunkPos> FALLOUT_LOAD =
            TicketType.create("hbm_m_fallout_load", Comparator.comparingLong(p -> (long) p.x << 32 ^ p.z));

    // The pending positions stay in the serializable queues until publication.
    private static final int WINDOW = Math.max(1, Math.min(64, Integer.getInteger("hbm.mk5FalloutWindow", 32)));
    private static final java.util.Map<ServerLevel, it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap> OWNERS =
            new java.util.WeakHashMap<>();
    private int peakTickets, processed, idleTicks, dhWaitTicks;
    private final it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap requestedAt = new it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap();
    private long loadNs, longestLoadNs;
    private int loads, physicsSkips, delayTicks, blockedByPhysics;
    private int misses;
    private long started, workNs;

    /** Глубина stomp-прохода по колонке (паритет stompColumn из NEXT). */
    private static final int MAX_SOLID_DEPTH = 3;
    /** Мягкие блоки (твёрдость ≤ 6) над воздухом осыпаются падающими сущностями. */
    private static final float HARDNESS_BOUND = 6.0F;


    private final LongSet issuedTickets = new LongOpenHashSet();
    private boolean firstTick = true;
    /** Активен ли наш счётчик массовых операций (защита от двойного release). */
    private boolean hbm$massOpAcquired;
    private int tickDelay;
    private final Map<ResourceKey<Biome>, Holder<Biome>> biomeCache = new HashMap<>();
    private final LongList chunksToProcess = new LongArrayList();
    private final LongList outerChunksToProcess = new LongArrayList();

    private void prefetch(ServerLevel server, LongList queue, int window) {
        int added = 0;
        for (int i = queue.size() - 1; i >= Math.max(0, queue.size() - window) && added < 8; i--) {
            long key = queue.getLong(i);
            if (issuedTickets.contains(key) || BlastChunkUtil.liveChunkNow(server, key) != null) continue;
            issuedTickets.add(key);
            requestedAt.put(key, System.nanoTime());
            if (OWNERS.computeIfAbsent(server, ignored -> new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap())
                    .addTo(key, 1) == 0) {
                ChunkPos cp = new ChunkPos(key);
                server.getChunkSource().addRegionTicket(FALLOUT_LOAD, cp, WORK_RADIUS, cp);
            }
            added++;
        }
        peakTickets = Math.max(peakTickets, issuedTickets.size());
    }

    /** Переиспользуемый буфер кварт 4x4 для смены биомов ([bx * 4 + bz]). */
    @SuppressWarnings("unchecked")
    private final Holder<Biome>[] quartTargets = new Holder[16];

    /** Общая мутируемая позиция для vanilla-API вызовов (getBiome, isFlammable и т.п.). */
    private final BlockPos.MutableBlockPos apiPos = new BlockPos.MutableBlockPos();

    public EntityFalloutRain(EntityType<?> type, Level level) {
        super(type, level);
        this.tickDelay = getFalloutDelay();
    }

    @Override
    protected int getChunkLoadRadius() {
        // Only the rain entity itself must tick. Work chunks have separate FULL tickets.
        return 2;
    }

    private static int getFalloutDelay() {
        try {
            return ModClothConfig.get().falloutDelay;
        } catch (Exception e) {
            return 4;
        }
    }

    private static int getMk5BudgetMs() {
        try {
            return Math.min(4, ModClothConfig.get().mk5TickTimeMs);
        } catch (Exception e) {
            return 10;
        }
    }

    private Holder<Biome> getCachedHolder(ResourceKey<Biome> key) {
        return biomeCache.computeIfAbsent(key, k -> this.level().registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(k));
    }

    @Override
    public void tick() {
        super.tick();

        if (!level().isClientSide) {
            if (ModClothConfig.get().disableNukeGriefing) {
                this.discard();
                return;
            }
            updateChunkTicket();

            if (firstTick) {
                // Массовая операция: параллельный сейв чанков (ChunkMapSaveMixin)
                hbm$massOpAcquired = true;
                com.hbm_m.util.ChunkSaveParallelizer.acquireMassOp();
            }

            long start = System.nanoTime();
            if (firstTick) started = start;

            if (firstTick) {
                if (chunksToProcess.isEmpty() && outerChunksToProcess.isEmpty()) {
                    gatherChunks();
                }

                if (craterBiomesAllowed()) {
                    biomeCache.put(ModBiomes.INNER_CRATER_KEY, getCachedHolder(ModBiomes.INNER_CRATER_KEY));
                    biomeCache.put(ModBiomes.CRATER_KEY, getCachedHolder(ModBiomes.CRATER_KEY));
                    biomeCache.put(ModBiomes.OUTER_CRATER_KEY, getCachedHolder(ModBiomes.OUTER_CRATER_KEY));
                }

                firstTick = false;
            }

            ServerLevel server = (ServerLevel) level();
            boolean outer = chunksToProcess.isEmpty();
            LongList queue = outer ? outerChunksToProcess : chunksToProcess;
            int window = com.hbm_m.explosion.CraterPressure.falloutWindow(WINDOW);
            if (com.hbm_m.platform.BlastGenerationHooks.unloadBacklog(server)) window = Math.min(window, 8);
            // Grow only on repeated FULL misses. Do not speculatively issue more work
            // while physics, DH, or the end of the explosion is the limiting factor.
            if (window == 8 && misses >= 2 && processed >= 512) window = Math.min(12, WINDOW);
            // Prefetch even while DH drains. No snapshot is created until admission.
            prefetch(server, queue, window);
            if (com.hbm_m.explosion.CraterLodUpdates.backlogged()) {
                dhWaitTicks++;
                return;
            }
            // Start one window per configured interval. Spread its work over ticks
            // when loading or the per-tick CPU budget prevents immediate completion.
            if (tickDelay > 0) tickDelay--;
            if (tickDelay > 0 && batchLeft == 0) {
                delayTicks++;
                return;
            }
            if (batchLeft == 0) {
                batchLeft = Math.min(WINDOW, queue.size());
                tickDelay = Math.max(1, getFalloutDelay());
            }
            long budget = Math.max(1, getMk5BudgetMs()) * 1_000_000L;
            int before = processed;
            int skipsBefore = physicsSkips;
            // A slow chunk must not block a nearly completed batch. Consume any ready slot.
            int first = Math.max(0, queue.size() - window);
            for (int i = queue.size() - 1; i >= first && batchLeft > 0; i--) {
                if (com.hbm_m.explosion.CraterLodUpdates.backlogged()) break;
                if (processed != before && System.nanoTime() - start >= budget) break;
                long key = queue.getLong(i);
                LevelChunk chunk = BlastChunkUtil.liveChunkNow(server, key);
                if (chunk == null) continue;
                long requested = requestedAt.remove(key);
                if (requested != 0) {
                    long elapsed = System.nanoTime() - requested;
                    loadNs += elapsed;
                    longestLoadNs = Math.max(longestLoadNs, elapsed);
                    loads++;
                }
                if (com.hbm_m.compat.sable.SableCompat.isLoaded() && !physicsReady(server, chunk)) {
                    physicsSkips++;
                    continue;
                }
                processChunkColumns(server, chunk, ChunkPos.getX(key), ChunkPos.getZ(key), outer);
                queue.removeLong(i);
                batchLeft--;
                processed++;
            }
            if (before == processed) {
                idleTicks++;
                if (physicsSkips > skipsBefore) blockedByPhysics++;
                misses = physicsSkips == skipsBefore ? misses + 1 : 0;
            }
            else {
                misses = 0;
                if (System.nanoTime() - start < budget) prefetch(server, queue, window);
            }
            workNs += System.nanoTime() - start;
            if (chunksToProcess.isEmpty() && outerChunksToProcess.isEmpty()) {
                com.hbm_m.main.MainRegistry.LOGGER.info("[MK5-W3] processed={} window={} peakTickets={} pending={} idleTicks={} dhWaitTicks={} workMs={} elapsedMs={}",
                        processed, WINDOW, peakTickets, issuedTickets.size(), idleTicks, dhWaitTicks, workNs / 1_000_000, (System.nanoTime() - started) / 1_000_000);
                com.hbm_m.main.MainRegistry.LOGGER.info("[MK5-W3] loads={} observedReadyAvgMs={} observedReadyMaxMs={} physicsSkips={} delayTicks={} idleNoFull={} idlePhysics={}",
                        loads, loadNs / Math.max(1, loads) / 1_000_000, longestLoadNs / 1_000_000, physicsSkips,
                        delayTicks, idleTicks - blockedByPhysics, blockedByPhysics);
                discard();
            }
        }
    }

    private int batchLeft;

    private static boolean physicsReady(ServerLevel level, LevelChunk chunk) {
        // Only BE replacements use the vanilla/Sable write path. Check before editing
        // the first column so retries cannot apply fallout twice.
        // Request every missing border together. Early return serializes the neighbours
        // and can let the first 20-tick ticket expire before the last one arrives.
        boolean ready = true;
        for (BlockPos pos : chunk.getBlockEntitiesPos()) {
            ready &= BlastChunkUtil.physicsBorderReady(level, pos);
        }
        return ready;
    }

    private void processChunkColumns(ServerLevel serverLevel, LevelChunk chunk, int chunkPosX, int chunkPosZ, boolean outerRing) {

        ChunkEditor ed = new ChunkEditor(serverLevel, chunk);

        boolean modified = false;
        int minX = chunkPosX << 4;
        int minZ = chunkPosZ << 4;
        double ex = getX();
        double ez = getZ();
        double scaleSq = (double) getScale() * getScale();
        double percentPerBlock = 100.0 / getScale();
        boolean biomesEnabled = craterBiomesAllowed();

        // 1. Быстрая замена биомов по сетке 4x4 (кварты ваниллы), один проход по секциям чанка
        if (biomesEnabled) {
            Arrays.fill(quartTargets, null);
            int changed = 0;
            for (int bx = 0; bx < 4; bx++) {
                for (int bz = 0; bz < 4; bz++) {
                    double dx = (minX + bx * 4 + 2) - ex;
                    double dz = (minZ + bz * 4 + 2) - ez;
                    double distSq = dx * dx + dz * dz;
                    if (outerRing && distSq > scaleSq) continue;

                    ResourceKey<Biome> biomeKey = getBiomeChange(Math.sqrt(distSq) * percentPerBlock, getScale(),
                            biomeAt(serverLevel, minX + bx * 4 + 2, minZ + bz * 4 + 2));

                    if (biomeKey != null) {
                        Holder<Biome> biomeHolder = biomeCache.get(biomeKey);
                        if (biomeHolder != null) {
                            quartTargets[bx * 4 + bz] = biomeHolder;
                            changed++;
                        }
                    }
                }
            }
            if (changed > 0) {
                WorldUtil.setBiomeQuarts(chunk, quartTargets);
                modified = true;
            }
        }

        // 2. Радиационная трансформация поверхности
        FalloutConfigJSON.FalloutEntry.BlockWriter writer =
                (lvl, pos, state) -> ed.set(pos.getX(), pos.getY(), pos.getZ(), state);

        LongArrayList spawnFalling = new LongArrayList();
        int chunkTopY = topSolidY(ed);

        for (int x = minX; x < minX + 16; x++) {
            for (int z = minZ; z < minZ + 16; z++) {
                double dx = x - ex;
                double dz = z - ez;
                double distSq = dx * dx + dz * dz;
                if (outerRing && distSq > scaleSq) continue;

                stomp(serverLevel, ed, writer, spawnFalling, x, z, Math.sqrt(distSq) * percentPerBlock, chunkTopY);
            }
        }

        // Осыпь краёв — после прохода чанка: fall() сам убирает источник
        // (level.setBlock флагом 3), нельзя звать посреди итерации секций
        if (!spawnFalling.isEmpty()) {
            spawnFallingBlocks(serverLevel, ed, spawnFalling);
        }

        // Батч-свет: одна задача на чанк вместо checkBlock за каждый блок
        // (fire-and-forget: light engine разберёт асинхронно, серверный поток не ждёт)
        if (!ed.lightPositions.isEmpty()) {
            BlastChunkUtil.updateLight(serverLevel, chunk, ed.lightPositions, ed.lightSectionsMask);
            // The async light task owns this list now. The editor is per chunk.
        }


        modified |= ed.modified;
        if (modified) com.hbm_m.explosion.CraterLodUpdates.schedule(serverLevel, chunk);

        // Тикет снимаем только после полной обработки чанка — иначе чанк успевает
        // выгрузиться до повторной попытки и внешнее кольцо «пропадает»
        releaseTicket(ChunkPos.asLong(chunkPosX, chunkPosZ));

        if (modified) {
            WorldUtil.flushChunk(serverLevel, chunk);
        }

        ChunkRadiationManager.getProxy().recalculateChunkRadiation(chunk);
    }

    private ResourceKey<Biome> biomeAt(ServerLevel level, int x, int z) {
        return level.getBiome(apiPos.set(x, (int) getY(), z)).unwrapKey().orElse(null);
    }

    private void releaseTicket(long packed) {
        if (issuedTickets.remove(packed) && level() instanceof ServerLevel serverLevel) {
            var owners = OWNERS.get(serverLevel);
            if (owners.addTo(packed, -1) != 1) return;
            owners.remove(packed);
            ChunkPos cp = new ChunkPos(packed);
            serverLevel.getChunkSource().removeRegionTicket(FALLOUT_LOAD, cp, WORK_RADIUS, cp);
        }
    }

    /**
     * Прямой редактор чанка: чтение/запись через секции с кэшем активной секции.
     * Полностью обходит Level.setBlock (markAndNotifyBlock → lithium hopper check →
     * блокирующая догрузка соседних чанков была главным пожирателем TPS).
     */
    private final class ChunkEditor {
        final ServerLevel level;
        final LevelChunk chunk;
        boolean modified;

        private final BlockPos.MutableBlockPos writePos = new BlockPos.MutableBlockPos();
        private LevelChunkSection section;
        private int sectionIdx = Integer.MIN_VALUE;

        /** Позиции для батч-пересчёта света — сбрасываются в конце прохода чанка. */
        final LongArrayList lightPositions = new LongArrayList();
        long lightSectionsMask;

        ChunkEditor(ServerLevel level, LevelChunk chunk) {
            this.level = level;
            this.chunk = chunk;
        }

        private LevelChunkSection sectionFor(int y) {
            int idx = level.getSectionIndex(y);
            if (idx != sectionIdx) {
                sectionIdx = idx;
                LevelChunkSection[] arr = chunk.getSections();
                section = (idx >= 0 && idx < arr.length) ? arr[idx] : null;
            }
            return section;
        }

        BlockState getState(int x, int y, int z) {
            LevelChunkSection s = sectionFor(y);
            if (s == null || s.hasOnlyAir()) return Blocks.AIR.defaultBlockState();
            return s.getBlockState(x & 15, y & 15, z & 15);
        }

        /** null-секция или hasOnlyAir — колонку на этом 16-блочном отрезке можно пропустить. */
        boolean isSectionEmpty(int y) {
            LevelChunkSection s = sectionFor(y);
            return s == null || s.hasOnlyAir();
        }

        void set(int x, int y, int z, BlockState state) {
            if (y < chunk.getMinBuildHeight() || y >= chunk.getMaxBuildHeight()) return;
            BlockState old = getState(x, y, z);
            if (old == state) return;

            writePos.set(x, y, z);

            // Блоки с BE (машины, сундуки): полный ванильный путь — BE корректно
            // снимается, содержимое сундуков выпадает. Лут-таблицу НЕРАЗГРАБЛЕННЫХ
            // сундуков затираем: иначе unpackLootTable на удалении порождает лут
            // (карты сокровищ → ExplorationMap → renderBiomePreviewMap) с
            // СИНХРОННОЙ догрузкой чанков на серверном потоке — жёсткие фризы TPS.
            if (old.hasBlockEntity()) {
                net.minecraft.world.level.block.entity.BlockEntity be =
                        chunk.getBlockEntity(writePos, LevelChunk.EntityCreationType.IMMEDIATE);
                if (be instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity loot) {
                    loot.setLootTable(null, 0L);
                }
                if (WorldUtil.setBlockFast(chunk, writePos, state)) {
                    modified = true;
                    LevelChunkSection[] arr = chunk.getSections();
                    if (sectionIdx >= 0 && sectionIdx < arr.length) {
                        section = arr[sectionIdx];
                    } else {
                        section = null;
                        sectionIdx = Integer.MIN_VALUE;
                    }
                }
                return;
            }

            // Блоки без BE: пишем прямо в секцию, минуя onRemove — бамбук/листва/
            // трава уничтожаются, не выпадая предметами (сотни item-сущностей в
            // бамбуковом лесу душили TPS). Heightmap/onPlace — как у вырезки MK5,
            // свет — одним батчем на чанк в конце прохода.
            LevelChunkSection s = sectionFor(y);
            if (s == null) return;
            BlockState prev = s.setBlockState(x & 15, y & 15, z & 15, state);
            if (prev == state || prev == null) return;

            modified = true;
            chunk.setUnsaved(true);
            if (BlastChunkUtil.postCarveBlockUpdate(level, chunk, writePos, prev, state)) {
                lightPositions.add(writePos.asLong());
                lightSectionsMask |= 1L << sectionIdx;
            }
        }
    }

    /** Per-explosion switch: the /hbm_m explosion command's biomes:false was stored on the
     * explosion entity and never read, so the crater biomes appeared regardless. */
    public boolean applyCraterBiomes = true;

    private boolean craterBiomesAllowed() {
        return applyCraterBiomes && ModClothConfig.get().enableCraterBiomes;
    }


    public static ResourceKey<Biome> getBiomeChange(double dist, int scale, ResourceKey<Biome> original) {
        if (!ModClothConfig.get().enableCraterBiomes || original == null) return null;

        if (scale >= 150 && dist < 15) {
            return ModBiomes.INNER_CRATER_KEY;
        }
        if (scale >= 100 && dist < 55 && original != ModBiomes.INNER_CRATER_KEY) {
            return ModBiomes.CRATER_KEY;
        }
        if (scale >= 25
                && original != ModBiomes.INNER_CRATER_KEY
                && original != ModBiomes.CRATER_KEY) {
            return ModBiomes.OUTER_CRATER_KEY;
        }
        return null;
    }

    /**
     * Сверхточный декартов сбор чанков без слепых зон и пропусков.
     */
    private void gatherChunks() {
        chunksToProcess.clear();
        outerChunksToProcess.clear();

        int centerChunkX = (int) getX() >> 4;
        int centerChunkZ = (int) getZ() >> 4;
        int chunkRadius = (getScale() + 15) >> 4;
        double scaleSq = (double) getScale() * getScale();
        double innerCutoffSq = Math.pow(getScale() * 0.85D, 2);

        List<Long> innerTmp = new ArrayList<>();
        List<Long> outerTmp = new ArrayList<>();

        for (int cx = -chunkRadius; cx <= chunkRadius; cx++) {
            for (int cz = -chunkRadius; cz <= chunkRadius; cz++) {
                int chunkX = centerChunkX + cx;
                int chunkZ = centerChunkZ + cz;

                // Ближайшая точка границы чанка к эпицентру взрыва
                int nearestX = Math.max(chunkX << 4, Math.min((int) getX(), (chunkX << 4) + 15));
                int nearestZ = Math.max(chunkZ << 4, Math.min((int) getZ(), (chunkZ << 4) + 15));

                double dx = nearestX - getX();
                double dz = nearestZ - getZ();
                double distSq = dx * dx + dz * dz;

                if (distSq <= scaleSq) {
                    long packed = ChunkPos.asLong(chunkX, chunkZ);
                    if (distSq >= innerCutoffSq) {
                        outerTmp.add(packed);
                    } else {
                        innerTmp.add(packed);
                    }
                }
            }
        }

        // Обработка идет от центра к краям (реверс для быстрого pop с конца списка)
        Comparator<Long> distComp = (a, b) -> {
            int ax = ChunkPos.getX(a);
            int az = ChunkPos.getZ(a);
            int bx = ChunkPos.getX(b);
            int bz = ChunkPos.getZ(b);
            int d1 = (ax - centerChunkX) * (ax - centerChunkX) + (az - centerChunkZ) * (az - centerChunkZ);
            int d2 = (bx - centerChunkX) * (bx - centerChunkX) + (bz - centerChunkZ) * (bz - centerChunkZ);
            if (d1 < 64 || d2 < 64) return Integer.compare(d2, d1);
            // Keep each radial band spatially coherent. FULL tickets spread far
            // beyond the working set when a window spans the entire circumference.
            int band = Integer.compare((int)Math.sqrt(d2) >> 3, (int)Math.sqrt(d1) >> 3);
            if (band != 0) return band;
            // Walk around the band instead of jumping between opposite arcs at each tile X.
            int ux = ax - centerChunkX, uz = az - centerChunkZ;
            int vx = bx - centerChunkX, vz = bz - centerChunkZ;
            boolean lowerA = uz < 0 || (uz == 0 && ux < 0);
            boolean lowerB = vz < 0 || (vz == 0 && vx < 0);
            if (lowerA != lowerB) return lowerA ? 1 : -1;
            int angle = Long.compare((long) ux * vz, (long) uz * vx);
            return angle != 0 ? angle : Integer.compare(d2, d1);
        };

        innerTmp.sort(distComp);
        outerTmp.sort(distComp);

        chunksToProcess.addAll(innerTmp);
        outerChunksToProcess.addAll(outerTmp);
    }

    /**
     * Порт stompColumn из NEXT: сверху вниз по колонке, не глубже {@value #MAX_SOLID_DEPTH}
     * твёрдых блоков. За один проход: слой осадков над первым твёрдым, огонь под
     * горючим (<65%), трансмутации таблицей fallout, вулканическое ядро →
     * радиоактивное, и сбор мягких блоков над воздухом в осыпь (rim collapse —
     * края кратера осыпаются падающими блоками, как в оригинале).
     * Жидкости НЕ вычищаются: вода вне кратера остаётся, в кратер натекает
     * сама (в NEXT осадки и поджиг на жидкость не кладутся).
     */
    private void stomp(ServerLevel level, ChunkEditor ed, FalloutConfigJSON.FalloutEntry.BlockWriter writer,
                       LongArrayList spawnFalling, int x, int z, double distPercent, int topY) {
        int depth = 0;
        int minY = level.getMinBuildHeight();
        int maxY = level.getMaxBuildHeight() - 1;
        if (topY < minY) return;

        BlockState fire = Blocks.FIRE.defaultBlockState();
        Block fallout = ModBlocks.NUCLEAR_FALLOUT.get();

        for (int y = topY; y >= minY; y--) {
            if (depth >= MAX_SOLID_DEPTH) break;

            // Скип целиком воздушных секций: после кратера под поверхностью десятки
            // секций воздуха, поблочный провал до minY был заметной частью тика.
            if (ed.isSectionEmpty(y)) {
                y &= ~15; // прыжок к нижней границе секции (декремент уводит в следующую)
                continue;
            }

            BlockState state = ed.getState(x, y, z);

            if (state.isAir() || state.is(fallout)) continue;
            // Fluessigkeiten (Wasser/Lava) sind fuer den Fallout durchsichtig wie im Original
            // (Material.water war kein "replaceable"). In 1.20+ steckt Wasser im Tag
            // #minecraft:replaceable, die Regel "REPLACEABLE -> Luft" hat Ozeane ausgehoehlt und
            // Trinitit/Terrakotta an die Wasseroberflaeche gebracht (Issue #246).
            if (state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) continue;

            if (state.is(ModBlocks.VOLCANO_CORE.get())) {
                ed.set(x, y, z, ModBlocks.VOLCANO_RAD_CORE.get().defaultBlockState()
                        .setValue(com.hbm_m.block.bomb.VolcanoBlock.MODE,
                                state.getValue(com.hbm_m.block.bomb.VolcanoBlock.MODE)));
                continue;
            }

            BlockState aboveState = null;
            int upY = y + 1;
            if (depth == 0 && upY <= maxY) {
                aboveState = ed.getState(x, upY, z);
                boolean replaceable = aboveState.isAir()
                        || (aboveState.canBeReplaced() && aboveState.getFluidState().isEmpty());
                if (replaceable) {
                    double d = distPercent / 100.0D;
                    double chance = 0.1D - Math.pow(d - 0.7D, 2);
                    if (chance >= random.nextDouble()
                            && BlockFallout.canSurviveOn(level, apiPos.set(x, y, z), state)) {
                        ed.set(x, upY, z, fallout.defaultBlockState());
                    }
                }
            }

            if (distPercent < 65 && upY <= maxY && state.isFlammable(level, apiPos.set(x, y, z), Direction.UP)) {
                if (aboveState == null) aboveState = ed.getState(x, upY, z);
                if (aboveState.isAir() && random.nextInt(5) == 0) {
                    ed.set(x, upY, z, fire);
                }
            }

            boolean transformed = false;
            // Issue #246: apiPos wird oben nur bedingt (und im Einsturz-Teil auf y+i) gesetzt. Ohne explizites
            // set zeigte sie z.B. noch auf die Wasseroberflaeche, waehrend 'state' der Sand/Ton am Grund war ->
            // Trinitit/Terrakotta landete schwebend im Wasser. Die Position muss zum geprueften Block gehoeren.
            apiPos.set(x, y, z);
            for (FalloutConfigJSON.FalloutEntry entry : FalloutConfigJSON.entries) {
                if (entry.eval(level, apiPos, state, distPercent, writer)) {
                    if (entry.isSolid()) depth++;
                    transformed = true;
                    break;
                }
            }

            // Мягкий блок (твёрдость ≤ 6) над воздухом — колонка осыпается падающими
            // блоками; собираем позиции, сущности спавним после прохода чанка
            if (y > minY && distPercent < 65) {
                apiPos.set(x, y, z);
                float hardness = state.getDestroySpeed(level, apiPos);
                if (hardness >= 0F && hardness <= HARDNESS_BOUND && state.getFluidState().isEmpty()
                        && ed.getState(x, y - 1, z).isAir()) {
                    for (int i = 0; i <= depth; i++) {
                        int yy = y + i;
                        if (yy > maxY) break;
                        BlockState colState = ed.getState(x, yy, z);
                        if (colState.isAir() || colState.hasBlockEntity() || !colState.getFluidState().isEmpty()) continue;
                        float h = colState.getDestroySpeed(level, apiPos.set(x, yy, z));
                        if (h >= 0F && h <= HARDNESS_BOUND) {
                            spawnFalling.add(BlockPos.asLong(x, yy, z));
                        }
                    }
                }
            }

            if (!transformed && state.canOcclude()) depth++;
        }
    }

    /** Верхний непустой Y чанка (верх верхней непустой секции) — выше могут быть деревья. */
    private int topSolidY(ChunkEditor ed) {
        LevelChunkSection[] sections = ed.chunk.getSections();
        for (int i = sections.length - 1; i >= 0; i--) {
            if (!sections[i].hasOnlyAir()) {
                int top = (ed.level.getSectionYFromSectionIndex(i) << 4) + 15;
                return Math.min(ed.level.getMaxBuildHeight() - 1, top);
            }
        }
        return -1;
    }

    /**
     * Спавн собранной осыпи: ванильный falling entity без дропа предметов.
     * НЕ зовём FallingBlockEntity.fall(): внутри он гасит исходную позицию через
     * Level.setBlock, а Sable заворачивает LevelChunk.setBlockState и на каждое
     * такое изменение сканирует окрестность с синхронной догрузкой соседних
     * чанков на серверном потоке (замер 0929: ~34% тика фоллаута). Исходную
     * позицию гасим через ChunkEditor — тот же быстрый путь, что и вся вырезка.
     */
    private void spawnFallingBlocks(ServerLevel level, ChunkEditor ed, LongArrayList positions) {
        ChunkPos cp = ed.chunk.getPos();
        boolean nearby = level.getNearestPlayer(cp.getMiddleBlockX(), getY(), cp.getMiddleBlockZ(), 96, false) != null;
        boolean physicsTicket = false;
        for (int i = 0, n = positions.size(); i < n; i++) {
            long lp = positions.getLong(i);
            BlockPos pos = BlockPos.of(lp);
            BlockState state = ed.getState(pos.getX(), pos.getY(), pos.getZ());
            if (state.isAir() || state.hasBlockEntity() || !state.getFluidState().isEmpty()) continue;
            // Common terrain falls vertically through air. Resolve it in the same
            // column instead of creating thousands of overlapping collision queries.
            if (!nearby && (state.is(Blocks.STONE) || state.is(Blocks.DEEPSLATE) || state.is(Blocks.DIRT)
                    || state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.SAND) || state.is(Blocks.RED_SAND)
                    || state.is(Blocks.GRAVEL) || state.is(Blocks.SANDSTONE) || state.is(Blocks.COBBLESTONE)
                    || state.is(Blocks.ANDESITE) || state.is(Blocks.DIORITE) || state.is(Blocks.GRANITE)
                    || state.is(Blocks.TUFF) || state.is(Blocks.CLAY)
                    || state.getBlock().getClass() == Block.class && state.isCollisionShapeFullBlock(level, pos))) {
                int x = pos.getX(), y = pos.getY(), z = pos.getZ();
                int bottom = level.getMinBuildHeight();
                while (y > bottom && ed.getState(x, y - 1, z).isAir()) y--;
                if (y > bottom && ed.getState(x, y - 1, z).isFaceSturdy(level,
                        new BlockPos(x, y - 1, z), Direction.UP)) {
                    if (y != pos.getY()) {
                        ed.set(x, pos.getY(), z, Blocks.AIR.defaultBlockState());
                        ed.set(x, y, z, state);
                    }
                    continue;
                }
            }
            if (state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED)) {
                state = state.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, Boolean.FALSE);
            }
            net.minecraft.world.entity.item.FallingBlockEntity entity =
                    com.hbm_m.platform.BlockHooks.newFallingBlock(
                            level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, state);
            entity.dropItem = false;
            ed.set(pos.getX(), pos.getY(), pos.getZ(), state.getFluidState().createLegacyBlock());
            if (!physicsTicket) {
                level.getChunkSource().addRegionTicket(FALLING_LOAD, cp, 2, cp);
                physicsTicket = true;
            }
            level.addFreshEntity(entity);
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        clearChunkTicket();
        if (hbm$massOpAcquired) {
            hbm$massOpAcquired = false;
            com.hbm_m.util.ChunkSaveParallelizer.releaseMassOp();
        }
        for (long key : issuedTickets.toLongArray()) releaseTicket(key);
        super.remove(reason);
    }

    //? if < 1.21.1 {

    @Override
    protected void defineSynchedData() {

var defs = com.hbm_m.platform.EntityDataHooks.sink(this.entityData);
    //?} else {
    /*@Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {

var defs = com.hbm_m.platform.EntityDataHooks.sink(builder);
    *///?}

        defs.define(SCALE, 1);
    
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        setScale(tag.getInt("Scale"));
        applyCraterBiomes = !tag.contains("ApplyCraterBiomes") || tag.getBoolean("ApplyCraterBiomes");
        readChunksFromIntArray(chunksToProcess, tag.getIntArray("Chunks"));
        readChunksFromIntArray(outerChunksToProcess, tag.getIntArray("OuterChunks"));
    }

    private static void readChunksFromIntArray(LongList list, int[] data) {
        for (int i = 0; i + 1 < data.length; i += 2) {
            list.add(ChunkPos.asLong(data[i], data[i + 1]));
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Scale", getScale());
        tag.putBoolean("ApplyCraterBiomes", applyCraterBiomes);
        tag.putIntArray("Chunks", writeChunksToIntArray(chunksToProcess));
        tag.putIntArray("OuterChunks", writeChunksToIntArray(outerChunksToProcess));
    }

    private static int[] writeChunksToIntArray(LongList coords) {
        int[] data = new int[coords.size() * 2];
        int i = 0;
        for (int j = 0; j < coords.size(); j++) {
            long packed = coords.getLong(j);
            data[i++] = ChunkPos.getX(packed);
            data[i++] = ChunkPos.getZ(packed);
        }
        return data;
    }

    private static final double RENDER_DISTANCE_SQ = 100.0 * 100.0;

    @Override
    public boolean shouldRenderAtSqrDistance(double distanceSq) {
        return distanceSq < RENDER_DISTANCE_SQ;
    }

    public void setScale(int scale) {
        this.entityData.set(SCALE, scale);
    }

    public int getScale() {
        int scale = this.entityData.get(SCALE);
        return scale == 0 ? 1 : scale;
    }
}
