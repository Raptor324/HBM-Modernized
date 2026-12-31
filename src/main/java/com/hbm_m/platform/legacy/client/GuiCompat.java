package com.hbm_m.platform.legacy.client;

import java.util.List;
import java.util.Optional;

import org.joml.Matrix3x2fStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * [26.x] Maps legacy {@code GuiGraphics} calls (1.21.1) to {@code GuiGraphics} (26.x).
 *
 * <p>Stonecutter rewrites {@code guiGraphics.blit(a, b)} to {@code GuiCompat.blit(guiGraphics, a, b)}
 * (rules {@code mc26_gui_calls}/{@code mc26_gui_noarg}). Method names must match the old names,
 * otherwise the reverse rule does not apply.
 *
 * <p>Differences from 1.21.1: text requires an alpha component in 26.x (added as before in Font),
 * {@code blitOffset}/z is ignored, and {@code setColor} no longer exists.
 */
@SuppressWarnings("unused")
public final class GuiCompat {

    private GuiCompat() {}

    private static final RenderPipeline TEX = RenderPipelines.GUI_TEXTURED;

    /** Like the old Font: colors without alpha (&lt; 4) are drawn opaque. */
    private static int argb(int color) {
        return (color & 0xFC000000) == 0 ? color | 0xFF000000 : color;
    }

    // ---------------------------------------------------------------- blit

    /** Capture the opacity in the deferred GUI draw, before the next item changes it. */
    public static void blitItemOverlay(GuiGraphics gx, ResourceLocation tex, int x, int y, float opacity) {
        int color = (Math.round(255F * opacity) << 24) | 0xFFFFFF;
        gx.blit(TEX, tex, x, y, 0F, 0F, 16, 16, 16, 16, color);
    }

    /** blit(tex, x, y, u, v, w, h) on a 256x256 texture. */
    public static void blit(GuiGraphics gx, ResourceLocation tex, int x, int y, int u, int v, int w, int h) {
        gx.blit(TEX, tex, x, y, u, v, w, h, 256, 256);
    }

    public static void blit(GuiGraphics gx, ResourceLocation tex, int x, int y, float u, float v, int w, int h, int texW, int texH) {
        gx.blit(TEX, tex, x, y, u, v, w, h, texW, texH);
    }

    public static void blit(GuiGraphics gx, ResourceLocation tex, int x, int y, int blitOffset, float u, float v, int w, int h, int texW, int texH) {
        gx.blit(TEX, tex, x, y, u, v, w, h, texW, texH);
    }

    public static void blit(GuiGraphics gx, ResourceLocation tex, int x, int y, int w, int h, float u, float v, int uW, int vH, int texW, int texH) {
        gx.blit(TEX, tex, x, y, u, v, w, h, uW, vH, texW, texH);
    }

    public static void blit(GuiGraphics gx, ResourceLocation tex, int x1, int x2, int y1, int y2, int blitOffset, int uW, int vH, float u, float v, int texW, int texH) {
        gx.blit(TEX, tex, x1, y1, u, v, x2 - x1, y2 - y1, uW, vH, texW, texH);
    }

    public static void blit(GuiGraphics gx, int x, int y, int blitOffset, int w, int h, TextureAtlasSprite sprite) {
        gx.blitSprite(TEX, sprite, x, y, w, h);
    }

    public static void blit(GuiGraphics gx, int x, int y, int blitOffset, int w, int h, TextureAtlasSprite sprite,
                            float r, float gr, float b, float a) {
        int color = ((int) (a * 255) & 0xFF) << 24 | ((int) (r * 255) & 0xFF) << 16 | ((int) (gr * 255) & 0xFF) << 8 | ((int) (b * 255) & 0xFF);
        gx.blitSprite(TEX, sprite, x, y, w, h, color);
    }

    public static void blitSprite(GuiGraphics gx, ResourceLocation sprite, int x, int y, int w, int h) {
        gx.blitSprite(TEX, sprite, x, y, w, h);
    }

    public static void blitSprite(GuiGraphics gx, ResourceLocation sprite, int x, int y, int blitOffset, int w, int h) {
        gx.blitSprite(TEX, sprite, x, y, w, h);
    }

    public static void blitSprite(GuiGraphics gx, ResourceLocation sprite, int texW, int texH, int u, int v, int x, int y, int w, int h) {
        gx.blitSprite(TEX, sprite, texW, texH, u, v, x, y, w, h);
    }

    // ---------------------------------------------------------------- Text

    public static int drawString(GuiGraphics gx, Font font, String text, int x, int y, int color) {
        return drawString(gx, font, text, x, y, color, true);
    }

