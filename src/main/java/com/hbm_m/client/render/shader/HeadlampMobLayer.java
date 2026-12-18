package com.hbm_m.client.render.shader;

import com.hbm_m.client.render.GlVaoSafety;
import com.hbm_m.mixin.client.LivingEntityRendererInvoker;
import com.hbm_m.platform.RenderHooks;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.List;

/** Replays only the posed base mesh against the final scene depth. */
public final class HeadlampMobLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
    private record Batch(ResourceLocation texture, int start, int count) {}
    private static final List<Batch> batches = new ArrayList<>();
    private static final Comparator<Batch> BY_TEXTURE = Comparator.comparing(Batch::texture);
    private static IntBuffer starts = BufferUtils.createIntBuffer(64);
    private static IntBuffer counts = BufferUtils.createIntBuffer(64);
    private static final float[] view = new float[16];
    private static final int STRIDE = 5;
    private static FloatBuffer vertices = BufferUtils.createFloatBuffer(4096 * STRIDE);
    private static final Matrix4f modelView = new Matrix4f();
    private static boolean capturing;
    private static long captureFrame;
    private static int vao, vbo;
    private final LivingEntityRenderer<T, M> renderer;
    private boolean unsupported;

    private static final RawThermalVision.QuadCaptureConsumer collector = new RawThermalVision.QuadCaptureConsumer() {
        @Override
        void emit(float x, float y, float z, float nx, float ny, float nz, float u, float v) {
            if (vertices.remaining() < STRIDE) {
                FloatBuffer larger = BufferUtils.createFloatBuffer(vertices.capacity() * 2);
                larger.put(vertices.flip());
                vertices = larger;
            }
            vertices.put(x).put(y).put(z).put(u).put(v);
        }
    };

    private HeadlampMobLayer(LivingEntityRenderer<T, M> renderer) {
        super(renderer);
        this.renderer = renderer;
    }

    public static <T extends LivingEntity, M extends EntityModel<T>> void install(LivingEntityRenderer<T, M> renderer) {
        var layers = ((LivingEntityRendererInvoker) renderer).hbm_m$getLayers();
        if (layers.stream().noneMatch(HeadlampMobLayer.class::isInstance)) {
            layers.add(0, new HeadlampMobLayer<>(renderer));
        }
    }

    public static void beginFrame() {
        captureFrame++;
        batches.clear();
        vertices.clear();
        capturing = true;
    }

    public static void endCapture() {
        capturing = false;
    }

    static long captureFrame() {
        return captureFrame;
    }

    static boolean isCapturing() {
        return capturing;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity,
                       float walk, float speed, float pt, float age, float yaw, float pitch) {
        if (!capturing || unsupported || entity.isInvisible() || entity.isSpectator()
                || ShaderCompatibilityDetector.isRenderingShadowPass()
                || !RawHeadlampLight.inLampRange(entity)) return;
        int start = vertices.position();
        if (start == 0) modelView.set(RenderSystem.getModelViewMatrix());
        collector.reset();
        PoseStack capturePose = new PoseStack();
        capturePose.last().pose().set(pose.last().pose());
        capturePose.last().normal().set(pose.last().normal());
        try {
            RenderHooks.renderModelToBuffer(getParentModel(), capturePose, collector, light, 0);
            collector.flushPending();
            int count = (vertices.position() - start) / STRIDE;
            if (count > 0) batches.add(new Batch(renderer.getTextureLocation(entity), start / STRIDE, count));
        } catch (RuntimeException error) {
            vertices.position(start);
            unsupported = true;
            com.hbm_m.main.MainRegistry.LOGGER.warn("Headlamp: using scene color for {}", entity.getType(), error);
        }
    }

    static boolean hasBatches() {
        return !batches.isEmpty();
    }

    static void draw(int passLoc, int viewLoc) {
        if (batches.isEmpty()) return;
        int previous = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        try {
            if (vao == 0) {
                vao = GL30.glGenVertexArrays();
                vbo = GL15.glGenBuffers();
                GlVaoSafety.bindVertexArray(vao);
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
                GL20.glEnableVertexAttribArray(0);
                GL20.glEnableVertexAttribArray(1);
                GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, STRIDE * 4, 0L);
                GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, STRIDE * 4, 12L);
            }
            GlVaoSafety.bindVertexArray(vao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, vertices.flip(), GL15.GL_STREAM_DRAW);
            GL20.glUniform1i(passLoc, 1);
            GL20.glUniformMatrix4fv(viewLoc, false, modelView.get(view));
            var textures = Minecraft.getInstance().getTextureManager();
            batches.sort(BY_TEXTURE);
            if (starts.capacity() < batches.size()) {
                starts = BufferUtils.createIntBuffer(batches.size() * 2);
                counts = BufferUtils.createIntBuffer(starts.capacity());
            }
            for (int i = 0; i < batches.size();) {
                ResourceLocation texture = batches.get(i).texture();
                starts.clear();
                counts.clear();
                do {
                    Batch batch = batches.get(i++);
                    starts.put(batch.start());
                    counts.put(batch.count());
                } while (i < batches.size() && texture.equals(batches.get(i).texture()));
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, textures.getTexture(texture).getId());
                if (starts.position() == 1) GL11.glDrawArrays(GL11.GL_TRIANGLES, starts.get(0), counts.get(0));
                else org.lwjgl.opengl.GL14.glMultiDrawArrays(GL11.GL_TRIANGLES, starts.flip(), counts.flip());
            }
        } finally {
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previous);
            batches.clear();
        }
    }

    static void destroy() {
        capturing = false;
        batches.clear();
        if (vao != 0) GL30.glDeleteVertexArrays(vao);
        if (vbo != 0) GL15.glDeleteBuffers(vbo);
        vao = vbo = 0;
    }
}
