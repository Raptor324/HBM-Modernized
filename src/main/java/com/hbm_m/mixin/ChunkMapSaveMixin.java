package com.hbm_m.mixin;

import com.hbm_m.main.MainRegistry;
import com.hbm_m.util.ChunkSaveParallelizer;

import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.entity.ai.village.poi.PoiManager;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.BooleanSupplier;

/**
 * Параллельная сериализация чанков при массовых операциях (кратер MK5/фоллаут) —
 * см. {@link ChunkSaveParallelizer}. Перехватывает {@code ChunkMap.save}.
 *
 * ПОТОКОБЕЗОПАСНОСТЬ (аудит по ванильным сурсам 1.20.1/1.21.1):
 * 1. ChunkSerializer.write читает PalettedContainer секций, heightmaps,
 *    block entities и LIGHT ENGINE (DataLayer-массивы). Палитры/BE/heightmaps
 *    мутируют только тикающие чанки (random ticks, scheduled ticks, BE ticker).
 * 2. ГЛАВНЫЙ ГВАРД: чанк уходит в параллель ТОЛЬКО при ticketLevel > 31
 *    (не FULL) — такой чанк гарантированно не тикает и не мутируется геймплеем.
 *    Чанки рядом с игроком (level <= 31) и весь живой автосейв идут ванильным
 *    синхронным путём. Выгружаемые из кратера чанки после снятия blast-тикетов
 *    как раз имеют высокий level — им параллелизм и нужен.
 * 3. Light engine: DataLayer может подменяться световым потоком; чтение атомарно
 *    по ссылке на массив → worst case чуть устаревший свет в сохранении (не
 *    краш, свет дозаполняется апдейтами). У выгружаемого чанка световых задач
 *    почти нет.
 * 4. Двойная сериализация невозможна: после постановки в очередь
 *    setUnsaved(false) (как в ванилле до записи) → повторный save() выходит
 *    по !isUnsaved().
 * 5. ChunkDataEvent.Save постится на СЕРВЕРНОМ потоке (слушатели модов ожидают
 *    его там); запись — ванильный асинхронный write(pos, tag). При шатдауне
 *    влетевшая задача добивается inline на воркере, чтобы тег не потерялся.
 * 6. Гвард по ticketLevel (> 31) — дешёвый фильтр, а НЕ гарантией: очередь
 *    in-flight держит тег секунды, и игрок-обсервер может промотировать чанк
 *    до FULL уже после проверки (TOCTOU). Поэтому перед ивентом и записью
 *    (всё ещё на серверном потоке) тег перепроверяется: если чанк промотирован
 *    или снова грязен — тег выбрасывается, ванилла пересейвит синхронно.
 *    Падение сериализации на воркере (напр. ThreadingDetector при гонке) тоже
 *    добивается синхронной пересериализацией на серверном потоке — см.
 *    ChunkSaveParallelizer.submit.
 */
@Mixin(net.minecraft.server.level.ChunkMap.class)
public abstract class ChunkMapSaveMixin {

    @Shadow
    @Final
    ServerLevel level;

    @Shadow
    @Final
    private PoiManager poiManager;

    @Shadow
    @Final
    private Long2ByteMap chunkTypeCache;

    @Shadow
    @Final
    private Long2ObjectLinkedOpenHashMap<ChunkHolder> visibleChunkMap;

    //? if >= 1.21.1 {
    /*@Shadow @Final private Long2ObjectLinkedOpenHashMap<ChunkHolder> pendingUnloads;
    @Unique private long hbm$staleUnloads;
    @Unique private static final boolean HBM_UNLOAD_PROFILE = System.getProperty("hbm.mk5Client") != null;
    @Unique private long hbm$unloadStart, hbm$unloadNs, hbm$unloadMax;
    @Unique private int hbm$unloadTicks;

    @Inject(method = "processUnloads", at = @At("RETURN"))
    private void hbm$measureUnloads(BooleanSupplier hasTime, CallbackInfo ci) {
        if (!HBM_UNLOAD_PROFILE) return;
        long ns = System.nanoTime() - hbm$unloadStart;
        hbm$unloadNs += ns;
        hbm$unloadMax = Math.max(hbm$unloadMax, ns);
        if (++hbm$unloadTicks == 200) {
            MainRegistry.LOGGER.info("[MK5-DRAIN] dim={} meanUs={} maxUs={} stale={} pending={} visible={}",
                    level.dimension().location(), hbm$unloadNs / 200000, hbm$unloadMax / 1000,
                    hbm$staleUnloads, pendingUnloads.size(), visibleChunkMap.size());
            hbm$unloadTicks = 0;
            hbm$unloadNs = hbm$unloadMax = 0;
        }
    }

    // 1.21.1 checks readiness before pendingUnloads.remove(key, holder).
    // A revived holder can have a completed save future and active generation
    // references. Retrying it puts another callback straight on the same queue.
    // A later real drop inserts the holder again before scheduling its own save.
    @Inject(method = "scheduleUnload(JLnet/minecraft/server/level/ChunkHolder;)V",
            at = @At("HEAD"), cancellable = true)
    private void hbm$checkPendingUnload(long key, ChunkHolder holder, CallbackInfo ci) {
        if (pendingUnloads.get(key) == holder) return;
        ci.cancel();
        long count = ++hbm$staleUnloads;
        if ((count & (count - 1)) == 0 && System.getProperty("hbm.mk5Client") != null) {
            MainRegistry.LOGGER.info("[MK5-UNLOAD] stale={} generationRefs={} saveDone={}",
                    count, holder.getGenerationRefCount(), holder.getSaveSyncFuture().isDone());
        }
    }
    *///?}