    public static int drawString(GuiGraphics gx, Font font, String text, int x, int y, int color, boolean shadow) {
        if (text == null) return x;
        gx.text(font, text, x, y, argb(color), shadow);
        return x + font.width(text) + (shadow ? 1 : 0);
    }

    public static int drawString(GuiGraphics gx, Font font, String text, float x, float y, int color, boolean shadow) {
        return drawString(gx, font, text, Math.round(x), Math.round(y), color, shadow);
    }

    public static int drawString(GuiGraphics gx, Font font, Component text, int x, int y, int color) {
        return drawString(gx, font, text, x, y, color, true);
    }

    public static int drawString(GuiGraphics gx, Font font, Component text, int x, int y, int color, boolean shadow) {
        gx.text(font, text, x, y, argb(color), shadow);
        return x + font.width(text) + (shadow ? 1 : 0);
    }

    public static int drawString(GuiGraphics gx, Font font, FormattedCharSequence text, int x, int y, int color) {
        return drawString(gx, font, text, x, y, color, true);
    }

    public static int drawString(GuiGraphics gx, Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow) {
        gx.text(font, text, x, y, argb(color), shadow);
        return x + font.width(text) + (shadow ? 1 : 0);
    }

    public static int drawString(GuiGraphics gx, Font font, FormattedCharSequence text, float x, float y, int color, boolean shadow) {
        return drawString(gx, font, text, Math.round(x), Math.round(y), color, shadow);
    }

    public static void drawCenteredString(GuiGraphics gx, Font font, String text, int x, int y, int color) {
        gx.centeredText(font, text, x, y, argb(color));
    }

    public static void drawCenteredString(GuiGraphics gx, Font font, Component text, int x, int y, int color) {
        gx.centeredText(font, text, x, y, argb(color));
    }

    public static void drawCenteredString(GuiGraphics gx, Font font, FormattedCharSequence text, int x, int y, int color) {
        gx.centeredText(font, text, x, y, argb(color));
    }

    public static void drawWordWrap(GuiGraphics gx, Font font, FormattedText text, int x, int y, int width, int color) {
        gx.textWithWordWrap(font, text, x, y, width, argb(color));
    }

    // ---------------------------------------------------------------- Items

    public static void renderItem(GuiGraphics gx, ItemStack stack, int x, int y) {
        gx.item(stack, x, y);
    }

    public static void renderItem(GuiGraphics gx, ItemStack stack, int x, int y, int seed) {
        gx.item(stack, x, y, seed);
    }

    public static void renderItem(GuiGraphics gx, ItemStack stack, int x, int y, int seed, int guiOffset) {
        gx.item(stack, x, y, seed);
    }

    public static void renderItem(GuiGraphics gx, LivingEntity entity, ItemStack stack, int x, int y, int seed) {
        gx.item(entity, stack, x, y, seed);
    }

    public static void renderItem(GuiGraphics gx, LivingEntity entity, Level level, ItemStack stack, int x, int y, int seed) {
        gx.item(entity, stack, x, y, seed);
    }

    public static void renderFakeItem(GuiGraphics gx, ItemStack stack, int x, int y) {
        gx.fakeItem(stack, x, y);
    }

    public static void renderFakeItem(GuiGraphics gx, ItemStack stack, int x, int y, int seed) {
        gx.fakeItem(stack, x, y, seed);
    }

    public static void renderItemDecorations(GuiGraphics gx, Font font, ItemStack stack, int x, int y) {
        gx.itemDecorations(font, stack, x, y);
    }

    public static void renderItemDecorations(GuiGraphics gx, Font font, ItemStack stack, int x, int y, String text) {
        gx.itemDecorations(font, stack, x, y, text);
    }

    // ---------------------------------------------------------------- Tooltips

    public static void renderTooltip(GuiGraphics gx, Font font, ItemStack stack, int x, int y) {
        gx.setTooltipForNextFrame(font, stack, x, y);
    }

    public static void renderTooltip(GuiGraphics gx, Font font, Component text, int x, int y) {
        gx.setTooltipForNextFrame(font, text, x, y);
    }

    public static void renderTooltip(GuiGraphics gx, Font font, List<? extends FormattedCharSequence> lines, int x, int y) {
        gx.setTooltipForNextFrame(font, lines, x, y);
    }

    public static void renderTooltip(GuiGraphics gx, Font font, List<Component> lines, Optional<TooltipComponent> image, int x, int y) {
        gx.setTooltipForNextFrame(font, lines, image, x, y);
    }

    public static void renderComponentTooltip(GuiGraphics gx, Font font, List<Component> lines, int x, int y) {
        gx.setComponentTooltipForNextFrame(font, lines, x, y);
    }

