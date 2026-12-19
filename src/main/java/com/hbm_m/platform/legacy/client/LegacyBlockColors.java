package com.hbm_m.platform.legacy.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.hbm_m.lib.RefStrings;

import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/**
 * [26.x] Block-Farben im Stil von 1.21.1: {@code BlockColor(state, level, pos, tintIndex)} und
 * {@code ColorHandlerRegistry.registerBlockColors(color, blocks...)}. In 26.x gibt es pro Tint-Index eine eigene
 * {@link BlockTintSource}; die alte Farbfunktion wird für die Indizes 0..{@value #TINT_INDICES} aufgefächert und bei
 * {@code RegisterColorHandlersEvent.BlockTintSources} registriert. Regel {@code mc26_block_colors}.
 */
@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
public final class LegacyBlockColors {

	/** Höchster Tint-Index der Modell-JSONs des Mods (Rohre nutzen 0 und 1). */
	public static final int TINT_INDICES = 3;

	@FunctionalInterface
	public interface BlockColor {
		int getColor(BlockState state, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos, int tintIndex);
	}

	private record Pending(BlockColor color, List<Supplier<? extends Block>> blocks) {}

	private static final List<Pending> PENDING = new ArrayList<>();

	private LegacyBlockColors() {}

	@SafeVarargs
	public static void registerBlockColors(BlockColor color, Supplier<? extends Block>... blocks) {
		PENDING.add(new Pending(color, List.of(blocks)));
	}

	public static void registerBlockColors(BlockColor color, Block... blocks) {
		List<Supplier<? extends Block>> suppliers = new ArrayList<>();
		for (Block b : blocks) suppliers.add(() -> b);
		PENDING.add(new Pending(color, suppliers));
	}

	@SubscribeEvent
	public static void onRegister(RegisterColorHandlersEvent.BlockTintSources event) {
		for (Pending p : PENDING) {
			List<BlockTintSource> sources = new ArrayList<>(TINT_INDICES + 1);
			for (int i = 0; i <= TINT_INDICES; i++) sources.add(source(p.color(), i));
			Block[] blocks = p.blocks().stream().map(Supplier::get).toArray(Block[]::new);
			event.register(sources, blocks);
		}
	}

	/** 1.21.1 lieferte RGB ohne Alpha; 26.x wertet ARGB aus (Alpha 0 wäre unsichtbar). */
	private static int opaque(int color) {
		return (color & 0xFF000000) == 0 ? color | 0xFF000000 : color;
	}

	/** {@code BlockColors#getColor(state, level, pos, tintIndex)} aus 1.21.1; ohne Farbquelle {@code -1} (weiß). */
	public static int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos, int tintIndex) {
		BlockTintSource source = net.minecraft.client.Minecraft.getInstance().getBlockColors().getTintSource(state, tintIndex);
		return source != null ? source.colorInWorld(state, level, pos) : -1;
	}

	private static BlockTintSource source(BlockColor color, int tintIndex) {
		return new BlockTintSource() {
			@Override
			public int color(BlockState state) {
				return opaque(color.getColor(state, null, null, tintIndex));
			}

			@Override
			public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
				return opaque(color.getColor(state, level, pos, tintIndex));
			}
		};
	}
}
