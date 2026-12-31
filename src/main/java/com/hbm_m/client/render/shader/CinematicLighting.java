package com.hbm_m.client.render.shader;

import com.hbm_m.client.ClientWorldFreeze;
import com.hbm_m.client.render.ClientRenderFlags;
import com.hbm_m.client.render.IrisCompanionMesh;
import com.hbm_m.client.render.IrisShadowBatchCollector;
import com.hbm_m.client.render.SingleMeshVboRenderer;
import com.hbm_m.config.ModClothConfig;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/** Directional studio lights for the world mesh passes. Never changes world or lightmap data. */
public final class CinematicLighting {
    private CinematicLighting() {}

    private static final class Lights {
        final int params, key, fill, rim, keyDir, fillDir, rimDir;
        long frame = -1;
        boolean enabled;

        Lights(int program) {
            params = GL20.glGetUniformLocation(program, "CinemaParams");
            key = GL20.glGetUniformLocation(program, "CinemaKey");
            fill = GL20.glGetUniformLocation(program, "CinemaFill");
            rim = GL20.glGetUniformLocation(program, "CinemaRim");
            keyDir = GL20.glGetUniformLocation(program, "CinemaKeyDir");
            fillDir = GL20.glGetUniformLocation(program, "CinemaFillDir");
            rimDir = GL20.glGetUniformLocation(program, "CinemaRimDir");
        }
    }

    private static final Map<Integer, Lights> uniforms = new HashMap<>();
    private static final Vector3f direction = new Vector3f();
    private static final Vector3f blast = new Vector3f();

    private static long eligibilityFrame = -1;
    private static boolean eligible;

    public static boolean active() {
        long frame = IrisShadowBatchCollector.renderFrame();
        if (frame != eligibilityFrame || frame == 0) {
            var settings = ModClothConfig.get().cinematicLighting;
            eligible = settings.enabled && Minecraft.getInstance().level != null
                    && (!settings.replayOnly || ClientWorldFreeze.isFlashbackReplay());
            eligibilityFrame = frame;
        }
        // GUI and shadow passes can share a frame with the world pass.
        return eligible && !ClientRenderFlags.guiRenderFrame()
                && !ShaderCompatibilityDetector.isRenderingShadowPass();
    }

    private static float channel(int rgb, int shift, float intensity) {
        return ((rgb >>> shift) & 255) * (intensity / 255F);
    }

    private static void color(int loc, int rgb, float scale) {
        GL20.glUniform3f(loc, channel(rgb, 16, scale), channel(rgb, 8, scale), channel(rgb, 0, scale));
    }

    private static void aim(float yaw, float pitch, boolean relative) {
        double a = Math.toRadians(yaw), b = Math.toRadians(pitch);
        direction.set((float) (Math.sin(a) * Math.cos(b)), (float) Math.sin(b), (float) (Math.cos(a) * Math.cos(b)));
        if (!relative) Minecraft.getInstance().gameRenderer.getMainCamera().rotation().transformInverse(direction);
    }

    private static void aimAtBlast() {
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        var eye = camera.getPosition();
        float[] sources = NukeLightTracker.getSources();
        float best = 0;
        float bx = 0, by = 0;
        for (int i = 0; i < NukeLightTracker.getSourceCount() * 4; i += 4) {
            float x = (float) (sources[i] - eye.x), y = (float) (sources[i + 1] - eye.y), z = (float) (sources[i + 2] - eye.z);
            float weight = sources[i + 3] / (1 + x*x + y*y + z*z);
            if (weight <= best) continue;
            camera.rotation().transformInverse(blast.set(x, y, z));
            if (blast.z >= -0.01F) continue;
            best = weight;
            bx = blast.x;
            by = blast.y;
        }
        // Bias the configured rim toward the projected source while keeping
        // a stable upper edge when the blast lies near the optical axis.
        float len = (float) Math.hypot(bx, by);
        if (len > 0.001F) direction.lerp(blast.set(bx, by, -0.5F * len).normalize(), 0.45F).normalize();
    }

    /** Called after the native program is bound. These uniforms are outside ShaderInstance's JSON. */
    public static void upload(int program) {
        Lights u = uniforms.computeIfAbsent(program, Lights::new);
        if (u.params < 0) return;
        boolean on = active() && !SingleMeshVboRenderer.isWorldMissileOverlayDraw();
        long frame = IrisShadowBatchCollector.renderFrame();
        if (u.enabled == on && (!on || (frame > 0 && u.frame == frame))) return;
        u.enabled = on;
        u.frame = frame;
        if (!on) {
            GL20.glUniform4f(u.params, 0, 0, 0, 0);
            return;
        }
        var c = ModClothConfig.get().cinematicLighting;
        GL20.glUniform4f(u.params, c.ambientIntensity, c.specularIntensity, c.specularPower, 1);
        int key = c.keyLightColor;
        GL20.glUniform4f(u.key, channel(key, 16, c.keyLightIntensity), channel(key, 8, c.keyLightIntensity),
                channel(key, 0, c.keyLightIntensity), c.rimLightPower);
        color(u.fill, c.fillLightColor, c.fillLightIntensity);
        color(u.rim, c.rimLightColor, c.rimLightIntensity);
        aim(c.keyLightYaw, c.keyLightPitch, c.cameraRelative);
        GL20.glUniform3f(u.keyDir, direction.x, direction.y, direction.z);
        aim(55, -25, c.cameraRelative);
        GL20.glUniform3f(u.fillDir, direction.x, direction.y, direction.z);
        aim(c.rimLightYaw, c.rimLightPitch, c.cameraRelative);
        if (c.followExplosion) aimAtBlast();
        GL20.glUniform3f(u.rimDir, direction.x, direction.y, direction.z);
    }

