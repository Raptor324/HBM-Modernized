package com.hbm_m.platform.legacy.client.render;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hbm_m.client.render.shader.GlShaderUtil;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.hbm_m.platform.legacy.client.LegacyRenderSystem;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.renderpearl.backend.opengl.GlTexture;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;

/**
 * [26.x] Nachbau von {@code ShaderInstance} (1.21.1) über rohes OpenGL, für die Nucleus-/Mod-Shader.
 *
 * <p>26.x hat {@code ShaderInstance} entfernt; Shader hängen dort an {@code RenderPipeline}s mit Uniform-Blöcken. Die
 * Mod-Shader sind aber eigenständiges GLSL 330 mit normalen Uniforms und werden von Nucleus direkt per GL gezeichnet
 * ({@link #getId()}, {@link #apply()}). Diese Klasse liest das alte Format ({@code shaders/core/<name>.json} +
 * {@code .vsh}/{@code .fsh}), löst {@code #moj_import} aus {@code <ns>:shaders/include/} bzw. der mitgelieferten
 * 1.21.1-{@code fog.glsl} auf und kompiliert per {@link GlShaderUtil}. Funktioniert nur mit dem OpenGL-Backend.
 * Stonecutter biegt {@code net.minecraft.client.renderer.ShaderInstance} hierher um (Regel {@code mc26_shader_instance});
 * geladen werden die Shader von {@link ModShaderLoader26}.
 */
public class ShaderInstance implements AutoCloseable {

	private static final Pattern IMPORT = Pattern.compile("^\\s*#moj_import\\s*[<\"]([^>\"]+)[>\"].*$", Pattern.MULTILINE);
	private static final Pattern VERSION = Pattern.compile("^\\s*#version[^\\n]*\\n", Pattern.MULTILINE);

	private final String name;
	private final int programId;
	private final Map<String, Uniform> uniforms = new LinkedHashMap<>();
	private final List<String> samplerNames = new ArrayList<>();
	private final Map<String, Object> samplerValues = new HashMap<>();
	private final Map<String, Integer> samplerLocations = new HashMap<>();
	private final Uniform dummy = new Uniform("dummy", Uniform.TYPE_FLOAT, 4);

	public final Uniform MODEL_VIEW_MATRIX;
	public final Uniform PROJECTION_MATRIX;
	public final Uniform TEXTURE_MATRIX;
	public final Uniform COLOR_MODULATOR;
	public final Uniform FOG_START;
	public final Uniform FOG_END;
	public final Uniform FOG_COLOR;
	public final Uniform FOG_SHAPE;
	public final Uniform GAME_TIME;
	public final Uniform SCREEN_SIZE;
	public final Uniform LIGHT0_DIRECTION;
	public final Uniform LIGHT1_DIRECTION;
	public final Uniform FOG_FX;

	public ShaderInstance(ResourceProvider provider, ResourceLocation name, VertexFormat format) throws IOException {
		this(provider, name, format, List.of());
	}

	public ShaderInstance(ResourceProvider provider, String name, VertexFormat format) throws IOException {
		this(provider, ResourceLocation.parse(name), format, List.of());
	}

	public ShaderInstance(ResourceProvider provider, ResourceLocation name, VertexFormat format, List<String> defines) throws IOException {
		this(provider, name, attributeNames(format), defines);
	}

	private static List<String> attributeNames(VertexFormat format) {
		List<String> names = new ArrayList<>();
		if (format != null) {
			for (VertexFormatElement element : format.getElements()) {
				names.add(element.name());
			}
		}
		return names;
	}

	/** Attribute in der Reihenfolge der alten {@code VertexFormat}-Definition (Location = Index). */
	public ShaderInstance(ResourceProvider provider, ResourceLocation name, List<String> attributes, List<String> defines) throws IOException {
		this.name = name.toString();
		JsonObject json;
		ResourceLocation jsonId = ResourceLocation.fromNamespaceAndPath(name.getNamespace(), "shaders/core/" + name.getPath() + ".json");
		try (BufferedReader reader = provider.openAsReader(jsonId)) {
			json = JsonParser.parseReader(reader).getAsJsonObject();
		}
		String vsh = load(provider, json.get("vertex").getAsString(), ".vsh", defines);
		String fsh = load(provider, json.get("fragment").getAsString(), ".fsh", defines);

		Map<Integer, String> locations = new HashMap<>();
		for (int i = 0; i < attributes.size(); i++) {
			locations.put(i, attributes.get(i));
		}
		this.programId = GlShaderUtil.createRasterProgram(vsh, fsh, locations, this.name);
		if (programId == 0) {
			throw new IOException("Shader " + this.name + " konnte nicht kompiliert/gelinkt werden (Details im Log)");
		}

		if (json.has("samplers")) {
			for (JsonElement e : json.getAsJsonArray("samplers")) {
				String sampler = e.getAsJsonObject().get("name").getAsString();
				samplerNames.add(sampler);
				samplerLocations.put(sampler, GL20.glGetUniformLocation(programId, sampler));
			}
		}
		if (json.has("uniforms")) {
			for (JsonElement e : json.getAsJsonArray("uniforms")) {
				JsonObject u = e.getAsJsonObject();
				String uniformName = u.get("name").getAsString();
				int type = Uniform.getTypeFromString(u.get("type").getAsString());
				int count = u.has("count") ? u.get("count").getAsInt() : 1;
				Uniform uniform = new Uniform(uniformName, type, count);
				uniform.setLocation(GL20.glGetUniformLocation(programId, uniformName));
				if (u.has("values")) {
					JsonArray values = u.getAsJsonArray("values");
					float[] f = new float[values.size()];
					for (int i = 0; i < f.length; i++) f[i] = values.get(i).getAsFloat();
					uniform.set(f);
				}
				uniforms.put(uniformName, uniform);
			}
		}

		MODEL_VIEW_MATRIX = getUniform("ModelViewMat");
		PROJECTION_MATRIX = getUniform("ProjMat");
		TEXTURE_MATRIX = getUniform("TextureMat");
		COLOR_MODULATOR = getUniform("ColorModulator");
		FOG_START = getUniform("FogStart");
		FOG_END = getUniform("FogEnd");
		FOG_COLOR = getUniform("FogColor");
		FOG_SHAPE = getUniform("FogShape");
		GAME_TIME = getUniform("GameTime");
		SCREEN_SIZE = getUniform("ScreenSize");
		LIGHT0_DIRECTION = getUniform("Light0_Direction");
		LIGHT1_DIRECTION = getUniform("Light1_Direction");
		FOG_FX = getUniform("FogFx");
	}

