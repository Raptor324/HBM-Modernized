package com.hbm_m.worldgen;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

import com.mojang.serialization.Codec;
//? if >= 1.21.1 {
/*import com.mojang.serialization.MapCodec;
*///?}

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Фикс соединений блоков, зависящих от соседей (железные решётки, стеклянные
 * пани), после спавна структур.
 *
 * <p>Ванилла расставляет куски джигсога по очереди с флагами 18 (без обновлений
 * соседей), а пересчёт форм запускает только для блоков текущего куска — стыки
 * между кусками и соседи, появляющиеся позже, остаются несоединёнными (в
 * ванильных структурах это скрыто тем, что соединённые состояния уже запечены
 * в NBT). Процессор запоминает позиции соединяемых блоков, а обновление
 * выполняется отложенно на серверном тике, когда все куски уже расставлены.</p>
 */
public class StructureConnectionFixProcessor extends StructureProcessor {

    //? if < 1.21.1 {
    public static final Codec<StructureConnectionFixProcessor> CODEC = Codec.unit(StructureConnectionFixProcessor::new);
    //?} else {
    /*public static final MapCodec<StructureConnectionFixProcessor> CODEC = MapCodec.unit(StructureConnectionFixProcessor::new);
    *///?}

    public static final TagKey<Block> CONNECTABLES =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(com.hbm_m.lib.RefStrings.MODID, "structure_connectables"));

    /** Отложенные позиции (с счётчиком попыток) по измерению. */
    private static final Map<ResourceKey<Level>, Queue<PendingPos>> PENDING = new ConcurrentHashMap<>();
    private static final int MAX_ATTEMPTS = 200;

    /** Static and keyed by dimension: without this a queue left undrained when the world closes
     *  would be replayed against the next world opened in the same JVM, under the same key. */
    public static void onLevelUnload(Level level) {
        PENDING.remove(level.dimension());
    }

    public static void onServerStop() {
        PENDING.clear();
    }

    private record PendingPos(BlockPos pos, int attempts) {}

    @Override
    protected StructureProcessorType<?> getType() {
        return ModWorldGen.CONNECTION_FIX_PROCESSOR.get();
    }

    @Override
    public StructureTemplate.StructureBlockInfo processBlock(
            LevelReader level, BlockPos pos1, BlockPos pos2,
            StructureTemplate.StructureBlockInfo info1,
            StructureTemplate.StructureBlockInfo info2,
            StructurePlaceSettings settings) {
        if (!info2.state().is(CONNECTABLES)) {
            return info2;
        }
        ResourceKey<Level> dim = level instanceof net.minecraft.world.level.ServerLevelAccessor sla
                ? sla.getLevel().dimension()
                : Level.OVERWORLD;
        // processBlock вызывается из воркеров генерации чанков, tick — из серверного
        // потока: только конкурентная очередь, никаких ArrayList под общий мутекс
        PENDING.computeIfAbsent(dim, k -> new ConcurrentLinkedQueue<>())
                .add(new PendingPos(info2.pos().immutable(), 0));
        return info2;
    }

    /** Enqueues a placed connectable block for deferred neighbor-shape connection fix on server tick. */
    public static void enqueue(net.minecraft.world.level.LevelAccessor level, BlockPos pos) {
        ResourceKey<Level> dim = level instanceof net.minecraft.world.level.ServerLevelAccessor sla
                ? sla.getLevel().dimension()
                : Level.OVERWORLD;
        PENDING.computeIfAbsent(dim, k -> new ConcurrentLinkedQueue<>())
                .add(new PendingPos(pos.immutable(), 0));
    }

    /**
     * Issue #250/#253: Tueren aus den konvertierten 1.7.10-Vorlagen reparieren.
     *
     * <p>Der Konverter hat jede Tuerhaelfte einzeln aus ihrer Meta uebersetzt. In 1.7.10 steht in der unteren
     * Haelfte nur Ausrichtung/offen, in der oberen nur Scharnier (Bit 0) und powered (Bit 1). Ergebnis in den NBT:
     * untere Haelfte immer {@code hinge=left}, obere mit zufaelliger Ausrichtung - Doppeltueren oeffnen deshalb zur
     * selben Seite. Manche Vorlagen (Silo) enthalten nur die untere Haelfte (1x1-Tueren).</p>
     *
     * <p>Hier kommen alle Bloecke eines Stuecks zusammen an, also auch beide Haelften. Wie Vanillas
     * {@code DoorBlock.updateShape} bekommt jede Haelfte Ausrichtung/offen von unten und Scharnier/powered von oben;
     * fehlt die obere Haelfte und ist dort Luft (oder nichts), wird sie ergaenzt. Die Zustaende sind hier noch
     * unrotiert, das Gleichsetzen der Haelften ist aber drehungsunabhaengig.</p>
     */
    @Override
    public List<StructureTemplate.StructureBlockInfo> finalizeProcessing(
            net.minecraft.world.level.ServerLevelAccessor level, BlockPos offset, BlockPos pos,
            List<StructureTemplate.StructureBlockInfo> original,
            List<StructureTemplate.StructureBlockInfo> processed,
            StructurePlaceSettings settings) {
        Map<BlockPos, Integer> index = null;
        List<StructureTemplate.StructureBlockInfo> out = null;

        for (int i = 0; i < processed.size(); i++) {
            StructureTemplate.StructureBlockInfo lowerInfo = processed.get(i);
            BlockState lower = lowerInfo.state();
            if (!(lower.getBlock() instanceof net.minecraft.world.level.block.DoorBlock)) continue;
            if (lower.getValue(net.minecraft.world.level.block.DoorBlock.HALF) != net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER) continue;

            if (index == null) {
                index = new java.util.HashMap<>();
                for (int k = 0; k < processed.size(); k++) index.put(processed.get(k).pos(), k);
                out = new ArrayList<>(processed);
            }

            BlockPos upPos = lowerInfo.pos().above();
            Integer upIdx = index.get(upPos);
            BlockState up = upIdx != null ? out.get(upIdx).state() : null;

            BlockState upper;
            if (up != null && up.is(lower.getBlock())
                    && up.getValue(net.minecraft.world.level.block.DoorBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER) {
                lower = lower
                        .setValue(net.minecraft.world.level.block.DoorBlock.HINGE, up.getValue(net.minecraft.world.level.block.DoorBlock.HINGE))
                        .setValue(net.minecraft.world.level.block.DoorBlock.POWERED, up.getValue(net.minecraft.world.level.block.DoorBlock.POWERED));
                upper = lower.setValue(net.minecraft.world.level.block.DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER);
            } else if (up == null || up.isAir()) {
                // nur die untere Haelfte in der Vorlage: obere ergaenzen
                upper = lower.setValue(net.minecraft.world.level.block.DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER);
            } else {
                continue; // ueber der Tuer steht ein anderer Block - nichts anfassen
            }

            out.set(i, new StructureTemplate.StructureBlockInfo(lowerInfo.pos(), lower, lowerInfo.nbt()));
            StructureTemplate.StructureBlockInfo upperInfo = new StructureTemplate.StructureBlockInfo(upPos, upper, null);
            if (upIdx != null) {
                out.set(upIdx, upperInfo);
            } else {
                index.put(upPos, out.size());
                out.add(upperInfo);
            }
        }
        return out != null ? out : processed;
    }

    /**
     * Вызывается из серверного тика (MainRegistry): обходит все измерения.
     */
    public static void tickIfReady(net.minecraft.server.MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            tick(level);
        }
    }

    /**
     * Вызывается из серверного тика: пересчитывает соединения у отложенных
     * позиций, чьи чанки уже загружены.
     *
     * <p>ВАЖНО: доступ к чанку только НЕБЛОКИРУЮЩИЙ. Связка {@code isLoaded} +
     * {@code getBlockState} гонится: {@code hasChunk} проверяет лишь уровень
     * тикета (holder есть), а {@code getBlockState} делает {@code getChunk(FULL, true)}
     * — синхронное managedBlock-ожидание worldgen. После MK5-кратера это вешало
     * серверный поток на 90+ секунд (watchdog: getBlockState -> getChunk ->
     * managedBlock). {@code getChunkNow} отдаёт чанк только если он уже готов,
     * иначе позиция просто откладывается.
     */
    public static void tick(ServerLevel level) {
        Queue<PendingPos> queue = PENDING.get(level.dimension());
        if (queue == null || queue.isEmpty()) return;
        List<PendingPos> remaining = new ArrayList<>();
        // Drain-паттерн: poll до пустой очереди, неготовые — возвращаем в хвост.
        // Новые записи, добавленные воркерами во время обработки, просто обработаются
        // на следующем тике; clear()/итерация по списку под нагрузкой не используется.
        PendingPos entry;
        while ((entry = queue.poll()) != null) {
            BlockPos pos = entry.pos();
            // getChunkNow отдаёт только готовый FULL-чанк, без генерации и без ожидания
            LevelChunk chunk = level.getChunkSource()
                    .getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null) {
                if (entry.attempts() < MAX_ATTEMPTS) {
                    remaining.add(new PendingPos(pos, entry.attempts() + 1));
                }
                continue;
            }
            BlockState current = chunk.getBlockState(pos);
            if (current.getBlock() instanceof CrossCollisionBlock) {
                BlockState fixed = Block.updateFromNeighbourShapes(current, level, pos);
                if (fixed != current) {
                    level.setBlock(pos, fixed, 3);
                }
            }
        }
        queue.addAll(remaining);
    }
}
