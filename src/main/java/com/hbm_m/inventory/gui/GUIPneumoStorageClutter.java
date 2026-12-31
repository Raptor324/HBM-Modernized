package com.hbm_m.inventory.gui;

import com.hbm_m.blockentity.network.pneumatic.PneumoTubeBlockEntity;
import com.hbm_m.inventory.menu.PneumoStorageClutterMenu;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.network.PneumoStorageControlC2SPacket;
import com.hbm_m.network.PneumoStorageControlC2SPacket.Control;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 1:1 port of {@code GUIPneumoStorageClutter} (1.7.10), 200x235.
 *
 * <p>Six rows of nine slots. At the top right is the round compressed air gauge at (184, 25),
 * below it the pressure level selector at (174, 36): clicking it cycles the level and thus the
 * range at which terminals can still see this storage.</p>
 */
@OnlyIn(Dist.CLIENT)
public class GUIPneumoStorageClutter extends AbstractContainerScreen<PneumoStorageClutterMenu> {

    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            RefStrings.MODID, "textures/gui/storage/gui_pneumatic_clutter.png");

    /** Original: the selector is 20 by 8 in size and located at (174, 36). */
    private static final int SLIDER_X = 174;
    private static final int SLIDER_Y = 36;
    private static final int SLIDER_W = 20;
    private static final int SLIDER_H = 8;
    /** Original: the round compressed air gauge is at (184, 25). */
    private static final int GAUGE_X = 184;
    private static final int GAUGE_Y = 25;

    public GUIPneumoStorageClutter(PneumoStorageClutterMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 200;
        this.imageHeight = 235;
        // Original: the name is centered over 176, not the full width of 200.
        this.titleLabelX = 176 / 2 - font.width(title) / 2;
        this.titleLabelY = 5;
        this.inventoryLabelY = this.imageHeight - 96 + 2;
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        com.mojang.blaze3d.systems.RenderSystem.setShader(GameRenderer::getPositionTexShader);
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        guiGraphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight);

        var tank = menu.getBlockEntity().getTank();

        // Selector: four pixels to the right per pressure level.
        guiGraphics.blit(TEXTURE, leftPos + SLIDER_X + 4 * (tank.getPressure() - 1), topPos + SLIDER_Y,
                200, 0, 4, 8);

        double fill = tank.getMaxFill() > 0 ? (double) tank.getFill() / tank.getMaxFill() : 0D;
        GuiGaugeNeedle.draw(guiGraphics, leftPos + GAUGE_X, topPos + GAUGE_Y, fill,
                5, 2, 1, 0xCA6C43, 0xAB4223);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        com.hbm_m.client.GuiCompat.renderBackground(this, guiGraphics, mouseX, mouseY, partialTick);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.renderTooltip(guiGraphics, mouseX, mouseY);

        if (isOverSlider(mouseX, mouseY)) {
            int pressure = menu.getBlockEntity().getTank().getPressure();
            guiGraphics.renderComponentTooltip(font, List.of(
                    Component.translatable("gui.hbm_m.pneumo.pressure", pressure),
                    Component.translatable("gui.hbm_m.pneumo.range",
                            PneumoTubeBlockEntity.getRangeFromPressure(pressure)),
                    Component.translatable("gui.hbm_m.pneumo.pressure.hint")),
                    mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (isOverSlider((int) mouseX, (int) mouseY)) {
            PneumoStorageControlC2SPacket.send(menu.getBlockEntity().getBlockPos(), Control.PRESSURE);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean isOverSlider(int mouseX, int mouseY) {
        int localX = mouseX - leftPos;
        int localY = mouseY - topPos;
        return localX >= SLIDER_X && localX < SLIDER_X + SLIDER_W
                && localY >= SLIDER_Y && localY < SLIDER_Y + SLIDER_H;
    }
}
