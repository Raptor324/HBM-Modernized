package com.hbm_m.worldimport.item;

import com.hbm_m.worldimport.table.ImportTables;
import com.hbm_m.worldimport.table.ItemMappingTable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure thread-safe NBT-to-NBT ItemStack converter.
 * Supports reading both 1.20.1 ({@code tag."hbm:*"} / {@code Count}) and 1.21.1+
 * ({@code components."hbm:*"} / {@code count}) formats, and writes stacks matching the
 * running Minecraft version's storage format (matching {@code StackNbt}).
 */
public final class ItemStackConverter {

    private static final Set<String> VANILLA_TAG_KEYS = Set.of(
            "Damage", "Enchantments", "StoredEnchantments", "display",
            "RepairCost", "Unbreakable", "HideFlags", "Trim"
    );

    private static final Map<String, String> CELL_FLUID_ITEMS = Map.ofEntries(
            Map.entry("hbm:aschrab", "hbm_m:cell_anti_schrabidium"),
            Map.entry("hbm:amat", "hbm_m:cell_antimatter"),
            Map.entry("hbm:deuterium", "hbm_m:cell_deuterium"),
            Map.entry("hbm:puf6", "hbm_m:cell_puf6"),
            Map.entry("hbm:sas3", "hbm_m:cell_sas3"),
            Map.entry("hbm:tritium", "hbm_m:cell_tritium"),
            Map.entry("hbm:uf6", "hbm_m:cell_uf6")
    );

    private static final Map<String, Long> FULL_ARMOR_CHARGE = Map.ofEntries(
            Map.entry("hbm_m:t45_helmet", 1_000_000L),
            Map.entry("hbm_m:t45_plate", 1_000_000L),
            Map.entry("hbm_m:t45_legs", 1_000_000L),
            Map.entry("hbm_m:t45_boots", 1_000_000L),
            Map.entry("hbm_m:ajr_helmet", 10_000_000L),
            Map.entry("hbm_m:ajr_plate", 10_000_000L),
            Map.entry("hbm_m:ajr_legs", 10_000_000L),
            Map.entry("hbm_m:ajr_boots", 10_000_000L),
            Map.entry("hbm_m:dnt_helmet", 100_000_000L),
            Map.entry("hbm_m:dnt_plate", 100_000_000L),
            Map.entry("hbm_m:dnt_legs", 100_000_000L),
            Map.entry("hbm_m:dnt_boots", 100_000_000L)
    );

    private ItemStackConverter() {}

    /**
     * Converts one saved stack tag in pure NBT mode.
     *
     * @return converted stack tag (preserving {@code Slot} if present), or {@code null} if parked into {@code leftovers}
     */
    public static @Nullable CompoundTag convertStack(
            CompoundTag saved,
            ImportTables tables,
            String where,
            ListTag leftovers
    ) {
        if (saved == null || saved.isEmpty()) return saved;
        String id = saved.getString("id");
        if (id.isEmpty() || id.equals("minecraft:air")) return saved;

        if (!ImportTables.isSourceId(id)) {
            CompoundTag copy = saved.copy();
            convertNestedContainers(copy, tables, where + " " + id, leftovers);
            return copy;
        }

        int count = saved.contains("count") ? saved.getInt("count") : saved.getByte("Count") & 0xFF;
        if (count <= 0) count = 1;

        CompoundTag srcData = extractSourceData(saved);
        String targetId = resolveTargetId(id, srcData, tables);
        if (targetId == null || !isItemRegisteredOrKnown(targetId)) {
            park(leftovers, "stack", where, id, saved);
            return null;
        }

        CompoundTag out = new CompoundTag();
        out.putString("id", targetId);
        //? if < 1.21.1 {
        out.putByte("Count", (byte) Math.min(127, count));
        //?} else {
        /*out.putInt("count", count);
        *///?}
        if (saved.contains("Slot")) {
            out.put("Slot", saved.get("Slot").copy());
        }

        CompoundTag dstCustom = new CompoundTag();
        CompoundTag lost = new CompoundTag();

        convertDataKeys(id, targetId, srcData, dstCustom, lost, tables, where, leftovers);

        // Preserve vanilla keys/components.
        //? if < 1.21.1 {
        if (saved.contains("tag", Tag.TAG_COMPOUND)) {
            CompoundTag fromTag = saved.getCompound("tag");
            for (String key : VANILLA_TAG_KEYS) {
                if (fromTag.contains(key)) {
                    dstCustom.put(key, fromTag.get(key).copy());
                }
            }
        }
        if (!dstCustom.isEmpty()) {
            out.put("tag", dstCustom);
        }
        //?} else {
        /*CompoundTag outComponents = new CompoundTag();
        if (saved.contains("components", Tag.TAG_COMPOUND)) {
            CompoundTag fromComp = saved.getCompound("components");
            for (String key : fromComp.getAllKeys()) {
                if (key.startsWith("minecraft:") && !key.equals("minecraft:custom_data") && !key.equals("minecraft:container")) {
                    outComponents.put(key, fromComp.get(key).copy());
                }
            }
        }
        if (!dstCustom.isEmpty()) {
            outComponents.put("minecraft:custom_data", dstCustom);
        }
        if (!outComponents.isEmpty()) {
            out.put("components", outComponents);
        }
        *///?}

        if (!lost.isEmpty()) {
            park(leftovers, "stack_data", where, id, lost);
        }
        return out;
    }

