package com.hbm_m.platform.legacy.client.render;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.vertex.VertexFormatElement;

/**
 * [26.x] Die alten {@code VertexFormatElement.Type}/{@code Usage} (1.21.1). In 26.x besteht ein Vertex-Attribut nur
 * noch aus Name, Offset und {@link GpuFormat}; Nucleus baut seine Instancing-Formate aber aus Typ + Anzahl.
 * Diese Klasse übersetzt in beide Richtungen. Regel {@code mc26_immediate}.
 */
public final class LegacyVertexElements {

	private LegacyVertexElements() {}

	public enum Type {
		FLOAT(4, 0x1406), UBYTE(1, 0x1401), BYTE(1, 0x1400), USHORT(2, 0x1403), SHORT(2, 0x1402), UINT(4, 0x1405),
		INT(4, 0x1404);

		private final int size;
		private final int glType;

		Type(int size, int glType) {
			this.size = size;
			this.glType = glType;
		}

		public int size() {
			return size;
		}

		public int glType() {
			return glType;
		}
	}

	public enum Usage {
		POSITION, NORMAL, COLOR, UV, GENERIC
	}

	/** Typ + Komponentenzahl → {@link GpuFormat} (Ganzzahlen als UINT/SINT, Bytes normalisiert wie früher). */
	public static GpuFormat gpuFormat(Type type, int count) {
		String prefix = switch (count) {
			case 1 -> "R";
			case 2 -> "RG";
			case 3 -> "RGB";
			default -> "RGBA";
		};
		String suffix = switch (type) {
			case FLOAT -> "32_FLOAT";
			case UINT -> "32_UINT";
			case INT -> "32_SINT";
			case USHORT -> "16_UNORM";
			case SHORT -> "16_SNORM";
			case UBYTE -> "8_UNORM";
			case BYTE -> "8_SNORM";
		};
		return GpuFormat.valueOf(prefix + suffix);
	}

	public static VertexFormatElement create(int index, Type type, Usage usage, int count) {
		return new VertexFormatElement(usage.name().toLowerCase(java.util.Locale.ROOT) + index, 0, gpuFormat(type, count));
	}

	public static int glType(VertexFormatElement element) {
		return switch (element.format().componentType()) {
			case FLOAT_32 -> 0x1406;
			case FLOAT_16 -> 0x140B;
			case UINT_32 -> 0x1405;
			case SINT_32 -> 0x1404;
			case UNORM_16, UINT_16 -> 0x1403;
			case SNORM_16, SINT_16 -> 0x1402;
			case SNORM_8, SINT_8 -> 0x1400;
			default -> 0x1401;
		};
	}

	public static int count(VertexFormatElement element) {
		return element.format().componentCount();
	}

	public static int byteSize(VertexFormatElement element) {
		return element.format().blockSize();
	}

	/** Grobe Rückübersetzung über den Attributnamen (Vanilla-Semantiknamen wie {@code Position}, {@code Normal}). */
	public static Usage usage(VertexFormatElement element) {
		String n = element.name().toLowerCase(java.util.Locale.ROOT);
		if (n.startsWith("position")) return Usage.POSITION;
		if (n.startsWith("normal")) return Usage.NORMAL;
		if (n.startsWith("color")) return Usage.COLOR;
		if (n.startsWith("uv")) return Usage.UV;
		return Usage.GENERIC;
	}

	public static int index(VertexFormatElement element) {
		return 0;
	}

	/** Offset des gleichnamigen Attributs in {@code format}, sonst -1. */
	public static int offset(com.mojang.renderpearl.api.vertex.VertexFormat format, VertexFormatElement element) {
		VertexFormatElement inFormat = format.getElement(element.name());
		return inFormat != null ? inFormat.offset() : -1;
	}
}
