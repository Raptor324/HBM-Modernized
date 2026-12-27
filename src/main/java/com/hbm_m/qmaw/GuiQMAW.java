package com.hbm_m.qmaw;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.lwjgl.glfw.GLFW;

import com.hbm_m.lib.RefStrings;
import com.hbm_m.qmaw.components.QComponentLink;
import com.hbm_m.qmaw.components.QComponentText;
import com.hbm_m.sound.HbmSoundsNT;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * 1:1 {@code com.hbm.qmaw.GuiQMAW}: das Schnellhandbuch (F1 ueber einem Gegenstand in einem
 * Inventar). Zerlegt den Eintragstext in Woerter, {@code [[Verweise|Ziel]]} und {@code <br>}.
 */
public class GuiQMAW extends Screen {

    protected static final ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "textures/gui/gui_wiki.png");
    protected static final ResourceLocation the_man = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "textures/gui/gui_wiki_flix.png");

    public String pageTitle; // Original: title (kollidiert mit Screen.title)
    public String qmawID;
    public ItemStack icon;
    public List<List<ManualElement>> lines = new ArrayList<>();
    /** History for returning via button */
    public List<String> back = new ArrayList<>();
    public List<String> forward = new ArrayList<>();

    protected int xSize = 340;
    protected int ySize = 224;
    protected int guiLeft;
    protected int guiTop;

    protected boolean isDragging = false;
    protected int scrollProgress = 0;

    public static final String EN_US = QuickManualAndWiki.EN_US;

    private interface Visitor {
        void visit(ManualElement element, int x, int y);
    }

    public GuiQMAW(QuickManualAndWiki qmaw) {
        super(Component.empty());
        qmawID = qmaw.name;
        parseQMAW(qmaw);
    }

    /** Sprachcode im Kleinbuchstaben-Format ({@code ru_ru}). */
    protected static String langCode() {
        return Minecraft.getInstance().getLanguageManager().getSelected().toLowerCase(Locale.ROOT);
    }

    /** Preprocessor before actual parsing begins, imports contents from other QMAWs using curly bracket notation */
    protected String compose(String contents) {
        String lang = langCode();
        int recursionBrake = 100;

        while (contents.contains("{{") && recursionBrake > 0) {

            int begin = contents.indexOf("{{");
            int end = contents.indexOf("}}");
            if (end < begin) break;

            String composeTag = contents.substring(begin + 2, end);
            QuickManualAndWiki qmaw = QMAWLoader.qmaw.get(composeTag);
            String substitute = composeTag;

            if (qmaw != null) {
                if (qmaw.contents.containsKey(lang)) substitute = qmaw.contents.get(lang);
                else if (qmaw.contents.containsKey(EN_US)) substitute = qmaw.contents.get(EN_US);
            }

            contents = contents.replace("{{" + composeTag + "}}", substitute);
            recursionBrake--;
        }

        return contents;
    }

    protected void parseQMAW(QuickManualAndWiki qmaw) {
        this.pageTitle = qmaw.getTitle();
        this.icon = qmaw.icon;

        String toParse = qmaw.getContent();

        toParse = compose(toParse);

        int maxLineLength = xSize - 29;
        String prevToParse = toParse;
        int maxIterations = 1000;
        int currentLineWidth = 0;

        while (!toParse.isEmpty() && maxIterations > 0) {
            if (this.lines.isEmpty()) this.lines.add(new ArrayList<>());
            List<ManualElement> currentLine = this.lines.get(this.lines.size() - 1);

            toParse = toParse.trim();

            maxIterations--;

            if (toParse.startsWith("<br>")) {
                toParse = toParse.substring(4);
                currentLine = new ArrayList<>();
                this.lines.add(currentLine);
                currentLineWidth = 0;
                continue;
            }

            // handle links
            if (toParse.startsWith("[[")) {
                int end = toParse.indexOf("]]", 2);
                if (end != -1) {
                    String link = toParse.substring(2, end);
                    toParse = toParse.substring(end + 2);

                    int pipe = link.indexOf('|');
                    QComponentLink linkComponent;

                    String suffix = toParse.startsWith(" ") ? " " : "";

                    if (pipe == -1) {
                        linkComponent = new QComponentLink(link, link + suffix);
                    } else {
                        String first = link.substring(0, pipe);
                        String second = link.substring(pipe + 1);
                        String target;
                        String label;
                        // Accept both [[display|id]] (1.7.10) and [[id|display]] without altering text
                        if (QMAWLoader.qmaw.containsKey(second)) {
                            target = second;
                            label = first;
                        } else if (QMAWLoader.qmaw.containsKey(first)) {
                            target = first;
                            label = second;
                        } else {
                            target = second;
                            label = first;
                        }
                        linkComponent = new QComponentLink(target, label + suffix);
                    }

                    // append to current line
                    int width = linkComponent.getWidth();
                    if (width + currentLineWidth <= maxLineLength) {
                        currentLine.add(linkComponent);
                        currentLineWidth += width;
                    // new line
                    } else {
                        currentLine = new ArrayList<>();
                        this.lines.add(currentLine);
                        currentLine.add(linkComponent);
                        currentLineWidth = width;
                    }

                    prevToParse = toParse;
                    continue;
                }
            }

            // handle standard text
            int delimit = toParse.length();

            int spaceIndex = toParse.indexOf(" ");
            if (spaceIndex != -1) delimit = Math.min(delimit, spaceIndex);
            int linkIndex = toParse.indexOf("[[");
            if (linkIndex != -1) delimit = Math.min(delimit, linkIndex);
            int brIndex = toParse.indexOf("<br>");
            if (brIndex != -1) delimit = Math.min(delimit, brIndex);

            if (delimit > 0) {
                QComponentText textComponent = new QComponentText(toParse.substring(0, delimit) + (spaceIndex == delimit ? " " : ""));
                toParse = toParse.substring(delimit);

                // append to current line
                int width = textComponent.getWidth();
                if (width + currentLineWidth <= maxLineLength) {
                    currentLine.add(textComponent);
                    currentLineWidth += width;
                // new line
                } else {
                    currentLine = new ArrayList<>();
                    this.lines.add(currentLine);
                    currentLine.add(textComponent);
                    currentLineWidth = width;
                }

                prevToParse = toParse;
                continue;
            }

            if (toParse.equals(prevToParse)) break;
            prevToParse = toParse;
        }
    }

    @Override
    protected void init() {
        super.init();
        this.guiLeft = (this.width - this.xSize) / 2;
        this.guiTop = (this.height - this.ySize) / 2;
    }

    private boolean showTheMan() {
        return lines.size() > 1 && scrollProgress == lines.size() - 1;
    }

    private void updateDragging(double mouseY) {
        if (lines.size() <= 1) {
            scrollProgress = 0;
            return;
        }
        int min = guiTop + 25 + 8;
        int max = guiTop + 25 + 191 - 8;
        int span = max - min;

        double progress = Mth.clamp((mouseY - min) / span, 0D, 1D);
        this.scrollProgress = Mth.clamp((int) Math.round((lines.size() - 1) * progress), 0, lines.size() - 1);
    }

    private void visitVisible(Visitor visitor) {
        int x = guiLeft + 7;
        int y = guiTop + 30;
        int lineNum = 0;

        for (List<ManualElement> line : lines) {
            lineNum++;
            if (lineNum <= this.scrollProgress) continue;

            int maxHeight = 0;
            for (ManualElement element : line) {
                maxHeight = Math.max(maxHeight, element.getHeight());
            }

            if (y + maxHeight > guiTop + 219) break;
            if (line.isEmpty()) y += this.font.lineHeight;

            int inset = 0;
            for (ManualElement element : line) {
                int elementX = x + inset;
                int elementY = y + (maxHeight - element.getHeight()) / 2;
                visitor.visit(element, elementX, elementY);
                inset += element.getWidth();
            }

            y += maxHeight + 2;
        }
    }

    private static boolean over(int x, int y, int width, int height, double mx, double my) {
        return x <= mx && x + width > mx && y < my && y + height >= my;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int key) {
        if (key == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (over(guiLeft + 3, guiTop + 3, 18, 18, mx, my)) {
                back();
                return true;
            }
            if (over(guiLeft + 21, guiTop + 3, 18, 18, mx, my)) {
                forward();
                return true;
            }
            if (over(guiLeft + xSize - 15, guiTop + 25, 12, 191, mx, my) && lines.size() > 1) {
                isDragging = true;
                updateDragging(my);
                return true;
            }
            if (showTheMan()) {
                if (over(guiLeft + 60, guiTop + this.ySize - 84, 80, 80, mx, my)) {
                    SoundEvent singer = HbmSoundsNT.get("hbm:alarm.singer");
                    if (singer != null) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(singer, 1.0F));
                    return true;
                }
                return false;
            }

            final boolean[] clicked = { false };
            visitVisible((element, elementX, elementY) -> {
                if (!clicked[0] && element instanceof QComponentLink
                        && over(elementX, elementY, element.getWidth(), element.getHeight(), mx, my)) {
                    clicked[0] = true;
                    element.onClick(this);
                }
            });
            if (clicked[0]) return true;
        }
        return super.mouseClicked(mx, my, key);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int key) {
        if (key == GLFW.GLFW_MOUSE_BUTTON_LEFT && isDragging) {
            isDragging = false;
            return true;
        }
        return super.mouseReleased(mx, my, key);
    }

    private static void playPress() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    public void back() {
        if (this.back.isEmpty()) return;

        String prev = back.get(back.size() - 1);

        QuickManualAndWiki qmaw = QMAWLoader.qmaw.get(prev);
        if (qmaw != null) {
            playPress();
            GuiQMAW screen = new GuiQMAW(qmaw);
            screen.back.addAll(back);
            screen.back.remove(screen.back.size() - 1);
            screen.forward.addAll(forward);
            screen.forward.add(qmawID);
            Minecraft.getInstance().setScreen(screen);
        }
    }

    public void forward() {
        if (this.forward.isEmpty()) return;

        String next = forward.get(forward.size() - 1);

        QuickManualAndWiki qmaw = QMAWLoader.qmaw.get(next);
        if (qmaw != null) {
            playPress();
            GuiQMAW screen = new GuiQMAW(qmaw);
            screen.back.addAll(back);
            screen.back.add(qmawID);
            screen.forward.addAll(forward);
            screen.forward.remove(screen.forward.size() - 1);
            Minecraft.getInstance().setScreen(screen);
        }
    }

    public int getSliderPosition() {
        if (lines.size() <= 1) return 25;
        double progress = (double) scrollProgress / (double) (lines.size() - 1);
        return 25 + (int) (progress * 180);
    }

    private static boolean leftDown() {
        return GLFW.glfwGetMouseButton(Minecraft.getInstance().getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
    }

    private static boolean rightDown() {
        return GLFW.glfwGetMouseButton(Minecraft.getInstance().getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
    }

    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float f) {
        if (isDragging) {
            if (!leftDown()) isDragging = false;
            else updateDragging(mouseY);
        }

        gfx.fill(0, 0, this.width, this.height, 0xe0000000);

        this.drawGuiContainerBackgroundLayer(gfx, f, mouseX, mouseY);
        this.drawGuiContainerForegroundLayer(gfx, mouseX, mouseY);
    }

    /** Original {@code handleScroll}: ein Rasten des Mausrads = eine Zeile. */
    //? if < 1.21.1 {
    @Override
    public boolean mouseScrolled(double x, double y, double scroll) {
    //?} else {
    /*@Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scroll) {
    *///?}
        if (!leftDown() && !rightDown()) {
            if (scroll > 0 && this.scrollProgress > 0) this.scrollProgress--;
            if (scroll < 0 && this.scrollProgress < this.lines.size() - 1) this.scrollProgress++;
        }
        return true;
    }

    private void drawGuiContainerForegroundLayer(GuiGraphics gfx, int mouseX, int mouseY) {

        int x = 43;
        int y = 4;

        if (this.icon != null) {
            gfx.renderItem(this.icon, guiLeft + x, guiTop + y);
            gfx.renderItemDecorations(this.font, this.icon, guiLeft + x, guiTop + y);

            x += 18;
            y += (16 - this.font.lineHeight) / 2;
        }

        y += 1;

        gfx.drawString(this.font, pageTitle, guiLeft + x, guiTop + y, 0xFFFFFF, false);
    }

    private void drawGuiContainerBackgroundLayer(GuiGraphics gfx, float f, int mouseX, int mouseY) {
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        gfx.blit(texture, guiLeft, guiTop, 0, 0, 170, ySize);
        gfx.blit(texture, guiLeft + 170, guiTop, 52, 0, 30, ySize);
        gfx.blit(texture, guiLeft + 200, guiTop, 52, 0, 140, ySize);

        if (!back.isEmpty()) gfx.blit(texture, guiLeft + 3, guiTop + 3, 204, 0, 18, 18);
        if (!forward.isEmpty()) gfx.blit(texture, guiLeft + 21, guiTop + 3, 222, 0, 18, 18);

        // scroll bar
        gfx.blit(texture, guiLeft + xSize - 15, guiTop + getSliderPosition(), 192, 0, 12, 16);

        if (showTheMan()) {
            gfx.blit(the_man, guiLeft + 60, guiTop + this.ySize - 84, 0, 0, 80, 80);
            gfx.blit(the_man, guiLeft + 140, guiTop + this.ySize - 60, 0, 80, 77, 39);
        } else {
            visitVisible((element, elementX, elementY) -> {
                boolean mouseOver = over(elementX, elementY, element.getWidth(), element.getHeight(), mouseX, mouseY);
                element.render(this, gfx, mouseOver, elementX, elementY, mouseX, mouseY);
            });
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {

        if (keyCode == GLFW.GLFW_KEY_LEFT) back();
        if (keyCode == GLFW.GLFW_KEY_RIGHT) forward();

        if (keyCode == GLFW.GLFW_KEY_ESCAPE || this.minecraft.options.keyInventory.matches(keyCode, scanCode)) {
            this.minecraft.setScreen(null);
            return true;
        }
        return true;
    }
}