    public static boolean convertStackListInPlace(ListTag list, ImportTables tables, String where, ListTag leftovers) {
        boolean changed = false;
        for (int i = list.size() - 1; i >= 0; i--) {
            if (!(list.get(i) instanceof CompoundTag saved)) continue;
            CompoundTag converted = convertStack(saved, tables, where, leftovers);
            if (converted == null) {
                list.remove(i);
                changed = true;
            } else if (!converted.equals(saved)) {
                list.set(i, converted);
                changed = true;
            }
        }
        return changed;
    }

    private static @Nullable String resolveTargetId(String sourceId, CompoundTag srcData, ImportTables tables) {
        if ("hbm:cell".equals(sourceId)) {
            String fluid = srcData.getString("hbm:fluid");
            if (fluid.isEmpty()) {
                return tables.items.targetOf("hbm:cell_empty") != null ? "hbm_m:cell_empty" : "hbm_m:cell";
            }
            String specific = CELL_FLUID_ITEMS.get(fluid);
            if (specific != null) return specific;
            return tables.items.targetOf(sourceId);
        }
        ItemMappingTable.Row row = tables.items.get(sourceId);
        if (row == null || row.mode() == ItemMappingTable.Mode.PARK || row.targetId().isEmpty()) {
            return null;
        }
        return row.targetId();
    }

