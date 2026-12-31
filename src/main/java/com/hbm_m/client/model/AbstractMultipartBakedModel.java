package com.hbm_m.client.model;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

public abstract class AbstractMultipartBakedModel implements BakedModel {

    protected final Map<String, BakedModel> parts;
    protected final ItemTransforms transforms;
    private final boolean ambientOcclusion;
    private TextureAtlasSprite cachedParticleIcon;
    /**
     * Particle sprite from the model JSON (injected by {@code AbstractObjPartModelLoader}
     * after baking). Takes priority over part auto-selection so empty alias/fallback parts
     * without bound sprites cannot cache {@code MissingTextureAtlasSprite} for break particles.
     */
    @Nullable private TextureAtlasSprite jsonParticleIcon;

    /**
     * Lazily-built per-cull-face quad merge for the default (non-dynamic)
     * {@code getQuadsForModelData} / {@code ...Fabric} implementations. Subclasses
     * with modelData-driven quads (e.g. {@code MachineFluidTankBakedModel}) override
     * those methods and never touch this cache. Index 0 = general {@code null} side,
     * 1..6 = {@link Direction} ordinals.
     */
    @SuppressWarnings("unchecked")
    private volatile List<BakedQuad>[] sideQuadsCache;

    protected AbstractMultipartBakedModel(Map<String, BakedModel> parts, ItemTransforms transforms) {
        this.parts = parts;
        this.transforms = transforms;
        this.ambientOcclusion = parts.isEmpty() || parts.values().stream().allMatch(BakedModel::useAmbientOcclusion);
    }

    public BakedModel getPart(String name) {
        return parts.get(name);
    }

    public Map<String, BakedModel> getPartModels() {
        return Collections.unmodifiableMap(parts);
    }
    
    
    /**
     * Returns part names directly from {@link PartNamesProvider} without reflection.
     */
    protected String[] getPartNamesInternal() {
        // Direct type check without reflection
        if (this instanceof PartNamesProvider provider) {
            return provider.getPartNames();
        }
        
        // Fallback: sorted Map keys
        return parts.keySet().stream()
            .sorted()
            .toArray(String[]::new);
    }
    
    /**
     * Provides part names without reflection.
     */
    public interface PartNamesProvider {
        String[] getPartNames();
    }

    /** Injects the model JSON {@code "particle"} sprite after baking. */
    public void setParticleIcon(@Nullable TextureAtlasSprite sprite) {
        this.jsonParticleIcon = sprite;
        this.cachedParticleIcon = null;
    }

    /**
     * Returns {@code true} if {@code sprite} is non-null and not the missing texture checkerboard.
     * Mock sprites with null {@code contents()} are treated as usable.
     */
    private static boolean isUsableIcon(@Nullable TextureAtlasSprite sprite) {
        if (sprite == null) {
            return false;
        }
        try {
            return sprite.contents() == null
                || !net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation()
                    .equals(sprite.contents().name());
        } catch (Throwable t) {
            // Mock sprites without contents: allow selection.
            return true;
        }
    }

    /**
     * Resolves the particle sprite in priority order: JSON {@code "particle"}, standard
     * frame/base part names, {@link #getPartNamesInternal()}, then remaining parts.
     * Candidates with null or missing sprites are skipped.
     */
    @Nullable
    private TextureAtlasSprite resolveParticleIcon(Function<BakedModel, TextureAtlasSprite> partIcon) {
        if (isUsableIcon(jsonParticleIcon)) {
            return jsonParticleIcon;
        }
        Set<BakedModel> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        // Standard priority part names for particle icons.
        String[] iconParts = {"Base", "base", "frame", "Frame", "main", "Main"};
        for (String partName : iconParts) {
            BakedModel part = parts.get(partName);
            if (part != null && seen.add(part)) {
                TextureAtlasSprite sprite = partIcon.apply(part);
                if (isUsableIcon(sprite)) {
                    return sprite;
                }
            }
        }
        // Fallback to declared part order from getPartNames().
        for (String partName : getPartNamesInternal()) {
            BakedModel part = parts.get(partName);
            if (part != null && seen.add(part)) {
                TextureAtlasSprite sprite = partIcon.apply(part);
                if (isUsableIcon(sprite)) {
                    return sprite;
                }
            }
        }
        // Finally, check any remaining part.
        for (BakedModel part : parts.values()) {
            if (part != null && seen.add(part)) {
                TextureAtlasSprite sprite = partIcon.apply(part);
                if (isUsableIcon(sprite)) {
                    return sprite;
                }
            }
        }
        return null;
    }

