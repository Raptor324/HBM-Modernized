package com.hbm_m.platform.legacy.client;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/**
 * [26.x] Brücke für Block-Entity-Renderer im alten Stil
 * ({@code render(be, partialTick, poseStack, buffers, light, overlay)}). Stonecutter ersetzt
 * {@code BlockEntityRenderer<X>} durch {@code LegacyBer<X>} (Regel {@code mc26_ber}).
 *
 * <p>Der Render-State hält eine Referenz auf das BE. Extraktion und Submit laufen in 26.3 beide auf dem
 * Render-Thread, das ist also sicher. Neue Renderer (und Nucleus) sollten besser direkt einen eigenen
 * Render-State extrahieren.
 */
public interface LegacyBer<T extends BlockEntity> extends BlockEntityRenderer<T, LegacyBer.State<T>> {

    void render(T blockEntity, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                int packedLight, int packedOverlay);

    /**
     * Alte Signatur (1.21.1). 26.x fragt nur noch {@link #shouldRenderOffScreen()} ohne BE ab; die Mod-Renderer
     * liefern hier praktisch immer eine Konstante, daher wird mit {@code null} abgefragt.
     */
    default boolean shouldRenderOffScreen(T blockEntity) {
        return false;
    }

    @Override
    default boolean shouldRenderOffScreen() {
        try {
            return shouldRenderOffScreen(null);
        } catch (RuntimeException e) {
            // Renderer, die das BE auswerten: im Zweifel nicht wegcullen (wie die meisten Overrides).
            return true;
        }
    }

    @Override
    default State<T> createRenderState() {
        return new State<>();
    }

    @Override
    default void extractRenderState(T blockEntity, State<T> state, float partialTick, Vec3 cameraPos,
                                    ModelFeatureRenderer.CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(blockEntity, state, partialTick, cameraPos, breakProgress);
        state.blockEntity = blockEntity;
        state.partialTick = partialTick;
    }

    @Override
    default void submit(State<T> state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        T be = state.blockEntity;
        if (be == null) return;
        // Wiederverwendeter Puffer statt einer neuen Instanz je Block-Entity und Bild.
        RecordingBufferSource.berSubmits++;
        RecordingBufferSource buffers = RecordingBufferSource.acquire(collector);
        SubmitNodeCollector previous = RecordingBufferSource.currentCollector();
        RecordingBufferSource.setCurrentCollector(collector);
        com.hbm_m.platform.legacy.client.nucleus.NucleusInstancing26.beginBer(collector);
        try {
            render(be, state.partialTick, poseStack, buffers, state.lightCoords, OverlayTexture.NO_OVERLAY);
        } finally {
            com.hbm_m.platform.legacy.client.nucleus.NucleusInstancing26.endBer();
            buffers.flushTo(collector);
            RecordingBufferSource.release(buffers);
            RecordingBufferSource.setCurrentCollector(previous);
            state.blockEntity = null;
        }
    }

    /**
     * {@code BlockEntityRenderDispatcher#renderItem(be, poseStack, buffers, light, overlay)} bzw. direkter
     * {@code ber.render(...)}-Aufruf (1.21.1): nur für {@link LegacyBer}-Renderer, andere werden übersprungen.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static boolean renderDirect(BlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                                int packedLight, int packedOverlay) {
        Object ber = net.minecraft.client.Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(be);
        if (!(ber instanceof LegacyBer legacy)) return false;
        legacy.render(be, partialTick, poseStack, buffers, packedLight, packedOverlay);
        return true;
    }

    final class State<T extends BlockEntity> extends BlockEntityRenderState {
        public T blockEntity;
        public float partialTick;
    }
}
