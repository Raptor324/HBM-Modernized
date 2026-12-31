package com.hbm_m.inventory.gui;

import com.hbm_m.inventory.fluid.tank.FluidTank;
import com.hbm_m.inventory.menu.FluidTankMenu;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.network.FluidTankModePacket;
import com.hbm_m.network.ModPacketHandler;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import dev.architectury.fluid.FluidStack;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Единый GUI для всех жидкостных бочек и Orbus — как в 1.7.10, где все варианты
 * использовали один {@code GUIBarrel}/{@code GUIMachineFluidTank}.
 * Вместимость танка читается из block entity через меню, поэтому классу не нужны
 * варианты под каждый тип бочки.
 */
@OnlyIn(Dist.CLIENT)
public class GUIFluidTank extends AbstractContainerScreen<FluidTankMenu> {

    private static final ResourceLocation TEXTURE_TANK = ResourceLocation.fromNamespaceAndPath(MainRegistry.MOD_ID, "textures/gui/storage/gui_tank.png");
    /** Паритет NEXT ScreenBarrel: бочки (BarrelTankBlock) рисуются своим фоном, орбус/большой бак — gui_tank. */
    private static final ResourceLocation TEXTURE_BARREL = ResourceLocation.fromNamespaceAndPath(MainRegistry.MOD_ID, "textures/gui/storage/gui_barrel.png");

    private ResourceLocation texture() {
        if (menu.blockEntity != null
                && menu.blockEntity.getBlockState().getBlock() instanceof com.hbm_m.block.machines.BarrelTankBlock) {
            return TEXTURE_BARREL;
        }
        return TEXTURE_TANK;
    }

    private final int tankX = 71;
    private final int tankY = 17;
    private final int tankWidth = 34;
    private final int tankHeight = 52;

    private static final int MODE_BUTTON_X = 151;
    private static final int MODE_BUTTON_Y = 34;
    private static final int MODE_BUTTON_SIZE = 18;
    /** Паритет NEXT ScreenBarrel.BTN_HIT_Y = 35: клик-тест на 1px ниже отрисованной кнопки (кнопка/тултип — на 34). */
    private static final int MODE_BUTTON_HIT_Y = 35;

    /**
     * Ряд иконки режима в текстуре = нумерация режимов 1.7.10 (0=input, 1=buffer,
     * 2=output, 3=off), совпадающая с логической после выравнивания на оригинал.
     */
    private static int modeButtonSpriteRow(int logicalMode) {
        return logicalMode;
    }

    public GUIFluidTank(FluidTankMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        com.hbm_m.client.GuiCompat.renderBackground(this, guiGraphics, mouseX, mouseY, partialTick);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        renderTooltip(guiGraphics, mouseX, mouseY);

        if (menu.blockEntity != null) {
            getTank().renderTankInfo(guiGraphics, this.font, mouseX, mouseY, this.leftPos + tankX, this.topPos + tankY, tankWidth, tankHeight);
        }
        renderModeButtonTooltip(guiGraphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        guiGraphics.blit(texture(), this.leftPos, this.topPos, 0, 0, this.imageWidth, this.imageHeight);

        int mode = menu.getMode();
        int spriteRow = modeButtonSpriteRow(mode);
        guiGraphics.blit(texture(), this.leftPos + MODE_BUTTON_X, this.topPos + MODE_BUTTON_Y,
                176, spriteRow * MODE_BUTTON_SIZE, MODE_BUTTON_SIZE, MODE_BUTTON_SIZE);

        if (menu.blockEntity != null) { // тайл может отсутствовать в реплее Flashback
            getTank().renderTank(guiGraphics, this.leftPos + tankX, this.topPos + tankY, tankWidth, tankHeight);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.drawString(this.font, this.title, this.imageWidth / 2 - this.font.width(this.title) / 2, 6, 0x404040, false);
        guiGraphics.drawString(this.font, this.playerInventoryTitle, 8, this.imageHeight - 96 + 2, 0x404040, false);
    }

    private FluidTank getTank() {
        // Read full 32-bit fill directly from the synced BlockEntity tank so large tanks
        // (Orbus 512k, BAT9000 2M, Big-Ass Tank 16M) are never truncated by 16-bit ContainerData.
        if (menu.blockEntity != null) {
            return menu.blockEntity.getFluidTank();
        }
        FluidStack synced = menu.getFluid();
        Fluid type = synced.isEmpty() ? menu.getTankTypeFluid() : synced.getFluid();
        FluidTank dummy = new FluidTank(type, 256_000);

        int amount = synced.isEmpty() ? 0 : (int) Math.min(Integer.MAX_VALUE, synced.getAmount());
        if (amount > 0 && type != null && type != Fluids.EMPTY) {
            dummy.setFluid(type, amount);
        }
        dummy.withPressure(menu.getPressure());
        return dummy;
    }

    private void renderModeButtonTooltip(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        if (isHovering(MODE_BUTTON_X, MODE_BUTTON_Y, MODE_BUTTON_SIZE, MODE_BUTTON_SIZE, mouseX, mouseY)) {
            int mode = menu.getMode();
            String key = "gui.hbm_m.fluid_tank.mode." + mode;
            guiGraphics.renderTooltip(this.font, Component.translatable(key), mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // Паритет NEXT ScreenBarrel/ScreenMachineFluidTank.mouseClicked: режим циклится только ЛКМ.
        if (button == 0
                && isHovering(MODE_BUTTON_X, MODE_BUTTON_HIT_Y, MODE_BUTTON_SIZE, MODE_BUTTON_SIZE, (int) mouseX, (int) mouseY)) {
        if (menu.blockEntity != null) {
            ModPacketHandler.sendToServer(ModPacketHandler.FLUID_TANK_MODE,
                    new FluidTankModePacket(menu.blockEntity.getBlockPos()));
            playClick();
            return true;
        }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** Паритет NEXT ScreenBarrel.playClick: UI-клик после отправки пакета режима. */
    private void playClick() {
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    private boolean isHovering(int x, int y, int w, int h, int mouseX, int mouseY) {
        return mouseX >= this.leftPos + x && mouseX < this.leftPos + x + w &&
                mouseY >= this.topPos + y && mouseY < this.topPos + y + h;
    }
}
