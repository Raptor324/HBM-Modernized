package com.hbm_m.client.compat.dh;

import com.hbm_m.block.UniversalMachinePartBlock;
import com.hbm_m.client.render.lod.MachineLodClientRegistry;
import com.hbm_m.interfaces.IMultiblockController;
import com.hbm_m.main.MainRegistry;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.interfaces.block.IDhApiBlockStateWrapper;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBlockColorOverrideEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBlockStateWrapperCreatedEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBlockTextureOverrideEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiChunkProcessingEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiEventParam;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Official Distant Horizons hooks for HBM multiblocks:
 * <ol>
 *   <li>{@link DhApiChunkProcessingEvent}: replaces {@link UniversalMachinePartBlock} and
 *       {@link IMultiblockController} blocks with {@code AIR} during new chunk ingestion and
 *       discovers unvisited worldgen controllers.</li>
 *   <li>{@link DhApiBlockStateWrapperCreatedEvent} + {@link DhApiBlockColorOverrideEvent} +
 *       {@link DhApiBlockTextureOverrideEvent}: makes already-persisted legacy DH SQLite chunks
 *       render multiblock dummy/controller blocks with {@code opacity = 0} and alpha 0 so old
 *       machines are not covered by opaque steel-lightning cubes.</li>
 * </ol>
 *
 * <p>Excluded on MC 26.x via {@code mc26CompatExcludes} in {@code build.neoforge.gradle.kts}.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class DhMultiblockChunkHook extends DhApiChunkProcessingEvent {

    private static volatile boolean registered = false;
    private static volatile IDhApiBlockStateWrapper cachedAirWrapper = null;

    private DhMultiblockChunkHook() {}

    public static void tryRegister() {
        if (!com.hbm_m.compat.dh.DhCompat.isModPresent()) return;
        synchronized (DhMultiblockChunkHook.class) {
            try {
                if (registered && isStillBound()) return;
                DhApi.events.bind(DhApiChunkProcessingEvent.class, new DhMultiblockChunkHook());
                DhApi.events.bind(DhApiBlockStateWrapperCreatedEvent.class, new WrapperCreatedHook());
                DhApi.events.bind(DhApiBlockColorOverrideEvent.class, new TransparentColorHook());
                DhApi.events.bind(DhApiBlockTextureOverrideEvent.class, new TransparentTextureHook());
                if (!registered) {
                    MainRegistry.LOGGER.info("HBM: DH multiblock hooks bound (chunk processing + legacy wrapper/color/texture transparency)");
                }
                registered = true;
            } catch (Throwable t) {
                MainRegistry.LOGGER.debug("HBM: DH multiblock hooks bind deferred: {}", t.toString());
            }
        }
    }

    private static boolean isStillBound() {
        try {
            for (Object listener : DhApi.events.getAll(DhApiChunkProcessingEvent.class)) {
                if (listener instanceof DhMultiblockChunkHook) return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static boolean isSuppressedBlock(Object wrappedMcObj) {
        if (!(wrappedMcObj instanceof BlockState state)) return false;
        Block block = state.getBlock();
        return block instanceof UniversalMachinePartBlock || block instanceof IMultiblockController;
    }

    private static IDhApiBlockStateWrapper getAirWrapper() {
        IDhApiBlockStateWrapper air = cachedAirWrapper;
        if (air != null) return air;
        try {
            if (DhApi.Delayed.wrapperFactory != null) {
                air = DhApi.Delayed.wrapperFactory.getAirBlockStateWrapper();
                cachedAirWrapper = air;
            }
        } catch (Throwable ignored) {}
        return air;
    }

    @Override
    public boolean removeAfterFiring() {
        return false;
    }

    @Override
    public void blockOrBiomeChangedDuringChunkProcessing(DhApiEventParam<EventParam> event) {
        EventParam p = event.value;
        if (p == null || p.currentBlock == null) return;

        Object wrapped = p.currentBlock.getWrappedMcObject();
        if (!(wrapped instanceof BlockState state)) return;

        Block block = state.getBlock();
        boolean isPart = block instanceof UniversalMachinePartBlock;
        boolean isController = !isPart && block instanceof IMultiblockController;
        if (!isPart && !isController) return;

        IDhApiBlockStateWrapper air = getAirWrapper();
        if (air != null) {
            p.setBlockOverride(air);
        }

        if (isController) {
            int wx = (p.chunkX << 4) + p.relativeBlockPosX;
            int wy = p.blockPosY;
            int wz = (p.chunkZ << 4) + p.relativeBlockPosZ;
            String levelId = p.levelWrapper != null ? p.levelWrapper.getDhIdentifier() : null;
            MachineLodClientRegistry.onDhChunkDiscovered(levelId, new BlockPos(wx, wy, wz), state);
        }
    }

    /** Marks multiblock dummy/controller wrappers non-opaque and eligible for transparent overrides (covers old DH DBs). */
    private static final class WrapperCreatedHook extends DhApiBlockStateWrapperCreatedEvent {
        @Override
        public boolean removeAfterFiring() {
            return false;
        }

        @Override
        public void blockStateWrapperCreated(DhApiEventParam<EventParam> event) {
            EventParam p = event.value;
            if (p == null || p.getBlockStateWrapper() == null) return;
            if (!isSuppressedBlock(p.getBlockStateWrapper().getWrappedMcObject())) return;
            p.setOpacity(0);
            p.setAllowApiColorOverride(true);
            p.setAllowApiTextureOverride(true);
        }
    }

    /** Returns alpha=0 color for suppressed blocks in legacy DH LOD data. */
    private static final class TransparentColorHook extends DhApiBlockColorOverrideEvent {
        @Override
        public boolean removeAfterFiring() {
            return false;
        }

        @Override
        public void onBlockColorOverridden(DhApiEventParam<EventParam> event) {
            EventParam p = event.value;
            if (p == null || p.getBlockStateWrapper() == null) return;
            if (!isSuppressedBlock(p.getBlockStateWrapper().getWrappedMcObject())) return;
            p.setColor(0, 0, 0, 0);
        }
    }

    /** Returns alpha=0 16x16 face texture for suppressed blocks in legacy DH LOD data. */
    private static final class TransparentTextureHook extends DhApiBlockTextureOverrideEvent {
        @Override
        public boolean removeAfterFiring() {
            return false;
        }

        @Override
        public void onBlockTextureOverridden(DhApiEventParam<EventParam> event) {
            EventParam p = event.value;
            if (p == null || p.getBlockStateWrapper() == null) return;
            if (!isSuppressedBlock(p.getBlockStateWrapper().getWrappedMcObject())) return;
            int w = p.getWidth();
            int h = p.getHeight();
            for (int v = 0; v < h; v++) {
                for (int u = 0; u < w; u++) {
                    p.setColor(u, v, 0, 0, 0, 0);
                }
            }
        }
    }
}
