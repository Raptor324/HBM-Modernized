package com.hbm_m.platform.legacy.client.render;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import com.hbm_m.platform.legacy.client.LegacyRenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;

import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/**
 * [26.x] Nachbau von {@code RenderStateShard}/{@code RenderType.CompositeState} (1.21.1) für die Mod-RenderTypes.
 *
 * <p>Mod-Klassen erben in 1.21.1 von {@code RenderType}, um an die geschützten Shards und an
 * {@code create(name, format, mode, size, crumbling, sort, state)} zu kommen. Stonecutter lässt sie auf 26.x von
 * dieser Klasse erben und biegt {@code RenderType.CompositeState}/{@code RenderStateShard} hierher um
 * (Regeln {@code mc26_render_states*}). {@link #create} baut daraus eine {@link RenderPipeline} und ein
 * {@link RenderSetup}:
 *
 * <ul>
 * <li>Shader: auf Vanilla-Shader abgebildet ({@code position_color}, {@code position_tex_color}, {@code particle} für
 * Licht, {@code rendertype_lightning}) bzw. auf eine fertige Vanilla-Pipeline (Entity/Glint/Block). Eigene Mod-Shader
 * ({@code ShaderStateShard(Supplier)}) fallen vorerst auf den zum Vertex-Format passenden Vanilla-Shader zurück.</li>
 * <li>Blend: aus der Konstante; eigene {@link TransparencyStateShard}s werden einmal im Mitschnitt-Modus von
 * {@link LegacyRenderSystem} ausgeführt und die gesetzte Blend-Funktion übernommen.</li>
 * <li>Tiefe: 26.x nutzt Reverse-Z, {@code LEQUAL} entspricht daher {@code GREATER_THAN_OR_EQUAL}.</li>
 * <li>Ohne Wirkung: Ausgabe-Ziele, Layering, Texturing (Glint-Texturmatrix), Linienbreite.</li>
 * </ul>
 */
public class RenderStateShard {

	// ---------------------------------------------------------------- Shards

	public static class Shard {
		protected final String name;

		protected Shard(String name) {
			this.name = name;
		}

		public void setupRenderState() {
		}

		public void clearRenderState() {
		}

		@Override
		public String toString() {
			return name;
		}
	}

	public static class ShaderStateShard extends Shard {
		final String vanilla;
		final Supplier<?> custom;

		public ShaderStateShard(Supplier<?> custom) {
			super("custom_shader");
			this.vanilla = null;
			this.custom = custom;
		}

		private ShaderStateShard(String vanilla) {
			super(vanilla);
			this.vanilla = vanilla;
			this.custom = null;
		}

