package com.hbm_m.worldimport.machine;

import com.hbm_m.worldimport.item.ItemStackConverter;
import com.hbm_m.worldimport.table.ImportTables;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pure thread-safe NBT-to-NBT block entity conversion specification.
 * <p>NEVER instantiates {@code BlockEntity} or accesses {@code ServerLevel} / {@code HolderLookup.Provider}.
 */
public final class MachineSpec {

    public enum TankFormat {
        /** Flat {@code <key>_amount}, {@code <key>_type}. */
        FLAT_PORT,
        /** FluidStack compound {@code {FluidName, Amount}}. */
        FLUID_STACK_COMPOUND,
        /** Nested compound {@code <outer>: {<inner>_amount, <inner>_type}}. */
        NESTED_COMPOUND,
        /** Bare integer mB count for a fixed fluid. */
        BARE_MB
    }

    private record FieldRule(String from, String to, @Nullable String[] ordinals, boolean stringOrdinal) {}

    private record TankRule(String fromKey, String toKey, TankFormat format, @Nullable String outerKey, @Nullable String fixedFluid) {}

    public final String sourceBeId;
    public final String targetBeId;
    private String inventoryKey = "inventory";
    private @Nullable int[] slotRemap;
    private @Nullable String powerFrom = "power";
    private long maxCapacity = Long.MAX_VALUE;
    private boolean hasPower;
    private final List<TankRule> tanks = new ArrayList<>();
    private final List<FieldRule> fields = new ArrayList<>();
    private final Set<String> derived = new HashSet<>(Set.of("id", "x", "y", "z", "keepPacked"));
    private boolean pseudoTanks;

    public MachineSpec(String sourceBeId, String targetBeId) {
        this.sourceBeId = sourceBeId;
        this.targetBeId = targetBeId;
    }

    public MachineSpec power() {
        this.hasPower = true;
        this.powerFrom = "power";
        return this;
    }

    public MachineSpec power(String fromKey) {
        this.hasPower = true;
        this.powerFrom = fromKey;
        return this;
    }

    public MachineSpec maxCapacity(long maxCapacity) {
        this.maxCapacity = maxCapacity;
        return this;
    }

    public MachineSpec inventoryKey(String key) {
        inventoryKey = key;
        return this;
    }

    public MachineSpec slots(int... targetSlotBySourceSlot) {
        this.slotRemap = targetSlotBySourceSlot;
        return this;
    }

    public MachineSpec tankFlat(String fromKey, String toKey) {
        tanks.add(new TankRule(fromKey, toKey, TankFormat.FLAT_PORT, null, null));
        return this;
    }

    public MachineSpec tankCompound(String fromKey, String toKey) {
        tanks.add(new TankRule(fromKey, toKey, TankFormat.FLUID_STACK_COMPOUND, null, null));
        return this;
    }

    public MachineSpec tankNested(String fromKey, String outerKey, String innerKey) {
        tanks.add(new TankRule(fromKey, innerKey, TankFormat.NESTED_COMPOUND, outerKey, null));
        return this;
    }

    public MachineSpec tankBare(String fromKey, String toKey, String fixedFluid) {
        tanks.add(new TankRule(fromKey, toKey, TankFormat.BARE_MB, null, fixedFluid));
        return this;
    }

    public MachineSpec field(String from, String to) {
        fields.add(new FieldRule(from, to, null, false));
        return this;
    }

    public MachineSpec ordinalInt(String from, String to, String... values) {
        fields.add(new FieldRule(from, to, values, false));
        return this;
    }

    public MachineSpec ordinalString(String from, String to, String... values) {
        fields.add(new FieldRule(from, to, values, true));
        return this;
    }

    public MachineSpec derived(String... keys) {
        derived.addAll(List.of(keys));
        return this;
    }

    public MachineSpec pseudoTanks() {
        this.pseudoTanks = true;
        return this;
    }

