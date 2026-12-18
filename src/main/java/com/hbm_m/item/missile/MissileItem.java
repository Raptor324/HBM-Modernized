package com.hbm_m.item.missile;

import com.hbm_m.item.ITooltipProvider;
import java.util.List;
import java.util.function.Consumer;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Прототип предмета ракеты для пусковых площадок.
 *
 * Логика максимально повторяет старый ItemMissile из 1.7.10,
 * но адаптирована под систему переводов 1.20.1.
 */
public class MissileItem extends Item implements ITooltipProvider {

    public final MissileFormFactor formFactor;
    public final MissileTier tier;
    public final MissileFuel fuel;
    public int fuelCap;
    public boolean launchable = true;

    public MissileItem(MissileFormFactor form, MissileTier tier) {
        this(form, tier, form.defaultFuel);
    }

    public MissileItem(MissileFormFactor form, MissileTier tier, MissileFuel fuel) {
        super(new Item.Properties().stacksTo(1)); // Original ItemMissile: Stapelgroesse 1
        this.formFactor = form;
        this.tier = tier;
        this.fuel = fuel;
        this.setFuelCap(this.fuel.defaultCap);
    }

    public MissileItem notLaunchable() {
        this.launchable = false;
        return this;
    }

    public MissileItem setFuelCap(int fuelCap) {
        this.fuelCap = fuelCap;
        return this;
    }

    @Override
    public void appendHbmTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        // Tier localized: missile.tier.tier0, missile.tier.tier1, ...
        String tierKey = "item.hbm_m.missile.tier." + this.tier.name().toLowerCase(java.util.Locale.ROOT);
        tooltip.add(Component.translatable(tierKey).withStyle(ChatFormatting.ITALIC));

        if (!this.launchable) {
            tooltip.add(Component.translatable("item.hbm_m.missile.desc.notLaunchable").withStyle(ChatFormatting.RED));
        } else {
            tooltip.add(Component.translatable("item.hbm_m.missile.desc.fuel")
                    .append(": ")
                    .append(this.fuel.getDisplay()));
            if (this.fuelCap > 0) {
                tooltip.add(Component.translatable("item.hbm_m.missile.desc.fuelCapacity")
                        .append(": ")
                        .append(String.valueOf(this.fuelCap))
                        .append("mB"));
            }
            // Original: super.addInformation (ItemCustomLore) - .desc-Zeilen, z.B. missile_volcano
            com.hbm_m.item.ItemCustomLore.addLore(this.getDescriptionId(), tooltip);
            if (this.fuel != MissileFuel.SOLID) {
                tooltip.add(Component.translatable("item.hbm_m.missile.desc.fluidNotRequiredWip")
                        .withStyle(ChatFormatting.YELLOW));
            }
        }
    }

    //? if forge {
    @Override
@SuppressWarnings("removal")
    public void initializeClient(Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new net.minecraftforge.client.extensions.common.IClientItemExtensions() {
            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return com.hbm_m.client.render.item.ItemRenderMissileGeneric.INSTANCE;
            }
        });
    }
    //?} elif neoforge {
    /*@Override
@SuppressWarnings("removal")
    public void initializeClient(Consumer<net.neoforged.neoforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return com.hbm_m.client.render.item.ItemRenderMissileGeneric.INSTANCE;
            }
        });
    }
    *///?}

    public enum MissileFormFactor {
        ABM(MissileFuel.SOLID),
        MICRO(MissileFuel.SOLID),
        V2(MissileFuel.ETHANOL_PEROXIDE),
        STEALTH(MissileFuel.KEROSENE_PEROXIDE),
        STRONG(MissileFuel.KEROSENE_PEROXIDE),
        HUGE(MissileFuel.KEROSENE_LOXY),
        /** Massstabsgetreue 9M723: 6,35 Bloecke hoch statt der 13,5 der HUGE-Huelle. */
        ISKANDER(MissileFuel.KEROSENE_LOXY),
        /** RT-2PM2 Topol-M: 22,5 Bloecke hoch, eigener Rumpf. */
        TOPOL(MissileFuel.JETFUEL_LOXY),
        /** 57E6 des Pantsir-S1: 3,2 Bloecke lang, zweistufig. */
        PANTSIR(MissileFuel.SOLID),
        /** AIM-120: 3,7 Bloecke lang. */
        AMRAAM(MissileFuel.SOLID),
        ATLAS(MissileFuel.JETFUEL_LOXY),
        OTHER(MissileFuel.KEROSENE_PEROXIDE);

        protected final MissileFuel defaultFuel;

        MissileFormFactor(MissileFuel defaultFuel) {
            this.defaultFuel = defaultFuel;
        }
    }

    public enum MissileTier {
        TIER0,
        TIER1,
        TIER2,
        TIER3,
        TIER4
    }

    public enum MissileFuel {
        SOLID("item.hbm_m.missile.fuel.solid.prefueled", ChatFormatting.GOLD, 0),
        ETHANOL_PEROXIDE("item.hbm_m.missile.fuel.ethanol_peroxide", ChatFormatting.AQUA, 4_000),
        KEROSENE_PEROXIDE("item.hbm_m.missile.fuel.kerosene_peroxide", ChatFormatting.BLUE, 8_000),
        KEROSENE_LOXY("item.hbm_m.missile.fuel.kerosene_loxy", ChatFormatting.LIGHT_PURPLE, 12_000),
        JETFUEL_LOXY("item.hbm_m.missile.fuel.jetfuel_loxy", ChatFormatting.RED, 16_000);

        private final String key;
        public final ChatFormatting color;
        public final int defaultCap;

        MissileFuel(String key, ChatFormatting color, int defaultCap) {
            this.key = key;
            this.color = color;
            this.defaultCap = defaultCap;
        }

        /** Возвращает цветной локализованный текст для всплывающей подсказки. */
        public Component getDisplay() {
            return Component.translatable(this.key).withStyle(this.color);
        }
    }
}

