package com.hbm_m.platform.legacy.client.model;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.hbm_m.client.model.nmesh.NMeshLoader;

import net.minecraft.client.resources.model.geometry.UnbakedGeometry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.GsonHelper;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.AbstractUnbakedModel;
import net.neoforged.neoforge.client.model.StandardModelParameters;
import net.neoforged.neoforge.client.model.UnbakedModelLoader;

/**
 * [26.x] Sole model loader of the mod on 26.x: all {@code hbm_m:*} loader IDs in model JSONs
 * go through the NMesh path ("NMesh-only" decision). JSONs without a {@code model} key (DAE,
 * Template, Missile) produce empty geometry; Nucleus renders these objects itself anyway.
 */
public final class NMeshModelLoader26 implements UnbakedModelLoader<NMeshModelLoader26.Model>, ResourceManagerReloadListener {

    public static final NMeshModelLoader26 INSTANCE = new NMeshModelLoader26();

    /** Loader IDs from model JSONs (see {@code ClientSetup#onModelRegister} in older versions). */
    public static final String[] IDS = {
            "nmesh_obj", "machine_parts_loader", "door", "box_cable", "battery_pack", "dae",
            "template_loader", "missile_loader", "soyuz_rocket_loader", "weapon_obj_parts", "weapon_parts_loader",
            "t51_armor_parts", "ajr_armor_parts", "bismuth_armor_parts", "dnt_armor_parts", "hazmat_armor_parts"
    };

    private NMeshModelLoader26() {}

    public static void register(ModelEvent.RegisterLoaders event) {
        for (String id : IDS) {
            event.register(ResourceLocation.fromNamespaceAndPath("hbm_m", id), INSTANCE);
        }
        // This loader no longer exists since 1.21.4; the base model is loaded and the GUI view is selected by
        // the item definition (minecraft:select via display_context).
        UnbakedModelLoader<net.minecraft.client.resources.model.UnbakedModel> separateTransforms = (json, ctx) -> {
            JsonObject base = GsonHelper.getAsJsonObject(json, "base").deepCopy();
            // The particle texture is declared at the top level of armor JSONs, not in the base model.
            if (json.has("textures") && json.get("textures").isJsonObject()) {
                JsonObject outer = json.getAsJsonObject("textures");
                JsonObject inner = base.has("textures") && base.get("textures").isJsonObject()
                        ? base.getAsJsonObject("textures") : new JsonObject();
                for (var e : outer.entrySet()) if (!inner.has(e.getKey())) inner.add(e.getKey(), e.getValue());
                base.add("textures", inner);
            }
            return ctx.deserialize(base, net.minecraft.client.resources.model.UnbakedModel.class);
        };
        event.register(ResourceLocation.fromNamespaceAndPath("neoforge", "separate_transforms"), separateTransforms);
        event.register(ResourceLocation.fromNamespaceAndPath("forge", "separate_transforms"), separateTransforms);
    }

    @Override
    public void onResourceManagerReload(ResourceManager resourceManager) {
        NMeshLoader.clearCache();
        NMeshPartRegistry.clear();
    }

    @Override
    public Model read(JsonObject json, JsonDeserializationContext ctx) throws JsonParseException {
        // Machine JSONs only specify "default"; 26.x requires a particle texture.
        if (json.has("textures") && json.get("textures").isJsonObject()) {
            JsonObject textures = json.getAsJsonObject("textures");
            if (!textures.has("particle") && textures.has("default")) textures.add("particle", textures.get("default"));
        }
        StandardModelParameters params = StandardModelParameters.parse(json, ctx);
        if (!json.has("model")) {
            return new Model(params, UnbakedGeometry.EMPTY);
        }
        ResourceLocation model = ResourceLocation.tryParse(GsonHelper.getAsString(json, "model"));
        if (model == null) throw new JsonParseException("hbm_m: ungültiger 'model'-Pfad");
        ResourceLocation texture = json.has("texture") && !json.get("texture").isJsonNull()
                ? ResourceLocation.tryParse(GsonHelper.getAsString(json, "texture")) : null;
        List<String> parts = null;
        if (json.has("parts") && json.get("parts").isJsonArray()) {
            parts = new ArrayList<>();
            for (JsonElement e : json.getAsJsonArray("parts")) parts.add(e.getAsString());
            // Door JSONs list all parts; for static geometry that counts as "all".
            String loader = GsonHelper.getAsString(json, "loader", "");
            if (loader.endsWith(":door") || loader.endsWith(":machine_parts_loader")) parts = null;
        }
        var settings = new NMeshGeometry.Settings(model,
                GsonHelper.getAsBoolean(json, "flip_v", true),
                GsonHelper.getAsBoolean(json, "shade_quads", true),
                GsonHelper.getAsBoolean(json, "automatic_culling", true),
                GsonHelper.getAsBoolean(json, "emissive_ambient", true),
                GsonHelper.getAsInt(json, "tint_index", -1),
                texture, parts);
        return new Model(params, new NMeshGeometry(settings));
    }

    public static final class Model extends AbstractUnbakedModel {
        private final UnbakedGeometry geometry;

        Model(StandardModelParameters params, UnbakedGeometry geometry) {
            super(params);
            this.geometry = geometry;
        }

        @Override
        public UnbakedGeometry geometry() {
            return geometry;
        }
    }
}