    /** Pure NBT-to-NBT conversion of one saved block entity tag. */
    public CompoundTag convert(CompoundTag src, ImportTables tables, String where, ListTag leftovers) {
        CompoundTag out = new CompoundTag();
        out.putString("id", targetBeId);
        out.putInt("x", src.getInt("x"));
        out.putInt("y", src.getInt("y"));
        out.putInt("z", src.getInt("z"));

        Set<String> used = new HashSet<>(derived);

        // Energy
        if (hasPower && powerFrom != null && src.get(powerFrom) instanceof NumericTag energyTag) {
            used.add(powerFrom);
            long he = Math.max(0L, com.hbm_m.worldimport.engine.ImportIoCompat.asLong(energyTag));
            if (he > maxCapacity) {
                CompoundTag excess = new CompoundTag();
                excess.put("energy_over_capacity", LongTag.valueOf(he - maxCapacity));
                park(leftovers, "block_entity_data", where, sourceBeId, excess);
                he = maxCapacity;
            }
            out.putLong("energy", he);
        }

        // An unlinked legacy console writes a zero triplet. Keep the new origin absent in that case.
        if (sourceBeId.equals("hbm:rbmk_console") && src.contains("tX", Tag.TAG_ANY_NUMERIC)
                && src.contains("tY", Tag.TAG_ANY_NUMERIC) && src.contains("tZ", Tag.TAG_ANY_NUMERIC)) {
            int x = src.getInt("tX"), y = src.getInt("tY"), z = src.getInt("tZ");
            if (x != 0 || y != 0 || z != 0) {
                out.putInt("ox", x);
                out.putInt("oy", y);
                out.putInt("oz", z);
                used.addAll(List.of("tX", "tY", "tZ"));
            }
            if (src.contains("rotation", Tag.TAG_ANY_NUMERIC)) {
                out.putByte("rotation", (byte) (src.getInt("rotation") & 3));
                used.add("rotation");
            }
        }

        // Inventory stacks
        convertInventory(src, out, used, tables, where, leftovers);

        if (sourceBeId.equals("hbm:bedrock_ore") && src.contains("resource", Tag.TAG_COMPOUND)) {
            CompoundTag resource = ItemStackConverter.convertStack(src.getCompound("resource"), tables,
                    where + " resource", leftovers);
            if (resource != null) out.put("resource", resource);
        }

        // Tanks (FluidTankNTM -> hbm_m FluidTank NBT)
        for (TankRule rule : tanks) {
            convertTank(src, out, rule, used, tables);
        }

        // Gas centrifuge pseudo-fluid tanks (upper-case -> lower-case)
        if (pseudoTanks) {
            for (String key : List.of("inputTank", "outputTank")) {
                if (src.contains(key + "_type")) {
                    out.putString(key + "_type", src.getString(key + "_type").toLowerCase(Locale.ROOT));
                    used.add(key + "_type");
                }
                if (src.contains(key + "_amount")) {
                    out.putInt(key + "_amount", src.getInt(key + "_amount"));
                    used.add(key + "_amount");
                }
            }
        }

        // Fields & ordinals
        for (FieldRule rule : fields) {
            Tag value = src.get(rule.from);
            if (value == null) continue;
            used.add(rule.from);
            if (rule.ordinals == null) {
                out.put(rule.to, value.copy());
            } else {
                String raw = com.hbm_m.worldimport.engine.ImportIoCompat.asString(value);
                int idx = -1;
                if (rule.stringOrdinal) {
                    for (int i = 0; i < rule.ordinals.length; i++) {
                        if (rule.ordinals[i].equalsIgnoreCase(raw)) {
                            idx = i;
                            break;
                        }
                    }
                } else if (value instanceof NumericTag n) {
                    int nVal = com.hbm_m.worldimport.engine.ImportIoCompat.asInt(n);
                    for (int i = 0; i < rule.ordinals.length; i++) {
                        if (rule.ordinals[i].equals(String.valueOf(nVal))) {
                            idx = i;
                            break;
                        }
                    }
                }
                if (idx >= 0) {
                    out.putInt(rule.to, idx);
                } else {
                    CompoundTag lost = new CompoundTag();
                    lost.put(rule.from, value.copy());
                    park(leftovers, "block_entity_data", where, sourceBeId, lost);
                }
            }
        }

        // Park unrecognized non-empty keys.
        CompoundTag rest = new CompoundTag();
        for (String key : src.getAllKeys()) {
            if (used.contains(key)) continue;
            Tag v = src.get(key);
            if (v == null || isEmptyTag(v)) continue;
            rest.put(key, v.copy());
        }
        if (!rest.isEmpty()) {
            park(leftovers, "block_entity_data", where, sourceBeId, rest);
        }

        return out;
    }

