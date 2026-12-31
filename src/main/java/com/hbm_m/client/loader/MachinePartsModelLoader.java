package com.hbm_m.client.loader;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.hbm_m.client.model.ConfiguredMultipartBakedModel;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.platform.LoaderHooks;
import com.mojang.math.Transformation;

import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;

import net.minecraftforge.client.model.geometry.IGeometryBakingContext;
import net.minecraftforge.client.model.obj.ObjModel;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
/**
 * Unified loader for machine OBJ/NMesh models ({@code "loader": "hbm_m:machine_parts_loader"}).
 *
 * <p>When {@code "parts"} is omitted, all root OBJ groups are auto-discovered and baked as parts
 * accessible via {@code AbstractMultipartBakedModel.getPart}. When {@code "parts"} maps part names
 * to {@code {"model", "texture"}} (e.g., Assembler/Press), each part is baked from its own OBJ.
 *
 * <p>Produces a {@link ConfiguredMultipartBakedModel} whose BER/item/render-type settings are
 * injected after baking by {@code MachineRenderRegistry.bindBakedModels}. Subclasses may override
 * the resulting model class.
 */
@OnlyIn(Dist.CLIENT)
public class MachinePartsModelLoader<T extends BakedModel> extends AbstractObjPartModelLoader<T> {

    @Override
    public ObjPartGeometry<T> read(JsonObject json, JsonDeserializationContext ctx) {
        if (json.has("parts") && json.get("parts").isJsonObject()) {
            JsonObject parts = GsonHelper.getAsJsonObject(json, "parts");
            // Single-OBJ mode with per-part group aliases and/or texture overrides (e.g., hot/cold variants).
            if (isGroupSpec(parts)) {
                String model = GsonHelper.getAsString(json, "model");
                ResourceLocation modelRl = ResourceLocation.tryParse(model);
                Map<String, PartSpec> specs = new LinkedHashMap<>();
                for (var entry : parts.entrySet()) {
                    JsonObject partJson = entry.getValue().getAsJsonObject();
                    String group = GsonHelper.getAsString(partJson, "group", entry.getKey());
                    String texture = GsonHelper.getAsString(partJson, "texture", null);
                    specs.put(entry.getKey(), new PartSpec(group,
                            texture != null ? ResourceLocation.tryParse(texture) : null));
                }
                boolean smoothShade = GsonHelper.getAsBoolean(json, "smooth_shade", false);
                @Nullable Boolean aoOverride = json.has("ao") ? GsonHelper.getAsBoolean(json, "ao") : null;
                return new ObjPartGeometry<>(modelRl, specs.keySet(), flipV(json), this, smoothShade, aoOverride, specs);
            }
            return new MultiObjGeometry<>(parsePartDefs(json), flipV(json), this::createMultiObjModel);
        }
        // Single OBJ, all root groups auto-discovered (base loader flow).
        return super.read(json, ctx);
    }

    private static boolean isGroupSpec(JsonObject parts) {
        for (var entry : parts.entrySet()) {
            if (!entry.getValue().isJsonObject()) return false;
            JsonObject partJson = entry.getValue().getAsJsonObject();
            if (partJson.has("model")) return false;
        }
        return true;
    }

    @Override
    protected Set<String> getPartNames(JsonObject json) {
        // Auto mode: empty set causes base loader to discover all root OBJ groups.
        return Set.of();
    }

    @Override
    @SuppressWarnings("unchecked")
    protected final T createBakedModel(HashMap<String, BakedModel> bakedParts,
                                       ItemTransforms transforms,
                                       ResourceLocation modelLocation) {
        return (T) createConfiguredModel(bakedParts, transforms, modelLocation);
    }

    /** Default model factory for multi-OBJ mode; subclasses may override. */
    @SuppressWarnings("unchecked")
    protected T createMultiObjModel(HashMap<String, BakedModel> bakedParts,
                                    ItemTransforms transforms,
                                    ResourceLocation modelLocation) {
        return (T) new ConfiguredMultipartBakedModel(bakedParts, transforms, modelLocation.getPath());
    }

    private ConfiguredMultipartBakedModel createConfiguredModel(HashMap<String, BakedModel> bakedParts,
                                                                ItemTransforms transforms,
                                                                ResourceLocation modelLocation) {
        return new ConfiguredMultipartBakedModel(bakedParts, transforms, modelLocation.getPath());
    }

    private static boolean flipV(JsonObject json) {
        return GsonHelper.getAsBoolean(json, "flip_v", true);
    }

    private static Map<String, PartDef> parsePartDefs(JsonObject json) {
        JsonObject parts = GsonHelper.getAsJsonObject(json, "parts");
        Map<String, PartDef> partDefs = new LinkedHashMap<>();
        for (var entry : parts.entrySet()) {
            JsonObject partJson = entry.getValue().getAsJsonObject();
            String model = GsonHelper.getAsString(partJson, "model");
            String texture = GsonHelper.getAsString(partJson, "texture");
            partDefs.put(entry.getKey(), new PartDef(ResourceLocation.tryParse(model), ResourceLocation.tryParse(texture)));
        }
        return partDefs;
    }

