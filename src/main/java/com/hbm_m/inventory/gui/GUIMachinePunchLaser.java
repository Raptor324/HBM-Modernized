package com.hbm_m.inventory.gui;

import com.hbm_m.blockentity.machines.MachinePunchLaserBlockEntity;
import com.hbm_m.client.GuiCompat;
import com.hbm_m.inventory.menu.MachinePunchLaserMenu;
import com.hbm_m.lib.RefStrings;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/** PL-5000 GUI: nitrogen and CO2 tanks on the left, tool/material/finished part, power on the right. */
@OnlyIn(Dist.CLIENT)
public class GUIMachinePunchLaser extends GuiInfoScreen<MachinePunchLaserMenu> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "textures/gui/processing/gui_punch_laser.png");

    private final MachinePunchLaserBlockEntity laser;

    public GUIMachinePunchLaser(MachinePunchLaserMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.laser = menu.getBlockEntity();
        this.imageWidth = 176;
        this.imageHeight = 204;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        g.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        if (laser == null) return;

        int power = (int) Math.min(52, laser.getEnergyStored() * 52L / Math.max(laser.getMaxEnergyStored(), 1L));
        if (power > 0) g.blit(TEXTURE, leftPos + 152, topPos + 70 - power, 176, 52 - power, 16, power);

        int progress = laser.getProgressScaled(33);
        if (progress > 0) g.blit(TEXTURE, leftPos + 84, topPos + 46, 192, 0, progress, 14);

        if (laser.working) g.blit(TEXTURE, leftPos + 156, topPos + 4, 176, 52, 9, 12);

        laser.nitrogen.renderTank(g, leftPos + 8, topPos + 70, 16, 52);
        laser.co2.renderTank(g, leftPos + 26, topPos + 70, 16, 52);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, imageWidth / 2 - font.width(title) / 2 + 10, 6, 0x404040, false);
        g.drawString(font, playerInventoryTitle, 8, imageHeight - 96 + 2, 0x404040, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        GuiCompat.renderBackground(this, g, mouseX, mouseY, partialTick);
        super.render(g, mouseX, mouseY, partialTick);

        if (laser != null) {
            drawElectricityInfo(g, mouseX, mouseY, 152, 18, 16, 52, laser.getEnergyStored(), laser.getMaxEnergyStored());
            if (isPointInRect(8, 18, 16, 52, mouseX, mouseY))
                laser.nitrogen.renderTankInfo(g, font, mouseX, mouseY, leftPos + 8, topPos + 18, 16, 52);
            if (isPointInRect(26, 18, 16, 52, mouseX, mouseY))
                laser.co2.renderTankInfo(g, font, mouseX, mouseY, leftPos + 26, topPos + 18, 16, 52);
            drawCustomInfoStat(g, mouseX, mouseY, 84, 46, 33, 14, mouseX, mouseY,
                    Component.translatable("gui.hbm_m.punch_laser.cycle", laser.progress, laser.processTime),
                    Component.translatable("gui.hbm_m.punch_laser.gas",
                            MachinePunchLaserBlockEntity.N2_PER_OP, MachinePunchLaserBlockEntity.CO2_PER_OP));
        }
        renderTooltip(g, mouseX, mouseY);
    }
}
