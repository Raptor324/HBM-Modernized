package com.hbm_m.platform.legacy.mixin;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm_m.platform.legacy.LegacyBlockHooks;
import com.hbm_m.platform.legacy.LegacyItemHooks;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/** [26.x] Leitet die neue {@code appendHoverText} an die alte List-Variante weiter (siehe {@link LegacyItemHooks}). */
@Mixin(Item.class)
public abstract class ItemLegacyHooksMixin implements LegacyItemHooks {

	@Inject(method = "appendHoverText", at = @At("TAIL"))
	private void hbm_m$legacyHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
			Consumer<Component> builder, TooltipFlag flag, CallbackInfo ci) {
		List<Component> lines = new ArrayList<>();
		// Wie BlockItem#appendHoverText in 1.21.1: zuerst der Block, dann das Item.
		if ((Object) this instanceof BlockItem blockItem) {
			((LegacyBlockHooks) blockItem.getBlock()).appendHoverText(stack, context, lines, flag);
		}
		this.appendHoverText(stack, context, lines, flag);
		lines.forEach(builder);
	}
}