	private static String load(ResourceProvider provider, String stage, String extension, List<String> defines) throws IOException {
		ResourceLocation id = ResourceLocation.parse(stage);
		ResourceLocation file = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "shaders/core/" + id.getPath() + extension);
		String source;
		try (BufferedReader reader = provider.openAsReader(file)) {
			source = reader.lines().collect(Collectors.joining("\n")) + "\n";
		}
		source = resolveImports(provider, id.getNamespace(), source, 0);
		if (!defines.isEmpty()) {
			StringBuilder block = new StringBuilder();
			for (String define : defines) block.append("#define ").append(define).append('\n');
			Matcher m = VERSION.matcher(source);
			source = m.find() ? source.substring(0, m.end()) + block + source.substring(m.end()) : block + source;
		}
		return source;
	}

	private static String resolveImports(ResourceProvider provider, String namespace, String source, int depth) throws IOException {
		if (depth > 8) {
			return source;
		}
		Matcher m = IMPORT.matcher(source);
		StringBuilder out = new StringBuilder();
		while (m.find()) {
			String include = m.group(1);
			String body = readInclude(provider, namespace, include);
			body = VERSION.matcher(body).replaceAll("");
			m.appendReplacement(out, Matcher.quoteReplacement(resolveImports(provider, namespace, body, depth + 1)));
		}
		m.appendTail(out);
		return out.toString();
	}

	private static String readInclude(ResourceProvider provider, String namespace, String include) throws IOException {
		String path = include.contains(":") ? ResourceLocation.parse(include).getPath() : include;
		String ns = include.contains(":") ? ResourceLocation.parse(include).getNamespace() : namespace;
		for (ResourceLocation candidate : List.of(
				ResourceLocation.fromNamespaceAndPath(ns, "shaders/include/" + path),
				ResourceLocation.fromNamespaceAndPath("hbm_m", "shaders/include/legacy/" + path))) {
			if (provider.getResource(candidate).isPresent()) {
				try (BufferedReader reader = provider.openAsReader(candidate)) {
					return reader.lines().collect(Collectors.joining("\n")) + "\n";
				}
			}
		}
		throw new IOException("Shader-Include nicht gefunden: " + include);
	}

	// ---------------------------------------------------------------- API wie 1.21.1

	public String getName() {
		return name;
	}

	public int getId() {
		return programId;
	}

	/** Uniform aus der JSON-Datei oder {@code null}. */
	public Uniform getUniform(String uniformName) {
		return uniforms.get(uniformName);
	}

	/** Wie {@link #getUniform}, aber nie {@code null}. */
	public Uniform safeGetUniform(String uniformName) {
		Uniform uniform = uniforms.get(uniformName);
		return uniform != null ? uniform : dummy;
	}

	/** Wert: GL-Textur-ID ({@code Integer}), {@link ResourceLocation}, {@link AbstractTexture} oder {@link GpuTexture}. */
	public void setSampler(String samplerName, Object value) {
		samplerValues.put(samplerName, value);
	}

	public void apply() {
		GL20.glUseProgram(programId);
		for (int i = 0; i < samplerNames.size(); i++) {
			String sampler = samplerNames.get(i);
			Integer location = samplerLocations.get(sampler);
			int textureId = resolveTexture(samplerValues.get(sampler));
			if (location == null || location < 0 || textureId <= 0) {
				continue;
			}
			// Über GlStateManager, sonst stimmt dessen Textur-Cache nicht mehr und spätere Binds fallen aus.
			GlStateManager._activeTexture(GL13.GL_TEXTURE0 + i);
			GlStateManager._bindTexture(textureId);
			LegacyRenderSystem.bindSamplerFor(i, sampler);
			GL20.glUniform1i(location, i);
		}
		for (Uniform uniform : uniforms.values()) {
			uniform.upload();
		}
		GlStateManager._activeTexture(GL13.GL_TEXTURE0);
	}

	public void clear() {
		GL20.glUseProgram(0);
		for (Uniform uniform : uniforms.values()) {
			uniform.markDirty();
		}
	}

	private static int resolveTexture(Object value) {
		if (value instanceof Integer id) {
			return id;
		}
		if (value instanceof ResourceLocation id) {
			value = Minecraft.getInstance().getTextureManager().getTexture(id);
		}
		if (value instanceof AbstractTexture texture) {
			value = texture.getTexture();
		}
		if (value instanceof GlTexture gl) {
			return gl.glId();
		}
		return 0;
	}

	@Override
	public void close() {
		uniforms.values().forEach(Uniform::close);
		dummy.close();
		if (programId != 0) {
			GL20.glDeleteProgram(programId);
		}
	}
}
