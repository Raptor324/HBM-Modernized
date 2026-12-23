package com.hbm_m.platform.legacy.client.nucleus;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

import com.hbm_m.lib.RefStrings;
import com.hbm_m.main.MainRegistry;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;

import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.FeatureRenderer;
import net.minecraft.client.renderer.feature.FeatureRendererType;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.ARGB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterFeatureRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.submit.RenderPhaseKeys;

/**
 * [26.x] Nucleus-Instancing über renderpearl, für OpenGL und Vulkan gleichermassen.
 *
 * <p>Bisher lief jedes Maschinen-Bauteil auf 26.x über den Vanilla-Sofortpfad: jedes Quad wurde jedes Bild
 * auf der CPU transformiert, zwischengespeichert, in Vanilla-Puffer kopiert und neu hochgeladen. Hier liegt das
 * Mesh eines Bauteils dauerhaft auf der GPU; pro Maschine und Bild kommen nur 56 Byte Instanzdaten dazu
 * (Pose, Licht, Farbe), und jedes Bauteil wird mit einem einzigen instanzierten Draw gezeichnet.
 *
 * <p>Ablauf je Bild: {@link #enqueue} (BER-Submit) sammelt Instanzen und meldet einmal pro Collector einen
 * {@link Node} in der Solid-Phase an. {@link Renderer#prepareGroup} lädt alle Instanzen in einem Stück in den
 * Transient-Speicher, {@link Renderer#executeGroup} zeichnet in Vanillas Solid-Pass. Uniforms, Atlas und
 * Lightmap kommen aus {@code RenderTypes.cutoutMovingBlock().prepare()}, also genau wie beim alten Pfad.
 *
 * <p>Fällt etwas aus (Pipeline nicht kompiliert, kein Gerät), liefert {@link #enqueue} {@code false} und der
 * Aufrufer nimmt den bisherigen Vanilla-Pfad.
 */
@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
public final class NucleusInstancing26 {

	/** Pose-Spalten 4 x vec3, Licht (2 x short), Farbe (RGBA8). */
	static final int INSTANCE_BYTES = 4 * 12 + 4 + 4;
	static final int INSTANCE_INTS = INSTANCE_BYTES / 4;

	static final VertexFormat INSTANCE_FORMAT = VertexFormat.builder(1)
			.addAttribute("IModel0", GpuFormat.RGB32_FLOAT)
			.addAttribute("IModel1", GpuFormat.RGB32_FLOAT)
			.addAttribute("IModel2", GpuFormat.RGB32_FLOAT)
			.addAttribute("IModel3", GpuFormat.RGB32_FLOAT)
			.addAttribute("ILight", GpuFormat.RG16_SINT)
			.addAttribute("ITint", GpuFormat.RGBA8_UNORM)
			.build();

	/** Wie {@code RenderPipelines.CUTOUT_BLOCK} (Block-Snippet), plus Instanz-Bindung 1 und eigener Shader. */
	public static final RenderPipeline PIPELINE = pipeline("pipeline/nucleus_instanced", ColorTargetState.DEFAULT);
	/**
	 * Für Bauteile in der Entfernungsblende: gleiche Meshes und Instanzen, aber mit Alpha-Überblendung. Tiefe wird
	 * geschrieben, dadurch braucht es keine Sortierung (Vanilla sortiert hier jedes Quad einzeln auf der CPU) und man
	 * sieht nicht durch das Gehäuse in die Maschine hinein.
	 */
	public static final RenderPipeline FADE_PIPELINE = pipeline("pipeline/nucleus_instanced_fade",
			new ColorTargetState(BlendFunction.TRANSLUCENT));

	private static RenderPipeline pipeline(String location, ColorTargetState color) {
		return RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
				.withBindGroupLayout(BindGroupLayouts.FOG)
				.withBindGroupLayout(BindGroupLayouts.SAMPLER0)
				.withVertexBinding(0, DefaultVertexFormat.BLOCK)
				.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
				.withDepthStencilState(DepthStencilState.DEFAULT)
				.withBindGroupLayout(BindGroupLayouts.SAMPLER2)
				.withBindGroupLayout(BindGroupLayouts.PROJECTION)
				.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
				.withVertexBinding(1, INSTANCE_FORMAT)
				.withLocation(Identifier.fromNamespaceAndPath(RefStrings.MODID, location))
				.withVertexShader(Identifier.fromNamespaceAndPath(RefStrings.MODID, "core/nucleus_instanced"))
				.withFragmentShader(Identifier.fromNamespaceAndPath(RefStrings.MODID, "core/nucleus_instanced"))
				.withShaderDefine("ALPHA_CUTOUT", 0.5F)
				.withColorTargetState(color)
				.build();
	}

