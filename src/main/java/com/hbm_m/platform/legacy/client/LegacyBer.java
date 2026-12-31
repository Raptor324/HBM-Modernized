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
 * [26.x] Bridge for legacy-style block entity renderers
 * ({@code render(be, partialTick, poseStack, buffers, light, overlay)}). Stonecutter replaces
 * {@code BlockEntityRenderer<X>} with {@code LegacyBer<X>} (rule {@code mc26_ber}).
 *
 * <p>The render state holds a reference to the BE. In 26.3 both extraction and submit run on the
 * render thread, so this is safe. New renderers (and Nucleus) should extract a dedicated
 * render state directly instead.
 */
public interface LegacyBer<T extends BlockEntity> extends BlockEntityRenderer<T, LegacyBer.State<T>> {

    void render(T blockEntity, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                int packedLight, int packedOverlay);

    /**
     * Legacy signature (1.21.1). 26.x only queries {@link #shouldRenderOffScreen()} without a BE; mod renderers
     * virtually always return a constant here, so it is queried with {@code null}.
     */
    default boolean shouldRenderOffScreen(T blockEntity) {
        return false;
    }

    @Override
    default boolean shouldRenderOffScreen() {
        try {
            return shouldRenderOffScreen(null);
        } catch (RuntimeException e) {
            // Renderers that inspect the BE: when in doubt do not cull (like most overrides).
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
        RecordingBufferSource buffers = new RecordingBufferSource();
        SubmitNodeCollector previous = RecordingBufferSource.currentCollector();
        RecordingBufferSource.setCurrentCollector(collector);
        try {
            render(be, state.partialTick, poseStack, buffers, state.lightCoords, OverlayTexture.NO_OVERLAY);
        } finally {
            buffers.flushTo(collector);
            RecordingBufferSource.setCurrentCollector(previous);
            state.blockEntity = null;
        }
    }

    /**
     * {@code BlockEntityRenderDispatcher#renderItem(be, poseStack, buffers, light, overlay)} or direct
     * {@code ber.render(...)} call (1.21.1): only for {@link LegacyBer} renderers; others are skipped.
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
