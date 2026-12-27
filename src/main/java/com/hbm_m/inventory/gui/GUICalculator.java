package com.hbm_m.inventory.gui;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

import org.lwjgl.glfw.GLFW;

import com.hbm_m.qmaw.GuiQMAW;
import com.hbm_m.qmaw.QMAWLoader;
import com.hbm_m.qmaw.QuickManualAndWiki;
import com.hbm_m.util.Calculator;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * 1:1-Port von {@code GUIScreenCalculator} (Taste N): Eingabezeile, Live-Ergebnis, sechs Zeilen
 * Verlauf (Pfeil hoch/runter waehlen, Enter uebernimmt), Tab schaltet in den QMAW-Suchmodus.
 */
public class GUICalculator extends Screen {

    private static final int xSize = 220;
    private static final int ySize = 50;
    private static final int borderWidth = 2;
    private static final int BORDER_COLOR = 0xFF2d2d2d;
    private static final int FILL_COLOR = 0xFF3d3d3d;
    private static final int SELECT_COLOR = 0xFF111111;
    private static final int QMAW_ENTRY_Y_SPACING = 7;
    private static final int KEY_TAB = 258;
    private static final int KEY_DELETE = 261;
    private static final int maxHistory = 6;

    private EditBox inputField;
    private int selectedHist = -1;
    private static final Deque<String[]> history = new ArrayDeque<>();
    private static final List<String> qmawHistory = new ArrayList<>(maxHistory);
    private final List<String> qmawResults = new ArrayList<>();
    private static boolean qmawMode = false;
    private String latestResult = "?";
    private String lastInput = "";

    public GUICalculator() {
        super(Component.empty());
    }