	public static final FeatureRendererType<Node> TYPE = FeatureRendererType.create("hbm_m_nucleus_instanced");

	/** Ein Knoten pro Bild und Collector; die Instanzdaten liegen hier in der Klasse, nicht im Knoten. */
	public enum Node implements SubmitNode {
		INSTANCE;

		@Override
		public FeatureRendererType<Node> featureType() {
			return TYPE;
		}
	}

	private static final Renderer RENDERER = new Renderer();
	private static final List<Mesh> ACTIVE = new ArrayList<>();
	private static final List<Mesh> ALL = new ArrayList<>();
	private static final Matrix4f TMP = new Matrix4f();

	/** Bumped bei jedem Ressourcen-Reload: Meshes älterer Generation werden neu gebaut. */
	private static int generation;
	/** {@code HBM_NUCLEUS_INSTANCING=0} schaltet den Pfad ab (Vorher-Messung, Fehlersuche). */
	private static boolean disabled = "0".equals(System.getenv("HBM_NUCLEUS_INSTANCING"));
	private static boolean registered;
	@Nullable private static SubmitNodeCollector submittedTo;
	/** Collector des laufenden Level-BER-Submits; nur dort wird instanziert (nicht GUI/Item/Entity). */
	@Nullable private static SubmitNodeCollector berCollector;
	/** -1 unbekannt, 0 nein, 1 ja; einmal pro Bild ermittelt. */
	private static int frameAvailable = -1;

	// Pro Bild: vorbereitete Daten für executeGroup.
	@Nullable private static GpuBufferSlice frameInstances;
	@Nullable private static PreparedRenderType frameState;
	private static long frameIndex;

	// Laufende Aufnahme (MachineBer.renderAll), sonst null.
	@Nullable private static MachineReplay.Layer recordLayer;
	private static int recordPart = -1;
	private static float recordX, recordY, recordZ;
	private static long recordFallbacks;

	private static ByteBuffer upload = MemoryUtil.memAlloc(INSTANCE_BYTES * 1024);

	// Statistik für /nucleus und den Bench-Bericht.
	private static int statInstances;
	private static int statDraws;
	private static long statTriangles;

	private NucleusInstancing26() {}

	@SubscribeEvent
	public static void registerPipelines(RegisterRenderPipelinesEvent event) {
		event.registerOptionalPipeline(PIPELINE);
		event.registerOptionalPipeline(FADE_PIPELINE);
	}

	@SubscribeEvent
	public static void registerFeatures(RegisterFeatureRenderersEvent event) {
		event.register(TYPE, RENDERER);
		registered = true;
	}

	@SubscribeEvent
	public static void addReloadListener(AddClientReloadListenersEvent event) {
		event.addListener(Identifier.fromNamespaceAndPath(RefStrings.MODID, "nucleus_instancing"),
				(ResourceManagerReloadListener) NucleusInstancing26::onReload);
	}

	private static void onReload(ResourceManager resources) {
		generation++;
		for (Mesh mesh : ALL) mesh.close();
		ALL.clear();
		ACTIVE.clear();
	}

	/**
	 * Aufräumen am Bildende, nicht am Anfang: 26.3 extrahiert die Welt (und damit {@link MachineReplay}) schon vor
	 * {@code RenderFrameEvent.Pre}. Instanzen, die kein Pass abgeholt hat, sollen nicht ins nächste Bild rutschen.
	 */
	@SubscribeEvent
	public static void onFramePost(RenderFrameEvent.Post event) {
		drain();
		frameAvailable = -1;
		frameIndex++;
	}

	private static void drain() {
		for (int i = 0; i < ACTIVE.size(); i++) ACTIVE.get(i).resetFrame();
		ACTIVE.clear();
		submittedTo = null;
		frameInstances = null;
		frameState = null;
	}

	/** Meldet Instanzen an, die schon bei der Extraktion entstanden sind (ohne BER-Submit gibt es keinen Collector). */
	@SubscribeEvent
	public static void onSubmitGeometry(SubmitCustomGeometryEvent event) {
		if (!ACTIVE.isEmpty()) submitTo(event.getSubmitNodeCollector());
	}

