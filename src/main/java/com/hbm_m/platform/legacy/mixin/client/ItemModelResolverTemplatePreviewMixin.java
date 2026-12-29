package com.hbm_m.platform.legacy.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.hbm_m.item.industrial.ItemAssemblyTemplate;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.world.item.ItemStack;

/**
 * [26.x] Montageschablone zeigt bei gedrücktem Shift das Ergebnis des Rezepts; Gegenstück zu
 * {@code MixinItemRendererTemplatePreview} (der alte {@code ItemRenderer} ist auf 26.x entfallen).
 */
@Mixin(ItemModelResolver.class)
public abstract class ItemModelResolverTemplatePreviewMixin {

	@ModifyVariable(method = "updateForTopItem", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private ItemStack hbm_m$templatePreview(ItemStack stack) {
		if (!(stack.getItem() instanceof ItemAssemblyTemplate)) return stack;
		Minecraft mc = Minecraft.getInstance();
		// Nur in Oberflächen: in der Welt ist Shift das Schleichen.
		if (mc.gui.screen() == null || !mc.hasShiftDown()) return stack;
		ItemStack output = ItemAssemblyTemplate.getRecipeOutput(stack);
		return output.isEmpty() ? stack : output;
	}
}
