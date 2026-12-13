package com.hbm_m.platform.legacy.gametest;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** [26.x] Ersatz für {@code GameTestHolder} von Forge/NeoForge: Namensraum der Tests einer Klasse. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface GameTestHolder {
	String value() default "minecraft";
}
