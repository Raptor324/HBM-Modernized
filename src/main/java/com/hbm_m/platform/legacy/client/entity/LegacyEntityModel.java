package com.hbm_m.platform.legacy.client.entity;

import java.util.function.Function;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/**
 * [26.x] Entity-Modell mit der API aus 1.21.1: {@code setupAnim(entity, limbSwing, …)}, {@code prepareMobModel},
 * {@code renderToBuffer(…, color)}. In 26.x hängen Modelle an Render-States; die eigenen Modelle des Mods behalten
 * über diese Klasse die alte Form und werden von {@link LegacyMobRenderer} wie früher aufgerufen.
 * Stonecutter ersetzt {@code extends EntityModel<} (Regel {@code mc26_mob_renderer}).
 */
public abstract class LegacyEntityModel<T extends Entity> {

	public float attackTime;
	public boolean riding;
	public boolean young = true;

	private final Function<ResourceLocation, RenderType> renderType;

	protected LegacyEntityModel() {
		this(RenderTypes::entityCutout);
	}

	protected LegacyEntityModel(Function<ResourceLocation, RenderType> renderType) {
		this.renderType = renderType;
	}

	public final RenderType renderType(ResourceLocation texture) {
		return renderType.apply(texture);
	}

	public abstract void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
			float headPitch);

	public void prepareMobModel(T entity, float limbSwing, float limbSwingAmount, float partialTick) {}

	public abstract void renderToBuffer(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, int color);

	public final void renderToBuffer(PoseStack poseStack, VertexConsumer consumer, int light, int overlay) {
		renderToBuffer(poseStack, consumer, light, overlay, -1);
	}

	public void copyPropertiesTo(LegacyEntityModel<T> other) {
		other.attackTime = this.attackTime;
		other.riding = this.riding;
		other.young = this.young;
	}
}
