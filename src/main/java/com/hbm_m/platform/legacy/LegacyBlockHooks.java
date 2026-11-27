package com.hbm_m.platform.legacy;

import java.util.List;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * [26.x] {@code Block#appendHoverText} (1.21.1) gibt es in 26.x nicht mehr.
 *
 * <p>Per Interface-Injection ({@code aw/26.3.interfaces.json}) sieht der Compiler dieses Interface auf {@code Block};
 * zur Laufzeit hängt es {@link com.hbm_m.platform.legacy.mixin.BlockLegacyHooksMixin} an. Aufgerufen wird es wie in
 * 1.21.1 aus dem Tooltip des {@code BlockItem} ({@link com.hbm_m.platform.legacy.mixin.ItemLegacyHooksMixin}).
 */
public interface LegacyBlockHooks {

	default void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
	}
}
