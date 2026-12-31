package com.hbm_m.worldimport.chunk;

import com.hbm_m.worldimport.item.ItemStackConverter;
import com.hbm_m.worldimport.table.ImportTables;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.List;

/** Converts living props, entity IDs/keys, player radiation, effects, and held stacks in pure NBT mode. */
public final class EntityAndPlayerConverter {

    private static final List<String> ENTITY_STACK_LISTS = List.of("Items", "ArmorItems", "HandItems", "Inventory", "EnderItems");

    private EntityAndPlayerConverter() {}

    public static boolean convertEntityList(ListTag entities, ImportTables tables, String where, ListTag leftovers) {
        boolean changed = false;
        for (int i = entities.size() - 1; i >= 0; i--) {
            CompoundTag entity = entities.getCompound(i);
            if (!convertEntity(entity, tables, where, leftovers)) {
                entities.remove(i);
                changed = true;
            } else {
                changed = true;
            }
        }
        return changed;
    }

    public static boolean convertEntity(CompoundTag entity, ImportTables tables, String where, ListTag leftovers) {
        convertLivingProps(entity, false);
        convertEffects(entity, tables);

        String id = entity.getString("id");
        if (ImportTables.isSourceId(id)) {
            String mapped = tables.entities.get(id);
            if (mapped == null || mapped.isEmpty()) {
                park(leftovers, "entity", where, id, entity);
                return false;
            }
            renameEntityFields(id, entity);
            entity.putString("id", mapped);
        }

        convertHeldStacks(entity, tables, where + " " + id, leftovers);
        ItemStackConverter.convertEmbeddedStacks(entity, tables, where, leftovers);

        if (entity.contains("Passengers", Tag.TAG_LIST)) {
            convertEntityList(entity.getList("Passengers", Tag.TAG_COMPOUND), tables, where + " passenger", leftovers);
        }
        return true;
    }

    public static void convertPlayer(CompoundTag player, ImportTables tables, String where, ListTag leftovers) {
        convertLivingProps(player, true);
        convertEffects(player, tables);
        convertHeldStacks(player, tables, where, leftovers);
        ItemStackConverter.convertEmbeddedStacks(player, tables, where, leftovers);
    }

    private static void convertLivingProps(CompoundTag entity, boolean isPlayer) {
        CompoundTag srcProps = null;
        if (entity.contains("HbmLivingProps", Tag.TAG_COMPOUND)) {
            srcProps = entity.getCompound("HbmLivingProps").copy();
            entity.remove("HbmLivingProps");
        } else if (entity.contains("ForgeCaps", Tag.TAG_COMPOUND)
                && entity.getCompound("ForgeCaps").contains("hbm:living_props", Tag.TAG_COMPOUND)) {
            CompoundTag caps = entity.getCompound("ForgeCaps");
            srcProps = caps.getCompound("hbm:living_props").copy();
            caps.remove("hbm:living_props");
        } else if (entity.contains("neoforge:attachments", Tag.TAG_COMPOUND)
                && entity.getCompound("neoforge:attachments").contains("hbm:living_props", Tag.TAG_COMPOUND)) {
            CompoundTag atts = entity.getCompound("neoforge:attachments");
            srcProps = atts.getCompound("hbm:living_props").copy();
            atts.remove("hbm:living_props");
        }
        if (srcProps == null) return;

        CompoundTag forgeData = entity.getCompound("ForgeData");
        CompoundTag ext = forgeData.getCompound("NTM_EXT_LIVING");
        if (!isPlayer) ext.putDouble("radiation", srcProps.getDouble("rads"));
        ext.putDouble("radEnv", srcProps.getDouble("envRads"));
        ext.putDouble("radBuf", srcProps.getDouble("radBuf"));
        ext.putDouble("digamma", srcProps.getDouble("digamma"));
        ext.putInt("asbestos", srcProps.getInt("asbestos"));
        ext.putInt("blackLung", srcProps.getInt("blacklung"));
        forgeData.put("NTM_EXT_LIVING", ext);

        if (isPlayer) {
            CompoundTag playerRad = new CompoundTag();
            playerRad.putFloat("radiationLevel", (float) srcProps.getDouble("rads"));
            forgeData.put("hbm_m_player_radiation", playerRad);
        }
        entity.put("ForgeData", forgeData);
    }

    private static void convertEffects(CompoundTag entity, ImportTables tables) {
        for (String listKey : List.of("ActiveEffects", "active_effects")) {
            if (!entity.contains(listKey, Tag.TAG_LIST)) continue;
            ListTag list = entity.getList(listKey, Tag.TAG_COMPOUND);
            for (int i = list.size() - 1; i >= 0; i--) {
                CompoundTag eff = list.getCompound(i);
                String key = eff.contains("forge:id") ? "forge:id" : "id";
                String id = eff.getString(key);
                if (!ImportTables.isSourceId(id)) continue;
                String mapped = tables.effects.get(id);
                if (mapped == null || mapped.isEmpty()) {
                    list.remove(i);
                } else {
                    eff.putString(key, mapped);
                }
            }
        }
    }

    private static void renameEntityFields(String sourceId, CompoundTag entity) {
        if (sourceId.startsWith("hbm:missile_")) {
            rename(entity, "tX", "TargetX");
            rename(entity, "tZ", "TargetZ");
            rename(entity, "sX", "StartX");
            rename(entity, "sZ", "StartZ");
            rename(entity, "veloc", "Velocity");
            rename(entity, "accel", "AccelXZ");
            rename(entity, "decel", "DecelY");
        }
        if (sourceId.equals("hbm:entity_black_hole") || sourceId.equals("hbm:entity_digamma_quasar")
                || sourceId.equals("hbm:vortex") || sourceId.equals("hbm:raging_vortex")) {
            rename(entity, "breaksBlocks", "BreaksBlocks");
            rename(entity, "size", "Size");
            rename(entity, "shrinkRate", "ShrinkRate");
            rename(entity, "vortexTimer", "VortexTimer");
        }
        if (sourceId.equals("hbm:soyuz") || sourceId.equals("hbm:soyuz_capsule")) {
            rename(entity, "items", "payload");
        }
    }

    private static void rename(CompoundTag tag, String from, String to) {
        if (tag.contains(from) && !tag.contains(to)) {
            tag.put(to, tag.get(from).copy());
            tag.remove(from);
        }
    }

    private static void convertHeldStacks(CompoundTag holder, ImportTables tables, String where, ListTag leftovers) {
        for (String key : ENTITY_STACK_LISTS) {
            if (holder.contains(key, Tag.TAG_LIST)) {
                ItemStackConverter.convertStackListInPlace(holder.getList(key, Tag.TAG_COMPOUND), tables, where + " " + key, leftovers);
            }
        }
        for (String key : List.of("Item", "item")) {
            if (holder.contains(key, Tag.TAG_COMPOUND)) {
                CompoundTag conv = ItemStackConverter.convertStack(holder.getCompound(key), tables, where + " " + key, leftovers);
                if (conv == null) holder.remove(key);
                else holder.put(key, conv);
            }
        }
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