    /** Factory creating the final baked model from baked parts (used by subclasses like Press). */
    @FunctionalInterface
    public interface PartModelFactory<T extends BakedModel> {
        T create(HashMap<String, BakedModel> bakedParts, ItemTransforms transforms, ResourceLocation modelLocation);
    }

    /** @param texture per-part texture override, or {@code null} to resolve materials from MTL/JSON context */
    protected record PartDef(ResourceLocation model, @Nullable ResourceLocation texture) {}

    /**
     * Multi-OBJ mode where each part references its own OBJ and texture (e.g., Assembler/Press).
     */
    protected static final class MultiObjGeometry<T extends BakedModel> extends ObjPartGeometry<T> {
        private final Map<String, PartDef> partDefs;
        private final boolean flipV;
        private final PartModelFactory<T> factory;

        public MultiObjGeometry(Map<String, PartDef> partDefs, boolean flipV, PartModelFactory<T> factory) {
            super(ResourceLocation.fromNamespaceAndPath("hbm_m", "multi_obj_parts"),
                  partDefs.keySet(), flipV, null);
            this.partDefs = partDefs;
            this.flipV = flipV;
            this.factory = factory;
        }

        //? if < 1.21.1 {
        @Override
        public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> spriteGetter, ModelState modelState, ItemOverrides overrides, ResourceLocation modelLocation) {
            return doBake(context, baker, spriteGetter, modelState, overrides, modelLocation);
        }
        //?} else {
        /*@Override
        public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> spriteGetter, ModelState modelState, ItemOverrides overrides) {
            ResourceLocation modelLocation = ResourceLocation.parse(context.getModelName());
            return doBake(context, baker, spriteGetter, modelState, overrides, modelLocation);
        }
        *///?}

        private BakedModel doBake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> spriteGetter, ModelState modelState, ItemOverrides overrides, ResourceLocation modelName) {
            HashMap<String, BakedModel> bakedParts = new HashMap<>();
            ModelState identityState = createIdentityState();

            for (var entry : partDefs.entrySet()) {
                String partName = entry.getKey();
                PartDef def = entry.getValue();
                try {
                    IGeometryBakingContext partContext = def.texture() != null
                            ? new PartTextureContext(context, def.texture())
                            : context;
                    // nmesh-first: bake directly from .nmesh if available (full-model bake, not per-part slices).
                    com.hbm_m.client.model.nmesh.NMeshData nmesh =
                            com.hbm_m.client.model.nmesh.NMeshLoader.load(def.model());
                    if (nmesh != null) {
                        java.util.List<com.hbm_m.client.model.nmesh.NMeshPartBakedModel.BoundSubMesh> bound =
                                new java.util.ArrayList<>(nmesh.subMeshes().size());
                        for (com.hbm_m.client.model.nmesh.NMeshData.SubMesh sm : nmesh.subMeshes()) {
                            Material mat = partContext.getMaterial(sm.materialName);
                            TextureAtlasSprite sprite = mat != null ? spriteGetter.apply(mat) : null;
                            bound.add(new com.hbm_m.client.model.nmesh.NMeshPartBakedModel.BoundSubMesh(sm, sprite));
                        }
                        BakedModel baked = new com.hbm_m.client.model.nmesh.NMeshPartBakedModel(
                                bound, flipV, partContext.getRootTransform(), partContext.getTransforms());
                        bakedParts.put(partName, baked);
                        continue;
                    }
                    ObjModel objModel = LoaderHooks.loadObjModel(def.model(), flipV);
                    BakedModel baked = LoaderHooks.bakeObjModel(objModel, partContext, baker, spriteGetter, identityState, overrides, modelName);
                    bakedParts.put(partName, baked);
                } catch (Exception e) {
                    MainRegistry.LOGGER.error("MachinePartsModelLoader: Failed to bake part '{}' of {}", partName, modelName, e);
                }
            }

            return factory.create(bakedParts, context.getTransforms(), modelName);
        }

        private ModelState createIdentityState() {
            return new ModelState() {
                @Override
                public @NotNull Transformation getRotation() {
                    return Transformation.identity();
                }
            };
        }
    }

    /**
     * Baking context that overrides all materials of a part with a single texture.
     */
    private static final class PartTextureContext implements IGeometryBakingContext {
        private final IGeometryBakingContext parent;
        private final ResourceLocation overrideTexture;

        PartTextureContext(IGeometryBakingContext parent, ResourceLocation texture) {
            this.parent = parent;
            this.overrideTexture = texture;
        }

        @Override public String getModelName() { return parent.getModelName(); }
        @Override public boolean isGui3d() { return parent.isGui3d(); }
        @Override public boolean useBlockLight() { return parent.useBlockLight(); }
        @Override public boolean useAmbientOcclusion() { return parent.useAmbientOcclusion(); }
        @Override public ItemTransforms getTransforms() { return parent.getTransforms(); }
        @Override public Transformation getRootTransform() { return parent.getRootTransform(); }
        @Override public ResourceLocation getRenderTypeHint() { return parent.getRenderTypeHint(); }
        @Override public boolean isComponentVisible(String component, boolean fallback) { return true; }
        @Override public boolean hasMaterial(String name) { return true; }
        @Override public Material getMaterial(String name) {
            return new Material(TextureAtlas.LOCATION_BLOCKS, overrideTexture);
        }
    }
}