    @Nullable
    private TextureAtlasSprite missingModelIcon(@Nullable ModelData data) {
        // getMissingModel() is still null during ModifyBakingResult; return null so callers retry later.
        try {
            return Minecraft.getInstance()
                .getModelManager()
                .getMissingModel()
                .getParticleIcon(data);
        } catch (NullPointerException | IllegalStateException e) {
            return null;
        }
    }

    @Override
    @Deprecated
    public TextureAtlasSprite getParticleIcon() {
        if (cachedParticleIcon == null) {
            cachedParticleIcon = resolveParticleIcon(BakedModel::getParticleIcon);
            if (cachedParticleIcon == null && !parts.isEmpty()) {
                cachedParticleIcon = missingModelIcon(null);
            }
        }
        return cachedParticleIcon;
    }

    //? if forge {
    @Override
    public TextureAtlasSprite getParticleIcon(ModelData data) {
        if (cachedParticleIcon == null) {
            cachedParticleIcon = resolveParticleIcon(part -> part.getParticleIcon(data));
            if (cachedParticleIcon == null && !parts.isEmpty()) {
                cachedParticleIcon = missingModelIcon(data);
            }
        }
        return cachedParticleIcon;
    }

    protected List<BakedQuad> getQuadsForModelData(
        @Nullable BlockState state,
        @Nullable Direction side,
        RandomSource rand,
        ModelData modelData,
        @Nullable RenderType renderType
    ) {
        // Fast-path: skip chunk-mesh quad list allocation when world rendering is handled by BER/VBO.
        if (state != null && shouldSkipWorldRendering(state)) {
            return Collections.emptyList();
        }

        if (renderType == null) {
            int idx = side == null ? 0 : side.ordinal() + 1;
            List<BakedQuad>[] cache = sideQuadsCache;
            if (cache == null) {
                cache = (List<BakedQuad>[]) new List<?>[7];
                sideQuadsCache = cache;
            }
            List<BakedQuad> cached = cache[idx];
            if (cached != null) return cached;
            List<BakedQuad> quads = new ArrayList<>();
            Set<BakedModel> seen = Collections.newSetFromMap(new IdentityHashMap<>());
            for (BakedModel part : parts.values()) {
                if (part != null && seen.add(part)) {
                    quads.addAll(part.getQuads(state, side, rand, modelData, renderType));
                }
            }
            List<BakedQuad> result = quads.isEmpty() ? List.of() : List.copyOf(quads);
            cache[idx] = result;
            return result;
        }
        List<BakedQuad> quads = new ArrayList<>();
        Set<BakedModel> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (BakedModel part : parts.values()) {
            if (part != null && seen.add(part)) {
                quads.addAll(part.getQuads(state, side, rand, modelData, renderType));
            }
        }
        return quads;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side,
                                   RandomSource rand, ModelData modelData, @Nullable RenderType renderType) {
        return getQuadsForModelData(state, side, rand, modelData, renderType);
    }


