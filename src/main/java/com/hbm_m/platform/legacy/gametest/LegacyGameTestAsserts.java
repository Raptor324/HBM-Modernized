package com.hbm_m.platform.legacy.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/** [26.x] Small replacement helpers for GameTest code from 1.20.1/1.21.1 (rule {@code mc26_gametest}). */
public final class LegacyGameTestAsserts {

	private LegacyGameTestAsserts() {}

	/** {@code new GameTestAssertException(String)} no longer exists (now Component + tick). */
	public static net.minecraft.gametest.framework.GameTestAssertException of(String message) {
		return new net.minecraft.gametest.framework.GameTestAssertException(Component.literal(String.valueOf(message)), 0);
	}

	/** Legacy {@code helper.getBlockEntity(pos)}: block entity at the relative position, or {@code null}. */
	@SuppressWarnings("unchecked")
	public static <T extends BlockEntity> T blockEntity(GameTestHelper helper, BlockPos relative) {
		return (T) helper.getLevel().getBlockEntity(helper.absolutePos(relative));
	}

	/** Legacy {@code recipe.getResultItem(registries)}: first result from the recipe display. */
	public static ItemStack resultItem(Recipe<?> recipe, Level level) {
		for (RecipeDisplay display : recipe.display()) {
			ItemStack stack = display.result().resolveForFirstStack(SlotDisplayContext.fromLevel(level));
			if (!stack.isEmpty()) return stack;
		}
		return ItemStack.EMPTY;
	}
}
