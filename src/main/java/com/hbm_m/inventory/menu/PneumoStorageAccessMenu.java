package com.hbm_m.inventory.menu;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import com.hbm_m.api.pneumatic.StackCache;
import com.hbm_m.api.pneumatic.StackCache.CacheSlot;
import com.hbm_m.blockentity.network.pneumatic.PneumoStorageAccessBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 1:1 port of {@code ContainerPneumoStorageAccess} (1.7.10): the access terminal.
 *
 * <p>The {@value #GRID_COLS} by {@value #GRID_ROWS} slots starting at (42, 17) are not real
 * storage slots, but a <b>window</b> onto the terminal's directory. Each slot shows
 * an item alongside the total amount stored across the entire network - even if it is spread
 * over a dozen storages and far exceeds one stack size.</p>
 *
 * <p><b>Controls.</b> Left-click extracts a full stack, right-click extracts half,
 * shift-click moves as much as possible into the player inventory. Clicking while holding something
 * inserts it into the network. Scrolling is line-by-line via {@link #setListingStart(int)}.</p>
 *
 * <p><b>Sorting.</b> Four modes as in the original: by amount, by item ID, by
 * display name, and by internal name. The last one is the most useful when searching a storage
 * by material - all ingots of a metal are grouped together there, regardless of what they
 * are called in translation.</p>
 *
 * <p>The <b>detailed search</b> also searches item tooltips, not
 * just their names.</p>
 *
 * <p><b>Note:</b> the original only sends deltas to the screen; this port
 * lets 1.20's standard synchronization transfer the slots. Amounts are synced
 * via {@code ContainerData} and are therefore limited to roughly two billion per slot - in
 * practice that is enough.</p>
 */
public class PneumoStorageAccessMenu extends AbstractContainerMenu {

    public static final int GRID_COLS = 8;
    public static final int GRID_ROWS = 6;
    public static final int GRID_SIZE = GRID_COLS * GRID_ROWS;

    /** Original: the GUI is 34 pixels wider, so the grid starts accordingly. */
    private static final int H_OFFSET = 34;

    private final PneumoStorageAccessBlockEntity blockEntity;
    /** The display stacks of the window - refilled server-side every tick. */
    private final SimpleContainer display = new SimpleContainer(GRID_SIZE);
    /** The corresponding amounts, plus the total number of entries as the last value. */
    private final ContainerData amounts = new SimpleContainerData(GRID_SIZE + 1);

    // Original: the four sorting modes from {@code ContainerPneumoStorageAccess}.
    public static final int SORT_BY_STACK_SIZE = 0;
    public static final int SORT_BY_ID = 1;
    public static final int SORT_BY_LOCALIZED = 2;
    public static final int SORT_BY_INTERNAL = 3;

    private int listingStart = 0;
    private String searchString = "";
    private int sorting = SORT_BY_STACK_SIZE;
    /** Original: {@code detailedSearch} - the search then also checks tooltips. */
    private boolean detailedSearch = false;

    public PneumoStorageAccessMenu(int id, Inventory inv, FriendlyByteBuf extraData) {
        this(id, inv, getBlockEntity(inv, extraData));
    }

    public PneumoStorageAccessMenu(int id, Inventory inv, PneumoStorageAccessBlockEntity blockEntity) {
        super(ModMenuTypes.PNEUMO_STORAGE_ACCESS_MENU.get(), id);
        this.blockEntity = blockEntity;

        addDataSlots(amounts);

        for (int row = 0; row < GRID_ROWS; row++) {
            for (int col = 0; col < GRID_COLS; col++) {
                this.addSlot(new Slot(display, col + row * GRID_COLS,
                        8 + col * 18 + H_OFFSET, 17 + row * 18) {
                    /** The window accepts nothing directly - insertion happens via click handling. */
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return false;
                    }
                });
            }
        }

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inv, col + row * 9 + 9, 8 + col * 18 + H_OFFSET, 169 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inv, col, 8 + col * 18 + H_OFFSET, 227));
        }
    }

    private static PneumoStorageAccessBlockEntity getBlockEntity(Inventory inv, FriendlyByteBuf data) {
        BlockPos pos = data.readBlockPos();
        BlockEntity be = inv.player.level().getBlockEntity(pos);
        if (be instanceof PneumoStorageAccessBlockEntity access) return access;
        throw new IllegalStateException("No PneumoStorageAccessBlockEntity at " + pos);
    }

    public PneumoStorageAccessBlockEntity getBlockEntity() { return blockEntity; }

    public long getAmount(int gridIndex) {
        return gridIndex >= 0 && gridIndex < GRID_SIZE ? Integer.toUnsignedLong(amounts.get(gridIndex)) : 0L;
    }

    /** How many entries the directory has in total - the screen needs this for scrolling. */
    public int getListingSize() { return amounts.get(GRID_SIZE); }
    public int getListingStart() { return listingStart; }

    public void setListingStart(int start) {
        this.listingStart = Math.max(0, start);
    }

    public String getSearchString()  { return searchString; }
    public int getSorting()          { return sorting; }
    public boolean isDetailedSearch() { return detailedSearch; }

    public void setSearchString(String search) {
        this.searchString = search.toLowerCase(Locale.ROOT);
        this.listingStart = 0;
    }

    /** Original: {@code setSorter} - a new sorting mode resets the view to the start. */
    public void setSorting(int sorting) {
        this.sorting = Math.max(0, Math.min(SORT_BY_INTERNAL, sorting));
        this.listingStart = 0;
    }

    public void setDetailedSearch(boolean detailed) {
        this.detailedSearch = detailed;
        this.listingStart = 0;
    }

    // ── Refresh ─────────────────────────────────────────────────────────────

    /** Original: {@code rebuildClientIndex} - refill the window from the directory. */
    private void rebuild() {
        StackCache cache = blockEntity.getCache();

        List<CacheSlot> entries = new ArrayList<>();
        if (cache != null && !cache.hasExpired) {
            for (CacheSlot slot : cache.cacheSlots.values()) {
                if (slot.displayStack == null || slot.displayStack.isEmpty()) continue;
                if (slot.stacksize <= 0) continue;
                if (!matchesSearch(slot.displayStack)) continue;
                entries.add(slot);
            }
        }

        entries.sort(comparator());

        amounts.set(GRID_SIZE, entries.size());

        int offset = listingStart * GRID_COLS;
        for (int i = 0; i < GRID_SIZE; i++) {
            int index = offset + i;

            if (index < entries.size()) {
                CacheSlot slot = entries.get(index);
                display.setItem(i, slot.displayStack.copy());
                amounts.set(i, (int) Math.min(slot.stacksize, Integer.MAX_VALUE));
            } else {
                display.setItem(i, ItemStack.EMPTY);
                amounts.set(i, 0);
            }
        }
    }

    /**
     * 1:1 port of the filter check: without detailed search only the display name counts, with
     * it every tooltip line is also checked.
     */
    private boolean matchesSearch(ItemStack stack) {
        if (searchString.isEmpty()) return true;

        if (stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(searchString)) return true;
        if (!detailedSearch) return false;

        List<net.minecraft.network.chat.Component> tooltip = new ArrayList<>();
        try {
            stack.getItem().appendHoverText(stack, null, tooltip,
                    net.minecraft.world.item.TooltipFlag.Default.NORMAL);
        } catch (RuntimeException ignored) {
            // Some tooltips require a world or player - in that case fall back to the name.
            return false;
        }

        for (net.minecraft.network.chat.Component line : tooltip) {
            if (line.getString().toLowerCase(Locale.ROOT).contains(searchString)) return true;
        }
        return false;
    }

    /** 1:1 port of the four comparators from {@code ContainerPneumoStorageAccess}. */
    private Comparator<CacheSlot> comparator() {
        // Original: SORT_BY_ID compares ID, then amount - and serves as tiebreaker for all others.
        Comparator<CacheSlot> byId = Comparator
                .comparingInt((CacheSlot slot) ->
                        net.minecraft.core.registries.BuiltInRegistries.ITEM.getId(slot.displayStack.getItem()))
                .thenComparing(Comparator.comparingLong((CacheSlot slot) -> slot.stacksize).reversed());

        return switch (sorting) {
            case SORT_BY_ID -> byId;
            case SORT_BY_LOCALIZED -> Comparator
                    .comparing((CacheSlot slot) -> slot.displayStack.getHoverName().getString(),
                            String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(byId);
            case SORT_BY_INTERNAL -> Comparator
                    .comparing((CacheSlot slot) -> slot.displayStack.getItem().getDescriptionId(),
                            String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(byId);
            // Original: by amount descending, by ID on ties.
            default -> Comparator
                    .comparingLong((CacheSlot slot) -> slot.stacksize).reversed()
                    .thenComparing(byId);
        };
    }

    @Override
    public void broadcastChanges() {
        if (blockEntity.getLevel() != null && !blockEntity.getLevel().isClientSide()) rebuild();
        super.broadcastChanges();
    }

    // ── Controls ────────────────────────────────────────────────────────────

    /**
     * 1:1 port of {@code slotClick} for the window: extract, extract half, move into
     * inventory, or insert.
     */
    @Override
    public void clicked(int index, int button, ClickType clickType, Player player) {
        if (index < 0 || index >= GRID_SIZE) {
            super.clicked(index, button, clickType, player);
            return;
        }
        if (player.level().isClientSide()) return;

        StackCache cache = blockEntity.getCache();
        if (cache == null || cache.hasExpired) return;

        ItemStack held = getCarried();

        // Holding something: insert it into the network.
        if (!held.isEmpty()) {
            long left = cache.addItemsAndReturnQuantity(held, held.getCount());
            held.setCount((int) left);
            setCarried(held.isEmpty() ? ItemStack.EMPTY : held);
            return;
        }

        ItemStack template = display.getItem(index);
        if (template.isEmpty()) return;

        long available = getAmount(index);
        if (available <= 0) return;

        int max = template.getMaxStackSize();
        long wanted = switch (clickType) {
            // Shift-click: as much as fits in the inventory - at most one stack per click.
            case QUICK_MOVE -> Math.min(available, max);
            // Right-click: half a stack.
            case PICKUP -> button == 1 ? Math.min(available, Math.max(1, max / 2)) : Math.min(available, max);
            default -> Math.min(available, max);
        };

        long taken = cache.consumeItemsAndReturnQuantity(template, wanted);
        if (taken <= 0) return;

        ItemStack pulled = template.copy();
        pulled.setCount((int) taken);

        if (clickType == ClickType.QUICK_MOVE) {
            // Move into the player inventory; whatever does not fit goes back into the network.
            if (!moveItemStackTo(pulled, GRID_SIZE, slots.size(), true) || !pulled.isEmpty()) {
                cache.addItemsAndReturnQuantity(pulled, pulled.getCount());
            }
        } else {
            setCarried(pulled);
        }

        rebuild();
    }

    /** Shift-click in the player inventory inserts the stack into the network. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < GRID_SIZE) return ItemStack.EMPTY;

        Slot slot = slots.get(index);
        if (slot == null || !slot.hasItem()) return ItemStack.EMPTY;

        StackCache cache = blockEntity.getCache();
        if (cache == null || cache.hasExpired) return ItemStack.EMPTY;

        ItemStack stack = slot.getItem();
        long left = cache.addItemsAndReturnQuantity(stack, stack.getCount());

        if (left == stack.getCount()) return ItemStack.EMPTY;

        stack.setCount((int) left);
        slot.setChanged();
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return MenuReach.stillValid(player, blockEntity);
    }
}