		/** Für {@code new ShaderStateShard(GameRenderer::getXxxShader)} (Regel {@code mc26_render_states_shader}). */
		public static ShaderStateShard vanilla(String gameRendererGetter) {
			String key = gameRendererGetter.replaceFirst("^get", "").replaceFirst("Shader$", "");
			return new ShaderStateShard(key.replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT));
		}
	}

	public static class TextureStateShard extends Shard {
		final Identifier texture;

		public TextureStateShard(Identifier texture, boolean blur, boolean mipmap) {
			super("texture");
			this.texture = texture;
		}

		protected TextureStateShard() {
			super("no_texture");
			this.texture = null;
		}
	}

	public static class EmptyTextureStateShard extends TextureStateShard {
		public EmptyTextureStateShard() {
			super();
		}

		public EmptyTextureStateShard(Runnable setup, Runnable clear) {
			super();
		}
	}

	public static class TransparencyStateShard extends Shard {
		final Runnable setup;
		final BlendFunction fixed;
		final boolean none;

		public TransparencyStateShard(String name, Runnable setup, Runnable clear) {
			super(name);
			this.setup = setup;
			this.fixed = null;
			this.none = false;
		}

		private TransparencyStateShard(String name, BlendFunction fixed, boolean none) {
			super(name);
			this.setup = null;
			this.fixed = fixed;
			this.none = none;
		}

		/** Blend-Funktion; {@code null} = kein Blending. */
		BlendFunction blend() {
			if (none) {
				return null;
			}
			if (fixed != null) {
				return fixed;
			}
			LegacyRenderSystem.beginCapture();
			try {
				setup.run();
			} catch (RuntimeException ignored) {
				// Setup, das mehr als Blend-Aufrufe macht: was bis dahin mitgeschnitten wurde, zählt.
			} finally {
				LegacyRenderSystem.endCapture();
			}
			if (!LegacyRenderSystem.capturedBlendEnabled()) {
				return null;
			}
			int[] b = LegacyRenderSystem.capturedBlend();
			return new BlendFunction(factor(b[0]), factor(b[1]), factor(b[2]), factor(b[3]));
		}
	}

	public static class DepthTestStateShard extends Shard {
		final CompareOp op;

		public DepthTestStateShard(String name, int glFunc) {
			super(name);
			this.op = switch (glFunc) {
				case 519 -> CompareOp.ALWAYS_PASS;          // GL_ALWAYS
				case 514 -> CompareOp.EQUAL;                // GL_EQUAL
				case 516, 518 -> CompareOp.LESS_THAN_OR_EQUAL; // GL_GREATER/GEQUAL (Reverse-Z)
				default -> CompareOp.GREATER_THAN_OR_EQUAL; // GL_LEQUAL/GL_LESS (Reverse-Z)
			};
		}
	}

	public static class BooleanStateShard extends Shard {
		final boolean enabled;

		public BooleanStateShard(String name, Runnable setup, Runnable clear, boolean enabled) {
			super(name);
			this.enabled = enabled;
		}

		protected BooleanStateShard(String name, boolean enabled) {
			super(name);
			this.enabled = enabled;
		}
	}

	public static class CullStateShard extends BooleanStateShard {
		public CullStateShard(boolean cull) {
			super("cull", cull);
		}
	}

	public static class LightmapStateShard extends BooleanStateShard {
		public LightmapStateShard(boolean lightmap) {
			super("lightmap", lightmap);
		}
	}

	public static class OverlayStateShard extends BooleanStateShard {
		public OverlayStateShard(boolean overlay) {
			super("overlay", overlay);
		}
	}

	public static class WriteMaskStateShard extends Shard {
		final boolean color;
		final boolean depth;

		public WriteMaskStateShard(boolean color, boolean depth) {
			super("write_mask");
			this.color = color;
			this.depth = depth;
		}
	}

	/** Layering, Ausgabe-Ziel, Texturing, Linienbreite: auf 26.x ohne Wirkung (siehe Klassenkommentar). */
	public static class LayeringStateShard extends Shard {
		public LayeringStateShard(String name, Runnable setup, Runnable clear) {
			super(name);
		}
	}

	public static class OutputStateShard extends Shard {
		public OutputStateShard(String name, Runnable setup, Runnable clear) {
			super(name);
		}
	}

	public static class TexturingStateShard extends Shard {
		public TexturingStateShard(String name, Runnable setup, Runnable clear) {
			super(name);
		}
	}

	public static class LineStateShard extends Shard {
		public LineStateShard(OptionalDouble width) {
			super("line_width");
		}
	}

	// ---------------------------------------------------------------- Konstanten wie in 1.21.1

	public static final ShaderStateShard NO_SHADER = new ShaderStateShard("position_color");
	public static final ShaderStateShard POSITION_SHADER = new ShaderStateShard("position");
	public static final ShaderStateShard POSITION_COLOR_SHADER = new ShaderStateShard("position_color");
	public static final ShaderStateShard POSITION_TEX_SHADER = new ShaderStateShard("position_tex");
	public static final ShaderStateShard POSITION_TEX_COLOR_SHADER = new ShaderStateShard("position_tex_color");
	public static final ShaderStateShard POSITION_COLOR_TEX_SHADER = new ShaderStateShard("position_tex_color");
	public static final ShaderStateShard POSITION_COLOR_LIGHTMAP_SHADER = new ShaderStateShard("position_color_lightmap");
	public static final ShaderStateShard POSITION_COLOR_TEX_LIGHTMAP_SHADER = new ShaderStateShard("position_color_tex_lightmap");
	public static final ShaderStateShard PARTICLE_SHADER = new ShaderStateShard("particle");
	public static final ShaderStateShard RENDERTYPE_LIGHTNING_SHADER = new ShaderStateShard("lightning");
	public static final ShaderStateShard RENDERTYPE_ENTITY_TRANSLUCENT_SHADER = new ShaderStateShard("entity_translucent");
	public static final ShaderStateShard RENDERTYPE_ENTITY_CUTOUT_SHADER = new ShaderStateShard("entity_cutout");
	public static final ShaderStateShard RENDERTYPE_ENTITY_CUTOUT_NO_CULL_SHADER = new ShaderStateShard("entity_cutout");
	public static final ShaderStateShard RENDERTYPE_ENTITY_SOLID_SHADER = new ShaderStateShard("entity_solid");
	public static final ShaderStateShard RENDERTYPE_EYES_SHADER = new ShaderStateShard("eyes");
	public static final ShaderStateShard RENDERTYPE_ENTITY_GLINT_SHADER = new ShaderStateShard("glint");
	public static final ShaderStateShard RENDERTYPE_GLINT_SHADER = new ShaderStateShard("glint");
	public static final ShaderStateShard RENDERTYPE_TRANSLUCENT_SHADER = new ShaderStateShard("translucent_block");
	public static final ShaderStateShard RENDERTYPE_CUTOUT_MIPPED_SHADER = new ShaderStateShard("cutout_block");
	public static final ShaderStateShard RENDERTYPE_CUTOUT_SHADER = new ShaderStateShard("cutout_block");
	public static final ShaderStateShard RENDERTYPE_SOLID_SHADER = new ShaderStateShard("solid_block");
	public static final ShaderStateShard RENDERTYPE_TEXT_BACKGROUND_SHADER = new ShaderStateShard("position_color_lightmap");

	public static final TextureStateShard BLOCK_SHEET_MIPPED = new TextureStateShard(
			Identifier.withDefaultNamespace("textures/atlas/blocks.png"), false, true);
	public static final TextureStateShard BLOCK_SHEET = new TextureStateShard(
			Identifier.withDefaultNamespace("textures/atlas/blocks.png"), false, false);
	public static final EmptyTextureStateShard NO_TEXTURE = new EmptyTextureStateShard();

	public static final TransparencyStateShard NO_TRANSPARENCY = new TransparencyStateShard("no_transparency", null, true);
	public static final TransparencyStateShard ADDITIVE_TRANSPARENCY = new TransparencyStateShard("additive_transparency",
			new BlendFunction(BlendFactor.ONE, BlendFactor.ONE), false);
	public static final TransparencyStateShard LIGHTNING_TRANSPARENCY = new TransparencyStateShard("lightning_transparency",
			new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE), false);
	public static final TransparencyStateShard GLINT_TRANSPARENCY = new TransparencyStateShard("glint_transparency",
			new BlendFunction(BlendFactor.SRC_COLOR, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE), false);
	public static final TransparencyStateShard CRUMBLING_TRANSPARENCY = new TransparencyStateShard("crumbling_transparency",
			new BlendFunction(BlendFactor.DST_COLOR, BlendFactor.SRC_COLOR, BlendFactor.ONE, BlendFactor.ZERO), false);
	public static final TransparencyStateShard TRANSLUCENT_TRANSPARENCY = new TransparencyStateShard("translucent_transparency",
			BlendFunction.TRANSLUCENT, false);

	public static final DepthTestStateShard NO_DEPTH_TEST = new DepthTestStateShard("always", 519);
	public static final DepthTestStateShard EQUAL_DEPTH_TEST = new DepthTestStateShard("==", 514);
	public static final DepthTestStateShard LEQUAL_DEPTH_TEST = new DepthTestStateShard("<=", 515);
	public static final DepthTestStateShard GREATER_DEPTH_TEST = new DepthTestStateShard(">", 516);

	public static final CullStateShard CULL = new CullStateShard(true);
	public static final CullStateShard NO_CULL = new CullStateShard(false);
	public static final LightmapStateShard LIGHTMAP = new LightmapStateShard(true);
	public static final LightmapStateShard NO_LIGHTMAP = new LightmapStateShard(false);
	public static final OverlayStateShard OVERLAY = new OverlayStateShard(true);
	public static final OverlayStateShard NO_OVERLAY = new OverlayStateShard(false);

	public static final WriteMaskStateShard COLOR_DEPTH_WRITE = new WriteMaskStateShard(true, true);
	public static final WriteMaskStateShard COLOR_WRITE = new WriteMaskStateShard(true, false);
	public static final WriteMaskStateShard DEPTH_WRITE = new WriteMaskStateShard(false, true);

	public static final LayeringStateShard NO_LAYERING = new LayeringStateShard("no_layering", () -> {}, () -> {});
	public static final LayeringStateShard POLYGON_OFFSET_LAYERING = new LayeringStateShard("polygon_offset_layering", () -> {}, () -> {});
	public static final LayeringStateShard VIEW_OFFSET_Z_LAYERING = new LayeringStateShard("view_offset_z_layering", () -> {}, () -> {});

	public static final OutputStateShard MAIN_TARGET = new OutputStateShard("main_target", () -> {}, () -> {});
	public static final OutputStateShard OUTLINE_TARGET = new OutputStateShard("outline_target", () -> {}, () -> {});
	public static final OutputStateShard TRANSLUCENT_TARGET = new OutputStateShard("translucent_target", () -> {}, () -> {});
	public static final OutputStateShard PARTICLES_TARGET = new OutputStateShard("particles_target", () -> {}, () -> {});
	public static final OutputStateShard WEATHER_TARGET = new OutputStateShard("weather_target", () -> {}, () -> {});
	public static final OutputStateShard CLOUDS_TARGET = new OutputStateShard("clouds_target", () -> {}, () -> {});
	public static final OutputStateShard ITEM_ENTITY_TARGET = new OutputStateShard("item_entity_target", () -> {}, () -> {});

	public static final TexturingStateShard DEFAULT_TEXTURING = new TexturingStateShard("default_texturing", () -> {}, () -> {});
	public static final LineStateShard DEFAULT_LINE = new LineStateShard(OptionalDouble.of(1.0));

	// ---------------------------------------------------------------- CompositeState

	public static final class CompositeState {
		ShaderStateShard shader = NO_SHADER;
		TextureStateShard texture = NO_TEXTURE;
		TransparencyStateShard transparency = NO_TRANSPARENCY;
		DepthTestStateShard depthTest = LEQUAL_DEPTH_TEST;
		boolean cull = true;
		boolean lightmap;
		boolean overlay;
		WriteMaskStateShard writeMask = COLOR_DEPTH_WRITE;

		public static Builder builder() {
			return new Builder();
		}

		public static final class Builder {
			private final CompositeState state = new CompositeState();

			public Builder setShaderState(ShaderStateShard s) { state.shader = s; return this; }
			public Builder setTextureState(TextureStateShard s) { state.texture = s; return this; }
			public Builder setTransparencyState(TransparencyStateShard s) { state.transparency = s; return this; }
			public Builder setDepthTestState(DepthTestStateShard s) { state.depthTest = s; return this; }
			public Builder setCullState(CullStateShard s) { state.cull = s.enabled; return this; }
			public Builder setLightmapState(LightmapStateShard s) { state.lightmap = s.enabled; return this; }
			public Builder setOverlayState(OverlayStateShard s) { state.overlay = s.enabled; return this; }
			public Builder setWriteMaskState(WriteMaskStateShard s) { state.writeMask = s; return this; }
			public Builder setLayeringState(LayeringStateShard s) { return this; }
			public Builder setOutputState(OutputStateShard s) { return this; }
			public Builder setTexturingState(TexturingStateShard s) { return this; }
			public Builder setLineState(LineStateShard s) { return this; }

			public CompositeState createCompositeState(boolean affectsOutline) {
				return state;
			}

			public CompositeState createCompositeState(Object outlineProperty) {
				return state;
			}
		}
	}

	// ---------------------------------------------------------------- create

	/** Gleicher Konstruktor wie {@code RenderType} 1.21.1; die Mod-Unterklassen dienen nur als Namensraum. */
	protected RenderStateShard(String name, VertexFormat format, LegacyVertexMode mode, int bufferSize,
			boolean affectsCrumbling, boolean sortOnUpload, Runnable setup, Runnable clear) {
	}

	protected RenderStateShard(String name, Runnable setup, Runnable clear) {
	}

	private static final Map<String, RenderPipeline> PIPELINES = new ConcurrentHashMap<>();

	public static RenderType create(String name, VertexFormat format, LegacyVertexMode mode, int bufferSize,
			boolean affectsCrumbling, boolean sortOnUpload, CompositeState state) {
		RenderPipeline pipeline = PIPELINES.computeIfAbsent(name, n -> buildPipeline(n, format, mode, state));
		RenderSetup.RenderSetupBuilder setup = RenderSetup.builder(pipeline);
		if (state.texture != null && state.texture.texture != null) {
			setup.withTexture("Sampler0", state.texture.texture);
		}
		if (state.lightmap) {
			setup.useLightmap();
		}
		if (state.overlay) {
			setup.useOverlay();
		}
		if (affectsCrumbling) {
			setup.affectsCrumbling();
		}
		// 26.x sorts quads only and throws for any other topology (our additive glow spheres are triangles).
		if (sortOnUpload && mode == LegacyVertexMode.QUADS) {
			setup.sortOnUpload();
		}
		return RenderType.create(name, setup.createRenderSetup());
	}

	private static RenderPipeline buildPipeline(String name, VertexFormat format, LegacyVertexMode mode, CompositeState state) {
		RenderPipeline vanilla = vanillaPipeline(state.shader);
		if (vanilla != null) {
			return vanilla;
		}
		String shader = shaderFor(state.shader, format);
		RenderPipeline.Builder builder = switch (shader) {
			case "particle" -> RenderPipeline.builder(RenderPipelines.PARTICLE_SNIPPET);
			case "lightning" -> RenderPipeline.builder(RenderPipelines.LIGHTNING_SNIPPET);
			case "position_tex_color" -> RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
					.withVertexShader("core/position_tex_color").withFragmentShader("core/position_tex_color")
					.withBindGroupLayout(BindGroupLayouts.SAMPLER0)
					.withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR);
			default -> RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
					.withVertexShader("core/position_color").withFragmentShader("core/position_color")
					.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR);
		};
		builder.withLocation(Identifier.fromNamespaceAndPath("hbm_m", "pipeline/legacy/" + sanitize(name)))
				.withPrimitiveTopology(mode.topology())
				.withCull(state.cull)
				.withDepthStencilState(new DepthStencilState(state.depthTest.op, state.writeMask.depth));

		BlendFunction blend = state.transparency == null ? null : state.transparency.blend();
		if (!state.writeMask.color) {
			ColorTargetState def = ColorTargetState.DEFAULT;
			builder.withColorTargetState(new ColorTargetState(Optional.empty(), def.format(), ColorTargetState.WRITE_NONE));
		} else if (blend != null) {
			builder.withColorTargetState(new ColorTargetState(blend));
		} else {
			builder.withColorTargetState(ColorTargetState.DEFAULT);
		}
		return builder.build();
	}

	/** Shader, für die es in 26.x eine fertige Pipeline gibt (Zustände aus dem CompositeState werden dann ignoriert). */
	private static RenderPipeline vanillaPipeline(ShaderStateShard shader) {
		if (shader == null || shader.vanilla == null) {
			return null;
		}
		return switch (shader.vanilla) {
			case "entity_translucent" -> RenderPipelines.ENTITY_TRANSLUCENT;
			case "entity_cutout" -> RenderPipelines.ENTITY_CUTOUT;
			case "entity_solid" -> RenderPipelines.ENTITY_SOLID;
			case "eyes" -> RenderPipelines.EYES;
			case "glint" -> RenderPipelines.GLINT;
			case "translucent_block" -> RenderPipelines.TRANSLUCENT_BLOCK;
			case "cutout_block" -> RenderPipelines.CUTOUT_BLOCK;
			case "solid_block" -> RenderPipelines.SOLID_BLOCK;
			default -> null;
		};
	}

	/** Vanilla-Shader für die freien Pipelines; eigene Mod-Shader nach Vertex-Format. */
	private static String shaderFor(ShaderStateShard shader, VertexFormat format) {
		if (shader != null && shader.vanilla != null) {
			return switch (shader.vanilla) {
				case "position_color_tex_lightmap", "position_color_lightmap", "particle" -> "particle";
				case "lightning" -> "lightning";
				case "position_tex", "position_tex_color", "position_color_tex" -> "position_tex_color";
				default -> "position_color";
			};
		}
		boolean uv0 = format.contains(DefaultVertexFormat.UV0_SEMANTIC_NAME);
		boolean uv2 = format.contains(DefaultVertexFormat.UV2_SEMANTIC_NAME);
		if (uv0 && uv2) {
			return "particle";
		}
		return uv0 ? "position_tex_color" : "position_color";
	}

	private static BlendFactor factor(int gl) {
		return switch (gl) {
			case 0 -> BlendFactor.ZERO;
			case 1 -> BlendFactor.ONE;
			case 0x0300 -> BlendFactor.SRC_COLOR;
			case 0x0301 -> BlendFactor.ONE_MINUS_SRC_COLOR;
			case 0x0302 -> BlendFactor.SRC_ALPHA;
			case 0x0303 -> BlendFactor.ONE_MINUS_SRC_ALPHA;
			case 0x0304 -> BlendFactor.DST_ALPHA;
			case 0x0305 -> BlendFactor.ONE_MINUS_DST_ALPHA;
			case 0x0306 -> BlendFactor.DST_COLOR;
			case 0x0307 -> BlendFactor.ONE_MINUS_DST_COLOR;
			case 0x0308 -> BlendFactor.SRC_ALPHA_SATURATE;
			case 0x8001 -> BlendFactor.CONSTANT_COLOR;
			case 0x8002 -> BlendFactor.ONE_MINUS_CONSTANT_COLOR;
			case 0x8003 -> BlendFactor.CONSTANT_ALPHA;
			case 0x8004 -> BlendFactor.ONE_MINUS_CONSTANT_ALPHA;
			default -> BlendFactor.ONE;
		};
	}

	private static String sanitize(String name) {
		return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_./-]", "_");
	}
}