	private static void submitTo(SubmitNodeCollector collector) {
		if (submittedTo == collector) return;
		collector.submitSpecial(RenderPhaseKeys.SOLID, Node.INSTANCE);
		submittedTo = collector;
	}

	/** Von {@code LegacyBer#submit}: ab hier laufen Level-Block-Entities in {@code collector}. */
	public static void beginBer(SubmitNodeCollector collector) {
		berCollector = collector;
	}

	public static void endBer() {
		berCollector = null;
	}

	/** Gibt das GPU-Mesh eines verworfenen Bauteil-Renderers frei. */
	public static void release(@Nullable Object slot) {
		if (slot instanceof Mesh mesh) {
			ALL.remove(mesh);
			ACTIVE.remove(mesh);
			mesh.close();
		}
	}

	/** Instancing an? Gerät da, Feature-Renderer registriert, Pipeline kompiliert. */
	public static boolean available() {
		if (disabled || !registered) return false;
		int state = frameAvailable;
		if (state < 0) {
			boolean ok;
			try {
				ok = RenderSystem.tryGetDevice() != null && RenderSystem.getCompiledPipelineNullable(PIPELINE) != null
						&& RenderSystem.getCompiledPipelineNullable(FADE_PIPELINE) != null;
			} catch (RuntimeException e) {
				ok = false;
			}
			frameAvailable = state = ok ? 1 : 0;
		}
		return state == 1;
	}

	/**
	 * Merkt ein Bauteil für den instanzierten Draw vor.
	 *
	 * @param slot   vom Aufrufer gehaltenes Mesh-Handle (anfangs {@code null}); bei Erfolg zurückgeben lassen
	 * @param quads  Geometrie des Bauteils im Modellraum (Block-Atlas-UVs)
	 * @param pose   aktuelle Pose (kamerarelativ, wie beim Vanilla-Sofortpfad)
	 * @param tint   r/g/b-Faktor oder {@code null}; Werte bis 2.0
	 * @param alpha  Entfernungsblende 0..1; unter 1 läuft das Bauteil über {@link #FADE_PIPELINE}
	 * @return das Mesh-Handle, oder {@code null}, wenn der Aufrufer den Vanilla-Pfad nehmen soll
	 */
	@Nullable
	public static Object enqueue(@Nullable Object slot, List<BakedQuad> quads, Matrix4f pose, int packedLight,
			@Nullable float[] tint, float alpha) {
		SubmitNodeCollector collector = berCollector;
		if (collector == null || quads == null || quads.isEmpty() || !available()) return null;
		Mesh mesh = slot instanceof Mesh m && m.generation == generation && m.source == quads ? m : null;
		if (mesh == null) {
			if (slot instanceof Mesh old && old.generation == generation) release(old); // Geometrie geändert
			mesh = new Mesh(quads, generation);
			ALL.add(mesh);
		}
		submitTo(collector);
		if (mesh.idle()) ACTIVE.add(mesh);
		Batch batch = alpha < 0.99F ? mesh.fading : mesh.solid;
		batch.add(pose, packedLight, tint, alpha);
		if (recordLayer != null) {
			recordLayer.capture(recordPart, mesh, batch.data, (batch.count - 1) * INSTANCE_INTS, recordX, recordY, recordZ);
		}
		return mesh;
	}

	/** Läuft gerade ein BER-Submit der Welt, für den instanziert werden darf? */
	public static boolean inLevelSubmit() {
		return berCollector != null && available();
	}

	public static int generation() {
		return generation;
	}

	/** Zählt mit jedem Bild hoch (Bildende); Schlüssel für Werte, die einmal pro Bild berechnet werden. */
	public static long frameIndex() {
		return frameIndex;
	}

	/** Beginn einer Aufnahme; die Basis ist die kamerarelative Blockposition, die beim Merken abgezogen wird. */
	public static void beginRecording(float baseX, float baseY, float baseZ) {
		recordLayer = null;
		recordPart = -1;
		recordFallbacks = 0L;
		recordX = baseX;
		recordY = baseY;
		recordZ = baseZ;
	}

	/** Ab jetzt gezeichnete Instanzen gehören zu Bauteil {@code part} in {@code layer} ({@code null}: nicht merken). */
	public static void recordInto(@Nullable MachineReplay.Layer layer, int part) {
		recordLayer = layer;
		recordPart = part;
	}

	/** Das aktuelle Bauteil lief nicht über das Instancing und darf nicht als gemerkt gelten. */
	public static void noteFallback() {
		if (recordPart >= 0) recordFallbacks |= 1L << recordPart;
	}

