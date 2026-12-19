package com.hbm_m.platform.legacy.client.render;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.hbm_m.client.render.shader.ModShaders;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.platform.legacy.client.LegacyRenderSystem;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

/**
 * [26.x] Ersatz für {@code ClientSetup#onRegisterShaders} ({@code RegisterShadersEvent} gibt es in 26.x nicht mehr):
 * lädt die Mod-Shader bei jedem Ressourcen-Reload über die {@link ShaderInstance}-Brücke neu und reicht sie an
 * {@link ModShaders} weiter. Gleiche Shader, Vertex-Attribute und Defines wie die 1.21.1-Registrierung. Nur mit dem
 * OpenGL-Backend (Nucleus); unter Vulkan bleiben die Shader {@code null} und die Renderer fallen zurück.
 */
@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
public final class ModShaderLoader26 implements ResourceManagerReloadListener {

	private static final List<String> POS_NORMAL_UV = List.of("Position", "Normal", "UV0");
	private static final List<String> INSTANCED = List.of("Position", "Normal", "UV0", "BoneId", "InstPos", "InstRot",
			"InstBboxMin", "InstBboxSize", "InstLightC01", "InstLightC23", "InstLightC45", "InstLightC67");
	private static final List<String> POS_UV_COLOR = List.of("Position", "UV0", "Color");
	private static final List<String> NEW_ENTITY = List.of("Position", "Color", "UV0", "UV1", "UV2", "Normal");
	private static final List<String> POS_COLOR_UV_LIGHT = List.of("Position", "Color", "UV0", "UV2");
	private static final List<String> POS = List.of("Position");

	private final List<ShaderInstance> loaded = new ArrayList<>();

	@SubscribeEvent
	public static void register(AddClientReloadListenersEvent event) {
		event.addListener(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "legacy_shaders"), new ModShaderLoader26());
	}

	@Override
	public void onResourceManagerReload(ResourceManager resources) {
		loaded.forEach(ShaderInstance::close);
		loaded.clear();
		if (!LegacyRenderSystem.isOpenGl()) {
			MainRegistry.LOGGER.warn("[HBM-M] Kein OpenGL-Backend: Mod-Shader (Nucleus) werden nicht geladen.");
			return;
		}
		load(resources, "block_lit_simple", POS_NORMAL_UV, List.of(), ModShaders::setBlockLitSimpleShader);
		load(resources, "weapon_lit", POS_NORMAL_UV, List.of(), ModShaders::setWeaponLitShader);
		load(resources, "block_lit_instanced", INSTANCED, List.of("USE_INSTANCING", "USE_VERTEX_BONE_ID"),
				ModShaders::setBlockLitInstancedShader);
		load(resources, "nuke_cloud", POS_UV_COLOR, List.of(), ModShaders::setNukeCloudShader);
		load(resources, "nuke_add", POS_UV_COLOR, List.of(), ModShaders::setNukeAddShader);
		load(resources, "gun_additive", NEW_ENTITY, List.of(), ModShaders::setGunAdditiveShader);
		load(resources, "nt_color_tex_lightmap", POS_COLOR_UV_LIGHT, List.of(), ModShaders::setNtColorTexLightmapShader);
		load(resources, "dh_depth_blit", POS, List.of(), ModShaders::setDhDepthBlitShader);
	}

	private void load(ResourceManager resources, String name, List<String> attributes, List<String> defines,
			Consumer<ShaderInstance> sink) {
		try {
			ShaderInstance shader = new ShaderInstance(resources, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, name),
					attributes, defines);
			loaded.add(shader);
			sink.accept(shader);
			MainRegistry.LOGGER.info("[HBM-M] Shader {} geladen", name);
		} catch (Exception e) {
			MainRegistry.LOGGER.error("[HBM-M] Shader {} konnte nicht geladen werden", name, e);
			sink.accept(null);
		}
	}
}
