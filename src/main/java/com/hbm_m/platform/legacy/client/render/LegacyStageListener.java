package com.hbm_m.platform.legacy.client.render;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * [26.x] Markiert alte {@code @SubscribeEvent}-Handler für {@code RenderLevelStageEvent} (Regel
 * {@code mc26_stage_listener}). Sie werden nicht über den Event-Bus registriert (die abstrakte Basisklasse lässt
 * NeoForge 26 nicht zu), sondern von {@link LegacyStageDispatcher} über die FML-Scan-Daten gefunden und aufgerufen.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface LegacyStageListener {
	/** Wie {@code @SubscribeEvent(priority = …)}; wird vom Dispatcher derzeit nicht ausgewertet. */
	net.minecraftforge.eventbus.api.EventPriority priority() default net.minecraftforge.eventbus.api.EventPriority.NORMAL;
}