	/** @return Bauteile (Bitmaske), die während der Aufnahme einen anderen Weg genommen haben */
	public static long endRecording() {
		recordLayer = null;
		recordPart = -1;
		return recordFallbacks;
	}

	static void replay(Mesh mesh, int[] data, int offset, float baseX, float baseY, float baseZ, float alpha) {
		if (mesh.idle()) ACTIVE.add(mesh);
		(alpha < 0.99F ? mesh.fading : mesh.solid).copy(data, offset, baseX, baseY, baseZ, alpha);
	}

	/** Laufzeit-Schalter (Mess-Hook: vorher/nachher in derselben Szene). */
	public static void setEnabled(boolean enabled) {
		disabled = !enabled;
	}

	public static int lastInstances() {
		return statInstances;
	}

	public static int lastDraws() {
		return statDraws;
	}

	private static void prepareFrame() {
		if (frameInstances != null || ACTIVE.isEmpty()) return;
		int total = 0;
		for (int i = 0; i < ACTIVE.size(); i++) total += ACTIVE.get(i).solid.count + ACTIVE.get(i).fading.count;
		if (total == 0) return;
		int bytes = total * INSTANCE_BYTES;
		if (upload.capacity() < bytes) {
			MemoryUtil.memFree(upload);
			upload = MemoryUtil.memAlloc(Math.max(bytes, upload.capacity() * 2));
		}
		upload.clear();
		for (int i = 0; i < ACTIVE.size(); i++) {
			Mesh mesh = ACTIVE.get(i);
			mesh.ensureUploaded();
			mesh.solid.writeTo(upload);
			mesh.fading.writeTo(upload);
		}
		upload.flip();
		try {
			frameInstances = RenderSystem.getDevice().createCommandEncoder().transientMemory()
					.uploadGpu(upload, 4L, GpuBuffer.USAGE_VERTEX);
			frameState = RenderTypes.cutoutMovingBlock().prepare();
		} catch (RuntimeException e) {
			disable("Vorbereitung", e);
			frameInstances = null;
		}
	}

	private static void draw(RenderPass pass) {
		if (frameInstances == null || frameState == null) return;
		statInstances = 0;
		statDraws = 0;
		statTriangles = 0L;
		try {
			if (GPU_TIMING) timeStart(pass);
			// Erst alles Deckende, dann die Blende: sie mischt sich über das bereits Gezeichnete.
			drawBatches(pass, PIPELINE, false);
			drawBatches(pass, FADE_PIPELINE, true);
			if (GPU_TIMING) timeEnd(pass);
		} catch (RuntimeException e) {
			disable("Draw", e);
		}
		drain();
	}

	private static void drawBatches(RenderPass pass, RenderPipeline pipeline, boolean fading) {
		boolean bound = false;
		for (int i = 0; i < ACTIVE.size(); i++) {
			Mesh mesh = ACTIVE.get(i);
			Batch batch = fading ? mesh.fading : mesh.solid;
			if (batch.count == 0 || mesh.gpu == null) continue;
			if (!bound) {
				if (!bind(pass, pipeline)) return;
				bound = true;
			}
			pass.setVertexBuffer(0, mesh.gpu.vertices.slice());
			pass.setVertexBuffer(1, frameInstances.slice(batch.firstByte, (long) batch.count * INSTANCE_BYTES));
			pass.setIndexBuffer(mesh.gpu.indices, mesh.gpu.indexType);
			pass.drawIndexed(mesh.gpu.indexCount, batch.count, 0, 0, 0);
			statInstances += batch.count;
			statTriangles += (long) batch.count * mesh.gpu.indexCount / 3L;
			statDraws++;
		}
	}

	private static boolean bind(RenderPass pass, RenderPipeline pipeline) {
		CompiledRenderPipeline compiled = RenderSystem.getCompiledPipelineNullable(pipeline);
		if (compiled == null) return false;
		pass.setPipeline(compiled);
		RenderSystem.bindDefaultUniforms(pass);
		pass.setUniform("DynamicTransforms", frameState.dynamicTransforms());
		for (PreparedRenderType.Texture texture : frameState.textures()) {
			pass.setUniform(texture.name(), texture.textureView(), texture.sampler());
		}
		return true;
	}

