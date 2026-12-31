package com.hbm_m.worldimport.chunk;

import com.hbm_m.block.rail.RailDummyableBlock;
import com.hbm_m.interfaces.IMultiblockController;
import com.hbm_m.worldimport.api.WorldImportExtension;
import com.hbm_m.worldimport.api.WorldImportExtensions;
import com.hbm_m.worldimport.engine.ImportIoCompat;
import com.hbm_m.worldimport.engine.SpaceDataConverter;
import com.hbm_m.worldimport.engine.SpaceImportPlan;
import com.hbm_m.worldimport.engine.ImportProgress;
import com.hbm_m.worldimport.engine.PackedSection;
import com.hbm_m.worldimport.item.ItemStackConverter;
import com.hbm_m.worldimport.machine.MachineConverterRegistry;
import com.hbm_m.worldimport.multiblock.MultiblockFootprintSolver;
import com.hbm_m.worldimport.table.BlockMappingTable;
import com.hbm_m.worldimport.table.ImportTables;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure thread-safe terrain chunk NBT converter.
 * Never instantiates {@code BlockEntity} or accesses {@code ServerLevel} / {@code HolderLookup.Provider}.
 */
public final class ChunkConverter {

    private static final List<String> GENERIC_STACK_LISTS = List.of("Items", "Inventory");

    private ChunkConverter() {}

