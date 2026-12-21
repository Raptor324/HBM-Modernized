package com.hbm_m.client.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import com.hbm_m.client.model.variant.DoorModelProperties;
import com.hbm_m.client.model.variant.DoorModelRegistry;
import com.hbm_m.client.model.variant.DoorModelType;
import com.hbm_m.client.model.variant.DoorSkin;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.renderer.RenderType;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import com.hbm_m.block.decorations.DoorBlock;
import com.hbm_m.block.entity.doors.DoorDecl;
import com.hbm_m.block.entity.doors.DoorDeclRegistry;
import com.hbm_m.client.model.variant.DoorModelSelection;
import com.hbm_m.client.render.shader.ShaderCompatibilityDetector;
import com.hbm_m.util.MultipartFacingTransforms;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.data.ModelData;

public class DoorBakedModel extends AbstractMultipartBakedModel implements AbstractMultipartBakedModel.PartNamesProvider {
    
    private final String[] cachedPartNames;
    private final ResourceLocation doorId;

    // Must remain accessible on Fabric (outside Forge-only blocks).
    private static final String[] STATIC_PART_NAMES = {"frame", "Frame", "DoorFrame", "Base", "base"};
    
    // Item-render quad cache
    private List<BakedQuad> cachedItemQuads;
    private boolean itemQuadsCached = false;
    // Skin index cached in cachedItemQuads (cycles once per second)
    private int cachedItemSkinIndex = -1;
    
    public DoorBakedModel(Map<String, BakedModel> parts, ItemTransforms transforms, ResourceLocation doorId) {
        super(parts, transforms);
        this.doorId = doorId;

        // Cache part names from JSON
        this.cachedPartNames = parts.keySet().toArray(new String[0]);
    }

    /**
     * Lazy geometry identity token: canonical instance of the first part (unwrapping
     * {@link com.hbm_m.client.loader.RemappedPartModel}). Identical across all texture skins
     * sharing the same mesh, used as a VBO cache discriminator.
     */
    public Object geometryToken() {
        Object t = geometryToken;
        if (t == null) {
            for (BakedModel p : parts.values()) {
                t = (p instanceof com.hbm_m.client.loader.RemappedPartModel r) ? r.canonical() : p;
                break;
            }
            t = (t != null) ? t : this;
            geometryToken = t;
        }
        return t;
    }

    private Object geometryToken;

    
    @Override
    public String[] getPartNames() {
        return cachedPartNames;
    }
    
    public Map<String, BakedModel> getParts() {
        return parts;
    }
    
