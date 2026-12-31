package com.hbm_m.blockentity.machines.pile;


import com.hbm_m.item.machine.ItemPileRodMK2;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 1:1 port of {@code TileEntityPileCore.PileChannel}: a drilled tube through the pile.
 *
 * <p>The class covers all three channel types and therefore carries the data for all three -
 * intentionally designed this way in the original instead of creating three subclasses. A fuel
 * channel holds the rods, its heat, and its neutron flux; a ventilation channel only its air; a
 * control channel only the withdrawal height of its rod.</p>
 *
 * <p>{@link #entry} is the first block of the channel together with the direction in which it
 * runs into the pile.</p>
 */
public class PileChannel {

    /** Original: {@code MAX_AIR = 1_000}. */
    public static final int MAX_AIR = 1_000;

    public final BlockPos entry;
    public final Direction dir;
    /** Length of the channel, equal to the pile's extent along this axis. */
    public final int length;
    public final PileChannelType type;

    /** Populated only for fuel channels. */
    public final ItemStack[] rods;
    public double heat = 0D;
    public double outgoingNeutrons = 0D;
    public double incomingNeutrons = 0D;

    /** Only for ventilation channels. */
    public int air;

    /** Only for control channels. Original: {@code 1D}, meaning the rod is withdrawn by default. */
    public double control = 1D;

    public PileChannel(BlockPos entry, Direction dir, int length, PileChannelType type) {
        this.entry = entry.immutable();
        this.dir = dir;
        this.length = Math.max(0, length);
        this.type = type;
        this.rods = new ItemStack[this.length];
        java.util.Arrays.fill(this.rods, ItemStack.EMPTY);
    }

    public boolean isAt(BlockPos pos) {
        return entry.equals(pos);
    }

    // ── Loading and ejecting ────────────────────────────────────────────────

    /**
     * Original: {@code loadItem} - the new rod is pushed in at the front and shifts the entire
     * row by one position. If one falls out the back, it lands at the channel's exit.
     */
    public void loadItem(Level level, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;

        if (rods.length <= 0) {
            dropItem(level, stack, -1);
            return;
        }

        ItemStack carry = stack;
        for (int i = 0; i < rods.length; i++) {
            if (rods[i].isEmpty()) {
                rods[i] = carry;
                return;
            }
            ItemStack prev = rods[i];
            rods[i] = carry;
            carry = prev;
        }

        dropItem(level, carry, length);
    }

    /** Original: {@code ejectAll} - eject everything out the back, e.g. when dismantling the pile. */
    public void ejectAll(Level level) {
        for (int i = 0; i < rods.length; i++) {
            dropItem(level, rods[i], length);
            rods[i] = ItemStack.EMPTY;
        }
    }

    /**
     * Original: {@code dropItem}. Burnup is stripped from NBT so rods can stack again in
     * storage.
     */
    public void dropItem(Level level, ItemStack stack, int depth) {
        if (level == null || stack == null || stack.isEmpty()) return;

        BlockPos at = entry.relative(dir, depth);

        CompoundTag tag = com.hbm_m.platform.StackNbt.copy(stack);
        if (tag != null && tag.contains(ItemPileRodMK2.KEY_NBT_DEPLETION)) {
            tag.remove(ItemPileRodMK2.KEY_NBT_DEPLETION);
            com.hbm_m.platform.StackNbt.set(stack, tag.isEmpty() ? null : tag);
        }

        level.addFreshEntity(new ItemEntity(level,
                at.getX() + 0.5D, at.getY() + 0.5D, at.getZ() + 0.5D, stack));
    }

    // ── Speichern ───────────────────────────────────────────────────────────

    /** Original: {@code writeChannelToNBT}, one channel per name prefix. */
    public void save(CompoundTag nbt, String name, net.minecraft.core.HolderLookup.Provider registries) {
        nbt.putInt(name + "_x", entry.getX());
        nbt.putInt(name + "_y", entry.getY());
        nbt.putInt(name + "_z", entry.getZ());
        nbt.putByte(name + "_d", (byte) dir.ordinal());

        if (type == PileChannelType.FUEL) {
            ListTag list = new ListTag();
            for (int i = 0; i < rods.length; i++) {
                if (rods[i] != null && !rods[i].isEmpty()) {
                    CompoundTag entryTag = new CompoundTag();
                    entryTag.putByte("slot", (byte) i);
                    com.hbm_m.platform.StackNbt.save(rods[i], entryTag, registries);
                    list.add(entryTag);
                }
            }
            nbt.put(name + "items", list);
            nbt.putDouble(name + "heat", heat);
            nbt.putDouble(name + "neutrons", incomingNeutrons);
        }

        if (type == PileChannelType.VENTILATION) {
            nbt.putInt(name + "air", air);
        }

        if (type == PileChannelType.CONTROL) {
            nbt.putDouble(name + "control", control);
        }
    }

    /** Original: {@code readChannelFromNBT}. Length and type come from the core's geometry. */
    public static PileChannel load(CompoundTag nbt, String name, PileCoreBlockEntity core, net.minecraft.core.HolderLookup.Provider registries) {
        BlockPos pos = new BlockPos(nbt.getInt(name + "_x"), nbt.getInt(name + "_y"), nbt.getInt(name + "_z"));
        Direction dir = Direction.values()[nbt.getByte(name + "_d") & 7];

        PileChannelType type = PileChannelType.of(dir, core.getOrientation());
        PileChannel chan = new PileChannel(pos, dir, core.lengthForType(type), type);

        if (type == PileChannelType.FUEL) {
            ListTag list = nbt.getList(name + "items", 10);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag entryTag = list.getCompound(i);
                int slot = entryTag.getByte("slot") & 0xFF;
                if (slot < chan.rods.length) {
                    chan.rods[slot] = com.hbm_m.platform.StackNbt.parse(entryTag, registries);
                }
            }
            chan.heat = nbt.getDouble(name + "heat");
            chan.incomingNeutrons = nbt.getDouble(name + "neutrons");
        }

        if (type == PileChannelType.VENTILATION) {
            chan.air = nbt.getInt(name + "air");
        }

        if (type == PileChannelType.CONTROL) {
            chan.control = nbt.getDouble(name + "control");
        }

        return chan;
    }
}
