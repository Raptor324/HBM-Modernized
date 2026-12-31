package com.hbm_m.platform.legacy.jei;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import mezz.jei.api.gui.drawable.IDrawable;
import net.minecraft.client.gui.GuiGraphics;

/**
 * [26.x] JEI for 26.x removed {@code IRecipeCategory#getBackground()} and no longer draws a category background.
 * The mod's categories keep {@code getBackground()} (without {@code @Override}); every {@code draw(…)} calls
 * {@link #drawBackground} first. Via reflection, because not every category has the method. Rule {@code mc26_jei}.
 */
public final class LegacyJei {

	private static final Map<Class<?>, Optional<Method>> BACKGROUND = new ConcurrentHashMap<>();

	private LegacyJei() {}

	public static void drawBackground(Object category, GuiGraphics graphics) {
		Optional<Method> method = BACKGROUND.computeIfAbsent(category.getClass(), c -> {
			try {
				Method m = c.getMethod("getBackground");
				return IDrawable.class.isAssignableFrom(m.getReturnType()) ? Optional.of(m) : Optional.empty();
			} catch (NoSuchMethodException e) {
				return Optional.empty();
			}
		});
		if (method.isEmpty()) return;
		try {
			Object drawable = method.get().invoke(category);
			if (drawable instanceof IDrawable d) d.draw(graphics);
		} catch (ReflectiveOperationException ignored) {
		}
	}
}