    @Override
    protected boolean shouldSkipWorldRendering(@Nullable BlockState state) {
        // World geometry is always rendered by BER/VBO.
        return state != null;
    }
    
    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
        return getQuads(state, side, rand, ModelData.EMPTY, null);
    }
    
    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side,
                                     RandomSource rand, ModelData modelData, 
                                     @Nullable net.minecraft.client.renderer.RenderType renderType) {
        // Item render (GUI, hand, dropped item): state == null
        if (state == null) {
            return getItemQuads(side, rand, modelData, renderType);
        }
        
        // World render: return empty so chunk baking does not duplicate BER/VBO geometry.
        return Collections.emptyList();
    }
    
    private List<BakedQuad> getItemQuads(@Nullable Direction side, RandomSource rand,
                                          ModelData modelData,
                                          @Nullable net.minecraft.client.renderer.RenderType renderType) {
        if (side != null) {
            return Collections.emptyList();
        }
        int skinIndex = getCyclingSkinIndex();
        if (!itemQuadsCached || cachedItemSkinIndex != skinIndex) {
            buildItemQuads(rand, modelData, renderType, skinIndex);
            cachedItemSkinIndex = skinIndex;
            itemQuadsCached = true;
        }
        
        return cachedItemQuads;
    }
    
    private void buildItemQuads(RandomSource rand, ModelData modelData,
                                 @Nullable net.minecraft.client.renderer.RenderType renderType, int skinIndex) {
        List<BakedQuad> allQuads = new ArrayList<>();

        // DAE skins (and other non-DoorBakedModel variants) have no parts map; fetch directly from registry.
        BakedModel direct = resolveDirectItemModel(skinIndex);
        if (direct != null) {
            for (Direction dir : Direction.values()) {
                allQuads.addAll(direct.getQuads(null, dir, rand, modelData, renderType));
            }
            allQuads.addAll(direct.getQuads(null, null, rand, modelData, renderType));
            // BakedQuads from getQuads carry no display transform; bake the delta between DoorGUI and SkinGUI:
            // DoorGUI * T(-0.5) * B = SkinGUI * T(-0.5) => B = T(0.5) * DoorGUI^-1 * SkinGUI * T(-0.5)
            java.util.List<BakedQuad> transformed = applyGuiTransform(allQuads, direct);
            this.cachedItemQuads = transformed;
            return;
        }

        Map<String, BakedModel> partsToUse = getPartsForSkinIndex(skinIndex);
        List<String> itemRenderParts = getItemRenderPartNames();

        // 1.7.10 ItemRenderLibraryDoors parity: silo_hatch and silo_hatch_large item renders show an open hatch leaf.
        String doorType = extractDoorTypeFromPath(doorId.getPath());
        boolean isSiloHatch = "silo_hatch".equals(doorType);
        boolean isSiloHatchLarge = "silo_hatch_large".equals(doorType);

        Matrix4f siloFrameTransform = null;
        Matrix4f siloHatchTransform = null;
        if (isSiloHatch) {
            siloFrameTransform = new Matrix4f().rotateY((float) Math.toRadians(90));
            siloHatchTransform = new Matrix4f(siloFrameTransform)
                    .translate(0, 0.875f, -1.875f)
                    .rotateX((float) Math.toRadians(-120))
                    .translate(0, -0.875f, 1.875f)
                    .translate(0, 0.25f, 0);
        } else if (isSiloHatchLarge) {
            siloFrameTransform = new Matrix4f().translate(1, 0, 0).rotateY((float) Math.toRadians(90));
            siloHatchTransform = new Matrix4f(siloFrameTransform)
                    .translate(0, 0.875f, -2.875f)
                    .rotateX((float) Math.toRadians(-120))
                    .translate(0, -0.875f, 2.875f)
                    .translate(0, 0.25f, 0);
        }

        for (String partName : itemRenderParts) {
            BakedModel part = partsToUse.get(partName);
            if (part != null) {
                List<BakedQuad> partQuads = new ArrayList<>();
                for (Direction dir : Direction.values()) {
                    partQuads.addAll(part.getQuads(null, dir, rand, modelData, renderType));
                }
                partQuads.addAll(part.getQuads(null, null, rand, modelData, renderType));

                if (isSiloHatch || isSiloHatchLarge) {
                    Matrix4f transform = "Hatch".equalsIgnoreCase(partName) ? siloHatchTransform : siloFrameTransform;
                    if (transform != null) {
                        partQuads = ModelHelper.transformQuadsByMatrix(partQuads, transform);
                    }
                }

                allQuads.addAll(partQuads);
            }
        }

        this.cachedItemQuads = allQuads;
    }


    /**
     * Returns the baked model directly for variant {@code skinIndex} (0 = LEGACY, 1..N = MODERN skins)
     * when it is not a {@link DoorBakedModel} (e.g., DAE variants without a parts map).
     */
    @Nullable
    private BakedModel resolveDirectItemModel(int skinIndex) {
        String doorType = extractDoorTypeFromPath(doorId.getPath());
        DoorModelRegistry registry = DoorModelRegistry.getInstance();
        if (!registry.isRegistered(doorType)) return null;

        DoorModelSelection selection;
        if (skinIndex == 0) {
            selection = DoorModelSelection.legacy();
        } else {
            List<DoorSkin> skins = registry.getSkins(doorType);
            int skinIdx = skinIndex - 1;
            if (skinIdx >= skins.size()) return null;
            selection = new DoorModelSelection(DoorModelType.MODERN, skins.get(skinIdx));
        }

        ResourceLocation modelPath = registry.getModelPath(doorType, selection);
        if (modelPath == null) return null;

        //? if < 1.21.1 {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(modelPath);
        //?} else {
        /*BakedModel model = Minecraft.getInstance().getModelManager().getModel(ModelResourceLocation.standalone(modelPath));
        *///?}
        if (model == null || model == Minecraft.getInstance().getModelManager().getMissingModel()) return null;
        return (model instanceof DoorBakedModel) ? null : model;
    }

    /**
     * Re-bases the GUI display transform from {@code DoorGUI} to {@code SkinGUI}:
     * <pre>DoorGUI * T(-0.5) * B = SkinGUI * T(-0.5)  =>  B = T(0.5) * DoorGUI^-1 * SkinGUI * T(-0.5)</pre>
     * Operation order matches {@code ItemTransform.apply(false, pose)}: translate(/16), rotateXYZ, scale.
     */
    private java.util.List<BakedQuad> applyGuiTransform(java.util.List<BakedQuad> quads, BakedModel direct) {
        net.minecraft.client.renderer.block.model.ItemTransform doorGui =
                this.getTransforms().getTransform(net.minecraft.world.item.ItemDisplayContext.GUI);
        net.minecraft.client.renderer.block.model.ItemTransform skinGui =
                direct.getTransforms().getTransform(net.minecraft.world.item.ItemDisplayContext.GUI);
        boolean doorIdentity = doorGui == null || doorGui == net.minecraft.client.renderer.block.model.ItemTransform.NO_TRANSFORM;
        boolean skinIdentity = skinGui == null || skinGui == net.minecraft.client.renderer.block.model.ItemTransform.NO_TRANSFORM;
        if (doorIdentity && skinIdentity) return quads;

        org.joml.Matrix4f m = new org.joml.Matrix4f().translation(0.5f, 0.5f, 0.5f);
        if (!doorIdentity) {
            m.mul(itemTransformMatrix(doorGui).invert());
        }
        if (!skinIdentity) {
            m.mul(itemTransformMatrix(skinGui));
        }
        m.translate(-0.5f, -0.5f, -0.5f);
        return ModelHelper.transformQuadsByMatrix(quads, m);
    }

    /** Builds a matrix matching {@code ItemTransform.apply(false, pose)}. */
    private static org.joml.Matrix4f itemTransformMatrix(net.minecraft.client.renderer.block.model.ItemTransform t) {
        org.joml.Matrix4f m = new org.joml.Matrix4f();
        m.translate(t.translation.x / 16f, t.translation.y / 16f, t.translation.z / 16f);
        m.rotateXYZ((float) Math.toRadians(t.rotation.x),
                    (float) Math.toRadians(t.rotation.y),
                    (float) Math.toRadians(t.rotation.z));
        m.scale(t.scale.x, t.scale.y, t.scale.z);
        return m;
    }

    /**
     * Cycles item-render variants once per second (matching 1.7.10 {@code DoorDecl.getCyclingSkins()}).
     * Index 0 is LEGACY; indices 1..N are MODERN skins.
     */
    private int getCyclingSkinIndex() {
        String doorType = extractDoorTypeFromPath(doorId.getPath());
        int count = DoorModelRegistry.getInstance().getSkins(doorType).size() + 1; // +1 for LEGACY
        if (count <= 1) return 0;
        return (int) ((System.currentTimeMillis() % (count * 1000L)) / 1000L);
    }

    /**
     * Returns model parts for variant {@code index}: 0 = LEGACY, 1..N = MODERN skins.
     */
    private Map<String, BakedModel> getPartsForSkinIndex(int index) {
        String doorType = extractDoorTypeFromPath(doorId.getPath());
        DoorModelRegistry registry = DoorModelRegistry.getInstance();
        if (!registry.isRegistered(doorType)) return parts;

        if (index == 0) {
            ResourceLocation legacyPath = registry.getModelPath(doorType, DoorModelSelection.legacy());
            if (legacyPath == null) return parts;
            //? if < 1.21.1 {
            BakedModel legacyModel = Minecraft.getInstance().getModelManager().getModel(legacyPath);
             //?} else {
            /*BakedModel legacyModel = Minecraft.getInstance().getModelManager().getModel(ModelResourceLocation.standalone(legacyPath));
            *///?}
            if (legacyModel instanceof DoorBakedModel doorModel) {
                return doorModel.getParts();
            }
            return parts;
        }

        List<DoorSkin> skins = registry.getSkins(doorType);
        int skinIndex = index - 1;
        if (skinIndex >= skins.size()) return parts;

        ResourceLocation modelPath = registry.getModelPath(doorType,
                new DoorModelSelection(DoorModelType.MODERN, skins.get(skinIndex)));
        if (modelPath == null) return parts;

        //? if < 1.21.1 {
        BakedModel selectionModel = Minecraft.getInstance().getModelManager().getModel(modelPath);
         //?} else {
        /*BakedModel selectionModel = Minecraft.getInstance().getModelManager().getModel(ModelResourceLocation.standalone(modelPath));
        *///?}

        if (selectionModel == null || selectionModel == Minecraft.getInstance().getModelManager().getMissingModel()) {
            return parts;
        }
        if (selectionModel instanceof DoorBakedModel doorModel) {
            return doorModel.getParts();
        }
        return parts;
    }
    
    /**
     * Resolves model parts for the active {@link DoorModelSelection} in {@code modelData}.
     */
    private Map<String, BakedModel> getPartsForModelData(ModelData modelData) {
        var selection = modelData.get(DoorModelProperties.MODEL_SELECTION_PROPERTY);
        if (selection == null) return parts;

        String doorType = extractDoorTypeFromPath(doorId.getPath());
        DoorModelRegistry registry = DoorModelRegistry.getInstance();
        if (!registry.isRegistered(doorType)) return parts;

        ResourceLocation modelPath = registry.getModelPath(doorType, selection);
        if (modelPath == null) return parts;

        //? if < 1.21.1 {
        BakedModel selectionModel = Minecraft.getInstance().getModelManager().getModel(modelPath);
         //?} else {
        /*BakedModel selectionModel = Minecraft.getInstance().getModelManager().getModel(ModelResourceLocation.standalone(modelPath));
        *///?}

        if (selectionModel == null || selectionModel == Minecraft.getInstance().getModelManager().getMissingModel()) {
            return parts;
        }
        if (selectionModel instanceof DoorBakedModel doorModel) {
            return doorModel.getParts();
        }
        return parts;
    }

    /**
     * Returns quads for static frame parts only (Iris path while door is moving;
     * moving leaves are rendered by BER).
     */
    private List<BakedQuad> getStaticPartQuads(@Nullable BlockState state, @Nullable Direction side,
                                                RandomSource rand, ModelData modelData,
                                                @Nullable net.minecraft.client.renderer.RenderType renderType) {
        List<BakedQuad> result = new ArrayList<>();
        int rotationY = getRotationYForFacing(state);
        Map<String, BakedModel> partsToUse = getPartsForModelData(modelData);
        
        for (String partName : STATIC_PART_NAMES) {
            BakedModel part = partsToUse.get(partName);
            if (part == null) continue;
            List<BakedQuad> partQuads = new ArrayList<>();
            for (Direction d : Direction.values()) {
                partQuads.addAll(part.getQuads(state, d, rand, modelData, renderType));
            }
            partQuads.addAll(part.getQuads(state, null, rand, modelData, renderType));
            if (!partQuads.isEmpty()) {
                List<BakedQuad> translated = ModelHelper.translateQuads(partQuads, 0.5f, 0f, 0.5f);
                List<BakedQuad> rotated = ModelHelper.transformQuadsByFacing(translated, rotationY);
                if (side != null) {
                    for (BakedQuad q : rotated) {
                        if (q.getDirection() == side) result.add(q);
                    }
                } else {
                    result.addAll(rotated);
                }
            }
        }
        return result;
    }
    
    /**
     * Returns quads for all parts (Iris static-door path) with animated leaves transformed
     * to the open or closed pose.
     */
    private List<BakedQuad> getAllPartQuads(@Nullable BlockState state, @Nullable Direction side,
                                            RandomSource rand, ModelData modelData,
                                            @Nullable net.minecraft.client.renderer.RenderType renderType) {
        if (state == null) return Collections.emptyList();

        DoorDecl doorDecl = DoorDeclRegistry.getById(extractDoorTypeFromPath(doorId.getPath()));
        if (doorDecl == null) return Collections.emptyList();

        // OPEN: BlockState updates first; ModelData arrives via BlockEntity sync packet
        boolean isOpen = state.hasProperty(DoorBlock.OPEN) && state.getValue(DoorBlock.OPEN);
        Boolean openFromData = modelData.get(DoorModelProperties.OPEN_PROPERTY);
        if (openFromData != null) isOpen = openFromData;
        float openTicks = isOpen ? doorDecl.getOpenTime() : 0f;

        int rotationY = getRotationYForFacing(state);

        Map<String, BakedModel> partsToUse = getPartsForModelData(modelData);
        String[] partNamesToUse = partsToUse.keySet().toArray(new String[0]);

        List<BakedQuad> allQuads = new ArrayList<>();
        java.util.Map<String, Matrix4f> transformCache = new java.util.HashMap<>();
        for (String partName : partNamesToUse) {
            BakedModel part = partsToUse.get(partName);
            if (part == null) continue;

            List<BakedQuad> partQuads = new ArrayList<>();
            for (Direction d : Direction.values()) {
                partQuads.addAll(part.getQuads(state, d, rand, modelData, renderType));
            }
            partQuads.addAll(part.getQuads(state, null, rand, modelData, renderType));

            if (partQuads.isEmpty()) continue;

            if (isStaticPart(partName)) {
                List<BakedQuad> translated = ModelHelper.translateQuads(partQuads, 0.5f, 0f, 0.5f);
                allQuads.addAll(ModelHelper.transformQuadsByFacing(translated, rotationY));
            } else {
                DoorModelSelection selection = modelData.get(DoorModelProperties.MODEL_SELECTION_PROPERTY);
                Matrix4f transform = buildPartTransformWithParent(doorDecl, partName, openTicks, partNamesToUse, transformCache, selection);
                if (transform != null) {
                    partQuads = ModelHelper.transformQuadsByMatrix(partQuads, transform);
                }
                List<BakedQuad> translated = ModelHelper.translateQuads(partQuads, 0.5f, 0f, 0.5f);
                allQuads.addAll(ModelHelper.transformQuadsByFacing(translated, rotationY));
            }
        }
        return allQuads;
    }

    private static boolean isStaticPart(String partName) {
        for (String s : STATIC_PART_NAMES) {
            if (s.equals(partName)) return true;
        }
        return false;
    }

    private static String extractDoorTypeFromPath(String path) {
        String base;
        if (path.contains("block/doors/")) {
            base = path.substring(path.indexOf("block/doors/") + "block/doors/".length());
        } else {
            base = path.substring(Math.max(0, path.lastIndexOf('/') + 1));
        }
        // Strip .obj extension (models are loaded as models/block/doors/<type>.obj)
        int dot = base.lastIndexOf('.');
        return dot > 0 ? base.substring(0, dot) : base;
    }

    /**
     * Y-axis rotation in degrees for chunk/Iris door quads (facing table + {@link DoorDecl} offset).
     */
    private int getRotationYForFacing(BlockState state) {
        if (!state.hasProperty(DoorBlock.FACING)) {
            return 90;
        }
        DoorDecl doorDecl = DoorDeclRegistry.getById(extractDoorTypeFromPath(doorId.getPath()));
        int offset = doorDecl != null ? doorDecl.getBakedModelRotationOffsetY() : 0;
        return MultipartFacingTransforms.doorChunkMeshRotationY(
            state.getValue(DoorBlock.FACING), offset);
    }

    /**
     * Builds the hierarchical part transform (e.g., water_door spinny_upper/lower children of door).
     */
    @Nullable
    private static Matrix4f buildPartTransformWithParent(DoorDecl doorDecl, String partName,
            float openTicks, String[] allPartNames,
            java.util.Map<String, Matrix4f> transformCache, DoorModelSelection selection) {
        String parentName = findParent(doorDecl, partName, allPartNames, selection);
        Matrix4f parentMat = null;
        if (parentName != null) {
            parentMat = transformCache.get(parentName);
            if (parentMat == null) {
                parentMat = buildPartTransformWithParent(doorDecl, parentName, openTicks, allPartNames, transformCache, selection);
                if (parentMat != null) transformCache.put(parentName, parentMat);
            }
        }
        Matrix4f mat = buildPartTransformMatrix(doorDecl, partName, openTicks, parentName != null, selection);
        if (mat == null) return null;
        if (parentMat != null) {
            mat = new Matrix4f(parentMat).mul(mat);
        }
        transformCache.put(partName, mat);
        return mat;
    }

    @Nullable
    private static String findParent(DoorDecl doorDecl, String partName, String[] allPartNames, DoorModelSelection selection) {
        for (String p : allPartNames) {
            for (String c : doorDecl.getChildren(p, selection)) {
                if (c.equals(partName)) return p;
            }
        }
        return null;
    }

    /**
     * Builds a local part transform matrix matching {@code DoorRenderer.doPartTransform}.
     */
    @Nullable
    private static Matrix4f buildPartTransformMatrix(DoorDecl doorDecl, String partName,
            float openTicks, boolean child, DoorModelSelection selection) {
        float[] origin = new float[3];
        float[] rotation = new float[3];
        float[] translation = new float[3];
        doorDecl.getOrigin(partName, origin, selection);
        doorDecl.getRotation(partName, openTicks, rotation, selection);
        doorDecl.getTranslation(partName, openTicks, child, translation, selection);

        Matrix4f mat = new Matrix4f();
        mat.translate(origin[0], origin[1], origin[2]);
        if (rotation[0] != 0) mat.rotateX((float) Math.toRadians(rotation[0]));
        if (rotation[1] != 0) mat.rotateY((float) Math.toRadians(rotation[1]));
        if (rotation[2] != 0) mat.rotateZ((float) Math.toRadians(rotation[2]));
        mat.translate(-origin[0] + translation[0], -origin[1] + translation[1], -origin[2] + translation[2]);
        return mat;
    }
    
    
    @Override
    public ItemOverrides getOverrides() {
        return ItemOverrides.EMPTY;
    }

    // ItemOverrides constructor is private in 1.20+, preventing custom overrides.

    // Without NeoForge branch this fell back to solid, rendering cutout alpha regions opaque.
    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        // cutoutMipped for alpha-tested textures (glass, grates, etc.)
        return ChunkRenderTypeSet.of(RenderType.cutoutMipped());
    }

    @Override
    public TextureAtlasSprite getParticleIcon() {
        //? if forge {
        return getParticleIcon(ModelData.EMPTY);
        //?}


        //? if neoforge {
        /*return super.getParticleIcon();
        *///?}
    }
    
    @Override
    public void clearCaches() {
        super.clearCaches();
        clearItemQuadCache();
    }
    
    public void clearItemQuadCache() {
        this.itemQuadsCached = false;
        this.cachedItemQuads = null;
    }
}
