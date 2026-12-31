package com.hbm_m.platform.legacy.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

/**
 * [26.x] Base class for 1.21.1-style container GUIs. Stonecutter replaces
 * {@code extends AbstractContainerScreen<} with {@code extends LegacyContainerScreen<} (rule
 * {@code mc26_container_screen}).
 *
 * <p>Mapping:
 * <ul>
 *   <li>{@code render/renderBg/renderLabels/renderTooltip} &lt;- {@code extractRenderState/extractBackground/
 *       extractLabels/extractTooltip}</li>
 *   <li>{@code mouseClicked(x, y, button)}, {@code keyPressed(key, scan, mods)}, {@code charTyped(char, mods)} ... &lt;-
 *       26.x event variants</li>
 *   <li>{@code imageWidth/imageHeight} are final in 26.x; the fields here shadow them so
 *       {@code this.imageWidth = 200} in constructors still compiles. {@link #init()} recomputes
 *       {@code leftPos/topPos} from them.</li>
 * </ul>
 * {@code renderBackground(...)} is a no-op because 26.x draws the background itself.
 */
@SuppressWarnings("unused")
public abstract class LegacyContainerScreen<T extends AbstractContainerMenu> extends net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<T> {

    protected int imageWidth = 176;
    protected int imageHeight = 166;

    private int lastMouseModifiers;
    private boolean lastDoubleClick;

    protected LegacyContainerScreen(T menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - this.imageWidth) / 2;
        this.topPos = (this.height - this.imageHeight) / 2;
    }

    public int getXSize() {
        return imageWidth;
    }

    public int getYSize() {
        return imageHeight;
    }

    // ---------------------------------------------------------------- Rendering

    @Override
    public void extractRenderState(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        render(g, mouseX, mouseY, partialTick);
    }

    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void extractBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        renderBg(g, partialTick, mouseX, mouseY);
    }

    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
    }

    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    protected void extractLabels(GuiGraphics g, int mouseX, int mouseY) {
        renderLabels(g, mouseX, mouseY);
    }

    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        super.extractLabels(g, mouseX, mouseY);
    }

    @Override
    protected void extractTooltip(GuiGraphics g, int mouseX, int mouseY) {
        renderTooltip(g, mouseX, mouseY);
    }

    protected void renderTooltip(GuiGraphics g, int mouseX, int mouseY) {
        super.extractTooltip(g, mouseX, mouseY);
    }

    // ---------------------------------------------------------------- Input

    private MouseButtonEvent mouse(double x, double y, int button) {
        return new MouseButtonEvent(x, y, new MouseButtonInfo(button, lastMouseModifiers));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        lastMouseModifiers = event.modifiers();
        lastDoubleClick = doubleClick;
        return mouseClicked(event.x(), event.y(), event.button());
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return super.mouseClicked(mouse(mouseX, mouseY, button), lastDoubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        lastMouseModifiers = event.modifiers();
        return mouseReleased(event.x(), event.y(), event.button());
    }

    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return super.mouseReleased(mouse(mouseX, mouseY, button));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        lastMouseModifiers = event.modifiers();
        return mouseDragged(event.x(), event.y(), event.button(), dragX, dragY);
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return super.mouseDragged(mouse(mouseX, mouseY, button), dragX, dragY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        return keyPressed(event.key(), event.keycode(), event.modifiers());
    }

    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return super.keyPressed(new KeyEvent(keyCode, scanCode, modifiers));
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        return keyReleased(event.key(), event.keycode(), event.modifiers());
    }

    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        return super.keyReleased(new KeyEvent(keyCode, scanCode, modifiers));
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return charTyped((char) event.codepoint(), 0);
    }

    public boolean charTyped(char codePoint, int modifiers) {
        return super.charTyped(new CharacterEvent(codePoint));
    }
}
