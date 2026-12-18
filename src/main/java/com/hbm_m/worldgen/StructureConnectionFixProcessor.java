package com.hbm_m.worldgen;

import com.hbm_m.explosion.BlastChunkUtil;
import net.minecraft.world.level.ChunkPos;
import com.hbm_m.interfaces.IMultiblockController;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

import java.util.LinkedHashMap;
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
        Block block = info2.state().getBlock();
        if (level instanceof net.minecraft.world.level.LevelAccessor accessor
                && (block instanceof com.hbm_m.block.generic.BlockHazard
                        || block instanceof com.hbm_m.block.generic.BarrelYellowBlock
                        || block instanceof com.hbm_m.block.generic.BlockHazardFalling
                        || block instanceof com.hbm_m.block.generic.BlockOreRad)) {
            accessor.scheduleTick(info2.pos(), block, 20);
        }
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

    /**
     * Alle Bloecke eines Stuecks kommen hier zusammen an: Positionen schon gedreht, Zustaende noch nicht.
     *
     * <p><b>Tueren</b> (Issue #250/#253): Der Konverter hat jede Haelfte einzeln aus ihrer 1.7.10-Meta uebersetzt. Unten
     * steht nur Ausrichtung/offen, oben nur Scharnier (Bit 0) und powered (Bit 1); in den NBT ist die untere Haelfte
     * deshalb immer {@code hinge=left}, die obere zufaellig ausgerichtet. Wie {@code DoorBlock.updateShape} bekommt jede
     * Haelfte Ausrichtung/offen von unten und Scharnier/powered von oben. Fehlt die obere Haelfte, wird sie ergaenzt.</p>
     *
     * <p><b>Mehrbloecke</b>: Ausrichtung des Kerns nachdrehen und fehlende Teile setzen.</p>
     */
    @Override
    public List<StructureBlockInfo> finalizeProcessing(net.minecraft.world.level.ServerLevelAccessor level, BlockPos origin, BlockPos pivot,
            List<StructureBlockInfo> original, List<StructureBlockInfo> placed, StructurePlaceSettings settings) {
        if (placed.stream().noneMatch(i -> i.state().getBlock() instanceof DoorBlock
                || i.state().getBlock() instanceof IMultiblockController)) return placed;

        Map<BlockPos, StructureBlockInfo> cells = new LinkedHashMap<>();
        for (var info : placed) cells.put(info.pos(), info);
        for (var info : placed) {
            BlockState state = info.state();
            BlockPos core = info.pos();
            if (cells.get(core) != info) continue;
            if (state.getBlock() instanceof DoorBlock && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
                BlockPos above = core.above();
                var old = cells.get(above);
                if (old != null && old.state().is(state.getBlock())) {
                    if (old.state().getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) {
                        state = state.setValue(DoorBlock.HINGE, old.state().getValue(DoorBlock.HINGE))
                                .setValue(DoorBlock.POWERED, old.state().getValue(DoorBlock.POWERED));
                        cells.put(core, new StructureBlockInfo(core, state, info.nbt()));
                    }
                } else if (old != null && !old.state().isAir()) {
                    continue; // ueber der Tuer steht ein anderer Block - nichts anfassen
                }
                cells.put(above, new StructureBlockInfo(above, state.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), null));
                continue;
            }
            var facingKey = HorizontalDirectionalBlock.FACING;
            if (!(state.getBlock() instanceof IMultiblockController controller) || !state.hasProperty(facingKey)) continue;
            var helper = controller.getStructureHelper();
            if (helper == null) continue;
            var facing = state.getValue(facingKey);
            var rotation = settings.getRotation();
            var rotated = rotation.rotate(facing);
            if (state.rotate(rotation).getValue(facingKey) != rotated) {
                cells.put(core, new StructureBlockInfo(core, state.setValue(facingKey, rotated), info.nbt()));
            }
            BlockState part = helper.createPhantomState(facing);
            if (part.rotate(rotation).getValue(facingKey) != rotated) part = part.setValue(facingKey, rotated);
            for (BlockPos grid : helper.getStructureMap().keySet()) {
                BlockPos pos = helper.getRotatedPos(core, grid, rotated);
                if (pos.equals(core)) continue;
                var old = cells.get(pos);
                if (old != null && !old.state().isAir()) continue;
                CompoundTag tag = new CompoundTag();
                tag.putLong("LocalOffset", grid.subtract(helper.getControllerOffset()).asLong());
                cells.put(pos, new StructureBlockInfo(pos, part, tag));
            }
        }
        return new ArrayList<>(cells.values());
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
     * managedBlock). {@code BlastChunkUtil.liveChunkNow} отдаёт чанк только если он
     * FULL и всё ещё держит ticket level ≤ 33, иначе позиция просто откладывается.
     * {@code getChunkNow} для этого слабее: чанк, покидающий тикет-граф, держит свой
     * LevelChunk до level 45, и setBlock по нему возобновляет каскад апдейтов.
     */
    public static void tick(ServerLevel level) {
        Queue<PendingPos> queue = PENDING.get(level.dimension());
        if (queue == null || queue.isEmpty()) return;
        List<PendingPos> remaining = new ArrayList<>();
        // Bound both the retry list and the time spent while generators keep appending.
        long deadline = System.nanoTime() + 1_000_000L;
        int budget = 512;
        // Новые записи, добавленные воркерами во время обработки, просто обработаются
        // на следующем тике; clear()/итерация по списку под нагрузкой не используется.
        PendingPos entry;
        while (budget-- > 0 && System.nanoTime() < deadline && (entry = queue.poll()) != null) {
            BlockPos pos = entry.pos();
            LevelChunk chunk = BlastChunkUtil.liveChunkNow(level,
                    ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4));
            if (chunk == null) {
                if (entry.attempts() < MAX_ATTEMPTS) {
                    remaining.add(new PendingPos(pos, entry.attempts() + 1));
                }
                continue;
            }
            BlockState current = chunk.getBlockState(pos);
            if (current.getBlock() instanceof CrossCollisionBlock) {
                // updateFromNeighbourShapes reads through Level, including across chunk
                // borders. Keep one extra cell for shape implementations reading neighbours.
                if (!readyForUpdate(level, pos)) {
                    if (entry.attempts() < MAX_ATTEMPTS) {
                        remaining.add(new PendingPos(pos, entry.attempts() + 1));
                    }
                    continue;
                }
                BlockState fixed = Block.updateFromNeighbourShapes(current, level, pos);
                if (fixed != current) {
                    // Every structure connector is queued independently. Propagating
                    // shape updates here can synchronously load distant chunks.
                    level.setBlock(pos, fixed, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }
        queue.addAll(remaining);
    }

    private static boolean readyForUpdate(ServerLevel level, BlockPos pos) {
        int x = pos.getX(), z = pos.getZ();
        int cx = x >> 4, cz = z >> 4;
        for (int i = (x - 2) >> 4; i <= (x + 2) >> 4; i++) {
            for (int j = (z - 2) >> 4; j <= (z + 2) >> 4; j++) {
                if ((i != cx || j != cz) && BlastChunkUtil.liveChunkNow(level, ChunkPos.asLong(i, j)) == null)
                    return false;
            }
        }
        return true;
    }
}
