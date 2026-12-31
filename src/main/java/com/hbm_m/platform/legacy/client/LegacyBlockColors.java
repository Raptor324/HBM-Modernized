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
 * [26.x] 1.21.1-style block colors: {@code BlockColor(state, level, pos, tintIndex)} and
 * {@code ColorHandlerRegistry.registerBlockColors(color, blocks...)}. In 26.x each tint index has its own
 * {@link BlockTintSource}; the legacy color function is fanned out for indices 0..{@value #TINT_INDICES} and registered
 * on {@code RegisterColorHandlersEvent.BlockTintSources}. Rule {@code mc26_block_colors}.
 */
@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
public final class LegacyBlockColors {

	/** Highest tint index in the mod's model JSONs (pipes use 0 and 1). */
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

	/** 1.21.1 returned RGB without alpha; 26.x evaluates ARGB (alpha 0 would be invisible). */
	private static int opaque(int color) {
		return (color & 0xFF000000) == 0 ? color | 0xFF000000 : color;
	}

	/** {@code BlockColors#getColor(state, level, pos, tintIndex)} from 1.21.1; {@code -1} (white) when no color source is present. */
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
