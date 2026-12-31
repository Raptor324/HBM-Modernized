package com.hbm_m.platform.legacy.client;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/**
 * [26.x] Bridge for legacy-style entity renderers
 * ({@code render(entity, yaw, partialTick, poseStack, buffers, light)} + {@code getTextureLocation}).
 * Stonecutter replaces {@code extends EntityRenderer<X>} with {@code extends LegacyEntityRenderer<X>}
 * (rule {@code mc26_entity_renderer}).
 *
 * <p>As with {@link LegacyBer}, the render state holds the entity; extraction and submit run on the
 * render thread.
 */
public abstract class LegacyEntityRenderer<T extends Entity> extends EntityRenderer<T, LegacyEntityRenderer.State<T>> {

    protected LegacyEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    /** Legacy entry point. Default does nothing (previously: name tag). */
    public void render(T entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffers, int packedLight) {
    }

    /** Legacy texture lookup; no longer used by 26.x itself. */
    public ResourceLocation getTextureLocation(T entity) {
        return null;
    }

    /** Partial-Tick des laufenden {@link #shouldRender(Entity, Frustum, double, double, double, float)}-Aufrufs. */
    private float cullPartialTick = 1.0F;

    /** Legacy culling check (1.21.1, without partialTick); default = vanilla. */
    public boolean shouldRender(T entity, Frustum frustum, double camX, double camY, double camZ) {
        return super.shouldRender(entity, frustum, camX, camY, camZ, this.cullPartialTick);
    }

    @Override
    public boolean shouldRender(T entity, Frustum frustum, double camX, double camY, double camZ, float partialTick) {
        this.cullPartialTick = partialTick;
        return this.shouldRender(entity, frustum, camX, camY, camZ);
    }

    @Override
    public State<T> createRenderState() {
        return new State<>();
    }

    @Override
    public void extractRenderState(T entity, State<T> state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.entity = entity;
        state.partialTick = partialTick;
        state.yaw = entity.getYRot(partialTick);
    }

    @Override
    public void submit(State<T> state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        T entity = state.entity;
        if (entity != null) {
            RecordingBufferSource buffers = new RecordingBufferSource();
            SubmitNodeCollector previous = RecordingBufferSource.currentCollector();
            RecordingBufferSource.setCurrentCollector(collector);
            try {
                render(entity, state.yaw, state.partialTick, poseStack, buffers, state.lightCoords);
            } finally {
                buffers.flushTo(collector);
                RecordingBufferSource.setCurrentCollector(previous);
                state.entity = null;
            }
        }
        super.submit(state, poseStack, collector, camera);
    }

    public static class State<T extends Entity> extends EntityRenderState {
        public T entity;
        public float partialTick;
        public float yaw;
    }
}
