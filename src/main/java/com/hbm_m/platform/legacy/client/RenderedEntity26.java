package com.hbm_m.platform.legacy.client;

import com.hbm_m.lib.RefStrings;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.renderstate.AvatarRenderStateModifier;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;

/**
 * [26.x] {@code RenderLivingEvent#getEntity()} no longer exists; the event only knows the render state. A
 * render state modifier stores the entity as extra data during extraction, and {@link #of} retrieves it
 * ({@code Compat26.renderedEntity}).
 */
@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
public final class RenderedEntity26 {

	private static final ContextKey<LivingEntity> ENTITY =
			new ContextKey<>(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "rendered_entity"));

	private RenderedEntity26() {
	}

	@SubscribeEvent
	@SuppressWarnings({"unchecked", "rawtypes"})
	public static void onRegisterModifiers(RegisterRenderStateModifiersEvent event) {
		event.registerEntityModifier((Class) LivingEntityRenderer.class,
				(java.util.function.BiConsumer<LivingEntity, LivingEntityRenderState>) (entity, state) -> state.setRenderData(ENTITY, entity));
		event.registerAvatarEntityModifier(new AvatarRenderStateModifier() {
			@Override
			public <T extends Avatar & net.minecraft.client.entity.ClientAvatarEntity> void accept(T entity, AvatarRenderState state) {
				state.setRenderData(ENTITY, entity);
			}
		});
	}

	/** Entity of a {@code RenderLivingEvent} (or {@code null} if no modifier ran). */
	public static LivingEntity of(Object event) {
		if (event instanceof RenderLivingEvent<?, ?, ?> e && e.getRenderState() != null) {
			return e.getRenderState().getRenderData(ENTITY);
		}
		return null;
	}
}
