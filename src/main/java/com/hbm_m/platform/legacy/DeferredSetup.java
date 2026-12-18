package com.hbm_m.platform.legacy;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.DefaultDataComponentsBoundEvent;

/**
 * [26.x] Setup-Schritte, die {@code ItemStack}s bauen. In 26.x werden die Item-Komponenten erst beim Laden der
 * Datenpakete gebunden (vorher wirft {@code new ItemStack} "Components not bound yet"). Solche Schritte laufen deshalb
 * einmalig beim ersten {@link DefaultDataComponentsBoundEvent} - oder sofort, falls die Komponenten schon gebunden sind.
 */
public final class DeferredSetup {

	private static final Logger LOGGER = LogUtils.getLogger();
	private static final List<Runnable> PENDING = new ArrayList<>();
	private static boolean done;

	static {
		NeoForge.EVENT_BUS.addListener(DeferredSetup::onComponentsBound);
	}

	private DeferredSetup() {}

	public static synchronized void runWhenComponentsBound(String name, Runnable step) {
		Runnable named = () -> {
			try {
				step.run();
			} catch (RuntimeException e) {
				LOGGER.error("[hbm_m] Verzoegerter Setup-Schritt '{}' fehlgeschlagen", name, e);
			}
		};
		if (done || Items.STONE.builtInRegistryHolder().areComponentsBound()) {
			named.run();
		} else {
			PENDING.add(named);
		}
	}

	private static synchronized void onComponentsBound(DefaultDataComponentsBoundEvent event) {
		if (done) return;
		done = true;
		LOGGER.info("[hbm_m] Item-Komponenten gebunden, fuehre {} verzoegerte Setup-Schritte aus", PENDING.size());
		PENDING.forEach(Runnable::run);
		PENDING.clear();
	}
}
