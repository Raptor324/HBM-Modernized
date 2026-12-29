package com.hbm_m.platform.legacy.client.item;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import com.hbm_m.block.network.BoxDuctBlock;
import com.hbm_m.block.network.BoxDuctGeometry.Kind;
import com.hbm_m.client.model.BoxDuctBakedModel;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * [26.x] Gegenstand der Kastenrohre und -kabel: je Metawert ein gerades Stück, wie {@link BoxDuctBakedModel.Item} auf den
 * älteren Versionen. Dort ersetzt ClientSetup das {@code inventory}-Modell; diesen Schlüssel gibt es auf 26.x nicht mehr.
 */
public final class BoxDuctItemModel implements ItemModel {

	private record Piece(ItemQuads quads, Vector3fc[] extents) {}

	private final Kind kind;
	private final ModelRenderProperties properties;
	private final Matrix4fc transformation;
	private final Map<Integer, Piece> pieces = new ConcurrentHashMap<>();

	private BoxDuctItemModel(Kind kind, ModelRenderProperties properties, Matrix4fc transformation) {
		this.kind = kind;
		this.properties = properties;
		this.transformation = new Matrix4f(transformation);
	}

	@Override
	public void update(ItemStackRenderState output, ItemStack item, ItemModelResolver resolver, ItemDisplayContext context,
			@Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
		int meta = Math.max(0, Math.min(kind == Kind.CABLE ? 4 : 14, BoxDuctBlock.metaOf(item)));
		// Erst beim ersten Zeichnen bauen: beim Backen der Modelle steht der Blockatlas noch nicht bereit.
		Piece piece = pieces.computeIfAbsent(meta, m -> {
			List<BakedQuad> quads = BoxDuctBakedModel.inventory(kind, m);
			return new Piece(ItemQuads.split(quads), CuboidItemModelWrapper.computeExtents(quads));
		});
		output.appendModelIdentityElement(this);
		output.appendModelIdentityElement(meta);
		ItemStackRenderState.LayerRenderState layer = output.newLayer();
		layer.setExtents(piece::extents);
		layer.setLocalTransform(transformation);
		properties.applyToLayer(layer, context);
		layer.setQuads(piece.quads());
	}

	public record Unbaked(Identifier base, Kind kind) implements ItemModel.Unbaked {

		private static final Codec<Kind> KIND = Codec.STRING.xmap(
				name -> Kind.valueOf(name.toUpperCase(java.util.Locale.ROOT)), kind -> kind.name().toLowerCase(java.util.Locale.ROOT));

		public static final MapCodec<Unbaked> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
				Identifier.CODEC.fieldOf("base").forGetter(Unbaked::base),
				KIND.fieldOf("kind").forGetter(Unbaked::kind)).apply(i, Unbaked::new));

		@Override
		public void resolveDependencies(ResolvableModel.Resolver resolver) {
			resolver.markDependency(base);
		}

		@Override
		public ItemModel bake(ItemModel.BakingContext context, Matrix4fc transformation) {
			var baker = context.blockModelBaker();
			var resolved = baker.getModel(base);
			return new BoxDuctItemModel(kind,
					ModelRenderProperties.fromResolvedModel(baker, resolved, resolved.getTopTextureSlots()), transformation);
		}

		@Override
		public MapCodec<Unbaked> type() {
			return MAP_CODEC;
		}
	}
}
