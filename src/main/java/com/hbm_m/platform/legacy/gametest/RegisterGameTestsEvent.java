package com.hbm_m.platform.legacy.gametest;

import java.util.ArrayList;
import java.util.List;

import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;

/**
 * [26.x] The legacy {@code RegisterGameTestsEvent} with {@code register(Class)}. {@link LegacyGameTests} fires it itself
 * on the mod bus, collects the classes, and registers test functions and instances from them.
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
