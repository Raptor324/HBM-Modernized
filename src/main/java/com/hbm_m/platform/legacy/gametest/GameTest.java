package com.hbm_m.platform.legacy.gametest;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * [26.x] The legacy {@code net.minecraft.gametest.framework.GameTest} annotation (up to 1.21.1). 26.x registers tests
 * data-driven; {@link LegacyGameTests} turns each annotated method into a test function and test instance.
 * Rule {@code mc26_gametest}.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface GameTest {
	int timeoutTicks() default 100;

	/** No effect on 26.x (batches are derived from the environment there). */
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
