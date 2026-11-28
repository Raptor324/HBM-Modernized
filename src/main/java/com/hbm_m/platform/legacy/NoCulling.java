package com.hbm_m.platform.legacy;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.world.entity.Entity;

/** [26.x] Entities mit dem alten {@code noCulling = true} (schwache Referenzen, threadsicher). */
public final class NoCulling {

	private static final Set<Entity> ENTITIES = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

	private NoCulling() {}

	public static void set(Entity entity, boolean noCulling) {
		if (noCulling) {
			ENTITIES.add(entity);
		} else {
			ENTITIES.remove(entity);
		}
	}

	public static boolean isSet(Entity entity) {
		return ENTITIES.contains(entity);
	}
}
