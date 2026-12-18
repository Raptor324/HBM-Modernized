package com.hbm_m.platform.legacy.jei;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import mezz.jei.api.gui.drawable.IDrawable;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * [26.x] JEI für 26.x hat {@code IRecipeCategory#getBackground()} entfernt und zeichnet keinen Kategorie-Hintergrund
 * mehr. Die Kategorien des Mods behalten {@code getBackground()} (ohne {@code @Override}); jedes {@code draw(…)} ruft
 * zuerst {@link #drawBackground}. Per Reflection, weil nicht jede Kategorie die Methode hat. Regel {@code mc26_jei}.
 */
public final class LegacyJei {

	private static final Map<Class<?>, Optional<Method>> BACKGROUND = new ConcurrentHashMap<>();

	private LegacyJei() {}

	public static void drawBackground(Object category, GuiGraphicsExtractor graphics) {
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
