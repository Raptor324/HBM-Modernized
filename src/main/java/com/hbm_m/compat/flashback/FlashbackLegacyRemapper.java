package com.hbm_m.compat.flashback;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Remaps numeric registry/BlockState IDs when playing legacy Flashback replays
 * recorded on older hbm_m versions (e.g. 0.2.2-alpha).
 *
 * <p>Activated only on the ReplayServer thread during packet/chunk decoding when
 * the replay's {@code metadata.json} matches a known legacy {@code hbm_m} version
 * and a corresponding dump file is available.
 */
public final class FlashbackLegacyRemapper {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static final ThreadLocal<int[]> ACTIVE_DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    /** Optional manual renames from 0.2.2-alpha block IDs to 0.3.0-beta block IDs. */
    private static final Map<String, String> BLOCK_RENAMES = new HashMap<>();

    private static volatile boolean initialized = false;
    private static volatile boolean mappingAvailable = false;

    private static @Nullable BlockState[] oldIdToBlockState;
    private static int minRemappedBlockStateId = Integer.MAX_VALUE;

    private static @Nullable Object[] oldIdToBlock;
    private static int minRemappedBlockId = Integer.MAX_VALUE;

    private static @Nullable Object[] oldIdToBlockEntityType;
    private static int minRemappedBlockEntityTypeId = Integer.MAX_VALUE;

    private static @Nullable Object[] oldIdToEntityType;
    private static int minRemappedEntityTypeId = Integer.MAX_VALUE;

    private static @Nullable Object[] oldIdToItem;
    private static int minRemappedItemId = Integer.MAX_VALUE;

    private static @Nullable Object[] oldIdToParticleType;
    private static int minRemappedParticleTypeId = Integer.MAX_VALUE;

    private FlashbackLegacyRemapper() {}

    public static boolean isActive() {
        return mappingAvailable && ACTIVE_DEPTH.get()[0] > 0;
    }

    public static void enter() {
        ACTIVE_DEPTH.get()[0]++;
    }

    public static void exit() {
        int[] depth = ACTIVE_DEPTH.get();
        if (depth[0] > 0) {
            depth[0]--;
        }
    }

    public static boolean isLegacyVersion(@Nullable String hbmVersion) {
        return "0.2.2-alpha".equals(hbmVersion);
    }

    public static synchronized void ensureInitialized() {
        if (initialized) {
            return;
        }
        initialized = true;

        JsonObject dump = loadDumpJson();
        if (dump == null) {
            LOGGER.warn("[HBM-Flashback] No legacy registry dump found (checked config/hbm_022_registry_dump.json and bundled resource). Legacy replay remapping disabled.");
            return;
        }

        try {
            buildBlockStateTable(dump);
            oldIdToBlock = buildRegistryTable(dump.getAsJsonObject("blocks"), BuiltInRegistries.BLOCK, BLOCK_RENAMES);
            minRemappedBlockId = findMinKey(dump.getAsJsonObject("blocks"));

            oldIdToBlockEntityType = buildRegistryTable(dump.getAsJsonObject("block_entity_types"), BuiltInRegistries.BLOCK_ENTITY_TYPE, Map.of());
            minRemappedBlockEntityTypeId = findMinKey(dump.getAsJsonObject("block_entity_types"));

            oldIdToEntityType = buildRegistryTable(dump.getAsJsonObject("entity_types"), BuiltInRegistries.ENTITY_TYPE, Map.of());
            minRemappedEntityTypeId = findMinKey(dump.getAsJsonObject("entity_types"));

            oldIdToItem = buildRegistryTable(dump.getAsJsonObject("items"), BuiltInRegistries.ITEM, Map.of());
            minRemappedItemId = findMinKey(dump.getAsJsonObject("items"));

            oldIdToParticleType = buildRegistryTable(dump.getAsJsonObject("particle_types"), BuiltInRegistries.PARTICLE_TYPE, Map.of());
            minRemappedParticleTypeId = findMinKey(dump.getAsJsonObject("particle_types"));

            mappingAvailable = oldIdToBlockState != null;
            LOGGER.info("[HBM-Flashback] Loaded 0.2.2-alpha registry dump: blockStates={} (minId={}), blocks={}, blockEntities={}, entities={}, items={}, particles={}",
                    oldIdToBlockState != null ? oldIdToBlockState.length : 0,
                    minRemappedBlockStateId,
                    oldIdToBlock != null ? oldIdToBlock.length : 0,
                    oldIdToBlockEntityType != null ? oldIdToBlockEntityType.length : 0,
                    oldIdToEntityType != null ? oldIdToEntityType.length : 0,
                    oldIdToItem != null ? oldIdToItem.length : 0,
                    oldIdToParticleType != null ? oldIdToParticleType.length : 0);
        } catch (Exception e) {
            LOGGER.error("[HBM-Flashback] Failed to parse legacy registry dump", e);
            mappingAvailable = false;
        }
    }

