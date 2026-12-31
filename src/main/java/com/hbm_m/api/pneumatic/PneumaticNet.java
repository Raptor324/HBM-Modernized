package com.hbm_m.api.pneumatic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.hbm_m.api.item.ItemHandlerAccess;
import com.hbm_m.api.network.GenNode;
import com.hbm_m.api.network.NodeNet;
import com.hbm_m.blockentity.network.pneumatic.PneumoTubeBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 1:1 port of {@code PneumaticNetwork} (1.7.10): the tube network through which pneumatic tubes
 * push items.
 *
 * <p>The network itself holds no items. It only maintains a list of <b>receivers</b> -
 * each being the inventory behind an ejection tube along with the side the tube attaches to. These
 * entries expire automatically after {@link #TIMEOUT} milliseconds so broken or
 * unloaded targets do not linger.</p>
 *
 * <p>A send operation works as follows: the sending tube passes in its source inventory, the network
 * sorts the receivers (by proximity for round-robin, otherwise randomly) and tries up to five
 * of them. Per operation, at most {@link #ITEMS_PER_TRANSFER} units of "mass" are moved:
 * an item that stacks to four counts 16x, an unstackable item counts full - so a stack of dirt
 * costs as much as a single tool.</p>
 *
 * <p>The same network carries the second half of the system, the <b>storage network</b>: the
 * {@link #accessors access points} (terminals and I/O devices) and the {@link #storages
 * storages}. Both discover each other via this network - a storage registers its slots with every
 * access point within range.</p>
 *
 * <p><b>Deviation.</b> 1.20 has no {@code IInventory}, so receivers are stored as
 * position and side in the list and actual access goes through the block's item handler
 * capability.</p>
 */
public class PneumaticNet extends NodeNet<PneumaticNet.Receiver, Object, GenNode<PneumaticNet>> {

    public static final byte SEND_FIRST = 0;
    public static final byte SEND_LAST = 1;
    public static final byte SEND_RANDOM = 2;
    public static final byte RECEIVE_ROBIN = 0;
    public static final byte RECEIVE_RANDOM = 1;

    /** Original: {@code timeout = 1_000} Millisekunden. */
    protected static final int TIMEOUT = 1_000;
    /** Original: {@code ITEMS_PER_TRANSFER = 64} - one stack mass per operation. */
    public static final int ITEMS_PER_TRANSFER = 64;
    /** Original: try at most five receivers per operation. */
    private static final int MAX_ATTEMPTS = 5;

    /**
     * A target in the network: the inventory position, the side the ejection tube attaches to,
     * and that tube itself - its filter also applies when receiving.
     */
    public record Receiver(BlockPos pos, Direction pipeDir, PneumoTubeBlockEntity endpoint) {
        @Override
        public boolean equals(Object o) {
            return o instanceof Receiver other && pos.equals(other.pos);
        }

        @Override
        public int hashCode() {
            return pos.hashCode();
        }
    }

    /** Target mapped to timestamp of last heartbeat. */
    public final Map<Receiver, Long> pneumaticReceivers = new LinkedHashMap<>();

    /** Original: {@code accessors} - directories of all access points in this network. */
    public final java.util.LinkedHashSet<StackCache> accessors = new java.util.LinkedHashSet<>();
    /** Original: {@code storages} - all storages in this network. */
    public final java.util.LinkedHashSet<ISlotMonitorProvider> storages = new java.util.LinkedHashSet<>();

    @Override
    public void destroy() {
        super.destroy();
        pneumaticReceivers.clear();
        for (StackCache cache : accessors) cache.dissolveCache();
        accessors.clear();
        storages.clear();
    }

    @Override
    public void joinNetworks(NodeNet<Receiver, Object, GenNode<PneumaticNet>> other) {
        super.joinNetworks(other);
        if (!(other instanceof PneumaticNet net)) return;

        pneumaticReceivers.putAll(net.pneumaticReceivers);
        accessors.addAll(net.accessors);

        // Original: each absorbed storage re-registers its slots with all access points of the
        // receiving network - otherwise a terminal will not see the newly added ones.
        for (ISlotMonitorProvider storage : net.storages) {
            storages.add(storage);
            for (StackCache cache : net.accessors) storage.onNewCacheHasJoined(cache);
        }
    }

    /** Original: {@code addStackCache} - a new access point fetches all existing storages. */
    public void addStackCache(StackCache accessor) {
        if (accessors.add(accessor)) {
            for (ISlotMonitorProvider storage : storages) storage.onNewCacheHasJoined(accessor);
        }
    }

    /** Original: {@code addReceiver} - the ejection tube registers its target every ten ticks. */
    public void addPneumaticReceiver(BlockPos pos, Direction pipeDir, PneumoTubeBlockEntity endpoint) {
        pneumaticReceivers.put(new Receiver(pos, pipeDir, endpoint), System.currentTimeMillis());
    }

    @Override
    public void update() {
        // Original: prune expired targets so stale entries do not accumulate.
        prune();
        accessors.removeIf(cache -> cache.hasExpired);
    }

    private void prune() {
        long now = System.currentTimeMillis();
        pneumaticReceivers.entrySet().removeIf(e ->
                now - e.getValue() > TIMEOUT || e.getKey().endpoint().isRemoved());
    }

    /**
     * 1:1 port of {@code send}: pushes a batch of items from the source inventory to one of the
     * receivers.
     *
     * @param level      the level from which inventories are retrieved
     * @param sourcePos  position of the source inventory
     * @param tube       the sending tube - its filter decides what gets sent at all
     * @param accessDir  the side of the source inventory the tube attaches to
     * @param maxRange   range by pressure level, see {@code getRangeFromPressure}
     * @param nextReceiver running index for round-robin
     * @return true if anything was actually moved - only then does it cost compressed air
     */
    public boolean send(Level level, BlockPos sourcePos, PneumoTubeBlockEntity tube, Direction accessDir,
                        int sendOrder, int receiveOrder, int maxRange, int nextReceiver) {

        prune();
        if (pneumaticReceivers.isEmpty()) return false;

        var source = ItemHandlerAccess.getItemHandler(level, sourcePos, accessDir);
        if (source == null) return false;

        int[] sourceSlots = slotOrder(source.getSlots(), sendOrder);

        // First check if anything matching is present at all - saves CPU time when idle.
        boolean hasItem = false;
        for (int i : sourceSlots) {
            ItemStack stack = source.getStackInSlot(i);
            if (stack.isEmpty()) continue;
            if (!tube.passesFilter(stack)) continue;
            if (source.extractItem(i, 1, true).isEmpty()) continue;
            hasItem = true;
            break;
        }
        if (!hasItem) return false;

        List<Receiver> list = new ArrayList<>(pneumaticReceivers.keySet());

        if (receiveOrder == RECEIVE_ROBIN) {
            // Round-robin: by proximity to the sending tube, breaking ties by hash identifier.
            BlockPos origin = tube.getBlockPos();
            list.sort(Comparator
                    .comparingInt((Receiver r) -> (int) r.pos().distSqr(origin))
                    .thenComparingInt(r -> identifier(r.pos())));
        } else {
            Collections.shuffle(list, RAND);
        }

        int attempts = 0;
        int maxAttempts = Math.min(list.size(), MAX_ATTEMPTS);

        while (attempts < maxAttempts) {
            int index = receiveOrder == RECEIVE_ROBIN
                    ? Math.floorMod(nextReceiver + attempts, list.size())
                    : attempts;

            Receiver candidate = list.get(index);
            attempts++;

            // Range of the configured pressure tier
            if (sourcePos.distSqr(candidate.pos()) > (long) maxRange * maxRange) continue;

            var dest = ItemHandlerAccess.getItemHandler(level, candidate.pos(), candidate.pipeDir().getOpposite());
            if (dest == null) {
                pneumaticReceivers.remove(candidate);
                continue;
            }

            // ── Transfer ──
            // The actual access is inlined here rather than in a helper method: the
            // item handler capability type has different names on Forge and NeoForge, and using
            // "var" keeps the code valid for both without duplicating it.
            int massLeft = ITEMS_PER_TRANSFER;
            boolean didSomething = false;
            PneumoTubeBlockEntity endpoint = candidate.endpoint();

            for (int sourceIndex : sourceSlots) {
                ItemStack sourceStack = source.getStackInSlot(sourceIndex);
                if (sourceStack.isEmpty()) continue;

                // Filter of the sender and - if it is a different tube - also of the receiver.
                if (!tube.passesFilter(sourceStack)) continue;
                if (endpoint != null && endpoint != tube && !endpoint.passesFilter(sourceStack)) continue;

                // The "mass" of an item: 64 divided by its max stack size.
                int proportional = Math.max(1, Math.min(64, 64 / Math.max(1, sourceStack.getMaxStackSize())));
                int maxCount = massLeft / proportional;
                if (maxCount <= 0) break;

                ItemStack simulated = source.extractItem(sourceIndex, maxCount, true);
                if (simulated.isEmpty()) continue;

                ItemStack rest = simulated.copy();
                for (int i = 0; i < dest.getSlots() && !rest.isEmpty(); i++) {
                    rest = dest.insertItem(i, rest, false);
                }

                int moved = simulated.getCount() - rest.getCount();
                if (moved <= 0) continue;

                source.extractItem(sourceIndex, moved, false);
                massLeft -= moved * proportional;
                didSomething = true;

                if (massLeft <= 0) break;
            }

            if (didSomething) return true;
        }

        return false;
    }

    /** Original: {@code getSlotAccess} plus reordering according to the send order. */
    private int[] slotOrder(int size, int sendOrder) {
        int[] order = new int[size];
        for (int i = 0; i < size; i++) order[i] = i;

        if (sendOrder == SEND_LAST) {
            for (int i = 0; i < size / 2; i++) {
                int tmp = order[i];
                order[i] = order[size - 1 - i];
                order[size - 1 - i] = tmp;
            }
        } else if (sendOrder == SEND_RANDOM) {
            for (int i = size - 1; i > 0; i--) {
                int j = RAND.nextInt(i + 1);
                int tmp = order[i];
                order[i] = order[j];
                order[j] = tmp;
            }
        }
        return order;
    }

    /** Original: {@code TileEntityPneumoTube.getIdentifier} - the hash identifier of {@code BlockPos}. */
    public static int identifier(BlockPos pos) {
        return (pos.getY() + pos.getZ() * 27644437) * 27644437 + pos.getX();
    }
}
