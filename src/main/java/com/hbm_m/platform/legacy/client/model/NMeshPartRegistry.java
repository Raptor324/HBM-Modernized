package com.hbm_m.platform.legacy.client.model;

import java.io.Reader;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hbm_m.client.model.nmesh.NMeshData;
import com.hbm_m.client.model.nmesh.NMeshLoader;
import com.hbm_m.client.model.nmesh.NMeshPartBakedModel;
import com.hbm_m.main.MainRegistry;
import com.mojang.math.Transformation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * [26.x] NMesh-Teile-Registry: liefert den Nucleus-Renderern ihre Modellteile.
 *
 * <p>Auf den alten Versionen holten die Renderer die Teile aus den gebackenen BakedModels
 * ({@code getBlockModel(state)} / {@code ModelManager.getModel(id)}). Auf 26.x gibt es diese Modelle
 * nicht mehr; Stonecutter leitet die Aufrufe hierher um. Gebaut wird lazy pro Modell-JSON:
 * Modell-JSON (inkl. {@code parent}-Kette) → {@link NMeshData} → ein {@link NMeshPartBakedModel}
 * pro Teil, Sprites aus dem Block-Atlas. Die Teile werden wie in {@code AbstractObjPartModelLoader}
 * ohne Blockstate-Rotation gebacken (die Ausrichtung übernimmt der BER).
 */
public final class NMeshPartRegistry {

    private static final String BASE = "Base";
    private static final Map<ResourceLocation, BakedModel> MODELS = new ConcurrentHashMap<>();
    private static final Map<Block, ResourceLocation> BLOCK_MODEL_IDS = new ConcurrentHashMap<>();

    static {
        // Sprites hängen am Block-Atlas: bei jedem Cache-Invalidate (Ressourcen-Reload) neu bauen.
        com.hbm_m.client.render.cache.RenderCacheManager.register(reason -> clear());
    }

    private NMeshPartRegistry() {}

    /** Ressourcen-Reload / Atlas-Neuaufbau. */
    public static void clear() {
        MODELS.clear();
        BLOCK_MODEL_IDS.clear();
    }

    /** Ersatz für {@code getBlockRenderer().getBlockModel(state)}. */
    public static BakedModel blockModel(BlockState state) {
        ResourceLocation id = BLOCK_MODEL_IDS.computeIfAbsent(state.getBlock(), NMeshPartRegistry::findBlockModelId);
        return model(id);
    }

    /** Ersatz für {@code ModelManager.getModel(...)}: {@code ns:block/x}, {@code ns:item/x} usw. */
    public static BakedModel model(ResourceLocation modelId) {
        return MODELS.computeIfAbsent(modelId, NMeshPartRegistry::build);
    }

    // ------------------------------------------------------------------ Blockstate → Modell-ID

    private static ResourceLocation findBlockModelId(Block block) {
        ResourceLocation key = BuiltInRegistries.BLOCK.getKey(block);
        ResourceLocation fallback = ResourceLocation.fromNamespaceAndPath(key.getNamespace(), "block/" + key.getPath());
        JsonObject bs = readJson(ResourceLocation.fromNamespaceAndPath(key.getNamespace(), "blockstates/" + key.getPath() + ".json"));
        if (bs == null) return fallback;
        String model = firstModel(bs);
        return model != null ? ResourceLocation.parse(model) : fallback;
    }

