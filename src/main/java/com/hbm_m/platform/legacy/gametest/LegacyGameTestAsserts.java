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

/** [26.x] Kleine Ersatzaufrufe für GameTest-Code aus 1.20.1/1.21.1 (Regel {@code mc26_gametest}). */
public final class LegacyGameTestAsserts {

	private LegacyGameTestAsserts() {}

	/** {@code new GameTestAssertException(String)} gibt es nicht mehr (jetzt Component + Tick). */
	public static net.minecraft.gametest.framework.GameTestAssertException of(String message) {
		return new net.minecraft.gametest.framework.GameTestAssertException(Component.literal(String.valueOf(message)), 0);
	}

	/** Alt {@code helper.getBlockEntity(pos)}: Block-Entity am relativen Ort oder {@code null}. */
	@SuppressWarnings("unchecked")
	public static <T extends BlockEntity> T blockEntity(GameTestHelper helper, BlockPos relative) {
		return (T) helper.getLevel().getBlockEntity(helper.absolutePos(relative));
	}

	/** Alt {@code recipe.getResultItem(registries)}: erstes Ergebnis aus der Rezeptanzeige. */
	public static ItemStack resultItem(Recipe<?> recipe, Level level) {
		for (RecipeDisplay display : recipe.display()) {
			ItemStack stack = display.result().resolveForFirstStack(SlotDisplayContext.fromLevel(level));
			if (!stack.isEmpty()) return stack;
		}
		return ItemStack.EMPTY;
	}
}
