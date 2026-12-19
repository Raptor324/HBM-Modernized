package com.hbm_m.platform.legacy;

import java.util.Comparator;

import com.hbm_m.lib.RefStrings;

import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.ChunkPos;

/**
 * [26.x] {@code TicketType<T>} im Stil von 1.21.1. In 26.x sind Ticket-Typen nicht mehr generisch, werden in
 * {@code Registries.TICKET_TYPE} registriert und Tickets tragen keinen Wert mehr. Die alten Typen bilden auf zwei
 * eigene Typen ab: dauerhaft ({@code hbm_m:legacy}) oder mit Ablaufzeit ({@code hbm_m:legacy_temporary}, 100 Ticks).
 * Der Wert (UUID/ChunkPos) wird ignoriert; {@link #remove} entfernt ein Ticket gleichen Typs, gleicher Position und
 * gleichen Radius. Regel {@code mc26_tickets}.
 */
public final class TicketType<T> {

	private static final int FLAGS = net.minecraft.server.level.TicketType.FLAG_LOADING | net.minecraft.server.level.TicketType.FLAG_SIMULATION;

	private static final DeferredRegister<net.minecraft.server.level.TicketType> TYPES =
			DeferredRegister.create(RefStrings.MODID, Registries.TICKET_TYPE);
	private static final RegistrySupplier<net.minecraft.server.level.TicketType> FEATURES = TYPES.register("blast_features",
			() -> new net.minecraft.server.level.TicketType(net.minecraft.server.level.TicketType.NO_TIMEOUT,
					net.minecraft.server.level.TicketType.FLAG_LOADING));
	private static final RegistrySupplier<net.minecraft.server.level.TicketType> LEGACY = TYPES.register("legacy",
			() -> new net.minecraft.server.level.TicketType(net.minecraft.server.level.TicketType.NO_TIMEOUT, FLAGS));
	private static final RegistrySupplier<net.minecraft.server.level.TicketType> LEGACY_TEMPORARY = TYPES.register("legacy_temporary",
			() -> new net.minecraft.server.level.TicketType(100L, FLAGS));

	/** Aus {@code ModWorldGen.register()} (26er-Zweig). */
	public static void register() {
		TYPES.register();
	}

	private final String name;
	private final boolean temporary;

	private TicketType(String name, boolean temporary) {
		this.name = name;
		this.temporary = temporary;
	}

	public static <T> TicketType<T> create(String name, Comparator<T> comparator) {
		return new TicketType<>(name, false);
	}

	public static <T> TicketType<T> create(String name, Comparator<T> comparator, int lifespan) {
		return new TicketType<>(name, lifespan > 0);
	}

	public net.minecraft.server.level.TicketType vanilla() {
		if ("hbm_m_blast_features".equals(name)) return FEATURES.get();
		return (temporary ? LEGACY_TEMPORARY : LEGACY).get();
	}

	@Override
	public String toString() {
		return name;
	}

	public static <T> void add(ServerChunkCache cache, TicketType<T> type, ChunkPos pos, int radius, T value) {
		cache.addTicketWithRadius(type.vanilla(), pos, radius);
	}

	public static <T> void remove(ServerChunkCache cache, TicketType<T> type, ChunkPos pos, int radius, T value) {
		cache.removeTicketWithRadius(type.vanilla(), pos, radius);
	}

	/** Vanilla-Typen (z. B. {@code TicketType.FORCED}) direkt. */
	public static void add(ServerChunkCache cache, net.minecraft.server.level.TicketType type, ChunkPos pos, int radius, Object value) {
		cache.addTicketWithRadius(type, pos, radius);
	}

	public static void remove(ServerChunkCache cache, net.minecraft.server.level.TicketType type, ChunkPos pos, int radius, Object value) {
		cache.removeTicketWithRadius(type, pos, radius);
	}
}