    public static void open() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.closeContainer();
        mc.setScreen(new GUICalculator());
    }

    private int startX() {
        return (width - xSize) / 2;
    }

    private int startY() {
        return (height - (ySize + (font.lineHeight + 4) * maxHistory)) / 2;
    }

    private boolean isInputEmpty() {
        return inputField.getValue().isEmpty();
    }

    @Override
    protected void init() {
        int x = startX();
        int y = startY();
        inputField = new EditBox(font, x + 5, y + 14, 210, 13, Component.empty());
        inputField.setTextColor(-1);
        inputField.setCanLoseFocus(false);
        inputField.setFocused(true);
        inputField.setMaxLength(1000);
        inputField.setResponder(s -> {
            if (qmawMode) updateQMAWSearch();
            else recalc();
        });
        addRenderableWidget(inputField);
        setFocused(inputField);
        inputField.setFocused(true);
        if (qmawMode) updateQMAWSearch();
    }

    private String sanitized() {
        return inputField.getValue().replaceAll("[^\\d+\\-*/%^!.()\\sA-Za-z]+", "");
    }

    private void recalc() {
        String input = sanitized();
        if (input.isEmpty()) {
            latestResult = "?";
            return;
        }
        try {
            latestResult = Double.toString(Calculator.evaluateExpression(input));
        } catch (Exception e) {
            latestResult = e.toString();
        }
    }

    private void updateQMAWSearch() {
        String raw = inputField.getValue();
        String query = raw.toLowerCase(Locale.ROOT);
        if (!raw.equalsIgnoreCase(lastInput)) {
            qmawResults.clear();
            lastInput = raw;
            for (QuickManualAndWiki qmaw : QMAWLoader.sortedPages) {
                if (qmaw.getTitle().toLowerCase(Locale.ROOT).contains(query)) {
                    qmawResults.add(qmaw.name);
                }
            }
        }
        sortQMAWResults(query, qmawResults);
    }

    private static void sortQMAWResults(String search, List<String> results) {
        results.sort((s1, s2) -> {
            QuickManualAndWiki q1 = QMAWLoader.qmaw.get(s1);
            QuickManualAndWiki q2 = QMAWLoader.qmaw.get(s2);
            String title1 = q1 != null ? q1.getTitle() : s1;
            String title2 = q2 != null ? q2.getTitle() : s2;
            boolean starts1 = title1.toLowerCase(Locale.ROOT).startsWith(search);
            boolean starts2 = title2.toLowerCase(Locale.ROOT).startsWith(search);
            return starts1 && !starts2 ? -1 : !starts1 && starts2 ? 1 : title1.compareTo(title2);
        });
    }

    private void selectedHistSanityCheck() {
        int size = qmawMode ? (isInputEmpty() ? qmawHistory.size() : qmawResults.size()) : history.size();
        selectedHist = Mth.clamp(selectedHist, -1, Math.min(size, maxHistory) - 1);
    }

    private void executeCalcEnter() {
        String input = sanitized();
        selectedHistSanityCheck();
        if (selectedHist != -1) {
            input = new ArrayList<>(history).get(selectedHist)[0];
            inputField.setValue(input);
            selectedHist = -1;
        } else {
            try {
                double result = Calculator.evaluateExpression(input);
                history.addFirst(new String[] { input, Double.toString(result) });
                if (history.size() > maxHistory) history.removeLast();
                String plain = new BigDecimal(result, MathContext.DECIMAL64).toPlainString();
                Minecraft.getInstance().keyboardHandler.setClipboard(plain);
                inputField.setValue(plain);
                //? if < 1.21.1 {
                inputField.moveCursorToEnd();
                //?} else {
                /*inputField.moveCursorToEnd(false);
                *///?}
                inputField.setHighlightPos(0);
            } catch (Exception ignored) { }
        }
    }

    private void deleteCalcHistoryEntry() {
        selectedHistSanityCheck();
        if (selectedHist >= 0) {
            List<String[]> list = new ArrayList<>(history);
            list.remove(selectedHist);
            history.clear();
            history.addAll(list);
            selectedHistSanityCheck();
        }
    }

    private void executeQMAW(boolean historyMode) {
        selectedHistSanityCheck();
        if (selectedHist >= 0) {
            List<String> src = historyMode ? qmawHistory : qmawResults;
            if (selectedHist >= src.size()) return;
            String key = src.get(selectedHist);
            QuickManualAndWiki qmaw = QMAWLoader.qmaw.get(key);
            if (qmaw == null) return;
            qmawHistory.remove(key);
            qmawHistory.add(0, key);
            if (qmawHistory.size() > maxHistory) qmawHistory.remove(qmawHistory.size() - 1);
            inputField.setValue(qmaw.getTitle());
            selectedHist = -1;

            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            Minecraft.getInstance().setScreen(new GuiQMAW(qmaw));
        }
    }

    private void deleteQMAWHistoryEntry() {
        selectedHistSanityCheck();
        if (selectedHist >= 0 && selectedHist < qmawHistory.size()) {
            qmawHistory.remove(selectedHist);
            selectedHistSanityCheck();
        }
    }

    private void moveSelection(int delta) {
        int size = qmawMode ? (isInputEmpty() ? qmawHistory.size() : qmawResults.size()) : history.size();
        int visible = Math.min(size, maxHistory);
        if (visible <= 0) {
            selectedHist = -1;
            return;
        }
        if (delta < 0) {
            selectedHist = (selectedHist < 0) ? (visible - 1) : Math.max(selectedHist - 1, -1);
        } else {
            selectedHist = (selectedHist >= visible - 1) ? -1 : (selectedHist + 1);
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == KEY_TAB) {
            qmawMode = !qmawMode;
            selectedHist = -1;
            lastInput = "";
            if (qmawMode) updateQMAWSearch();
            else recalc();
            return true;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (qmawMode) executeQMAW(isInputEmpty());
            else executeCalcEnter();
            return true;
        }
        if (key == KEY_DELETE && isInputEmpty()) {
            if (qmawMode) deleteQMAWHistoryEntry();
            else deleteCalcHistoryEntry();
            return true;
        }
        if (key == GLFW.GLFW_KEY_UP) {
            moveSelection(-1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_DOWN) {
            moveSelection(1);
            return true;
        }
        if (key != GLFW.GLFW_KEY_ESCAPE) {
            selectedHist = -1;
        }
        return super.keyPressed(key, scan, mods);
    }

    //? if < 1.21.1 {
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scroll) {
    //?} else {
    /*@Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scroll) {
    *///?}
        if (scroll > 0) moveSelection(-1);
        else if (scroll < 0) moveSelection(1);
        return true;
    }

    private boolean isMouseInSegment(double mouseX, double mouseY) {
        int x = startX();
        int y = startY();
        return mouseX > x && mouseX < x + xSize && mouseY > y && mouseY < y + ySize + (font.lineHeight + 4) * maxHistory;
    }

    private int mouseEntrySelected(double mouseX, double mouseY) {
        int entry = -1;
        if (isMouseInSegment(mouseX, mouseY)) {
            int x = startX();
            int y = startY();
            for (int i = 0; i < maxHistory; i++) {
                int hy = qmawMode
                        ? y + 35 + (font.lineHeight + QMAW_ENTRY_Y_SPACING) * i
                        : y + 50 + (font.lineHeight + 1) * i;
                if (qmawMode) {
                    if (mouseX > x + 4 && mouseY > hy - (QMAW_ENTRY_Y_SPACING / 2)
                            && mouseX < x + 4 + xSize - 9 && mouseY < hy + font.lineHeight + (QMAW_ENTRY_Y_SPACING / 2)) {
                        entry = i;
                        break;
                    }
                } else {
                    if (mouseX > x + 4 && mouseY > hy - 1
                            && mouseX < x + 4 + xSize - 9 && mouseY < hy + font.lineHeight) {
                        entry = i;
                        break;
                    }
                }
            }
        }
        int size = qmawMode ? (isInputEmpty() ? qmawHistory.size() : qmawResults.size()) : history.size();
        if (entry >= size) entry = -1;
        return entry;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (!isMouseInSegment(mouseX, mouseY)) return false;

        int entry = mouseEntrySelected(mouseX, mouseY);
        if (entry >= 0) {
            selectedHist = entry;
            if (qmawMode) {
                if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) executeQMAW(isInputEmpty());
                else if (button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE && isInputEmpty()) deleteQMAWHistoryEntry();
            } else {
                if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) executeCalcEnter();
                else if (button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) deleteCalcHistoryEntry();
            }
            return true;
        }
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTicks) {
        int x = startX();
        int y = startY();
        int histHeight = (font.lineHeight + 4) * maxHistory;
        int histStart = y + 30 + font.lineHeight + 8;

        g.fill(x, y, x + xSize, y + ySize + histHeight, BORDER_COLOR);
        g.fill(x + borderWidth, y + borderWidth, x + xSize - borderWidth, y + ySize - borderWidth + histHeight, FILL_COLOR);
        if (!qmawMode) {
            g.fill(x, histStart - 5, x + xSize, histStart - 3, BORDER_COLOR);
        }

        super.render(g, mouseX, mouseY, partialTicks);

        Component header = Component.translatable(qmawMode ? "gui.calc.qmawResult" : "gui.calc.calculatorResult");
        g.drawString(font, header, x + 4, y + 4, -1, false);

        if (qmawMode) {
            drawQMAW(g, mouseX, mouseY, x, y);
        } else {
            drawCalc(g, x, y);
        }
    }

    private void drawCalc(GuiGraphics g, int x, int y) {
        g.drawString(font, "=" + latestResult, x + 5, y + 32, -1, false);
        int i = 0;
        for (String[] prev : history) {
            int hy = y + 50 + (font.lineHeight + 1) * i;
            if (i == selectedHist) g.fill(x + 4, hy - 1, x + 4 + xSize - 9, hy + font.lineHeight, SELECT_COLOR);
            g.drawString(font, prev[0] + " = " + prev[1], x + 5, hy, -1, false);
            i++;
        }
    }

    private void drawQMAW(GuiGraphics g, int mouseX, int mouseY, int x, int y) {
        int hover = mouseEntrySelected(mouseX, mouseY);
        int i = 0;
        for (String r : isInputEmpty() ? qmawHistory : qmawResults) {
            if (i >= maxHistory) break;
            QuickManualAndWiki qmaw = QMAWLoader.qmaw.get(r);
            if (qmaw == null) continue;

            int hy = y + 35 + (font.lineHeight + QMAW_ENTRY_Y_SPACING) * i;
            if (i == selectedHist) {
                g.fill(x + 4, hy - QMAW_ENTRY_Y_SPACING / 2, x + 4 + xSize - 9, hy + font.lineHeight + QMAW_ENTRY_Y_SPACING / 2, SELECT_COLOR);
            }

            g.drawString(font, qmaw.getTitle(), x + 25, hy, hover == i ? 0xFFFF00 : -1, false);

            ItemStack qmawIcon = qmaw.icon;
            if (qmawIcon != null) {
                g.renderItem(qmawIcon, x + 5, hy - QMAW_ENTRY_Y_SPACING + 2);
                g.renderItemDecorations(font, qmawIcon, x + 5, hy - QMAW_ENTRY_Y_SPACING + 2);
            }
            i++;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
