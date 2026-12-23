package com.hbm_m.platform.legacy.client.nucleus;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

import com.hbm_m.client.render.SimpleObjModel;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.platform.legacy.client.RecordingBufferSource;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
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

import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.FeatureRenderer;
import net.minecraft.client.renderer.feature.FeatureRendererType;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterFeatureRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.submit.RenderPhaseKeys;

/**
 * [26.x] Instancing für {@link SimpleObjModel}: Mobs, Raketen, Fahrzeuge und alles andere, was seine OBJ-Bauteile im
 * alten Stil Ecke für Ecke über einen {@link VertexConsumer} ausgibt. Das Bauteil liegt einmal auf der GPU, je
 * gezeichnetem Teil kommen 60 Byte dazu. Aussehen wie {@code core/entity} (Richtungslicht, Overlay, Lightmap, Nebel).
 *
 * <p>Gezeichnet wird in der Solid-Phase der Welt. Alles andere (GUI, Hand, Items, durchscheinende Teile, eigene
 * RenderTypes) lehnt {@link #draw} ab, dann schreibt der Aufrufer wie bisher die einzelnen Ecken.
 */
@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
public final class ObjInstancing26 {

	private static final VertexFormat MESH_FORMAT = VertexFormat.builder(0)
			.addAttribute("Position", GpuFormat.RGB32_FLOAT)
			.addAttribute("UV0", GpuFormat.RG32_FLOAT)
			.addAttribute("Normal", GpuFormat.RGBA8_SNORM)
			.build();
	private static final int MESH_INTS = 6;

	private static final VertexFormat INSTANCE_FORMAT = VertexFormat.builder(1)
			.addAttribute("IModel0", GpuFormat.RGB32_FLOAT)
			.addAttribute("IModel1", GpuFormat.RGB32_FLOAT)
			.addAttribute("IModel2", GpuFormat.RGB32_FLOAT)
			.addAttribute("IModel3", GpuFormat.RGB32_FLOAT)
			.addAttribute("ILight", GpuFormat.RG16_SINT)
			.addAttribute("IOverlay", GpuFormat.RG16_SINT)
			.addAttribute("IColor", GpuFormat.RGBA8_UNORM)
			.build();
	private static final int INSTANCE_INTS = 15;
	private static final int INSTANCE_BYTES = INSTANCE_INTS * 4;

	private static final RenderPipeline SOLID = pipeline("solid", true, false, ColorTargetState.DEFAULT);
	private static final RenderPipeline CUTOUT_CULL = pipeline("cutout_cull", true, true, ColorTargetState.DEFAULT);
	private static final RenderPipeline CUTOUT = pipeline("cutout", false, true, ColorTargetState.DEFAULT);
	/** Durchscheinende Schicht auf einem schon deckend gezeichneten Modell, siehe {@link #beginCoating}. */
	private static final RenderPipeline COATING = pipeline("coating", false, true, new ColorTargetState(BlendFunction.TRANSLUCENT));

	private static RenderPipeline pipeline(String name, boolean cull, boolean cutout, ColorTargetState color) {
		RenderPipeline.Builder builder = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
				.withBindGroupLayout(BindGroupLayouts.PROJECTION)
				.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
				.withBindGroupLayout(BindGroupLayouts.FOG)
				.withBindGroupLayout(BindGroupLayouts.LIGHTING)
				.withBindGroupLayout(BindGroupLayouts.SAMPLER0)
				.withBindGroupLayout(BindGroupLayouts.SAMPLER1)
				.withBindGroupLayout(BindGroupLayouts.SAMPLER2)
				.withVertexBinding(0, MESH_FORMAT)
				.withVertexBinding(1, INSTANCE_FORMAT)
				.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
				.withDepthStencilState(DepthStencilState.DEFAULT)
				.withCull(cull)
				.withLocation(Identifier.fromNamespaceAndPath(RefStrings.MODID, "pipeline/nucleus_obj_" + name))
				.withVertexShader(Identifier.fromNamespaceAndPath(RefStrings.MODID, "core/nucleus_obj"))
				.withFragmentShader(Identifier.fromNamespaceAndPath(RefStrings.MODID, "core/nucleus_obj"))
				.withColorTargetState(color);
		if (cutout) builder = builder.withShaderDefine("ALPHA_CUTOUT", 0.1F);
		if (!cull) builder = builder.withShaderDefine("PER_FACE_LIGHTING");
		return builder.build();
	}