    @Shadow
    private boolean saveChunkIfNeeded(ChunkHolder holder) {
        throw new AssertionError();
    }

    /**
     * Итерационный бюджет одного прохода processUnloads в mass-op режиме (см. redirect ниже).
     */
    @Unique
    private int hbm$saveScanBudget;

    @Unique private static final int HBM_UNLOAD_LIMIT = 32;
    @Unique private int hbm$unloadBudget = -1;

    // Only the ordinary tick may yield. saveAllChunks(true) calls processUnloads
    // directly and must drain the queue, including during server shutdown.
    @Inject(method = "tick(Ljava/util/function/BooleanSupplier;)V", at = @At("HEAD"))
    private void hbm$beginUnloadTick(BooleanSupplier hasTime, CallbackInfo ci) {
        hbm$unloadBudget = ChunkSaveParallelizer.isMassOperation()
                && !com.hbm_m.explosion.BlastChunkUtil.serverShuttingDown(level) ? HBM_UNLOAD_LIMIT : -1;
    }

    @Inject(method = "tick(Ljava/util/function/BooleanSupplier;)V", at = @At("RETURN"))
    private void hbm$endUnloadTick(BooleanSupplier hasTime, CallbackInfo ci) {
        hbm$unloadBudget = -1;
    }

    // Limit admission before scheduleUnload creates futures. Always drain completed
    // callbacks normally: delaying them retains holders and can multiply callbacks
    // when the same chunk repeatedly leaves and re-enters the ticket graph.
    @Redirect(method = "processUnloads", at = @At(value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/longs/LongIterator;hasNext()Z", remap = false))
    private boolean hbm$allowUnload(it.unimi.dsi.fastutil.longs.LongIterator drops) {
        // Re-check the regime on every admission: a budget left over from an aborted tick
        // must never throttle the unconditional drain in saveAllChunks(true) or shutdown.
        if (hbm$unloadBudget >= 0 && ChunkSaveParallelizer.isMassOperation()
                && !com.hbm_m.explosion.BlastChunkUtil.serverShuttingDown(level)) {
            if (hbm$unloadBudget == 0) return false;
            if (hbm$unloadBudget < HBM_UNLOAD_LIMIT && ChunkSaveParallelizer.atCapacity()) return false;
            hbm$unloadBudget--;
        }
        return drops.hasNext();
    }

    @Inject(method = "processUnloads", require = 0, at = @At("HEAD"))
    private void hbm$resetSaveScanBudget(BooleanSupplier hasMoreTime, CallbackInfo ci) {
        //? if >= 1.21.1 {
        /*if (HBM_UNLOAD_PROFILE) hbm$unloadStart = System.nanoTime();
        *///?}
        hbm$saveScanBudget = 256;
    }

    /**
     * В mass-op режиме (геймтест-сервер, штормы MK5/фоллаута) пер-тиковый auto-save-скан
     * processUnloads бесполезен и дорог: он проходит ВЕСЬ visibleChunkMap в поисках 20 грязных
     * чанков на каждый тик, а одноразовые миры всё равно сохраняют чанк ровно один раз - при
     * выгрузке (scheduleUnload → save, та же параллельная сериализация). JFR на геймтест-сьюте
     * 1.21.1: GameTestServer тикает ~600 раз/сек, и скан при ~1500 живых холдерах сжигал ~40%
     * серверного потока даже когда сохранять было нечего. Дополнительно бюджет итераций
     * страхует тик от длинных проходов: после 256 холдеров скан молча останавливается до
     * следующего тика.
     */
    @Redirect(
            method = "processUnloads", require = 0,
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ChunkMap;saveChunkIfNeeded(Lnet/minecraft/server/level/ChunkHolder;)Z"))
    private boolean hbm$skipIdleSaveScan(ChunkMap self, ChunkHolder holder) {
        if (ChunkSaveParallelizer.isMassOperation()) {
            return --hbm$saveScanBudget <= 0;
        }
        return this.saveChunkIfNeeded(holder);
    }

    // write(ChunkPos, CompoundTag) — public, УНАСЛЕДОВАН обоими версиями от
    // ChunkStorage (1.20.1: void, 1.21.1: CompletableFuture<Void>); AP миксинов
    // и рантайм-инвокер по иерархии не ходят → зовём обычным кастом к
    // суперклассу в hbm$writeChunk.

    @Inject(
            method = "save(Lnet/minecraft/world/level/chunk/ChunkAccess;)Z",
            at = @At("HEAD"),
            cancellable = true)
    private void hbm$parallelSave(ChunkAccess chunk, CallbackInfoReturnable<Boolean> cir) {
        if (!ChunkSaveParallelizer.isMassOperation()) return;
        // Proto/Imposter-чанки: ванильный путь (там синхронное isExistingChunkFull-чтение)
        if (!(chunk instanceof LevelChunk)) return;

        ChunkPos pos = chunk.getPos();
        ChunkHolder holder = this.visibleChunkMap.get(pos.toLong());
        // ГВАРД ПОТОКОБЕЗОПАСНОСТИ: тикающий чанк сериализуем синхронно, как ванилла.
        if (holder == null || holder.getTicketLevel() <= 31) return;
        // Saving a pending block entity may instantiate it and register a ticker
        // in Level. Never run this path concurrently with tickBlockEntities.
        if (!chunk.getBlockEntitiesPos().isEmpty()) return;

        if (!chunk.isUnsaved()) {
            cir.setReturnValue(false);
            return;
        }
        this.poiManager.flush(pos);
        chunk.setUnsaved(false);
        // markPosition(LEVELCHUNK): ванилла пишет (byte)(proto ? -1 : 1)
        this.chunkTypeCache.put(pos.toLong(), (byte) 1);

        final LevelChunk levelChunk = (LevelChunk) chunk;
        final ChunkHolder holderAtSubmit = holder;
        boolean submitted = ChunkSaveParallelizer.submit(
                this.level,
                chunk,
                // серверный поток: ивент (моды правят тег) + ванильная async-запись;
                // release — слот in-flight освобождается только по доездке до диска
                (tag, release) -> {
                    // Сериализовали-потом-проверили: гвард на :129 — снапшот на
                    // момент submit, а очередь in-flight держит тег секунды.
                    // Если за это время чанк промотирован игроком (ticketLevel
                    // <= 31: тикает, мутируется, рассылается) или снова помечен
                    // грязным — тег устарел/частичен. Выбрасываем его: диск не
                    // пишем, ванилла пересейвит синхронно на серверном потоке.
                    if (holderAtSubmit.getTicketLevel() <= 31 || levelChunk.isUnsaved()) {
                        release.run();
                        levelChunk.setUnsaved(true);
                        return;
                    }
                    CompoundTag data = hbm$postSaveEvent(levelChunk, tag);
                    hbm$writeChunk(pos, data, release);
                },
                // сериализация на воркере упала — вернём грязность, ванилла пересейвит
                () -> levelChunk.setUnsaved(true));
        if (!submitted) {
            // Backpressure/шатдаун: сериализуем здесь же синхронно, как ванилла.
            CompoundTag tag = ChunkSerializer.write(this.level, chunk);
            CompoundTag data = hbm$postSaveEvent(levelChunk, tag);
            hbm$writeChunk(pos, data, () -> {});
        }
        cir.setReturnValue(true);
    }

    private void hbm$writeChunk(ChunkPos pos, CompoundTag tag, Runnable release) {
        // write — public унаследованный метод ChunkStorage на обеих версиях:
        // 1.20.1 → void (сигнала завершения нет — release сразу после вызова),
        // 1.21.1 → CompletableFuture<Void> (release после ДОЕЗДКИ записи до диска —
        // это и есть бэкспрешер очереди незаписанных тегов)
        //? if < 1.21.1 {
        ((net.minecraft.world.level.chunk.storage.ChunkStorage) (Object) this).write(pos, tag);
        release.run();
        //?} else {
        /*((net.minecraft.world.level.chunk.storage.ChunkStorage) (Object) this)
                .write(pos, tag)
                .whenComplete((nothing, failure) -> {
                    if (failure != null) {
                        MainRegistry.LOGGER.error("[HBM] parallel chunk write failed at {},{}", pos.x, pos.z, failure);
                    }
                    release.run();
                });
        *///?}
    }

    private static CompoundTag hbm$postSaveEvent(LevelChunk chunk, CompoundTag tag) {
        //? if forge {
        net.minecraftforge.event.level.ChunkDataEvent.Save event =
                new net.minecraftforge.event.level.ChunkDataEvent.Save(chunk, chunk.getLevel(), tag);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        return event.getData();
        //?} else {
        /*net.neoforged.neoforge.event.level.ChunkDataEvent.Save event =
                new net.neoforged.neoforge.event.level.ChunkDataEvent.Save(chunk, chunk.getLevel(), tag);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getData();
        *///?}
    }
}