	// Grafikkarten-Zeit der Maschinen, nur für den Mess-Hook (HBM_NUCLEUS_BENCH).
	private static final boolean GPU_TIMING = System.getenv("HBM_NUCLEUS_BENCH") != null;
	private static final int GPU_TIMING_FRAMES = 8;
	@Nullable private static com.mojang.renderpearl.api.commands.GpuQueryPool timer;
	private static int timerSlot;
	private static int timerWritten;
	private static long gpuNanosSum;
	private static int gpuNanosFrames;

	private static void timeStart(RenderPass pass) {
		if (timer == null) timer = RenderSystem.getDevice().createTimestampQueryPool(GPU_TIMING_FRAMES * 2);
		timerSlot = (timerSlot + 1) % GPU_TIMING_FRAMES;
		if (timerWritten >= GPU_TIMING_FRAMES) {
			java.util.OptionalLong[] t = timer.getValues(timerSlot * 2, 2);
			if (t[0].isPresent() && t[1].isPresent()) {
				gpuNanosSum += (long) ((t[1].getAsLong() - t[0].getAsLong())
						* (double) RenderSystem.getDevice().getDeviceInfo().timestampPeriod());
				gpuNanosFrames++;
			}
		}
		pass.writeTimestamp(timer, timerSlot * 2);
	}

	private static void timeEnd(RenderPass pass) {
		pass.writeTimestamp(timer, timerSlot * 2 + 1);
		timerWritten++;
	}

	/** Mittlere Grafikkarten-Zeit des Maschinen-Draws in ms seit dem letzten Aufruf (nur mit dem Mess-Hook). */
	public static double takeGpuMillis() {
		double ms = gpuNanosFrames == 0 ? 0.0 : gpuNanosSum / 1.0E6 / gpuNanosFrames;
		gpuNanosSum = 0L;
		gpuNanosFrames = 0;
		return ms;
	}

	public static long lastTriangles() {
		return statTriangles;
	}

	private static void disable(String where, RuntimeException e) {
		if (!disabled) {
			disabled = true;
			MainRegistry.LOGGER.error("[HBM-M] Nucleus-Instancing ({}) fehlgeschlagen, zurück auf den Vanilla-Pfad", where, e);
		}
	}

	/** Gleiche Schattierung wie {@code RenderHooks.quadShade} (terrain-Typen schattieren nicht selbst). */
	private static float shade(Direction direction) {
		if (direction == null) return 1.0F;
		return switch (direction) {
			case DOWN -> 0.5F;
			case UP -> 1.0F;
			case NORTH, SOUTH -> 0.8F;
			case WEST, EAST -> 0.6F;
		};
	}

	/** Instanzen eines Meshes in diesem Bild, dicht gepackt (Aufbau: {@link #INSTANCE_FORMAT}). */
	static final class Batch {
		int[] data = new int[INSTANCE_INTS * 8];
		int count;
		int firstByte;

		void writeTo(ByteBuffer target) {
			firstByte = target.position();
			if (count == 0) return;
			target.asIntBuffer().put(data, 0, count * INSTANCE_INTS);
			target.position(firstByte + count * INSTANCE_BYTES);
		}

		void add(Matrix4f pose, int light, @Nullable float[] tint, float alpha) {
			int need = (count + 1) * INSTANCE_INTS;
			if (data.length < need) data = java.util.Arrays.copyOf(data, Math.max(need, data.length * 2));
			int o = count * INSTANCE_INTS;
			int[] d = data;
			d[o] = Float.floatToRawIntBits(pose.m00());
			d[o + 1] = Float.floatToRawIntBits(pose.m01());
			d[o + 2] = Float.floatToRawIntBits(pose.m02());
			d[o + 3] = Float.floatToRawIntBits(pose.m10());
			d[o + 4] = Float.floatToRawIntBits(pose.m11());
			d[o + 5] = Float.floatToRawIntBits(pose.m12());
			d[o + 6] = Float.floatToRawIntBits(pose.m20());
			d[o + 7] = Float.floatToRawIntBits(pose.m21());
			d[o + 8] = Float.floatToRawIntBits(pose.m22());
			d[o + 9] = Float.floatToRawIntBits(pose.m30());
			d[o + 10] = Float.floatToRawIntBits(pose.m31());
			d[o + 11] = Float.floatToRawIntBits(pose.m32());
			// Licht: Block in den unteren 16 Bit, Himmel in den oberen; als RG16_SINT little-endian = (u, v).
			d[o + 12] = light;
			float r = 1.0F, g = 1.0F, b = 1.0F;
			if (tint != null && tint.length >= 3) {
				r = tint[0];
				g = tint[1];
				b = tint[2];
			}
			// RGBA8 little-endian: R im niedrigsten Byte. Halbiert, der Shader verdoppelt (Überhelligkeit bis 2.0).
			d[o + 13] = half(r) | half(g) << 8 | half(b) << 16 | alphaByte(alpha) << 24;
			count++;
		}

