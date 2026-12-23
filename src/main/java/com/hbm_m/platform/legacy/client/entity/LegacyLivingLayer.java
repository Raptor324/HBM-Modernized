package com.hbm_m.platform.legacy.client.entity;

import com.hbm_m.lib.RefStrings;
import com.hbm_m.platform.legacy.client.MultiBufferSource;
import com.hbm_m.platform.legacy.client.RecordingBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;

/**
 * [26.x] {@code RenderLayer<T, M>} aus 1.21.1 für Layer an <b>Vanilla</b>-Renderern (Spieler, Rüstungsständer,
 * humanoide Mobs): Power-Armor, OBJ-Rüstung, Zubehör, Gasmaske, Hazmat, Model-Man.
 *
 * <p>26.x reicht Layern nur den Render-State. Ein Render-State-Modifier ({@link #onRegisterModifiers}) legt deshalb
 * die Entity jedes {@code LivingEntityRenderer} in den State; {@link #submit} holt sie wieder heraus und ruft die alte
 * {@code render(…, entity, limbSwing, …)}-Methode über einen {@link RecordingBufferSource} auf.
 * Stonecutter ersetzt {@code extends RenderLayer<T, M>} (Regel {@code mc26_living_layer}).
 */
@SuppressWarnings({ "rawtypes", "unchecked" })
@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
public abstract class LegacyLivingLayer<T extends LivingEntity, M extends EntityModel<?>> extends RenderLayer {

	/** Die Entity des gerade extrahierten Render-States. */
	public static final ContextKey<LivingEntity> ENTITY =
			new ContextKey<>(Identifier.fromNamespaceAndPath(RefStrings.MODID, "legacy_layer_entity"));

	protected LegacyLivingLayer(RenderLayerParent parent) {
		super(parent);
	}

	@SubscribeEvent
	public static void onRegisterModifiers(RegisterRenderStateModifiersEvent event) {
		event.registerEntityModifier((Class) LivingEntityRenderer.class,
				(java.util.function.BiConsumer<LivingEntity, EntityRenderState>) (entity, state) -> state.setRenderData(ENTITY, entity));
	}

	@Override
	public M getParentModel() {
		return (M) super.getParentModel();
	}

	/**
	 * {@code model.young}: In 26.x haben Babys eigene Modelle mit schon passenden Drehpunkten; die alte Verschiebung des
	 * ganzen Modells entfällt. Die Größe setzt {@link #submit} für die Dauer des Layers an den Modellteilen.
	 */
	public static boolean young(EntityModel<?> model) {
		return false;
	}

	private void scaleParts(float head, float body) {
		net.minecraft.client.model.HumanoidModel<?> model = (net.minecraft.client.model.HumanoidModel<?>) (Object) getParentModel();
		setScale(model.head, head);
		for (net.minecraft.client.model.geom.ModelPart part : new net.minecraft.client.model.geom.ModelPart[] {
				model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg }) {
			setScale(part, body);
		}
	}

	private static void setScale(net.minecraft.client.model.geom.ModelPart part, float scale) {
		part.xScale = part.yScale = part.zScale = scale;
	}

	/** Alter Einstiegspunkt aus 1.21.1. */
	public abstract void render(PoseStack poseStack, MultiBufferSource buffers, int light, T entity, float limbSwing,
			float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch);

	@Override
	public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, EntityRenderState state, float yRot,
			float xRot) {
		LivingEntity entity = state.getRenderData(ENTITY);
		if (entity == null) return;
		T typed;
		try {
			typed = (T) entity;
		} catch (ClassCastException e) {
			return;
		}
		float limbSwing = 0.0F, limbSwingAmount = 0.0F;
		if (state instanceof LivingEntityRenderState living) {
			limbSwing = living.walkAnimationPos;
			limbSwingAmount = living.walkAnimationSpeed;
		}
		RecordingBufferSource buffers = RecordingBufferSource.acquire(collector);
		SubmitNodeCollector previous = RecordingBufferSource.currentCollector();
		RecordingBufferSource.setCurrentCollector(collector);
		boolean baby = state instanceof LivingEntityRenderState s && s.isBaby
				&& getParentModel() instanceof net.minecraft.client.model.HumanoidModel<?>;
		try {
			if (baby) scaleParts(0.75F, 0.5F);
			render(poseStack, buffers, light, typed, limbSwing, limbSwingAmount, state.partialTick, state.ageInTicks, yRot,
					xRot);
		} finally {
			if (baby) scaleParts(1.0F, 1.0F);
			buffers.flushTo(collector);
			RecordingBufferSource.release(buffers);
			RecordingBufferSource.setCurrentCollector(previous);
		}
	}
}