    public static @Nullable CompoundTag convertChunk(
            String dimId,
            CompoundTag chunk,
            ImportTables tables,
            Map<Long, List<Long>> cellsByCore,
            Map<Long, Float> radiationByChunk,
            ListTag liveQueueOut,
            ListTag leftovers,
            ImportProgress progress
    ) {
        int cx = chunk.getInt("xPos");
        int cz = chunk.getInt("zPos");
        long chunkKey = ChunkPos.asLong(cx, cz);

        // Preserve addon machines before the loader discards unregistered block entities.
        // Leave planetary terrain in place until the dimension plan can be applied.
        ListTag blockEntities = chunk.getList("block_entities", Tag.TAG_COMPOUND);
        for (int i = 0; i < blockEntities.size(); i++) {
            CompoundTag original = blockEntities.getCompound(i);
            String id = original.getString("id");
            if (id.startsWith("ntmspace:")) {
                park(leftovers, "space_machine", dimId + " " + original.getInt("x") + ","
                        + original.getInt("y") + "," + original.getInt("z"), id, original.copy());
            }
        }
        boolean hasSource = mentionsSource(chunk);
        Float chunkRad = radiationByChunk.get(chunkKey);
        if (!hasSource && chunkRad == null) {
            return null;
        }

        boolean changed = false;

        // Track open fluid valves so their blockstate flag moves into BE ValveOpen.
        Set<Long> openValves = new HashSet<>();
        Map<Long, CompoundTag> beByPos = new HashMap<>();
        for (int i = 0; i < blockEntities.size(); i++) {
            CompoundTag be = blockEntities.getCompound(i);
            long posLong = BlockPos.asLong(be.getInt("x"), be.getInt("y"), be.getInt("z"));
            beByPos.put(posLong, be);
        }

        Map<Long, BlockMappingTable.Result> convertedBlocks = new HashMap<>();
        ListTag sections = chunk.getList("sections", Tag.TAG_COMPOUND);
        for (int si = 0; si < sections.size(); si++) {
            CompoundTag section = sections.getCompound(si);
            int sy = section.getByte("Y");

            if (section.contains("block_states", Tag.TAG_COMPOUND)) {
                CompoundTag states = section.getCompound("block_states");
                if (convertSectionBlocks(dimId, cx, sy, cz, states, tables, cellsByCore, beByPos, convertedBlocks, openValves, liveQueueOut, leftovers)) {
                    changed = true;
                }
            }
            if (section.contains("biomes", Tag.TAG_COMPOUND)) {
                if (convertBiomes(section.getCompound("biomes"), tables)) {
                    changed = true;
                }
            }
        }

        // Sections may have removed every proxy in a chunk whose core is across the border.
        // In that case the original list must still be replaced by an empty list.
        if (!blockEntities.isEmpty()) {
            ListTag outBes = new ListTag();
            for (Map.Entry<Long, CompoundTag> entry : beByPos.entrySet()) {
                long posLong = entry.getKey();
                CompoundTag be = entry.getValue();
                String beId = be.getString("id");
                BlockPos pos = BlockPos.of(posLong);
                String where = dimId + " " + pos.getX() + "," + pos.getY() + "," + pos.getZ();

                if (SpaceDataConverter.source(beId)) {
                    if (SpaceDataConverter.machine(be, tables, leftovers, where)) {
                        outBes.add(be);
                        progress.machinesConverted.incrementAndGet();
                    }
                    changed = true;
                } else if (ImportTables.isSourceId(beId)) {
                    String targetBeId = tables.blockEntities.get(beId);
                    // Generic doors share a source entity, but the block owns the target geometry.
                    String declaration = null;
                    if (("hbm:door_generic".equals(beId) || "hbm_m:door".equals(targetBeId))
                            && convertedBlocks.containsKey(posLong)) {
                        String blockId = convertedBlocks.get(posLong).targetId();
                        ResourceLocation id = ResourceLocation.tryParse(blockId);
                        if ("hbm_m:transition_seal".equals(blockId)) {
                            targetBeId = "hbm_m:transition_seal_be";
                        } else if (id != null && BuiltInRegistries.BLOCK.get(id) instanceof com.hbm_m.block.decorations.DoorBlock door
                                && com.hbm_m.blockentity.ModBlockEntities.DOOR_ENTITY.get().isValid(door.defaultBlockState())) {
                            targetBeId = "hbm_m:door";
                            declaration = door.getDoorDeclId();
                        }
                    }
                    if (targetBeId == null || targetBeId.isEmpty()) {
                        park(leftovers, "block_entity", where, beId, be);
                        progress.leftoversParked.incrementAndGet();
                        changed = true;
                        continue;
                    }
                    CompoundTag converted = MachineConverterRegistry.convert(be, targetBeId, tables, where, leftovers);
                    if (declaration != null) converted.putString("doorDeclId", declaration);
                    if (openValves.contains(posLong) && targetBeId.endsWith("fluid_valve_be")) {
                        converted.putBoolean("ValveOpen", true);
                    }
                    outBes.add(converted);
                    progress.machinesConverted.incrementAndGet();
                    changed = true;
                } else {
                    if (convertGenericStacks(be, tables, where, leftovers)) {
                        changed = true;
                    }
                    outBes.add(be);
                }
            }
            chunk.put("block_entities", outBes);
        }

        // Scheduled ticks
        changed |= convertTicks(chunk, "block_ticks", tables, false);
        changed |= convertTicks(chunk, "fluid_ticks", tables, true);

        // Remove/park external structure starts
        changed |= parkStructures(dimId, cx, cz, chunk, leftovers);

        if (SpaceImportPlan.enabled()) changed |= SpaceDataConverter.rewrite(chunk);

        // Apply safely aggregated chunk radiation
        if (chunkRad != null && chunkRad > 0.0f) {
            ImportIoCompat.writeChunkRadiationTag(chunk, chunkRad);
            changed = true;
        }

        for (WorldImportExtension ext : WorldImportExtensions.all()) {
            ext.onChunkConverted(dimId, chunk);
        }

        if (changed) {
            progress.chunksConverted.incrementAndGet();
            return chunk;
        }
        return null;
    }

