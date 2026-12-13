package com.hbm_m.platform.legacy.gametest;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * [26.x] Die alte Annotation {@code net.minecraft.gametest.framework.GameTest} (bis 1.21.1). 26.x registriert Tests
 * datengetrieben; {@link LegacyGameTests} macht aus jeder annotierten Methode eine Test-Funktion samt Testinstanz.
 * Regel {@code mc26_gametest}.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface GameTest {
	int timeoutTicks() default 100;

	/** Auf 26.x ohne Wirkung (Batches entstehen dort aus der Umgebung). */
	String batch() default "defaultBatch";

	int rotationSteps() default 0;

	boolean required() default true;

	String template() default "";

	long setupTicks() default 0L;

	int attempts() default 1;

	int requiredSuccesses() default 1;

	String templateNamespace() default "";

	boolean manualOnly() default false;

	boolean skyAccess() default false;
}