    // Shader packs own the MRT layout. Reuse their exact mesh and matrices in the
    // existing main-target additive pass instead of writing to arbitrary G-buffers.
    private static final class Draw {
        IrisCompanionMesh mesh;
        final Matrix4f mv = new Matrix4f(), projection = new Matrix4f();
        boolean missile;
    }

    private static final ArrayList<Draw> draws = new ArrayList<>();
    private static int count;
    private static int overlay = -1, modelViewLoc, projectionLoc;
    private static long queuedFrame = -1;

    public static void queue(IrisCompanionMesh mesh, Matrix4f mv, boolean missile) {
        if (mesh == null || !active() || SingleMeshVboRenderer.isWorldMissileOverlayDraw()) return;
        long frame = IrisShadowBatchCollector.renderFrame();
        if (frame != queuedFrame) clear();
        queuedFrame = frame;
        if (count == draws.size()) draws.add(new Draw());
        Draw draw = draws.get(count++);
        draw.mesh = mesh;
        draw.mv.set(mv);
        draw.projection.set(RenderSystem.getProjectionMatrix());
        draw.missile = missile;
    }

    static boolean pending() {
        return count > 0 && queuedFrame == IrisShadowBatchCollector.renderFrame();
    }

    static void clear() {
        for (int i = 0; i < count; i++) draws.get(i).mesh = null;
        count = 0;
    }

    static void destroy() {
        clear();
        draws.clear();
        eligibilityFrame = -1;
        uniforms.clear();
        if (overlay > 0) GL20.glDeleteProgram(overlay);
        overlay = -1;
    }

    static void drawQueued() {
        if (!pending() || !active()) return;
        if (overlay < 0) {
            String path = "/assets/hbm_m/shaders/core/";
            String vs = GlShaderUtil.loadResource(CinematicLighting.class, path + "cinematic_companion.vsh");
            String fs = GlShaderUtil.loadResource(CinematicLighting.class, path + "block_lit.fsh");
            fs = fs.replace("#version 150", "#version 150\n#define HBM_COMPANION");
            // NEW_ENTITY positions, atlas coordinates and normalized packed normals.
            overlay = GlShaderUtil.createRasterProgram(vs, fs, Map.of(0, "Position", 2, "UV0", 5, "Normal"), "CinematicLighting");
            if (overlay == 0) return;
            modelViewLoc = GL20.glGetUniformLocation(overlay, "ModelViewMat");
            projectionLoc = GL20.glGetUniformLocation(overlay, "ProjMat");
        }
        if (overlay == 0) return;
        GlStateManager._glUseProgram(overlay);
        upload(overlay);
        GlStateManager._bindTexture(Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getId());
        RenderSystem.colorMask(true, true, true, false);
        // Screen blend leaves the existing highlights headroom, especially the exhaust.
        GlStateManager._blendFuncSeparate(GL11.GL_ONE_MINUS_DST_COLOR, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
        GL11.glDepthRange(0, 1);
        boolean offset = GL11.glIsEnabled(GL11.GL_POLYGON_OFFSET_FILL);
        float factor = GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_FACTOR);
        float units = GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_UNITS);
        try (var stack = org.lwjgl.system.MemoryStack.stackPush()) {
            var data = stack.mallocFloat(16);
            RenderSystem.enablePolygonOffset();
            for (int i = 0; i < count; i++) {
                Draw draw = draws.get(i);
                if (!draw.mesh.isBuilt()) continue;
                float bias = draw.missile ? -5 : -1;
                RenderSystem.polygonOffset(bias, bias);
                GL20.glUniformMatrix4fv(projectionLoc, false, draw.projection.get(data));
                GL20.glUniformMatrix4fv(modelViewLoc, false, draw.mv.get(data));
                GlStateManager._glBindVertexArray(draw.mesh.getVaoId());
                GL11.glDrawElements(GL11.GL_TRIANGLES, draw.mesh.getIndexCount(), GL11.GL_UNSIGNED_INT, 0L);
            }
        } finally {
            RenderSystem.polygonOffset(factor, units);
            if (!offset) RenderSystem.disablePolygonOffset();
        }
    }
}