	private static final FeatureRendererType<Node> TYPE = FeatureRendererType.create("hbm_m_nucleus_obj");

	private enum Node implements SubmitNode {
		INSTANCE;

		@Override
		public FeatureRendererType<Node> featureType() {
			return TYPE;
		}
	}

	private static final Map<RenderType, Group> GROUPS = new IdentityHashMap<>();
	private static final List<Group> ACTIVE = new ArrayList<>();
	private static int meshCount;

	/** Sammler der Weltdarstellung. GUI-Vorschauen (Inventar, Bücher) laufen über dieselben Renderer, aber andere Sammler. */
	@Nullable private static SubmitNodeCollector levelCollector;
	private static boolean submitted;
	private static boolean registered;
	private static boolean failed;
	private static boolean coating;
	/** -1 unbekannt, 0 nein, 1 ja; einmal pro Bild ermittelt. */
	private static int frameAvailable = -1;
	@Nullable private static GpuBufferSlice frameInstances;
	private static ByteBuffer upload = MemoryUtil.memAlloc(INSTANCE_BYTES * 256);
	private static int statInstances;

	private ObjInstancing26() {}

	@SubscribeEvent
	public static void registerPipelines(RegisterRenderPipelinesEvent event) {
		event.registerOptionalPipeline(SOLID);
		event.registerOptionalPipeline(CUTOUT_CULL);
		event.registerOptionalPipeline(CUTOUT);
		event.registerOptionalPipeline(COATING);
	}

	@SubscribeEvent
	public static void registerFeatures(RegisterFeatureRenderersEvent event) {
		event.register(TYPE, new Renderer());
		registered = true;
	}

	@SubscribeEvent
	public static void onSubmitGeometry(SubmitCustomGeometryEvent event) {
		levelCollector = event.getSubmitNodeCollector();
	}

	@SubscribeEvent
	public static void onFramePost(RenderFrameEvent.Post event) {
		drain();
		frameAvailable = -1;
	}

	private static void drain() {
		for (int i = 0; i < ACTIVE.size(); i++) ACTIVE.get(i).resetFrame();
		ACTIVE.clear();
		submitted = false;
		frameInstances = null;
	}

	/** Darf ein Submit in {@code collector} instanzieren? Nur die Welt, und nur wenn alles kompiliert ist. */
	public static boolean accepts(SubmitNodeCollector collector) {
		if (collector == null || collector != levelCollector || failed || !registered || !NucleusInstancing26.available()) return false;
		if (frameAvailable < 0) {
			frameAvailable = RenderSystem.getCompiledPipelineNullable(SOLID) != null
					&& RenderSystem.getCompiledPipelineNullable(CUTOUT_CULL) != null
					&& RenderSystem.getCompiledPipelineNullable(CUTOUT) != null
					&& RenderSystem.getCompiledPipelineNullable(COATING) != null ? 1 : 0;
		}
		return frameAvailable == 1;
	}

	/**
	 * Bis {@link #endCoating} gezeichnete durchscheinende Teile liegen genau auf einem deckend gezeichneten Modell
	 * gleicher Pose. Dann ist nur die vorderste Fläche sichtbar, und das teure Sortieren der Flächen entfällt.
	 */
	public static void beginCoating() {
		coating = true;
	}

	public static void endCoating() {
		coating = false;
	}

