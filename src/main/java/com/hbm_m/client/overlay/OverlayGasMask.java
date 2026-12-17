package com.hbm_m.client.overlay;

import com.hbm_m.item.gasmask.ArmorGasMaskItem;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
//? if forge {
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
//?}

/**
 * Полноэкранный оверлей противогаза: при ношении маски экран затягивает «дымкой»,
 * которая густеет по мере выработки фильтра (6 стадий).
 * Порт {@code ArmorGasMask.renderHelmetOverlay} (1.7.10).
 */
@OnlyIn(Dist.CLIENT)
public class OverlayGasMask {

    //? if forge {
    public static final IGuiOverlay OVERLAY = (gui, gfx, partialTick, screenWidth, screenHeight) ->
            render(gfx);
    //?}

    public static void render(GuiGraphics gfx) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.options.hideGui) {
            return;
        }
        // Оригинал: GuiIngameForge рисует helmet-хов только от первого лица (thirdPersonView == 0).
        if (!mc.options.getCameraType().isFirstPerson()) {
            return;
        }

        ItemStack head = player.getItemBySlot(EquipmentSlot.HEAD);
        // Маска-шлем на голове или маска в слоте лица Curios (опционально).
        ItemStack maskStack = head.getItem() instanceof ArmorGasMaskItem
                ? head
                : com.hbm_m.client.compat.curios.CuriosClientCompat.getFaceMask(player);
        if (maskStack.getItem() instanceof ArmorGasMaskItem mask) {
            renderGasmask(gfx, maskStack, mask);
            return;
        }
        // Шлем жёлтого костюма химзащиты: сплошная маска. Красный и серый шлемы оверлея не имеют (1.7.10 ArmorHazmat).
        if (head.getItem() instanceof com.hbm_m.item.hazmat.HazmatArmorItem hazmat
                && hazmat.getEquipmentSlot() == EquipmentSlot.HEAD
                && hazmat.variant == com.hbm_m.item.hazmat.HazmatArmorItem.Variant.YELLOW) {
            drawOverlay(gfx, ResourceLocation.fromNamespaceAndPath("hbm_m", HAZMAT_SUIT), gfx.guiWidth(), gfx.guiHeight());
        }
    }

    private static final String HAZMAT_SUIT = "textures/misc/overlay_hazmat.png";

    /** Оверлей противогаза (6 стадий замутнённости по прочности маски; MONO и OLDE без оверлея). */
    private static void renderGasmask(GuiGraphics gfx, ItemStack maskStack, ArmorGasMaskItem mask) {
        if (mask.variant != ArmorGasMaskItem.Variant.GAS_MASK && mask.variant != ArmorGasMaskItem.Variant.M65) {
            return;
        }
        String path = String.format(mask.variant.overlayPattern, durabilityStage(maskStack));
        drawOverlay(gfx, ResourceLocation.fromNamespaceAndPath("hbm_m", path), gfx.guiWidth(), gfx.guiHeight());
    }

    /** Стадия износа 0..5 по прочности самой маски (1.7.10 ArmorGasMask). */
    private static int durabilityStage(ItemStack maskStack) {
        int max = maskStack.getMaxDamage();
        if (max <= 0) return 0;
        return Math.min((int) ((double) maskStack.getDamageValue() / (double) max * 6.0D), 5);
    }


    private static void drawOverlay(GuiGraphics gfx, ResourceLocation texture, int width, int height) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        gfx.blit(texture, 0, 0, width, height, 0.0F, 0.0F, 1, 1, 1, 1);
        RenderSystem.disableBlend();
    }
}
