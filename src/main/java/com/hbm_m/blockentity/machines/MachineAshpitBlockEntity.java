package com.hbm_m.blockentity.machines;

import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.item.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Ash Pit - port of {@code TileEntityAshpit} (1.7.10 original). Collects ash from 5 categories
 * (wood/coal/misc/fly/fine ash), which in the original is fed by furnaces above it
 * (Firebox, WoodBurner, FurnaceBrick, Chimney) via direct field access ({@code ashLevelWood += ..})
 * - exposed publicly here via {@link #addAsh(AshType, int)}.
 * Once a threshold is reached, an ash powder item is placed into a free/matching one of the 5
 * output slots (1:1 from {@code processAsh}).
 * <p>
 * <p>It is fed by the {@link MachineFireboxBlockEntity firebox} directly above it -
 * producing wood, coal, or misc ash depending on the fuel. Other furnaces from the original
 * (WoodBurner, FurnaceBrick, Chimney) can hook into {@link #addAsh(AshType, int)}
 * once they are ported.
 */
public class MachineAshpitBlockEntity extends BaseMachineBlockEntity {

    public static final int INVENTORY_SIZE = 5;

    public enum AshType {
        WOOD(2000, ModItems.ASH_WOOD),
        COAL(2000, ModItems.ASH_COAL),
        MISC(2000, ModItems.ASH_MISC),
        FLY(2000, ModItems.ASH_FLY),
        SOOT(8000, ModItems.ASH_SOOT);

        final int threshold;
        final dev.architectury.registry.registries.RegistrySupplier<Item> item;

        AshType(int threshold, dev.architectury.registry.registries.RegistrySupplier<Item> item) {
            this.threshold = threshold;
            this.item = item;
        }
    }

    private final int[] ashLevel = new int[AshType.values().length];

    /** Original {@code playersUsing}/{@code isFull}: synced for the hatch and embers (RenderAshpit). */
    private int playersUsing = 0;
    public boolean isFull;
    /** Original {@code doorAngle/prevDoorAngle} - client-only. */
    public float doorAngle = 0;
    public float prevDoorAngle = 0;

    public MachineAshpitBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ASHPIT_BE.get(), pos, state, INVENTORY_SIZE, 0L, 0L, 0L);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, MachineAshpitBlockEntity be) {
        if (!level.isClientSide) {
            be.serverTick();
        } else {
            // Original isRemote branch: hatch swings by (doorAngle / 10) + 3 per tick across 0..135
            be.prevDoorAngle = be.doorAngle;
            float swingSpeed = (be.doorAngle / 10F) + 3;
            if (be.playersUsing > 0) {
                be.doorAngle += swingSpeed;
            } else {
                be.doorAngle -= swingSpeed;
            }
            be.doorAngle = net.minecraft.util.Mth.clamp(be.doorAngle, 0F, 135F);
        }
    }

    private void serverTick() {
        boolean dirty = false;
        for (AshType type : AshType.values()) {
            if (processAsh(type)) dirty = true;
        }
        // Original openInventory/closeInventory: counted here via open menus.
        int using = 0;
        for (Player p : level.players()) {
            if (p.containerMenu instanceof com.hbm_m.inventory.menu.MachineAshpitMenu m && m.getBlockEntity() == this) using++;
        }
        boolean full = false;
        for (int i = 0; i < INVENTORY_SIZE; i++) {
            if (!inventory.getStackInSlot(i).isEmpty()) full = true;
        }
        boolean sync = using != playersUsing || full != isFull;
        playersUsing = using;
        isFull = full;
        if (dirty) setChanged();
        if (dirty || sync) sendUpdateToClient();
    }

    /** Called by combustion machines that find an Ash Pit beneath them (see class comment). */
    public void addAsh(AshType type, int amount) {
        ashLevel[type.ordinal()] += amount;
    }

    /** GIT TileEntityFireboxBase: a burner dumps the fuel's raw burn time into an ash pit right below it. */
    public static void feedFromBurner(Level level, BlockPos burnerPos, ItemStack fuel, int baseTime) {
        if (level == null || baseTime <= 0) return;
        if (!(level.getBlockEntity(burnerPos.below()) instanceof MachineAshpitBlockEntity ashpit)) return;
        ashpit.addAsh(ashFromFuel(fuel), baseTime);
        ashpit.setChanged();
    }

    /** GIT TileEntityFireboxBase.getAshFromFuel; the 1.7.10 ore dict names map onto tags plus item ids. */
    public static AshType ashFromFuel(ItemStack stack) {
        String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        if (stack.is(net.minecraft.tags.ItemTags.COALS) || id.contains("coke") || id.contains("coal") || id.contains("lignite")) {
            return AshType.COAL;
        }
        if (stack.is(net.minecraft.tags.ItemTags.LOGS) || stack.is(net.minecraft.tags.ItemTags.PLANKS)
                || stack.is(net.minecraft.tags.ItemTags.SAPLINGS)
                || id.contains("log") || id.contains("wood") || id.contains("sapling")) {
            return AshType.WOOD;
        }
        return AshType.MISC;
    }

    private boolean processAsh(AshType type) {
        if (ashLevel[type.ordinal()] < type.threshold) return false;

        ItemStack toAdd = new ItemStack(type.item.get(), 1);
        for (int i = 0; i < INVENTORY_SIZE; i++) {
            ItemStack current = inventory.getStackInSlot(i);
            if (current.isEmpty()) {
                inventory.setStackInSlot(i, toAdd);
                ashLevel[type.ordinal()] -= type.threshold;
                return true;
            } else if (current.getCount() < current.getMaxStackSize()
                    && com.hbm_m.platform.StackNbt.sameItemSameTags(current, toAdd)) {
                current.grow(1);
                ashLevel[type.ordinal()] -= type.threshold;
                return true;
            }
        }
        return false;
    }

    // ── NBT ─────────────────────────────────────────────────────────────────

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        for (AshType type : AshType.values()) {
            tag.putInt("ash_" + type.name(), ashLevel[type.ordinal()]);
        }
        tag.putInt("playersUsing", playersUsing);
        tag.putBoolean("isFull", isFull);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        for (AshType type : AshType.values()) {
            ashLevel[type.ordinal()] = tag.getInt("ash_" + type.name());
        }
        playersUsing = tag.getInt("playersUsing");
        isFull = tag.getBoolean("isFull");
    }

    // ── Slot validation ──────────────────────────────────────────────────────

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        return false; // Output only - see class comment.
    }

    // ── Menu ────────────────────────────────────────────────────────────────

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.hbm_m.ashpit");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return com.hbm_m.inventory.menu.MachineAshpitMenu.create(id, inventory, this);
    }

    /** Original {@code ISidedInventory}: slots {0-4}; nothing in, everything out. */
    @Override
    protected com.hbm_m.blockentity.SidedItemAccess.Rules createSidedItemRules() {
        return new com.hbm_m.blockentity.SidedItemAccess.Rules() {
            @Override public int[] accessibleSlots(net.minecraft.core.Direction side) { return new int[] { 0, 1, 2, 3, 4 }; }
            @Override public boolean canInsert(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return false; }
            @Override public boolean canExtract(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return true; }
        };
    }

    /** 1:1 TileEntityAshpit.getRenderBoundingBox (render migration: Raptor's path culls by this box, the old BER always rendered). */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return new net.minecraft.world.phys.AABB(worldPosition.getX() - 1, worldPosition.getY(), worldPosition.getZ() - 1, worldPosition.getX() + 2, worldPosition.getY() + 1, worldPosition.getZ() + 2);
    }
}