	/**
	 * Merkt ein Bauteil für den instanzierten Draw vor.
	 *
	 * @return {@code false}, wenn der Aufrufer die Ecken selbst schreiben soll
	 */
	public static boolean draw(VertexConsumer consumer, SimpleObjModel.Part part, Matrix4f pose, int light, int overlay,
			int r, int g, int b, int a) {
		if (!(consumer instanceof RecordingBufferSource.Recorder recorder) || !recorder.instanced()) return false;
		Group group = (Group) recorder.instanceGroup;
		if (group == null) {
			group = GROUPS.computeIfAbsent(recorder.type, Group::new);
			recorder.instanceGroup = group;
		}
		if (group.pipeline == null || group.pipeline == COATING && !coating) return false;
		if (part.isEmpty()) return true;
		Mesh mesh = (Mesh) part.gpuMesh;
		if (mesh == null) part.gpuMesh = mesh = new Mesh(part, meshCount++);
		if (!submitted) {
			levelCollector.submitSpecial(RenderPhaseKeys.SOLID, Node.INSTANCE);
			submitted = true;
		}
		if (group.active.isEmpty()) ACTIVE.add(group);
		group.batch(mesh).add(pose, light, overlay, r, g, b, a);
		return true;
	}

	/** Gezeichnete Bauteile im letzten Bild (Mess-Hook). */
	public static int lastInstances() {
		return statInstances;
	}

	private static void prepareFrame() {
		if (frameInstances != null || ACTIVE.isEmpty()) return;
		int total = 0;
		for (Group group : ACTIVE) {
			for (Batch batch : group.active) total += batch.count;
		}
		int bytes = total * INSTANCE_BYTES;
		if (upload.capacity() < bytes) {
			MemoryUtil.memFree(upload);
			upload = MemoryUtil.memAlloc(Math.max(bytes, upload.capacity() * 2));
		}
		upload.clear();
		try {
			for (Group group : ACTIVE) {
				group.state = group.type.prepare();
				for (Batch batch : group.active) {
					batch.mesh.ensureUploaded();
					batch.writeTo(upload);
				}
			}
			upload.flip();
			frameInstances = RenderSystem.getDevice().createCommandEncoder().transientMemory()
					.uploadGpu(upload, 4L, GpuBuffer.USAGE_VERTEX);
		} catch (RuntimeException e) {
			fail("Vorbereitung", e);
			frameInstances = null;
		}
	}

	private static void draw(RenderPass pass) {
		if (frameInstances == null) return;
		statInstances = 0;
		try {
			// Beschichtungen zuletzt: sie brauchen die Tiefe des Modells darunter.
			drawGroups(pass, false);
			drawGroups(pass, true);
		} catch (RuntimeException e) {
			fail("Draw", e);
		}
		drain();
	}

	private static void drawGroups(RenderPass pass, boolean coatings) {
		RenderPipeline current = null;
		for (Group group : ACTIVE) {
			if (group.pipeline == COATING != coatings || group.state == null) continue;
			if (group.pipeline != current) {
				CompiledRenderPipeline compiled = RenderSystem.getCompiledPipelineNullable(group.pipeline);
				if (compiled == null) continue;
				pass.setPipeline(compiled);
				RenderSystem.bindDefaultUniforms(pass);
				current = group.pipeline;
			}
			pass.setUniform("DynamicTransforms", group.state.dynamicTransforms());
			for (PreparedRenderType.Texture texture : group.state.textures()) {
				pass.setUniform(texture.name(), texture.textureView(), texture.sampler());
			}
			for (Batch batch : group.active) {
				IndexedMesh26 gpu = batch.mesh.gpu;
				if (gpu == null) continue;
				pass.setVertexBuffer(0, gpu.vertices.slice());
				pass.setVertexBuffer(1, frameInstances.slice(batch.firstByte, (long) batch.count * INSTANCE_BYTES));
				pass.setIndexBuffer(gpu.indices, gpu.indexType);
				pass.drawIndexed(gpu.indexCount, batch.count, 0, 0, 0);
				statInstances += batch.count;
			}
		}
	}

	private static void fail(String where, RuntimeException e) {
		if (failed) return;
		failed = true;
		MainRegistry.LOGGER.error("[HBM-M] OBJ-Instancing ({}) fehlgeschlagen, zurück auf den Vanilla-Pfad", where, e);
	}

