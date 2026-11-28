package com.hbm_m.platform.legacy.client.model;

import org.joml.Vector3fc;

import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.client.model.quad.BakedColors;
import net.neoforged.neoforge.client.model.quad.BakedNormals;

/**
 * [26.x] Getter von {@code BakedQuad} aus 1.21.1. In 26.x ist {@code BakedQuad} ein Record mit Positionen, gepackten UVs
 * und {@code MaterialInfo}. Per Interface-Injection ({@code aw/26.3.interfaces.json}) sieht der Compiler diese Methoden
 * auf {@code BakedQuad}; zur Laufzeit hängt sie {@code BakedQuadLegacyHooksMixin} an.
 *
 * <p>{@link #getVertices()} liefert das alte Format (8 Ints pro Vertex: x, y, z, Farbe ABGR, u, v, Licht, Normale),
 * passend zu {@link LegacyQuads#of}, damit CPU-Quad-Code (Zuschneiden, Umfärben) unverändert weiterläuft.
 */
public interface LegacyBakedQuadHooks {

	private BakedQuad hbm_m$self() {
		return (BakedQuad) (Object) this;
	}

	default Direction getDirection() {
		return hbm_m$self().direction();
	}

	default TextureAtlasSprite getSprite() {
		return hbm_m$self().materialInfo().sprite();
	}

	default int getTintIndex() {
		return hbm_m$self().materialInfo().tintIndex();
	}

	default boolean isTinted() {
		return hbm_m$self().materialInfo().isTinted();
	}

	default boolean isShade() {
		return hbm_m$self().materialInfo().shadeDirectionOverride() == null;
	}

	default int getLightEmission() {
		return hbm_m$self().materialInfo().lightEmission();
	}

	default boolean hasAmbientOcclusion() {
		return hbm_m$self().materialInfo().ambientOcclusion();
	}

	default int[] getVertices() {
		BakedQuad quad = hbm_m$self();
		BakedColors colors = quad.bakedColors();
		BakedNormals normals = quad.bakedNormals();
		Direction direction = quad.direction();
		int faceNormal = BakedNormals.pack(direction.getStepX(), direction.getStepY(), direction.getStepZ());
		int[] data = new int[4 * LegacyQuads.STRIDE];
		for (int v = 0; v < 4; v++) {
			int o = v * LegacyQuads.STRIDE;
			Vector3fc p = quad.position(v);
			long uv = quad.packedUV(v);
			int argb = colors == null ? 0xFFFFFFFF : colors.color(v);
			int normal = normals == null || normals == BakedNormals.UNSPECIFIED ? faceNormal : normals.normal(v);
			data[o] = Float.floatToRawIntBits(p.x());
			data[o + 1] = Float.floatToRawIntBits(p.y());
			data[o + 2] = Float.floatToRawIntBits(p.z());
			data[o + 3] = argbToAbgr(argb);
			data[o + 4] = Float.floatToRawIntBits(UVPair.unpackU(uv));
			data[o + 5] = Float.floatToRawIntBits(UVPair.unpackV(uv));
			data[o + 6] = 0;
			data[o + 7] = normal;
		}
		return data;
	}

	private static int argbToAbgr(int argb) {
		int a = (argb >>> 24) & 0xFF;
		int r = (argb >>> 16) & 0xFF;
		int g = (argb >>> 8) & 0xFF;
		int b = argb & 0xFF;
		return (a << 24) | (b << 16) | (g << 8) | r;
	}
}