    private static boolean isItemRegisteredOrKnown(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) return false;
        return BuiltInRegistries.ITEM.containsKey(rl);
    }

    private static CompoundTag extractSourceData(CompoundTag saved) {
        CompoundTag combined = new CompoundTag();
        if (saved.contains("components", Tag.TAG_COMPOUND)) {
            CompoundTag comps = saved.getCompound("components");
            for (String key : comps.getAllKeys()) {
                if (key.startsWith("hbm:")) {
                    combined.put(key, comps.get(key).copy());
                } else if (key.equals("minecraft:custom_data") && comps.contains(key, Tag.TAG_COMPOUND)) {
                    CompoundTag cd = comps.getCompound(key);
                    for (String ck : cd.getAllKeys()) {
                        combined.put(ck, cd.get(ck).copy());
                    }
                }
            }
        }
        if (saved.contains("tag", Tag.TAG_COMPOUND)) {
            CompoundTag tag = saved.getCompound("tag");
            for (String key : tag.getAllKeys()) {
                if (!VANILLA_TAG_KEYS.contains(key)) {
                    combined.put(key, tag.get(key).copy());
                }
            }
        }
        return combined;
    }

    private static void convertDataKeys(
            String sourceId,
            String targetId,
            CompoundTag src,
            CompoundTag dst,
            CompoundTag lost,
            ImportTables tables,
            String where,
            ListTag leftovers
    ) {
        // Battery charge: absent means 0.
        if (src.contains("hbm:battery_charge")) {
            dst.putLong("energy", Math.max(0L, src.getLong("hbm:battery_charge")));
        } else if (sourceId.contains("battery") || sourceId.contains("capacitor")) {
            dst.putLong("energy", 0L);
        }

        // Armor charge: absent in source means FULL charge.
        if (src.contains("hbm:armor_charge")) {
            dst.putLong("charge", Math.max(0L, src.getLong("hbm:armor_charge")));
        } else if (FULL_ARMOR_CHARGE.containsKey(targetId)) {
            dst.putLong("charge", FULL_ARMOR_CHARGE.get(targetId));
        }

        // Fluid container data (non-cell containers).
        if (!"hbm:cell".equals(sourceId) && (src.contains("hbm:fluid") || src.contains("hbm:fluid_amount"))) {
            String mappedFluid = tables.mapFluid(src.getString("hbm:fluid"));
            CompoundTag fluidTag = new CompoundTag();
            fluidTag.putString("id", mappedFluid);
            fluidTag.putLong("amount", Math.max(0L, src.getInt("hbm:fluid_amount")));
            dst.put("Fluid", fluidTag);
        }

        // Fluid identifier pair.
        if (src.contains("hbm:fluid_identifier", Tag.TAG_COMPOUND)) {
            CompoundTag fi = src.getCompound("hbm:fluid_identifier");
            dst.putString("fluid1", stripFluidNamespace(tables.mapFluid(fi.getString("primary"))));
            dst.putString("fluid2", stripFluidNamespace(tables.mapFluid(fi.getString("secondary"))));
        }

        // RBMK fuel rod wear.
        if (src.contains("hbm:rbmk_fuel", Tag.TAG_COMPOUND)) {
            CompoundTag fuel = src.getCompound("hbm:rbmk_fuel");
            dst.putDouble("yield", fuel.getDouble("yield"));
            dst.putDouble("xenon", fuel.getDouble("xenon"));
            dst.putDouble("core", fuel.getDouble("core"));
            dst.putDouble("hull", fuel.getDouble("hull"));
        }

        // ZIRNOX fuel rod life.
        if (src.contains("hbm:zirnox_life")) {
            dst.putInt("life", src.getInt("hbm:zirnox_life"));
        }

        // Detonator target.
        if (src.contains("hbm:detonator_target", Tag.TAG_INT_ARRAY)) {
            int[] arr = src.getIntArray("hbm:detonator_target");
            if (arr.length == 3) {
                dst.putInt("DetPosX", arr[0]);
                dst.putInt("DetPosY", arr[1]);
                dst.putInt("DetPosZ", arr[2]);
                dst.putBoolean("HasTarget", true);
            }
        }

        // Designator target.
        if (src.contains("hbm:designator_x") && src.contains("hbm:designator_z")) {
            dst.putInt("xCoord", src.getInt("hbm:designator_x"));
            dst.putInt("zCoord", src.getInt("hbm:designator_z"));
        }

        // Satellite chip frequency.
        if (src.contains("hbm:sat_frequency")) {
            dst.putInt("freq", src.getInt("hbm:sat_frequency"));
        }

        // Dynamic blueprint pool.
        if (src.contains("hbm:blueprint_pool", Tag.TAG_STRING)) {
            dst.putString("blueprintPool", src.getString("hbm:blueprint_pool"));
        }

        // Armor modules.
        if (src.contains("hbm:armor_mods")) {
            CompoundTag modsOut = new CompoundTag();
            Tag rawMods = src.get("hbm:armor_mods");
            if (rawMods instanceof ListTag list) {
                for (int i = 0; i < list.size(); i++) {
                    CompoundTag entry = list.getCompound(i);
                    int slot = entry.contains("slot") ? entry.getInt("slot") : i;
                    CompoundTag stackTag = entry.contains("item", Tag.TAG_COMPOUND) ? entry.getCompound("item") : entry;
                    CompoundTag conv = convertStack(stackTag, tables, where + " armor_mod " + slot, leftovers);
                    if (conv != null) {
                        modsOut.put("mod_slot_" + slot, conv);
                    }
                }
            } else if (rawMods instanceof CompoundTag compound) {
                for (String key : compound.getAllKeys()) {
                    if (compound.contains(key, Tag.TAG_COMPOUND)) {
                        CompoundTag conv = convertStack(compound.getCompound(key), tables, where + " armor_mod " + key, leftovers);
                        if (conv != null) {
                            modsOut.put(key, conv);
                        }
                    }
                }
            }
            if (!modsOut.isEmpty()) {
                dst.put("hbm_armor_mods", modsOut);
            }
        }

        // Carried BlockEntityTag (crates / batteries).
        if (src.contains("BlockEntityTag", Tag.TAG_COMPOUND)) {
            CompoundTag be = src.getCompound("BlockEntityTag").copy();
            if (be.contains("power")) {
                be.putLong("energy", be.getLong("power"));
                be.remove("power");
            }
            if (be.contains("inventory", Tag.TAG_COMPOUND)) {
                CompoundTag inv = be.getCompound("inventory");
                if (inv.contains("Items", Tag.TAG_LIST)) {
                    convertStackListInPlace(inv.getList("Items", Tag.TAG_COMPOUND), tables, where + " carried", leftovers);
                }
            }
            if (be.contains("Items", Tag.TAG_LIST)) {
                convertStackListInPlace(be.getList("Items", Tag.TAG_COMPOUND), tables, where + " carried", leftovers);
            }
            dst.put("BlockEntityTag", be);
        }

        // Park any unrecognized hbm:* keys.
        Set<String> handled = Set.of(
                "hbm:battery_charge", "hbm:armor_charge", "hbm:fluid", "hbm:fluid_amount",
                "hbm:fluid_identifier", "hbm:rbmk_fuel", "hbm:zirnox_life",
                "hbm:detonator_target", "hbm:designator_x", "hbm:designator_z",
                "hbm:sat_frequency", "hbm:blueprint_pool", "hbm:armor_mods", "BlockEntityTag"
        );
        for (String key : src.getAllKeys()) {
            if (!handled.contains(key) && key.startsWith("hbm:")) {
                lost.put(key, src.get(key).copy());
            }
        }
    }

    /**
     * Walk foreign inventory layouts without assuming a list name, a Slot key or a dense index.
     * Only serialized stacks qualify. Keep the enclosing record and its mod-specific metadata intact.
     */
    public static boolean convertEmbeddedStacks(Tag value, ImportTables tables, String where, ListTag leftovers) {
        boolean changed = false;
        if (value instanceof ListTag list) {
            for (int i = 0; i < list.size(); i++) {
                changed |= convertEmbeddedStacks(list.get(i), tables, where, leftovers);
            }
        } else if (value instanceof CompoundTag tag) {
            for (String key : tag.getAllKeys()) {
                Tag child = tag.get(key);
                if (child instanceof CompoundTag || child instanceof ListTag) {
                    changed |= convertEmbeddedStacks(child, tables, where, leftovers);
                }
            }
            if (!tag.contains("id", Tag.TAG_STRING) || !ImportTables.isSourceId(tag.getString("id"))) return changed;
            if (!tag.contains("Count", Tag.TAG_BYTE) && !tag.contains("count", Tag.TAG_INT)) return changed;
            int count = com.hbm_m.worldimport.engine.ImportIoCompat.getInt(tag, tag.contains("count") ? "count" : "Count");
            if (count < 1 || count > 127) return changed;
            CompoundTag converted = convertStack(tag, tables, where, leftovers);
            if (converted == null) return changed;
            for (String key : List.of("id", "Count", "count", "components", "tag")) tag.remove(key);
            for (String key : converted.getAllKeys()) tag.put(key, converted.get(key).copy());
            return true;
        }
        return changed;
    }

    private static void convertNestedContainers(CompoundTag saved, ImportTables tables, String where, ListTag leftovers) {
        if (saved.contains("tag", Tag.TAG_COMPOUND)) {
            CompoundTag be = saved.getCompound("tag").getCompound("BlockEntityTag");
            if (be.contains("Items", Tag.TAG_LIST)) {
                convertStackListInPlace(be.getList("Items", Tag.TAG_COMPOUND), tables, where, leftovers);
            }
        }
        if (saved.contains("components", Tag.TAG_COMPOUND)) {
            ListTag container = saved.getCompound("components").getList("minecraft:container", Tag.TAG_COMPOUND);
            for (int i = container.size() - 1; i >= 0; i--) {
                CompoundTag entry = container.getCompound(i);
                if (!entry.contains("item", Tag.TAG_COMPOUND)) continue;
                CompoundTag conv = convertStack(entry.getCompound("item"), tables, where, leftovers);
                if (conv == null) {
                    container.remove(i);
                } else {
                    entry.put("item", conv);
                }
            }
        }
    }

    private static String stripFluidNamespace(String fullId) {
        if (fullId.equals("minecraft:empty") || fullId.isEmpty()) return "none";
        if (fullId.equals("minecraft:water")) return "water";
        if (fullId.equals("minecraft:lava")) return "lava";
        int colon = fullId.indexOf(':');
        return colon >= 0 ? fullId.substring(colon + 1) : fullId;
    }

    private static void park(ListTag leftovers, String kind, String where, String id, Tag nbt) {
        CompoundTag rec = new CompoundTag();
        rec.putString("kind", kind);
        rec.putString("where", where);
        rec.putString("id", id);
        rec.put("nbt", nbt.copy());
        leftovers.add(rec);
    }
}
