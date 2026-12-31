package com.hbm_m.client.render.lod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.client.render.far.FarTerrainBackends;
import com.hbm_m.network.lod.MachineLodRegionRequestPacket;
import com.hbm_m.world.lod.MachineLodPacking;
import com.hbm_m.world.lod.MachineLodStateCodec;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Client-side spatial registry of distant multiblock machines partitioned into 256x256 regions.
 *
 * <p>Stores the exact {@link BlockState} (preserving {@code facing}, {@code frame}, {@code lit}, etc.)
 * and lazily caches a lightweight detached proxy {@link BlockEntity} per entry so Nucleus
 * ({@code MachineBer}) can render distant machines continuously with zero visual divergence.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class MachineLodClientRegistry {

    public static final class ClientEntry {
        public final int x;
        public final int y;
        public final int z;
        public final long posKey;
        public final BlockPos blockPos;
        public final BlockState state;
        public final Block block;
        public final Direction facing;
        public final int skyLight;

        @Nullable private BlockEntity cachedProxyBe;
        @Nullable private ClientLevel cachedProxyLevel;
        private boolean proxyAttempted;

        ClientEntry(int x, int y, int z, BlockState state, Direction facing, int skyLight) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.blockPos = new BlockPos(x, y, z);
            this.posKey = this.blockPos.asLong();
            this.state = state;
            this.block = state.getBlock();
            this.facing = facing != null ? facing : extractFacing(state);
            this.skyLight = Math.max(0, Math.min(15, skyLight));
        }

        public int x() { return x; }
        public int y() { return y; }
        public int z() { return z; }
        public long posKey() { return posKey; }
        public BlockPos blockPos() { return blockPos; }
        public BlockState state() { return state; }
        public Block block() { return block; }
        public Direction facing() { return facing; }
        public int skyLight() { return skyLight; }

        /**
         * Returns a lightweight detached client-side proxy {@link BlockEntity} for Nucleus
         * rendering (never added to any chunk, never ticked). Re-created on level switch.
         */
        @Nullable
        public BlockEntity getOrCreateProxyBe(ClientLevel level) {
            if (level == null) return null;
            if (cachedProxyLevel == level && proxyAttempted) {
                return cachedProxyBe;
            }
            cachedProxyLevel = level;
            proxyAttempted = true;
            cachedProxyBe = null;
            if (block instanceof EntityBlock eb) {
                try {
                    BlockEntity be = eb.newBlockEntity(blockPos, state);
                    if (be != null) {
                        be.setLevel(level);
                        cachedProxyBe = be;
                    }
                } catch (Throwable ignored) {
                    cachedProxyBe = null;
                }
            }
            return cachedProxyBe;
        }
    }

    public static final class ClientRegion {
        public final long regionKey;
        /** Authoritative version synced with server MachineLodSavedData (0 = never synced). */
        public int serverVersion;
        /** Monotonic local mutation counter driving MachineLodGpuCache region VBO rebuilds. */
        public int meshVersion;
        public final Int2ObjectOpenHashMap<ClientEntry> entries = new Int2ObjectOpenHashMap<>();

        ClientRegion(long regionKey, int serverVersion) {
            this.regionKey = regionKey;
            this.serverVersion = serverVersion;
            this.meshVersion = 1;
        }
    }

    public record RegionView(long regionKey, int version, List<ClientEntry> entries) {}

    private static final Object LOCK = new Object();
    private static final Map<ResourceLocation, Long2ObjectOpenHashMap<ClientRegion>> BY_DIM = new ConcurrentHashMap<>();
    private static final LongOpenHashSet REQUESTED_REGIONS = new LongOpenHashSet();
    private static volatile ResourceLocation activeDimension = null;
    private static volatile int totalEntries = 0;
    private static int tickCounter = 0;

    static {
        com.hbm_m.client.render.cache.RenderCacheManager.register(reason -> {
            clear();
            NucleusFarLodPass.clear();
        });
    }

    private MachineLodClientRegistry() {}

    public static boolean hasAnyEntries() {
        return totalEntries > 0;
    }

    public static void clear() {
        synchronized (LOCK) {
            BY_DIM.clear();
            REQUESTED_REGIONS.clear();
            activeDimension = null;
            totalEntries = 0;
        }
    }

    /** Called on client tick; requests nearby LOD regions from server only if a LOD provider is installed. */
    public static void onClientTick() {
        if (!FarTerrainBackends.machineLodEnabled()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || mc.getConnection() == null) {
            if (totalEntries > 0 || activeDimension != null) {
                clear();
            }
            return;
        }

        ResourceLocation dim = level.dimension().location();
        if (!dim.equals(activeDimension)) {
            synchronized (LOCK) {
                activeDimension = dim;
                REQUESTED_REGIONS.clear();
            }
        }

        if (++tickCounter % 20 != 0) return;

        int playerRx = mc.player.getBlockX() >> MachineLodPacking.REGION_SHIFT;
        int playerRz = mc.player.getBlockZ() >> MachineLodPacking.REGION_SHIFT;
        int regionRadius = 6;
        List<Long> keysToReq = new ArrayList<>();
        List<Integer> versToReq = new ArrayList<>();

        synchronized (LOCK) {
            Long2ObjectOpenHashMap<ClientRegion> dimMap = BY_DIM.get(dim);
            for (int dz = -regionRadius; dz <= regionRadius && keysToReq.size() < 48; dz++) {
                for (int dx = -regionRadius; dx <= regionRadius && keysToReq.size() < 48; dx++) {
                    long rKey = MachineLodPacking.regionKeyFromCoords(playerRx + dx, playerRz + dz);
                    if (REQUESTED_REGIONS.contains(rKey)) continue;
                    REQUESTED_REGIONS.add(rKey);
                    ClientRegion existing = dimMap != null ? dimMap.get(rKey) : null;
                    keysToReq.add(rKey);
                    versToReq.add(existing != null ? existing.serverVersion : 0);
                }
            }
        }

        if (!keysToReq.isEmpty()) {
            long[] keys = new long[keysToReq.size()];
            int[] vers = new int[versToReq.size()];
            for (int i = 0; i < keys.length; i++) {
                keys[i] = keysToReq.get(i);
                vers[i] = versToReq.get(i);
            }
            MachineLodRegionRequestPacket.sendToServer(dim, keys, vers);
        }
    }

    public static void onRegionSync(ResourceLocation dim, long regionKey, int version,
                                    String[] palette, long[] packedEntries) {
        if (!FarTerrainBackends.machineLodEnabled()) return;
        BlockState[] resolvedPalette = new BlockState[palette.length];
        for (int i = 0; i < palette.length; i++) {
            resolvedPalette[i] = MachineLodStateCodec.decode(palette[i]);
        }
        synchronized (LOCK) {
            Long2ObjectOpenHashMap<ClientRegion> dimMap = BY_DIM.computeIfAbsent(dim, k -> new Long2ObjectOpenHashMap<>());
            ClientRegion prev = dimMap.get(regionKey);
            if (prev != null) {
                totalEntries = Math.max(0, totalEntries - prev.entries.size());
            }
            if (packedEntries.length == 0) {
                dimMap.remove(regionKey);
                return;
            }
            ClientRegion region = new ClientRegion(regionKey, version);
            if (prev != null) {
                region.meshVersion = prev.meshVersion + 1;
            }
            for (long packed : packedEntries) {
                int palIdx = MachineLodPacking.unpackPaletteIndex(packed);
                if (palIdx < 0 || palIdx >= resolvedPalette.length) continue;
                BlockState state = resolvedPalette[palIdx];
                if (state == null || state.isAir()) continue;
                int x = MachineLodPacking.unpackWorldX(regionKey, packed);
                int y = MachineLodPacking.unpackWorldY(packed);
                int z = MachineLodPacking.unpackWorldZ(regionKey, packed);
                Direction facing = MachineLodPacking.unpackFacing(packed);
                state = ensureFacing(state, facing);
                int skyLight = MachineLodPacking.unpackSkyLight(packed);
                region.entries.put(MachineLodPacking.unpackLocalPosKey(packed),
                        new ClientEntry(x, y, z, state, facing, skyLight));
            }
            if (!region.entries.isEmpty()) {
                dimMap.put(regionKey, region);
                totalEntries += region.entries.size();
            } else {
                dimMap.remove(regionKey);
            }
        }
    }

    public static void onDelta(ResourceLocation dim, long regionKey, int newVersion,
                               BlockPos pos, String stateSpec, Direction facing, int skyLight, boolean added) {
        if (!FarTerrainBackends.machineLodEnabled()) return;
        BlockState state = added ? MachineLodStateCodec.decode(stateSpec) : null;
        if (state != null) {
            state = ensureFacing(state, facing);
        }
        int localKey = MachineLodPacking.localPosKey(pos);
        synchronized (LOCK) {
            Long2ObjectOpenHashMap<ClientRegion> dimMap = BY_DIM.computeIfAbsent(dim, k -> new Long2ObjectOpenHashMap<>());
            ClientRegion region = dimMap.get(regionKey);
            if (!added) {
                if (region != null) {
                    if (region.entries.remove(localKey) != null) {
                        totalEntries = Math.max(0, totalEntries - 1);
                    }
                    region.serverVersion = newVersion;
                    region.meshVersion++;
                    if (region.entries.isEmpty()) {
                        dimMap.remove(regionKey);
                    }
                }
                return;
            }
            if (state == null || state.isAir()) return;
            if (region == null) {
                region = new ClientRegion(regionKey, newVersion);
                dimMap.put(regionKey, region);
            } else {
                region.serverVersion = newVersion;
                region.meshVersion++;
            }
            if (region.entries.put(localKey, new ClientEntry(
                    pos.getX(), pos.getY(), pos.getZ(), state, facing, skyLight)) == null) {
                totalEntries++;
            }
        }
    }

    /**
     * Mirrors a live client BlockEntity directly into the LOD registry (called on
     * {@code NucleusDispatcherBypass.addMachine} and right before {@code evictChunk}) so
     * chunk unloads have 0 ms handoff latency with the exact live BlockState (incl. {@code FRAME}).
     */
    public static void onLiveMachineObserved(ResourceLocation dim, BlockPos pos, BlockState state, int skyLight) {
        if (!FarTerrainBackends.machineLodEnabled() || dim == null || pos == null || state == null || state.isAir()) {
            return;
        }
        long rKey = MachineLodPacking.regionKey(pos.getX(), pos.getZ());
        int localKey = MachineLodPacking.localPosKey(pos);
        Direction facing = extractFacing(state);
        synchronized (LOCK) {
            Long2ObjectOpenHashMap<ClientRegion> dimMap = BY_DIM.computeIfAbsent(dim, k -> new Long2ObjectOpenHashMap<>());
            ClientRegion region = dimMap.get(rKey);
            if (region == null) {
                region = new ClientRegion(rKey, 0);
                dimMap.put(rKey, region);
            }
            ClientEntry prev = region.entries.get(localKey);
            if (prev != null && prev.state.equals(state) && prev.skyLight == skyLight) {
                return;
            }
            region.entries.put(localKey, new ClientEntry(pos.getX(), pos.getY(), pos.getZ(), state, facing, skyLight));
            if (prev == null) {
                totalEntries++;
            }
            region.meshVersion++;
        }
    }

    /** Removes a machine that was actually broken while its chunk was still loaded. */
    public static void onLiveMachineRemoved(ResourceLocation dim, BlockPos pos) {
        if (!FarTerrainBackends.machineLodEnabled() || dim == null || pos == null) return;
        long rKey = MachineLodPacking.regionKey(pos.getX(), pos.getZ());
        int localKey = MachineLodPacking.localPosKey(pos);
        synchronized (LOCK) {
            Long2ObjectOpenHashMap<ClientRegion> dimMap = BY_DIM.get(dim);
            if (dimMap == null) return;
            ClientRegion region = dimMap.get(rKey);
            if (region == null) return;
            if (region.entries.remove(localKey) != null) {
                totalEntries = Math.max(0, totalEntries - 1);
                region.meshVersion++;
                if (region.entries.isEmpty()) {
                    dimMap.remove(rKey);
                }
            }
        }
    }

    /**
     * Thread-safe hook called from DH's {@code DhApiChunkProcessingEvent} worker threads when DH
     * ingests a chunk (including unvisited background-generated chunks) containing a multiblock controller.
     */
    public static void onDhChunkDiscovered(String dhLevelId, BlockPos pos, BlockState state) {
        if (pos == null || state == null || state.isAir()) return;
        ResourceLocation dim = activeDimension;
        if (dim == null) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) {
                dim = mc.level.dimension().location();
            } else {
                return;
            }
        }
        long rKey = MachineLodPacking.regionKey(pos.getX(), pos.getZ());
        int localKey = MachineLodPacking.localPosKey(pos);
        Direction facing = extractFacing(state);
        synchronized (LOCK) {
            Long2ObjectOpenHashMap<ClientRegion> dimMap = BY_DIM.computeIfAbsent(dim, k -> new Long2ObjectOpenHashMap<>());
            ClientRegion region = dimMap.get(rKey);
            if (region == null) {
                region = new ClientRegion(rKey, 0);
                dimMap.put(rKey, region);
            }
            ClientEntry prev = region.entries.get(localKey);
            if (prev == null || !prev.state.equals(state)) {
                region.entries.put(localKey, new ClientEntry(
                        pos.getX(), pos.getY(), pos.getZ(), state, facing, prev != null ? prev.skyLight : 15));
                if (prev == null) {
                    totalEntries++;
                }
                region.meshVersion++;
            }
        }
    }

    /** Copies visible regions (with their version + entries) for region-level VBO caching and rendering. */
    public static List<RegionView> snapshotVisibleRegions(ResourceLocation dim, double camX, double camZ, double maxDistBlocks) {
        List<RegionView> out = new ArrayList<>();
        double maxRegionDist = maxDistBlocks + MachineLodPacking.REGION_SIZE * 1.5;
        double maxRegionDistSq = maxRegionDist * maxRegionDist;
        synchronized (LOCK) {
            Long2ObjectOpenHashMap<ClientRegion> dimMap = BY_DIM.get(dim);
            if (dimMap == null || dimMap.isEmpty()) return out;
            for (ClientRegion region : dimMap.values()) {
                if (region.entries.isEmpty()) continue;
                double rCenterX = (MachineLodPacking.regionX(region.regionKey) << MachineLodPacking.REGION_SHIFT) + (MachineLodPacking.REGION_SIZE * 0.5);
                double rCenterZ = (MachineLodPacking.regionZ(region.regionKey) << MachineLodPacking.REGION_SHIFT) + (MachineLodPacking.REGION_SIZE * 0.5);
                double dx = rCenterX - camX;
                double dz = rCenterZ - camZ;
                if (dx * dx + dz * dz > maxRegionDistSq) continue;
                List<ClientEntry> copy = new ArrayList<>(region.entries.size());
                for (Int2ObjectMap.Entry<ClientEntry> e : region.entries.int2ObjectEntrySet()) {
                    copy.add(e.getValue());
                }
                out.add(new RegionView(region.regionKey, region.meshVersion, copy));
            }
        }
        return out;
    }

    private static Direction extractFacing(BlockState state) {
        if (state != null && state.hasProperty(HorizontalDirectionalBlock.FACING)) {
            return state.getValue(HorizontalDirectionalBlock.FACING);
        }
        return Direction.NORTH;
    }

    private static BlockState ensureFacing(BlockState state, Direction facing) {
        if (facing != null && state.hasProperty(HorizontalDirectionalBlock.FACING)
                && state.getValue(HorizontalDirectionalBlock.FACING) != facing) {
            return state.setValue(HorizontalDirectionalBlock.FACING, facing);
        }
        return state;
    }
}
