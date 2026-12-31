package com.hbm_m.platform.legacy;

import java.util.List;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * [26.x] {@code Block#appendHoverText} (1.21.1) no longer exists in 26.x.
 *
 * <p>Via interface injection ({@code aw/26.3.interfaces.json}), the compiler sees this interface on {@code Block};
 * at runtime, {@link com.hbm_m.platform.legacy.mixin.BlockLegacyHooksMixin} attaches it. It is called as in
 * 1.21.1 from the tooltip of {@code BlockItem} ({@link com.hbm_m.platform.legacy.mixin.ItemLegacyHooksMixin}).
 */
public interface LegacyBlockHooks {

	default void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
	}
}
