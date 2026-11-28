package com.hbm_m.platform.legacy.mixin;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm_m.platform.legacy.LegacyBlockHooks;
import com.hbm_m.platform.legacy.LegacyItemHooks;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/** [26.x] Leitet die neue {@code appendHoverText} an die alte List-Variante weiter (siehe {@link LegacyItemHooks}). */
@Mixin(Item.class)
public abstract class ItemLegacyHooksMixin implements LegacyItemHooks, com.hbm_m.platform.legacy.LegacyItemClientHooks {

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

	/** Überschreibt NeoForges {@code IItemExtension#getCraftingRemainder(ItemInstance)} für die alten Overrides. */
	public net.minecraft.world.item.ItemStackTemplate getCraftingRemainder(net.minecraft.world.item.ItemInstance instance) {
		if (instance instanceof ItemStack stack) {
			if (!this.hasCraftingRemainingItem(stack)) {
				return null;
			}
			ItemStack remainder = this.getCraftingRemainingItem(stack);
			return remainder.isEmpty() ? null : net.minecraft.world.item.ItemStackTemplate.fromNonEmptyStack(remainder);
		}
		return ((Item) (Object) this).getCraftingRemainder();
	}

	@Inject(method = "getName", at = @At("RETURN"), cancellable = true)
	private void hbm_m$legacyName(ItemStack stack, CallbackInfoReturnable<Component> cir) {
		String legacy = this.getDescriptionId(stack);
		if (legacy != null && !legacy.equals(((Item) (Object) this).getDescriptionId())) {
			cir.setReturnValue(Component.translatable(legacy));
		}
	}

	@Inject(method = "inventoryTick", at = @At("TAIL"))
	private void hbm_m$legacyInventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot, CallbackInfo ci) {
		int slotId = -1;
		boolean selected = slot == EquipmentSlot.MAINHAND;
		if (entity instanceof Player player) {
			Inventory inventory = player.getInventory();
			for (int i = 0; i < inventory.getContainerSize(); i++) {
				if (inventory.getItem(i) == stack) {
					slotId = i;
					selected = i == inventory.getSelectedSlot();
					break;
				}
			}
		}
		this.inventoryTick(stack, level, entity, slotId, selected);
	}

	@Inject(method = "hurtEnemy", at = @At("HEAD"))
	private void hbm_m$legacyHurtEnemy(ItemStack stack, net.minecraft.world.entity.LivingEntity target,
			net.minecraft.world.entity.LivingEntity attacker, CallbackInfo ci) {
		this.hbm_mHurtEnemy(stack, target, attacker);
	}
}
