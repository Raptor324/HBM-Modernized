package com.hbm_m.platform.legacy.gametest;

import java.lang.annotation.ElementType;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import com.hbm_m.lib.RefStrings;
import com.hbm_m.main.MainRegistry;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Rotation;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.minecraftforge.gametest.GameTestHooks;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * [26.x] Brücke vom alten, annotationsbasierten GameTest-System auf das datengetriebene von 26.x.
 *
 * <ol>
 * <li>{@link RegisterEvent} für {@code TEST_FUNCTION}: das alte {@link RegisterGameTestsEvent} auf dem Mod-Bus feuern
 * ({@code test/GameTestRegistration} meldet dort seine Klassen), aus jeder {@link GameTest}-Methode eine
 * Test-Funktion {@code <namensraum>:<klasse>/<methode>} machen.</li>
 * <li>{@code RegisterGameTestsEvent} von NeoForge: je Funktion eine {@link FunctionGameTestInstance} mit Template,
 * Zeitlimit, Setup-Ticks, Drehung, Versuchen und Pflicht-Flag aus der Annotation.</li>
 * </ol>
 *
 * <p>Der Namensraum kommt aus {@link GameTestHolder}; wie früher filtert {@code -Dneoforge.enabledGameTestNamespaces}
 * (kommagetrennt), welche Namensräume registriert werden. Templates liegen unter
 * {@code data/<namensraum>/structure/<template>.nbt}; ohne {@link PrefixGameTestTemplate}{@code (false)} wird wie früher
 * {@code <klasse>.<template>} gesucht. Batches gibt es auf 26.x nicht mehr.
 */
@EventBusSubscriber(modid = RefStrings.MODID)
public final class LegacyGameTests {

	private record Entry(ResourceLocation id, Method method, GameTest test, ResourceLocation structure) {}

	private static List<Entry> entries;

	private LegacyGameTests() {}

	@SubscribeEvent
	public static void registerFunctions(RegisterEvent event) {
		if (!event.getRegistryKey().equals(Registries.TEST_FUNCTION) || !GameTestHooks.isGametestEnabled()) return;
		for (Entry entry : entries()) {
			Method method = entry.method();
			Consumer<GameTestHelper> function = helper -> invoke(method, helper);
			event.register(Registries.TEST_FUNCTION, entry.id(), () -> function);
		}
		MainRegistry.LOGGER.info("[HBM-M] {} GameTest-Funktionen registriert", entries().size());
	}

	@SubscribeEvent
	public static void registerTests(net.neoforged.neoforge.event. RegisterGameTestsEvent event) {
		if (entries == null || entries.isEmpty()) return;
		java.util.Map<String, Holder<TestEnvironmentDefinition<?>>> environments = new java.util.LinkedHashMap<>();
		for (Entry entry : entries) {
			GameTest test = entry.test();
			String batch = test.batch().isBlank() ? "default" : sanitize(test.batch());
			Holder<TestEnvironmentDefinition<?>> environment = environments.computeIfAbsent(batch,
					b -> event.registerEnvironment(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "legacy_" + b),
							new TestEnvironmentDefinition<?>[0]));
			TestData<Holder<TestEnvironmentDefinition<?>>> data = new TestData<>(environment,
					net.minecraft.world.level.Level.OVERWORLD, entry.structure(), Math.max(1, test.timeoutTicks()),
					(int) Math.max(0L, test.setupTicks()), test.required(), rotation(test.rotationSteps()), test.manualOnly(),
					Math.max(1, test.attempts()), Math.max(1, test.requiredSuccesses()), test.skyAccess(), 0);
			event.registerTest(entry.id(),
					new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, entry.id()), data));
		}
		MainRegistry.LOGGER.info("[HBM-M] {} GameTests registriert", entries.size());
	}

	private static List<Entry> entries() {
		if (entries != null) return entries;
		RegisterGameTestsEvent legacy = new RegisterGameTestsEvent();
		ModList.get().getModContainerById(RefStrings.MODID).ifPresent(container -> {
			if (container.getEventBus() != null) container.getEventBus().post(legacy);
		});
		// Wie früher bei Forge/NeoForge: @GameTestHolder-Klassen melden sich auch ohne Eintrag in GameTestRegistration an.
		var file = ModList.get().getModFileById(RefStrings.MODID);
		if (file != null) {
			file.getFile().getScanResult().getAnnotatedBy(GameTestHolder.class, ElementType.TYPE).forEach(data -> {
				try {
					legacy.register(Class.forName(data.clazz().getClassName(), true, LegacyGameTests.class.getClassLoader()));
				} catch (ReflectiveOperationException | LinkageError e) {
					MainRegistry.LOGGER.error("[HBM-M] GameTest-Klasse {} nicht ladbar", data.clazz().getClassName(), e);
				}
			});
		}
		String filter = System.getProperty("neoforge.enabledGameTestNamespaces", "");
		Set<String> namespaces = filter.isBlank() ? Set.of()
				: Arrays.stream(filter.split(",")).map(String::trim).filter(s -> !s.isEmpty()).collect(Collectors.toSet());

		List<Entry> found = new ArrayList<>();
		for (Class<?> testClass : legacy.classes()) {
			GameTestHolder holder = testClass.getAnnotation(GameTestHolder.class);
			String namespace = holder != null ? holder.value() : "minecraft";
			if (!namespaces.isEmpty() && !namespaces.contains(namespace)) continue;
			PrefixGameTestTemplate prefix = testClass.getAnnotation(PrefixGameTestTemplate.class);
			boolean usePrefix = prefix == null || prefix.value();
			String className = testClass.getSimpleName().toLowerCase(Locale.ROOT);
			Method[] methods = testClass.getDeclaredMethods();
			Arrays.sort(methods, Comparator.comparing(Method::getName));
			for (Method method : methods) {
				GameTest test = method.getAnnotation(GameTest.class);
				if (test == null) continue;
				if (!Modifier.isStatic(method.getModifiers()) || method.getParameterCount() != 1
						|| method.getParameterTypes()[0] != GameTestHelper.class) {
					MainRegistry.LOGGER.warn("[HBM-M] GameTest {}#{} hat keine Signatur static (GameTestHelper)", testClass.getName(),
							method.getName());
					continue;
				}
				method.setAccessible(true);
				String templateNamespace = test.templateNamespace().isEmpty() ? namespace : test.templateNamespace();
				String template = usePrefix ? className + "." + test.template() : test.template();
				ResourceLocation structure = ResourceLocation.fromNamespaceAndPath(templateNamespace, sanitize(template));
				ResourceLocation id = ResourceLocation.fromNamespaceAndPath(namespace, sanitize(className + "/" + method.getName()));
				found.add(new Entry(id, method, test, structure));
			}
		}
		entries = found;
		return entries;
	}

	private static void invoke(Method method, GameTestHelper helper) {
		try {
			method.invoke(null, helper);
		} catch (InvocationTargetException e) {
			Throwable cause = e.getCause();
			if (cause instanceof RuntimeException runtime) throw runtime;
			if (cause instanceof Error error) throw error;
			throw new RuntimeException(cause);
		} catch (IllegalAccessException e) {
			throw new RuntimeException(e);
		}
	}

	private static Rotation rotation(int steps) {
		return switch (Math.floorMod(steps, 4)) {
			case 1 -> Rotation.CLOCKWISE_90;
			case 2 -> Rotation.CLOCKWISE_180;
			case 3 -> Rotation.COUNTERCLOCKWISE_90;
			default -> Rotation.NONE;
		};
	}

	private static String sanitize(String path) {
		return path.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_");
	}
}
