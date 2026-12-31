package com.hbm_m.platform.legacy.client.render;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * [26.x] Marks legacy {@code @SubscribeEvent} handlers for {@code RenderLevelStageEvent} (rule
 * {@code mc26_stage_listener}). They are not registered on the event bus (NeoForge 26 does not allow the abstract
 * base class), but are discovered via FML scan data and invoked by {@link LegacyStageDispatcher}.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface LegacyStageListener {
	/** Like {@code @SubscribeEvent(priority = …)}; currently not evaluated by the dispatcher. */
	net.minecraftforge.eventbus.api.EventPriority priority() default net.minecraftforge.eventbus.api.EventPriority.NORMAL;
}
