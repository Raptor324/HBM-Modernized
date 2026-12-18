package com.hbm_m.platform.legacy.client.render;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL20;
import org.lwjgl.system.MemoryUtil;

/**
 * [26.x] Nachbau von {@code com.mojang.blaze3d.shaders.Uniform} (1.21.1) für {@link ShaderInstance}: hält den Wert im
 * Speicher und lädt ihn bei {@link #upload()} per rohem OpenGL hoch. Nur mit dem OpenGL-Backend von renderpearl.
 */
public class Uniform implements AutoCloseable {

	public static final int TYPE_INT = 0;
	public static final int TYPE_FLOAT = 4;
	public static final int TYPE_MAT2 = 8;
	public static final int TYPE_MAT3 = 9;
	public static final int TYPE_MAT4 = 10;

	private final String name;
	private final int type;
	private final int count;
	private int location = -1;
	private final FloatBuffer floats;
	private final IntBuffer ints;
	private boolean dirty = true;

	public Uniform(String name, int type, int count) {
		this.name = name;
		this.type = type;
		this.count = count;
		if (type == TYPE_INT) {
			this.ints = MemoryUtil.memAllocInt(Math.max(1, count));
			this.floats = null;
		} else {
			this.floats = MemoryUtil.memAllocFloat(Math.max(1, count));
			this.ints = null;
		}
	}

	/** Typ wie in den Shader-JSONs von 1.21.1 ({@code int}, {@code float}, {@code matrix2x2/3x3/4x4}). */
	public static int getTypeFromString(String type) {
		return switch (type) {
			case "int" -> TYPE_INT;
			case "matrix2x2" -> TYPE_MAT2;
			case "matrix3x3" -> TYPE_MAT3;
			case "matrix4x4" -> TYPE_MAT4;
			default -> TYPE_FLOAT;
		};
	}

	public String getName() {
		return name;
	}

	public int getLocation() {
		return location;
	}

	public void setLocation(int location) {
		this.location = location;
	}

	private void putFloats(float... values) {
		if (floats == null) {
			putInts(toInts(values));
			return;
		}
		floats.position(0);
		for (int i = 0; i < values.length && i < floats.capacity(); i++) {
			floats.put(i, values[i]);
		}
		dirty = true;
	}

	private void putInts(int... values) {
		if (ints == null) {
			float[] f = new float[values.length];
			for (int i = 0; i < values.length; i++) f[i] = values[i];
			putFloats(f);
			return;
		}
		for (int i = 0; i < values.length && i < ints.capacity(); i++) {
			ints.put(i, values[i]);
		}
		dirty = true;
	}

	private static int[] toInts(float[] values) {
		int[] r = new int[values.length];
		for (int i = 0; i < values.length; i++) r[i] = (int) values[i];
		return r;
	}

	public void set(float x) { putFloats(x); }
	public void set(float x, float y) { putFloats(x, y); }
	public void set(float x, float y, float z) { putFloats(x, y, z); }
	public void set(float x, float y, float z, float w) { putFloats(x, y, z, w); }
	public void setSafe(float x, float y, float z, float w) { putFloats(x, y, z, w); }
	public void set(int x) { putInts(x); }
	public void set(int x, int y) { putInts(x, y); }
	public void set(int x, int y, int z) { putInts(x, y, z); }
	public void set(int x, int y, int z, int w) { putInts(x, y, z, w); }
	public void setSafe(int x, int y, int z, int w) { putInts(x, y, z, w); }
	public void set(float[] values) { putFloats(values); }
	public void set(Vector3f v) { putFloats(v.x(), v.y(), v.z()); }
	public void set(Vector4f v) { putFloats(v.x(), v.y(), v.z(), v.w()); }

	public void set(Matrix4f m) {
		if (floats != null) {
			m.get(0, floats);
			dirty = true;
		}
	}

	public void set(Matrix3f m) {
		if (floats != null) {
			m.get(0, floats);
			dirty = true;
		}
	}

	/** Lädt den Wert hoch (Programm muss gebunden sein). */
	public void upload() {
		if (location < 0 || !dirty) {
			return;
		}
		dirty = false;
		switch (type) {
			case TYPE_INT -> {
				ints.position(0);
				switch (count) {
					case 1 -> GL20.glUniform1iv(location, ints);
					case 2 -> GL20.glUniform2iv(location, ints);
					case 3 -> GL20.glUniform3iv(location, ints);
					default -> GL20.glUniform4iv(location, ints);
				}
			}
			case TYPE_MAT2 -> {
				floats.position(0);
				GL20.glUniformMatrix2fv(location, false, floats);
			}
			case TYPE_MAT3 -> {
				floats.position(0);
				GL20.glUniformMatrix3fv(location, false, floats);
			}
			case TYPE_MAT4 -> {
				floats.position(0);
				GL20.glUniformMatrix4fv(location, false, floats);
			}
			default -> {
				floats.position(0);
				switch (count) {
					case 1 -> GL20.glUniform1fv(location, floats);
					case 2 -> GL20.glUniform2fv(location, floats);
					case 3 -> GL20.glUniform3fv(location, floats);
					default -> GL20.glUniform4fv(location, floats);
				}
			}
		}
	}

	void markDirty() {
		dirty = true;
	}

	@Override
	public void close() {
		if (floats != null) MemoryUtil.memFree(floats);
		if (ints != null) MemoryUtil.memFree(ints);
	}
}