    private static @Nullable JsonObject loadDumpJson() {
        Path[] candidates = new Path[] {
                Path.of("config", "hbm_022_registry_dump.json"),
                Path.of("config", "hbm_m", "hbm_022_registry_dump.json"),
                Path.of("hbm_022_registry_dump.json")
        };
        for (Path path : candidates) {
            if (Files.isRegularFile(path)) {
                try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                    LOGGER.info("[HBM-Flashback] Loading legacy dump from {}", path.toAbsolutePath());
                    return JsonParser.parseReader(reader).getAsJsonObject();
                } catch (Exception e) {
                    LOGGER.error("[HBM-Flashback] Failed reading {}", path, e);
                }
            }
        }

        try (InputStream is = getBundledDumpStream()) {
            if (is != null) {
                try (Reader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
                    LOGGER.info("[HBM-Flashback] Loading bundled legacy dump");
                    return parseJsonSkippingBom(reader);
                }
            }
        } catch (Exception e) {
            LOGGER.error("[HBM-Flashback] Failed reading bundled legacy dump", e);
        }
        return null;
    }

    private static @Nullable InputStream getBundledDumpStream() {
        InputStream is = FlashbackLegacyRemapper.class.getResourceAsStream("/assets/hbm_m/compat/hbm_022_registry_dump.json");
        if (is != null) {
            return is;
        }
        ClassLoader cl = FlashbackLegacyRemapper.class.getClassLoader();
        return cl != null ? cl.getResourceAsStream("assets/hbm_m/compat/hbm_022_registry_dump.json") : null;
    }

    private static JsonObject parseJsonSkippingBom(Reader reader) throws Exception {
        java.io.PushbackReader pb = new java.io.PushbackReader(reader, 1);
        int first = pb.read();
        if (first != -1 && first != 0xFEFF) {
            pb.unread(first);
        }
        return JsonParser.parseReader(pb).getAsJsonObject();
    }

    private static void buildBlockStateTable(JsonObject dump) {
        JsonObject statesObj = dump.getAsJsonObject("block_states");
        if (statesObj == null || statesObj.size() == 0) {
            return;
        }

        int maxId = 0;
        int minId = Integer.MAX_VALUE;
        for (String key : statesObj.keySet()) {
            int id = Integer.parseInt(key);
            if (id > maxId) maxId = id;
            if (id < minId) minId = id;
        }

        BlockState[] table = new BlockState[maxId + 1];
        int exactMatches = 0;
        int fallbackDefault = 0;
        int missingBlocks = 0;

        for (Map.Entry<String, JsonElement> entry : statesObj.entrySet()) {
            int oldId = Integer.parseInt(entry.getKey());
            String spec = entry.getValue().getAsString();
            BlockState resolved = resolveBlockState(spec);
            if (resolved != null) {
                table[oldId] = resolved;
                if (spec.indexOf('[') >= 0 && resolved == resolved.getBlock().defaultBlockState()) {
                    fallbackDefault++;
                } else {
                    exactMatches++;
                }
            } else {
                table[oldId] = Blocks.AIR.defaultBlockState();
                missingBlocks++;
            }
        }

        oldIdToBlockState = table;
        minRemappedBlockStateId = minId;
        LOGGER.info("[HBM-Flashback] BlockState table built: exact={}, defaultFallback={}, missingToAir={}",
                exactMatches, fallbackDefault, missingBlocks);
    }

    private static @Nullable BlockState resolveBlockState(String spec) {
        int bracket = spec.indexOf('[');
        String blockIdStr = bracket >= 0 ? spec.substring(0, bracket) : spec;
        String mappedIdStr = BLOCK_RENAMES.getOrDefault(blockIdStr, blockIdStr);

        ResourceLocation rl = ResourceLocation.tryParse(mappedIdStr);
        if (rl == null || !BuiltInRegistries.BLOCK.containsKey(rl)) {
            return null;
        }
        Block block = BuiltInRegistries.BLOCK.get(rl);
        BlockState state = block.defaultBlockState();

        if (bracket < 0 || !spec.endsWith("]")) {
            return state;
        }

        String propsPart = spec.substring(bracket + 1, spec.length() - 1);
        if (propsPart.isEmpty()) {
            return state;
        }

        for (String pair : propsPart.split(",")) {
            int eq = pair.indexOf('=');
            if (eq <= 0) continue;
            String propName = pair.substring(0, eq);
            String propVal = pair.substring(eq + 1);
            Property<?> prop = block.getStateDefinition().getProperty(propName);
            if (prop != null) {
                state = setPropertyValue(state, prop, propVal);
            }
        }
        return state;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Comparable<T>> BlockState setPropertyValue(BlockState state, Property<T> prop, String valueName) {
        Optional<T> parsed = prop.getValue(valueName);
        if (parsed.isPresent()) {
            return state.setValue(prop, parsed.get());
        }
        return state;
    }

    private static <T> @Nullable Object[] buildRegistryTable(
            @Nullable JsonObject obj,
            Registry<T> registry,
            Map<String, String> renames
    ) {
        if (obj == null || obj.size() == 0) {
            return null;
        }
        int maxId = 0;
        for (String key : obj.keySet()) {
            int id = Integer.parseInt(key);
            if (id > maxId) maxId = id;
        }
        Object[] table = new Object[maxId + 1];
        Arrays.fill(table, null);

        for (Map.Entry<String, JsonElement> entry : obj.entrySet()) {
            int oldId = Integer.parseInt(entry.getKey());
            String idStr = entry.getValue().getAsString();
            String mapped = renames.getOrDefault(idStr, idStr);
            ResourceLocation rl = ResourceLocation.tryParse(mapped);
            if (rl != null && registry.containsKey(rl)) {
                table[oldId] = registry.get(rl);
            }
        }
        return table;
    }

    private static int findMinKey(@Nullable JsonObject obj) {
        if (obj == null || obj.size() == 0) {
            return Integer.MAX_VALUE;
        }
        int min = Integer.MAX_VALUE;
        for (String key : obj.keySet()) {
            int id = Integer.parseInt(key);
            if (id < min) min = id;
        }
        return min;
    }

    public static @Nullable BlockState remapBlockState(int oldId) {
        if (oldId < minRemappedBlockStateId || oldIdToBlockState == null) {
            return null;
        }
        if (oldId < oldIdToBlockState.length) {
            return oldIdToBlockState[oldId];
        }
        return Blocks.AIR.defaultBlockState();
    }

    public static @Nullable Object remapRegistryEntry(Registry<?> registry, int oldId) {
        if (registry == BuiltInRegistries.BLOCK) {
            return lookup(oldIdToBlock, minRemappedBlockId, oldId);
        }
        if (registry == BuiltInRegistries.BLOCK_ENTITY_TYPE) {
            return lookup(oldIdToBlockEntityType, minRemappedBlockEntityTypeId, oldId);
        }
        if (registry == BuiltInRegistries.ENTITY_TYPE) {
            return lookup(oldIdToEntityType, minRemappedEntityTypeId, oldId);
        }
        if (registry == BuiltInRegistries.ITEM) {
            int offset = Integer.getInteger("hbm.flashbackItemIdOffset", 0);
            int lookupId = oldId + offset;
            Object hit = lookup(oldIdToItem, minRemappedItemId, lookupId);
            if (hit != null) {
                return hit;
            }
            if (oldIdToItem != null && lookupId >= minRemappedItemId && lookupId < oldIdToItem.length) {
                return Items.AIR;
            }
            return null;
        }
        if (registry == BuiltInRegistries.PARTICLE_TYPE) {
            return lookup(oldIdToParticleType, minRemappedParticleTypeId, oldId);
        }
        return null;
    }

    private static @Nullable Object lookup(@Nullable Object[] table, int minId, int oldId) {
        if (table == null || oldId < minId || oldId >= table.length) {
            return null;
        }
        return table[oldId];
    }
}
