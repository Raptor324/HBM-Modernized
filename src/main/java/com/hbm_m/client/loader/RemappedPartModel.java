package com.hbm_m.client.loader;

import java.util.List;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.hbm_m.client.model.ModelHelper;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
/**
 * Wrapper around a canonical baked OBJ/NMesh part that returns quads with UVs affinely
 * remapped from {@code fromSprite} to {@code toSprite}.
 * Enables door-skin deduplication so canonical quads are stored once and variants hold only
 * the sprite pair.
 * <p>
 * Remapping runs per {@link #getQuads} call without caching because calls are infrequent
 * (one-time VBO build or once-per-second item quad refresh); all other {@link BakedModel}
 * methods delegate directly to the canonical model.
 */
@OnlyIn(Dist.CLIENT)
public final class RemappedPartModel implements BakedModel {

    private final BakedModel canonical;
    private final TextureAtlasSprite fromSprite;
    private final TextureAtlasSprite toSprite;

    public RemappedPartModel(BakedModel canonical, TextureAtlasSprite fromSprite, TextureAtlasSprite toSprite) {
        this.canonical = canonical;
        this.fromSprite = fromSprite;
        this.toSprite = toSprite;
    }

    public BakedModel canonical() {
        return canonical;
    }

    public TextureAtlasSprite fromSprite() {
        return fromSprite;
    }

    public TextureAtlasSprite toSprite() {
        return toSprite;
    }

    @Override
    public @NotNull List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side,
                                             @NotNull RandomSource rand) {
        return ModelHelper.remapQuadUvs(canonical.getQuads(state, side, rand), fromSprite, toSprite);
    }

    @Override
    public @NotNull ItemTransforms getTransforms() {
        return canonical.getTransforms();
    }

    @Override
    public boolean useAmbientOcclusion() {
        return canonical.useAmbientOcclusion();
    }

    @Override
    public boolean isGui3d() {
        return canonical.isGui3d();
    }

    @Override
    public boolean usesBlockLight() {
        return canonical.usesBlockLight();
    }

    @Override
    public @NotNull TextureAtlasSprite getParticleIcon() {
        return canonical.getParticleIcon();
    }

    @Override
    public @NotNull ItemOverrides getOverrides() {
        return canonical.getOverrides();
    }

    // Abstract on both Forge 1.20.1 and NeoForge 1.21.1; no Stonecutter gate needed.
    @Override
    public boolean isCustomRenderer() {
        return canonical.isCustomRenderer();
    }
}
