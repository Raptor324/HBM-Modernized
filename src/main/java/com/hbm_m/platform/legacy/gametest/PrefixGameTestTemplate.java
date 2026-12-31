package com.hbm_m.platform.legacy.gametest;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** [26.x] Replacement for {@code PrefixGameTestTemplate}: {@code false} = template without class name prefix. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface PrefixGameTestTemplate {
	boolean value() default true;
}
