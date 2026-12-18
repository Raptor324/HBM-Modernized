package com.hbm_m.platform.legacy.client.render;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.jspecify.annotations.Nullable;

import com.hbm_m.lib.RefStrings;
import com.hbm_m.platform.legacy.client.LegacyRenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.api.vertex.VertexFormatElement;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * [26.x] Immediate-Mode-Zeichnen in der GUI: {@link BufferUploader#drawWithShader} gibt das fertige Mesh hier ab,
 * solange ein GUI-Durchgang läuft (HUD über {@code RenderGuiEvent}, Screens über {@code ScreenEvent.Render}).
 * Das Mesh wird ausgelesen (Position, Farbe, UV) und als eigenes {@link GuiElementRenderState} an den
 * {@link GuiGraphicsExtractor} übergeben: mit Textur ({@code setShaderTexture(0, id)}) über
 * {@link RenderPipelines#GUI_TEXTURED}, sonst über {@link RenderPipelines#GUI}.
 *
 * <p>Die GUI-Pipelines zeichnen Quads: Dreiecke, Fächer und Streifen werden zu entarteten Quads, Linien zu
 * 1-Pixel-Quads. Positionen kommen schon transformiert an (die alten Aufrufer multiplizieren selbst mit
 * {@code pose().last().pose()}). Die Shader-Farbe ({@code RenderSystem.setShaderColor}) wird eingerechnet.
 * Eigene GL-Shader und GL-Textur-IDs lassen sich so nicht abbilden; dafür gilt die Standard-Pipeline.
 */
@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
public final class LegacyGuiMesh {

	private static @Nullable GuiGraphicsExtractor current;

	private LegacyGuiMesh() {}

	// ------------------------------------------------------------------ GUI-Kontext

	@SubscribeEvent
	public static void onHudPre(RenderGuiEvent.Pre event) {
		current = event.getGuiGraphics();
	}

	@SubscribeEvent
	public static void onHudPost(RenderGuiEvent.Post event) {
		current = null;
	}

	@SubscribeEvent
	public static void onScreenPre(ScreenEvent.Render.Pre event) {
		current = event.getGuiGraphics();
	}

	@SubscribeEvent
	public static void onScreenPost(ScreenEvent.Render.Post event) {
		current = null;
	}

	/** Setzt den Kontext explizit (z. B. aus {@code GuiCompat.pose(gx)}), falls kein Event ihn gesetzt hat. */
	public static void use(GuiGraphicsExtractor gx) {
		current = gx;
	}

	public static @Nullable GuiGraphicsExtractor current() {
		return current;
	}

	// ------------------------------------------------------------------ Abgabe

	/** @return {@code true}, wenn das Mesh als GUI-Element übernommen wurde */
	public static boolean submit(MeshData mesh) {
		GuiGraphicsExtractor gx = current;
		if (gx == null) return false;
		MeshData.DrawState draw = mesh.drawState();
		VertexFormat format = draw.format();
		VertexFormatElement pos = format.getElement(DefaultVertexFormat.POSITION_SEMANTIC_NAME);
		if (pos == null || draw.vertexCount() == 0) return true;
		VertexFormatElement col = format.getElement(DefaultVertexFormat.COLOR_SEMANTIC_NAME);
		VertexFormatElement uv = format.getElement(DefaultVertexFormat.UV0_SEMANTIC_NAME);

		int n = draw.vertexCount();
		int stride = format.getVertexSize();
		ByteBuffer buf = mesh.vertexBuffer().duplicate().order(ByteOrder.nativeOrder());
		int base = buf.position();
		float[] x = new float[n], y = new float[n], u = new float[n], v = new float[n];
		int[] c = new int[n];
		float[] tint = LegacyRenderSystem.getShaderColor();
		for (int i = 0; i < n; i++) {
			int o = base + i * stride;
			x[i] = buf.getFloat(o + pos.offset());
			y[i] = buf.getFloat(o + pos.offset() + 4);
			int argb = 0xFFFFFFFF;
			if (col != null) {
				int r = buf.get(o + col.offset()) & 0xFF, g = buf.get(o + col.offset() + 1) & 0xFF;
				int b = buf.get(o + col.offset() + 2) & 0xFF, a = buf.get(o + col.offset() + 3) & 0xFF;
				argb = a << 24 | r << 16 | g << 8 | b;
			}
			c[i] = tint(argb, tint);
			if (uv != null) {
				u[i] = buf.getFloat(o + uv.offset());
				v[i] = buf.getFloat(o + uv.offset() + 4);
			}
		}

		int[] order = quadOrder(draw.primitiveTopology(), n);
		if (order == null) order = lineQuads(draw.primitiveTopology(), x, y, u, v, c);
		if (order == null || order.length == 0) return true;

		TextureSetup texture = TextureSetup.noTexture();
		RenderPipeline pipeline = RenderPipelines.GUI;
		Identifier texId = LegacyRenderSystem.getShaderTextureLocation(0);
		if (uv != null && texId != null) {
			AbstractTexture tex = Minecraft.getInstance().getTextureManager().getTexture(texId);
			texture = TextureSetup.singleTexture(tex.getTextureView(), tex.getSampler());
			pipeline = RenderPipelines.GUI_TEXTURED;
		}
		gx.submitGuiElementRenderState(new Element(pipeline, texture, x, y, u, v, c, order, pipeline == RenderPipelines.GUI_TEXTURED,
				gx.peekScissorStack(), bounds(x, y)));
		return true;
	}

	private static int tint(int argb, float[] t) {
		if (t[0] == 1f && t[1] == 1f && t[2] == 1f && t[3] == 1f) return argb;
		int a = Math.round(((argb >>> 24) & 0xFF) * t[3]), r = Math.round(((argb >>> 16) & 0xFF) * t[0]);
		int g = Math.round(((argb >>> 8) & 0xFF) * t[1]), b = Math.round((argb & 0xFF) * t[2]);
		return a << 24 | r << 16 | g << 8 | b;
	}

	/** Vertex-Reihenfolge als Quads (je 4 Indizes) oder {@code null} für Linien. */
	private static int @Nullable [] quadOrder(PrimitiveTopology topology, int n) {
		switch (topology) {
			case QUADS: {
				int q = n / 4;
				int[] out = new int[q * 4];
				for (int i = 0; i < out.length; i++) out[i] = i;
				return out;
			}
			case TRIANGLES: {
				int t = n / 3;
				int[] out = new int[t * 4];
				for (int i = 0; i < t; i++) {
					out[i * 4] = i * 3;
					out[i * 4 + 1] = i * 3 + 1;
					out[i * 4 + 2] = i * 3 + 2;
					out[i * 4 + 3] = i * 3 + 2;
				}
				return out;
			}
			case TRIANGLE_FAN: {
				int t = Math.max(0, n - 2);
				int[] out = new int[t * 4];
				for (int i = 0; i < t; i++) {
					out[i * 4] = 0;
					out[i * 4 + 1] = i + 1;
					out[i * 4 + 2] = i + 2;
					out[i * 4 + 3] = i + 2;
				}
				return out;
			}
			case TRIANGLE_STRIP: {
				int t = Math.max(0, n - 2);
				int[] out = new int[t * 4];
				for (int i = 0; i < t; i++) {
					boolean even = (i & 1) == 0;
					out[i * 4] = i;
					out[i * 4 + 1] = even ? i + 1 : i + 2;
					out[i * 4 + 2] = even ? i + 2 : i + 1;
					out[i * 4 + 3] = out[i * 4 + 2];
				}
				return out;
			}
			default:
				return null;
		}
	}

	/** Linien als 1-Pixel-Quads; die Quad-Ecken werden an die Arrays angehängt (deshalb in-place erweitert). */
	private static int @Nullable [] lineQuads(PrimitiveTopology topology, float[] x, float[] y, float[] u, float[] v, int[] c) {
		boolean strip = topology == PrimitiveTopology.DEBUG_LINE_STRIP;
		if (topology != PrimitiveTopology.LINES && topology != PrimitiveTopology.DEBUG_LINES && !strip) return new int[0];
		// Die Linienenden werden direkt als Quad-Indizes mit versetzten Kopien abgebildet: siehe LineElement.
		int segments = strip ? Math.max(0, x.length - 1) : x.length / 2;
		int[] out = new int[segments * 2];
		for (int s = 0; s < segments; s++) {
			out[s * 2] = strip ? s : s * 2;
			out[s * 2 + 1] = strip ? s + 1 : s * 2 + 1;
		}
		// Negatives Vorzeichen im ersten Eintrag markiert „Linien" für Element#buildVertices.
		int[] marked = new int[out.length + 1];
		marked[0] = -1;
		System.arraycopy(out, 0, marked, 1, out.length);
		return marked;
	}

	private static @Nullable ScreenRectangle bounds(float[] x, float[] y) {
		float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
		for (int i = 0; i < x.length; i++) {
			minX = Math.min(minX, x[i]);
			minY = Math.min(minY, y[i]);
			maxX = Math.max(maxX, x[i]);
			maxY = Math.max(maxY, y[i]);
		}
		if (minX > maxX) return null;
		int x0 = (int) Math.floor(minX) - 1, y0 = (int) Math.floor(minY) - 1;
		return new ScreenRectangle(x0, y0, (int) Math.ceil(maxX) + 1 - x0, (int) Math.ceil(maxY) + 1 - y0);
	}

	private record Element(RenderPipeline pipeline, TextureSetup textureSetup, float[] x, float[] y, float[] u, float[] v,
			int[] c, int[] order, boolean textured, @Nullable ScreenRectangle scissorArea, @Nullable ScreenRectangle bounds)
			implements GuiElementRenderState {

		@Override
		public void buildVertices(VertexConsumer consumer) {
			if (order.length > 0 && order[0] == -1) {
				for (int s = 1; s + 1 < order.length; s += 2) line(consumer, order[s], order[s + 1]);
				return;
			}
			for (int i : order) vertex(consumer, i, x[i], y[i]);
		}

		private void line(VertexConsumer consumer, int a, int b) {
			float dx = x[b] - x[a], dy = y[b] - y[a];
			float len = (float) Math.sqrt(dx * dx + dy * dy);
			if (len < 1.0E-4f) return;
			float nx = -dy / len * 0.5f, ny = dx / len * 0.5f;
			vertex(consumer, a, x[a] + nx, y[a] + ny);
			vertex(consumer, a, x[a] - nx, y[a] - ny);
			vertex(consumer, b, x[b] - nx, y[b] - ny);
			vertex(consumer, b, x[b] + nx, y[b] + ny);
		}

		private void vertex(VertexConsumer consumer, int i, float px, float py) {
			VertexConsumer vc = consumer.addVertex(px, py, 0.0F);
			if (textured) vc.setUv(u[i], v[i]);
			vc.setColor(c[i]);
		}
	}
}
