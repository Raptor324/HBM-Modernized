package com.hbm_m.item;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.main.Polaroid;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 1:1 {@code com.hbm.items.ItemCustomLore}: tooltip from {@code <descriptionId>.desc} (or
 * {@code .desc.P11} for Polaroid 11), lines separated by {@code $}; optional rarity and
 * enchantment glint ({@code setEffect}).
 */
public class ItemCustomLore extends Item implements ITooltipProvider {

    protected Rarity rarity;
    protected boolean hasEffect = false;

    public ItemCustomLore(Properties properties) {
        super(properties);
        //? if >= 1.21.1 {
        /*com.hbm_m.platform.ItemComponentHooks.deferRarity(this, () -> this.rarity);
        *///?}
    }

    @Override
    public void appendHbmTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        addLore(this.getDescriptionId(), tooltip);
    }

    /** Lore logic as a static helper so non-subclasses can also use it. */
    public static void addLore(String unlocalized, List<Component> tooltip) {
        String p11Key = unlocalized + ".desc.P11";
        boolean p11 = net.minecraft.locale.Language.getInstance().has(p11Key);
        String key = (Polaroid.id() == 11 && p11) ? p11Key : unlocalized + ".desc";
        String loc = net.minecraft.locale.Language.getInstance().getOrDefault(key);
        if (loc.equals(key)) return;
        loc = loc.replace("%%", "%"); // Original I18n.format resolves %%
        // 1.7.10 colors each additional line gray (GuiContainer.renderToolTip); color codes in text still apply
        for (String s : loc.split("\\$")) tooltip.add(Component.literal(s).withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    //? if < 1.21.1 {
    @Override
    public Rarity getRarity(ItemStack stack) {
        return this.rarity != null ? rarity : super.getRarity(stack);
    }
    //?}

    @Override
    public boolean isFoil(ItemStack stack) {
        return hasEffect || super.isFoil(stack);
    }

    public ItemCustomLore setRarity(Rarity rarity) {
        this.rarity = rarity;
        return this;
    }

    public ItemCustomLore setEffect() {
        this.hasEffect = true;
        return this;
    }
}
