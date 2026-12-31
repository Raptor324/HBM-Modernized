package com.hbm_m.platform.legacy;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * [26.x] Marker instead of {@code @Override} for methods that no longer override anything in 26.x (e.g. JEI
 * {@code getBackground}, {@code getMinecartType}, effect icons). Stonecutter inserts it instead of a comment marker,
 * because {@code /*…*}{@code /} in commented-out version branches would prematurely close the comment.
 */
@Retention(RetentionPolicy.SOURCE)
@Target(ElementType.METHOD)
public @interface LegacyOverride {
}
