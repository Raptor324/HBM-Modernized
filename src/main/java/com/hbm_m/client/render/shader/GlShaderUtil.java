package com.hbm_m.client.render.shader;

import com.hbm_m.client.render.debug.GlDebugMarkers;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.platform.RenderHooks;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL43;
import org.lwjgl.opengl.GLCapabilities;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Unified OpenGL shader compilation and linking utility.
 * Guarantees zero GL resource leaks on compilation and link failures.
 */
public final class GlShaderUtil {

    private static int copyReadFbo = -1;
    private static int copyDrawFbo = -1;

    private GlShaderUtil() {}

    /**
     * Compiles a single shader stage. Returns shader ID > 0 on success;
     * on failure deletes the shader object, logs a warning, and returns 0.
     */
    public static int compileShader(int type, String source, String debugName) {
        int shader = GL20.glCreateShader(type);
        RenderHooks.safeShaderSource(shader, source);
        GL20.glCompileShader(shader);
        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            String log = GL20.glGetShaderInfoLog(shader, 4096);
            GL20.glDeleteShader(shader);
            String formattedSource = formatSourceWithLineNumbers(source);
            MainRegistry.LOGGER.warn("[HBM-M] GlShaderUtil: {} compile failed:\n{}\nSource:\n{}", debugName, log, formattedSource);
            return 0;
        }
        return shader;
    }

    /**
     * Formats shader source code with 1-based line numbers for diagnostic logging.
     *
     * @param source the GLSL shader source code
     * @return line-numbered source string ("1: ...\n2: ...\n")
     */
    public static String formatSourceWithLineNumbers(String source) {
        if (source == null) {
            return "<null source>";
        }
        String[] lines = source.split("\\r?\\n");
        StringBuilder sb = new StringBuilder(source.length() + lines.length * 8);
        for (int i = 0; i < lines.length; i++) {
            sb.append(i + 1).append(": ").append(lines[i]).append('\n');
        }
        return sb.toString();
    }

    /**
     * Compiles and links a compute shader program from source string.
     * Deletes shader object after attach/link. Returns program ID > 0 on success,
     * or 0 on failure (with complete resource cleanup).
     */
    public static int createComputeProgram(String source, String debugName) {
        int cs = compileShader(GL43.GL_COMPUTE_SHADER, source, debugName);
        if (cs == 0) {
            return 0;
        }

        int program = GL20.glCreateProgram();
        GL20.glAttachShader(program, cs);
        GL20.glLinkProgram(program);
        GL20.glDeleteShader(cs);

        if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            String log = GL20.glGetProgramInfoLog(program, 4096);
            GL20.glDeleteProgram(program);
            MainRegistry.LOGGER.warn("[HBM-M] GlShaderUtil: {} link failed: {}", debugName, log);
            return 0;
        }
        if (GlDebugMarkers.ENABLED) {
            GlDebugMarkers.labelProgram(program, debugName);
        }
        return program;
    }

    /**
     * Compiles and links a raster program (vertex + fragment).
     * Binds attribute locations if provided.
     * Guaranteed zero GL leaks on compile or link failure.
     */
    public static int createRasterProgram(String vshSource, String fshSource,
                                          Map<Integer, String> attribLocations,
                                          String debugName) {
        return createRasterProgram(vshSource, fshSource, attribLocations, null, debugName);
    }

    /**
     * Compiles and links a raster program (vertex + fragment) with optional vertex attribute
     * and MRT fragment output bindings (GL 3.0 {@code glBindFragDataLocation}, compatible with
     * GLSL {@code #version 150} without requiring GLSL 330 {@code layout(location)} qualifiers).
     * Guaranteed zero GL leaks on compile or link failure.
     */
    public static int createRasterProgram(String vshSource, String fshSource,
                                          Map<Integer, String> attribLocations,
                                          Map<Integer, String> fragDataLocations,
                                          String debugName) {
        int vs = compileShader(GL20.GL_VERTEX_SHADER, vshSource, debugName + "_VS");
        int fs = compileShader(GL20.GL_FRAGMENT_SHADER, fshSource, debugName + "_FS");
        if (vs == 0 || fs == 0) {
            if (vs != 0) GL20.glDeleteShader(vs);
            if (fs != 0) GL20.glDeleteShader(fs);
            return 0;
        }

        int program = GL20.glCreateProgram();
        GL20.glAttachShader(program, vs);
        GL20.glAttachShader(program, fs);

        if (attribLocations != null) {
            for (Map.Entry<Integer, String> entry : attribLocations.entrySet()) {
                GL20.glBindAttribLocation(program, entry.getKey(), entry.getValue());
            }
        }
        if (fragDataLocations != null) {
            for (Map.Entry<Integer, String> entry : fragDataLocations.entrySet()) {
                GL30.glBindFragDataLocation(program, entry.getKey(), entry.getValue());
            }
        }

        GL20.glLinkProgram(program);
        GL20.glDeleteShader(vs);
        GL20.glDeleteShader(fs);

        if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            String log = GL20.glGetProgramInfoLog(program, 4096);
            GL20.glDeleteProgram(program);
            MainRegistry.LOGGER.warn("[HBM-M] GlShaderUtil: {} link failed: {}", debugName, log);
            return 0;
        }
        if (GlDebugMarkers.ENABLED) {
            GlDebugMarkers.labelProgram(program, debugName);
        }
        return program;
    }

    /**
     * Loads raw text from a classpath resource path using the GlShaderUtil classloader.
     */
    public static String loadResource(String path) {
        return loadResource(GlShaderUtil.class, path);
    }

    /**
     * Loads raw text from a classpath resource path using the given anchor class.
     */
    public static String loadResource(Class<?> anchor, String path) {
        try (InputStream in = anchor.getResourceAsStream(path)) {
            if (in == null) throw new IllegalArgumentException("Resource not found: " + path);
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line).append('\n');
                }
                return sb.toString();
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to read shader resource: " + path, e);
        }
    }

    /**
     * Copies a 2D color texture using {@code glCopyImageSubData} (GL 4.3 / ARB_copy_image)
     * when available, falling back to a GL 3.0 {@code glBlitFramebuffer} copy on older drivers.
     */
    public static boolean copyColorTexture2D(int srcTex, int dstTex, int width, int height) {
        return copyTexture2D(srcTex, dstTex, width, height, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_COLOR_BUFFER_BIT);
    }

    /**
     * Copies a 2D depth (or depth-stencil) texture using {@code glCopyImageSubData} (GL 4.3)
     * when available, falling back to a GL 3.0 {@code glBlitFramebuffer} copy on older drivers.
     */
    public static boolean copyDepthTexture2D(int srcTex, int dstTex, int width, int height, boolean hasStencil) {
        int attachment = hasStencil ? GL30.GL_DEPTH_STENCIL_ATTACHMENT : GL30.GL_DEPTH_ATTACHMENT;
        int mask = hasStencil ? (GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_STENCIL_BUFFER_BIT) : GL11.GL_DEPTH_BUFFER_BIT;
        return copyTexture2D(srcTex, dstTex, width, height, attachment, mask);
    }

    // 2-slot verified cache for glCopyImageSubData (covers snapshot src->dst and restore dst->src)
    // so steady-state frames avoid synchronous glGetError() driver pipeline stalls.
    private static int copyImgSrcA = -1, copyImgDstA = -1, copyImgWA = -1, copyImgHA = -1;
    private static int copyImgSrcB = -1, copyImgDstB = -1, copyImgWB = -1, copyImgHB = -1;

    /**
     * Copies a 2D texture via {@code glCopyImageSubData} when supported, or via
     * {@code glBlitFramebuffer} between two scratch FBOs as a GL 3.0 fallback.
     */
    public static boolean copyTexture2D(int srcTex, int dstTex, int width, int height, int attachment, int blitMask) {
        if (srcTex <= 0 || dstTex <= 0 || width <= 0 || height <= 0) {
            return false;
        }
        GLCapabilities caps = GL.getCapabilities();
        if (caps != null && caps.glCopyImageSubData != 0L) {
            if ((srcTex == copyImgSrcA && dstTex == copyImgDstA && width == copyImgWA && height == copyImgHA)
                    || (srcTex == copyImgSrcB && dstTex == copyImgDstB && width == copyImgWB && height == copyImgHB)) {
                GL43.glCopyImageSubData(srcTex, GL11.GL_TEXTURE_2D, 0, 0, 0, 0,
                        dstTex, GL11.GL_TEXTURE_2D, 0, 0, 0, 0, width, height, 1);
                return true;
            }
            for (int _e = 0; _e < 8 && GL11.glGetError() != GL11.GL_NO_ERROR; _e++) { /* clear stale */ }
            GL43.glCopyImageSubData(srcTex, GL11.GL_TEXTURE_2D, 0, 0, 0, 0,
                    dstTex, GL11.GL_TEXTURE_2D, 0, 0, 0, 0, width, height, 1);
            if (GL11.glGetError() == GL11.GL_NO_ERROR) {
                copyImgSrcB = copyImgSrcA; copyImgDstB = copyImgDstA; copyImgWB = copyImgWA; copyImgHB = copyImgHA;
                copyImgSrcA = srcTex; copyImgDstA = dstTex; copyImgWA = width; copyImgHA = height;
                return true;
            }
        }
        return blitCopyTexture2D(srcTex, dstTex, width, height, attachment, blitMask);
    }

    private static boolean blitCopyTexture2D(int srcTex, int dstTex, int width, int height, int attachment, int blitMask) {
        if (copyReadFbo != -1 && !GL30.glIsFramebuffer(copyReadFbo)) copyReadFbo = -1;
        if (copyDrawFbo != -1 && !GL30.glIsFramebuffer(copyDrawFbo)) copyDrawFbo = -1;
        if (copyReadFbo == -1) copyReadFbo = GL30.glGenFramebuffers();
        if (copyDrawFbo == -1) copyDrawFbo = GL30.glGenFramebuffers();
        if (copyReadFbo <= 0 || copyDrawFbo <= 0) return false;

        int prevReadFb = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevDrawFb = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        boolean scissorWasEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        boolean isDepth = (attachment == GL30.GL_DEPTH_ATTACHMENT || attachment == GL30.GL_DEPTH_STENCIL_ATTACHMENT);
        try {
            if (scissorWasEnabled) {
                GL11.glDisable(GL11.GL_SCISSOR_TEST);
            }
            for (int _e = 0; _e < 8 && GL11.glGetError() != GL11.GL_NO_ERROR; _e++) { /* clear stale */ }

            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, copyReadFbo);
            GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, attachment, GL11.GL_TEXTURE_2D, srcTex, 0);
            GL11.glReadBuffer(isDepth ? GL11.GL_NONE : GL30.GL_COLOR_ATTACHMENT0);
            if (GL30.glCheckFramebufferStatus(GL30.GL_READ_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
                return false;
            }

            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copyDrawFbo);
            GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, attachment, GL11.GL_TEXTURE_2D, dstTex, 0);
            GL11.glDrawBuffer(isDepth ? GL11.GL_NONE : GL30.GL_COLOR_ATTACHMENT0);
            if (GL30.glCheckFramebufferStatus(GL30.GL_DRAW_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
                return false;
            }

            GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, blitMask, GL11.GL_NEAREST);
            return GL11.glGetError() == GL11.GL_NO_ERROR;
        } finally {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, copyReadFbo);
            GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, attachment, GL11.GL_TEXTURE_2D, 0, 0);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copyDrawFbo);
            GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, attachment, GL11.GL_TEXTURE_2D, 0, 0);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFb);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFb);
            if (scissorWasEnabled) {
                GL11.glEnable(GL11.GL_SCISSOR_TEST);
            }
        }
    }

    /**
     * Releases scratch FBOs used by the GL 3.0 texture copy fallback.
     */
    public static void destroyCopyFbos() {
        if (copyReadFbo != -1) {
            GL30.glDeleteFramebuffers(copyReadFbo);
            copyReadFbo = -1;
        }
        if (copyDrawFbo != -1) {
            GL30.glDeleteFramebuffers(copyDrawFbo);
            copyDrawFbo = -1;
        }
    }
}