    private void convertInventory(
            CompoundTag src,
            CompoundTag out,
            Set<String> used,
            ImportTables tables,
            String where,
            ListTag leftovers
    ) {
        ListTag items = null;
        if (src.contains("inventory", Tag.TAG_COMPOUND)) {
            items = src.getCompound("inventory").getList("Items", Tag.TAG_COMPOUND).copy();
            used.add("inventory");
        } else if (src.contains("Items", Tag.TAG_LIST)) {
            items = src.getList("Items", Tag.TAG_COMPOUND).copy();
            used.add("Items");
        }
        if (items == null || items.isEmpty()) return;

        ListTag outItems = new ListTag();
        for (int i = 0; i < items.size(); i++) {
            CompoundTag stack = items.getCompound(i);
            int srcSlot = stack.getInt("Slot");
            int dstSlot = srcSlot;
            if (slotRemap != null) {
                dstSlot = findTargetSlot(slotRemap, srcSlot);
                if (dstSlot < 0) {
                    park(leftovers, "stack", where + " slot " + srcSlot, stack.getString("id"), stack);
                    continue;
                }
            }
            CompoundTag converted = ItemStackConverter.convertStack(stack, tables, where + " slot " + srcSlot, leftovers);
            if (converted == null) continue;
            converted.putByte("Slot", (byte) dstSlot);
            outItems.add(converted);
        }

        CompoundTag invOut = new CompoundTag();
        invOut.put("Items", outItems);
        out.put(inventoryKey, invOut);
    }

    private static int findTargetSlot(int[] sourceByTarget, int srcSlot) {
        for (int dst = 0; dst < sourceByTarget.length; dst++) {
            if (sourceByTarget[dst] == srcSlot) return dst;
        }
        return -1;
    }

    private static void convertTank(CompoundTag src, CompoundTag out, TankRule rule, Set<String> used, ImportTables tables) {
        String k = rule.fromKey;
        if (!src.contains(k) && !src.contains(k + "_type") && !src.contains(k + "_max")) return;
        used.add(k);
        used.add(k + "_max");
        used.add(k + "_type");
        used.add(k + "_p");
        used.add(k + "_pin");
        used.add(k + "_held");

        int amount = Math.max(0, com.hbm_m.worldimport.engine.ImportIoCompat.getInt(src, k));
        int max = src.getInt(k + "_max");
        short pressure = src.getShort(k + "_p");
        String srcFluid = src.getString(k + "_held");
        if (srcFluid.isEmpty()) srcFluid = src.getString(k + "_type");
        String fluidId = tables.mapFluid(srcFluid);
        if (fluidId.equals("minecraft:empty")) amount = 0;

        switch (rule.format) {
            case FLAT_PORT -> {
                out.putInt(rule.toKey + "_amount", amount);
                out.putString(rule.toKey + "_type", fluidId);
                if (max > 0) out.putInt(rule.toKey + "_max", max);
                if (pressure != 0) out.putShort(rule.toKey + "_p", pressure);
            }
            case FLUID_STACK_COMPOUND -> {
                CompoundTag stack = new CompoundTag();
                //? if >= 1.21.1 {
                /*if (amount > 0) {
                    CompoundTag fluid = new CompoundTag();
                    fluid.putString("id", fluidId);
                    fluid.putInt("amount", amount);
                    stack.put("Fluid", fluid);
                }
                *///?} else {
                stack.putString("FluidName", fluidId);
                stack.putInt("Amount", amount);
                //?}
                if (max > 0) stack.putInt("TankCapacity", max);
                if (!fluidId.equals("minecraft:empty")) stack.putString("ConformedFluid", fluidId);
                if (pressure != 0) stack.putShort("Pressure", pressure);
                out.put(rule.toKey, stack);
            }
            case NESTED_COMPOUND -> {
                String outerKey = rule.outerKey != null ? rule.outerKey : rule.toKey;
                CompoundTag outer = out.getCompound(outerKey);
                outer.putString(rule.toKey + "_type", fluidId);
                outer.putInt(rule.toKey + "_amount", amount);
                if (max > 0) outer.putInt(rule.toKey + "_max", max);
                if (pressure != 0) outer.putShort(rule.toKey + "_p", pressure);
                out.put(outerKey, outer);
            }
            case BARE_MB -> out.putInt(rule.toKey, amount);
        }
    }

    private static boolean isEmptyTag(Tag tag) {
        if (tag instanceof NumericTag n) return com.hbm_m.worldimport.engine.ImportIoCompat.asDouble(n) == 0.0;
        if (tag instanceof CompoundTag c) return c.isEmpty();
        if (tag instanceof ListTag l) return l.isEmpty();
        if (tag instanceof StringTag s) {
            String v = com.hbm_m.worldimport.engine.ImportIoCompat.asString(s);
            return v.isEmpty() || v.equals("minecraft:empty") || v.equals("none") || v.equals("hbm:none");
        }
        return false;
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
