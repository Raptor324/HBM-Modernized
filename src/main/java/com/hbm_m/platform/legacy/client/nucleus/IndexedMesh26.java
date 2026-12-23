package com.hbm_m.platform.legacy.client.nucleus;

import java.nio.ByteBuffer;
import java.util.Arrays;

import javax.annotation.Nullable;

import org.lwjgl.system.MemoryUtil;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.IndexType;

/**
 * [26.x] Dauerhaftes GPU-Mesh aus Dreiecken mit eigener Indexliste.
 *
 * <p>Die OBJ-Modelle bestehen fast nur aus Dreiecken, die als Quad mit doppelter Ecke gebacken sind. Über die übliche
 * Quad-Indexliste ginge je Fläche ein zweites, leeres Dreieck und jede Ecke vierfach an die GPU. Hier werden gleiche
 * Ecken zusammengelegt und leere Dreiecke weggelassen; das Bild bleibt dasselbe.
 */
final class IndexedMesh26 {

	final GpuBuffer vertices;
	final GpuBuffer indices;
	final IndexType indexType;
	final int indexCount;

	private IndexedMesh26(GpuBuffer vertices, GpuBuffer indices, IndexType indexType, int indexCount) {
		this.vertices = vertices;
		this.indices = indices;
		this.indexType = indexType;
		this.indexCount = indexCount;
	}

	/**
	 * @param in      Ecken hintereinander, {@code stride} ints je Ecke, die ersten drei sind die Position
	 * @param corners Ecken je Fläche: 4 (Quad) oder 3 (Dreieck)
	 * @return {@code null}, wenn nichts Sichtbares übrig bleibt
	 */
	@Nullable
	static IndexedMesh26 upload(int[] in, int stride, int vertexCount, int corners) {
		int[] table = new int[Integer.highestOneBit(Math.max(vertexCount, 8)) * 4];
		int[] unique = new int[in.length];
		int[] remap = new int[vertexCount];
		int used = 0;
		for (int v = 0; v < vertexCount; v++) {
			int at = v * stride;
			int h = 0;
			for (int i = 0; i < stride; i++) {
				if (in[at + i] == 0x80000000) in[at + i] = 0; // -0.0
				h = h * 31 + in[at + i];
			}
			h ^= h >>> 15;
			int slot = (h * 0x9E3779B9 >>> 7) & table.length - 1;
			while (true) {
				int known = table[slot] - 1;
				if (known < 0) {
					System.arraycopy(in, at, unique, used * stride, stride);
					table[slot] = ++used;
					remap[v] = used - 1;
					break;
				}
				if (Arrays.equals(in, at, at + stride, unique, known * stride, (known + 1) * stride)) {
					remap[v] = known;
					break;
				}
				slot = slot + 1 & table.length - 1;
			}
		}
		int[] index = new int[vertexCount / corners * (corners - 2) * 3];
		int count = 0;
		for (int f = 0; f + corners <= vertexCount; f += corners) {
			for (int k = 1; k + 1 < corners; k++) {
				// Quad: (0,1,2) und (2,3,0) wie bei Vanilla
				int a = remap[k == 1 ? f : f + 2], b = remap[k == 1 ? f + 1 : f + 3], c = remap[k == 1 ? f + 2 : f];
				if (samePosition(unique, a * stride, b * stride) || samePosition(unique, b * stride, c * stride)
						|| samePosition(unique, a * stride, c * stride)) {
					continue;
				}
				index[count++] = a;
				index[count++] = b;
				index[count++] = c;
			}
		}
		if (count == 0) return null;
		IndexType type = IndexType.least(used);
		ByteBuffer vertexData = MemoryUtil.memAlloc(used * stride * 4);
		ByteBuffer indexData = MemoryUtil.memAlloc(count * type.bytes);
		try {
			vertexData.asIntBuffer().put(unique, 0, used * stride);
			if (type == IndexType.SHORT) {
				for (int i = 0; i < count; i++) indexData.putShort(i * 2, (short) index[i]);
			} else {
				indexData.asIntBuffer().put(index, 0, count);
			}
			GpuBuffer vertices = RenderSystem.getDevice().createBuffer(() -> "HBM Nucleus part mesh", GpuBuffer.USAGE_VERTEX, vertexData);
			GpuBuffer indices = RenderSystem.getDevice().createBuffer(() -> "HBM Nucleus part indices", GpuBuffer.USAGE_INDEX, indexData);
			return new IndexedMesh26(vertices, indices, type, count);
		} finally {
			MemoryUtil.memFree(vertexData);
			MemoryUtil.memFree(indexData);
		}
	}

	private static boolean samePosition(int[] v, int a, int b) {
		return v[a] == v[b] && v[a + 1] == v[b + 1] && v[a + 2] == v[b + 2];
	}

	void close() {
		vertices.close();
		indices.close();
	}
}