    private static boolean convertSectionBlocks(
            String dimId,
            int cx,
            int sy,
            int cz,
            CompoundTag states,
            ImportTables tables,
            Map<Long, List<Long>> cellsByCore,
            Map<Long, CompoundTag> beByPos,
            Map<Long, BlockMappingTable.Result> convertedBlocks,
            Set<Long> openValves,
            ListTag liveQueueOut,
            ListTag leftovers
    ) {
        ListTag origPalette = states.getList("palette", Tag.TAG_COMPOUND);
        boolean anySource = false;
        BlockMappingTable.Result[] results = new BlockMappingTable.Result[origPalette.size()];
        for (int i = 0; i < origPalette.size(); i++) {
            CompoundTag entry = origPalette.getCompound(i);
            if (SpaceDataConverter.source(entry.getString("Name"))) {
                results[i] = SpaceDataConverter.block(entry, dimId);
                anySource = true;
            } else if (ImportTables.isSourceId(entry.getString("Name"))) {
                results[i] = tables.blocks.convert(entry);
                anySource = true;
            }
            if (results[i] != null) normalizeControllerFacing(results[i]);
        }
        if (!anySource) return false;

        PackedSection packed = new PackedSection(states);
        for (int b = 0; b < PackedSection.SIZE; b++) {
            int pIdx = packed.index[b];
            BlockMappingTable.Result result = (pIdx >= 0 && pIdx < results.length) ? results[pIdx] : null;
            if (result == null) continue;

            CompoundTag orig = origPalette.getCompound(pIdx);
            int x = (cx << 4) + (b & 15);
            int y = (sy << 4) + (b >> 8);
            int z = (cz << 4) + ((b >> 4) & 15);
            long posLong = BlockPos.asLong(x, y, z);
            BlockPos pos = new BlockPos(x, y, z);
            String where = dimId + " " + x + "," + y + "," + z;

            if ("hbm:fluid_valve".equals(orig.getString("Name"))
                    && "true".equals(orig.getCompound("Properties").getString("open"))) {
                openValves.add(posLong);
            }

            switch (result.action()) {
                case PARK -> {
                    CompoundTag kept = new CompoundTag();
                    kept.put("state", orig.copy());
                    CompoundTag be = beByPos.remove(posLong);
                    if (be != null) kept.put("block_entity", be);
                    park(leftovers, "block", where, orig.getString("Name"), kept);
                }
                case CELL, AIR -> {
                    beByPos.remove(posLong);
                }
                case MAP, CORE -> {
                    String targetId = result.targetId();
                    if (isMultiblockController(targetId)) {
                        List<Long> cloud = cellsByCore.get(posLong);
                        Direction currentFacing = readHorizontalFacing(result.state());
                        Direction solved = MultiblockFootprintSolver.solveFacingForBlockId(targetId, pos, currentFacing, cloud);
                        if (solved != null && solved != currentFacing) {
                            CompoundTag adjusted = result.state().copy();
                            CompoundTag props = adjusted.getCompound("Properties").copy();
                            props.putString("facing", solved.getSerializedName());
                            adjusted.put("Properties", props);
                            packed.palette.add(adjusted);
                            packed.index[b] = packed.palette.size() - 1;
                        }
                        CompoundTag rec = new CompoundTag();
                        rec.putString("kind", "rebuild_multiblock");
                        rec.putString("dim", dimId);
                        rec.putLong("pos", posLong);
                        rec.putString("block", targetId);
                        if (BuiltInRegistries.BLOCK.get(ResourceLocation.tryParse(targetId)) instanceof RailDummyableBlock) {
                            if (cloud != null) rec.putLongArray("railCells", cloud.stream().mapToLong(Long::longValue).toArray());
                        }
                        synchronized (liveQueueOut) {
                            liveQueueOut.add(rec);
                        }
                    }
                }
            }
            convertedBlocks.put(posLong, result);
        }

        // Replace mapped original palette entries.
        for (int i = 0; i < results.length; i++) {
            if (results[i] != null) {
                CompoundTag mapped = results[i].state().copy();
                ResourceLocation id = ResourceLocation.tryParse(mapped.getString("Name"));
                if (id != null && BuiltInRegistries.BLOCK.get(id) instanceof RailDummyableBlock) {
                    // Rail cores encode direction as 12..15. Values 0..5 denote links.
                    Direction facing = readHorizontalFacing(mapped);
                    CompoundTag props = new CompoundTag();
                    props.putString("meta", Integer.toString(RailDummyableBlock.offset + facing.get3DDataValue()));
                    mapped.put("Properties", props);
                }
                packed.palette.set(i, mapped);
            }
        }
        packed.store(states);
        return true;
    }

    private static boolean isMultiblockController(String blockId) {
        ResourceLocation rl = ResourceLocation.tryParse(blockId);
        if (rl == null || !BuiltInRegistries.BLOCK.containsKey(rl)) return false;
        Block block = BuiltInRegistries.BLOCK.get(rl);
        return block instanceof IMultiblockController
                || block instanceof RailDummyableBlock
                || block instanceof com.hbm_m.block.machines.MachineCraneSplitterBlock
                || block instanceof com.hbm_m.block.machines.rbmk.RBMKAutoloaderBlock;
    }

    private static void normalizeControllerFacing(BlockMappingTable.Result result) {
        // Some controllers save the legacy six-face index even for horizontal models.
        CompoundTag props = result.state().getCompound("Properties");
        String f = props.getString("facing");
        if (f.length() != 1 || f.charAt(0) < '2' || f.charAt(0) > '5') return;
        if (isMultiblockController(result.targetId())) {
            props.putString("facing", Direction.from3DDataValue(f.charAt(0) - '0').getSerializedName());
        }
    }