    private static @Nullable String firstModel(JsonElement e) {
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            if (o.has("model") && o.get("model").isJsonPrimitive()) return o.get("model").getAsString();
            for (var entry : o.entrySet()) {
                String m = firstModel(entry.getValue());
                if (m != null) return m;
            }
        } else if (e.isJsonArray()) {
            for (JsonElement c : e.getAsJsonArray()) {
                String m = firstModel(c);
                if (m != null) return m;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ Bau

    private record ModelJson(String loader, @Nullable ResourceLocation mesh, Map<String, String> textures, boolean flipV,
                             Transformation root, @Nullable JsonElement parts) {}

    private static BakedModel build(ResourceLocation modelId) {
        try {
            ModelJson json = resolve(modelId);
            if (json == null || json.mesh() == null) return buildFlatItem(modelId);
            NMeshData data = NMeshLoader.load(json.mesh());
            if (data == null) {
                MainRegistry.LOGGER.warn("[26.x] NMeshPartRegistry: kein Mesh {} für {}", json.mesh(), modelId);
                return BakedModel.EMPTY;
            }
            Map<String, BakedModel> parts = bakeParts(data, json);
            AbstractMultipartBakedModel model = create(json.loader(), modelId, parts);
            TextureAtlasSprite particle = sprite(json.textures(), "particle");
            if (particle != null) model.setParticleIcon(particle);
            return model;
        } catch (Exception e) {
            MainRegistry.LOGGER.error("[26.x] NMeshPartRegistry: {} konnte nicht gebaut werden", modelId, e);
            return BakedModel.EMPTY;
        }
    }

    // ------------------------------------------------------------------ Flache Item-Modelle

    /**
     * Ersatz für die alten Client-Item-JSONs ({@code parent: item/generated}, {@code layer0..N}), z. B. das
     * Icon-Modell des B92 ({@code LoaderHooks.getItemModel}). Geometrie wie beim Vanilla-ItemModelGenerator:
     * pro Layer Front/Back bei {@code z = 15.5 - i} (Blockteile 0..16) plus die vier 0.5 dicken Ränder.
     */
    private static BakedModel buildFlatItem(ResourceLocation modelId) {
        Map<String, String> textures = new HashMap<>();
        JsonObject display = null;
        boolean generated = false;
        ResourceLocation cur = modelId;
        for (int depth = 0; cur != null && depth < 16; depth++) {
            JsonObject o = readJson(ResourceLocation.fromNamespaceAndPath(cur.getNamespace(), "models/" + cur.getPath() + ".json"));
            if (o == null) break;
            if (o.has("elements") && o.get("elements").isJsonArray() && !o.getAsJsonArray("elements").isEmpty()) {
                return BakedModel.EMPTY;
            }
            if (o.has("textures") && o.get("textures").isJsonObject()) {
                for (var e : o.getAsJsonObject("textures").entrySet()) textures.putIfAbsent(e.getKey(), e.getValue().getAsString());
            }
            if (display == null && o.has("display") && o.get("display").isJsonObject()) display = o.getAsJsonObject("display");
            if (!o.has("parent")) break;
            String parent = o.get("parent").getAsString();
            generated |= parent.endsWith(":item/generated") || parent.endsWith(":builtin/generated");
            cur = ResourceLocation.tryParse(parent);
        }
        if (!generated) return BakedModel.EMPTY;

        List<TextureAtlasSprite> layers = new ArrayList<>();
        for (int i = 0; ; i++) {
            TextureAtlasSprite s = itemSprite(textures, "layer" + i);
            if (s == null) break;
            layers.add(s);
        }
        if (layers.isEmpty()) return BakedModel.EMPTY;
        return new FlatItemModel(FlatItemModel.bake(layers), display != null ? parseDisplay(display) : ItemTransforms.NO_TRANSFORMS,
                layers.get(0));
    }

    /** Item-Texturen liegen seit 1.21.11 im eigenen Atlas ({@code AtlasIds.ITEMS}); Fallback Block-Atlas. */
    private static @Nullable TextureAtlasSprite itemSprite(Map<String, String> tex, String key) {
        String v = tex.get(key);
        for (int guard = 0; v != null && v.startsWith("#") && guard < 8; guard++) v = tex.get(v.substring(1));
        if (v == null || v.startsWith("#")) return null;
        ResourceLocation id = ResourceLocation.tryParse(v);
        if (id == null) return null;
        try {
            TextureAtlasSprite s = Minecraft.getInstance().getModelManager().getAtlas(AtlasIds.ITEMS).getSprite(id);
            if (s != null && !s.contents().name().equals(MissingTextureAtlasSprite.getLocation())) return s;
        } catch (RuntimeException ignored) {
        }
        return atlasSprite(id);
    }

    /** {@code display} wie {@code ItemTransforms.Deserializer}: Translation ×1/16, geklemmt ±5; Scale geklemmt ±4. */
    private static ItemTransforms parseDisplay(JsonObject display) {
        Map<ItemDisplayContext, ItemTransform> t = new EnumMap<>(ItemDisplayContext.class);
        for (ItemDisplayContext type : ItemDisplayContext.values()) {
            if (type.isModded()) continue;
            JsonElement e = display.get(type.getSerializedName());
            if (e == null || !e.isJsonObject()) continue;
            JsonObject o = e.getAsJsonObject();
            t.put(type, new ItemTransform(vec(o.get("rotation"), 0f), scaledClamped(vec(o.get("translation"), 0f), 0.0625f, 5f),
                    scaledClamped(vec(o.get("scale"), 1f), 1f, 4f), vec(o.get("right_rotation"), 0f)));
        }
        ItemTransform none = ItemTransform.NO_TRANSFORM;
        return new ItemTransforms(
                t.getOrDefault(ItemDisplayContext.THIRD_PERSON_LEFT_HAND, none),
                t.getOrDefault(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, none),
                t.getOrDefault(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, none),
                t.getOrDefault(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, none),
                t.getOrDefault(ItemDisplayContext.HEAD, none),
                t.getOrDefault(ItemDisplayContext.GUI, none),
                t.getOrDefault(ItemDisplayContext.GROUND, none),
                t.getOrDefault(ItemDisplayContext.FIXED, none),
                t.getOrDefault(ItemDisplayContext.ON_SHELF, none));
    }

    private static Vector3f scaledClamped(Vector3f v, float factor, float limit) {
        return new Vector3f(Mth.clamp(v.x * factor, -limit, limit), Mth.clamp(v.y * factor, -limit, limit),
                Mth.clamp(v.z * factor, -limit, limit));
    }

    /** Flaches {@code item/generated}-Modell: Front/Back-Quads pro Layer und die {@code display}-Transformationen. */
    private record FlatItemModel(List<BakedQuad> quads, ItemTransforms transforms, TextureAtlasSprite particle) implements BakedModel {

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
            return side == null ? quads : List.of();
        }

        @Override
        public boolean isGui3d() { return false; }

        @Override
        public ItemTransforms getTransforms() { return transforms; }

        @Override
        public TextureAtlasSprite getParticleIcon() { return particle; }

        /** Blockraum 0..1; Ecken gegen den Uhrzeigersinn zur Flächennormale (wie Vanille-Blockflächen). */
        static List<BakedQuad> bake(List<TextureAtlasSprite> layers) {
            List<BakedQuad> out = new ArrayList<>();
            for (int i = 0; i < layers.size(); i++) {
                TextureAtlasSprite s = layers.get(i);
                float zc = (15.5f - i) / 16f, z0 = (15f - i) / 16f, z1 = (16f - i) / 16f;
                float u0 = s.getU0(), v0 = s.getV0(), u1 = s.getU1(), v1 = s.getV1();
                // {x, y, z, u, v}; V wächst nach unten wie im Sprite.
                out.add(quad(s, Direction.SOUTH, new float[][] {{0, 0, zc, u0, v1}, {1, 0, zc, u1, v1}, {1, 1, zc, u1, v0}, {0, 1, zc, u0, v0}}));
                out.add(quad(s, Direction.NORTH, new float[][] {{1, 0, zc, u0, v1}, {0, 0, zc, u1, v1}, {0, 1, zc, u1, v0}, {1, 1, zc, u0, v0}}));
                out.add(quad(s, Direction.WEST, new float[][] {{0, 0, z0, u0, v1}, {0, 0, z1, u0, v1}, {0, 1, z1, u0, v0}, {0, 1, z0, u0, v0}}));
                out.add(quad(s, Direction.EAST, new float[][] {{1, 0, z1, u0, v1}, {1, 0, z0, u0, v1}, {1, 1, z0, u0, v0}, {1, 1, z1, u0, v0}}));
                out.add(quad(s, Direction.UP, new float[][] {{0, 1, z1, u0, v0}, {1, 1, z1, u1, v0}, {1, 1, z0, u1, v0}, {0, 1, z0, u0, v0}}));
                out.add(quad(s, Direction.DOWN, new float[][] {{0, 0, z0, u0, v1}, {1, 0, z0, u1, v1}, {1, 0, z1, u1, v1}, {0, 0, z1, u0, v1}}));
            }
            return List.copyOf(out);
        }

        private static BakedQuad quad(TextureAtlasSprite s, Direction dir, float[][] c) {
            int[] data = new int[4 * LegacyQuads.STRIDE];
            int normal = NMeshData.SubMesh.packNormal(dir.getStepX(), dir.getStepY(), dir.getStepZ());
            for (int v = 0; v < 4; v++) {
                int o = v * LegacyQuads.STRIDE;
                data[o] = Float.floatToRawIntBits(c[v][0]);
                data[o + 1] = Float.floatToRawIntBits(c[v][1]);
                data[o + 2] = Float.floatToRawIntBits(c[v][2]);
                data[o + 3] = 0xFFFFFFFF;
                data[o + 4] = Float.floatToRawIntBits(c[v][3]);
                data[o + 5] = Float.floatToRawIntBits(c[v][4]);
                data[o + 6] = 0;
                data[o + 7] = normal;
            }
            return LegacyQuads.of(data, -1, dir, s, false);
        }
    }

    private static AbstractMultipartBakedModel create(String loader, ResourceLocation id, Map<String, BakedModel> parts) {
        ItemTransforms t = ItemTransforms.NO_TRANSFORMS;
        if (loader.endsWith(":door")) return new DoorBakedModel(id, parts, t);
        if (loader.endsWith(":missile_loader")) return new MissileBakedModel(id, parts, t);
        if (loader.endsWith(":soyuz_rocket_loader")) return new SoyuzRocketBakedModel(id, parts, t);
        if (loader.contains(":weapon_")) return new WeaponMultipartBakedModel(id, parts, t);
        return new ConfiguredMultipartBakedModel(id, parts, t);
    }

    private static Map<String, BakedModel> bakeParts(NMeshData data, ModelJson json) {
        // Teilname → (OBJ-Gruppe, optionale Textur)
        Map<String, String[]> specs = new LinkedHashMap<>();
        JsonElement p = json.parts();
        if (p != null && p.isJsonObject()) {
            for (var e : p.getAsJsonObject().entrySet()) {
                JsonObject s = e.getValue().isJsonObject() ? e.getValue().getAsJsonObject() : new JsonObject();
                specs.put(e.getKey(), new String[] {
                        s.has("group") ? s.get("group").getAsString() : e.getKey(),
                        s.has("texture") ? s.get("texture").getAsString() : null });
            }
        } else {
            Set<String> names = new LinkedHashSet<>();
            if (p != null && p.isJsonArray()) for (JsonElement e : p.getAsJsonArray()) names.add(e.getAsString());
            if (names.isEmpty()) names.addAll(data.getRootComponentNames());
            for (String n : names) specs.put(n, new String[] { n, null });
        }

        Map<String, BakedModel> out = new HashMap<>();
        for (var e : specs.entrySet()) {
            String name = e.getKey();
            if (out.containsKey(name)) continue;
            NMeshPartBakedModel baked = bakePart(data, json, name, e.getValue()[0], e.getValue()[1]);
            out.put(name, baked);
            // Objekt/Gruppe als Alias (wie im alten Loader)
            for (NMeshData.SubMesh sm : data.subMeshes()) {
                if (sm.objectName.isEmpty() || sm.groupName.isEmpty() || sm.objectName.equals(sm.groupName)) continue;
                if (name.equals(sm.objectName)) out.putIfAbsent(sm.groupName, baked);
                else if (name.equals(sm.groupName)) out.putIfAbsent(sm.objectName, baked);
            }
        }
        if (!out.containsKey(BASE)) {
            for (var e : out.entrySet()) {
                if (e.getKey().equalsIgnoreCase(BASE)) {
                    out.put(BASE, e.getValue());
                    break;
                }
            }
        }
        return out;
    }

    private static NMeshPartBakedModel bakePart(NMeshData data, ModelJson json, String part, String group,
                                                @Nullable String textureOverride) {
        List<NMeshData.SubMesh> subs = data.getSubMeshesForPart(group);
        List<NMeshPartBakedModel.BoundSubMesh> bound = new ArrayList<>(subs.size());
        TextureAtlasSprite override = textureOverride != null ? atlasSprite(ResourceLocation.parse(textureOverride)) : null;
        for (NMeshData.SubMesh sm : subs) {
            TextureAtlasSprite sprite = override != null ? override : partSprite(json.textures(), part, sm.materialName);
            bound.add(new NMeshPartBakedModel.BoundSubMesh(sm, sprite));
        }
        return new NMeshPartBakedModel(bound, json.flipV(), json.root(), ItemTransforms.NO_TRANSFORMS);
    }

    /** Gleiche Reihenfolge wie {@code SinglePartBakingContext#getMaterial} der alten Loader. */
    private static @Nullable TextureAtlasSprite partSprite(Map<String, String> tex, String part, String material) {
        String lower = part.toLowerCase(Locale.ROOT);
        List<String> keys = new ArrayList<>();
        if (part.equalsIgnoreCase("Label")) keys.add("label");
        else if (part.equalsIgnoreCase("Frame") || part.equalsIgnoreCase("Door")) { keys.add("default"); keys.add(lower); }
        else { keys.add(lower); keys.add("default"); }
        keys.add(material);
        keys.add(part);
        keys.add("particle");
        for (String k : keys) {
            TextureAtlasSprite s = sprite(tex, k);
            if (s != null) return s;
        }
        return null;
    }

    private static @Nullable TextureAtlasSprite sprite(Map<String, String> tex, String key) {
        String v = tex.get(key);
        for (int guard = 0; v != null && v.startsWith("#") && guard < 8; guard++) v = tex.get(v.substring(1));
        if (v == null || v.startsWith("#")) return null;
        ResourceLocation id = ResourceLocation.tryParse(v);
        return id != null ? atlasSprite(id) : null;
    }

    private static @Nullable TextureAtlasSprite atlasSprite(ResourceLocation id) {
        try {
            TextureAtlas atlas = Minecraft.getInstance().getModelManager().getAtlas(AtlasIds.BLOCKS);
            return atlas.getSprite(id);
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ JSON

    private static @Nullable ModelJson resolve(ResourceLocation modelId) {
        String loader = "";
        ResourceLocation mesh = null;
        Map<String, String> textures = new HashMap<>();
        Boolean flipV = null;
        Transformation root = null;
        JsonElement parts = null;
        ResourceLocation cur = modelId;
        for (int depth = 0; cur != null && depth < 16; depth++) {
            JsonObject o = readJson(ResourceLocation.fromNamespaceAndPath(cur.getNamespace(), "models/" + cur.getPath() + ".json"));
            if (o == null) break;
            if (loader.isEmpty() && o.has("loader")) loader = o.get("loader").getAsString();
            if (mesh == null && o.has("model")) mesh = ResourceLocation.tryParse(o.get("model").getAsString());
            if (flipV == null && o.has("flip_v")) flipV = o.get("flip_v").getAsBoolean();
            if (root == null && o.has("transform") && o.get("transform").isJsonObject()) root = parseTransform(o.getAsJsonObject("transform"));
            if (parts == null && o.has("parts")) parts = o.get("parts");
            if (o.has("textures") && o.get("textures").isJsonObject()) {
                for (var e : o.getAsJsonObject("textures").entrySet()) textures.putIfAbsent(e.getKey(), e.getValue().getAsString());
            }
            cur = o.has("parent") ? ResourceLocation.tryParse(o.get("parent").getAsString()) : null;
        }
        if (mesh == null && loader.isEmpty()) return null;
        return new ModelJson(loader, mesh, textures, flipV == null || flipV,
                root != null ? root : Transformation.identity(), parts);
    }

    private static Transformation parseTransform(JsonObject t) {
        Vector3f translation = vec(t.get("translation"), 0f);
        Vector3f scale = vec(t.get("scale"), 1f);
        Quaternionf rot = new Quaternionf();
        JsonElement r = t.get("rotation");
        if (r != null && r.isJsonArray() && r.getAsJsonArray().size() == 3) {
            Vector3f d = vec(r, 0f);
            rot.rotationXYZ((float) Math.toRadians(d.x), (float) Math.toRadians(d.y), (float) Math.toRadians(d.z));
        } else if (r != null && r.isJsonArray() && r.getAsJsonArray().size() == 4) {
            JsonArray a = r.getAsJsonArray();
            rot.set(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat(), a.get(3).getAsFloat());
        }
        return new Transformation(translation, rot, scale, null);
    }

    private static Vector3f vec(@Nullable JsonElement e, float def) {
        if (e == null) return new Vector3f(def);
        if (e.isJsonPrimitive()) return new Vector3f(e.getAsFloat());
        JsonArray a = e.getAsJsonArray();
        return new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
    }

    private static @Nullable JsonObject readJson(ResourceLocation location) {
        ResourceManager rm = Minecraft.getInstance().getResourceManager();
        Resource res = rm.getResource(location).orElse(null);
        if (res == null) return null;
        try (Reader r = res.openAsReader()) {
            return JsonParser.parseReader(r).getAsJsonObject();
        } catch (Exception e) {
            return null;
        }
    }
}
