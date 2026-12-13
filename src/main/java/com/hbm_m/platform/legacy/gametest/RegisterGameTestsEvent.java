package com.hbm_m.platform.legacy.gametest;

import java.util.ArrayList;
import java.util.List;

import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;

/**
 * [26.x] Das alte {@code RegisterGameTestsEvent} mit {@code register(Class)}. {@link LegacyGameTests} feuert es selbst
 * auf dem Mod-Bus, sammelt die Klassen ein und registriert daraus Test-Funktionen und -Instanzen.
 */
public final class RegisterGameTestsEvent extends Event implements IModBusEvent {

	private final List<Class<?>> classes = new ArrayList<>();

	public void register(Class<?> testClass) {
		if (!classes.contains(testClass)) classes.add(testClass);
	}

	List<Class<?>> classes() {
		return classes;
	}
}