		/** Fertige Instanz übernehmen und nur Position und Blende neu setzen. */
		void copy(int[] source, int offset, float baseX, float baseY, float baseZ, float alpha) {
			int o = count * INSTANCE_INTS;
			if (data.length < o + INSTANCE_INTS) data = java.util.Arrays.copyOf(data, data.length * 2);
			int[] d = data;
			System.arraycopy(source, offset, d, o, INSTANCE_INTS);
			d[o + 9] = Float.floatToRawIntBits(Float.intBitsToFloat(d[o + 9]) + baseX);
			d[o + 10] = Float.floatToRawIntBits(Float.intBitsToFloat(d[o + 10]) + baseY);
			d[o + 11] = Float.floatToRawIntBits(Float.intBitsToFloat(d[o + 11]) + baseZ);
			d[o + 13] = d[o + 13] & 0x00FFFFFF | alphaByte(alpha) << 24;
			count++;
		}

		private static int alphaByte(float a) {
			int i = Math.round(a * 255.0F);
			return i < 0 ? 0 : Math.min(i, 255);
		}

		private static int half(float v) {
			int i = Math.round(v * 127.5F);
			return i < 0 ? 0 : Math.min(i, 255);
		}
	}

	static final class Mesh {
		final List<BakedQuad> source;
		final int generation;
		@Nullable IndexedMesh26 gpu;
		private boolean uploaded;
		/** Freigegeben: gemerkte Aufnahmen, die dieses Mesh noch kennen, sind ungültig. */
		boolean closed;
		final Batch solid = new Batch();
		final Batch fading = new Batch();

		Mesh(List<BakedQuad> source, int generation) {
			this.source = source;
			this.generation = generation;
		}

		boolean idle() {
			return solid.count == 0 && fading.count == 0;
		}

		void resetFrame() {
			solid.count = 0;
			fading.count = 0;
		}

		void ensureUploaded() {
			if (uploaded) return;
			uploaded = true;
			int vertices = source.size() * 4;
			try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(vertices * DefaultVertexFormat.BLOCK.getVertexSize())) {
				BufferBuilder builder = new BufferBuilder(bytes, PrimitiveTopology.QUADS, DefaultVertexFormat.BLOCK);
				for (BakedQuad quad : source) {
					// Immer nach Flächenrichtung, auch bei shade=false: so machen es die VBO-Wege und der Sofortpfad.
					int grey = Math.round(shade(quad.direction()) * 255.0F);
					int color = 0xFF000000 | grey << 16 | grey << 8 | grey;
					int emission = quad.materialInfo().lightEmission();
					int lm = emission << 4;
					for (int v = 0; v < 4; v++) {
						org.joml.Vector3fc p = quad.position(v);
						long uv = quad.packedUV(v);
						builder.addVertex(p.x(), p.y(), p.z())
								.setColor(ARGB.multiply(color, quad.bakedColors().color(v))) // Materialfarbe (Kd)
								.setUv(UVPair.unpackU(uv), UVPair.unpackV(uv))
								.setUv2(lm, lm);
					}
				}
				try (MeshData data = builder.buildOrThrow()) {
					int stride = DefaultVertexFormat.BLOCK.getVertexSize() / 4;
					int[] corners = new int[vertices * stride];
					data.vertexBuffer().duplicate().order(java.nio.ByteOrder.nativeOrder()).asIntBuffer().get(corners);
					gpu = IndexedMesh26.upload(corners, stride, vertices, 4);
				}
			}
		}

		void close() {
			closed = true;
			if (gpu != null) {
				gpu.close();
				gpu = null;
			}
			resetFrame();
		}
	}

	static final class Renderer implements FeatureRenderer<Node> {
		@Override
		public void prepareGroup(FeatureFrameContext context, List<Node> submits, boolean strictlyOrdered) {
			prepareFrame();
		}

		@Override
		public void executeGroup(FeatureFrameContext context, @Nullable OitStage stage, RenderPass renderPass,
				int groupIndex, List<Node> submits, boolean strictlyOrdered) {
			// Nur der normale (nicht-OIT) Solid-Pass; Bauteile sind cutout.
			if (stage == null) draw(renderPass);
		}
	}
}
