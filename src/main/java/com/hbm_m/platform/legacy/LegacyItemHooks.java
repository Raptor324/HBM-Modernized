package com.hbm_m.platform.legacy;

import java.util.List;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * [26.x] Alte {@code Item}-Hooks (1.21.1), deren Signatur sich geändert hat.
 *
 * <p>Per Interface-Injection ({@code aw/26.3.interfaces.json}) sieht der Compiler dieses Interface auf {@code Item};
 * zur Laufzeit hängt es {@link com.hbm_m.platform.legacy.mixin.ItemLegacyHooksMixin} an, das die alte
 * {@code appendHoverText(..., List, ...)} am Ende der neuen ({@code TooltipDisplay}, {@code Consumer}) aufruft.
 */
public interface LegacyItemHooks {

	default void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
	}
}
