package com.hbm_m.platform.legacy.client.render;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.hbm_m.platform.legacy.client.LegacyRenderSystem;
import com.hbm_m.platform.legacy.client.RecordingBufferSource;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.LightCoordsUtil;

/**
 * [26.x] Immediate-mode drawing in the <b>world</b>: while a legacy renderer is running (BER, entity renderer – they
 * set {@link RecordingBufferSource#currentCollector()}), {@link BufferUploader#drawWithShader} hands off the mesh here.
 * From the last set immediate state (vanilla shader, texture 0, blend, depth, cull via
 * {@link LegacyRenderSystem#STATE}), a RenderType is built via {@link RenderStateShard#create} (cached per
 * state) and the geometry is submitted into the collector via {@code submitCustomGeometry}.
 *
 * <p>As with the legacy callers, positions arrive already transformed by the PoseStack matrix (camera-relative,
 * as in {@code RecordingBufferSource}). Custom GL shaders and GL texture IDs are mapped to the standard pipelines by
 * vertex format.
 */
public final class LegacyWorldMesh {

	private static final Map<String, RenderType> TYPES = new ConcurrentHashMap<>();

	private LegacyWorldMesh() {}

	/** @return {@code true} if the mesh was handed off to an active collector */
	public static boolean submit(MeshData mesh) {
		SubmitNodeCollector collector = RecordingBufferSource.currentCollector();
		if (collector == null) return false;
		MeshData.DrawState draw = mesh.drawState();
		VertexFormat format = draw.format();
		VertexFormatElement pos = format.getElement(DefaultVertexFormat.POSITION_SEMANTIC_NAME);
		if (pos == null || draw.vertexCount() == 0) return true;
		VertexFormatElement col = format.getElement(DefaultVertexFormat.COLOR_SEMANTIC_NAME);
		VertexFormatElement uv = format.getElement(DefaultVertexFormat.UV0_SEMANTIC_NAME);
		LegacyVertexMode mode = mode(draw.primitiveTopology());
		if (mode == null) return true;

		ResourceLocation texture = uv != null ? LegacyRenderSystem.getShaderTextureLocation(0) : null;
		RenderType type = renderType(texture, uv != null && texture != null, mode);

		int n = draw.vertexCount();
		int stride = format.getVertexSize();
		ByteBuffer buf = mesh.vertexBuffer().duplicate().order(ByteOrder.nativeOrder());
		int base = buf.position();
		float[] tint = LegacyRenderSystem.getShaderColor();
		RecordingBufferSource recorder = new RecordingBufferSource();
		VertexConsumer vc = recorder.getBuffer(type);
		for (int i = 0; i < n; i++) {
			int o = base + i * stride;
			int argb = 0xFFFFFFFF;
			if (col != null) {
				argb = (buf.get(o + col.offset() + 3) & 0xFF) << 24 | (buf.get(o + col.offset()) & 0xFF) << 16
						| (buf.get(o + col.offset() + 1) & 0xFF) << 8 | (buf.get(o + col.offset() + 2) & 0xFF);
			}
			VertexConsumer v = vc.addVertex(buf.getFloat(o + pos.offset()), buf.getFloat(o + pos.offset() + 4),
					buf.getFloat(o + pos.offset() + 8));
			v.setColor(tint(argb, tint));
			if (uv != null) v.setUv(buf.getFloat(o + uv.offset()), buf.getFloat(o + uv.offset() + 4));
			v.setLight(LightCoordsUtil.FULL_BRIGHT);
			v.setNormal(0.0F, 1.0F, 0.0F);
		}
		recorder.flushTo(collector);
		return true;
	}

	private static RenderType renderType(ResourceLocation texture, boolean textured, LegacyVertexMode mode) {
		LegacyRenderSystem.ImmediateState s = LegacyRenderSystem.STATE;
		String shader = LegacyRenderSystem.getVanillaShader();
		int[] bf = s.blendFunc;
		String key = (shader == null ? "fmt" : shader) + '|' + (textured ? texture : "-") + '|' + mode + '|'
				+ (s.blend ? bf[0] + "," + bf[1] + "," + bf[2] + "," + bf[3] : "opaque") + '|'
				+ (s.depthTest ? s.depthFunc : -1) + '|' + s.depthMask + '|' + s.cull;
		return TYPES.computeIfAbsent(key, k -> {
			RenderStateShard.CompositeState.Builder b = RenderStateShard.CompositeState.builder()
					.setTextureState(textured ? new RenderStateShard.TextureStateShard(texture, false, false) : RenderStateShard.NO_TEXTURE)
					.setTransparencyState(s.blend ? blend(bf.clone()) : RenderStateShard.NO_TRANSPARENCY)
					.setDepthTestState(s.depthTest ? new RenderStateShard.DepthTestStateShard("immediate", s.depthFunc)
							: RenderStateShard.NO_DEPTH_TEST)
					.setCullState(s.cull ? RenderStateShard.CULL : RenderStateShard.NO_CULL)
					.setWriteMaskState(s.depthMask ? RenderStateShard.COLOR_DEPTH_WRITE : RenderStateShard.COLOR_WRITE);
			if (shader != null) b.setShaderState(RenderStateShard.ShaderStateShard.vanilla(shader));
			VertexFormat fmt = textured ? DefaultVertexFormat.POSITION_TEX_COLOR : DefaultVertexFormat.POSITION_COLOR;
			String name = "hbm_m_immediate_" + Integer.toHexString(k.hashCode());
			return RenderStateShard.create(name, fmt, mode, 1536, false, s.blend, b.createCompositeState(false));
		});
	}

	private static RenderStateShard.TransparencyStateShard blend(int[] f) {
		return new RenderStateShard.TransparencyStateShard("immediate_blend", () -> {
			LegacyRenderSystem.enableBlend();
			LegacyRenderSystem.blendFuncSeparate(f[0], f[1], f[2], f[3]);
		}, () -> {});
	}

	private static LegacyVertexMode mode(PrimitiveTopology topology) {
		for (LegacyVertexMode m : LegacyVertexMode.values()) {
			if (m.topology() == topology) return m;
		}
		return null;
	}

	private static int tint(int argb, float[] t) {
		if (t[0] == 1f && t[1] == 1f && t[2] == 1f && t[3] == 1f) return argb;
		int a = Math.round(((argb >>> 24) & 0xFF) * t[3]), r = Math.round(((argb >>> 16) & 0xFF) * t[0]);
		int g = Math.round(((argb >>> 8) & 0xFF) * t[1]), b = Math.round((argb & 0xFF) * t[2]);
		return a << 24 | r << 16 | g << 8 | b;
	}
}