    public static void renderComponentTooltip(GuiGraphics gx, Font font, List<Component> lines, int x, int y, ItemStack stack) {
        gx.setComponentTooltipForNextFrame(font, lines, x, y);
    }

    // ---------------------------------------------------------------- Linien / Rahmen

    public static void hLine(GuiGraphics gx, int minX, int maxX, int y, int color) {
        gx.horizontalLine(minX, maxX, y, color);
    }

    public static void vLine(GuiGraphics gx, int x, int minY, int maxY, int color) {
        gx.verticalLine(x, minY, maxY, color);
    }

    public static void renderOutline(GuiGraphics gx, int x, int y, int w, int h, int color) {
        gx.outline(x, y, w, h, color);
    }

    // ---------------------------------------------------------------- State

    /** {@code RenderSystem.setShaderColor}-style tinting no longer exists for GUI submissions. */
    public static void setColor(GuiGraphics gx, float r, float gr, float b, float a) {
    }

    /** Flushes collected 3D geometry ({@link GuiGeometry}); 26.x collects everything else itself. */
    public static void flush(GuiGraphics gx) {
        GuiGeometry.flush();
    }

    public static Pose pose(GuiGraphics gx) {
        // Immediate-mode callers grab the pose beforehand: remember context for LegacyGuiMesh.
        com.hbm_m.platform.legacy.client.render.LegacyGuiMesh.use(gx);
        Matrix3x2fStack stack = gx.pose();
        Pose cached = lastPose;
        // Same GUI (identity) and inside our own pushPose: reuse so 3D parts (z, rotations around x/y)
        // persist across multiple pose(g) calls. Otherwise restart from the 2D matrix.
        if (cached == null || cached.stack != stack || cached.isEmpty()) {
            cached = new Pose(stack);
            lastPose = cached;
        }
        return cached;
    }

    private static Pose lastPose;

    /**
     * PoseStack wrapper around 26.x's 2D matrix ({@code Matrix3x2fStack}). Every transform goes to both: the
     * 2D matrix (z components dropped, rotations only around z) for GUI submissions, and the inherited 3D {@link PoseStack}
     * (seeded from the 2D matrix) for world renderers drawing in the GUI (rocket, weapon, and ghost-item previews
     * via {@code LegacyClient.guiBufferSource}). This lets the GUI pose be passed directly as a {@code PoseStack}.
     */
    public static final class Pose extends com.mojang.blaze3d.vertex.PoseStack {
        private final Matrix3x2fStack stack;

        Pose(Matrix3x2fStack stack) {
            this.stack = stack;
            super.last().pose().set(matrix4(stack));
        }

        public Matrix3x2fStack matrix() {
            return stack;
        }

        @Override
        public void pushPose() {
            stack.pushMatrix();
            super.pushPose();
        }

        @Override
        public void popPose() {
            stack.popMatrix();
            super.popPose();
        }

        @Override
        public void translate(double x, double y, double z) {
            translate((float) x, (float) y, (float) z);
        }

        /** Integer overload: otherwise {@code translate(int, int, int)} is ambiguous between float and double. */
        public void translate(int x, int y, int z) {
            translate((float) x, (float) y, (float) z);
        }

        @Override
        public void translate(float x, float y, float z) {
            stack.translate(x, y);
            super.translate(x, y, z);
        }

        @Override
        public void scale(float x, float y, float z) {
            stack.scale(x, y);
            super.scale(x, y, z);
        }

        @Override
        public void rotate(org.joml.Quaternionfc rotation) {
            Vector3f euler = new Quaternionf(rotation).getEulerAnglesZYX(new Vector3f());
            stack.rotate(euler.z);
            super.rotate(rotation);
        }

        @Override
        public void mulPose(org.joml.Matrix4fc m) {
            stack.mul(new org.joml.Matrix3x2f(m.m00(), m.m01(), m.m10(), m.m11(), m.m30(), m.m31()));
            super.mulPose (m); // Leerzeichen: sonst greift die mulPose-Regel
        }

        /** {@code pose().last().pose()} from 1.21.1: the current matrix (3D stack seeded from the 2D matrix). */
        public org.joml.Matrix4f pose() {
            return super.last().pose();
        }

        private static org.joml.Matrix4f matrix4(Matrix3x2fStack s) {
            org.joml.Matrix4f m = new org.joml.Matrix4f();
            m.m00(s.m00()).m01(s.m01()).m10(s.m10()).m11(s.m11()).m30(s.m20()).m31(s.m21());
            return m;
        }
    }
}