	/** Alle Bauteile eines RenderType (also einer Textur) in diesem Bild. */
	private static final class Group {
		final RenderType type;
		/** {@code null}: dieser RenderType läuft weiter über den Vanilla-Pfad. */
		@Nullable final RenderPipeline pipeline;
		private final List<Batch> byMesh = new ArrayList<>();
		final List<Batch> active = new ArrayList<>();
		@Nullable PreparedRenderType state;

		Group(RenderType type) {
			this.type = type;
			RenderPipeline vanilla = type.pipeline();
			this.pipeline = vanilla == RenderPipelines.ENTITY_CUTOUT ? CUTOUT
					: vanilla == RenderPipelines.ENTITY_CUTOUT_CULL ? CUTOUT_CULL
					: vanilla == RenderPipelines.ENTITY_SOLID ? SOLID
					: vanilla == RenderPipelines.ENTITY_TRANSLUCENT ? COATING : null;
		}

		Batch batch(Mesh mesh) {
			while (byMesh.size() <= mesh.id) byMesh.add(null);
			Batch batch = byMesh.get(mesh.id);
			if (batch == null) byMesh.set(mesh.id, batch = new Batch(mesh));
			if (batch.count == 0) active.add(batch);
			return batch;
		}

		void resetFrame() {
			for (int i = 0; i < active.size(); i++) active.get(i).count = 0;
			active.clear();
			state = null;
		}
	}

	private static final class Batch {
		final Mesh mesh;
		private int[] data = new int[INSTANCE_INTS * 4];
		int count;
		int firstByte;

		Batch(Mesh mesh) {
			this.mesh = mesh;
		}

		void add(Matrix4f pose, int light, int overlay, int r, int g, int b, int a) {
			int o = count * INSTANCE_INTS;
			if (data.length < o + INSTANCE_INTS) data = java.util.Arrays.copyOf(data, data.length * 2);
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
			d[o + 12] = light;
			d[o + 13] = overlay;
			d[o + 14] = r & 0xFF | (g & 0xFF) << 8 | (b & 0xFF) << 16 | (a & 0xFF) << 24;
			count++;
		}

		void writeTo(ByteBuffer target) {
			firstByte = target.position();
			target.asIntBuffer().put(data, 0, count * INSTANCE_INTS);
			target.position(firstByte + count * INSTANCE_BYTES);
		}
	}

	private static final class Mesh {
		final int id;
		private final SimpleObjModel.Part source;
		private boolean uploaded;
		@Nullable IndexedMesh26 gpu;

		Mesh(SimpleObjModel.Part source, int id) {
			this.source = source;
			this.id = id;
		}

		void ensureUploaded() {
			if (uploaded) return;
			uploaded = true;
			int[] corners = new int[source.size() * 3 * MESH_INTS];
			int at = 0;
			for (float[] tri : source) {
				for (int c = 0; c < 3; c++) {
					int o = c * 8;
					corners[at++] = Float.floatToRawIntBits(tri[o]);
					corners[at++] = Float.floatToRawIntBits(tri[o + 1]);
					corners[at++] = Float.floatToRawIntBits(tri[o + 2]);
					corners[at++] = Float.floatToRawIntBits(tri[o + 3]);
					corners[at++] = Float.floatToRawIntBits(1F - tri[o + 4]); // V wie beim Zeichnen gespiegelt
					corners[at++] = snorm(tri[o + 5]) | snorm(tri[o + 6]) << 8 | snorm(tri[o + 7]) << 16;
				}
			}
			gpu = IndexedMesh26.upload(corners, MESH_INTS, source.size() * 3, 3);
		}

		private static int snorm(float v) {
			return Math.round(Math.max(-1F, Math.min(1F, v)) * 127F) & 0xFF;
		}
	}

	private static final class Renderer implements FeatureRenderer<Node> {
		@Override
		public void prepareGroup(FeatureFrameContext context, List<Node> submits, boolean strictlyOrdered) {
			prepareFrame();
		}

		@Override
		public void executeGroup(FeatureFrameContext context, @Nullable OitStage stage, RenderPass renderPass,
				int groupIndex, List<Node> submits, boolean strictlyOrdered) {
			if (stage == null) draw(renderPass);
		}
	}
}
