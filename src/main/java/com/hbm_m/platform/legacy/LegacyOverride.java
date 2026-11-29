package com.hbm_m.platform.legacy;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * [26.x] Marker statt {@code @Override} für Methoden, die in 26.x nichts mehr überschreiben (z. B. JEI
 * {@code getBackground}, {@code getMinecartType}, Effekt-Icons). Stonecutter setzt ihn statt eines Kommentar-Markers,
 * weil {@code /*…*}{@code /} in auskommentierten Versionszweigen den Kommentar vorzeitig beenden würde.
 */
@Retention(RetentionPolicy.SOURCE)
@Target(ElementType.METHOD)
public @interface LegacyOverride {
}