    /**
     * Vanilla BakedModel legacy methods (still required by the interface).
     * Delegate to Forge's extended overloads.
     */
    @Override
    @Deprecated
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
        return getQuads(state, side, rand, ModelData.EMPTY, null);
    }

    //?}

    //? if neoforge {
    /*// NeoForge 1.21.1: vanilla BakedModel.getQuads(BlockState, Direction, RandomSource)
    // remains abstract; the ModelData/RenderType overload is NeoForge-specific.
    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
        // 3-arg vanilla contract: ModelData.EMPTY with no RenderType (mirrors forge branch above).
        return getQuadsForModelDataNeo(state, side, rand, ModelData.EMPTY, null);
    }

    // NeoForge 1.21.1: extended BakedModel.getQuads signature; delegates identically to forge branch.
    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side,
                                    RandomSource rand, ModelData modelData, @Nullable RenderType renderType) {
        return getQuadsForModelDataNeo(state, side, rand, modelData, renderType);
    }

    /^*
     * NeoForge counterpart of {@code getQuadsForModelData}: default implementation collects
     * quads from all parts without ModelData logic; subclasses may override.
     ^/
    protected List<BakedQuad> getQuadsForModelDataNeo(
        @Nullable BlockState state,
        @Nullable Direction side,
        RandomSource rand,
        ModelData modelData,
        @Nullable RenderType renderType
    ) {
        if (state != null && shouldSkipWorldRendering(state)) {
            return Collections.emptyList();
        }

        if (renderType == null) {
            int idx = side == null ? 0 : side.ordinal() + 1;
            List<BakedQuad>[] cache = sideQuadsCache;
            if (cache == null) {
                cache = (List<BakedQuad>[]) new List<?>[7];
                sideQuadsCache = cache;
            }
            List<BakedQuad> cached = cache[idx];
            if (cached != null) return cached;
            List<BakedQuad> quads = new ArrayList<>();
            Set<BakedModel> seen = Collections.newSetFromMap(new IdentityHashMap<>());
            for (BakedModel part : parts.values()) {
                if (part != null && seen.add(part)) {
                    quads.addAll(part.getQuads(state, side, rand, modelData, renderType));
                }
            }
            List<BakedQuad> result = quads.isEmpty() ? List.of() : List.copyOf(quads);
            cache[idx] = result;
            return result;
        }
        List<BakedQuad> quads = new ArrayList<>();
        Set<BakedModel> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (BakedModel part : parts.values()) {
            if (part != null && seen.add(part)) {
                quads.addAll(part.getQuads(state, side, rand, modelData, renderType));
            }
        }
        return quads;
    }
    *///?}

    /**
     * NeoForge 1.21.1 item-render helper: builds quads only from priority parts
     * ({@link #getItemRenderPartNames()}) rather than all parts. Returns {@code List.of()} when empty.
     */
    //? if neoforge {
    /*protected List<BakedQuad> buildItemQuadsFromRenderParts(@Nullable Direction side, RandomSource rand) {
        List<BakedQuad> allQuads = new ArrayList<>();
        for (String partName : getItemRenderPartNames()) {
            BakedModel part = parts.get(partName);
            if (part == null) continue;
            for (Direction dir : Direction.values()) {
                allQuads.addAll(part.getQuads(null, dir, rand));
            }
            allQuads.addAll(part.getQuads(null, null, rand));
        }
        if (side != null) {
            return allQuads.stream().filter(q -> q.getDirection() == side).toList();
        }
        return allQuads.isEmpty() ? List.of() : allQuads;
    }
    *///?}

    protected abstract boolean shouldSkipWorldRendering(@Nullable BlockState state);

    protected boolean shouldSkipSideRendering(@Nullable BlockState state, @Nullable Direction side) {
        return state == null && side != null;
    }

    protected BlockState getStateForPart(@Nullable BlockState state) {
        return state;
    }
    
    protected List<String> getItemRenderPartNames() {
        String[] allPartNames = getPartNamesInternal();
        
        // Standard priority order for item rendering
        String[] priorityParts = {"frame", "Frame", "doorLeft", "doorRight", "Base", "base", "main", "Main"};
        
        List<String> result = new java.util.ArrayList<>();
        Set<BakedModel> seenModels = Collections.newSetFromMap(new IdentityHashMap<>());
        
        // Add priority parts in order first
        for (String priorityPart : priorityParts) {
            BakedModel model = parts.get(priorityPart);
            if (model != null && seenModels.add(model)) {
                result.add(priorityPart);
            }
        }
        
        // Then append remaining parts
        for (String partName : allPartNames) {
            BakedModel model = parts.get(partName);
            if (model != null && !result.contains(partName) && seenModels.add(model)) {
                result.add(partName);
            }
        }
        
        return result;
    }

    @Override
    public boolean useAmbientOcclusion() {
        return this.ambientOcclusion;
    }

    @Override
    public boolean isGui3d() {
        return true;
    }

    @Override
    public boolean usesBlockLight() {
        return true;
    }

    @Override
    public boolean isCustomRenderer() {
        return false;
    }

    @Override
    public ItemOverrides getOverrides() {
        return ItemOverrides.EMPTY;
    }

    @Override
    public ItemTransforms getTransforms() {
        return this.transforms;
    }

    /**
     * BEWLR items ({@link #isCustomRenderer}) apply {@code display} in {@code renderByItem}.
     * Forge {@code IForgeBakedModel#applyTransform} must stay a no-op for them.
     */

    // NeoForge: same signature in IBakedModelExtension
    @Override
    public BakedModel applyTransform(ItemDisplayContext transformType, PoseStack poseStack,
                                     boolean applyLeftHandTransform) {
        if (isCustomRenderer()) {
            return this;
        }
        getTransforms().getTransform(transformType).apply(applyLeftHandTransform, poseStack);
        return this;
    }

    public void clearCaches() {
        cachedParticleIcon = null;
        sideQuadsCache = null;
    }
}
