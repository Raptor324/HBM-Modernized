package com.hbm_m.network;

import java.util.ArrayList;
import java.util.List;

import com.hbm_m.item.ModItems;
import com.hbm_m.item.industrial.ItemAssemblyTemplate;
import com.hbm_m.network.C2SPacket;
import com.hbm_m.util.TemplateCraftingCosts;

import dev.architectury.networking.NetworkManager.PacketContext;

import net.minecraft.core.NonNullList;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

public class GiveTemplateC2SPacket implements C2SPacket {

    private final ItemStack recipeOutput;

    public GiveTemplateC2SPacket(ItemStack recipeOutput) {
        this.recipeOutput = recipeOutput;
    }

    // ── Serialization ─────────────────────────────────────────────────────────

    public static GiveTemplateC2SPacket decode(FriendlyByteBuf buf) {
        return new GiveTemplateC2SPacket(com.hbm_m.platform.recipe.RecipeHooks.readItem(buf));
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        com.hbm_m.platform.recipe.RecipeHooks.writeItem(buf, recipeOutput);
    }

    // ── Handler ───────────────────────────────────────────────────────────────

    public static void handle(GiveTemplateC2SPacket msg, PacketContext context) {
        context.queue(() -> {
            if (!(context.getPlayer() instanceof ServerPlayer player)) return;
            if (msg.recipeOutput == null || msg.recipeOutput.isEmpty()) return;

            if (player.isCreative()) handleCreativeMode(player, msg.recipeOutput);
            else                     handleSurvivalMode(player, msg.recipeOutput);
        });
    }

    // ── Логика креатива ───────────────────────────────────────────────────────

    private static void handleCreativeMode(ServerPlayer player, ItemStack recipeOutput) {
        ItemStack cleanOutput = new ItemStack(recipeOutput.getItem(), 1);
        if (isStamp(cleanOutput)) {
            player.getInventory().add(cleanOutput);
        } else {
            ItemStack newTemplate = new ItemStack(ModItems.ASSEMBLY_TEMPLATE.get());
            ItemAssemblyTemplate.writeRecipeOutput(newTemplate, cleanOutput);
            player.getInventory().add(newTemplate);
        }
    }

    // ── Логика выживания ──────────────────────────────────────────────────────

    /** Ueberlebensmodus: nur mit dem Ordner in der Hand, gegen Bezahlung (oeffentlich fuer GameTests). */
    public static void handleSurvivalMode(net.minecraft.world.entity.player.Player player, ItemStack recipeOutput) {
        if (recipeOutput == null || recipeOutput.isEmpty()) return;
        boolean holdingFolder = player.getMainHandItem().getItem() instanceof com.hbm_m.item.industrial.ItemTemplateFolder
                || player.getOffhandItem().getItem() instanceof com.hbm_m.item.industrial.ItemTemplateFolder;
        if (!holdingFolder) return;

        ItemStack cleanOutput = new ItemStack(recipeOutput.getItem(), 1);
        if (isStamp(cleanOutput)) handleStampCrafting(player, cleanOutput);
        else                       handleTemplateCrafting(player, cleanOutput);
    }

    private static void handleStampCrafting(net.minecraft.world.entity.player.Player player, ItemStack recipeOutput) {
        NonNullList<Ingredient> cost = TemplateCraftingCosts.getCostForStamp(recipeOutput);
        if (cost == null) return;

        if (tryConsume(player, cost)) {
            player.getInventory().add(new ItemStack(recipeOutput.getItem(), 1));
        }
    }

    private static void handleTemplateCrafting(net.minecraft.world.entity.player.Player player, ItemStack recipeOutput) {
        NonNullList<Ingredient> cost = TemplateCraftingCosts.getCostForTemplate(recipeOutput);
        if (cost == null) return;

        if (tryConsume(player, cost)) {
            ItemStack newTemplate = new ItemStack(ModItems.ASSEMBLY_TEMPLATE.get());
            ItemAssemblyTemplate.writeRecipeOutput(newTemplate, new ItemStack(recipeOutput.getItem(), 1));
            player.getInventory().add(newTemplate);
        }
    }

    // ── Вспомогательные методы ────────────────────────────────────────────────

    private static boolean tryConsume(net.minecraft.world.entity.player.Player player, NonNullList<Ingredient> cost) {
        List<ItemStack> simulatedInventory = new ArrayList<>();
        for (ItemStack stack : player.getInventory().items) {
            simulatedInventory.add(stack.copy());
        }

        // Симуляция
        ingredientLoop:
        for (Ingredient ingredient : cost) {
            for (ItemStack stackInSlot : simulatedInventory) {
                if (ingredient.test(stackInSlot)) {
                    stackInSlot.shrink(1);
                    continue ingredientLoop;
                }
            }
            return false; // Не хватает ресурсов
        }

        // Реальное списание
        for (Ingredient ingredient : cost) {
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack stackInSlot = player.getInventory().getItem(i);
                if (ingredient.test(stackInSlot)) {
                    stackInSlot.shrink(1);
                    break;
                }
            }
        }
        return true;
    }

    private static boolean isStamp(ItemStack stack) {
        return TemplateCraftingCosts.isStamp(stack);
    }

    // ── Send helper ───────────────────────────────────────────────────────────

    public static void sendToServer(ItemStack recipeOutput) {
        ModPacketHandler.sendToServer(ModPacketHandler.GIVE_TEMPLATE,
                new GiveTemplateC2SPacket(recipeOutput));
    }
}