    private static Direction readHorizontalFacing(CompoundTag state) {
        String f = state.getCompound("Properties").getString("facing");
        Direction d = Direction.byName(f);
        return (d != null && d.getAxis().isHorizontal()) ? d : Direction.NORTH;
    }

    private static boolean convertBiomes(CompoundTag biomes, ImportTables tables) {
        ListTag palette = biomes.getList("palette", Tag.TAG_STRING);
        boolean changed = false;
        for (int i = 0; i < palette.size(); i++) {
            String id = palette.getString(i);
            if (!ImportTables.isSourceId(id)) continue;
            String mapped = tables.biomes.get(id);
            palette.set(i, StringTag.valueOf(mapped != null ? mapped : "minecraft:plains"));
            changed = true;
        }
        return changed;
    }

    private static boolean convertTicks(CompoundTag chunk, String key, ImportTables tables, boolean fluid) {
        ListTag ticks = chunk.getList(key, Tag.TAG_COMPOUND);
        boolean changed = false;
        for (int i = ticks.size() - 1; i >= 0; i--) {
            CompoundTag tick = ticks.getCompound(i);
            String id = tick.getString("i");
            if (!ImportTables.isSourceId(id)) continue;
            String to = fluid ? tables.mapFluid(id) : tables.blocks.targetOf(id);
            if (to == null || to.isEmpty() || to.equals("minecraft:empty")) {
                ticks.remove(i);
            } else {
                tick.putString("i", to);
            }
            changed = true;
        }
        return changed;
    }

    private static boolean parkStructures(String dimId, int cx, int cz, CompoundTag chunk, ListTag leftovers) {
        if (!chunk.contains("structures", Tag.TAG_COMPOUND)) return false;
        CompoundTag structures = chunk.getCompound("structures");
        boolean changed = false;
        CompoundTag starts = structures.getCompound("starts");
        for (String key : List.copyOf(starts.getAllKeys())) {
            if (!ImportTables.isSourceId(key)) continue;
            park(leftovers, "structure_start", dimId + " chunk " + cx + "," + cz, key, starts.get(key));
            starts.remove(key);
            changed = true;
        }
        CompoundTag refs = structures.getCompound("References");
        for (String key : List.copyOf(refs.getAllKeys())) {
            if (!ImportTables.isSourceId(key)) continue;
            refs.remove(key);
            changed = true;
        }
        return changed;
    }

    private static boolean convertGenericStacks(CompoundTag holder, ImportTables tables, String where, ListTag leftovers) {
        boolean changed = false;
        for (String key : GENERIC_STACK_LISTS) {
            if (holder.contains(key, Tag.TAG_LIST)) {
                changed |= ItemStackConverter.convertStackListInPlace(holder.getList(key, Tag.TAG_COMPOUND), tables, where + " " + key, leftovers);
            }
        }
        for (String key : List.of("Item", "item", "RecordItem", "Book")) {
            if (holder.contains(key, Tag.TAG_COMPOUND)) {
                CompoundTag saved = holder.getCompound(key);
                CompoundTag conv = ItemStackConverter.convertStack(saved, tables, where + " " + key, leftovers);
                if (conv == null) {
                    holder.remove(key);
                    changed = true;
                } else if (!conv.equals(saved)) {
                    holder.put(key, conv);
                    changed = true;
                }
            }
        }
        return ItemStackConverter.convertEmbeddedStacks(holder, tables, where, leftovers) || changed;
    }

    public static boolean mentionsSource(Tag tag) {
        if (tag instanceof StringTag s) return ImportTables.isSourceId(ImportIoCompat.asString(s)) || SpaceDataConverter.source(ImportIoCompat.asString(s));
        if (tag instanceof CompoundTag c) {
            for (String key : c.getAllKeys()) {
                if (ImportTables.isSourceId(key) || mentionsSource(c.get(key))) return true;
            }
        } else if (tag instanceof ListTag list) {
            for (int i = 0; i < list.size(); i++) {
                if (mentionsSource(list.get(i))) return true;
            }
        }
        return false;
    }

    private static void park(ListTag leftovers, String kind, String where, String id, Tag nbt) {
        CompoundTag rec = new CompoundTag();
        rec.putString("kind", kind);
        rec.putString("where", where);
        rec.putString("id", id);
        if (nbt != null) rec.put("nbt", nbt.copy());
        leftovers.add(rec);
    }
}
