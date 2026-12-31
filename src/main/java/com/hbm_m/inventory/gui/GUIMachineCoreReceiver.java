package com.hbm_m.inventory.gui;

import com.hbm_m.blockentity.machines.MachineCoreReceiverBlockEntity;
import com.hbm_m.client.GuiCompat;
import com.hbm_m.inventory.menu.MachineCoreReceiverMenu;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.util.EnergyFormatter;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 1:1 port of {@code GUICoreReceiver} (1.7.10), 176x166.
 *
 * <p>On the left is the cryogel tank at (8, 17), next to it the two numbers that matter: what
 * arrived as beam energy this tick, and what the receiver produces from it - five thousand times that. From
 * these two lines you can see whether a setup pays off.</p>
 *
 * <p>The tank level is drawn as a colored rectangle because the original texture provides
 * no dedicated UV coordinates for it.
 */
@OnlyIn(Dist.CLIENT)
public class GUIMachineCoreReceiver extends GuiInfoScreen<MachineCoreReceiverMenu> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "textures/gui/dfc/gui_receiver.png");

    private final MachineCoreReceiverBlockEntity receiver;

    public GUIMachineCoreReceiver(MachineCoreReceiverMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.receiver = menu.getBlockEntity();
        this.imageWidth = 176;
        this.imageHeight = 166;
        this.inventoryLabelY = this.imageHeight - 96 + 2;
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        guiGraphics.blit(TEXTURE, this.leftPos, this.topPos, 0, 0, this.imageWidth, this.imageHeight);

        // Original: receiver.tank.renderTank(guiLeft + 8, guiTop + 69, ..., 16, 52) - port renderTank expects the top edge
        if (receiver != null) { // тайл может отсутствовать в реплее Flashback
            receiver.getCoolantTank().renderTank(guiGraphics, this.leftPos + 8, this.topPos + 69 - 52, 16, 52);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        Component name = this.title;
        guiGraphics.drawString(this.font, name, this.imageWidth / 2 - this.font.width(name) / 2, 6, 4210752, false);

        if (receiver != null) {
            // 1:1 from the original: input in Spk, output at 5,000x as HE.
            guiGraphics.drawString(this.font, "Input:", 40, 25, 0xFF7F7F, false);
            guiGraphics.drawString(this.font,
                    EnergyFormatter.format(receiver.getJoules()) + "Spk", 50, 35, 0xFF7F7F, false);
            guiGraphics.drawString(this.font, "Output:", 40, 45, 0xFF7F7F, false);
            guiGraphics.drawString(this.font,
                    EnergyFormatter.format(receiver.getJoules() * MachineCoreReceiverBlockEntity.HE_PER_SPK) + "HE",
                    50, 55, 0xFF7F7F, false);
        }

        guiGraphics.drawString(this.font, this.playerInventoryTitle, 8, this.inventoryLabelY, 4210752, false);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        com.hbm_m.client.GuiCompat.renderBackground(this, guiGraphics, mouseX, mouseY, partialTick);
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        if (receiver != null) { // тайл может отсутствовать в реплее Flashback
            receiver.getCoolantTank().renderTankInfo(guiGraphics, this.font, mouseX, mouseY, leftPos + 8, topPos + 17, 16, 52);
        }

        this.renderTooltip(guiGraphics, mouseX, mouseY);
    }
}
