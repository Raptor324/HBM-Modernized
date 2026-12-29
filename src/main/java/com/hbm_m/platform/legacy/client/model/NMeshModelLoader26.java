package com.hbm_m.platform.legacy.client.model;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.hbm_m.client.model.nmesh.NMeshLoader;

import net.minecraft.client.resources.model.geometry.UnbakedGeometry;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.GsonHelper;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.AbstractUnbakedModel;
import net.neoforged.neoforge.client.model.StandardModelParameters;
import net.neoforged.neoforge.client.model.UnbakedModelLoader;

/**
 * [26.x] Einziger Modell-Loader des Mods auf 26.x: alle {@code hbm_m:*}-Loader-IDs der Modell-JSONs
 * laufen über den NMesh-Pfad (Entscheidung „nur NMesh"). JSONs ohne {@code model}-Schlüssel (DAE) ergeben eine leere Geometrie; diese Objekte rendert Nucleus ohnehin selbst.
 */
public final class NMeshModelLoader26 implements UnbakedModelLoader<NMeshModelLoader26.Model>, ResourceManagerReloadListener {

    public static final NMeshModelLoader26 INSTANCE = new NMeshModelLoader26();

    /** Loader-IDs aus den Modell-JSONs (siehe {@code ClientSetup#onModelRegister} der alten Versionen). */
    public static final String[] IDS = {
            "nmesh_obj", "machine_parts_loader", "door", "box_cable", "battery_pack", "dae",
            "missile_loader", "soyuz_rocket_loader", "weapon_obj_parts", "weapon_parts_loader",
            "t51_armor_parts", "ajr_armor_parts", "bismuth_armor_parts", "dnt_armor_parts", "hazmat_armor_parts"
    };

    private NMeshModelLoader26() {}

    public static void register(ModelEvent.RegisterLoaders event) {
        for (String id : IDS) {
            event.register(Identifier.fromNamespaceAndPath("hbm_m", id), INSTANCE);
        }
        // Den Loader gibt es seit 1.21.4 nicht mehr; geladen wird das Grundmodell, die GUI-Ansicht wählt die
        // Item-Definition (minecraft:select über display_context).
        UnbakedModelLoader<net.minecraft.client.resources.model.UnbakedModel> separateTransforms = (json, ctx) -> {
            JsonObject base = GsonHelper.getAsJsonObject(json, "base").deepCopy();
            // Die Partikeltextur steht in den Rüstungs-JSONs außen, nicht im Grundmodell.
            if (json.has("textures") && json.get("textures").isJsonObject()) {
                JsonObject outer = json.getAsJsonObject("textures");
                JsonObject inner = base.has("textures") && base.get("textures").isJsonObject()
                        ? base.getAsJsonObject("textures") : new JsonObject();
                for (var e : outer.entrySet()) if (!inner.has(e.getKey())) inner.add(e.getKey(), e.getValue());
                base.add("textures", inner);
            }
            return ctx.deserialize(base, net.minecraft.client.resources.model.UnbakedModel.class);
        };
        event.register(Identifier.fromNamespaceAndPath("neoforge", "separate_transforms"), separateTransforms);
        event.register(Identifier.fromNamespaceAndPath("forge", "separate_transforms"), separateTransforms);
        // Montageschablone: gewöhnliches flaches Item-Modell; die Shift-Vorschau macht ItemModelResolverTemplatePreviewMixin.
        event.register(Identifier.fromNamespaceAndPath("hbm_m", "template_loader"), (json, ctx) -> {
            JsonObject plain = json.deepCopy();
            plain.remove("loader");
            return ctx.deserialize(plain, net.minecraft.client.resources.model.UnbakedModel.class);
        });
    }

    @Override
    public void onResourceManagerReload(ResourceManager resourceManager) {
        NMeshLoader.clearCache();
        NMeshPartRegistry.clear();
    }

    @Override
    public Model read(JsonObject json, JsonDeserializationContext ctx) throws JsonParseException {
        // Die Maschinen-JSONs nennen nur "default"; 26.x verlangt eine Partikeltextur.
        if (json.has("textures") && json.get("textures").isJsonObject()) {
            JsonObject textures = json.getAsJsonObject("textures");
            if (!textures.has("particle") && textures.has("default")) textures.add("particle", textures.get("default"));
        }
        StandardModelParameters params = StandardModelParameters.parse(json, ctx);
        if (GsonHelper.getAsString(json, "loader", "").endsWith(":soyuz_rocket_loader")) {
            // Das Netz steht nicht in der JSON. In der Welt zeichnet der SoyuzRocketRenderer, deshalb wie bei Türen nur fürs Item.
            return new Model(params, new BerDrawnGeometry(new NMeshGeometry(new NMeshGeometry.Settings(
                    NMeshPartRegistry.SOYUZ_MESH, true, true, true, true, -1, null, null)), true));
        }
        if (!json.has("model")) {
            return new Model(params, BerDrawnGeometry.wrap(GsonHelper.getAsString(json, "loader", ""), ownMeshParts(json)));
        }
        Identifier model = Identifier.tryParse(GsonHelper.getAsString(json, "model"));
        if (model == null) throw new JsonParseException("hbm_m: ungültiger 'model'-Pfad");
        Identifier texture = json.has("texture") && !json.get("texture").isJsonNull()
                ? Identifier.tryParse(GsonHelper.getAsString(json, "texture")) : null;
        List<String> parts = null;
        if (json.has("parts") && json.get("parts").isJsonArray()) {
            parts = new ArrayList<>();
            for (JsonElement e : json.getAsJsonArray("parts")) parts.add(e.getAsString());
            // Tür-JSONs listen alle Teile auf; für statische Geometrie zählt das als „alles".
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
        return new Model(params, BerDrawnGeometry.wrap(GsonHelper.getAsString(json, "loader", ""), new NMeshGeometry(settings)));
    }

    /** {@code "parts": {"Body": {"model": "...", "texture": "..."}}}: jedes Bauteil ist ein eigenes Mesh mit eigener Textur. */
    private static UnbakedGeometry ownMeshParts(JsonObject json) {
        if (!json.has("parts") || !json.get("parts").isJsonObject()) return UnbakedGeometry.EMPTY;
        List<NMeshGeometry> meshes = new ArrayList<>();
        for (var e : json.getAsJsonObject("parts").entrySet()) {
            if (!e.getValue().isJsonObject()) continue;
            JsonObject part = e.getValue().getAsJsonObject();
            Identifier model = part.has("model") ? Identifier.tryParse(GsonHelper.getAsString(part, "model")) : null;
            if (model == null) continue;
            Identifier texture = part.has("texture") ? Identifier.tryParse(GsonHelper.getAsString(part, "texture")) : null;
            meshes.add(new NMeshGeometry(new NMeshGeometry.Settings(model,
                    GsonHelper.getAsBoolean(json, "flip_v", true),
                    GsonHelper.getAsBoolean(json, "shade_quads", true),
                    GsonHelper.getAsBoolean(json, "automatic_culling", true),
                    GsonHelper.getAsBoolean(json, "emissive_ambient", true),
                    GsonHelper.getAsInt(json, "tint_index", -1),
                    texture, null)));
        }
        return meshes.isEmpty() ? UnbakedGeometry.EMPTY : new NMeshGeometry.Composite(meshes);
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
