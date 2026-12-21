package com.hbm_m.client.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.platform.RenderHooks;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.data.ModelData;

/**
 * Unified multipart baked model for machines (loader {@code hbm_m:machine_parts_loader}).
 * Parts are auto-discovered from OBJ groups without manual JSON lists.
 *
 * <p>By default renders all parts in both world and item contexts. {@code MachineRenderers}
 * injects per-machine config via {@link #applyMachineConfig} at the end of model baking
 * (empty chunk mesh when world rendering uses BER, and explicit item-part filtering).
 * Machines with custom model logic (Radar, Press, BatterySocket) keep dedicated subclasses.
 */
public class ConfiguredMultipartBakedModel extends AbstractMultipartBakedModel implements AbstractMultipartBakedModel.PartNamesProvider {

    /** Model path without namespace; shared across all blockstate variants and the item model. */
    private final String modelKey;

    /** When true, world geometry is rendered entirely by BER/VBO (configured by machine spec). */
    private boolean berWorld;
    /** Item-render part names from machine spec; {@code null} renders all parts except {@code Frame}. */
    @Nullable
    private List<String> itemParts;
    //? if forge {
    /** Chunk-pass render types; {@code null} uses the model default. */
    @Nullable
    private List<RenderType> chunkRenderTypes;
    //?}

    private final String[] cachedPartNames;
    private List<BakedQuad> cachedItemQuads;
    public ConfiguredMultipartBakedModel(Map<String, BakedModel> parts, ItemTransforms transforms, String modelKey) {
        super(parts, transforms);
        this.modelKey = modelKey;
        this.cachedPartNames = parts.keySet().stream().sorted().toArray(String[]::new);
    }

    public String getModelKey() {
        return modelKey;
    }

    /**
     * Injects machine rendering configuration after model baking ({@code MachineRenderRegistry.bindBakedModels}).
     *
     * @param itemParts item-render part names, or {@code null} for all non-frame parts
     */
    public void applyMachineConfig(@Nullable List<String> itemParts,
                                   @Nullable List<RenderType> chunkRenderTypes) {
        this.berWorld = true;
        this.itemParts = itemParts;
        //? if forge {
        this.chunkRenderTypes = chunkRenderTypes;
        //?}
        clearCaches();
    }

    @Override
    public String[] getPartNames() {
        return cachedPartNames;
    }

    @Override
    protected boolean shouldSkipWorldRendering(@Nullable BlockState state) {
        // World geometry is rendered via BER/VBO when configured by machine spec.
        return state != null && berWorld && !com.hbm_m.client.render.ClientRenderFlags.guiRenderFrame();
    }

    private static boolean isFramePart(String name) {
        return name != null && name.equalsIgnoreCase("Frame");
    }

    @Override
    protected List<String> getItemRenderPartNames() {
        List<String> itemPartList = itemParts;
        if (itemPartList == null) {
            List<String> result = new ArrayList<>(cachedPartNames.length);
            for (String name : cachedPartNames) {
                if (!isFramePart(name)) {
                    result.add(name);
                }
            }
            return result;
        }
        List<String> result = new ArrayList<>(itemPartList.size());
        for (String name : itemPartList) {
            if (parts.containsKey(name)) {
                result.add(name);
            }
        }
        return result;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
        // Vanilla 3-arg contract: BER hot path and item-render entry points.
        if (state == null) {
            return getItemQuads(side, rand);
        }
        return super.getQuads(state, side, rand);
    }

    //? if forge {
    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side,
                                    RandomSource rand, ModelData modelData, @Nullable RenderType renderType) {
        if (state == null) {
            return getItemQuads(side, rand);
        }
        return super.getQuads(state, side, rand, modelData, renderType);
    }
    //?} elif neoforge {
    /*@Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side,
                                    RandomSource rand, net.minecraftforge.client.model.data.ModelData modelData,
                                    @Nullable RenderType renderType) {
        if (state == null) {
            return getItemQuads(side, rand);
        }
        return super.getQuads(state, side, rand, modelData, renderType);
    }
    *///?}

    private List<BakedQuad> getItemQuads(@Nullable Direction side, RandomSource rand) {
        // ItemRenderer requests all six sides and the unculled list. We flatten
        // every part into the latter, so returning directional copies draws twice.
        if (side != null) return List.of();
        if (cachedItemQuads == null) {
            List<BakedQuad> allQuads = new ArrayList<>();
            for (String partName : getItemRenderPartNames()) {
                BakedModel part = parts.get(partName);
                if (part == null) continue;
                // Item lighting already uses the vertex normals. Keep material colour
                // without the directional world lighting baked by smooth_shade.
                if (part instanceof com.hbm_m.client.model.nmesh.NMeshPartBakedModel mesh) {
                    part = mesh.withShading(false, mesh.useAmbientOcclusion());
                }
                for (Direction dir : Direction.values()) {
                    allQuads.addAll(RenderHooks.getModelQuads(part, null, dir, rand, null));
                }
                allQuads.addAll(RenderHooks.getModelQuads(part, null, null, rand, null));
            }
            this.cachedItemQuads = allQuads.isEmpty() ? List.of() : List.copyOf(allQuads);
        }
        return cachedItemQuads;
    }

    //? if forge {
    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        if (chunkRenderTypes != null && !chunkRenderTypes.isEmpty()) {
            return ChunkRenderTypeSet.of(chunkRenderTypes.toArray(RenderType[]::new));
        }
        return super.getRenderTypes(state, rand, data);
    }

    @Override
    public TextureAtlasSprite getParticleIcon() {
        return getParticleIcon(ModelData.EMPTY);
    }
    //?}

    @Override
    public void clearCaches() {
        super.clearCaches();
        this.cachedItemQuads = null;
    }
}
