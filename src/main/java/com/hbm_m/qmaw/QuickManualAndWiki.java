package com.hbm_m.qmaw;

import java.util.HashMap;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

/** 1:1 {@code com.hbm.qmaw.QuickManualAndWiki}: ein Handbucheintrag mit Titel und Text je Sprache. */
public class QuickManualAndWiki {

    public static final String EN_US = "en_us";

    public String name;
    public ItemStack icon;

    /** Removes this manual from the calculator search feature */
    public boolean noIndex = false;

    public HashMap<String, String> title = new HashMap<>();
    public HashMap<String, String> contents = new HashMap<>();

    public QuickManualAndWiki(String name) {
        this.name = name;
    }

    public QuickManualAndWiki setIcon(ItemStack stack) {
        this.icon = stack;
        return this;
    }

    public QuickManualAndWiki addTitle(String lang, String title) {
        this.title.put(lang.toLowerCase(Locale.ROOT), title);
        return this;
    }

    public QuickManualAndWiki addLang(String lang, String contents) {
        this.contents.put(lang.toLowerCase(Locale.ROOT), contents);
        return this;
    }

    public QuickManualAndWiki noIndex() {
        this.noIndex = true;
        return this;
    }

    private static String currentLang() {
        return Minecraft.getInstance().getLanguageManager().getSelected().toLowerCase(Locale.ROOT);
    }

    public String getTitle() {
        String localizedTitle = title.get(currentLang());
        if (localizedTitle == null) localizedTitle = title.get(EN_US);
        if (localizedTitle == null) localizedTitle = "Missing Localization!";
        return localizedTitle;
    }

    public String getContent() {
        String localizedContent = contents.get(currentLang());
        if (localizedContent == null) localizedContent = contents.get(EN_US);
        if (localizedContent == null) localizedContent = "Missing Localization!";
        return localizedContent;
    }
}
