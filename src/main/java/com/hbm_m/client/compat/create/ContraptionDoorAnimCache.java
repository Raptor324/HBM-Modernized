package com.hbm_m.client.compat.create;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
/**
 * Renderer-owned chase cache for smooth door animation on Create contraptions.
 *
 * <p>Toggling {@code OPEN}/{@code PASSABLE} blockstates on a contraption triggers
 * {@code resetClientContraption}, recreating the client {@code DoorBlockEntity}
 * from frozen NBT ({@code state=0}). Animating from {@code be.state} therefore
 * causes flickering; instead, the contraption door renderer reads the synced
 * {@code OPEN} target from {@link com.hbm_m.compat.ContraptionDoorState} and
 * interpolates progress {@code [0, 1]} here, keyed by stable {@code (Level, BlockPos)}
 * ({@code VirtualRenderWorld} persists across {@code resetRenderLevel}).</p>
 */
@OnlyIn(Dist.CLIENT)
public final class ContraptionDoorAnimCache {

    private static final WeakHashMap<Level, Map<Long, State>> CACHE = new WeakHashMap<>();

    private ContraptionDoorAnimCache() {}

    /**
     * @param openTimeTicks opening duration in ticks ({@code DoorDecl.getOpenTime}).
     * @return smoothed opening progress in {@code [0, 1]} chasing the synced {@code OPEN} state.
     */
    public static float chase(BlockEntity be, int openTimeTicks) {
        Level level = be.getLevel();
        if (level == null) return 0f;
        // Read open target from client cache (populated by packet applier).
        boolean open = com.hbm_m.compat.ContraptionDoorState.getOpen(level, be.getBlockPos());

        long now = System.currentTimeMillis();
        Map<Long, State> perLevel = CACHE.computeIfAbsent(level, k -> new java.util.HashMap<>());
        long posKey = be.getBlockPos().asLong();
        State st = perLevel.get(posKey);
        if (st == null) {
            st = new State(open ? 1f : 0f, now);
            perLevel.put(posKey, st);
        }

        float dtSec = Math.min(0.25f, (now - st.lastMs) / 1000f);
        st.lastMs = now;
        float totalSec = Math.max(0.05f, openTimeTicks / 20f);
        float delta = dtSec / totalSec;
        if (open) {
            st.value = Math.min(1f, st.value + delta);
        } else {
            st.value = Math.max(0f, st.value - delta);
        }
        return st.value;
    }

    /** Clears cached door animation state (e.g. on contraption disassembly). */
    public static void invalidate(BlockEntity be) {
        Level level = be.getLevel();
        if (level == null) return;
        Map<Long, State> perLevel = CACHE.get(level);
        if (perLevel != null) perLevel.remove(be.getBlockPos().asLong());
    }

    private static final class State {
        float value;
        long lastMs;
        State(float value, long lastMs) {
            this.value = value;
            this.lastMs = lastMs;
        }
    }
}
