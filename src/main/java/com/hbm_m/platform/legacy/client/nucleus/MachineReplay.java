package com.hbm_m.platform.legacy.client.nucleus;

import java.util.Arrays;

import javax.annotation.Nullable;

import com.hbm_m.platform.legacy.client.nucleus.NucleusInstancing26.Mesh;

import net.minecraft.world.level.block.state.BlockState;

import org.joml.Matrix4f;

/**
 * [26.x] Gemerkte Instanzdaten einer Maschine, Position relativ zum Block. Solange sich an der Maschine nichts ändert,
 * werden sie nur noch kopiert und um die Blockposition verschoben: keine Animatoren, keine Matrizen, kein BER-Aufruf.
 *
 * <p>Zwei Schichten: {@link #statics} (Bauteile ohne eigene Bewegung) und {@link #anims} (bewegliche Bauteile, die gerade
 * stillstehen, siehe {@code MachineSpec.animationEpoch}). Beide entstehen nebenbei beim normalen Zeichnen. Gültig ist
 * die Aufnahme nur für denselben Blockzustand, dieselben sichtbaren Bauteile und dieselbe Mesh-Generation; die
 * Änderungsmeldungen der Block-Entity ({@code RenderDirtyTracker}) prüft der Aufrufer.
 */
public final class MachineReplay {

	private static final int INTS = NucleusInstancing26.INSTANCE_INTS;

	/** Schlüssel der Aufnahme. */
	@Nullable private BlockState state;
	private long visibleMask;
	private int generation = -1;

	private int light;
	private int lightGeneration;
	private long nextLightTick;

	public final Layer statics = new Layer();
	public final Layer anims = new Layer();
	/** Animations-Epoche, zu der {@link #anims} gehört. */
	public long animEpoch;

	/** Gilt die Aufnahme noch? {@code false}: neu aufnehmen. */
	public boolean matches(BlockState current, long visible) {
		return state == current && visibleMask == visible && generation == NucleusInstancing26.generation();
	}

	public void restart(BlockState current, long visible, int packedLight) {
		state = current;
		visibleMask = visible;
		generation = NucleusInstancing26.generation();
		statics.clear();
		anims.clear();
		light = packedLight;
	}

	/** {@code false}: ein gemerktes Mesh wurde inzwischen freigegeben, neu aufnehmen. */
	public boolean usable() {
		return statics.usable() && anims.usable();
	}

	/** Muss das Licht neu gelesen werden (Lichtänderung im Umfeld, sonst alle ein bis zwei Sekunden zur Sicherheit)? */
	public boolean lightStale(int currentGeneration, long gameTick) {
		return lightGeneration != currentGeneration || gameTick >= nextLightTick || nextLightTick - gameTick > 64;
	}

	public void setLight(int packedLight, int currentGeneration, long nextTick) {
		lightGeneration = currentGeneration;
		nextLightTick = nextTick;
		setLight(packedLight);
	}

	public void setLight(int packedLight) {
		if (light == packedLight) return;
		light = packedLight;
		statics.relight(packedLight);
		anims.relight(packedLight);
	}

	/** Ein Satz gemerkter Bauteile, je Bauteil höchstens eine Instanz. */
	public static final class Layer {
		private Mesh[] meshes = new Mesh[4];
		private int[] data = new int[4 * INTS];
		private int[] parts = new int[4];
		private int count;
		/** Bauteile, die diese Schicht vollständig abdeckt (auch solche, die gerade nichts zeichnen). */
		private long covered;
		private boolean ready;

		public void clear() {
			Arrays.fill(meshes, 0, count, null);
			count = 0;
			covered = 0L;
			ready = false;
		}

		public boolean ready() {
			return ready;
		}

		public long covered() {
			return covered;
		}

		/** Aufnahme abschließen; {@code covered} = Bauteile, die ab jetzt aus der Aufnahme kommen. */
		public void finish(long coveredParts) {
			covered = coveredParts;
			ready = true;
			// Bauteile, die doch über einen Sonderweg liefen, haben hier nichts zu suchen.
			int kept = 0;
			for (int i = 0; i < count; i++) {
				if ((coveredParts >>> parts[i] & 1L) == 0L) continue;
				if (kept != i) {
					meshes[kept] = meshes[i];
					parts[kept] = parts[i];
					System.arraycopy(data, i * INTS, data, kept * INTS, INTS);
				}
				kept++;
			}
			Arrays.fill(meshes, kept, count, null);
			count = kept;
		}

		void capture(int part, Mesh mesh, int[] source, int offset, float baseX, float baseY, float baseZ) {
			if (count == meshes.length) {
				meshes = Arrays.copyOf(meshes, count * 2);
				parts = Arrays.copyOf(parts, count * 2);
				data = Arrays.copyOf(data, count * 2 * INTS);
			}
			int o = count * INTS;
			System.arraycopy(source, offset, data, o, INTS);
			data[o + 9] = Float.floatToRawIntBits(Float.intBitsToFloat(data[o + 9]) - baseX);
			data[o + 10] = Float.floatToRawIntBits(Float.intBitsToFloat(data[o + 10]) - baseY);
			data[o + 11] = Float.floatToRawIntBits(Float.intBitsToFloat(data[o + 11]) - baseZ);
			meshes[count] = mesh;
			parts[count] = part;
			count++;
		}

		/**
		 * Zeichnet alle gemerkten Bauteile an der neuen kamerarelativen Blockposition.
		 */
		public void emit(float baseX, float baseY, float baseZ, float alpha) {
			for (int i = 0; i < count; i++) {
				NucleusInstancing26.replay(meshes[i], data, i * INTS, baseX, baseY, baseZ, alpha);
			}
			com.hbm_m.client.render.BenchCounters.instancedParts += count;
		}

		private boolean usable() {
			for (int i = 0; i < count; i++) {
				if (meshes[i].closed) return false;
			}
			return true;
		}

		/** Pose eines gemerkten Bauteils relativ zum Block (für Hooks), oder {@code null}. */
		@Nullable
		public Matrix4f pose(int part, Matrix4f dest) {
			for (int i = 0; i < count; i++) {
				if (parts[i] != part) continue;
				int o = i * INTS;
				return dest.set(
						f(o), f(o + 1), f(o + 2), 0.0F,
						f(o + 3), f(o + 4), f(o + 5), 0.0F,
						f(o + 6), f(o + 7), f(o + 8), 0.0F,
						f(o + 9), f(o + 10), f(o + 11), 1.0F);
			}
			return null;
		}

		private float f(int index) {
			return Float.intBitsToFloat(data[index]);
		}

		private void relight(int packedLight) {
			for (int i = 0; i < count; i++) data[i * INTS + 12] = packedLight;
		}
	}
}
