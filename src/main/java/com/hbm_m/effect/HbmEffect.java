package com.hbm_m.effect;

import java.util.function.Consumer;


import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

import org.jetbrains.annotations.NotNull;

import net.minecraftforge.client.extensions.common.IClientMobEffectExtensions;

/**
 * Common base for effects ported from {@code HbmPotion}: color, category, and icon
 * from {@code potions.png}.
 *
 * <p>The tile coordinates are the same as in the original's {@code setIconIndex(x, y)}.
 * By default an effect never ticks ({@code isReady} returns {@code false} in the original for pure
 * marker effects) - subclasses that want to act override both.</p>
 */
public abstract class HbmEffect extends MobEffect {

    /** Same numbers as PotionSheetRenderer.ICON_SIZE / SHEET_ORIGIN_V (potions.png, mod rows from 198). */
    private static final int SHEET_ICON_SIZE = 18;
    private static final int SHEET_ORIGIN_V = 198;


    private final int iconU;
    private final int iconV;

    protected HbmEffect(MobEffectCategory category, int color, int iconX, int iconY) {
        super(category, color);
        // Sheet geometry inlined: PotionSheetRenderer is a client class (GuiGraphics) and this
        // constructor runs on the dedicated server too.
        this.iconU = iconX * SHEET_ICON_SIZE;
        this.iconV = SHEET_ORIGIN_V + iconY * SHEET_ICON_SIZE;
    }

    /**
     * Original: {@code HbmPotion.performEffect}. Called only server-side and only
     * when {@link #isReady(int, int)} returned true. Marker effects leave the method empty.
     */
    protected void tick(@NotNull LivingEntity entity, int amplifier) {}

    /** Original: {@code HbmPotion.isReady} - pure marker effects do nothing per tick. */
    protected boolean isReady(int duration, int amplifier) {
        return false;
    }

    // Both hooks are named differently from 1.21.1 onward and return a boolean there; the actual
    // logic therefore lives in tick(...) and isReady(...) and is only forwarded here.
    //? if < 1.21.1 {
    @Override
    public void applyEffectTick(@NotNull LivingEntity entity, int amplifier) {
        if (entity.level().isClientSide()) return;
        tick(entity, amplifier);
    }

    @Override
    public boolean isDurationEffectTick(int duration, int amplifier) {
        return isReady(duration, amplifier);
    }
    //?} else {
    /*@Override
    public boolean applyEffectTick(@NotNull LivingEntity entity, int amplifier) {
        if (entity.level().isClientSide()) return true;
        tick(entity, amplifier);
        return true;
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return isReady(duration, amplifier);
    }
    *///?}

    public int getIconU() { return iconU; }
    public int getIconV() { return iconV; }

    // Клиентские иконки с общего листа (HUD + инвентарь), обе версии; расширение
    // живёт здесь — платформенный слой не знает про конкретные эффекты мода.
    @Override
@SuppressWarnings("removal")
    public void initializeClient(@NotNull Consumer<IClientMobEffectExtensions> consumer) {
        consumer.accept(new IClientMobEffectExtensions() {
            @Override
            public boolean renderInventoryIcon(net.minecraft.world.effect.MobEffectInstance instance,
                    net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen<?> screen,
                    net.minecraft.client.gui.GuiGraphics gfx, int x, int y, int blitOffset) {
                com.hbm_m.effect.render.PotionSheetRenderer.renderInventory(gfx, iconU, iconV, x, y, blitOffset);
                return true;
            }

            @Override
            public boolean renderGuiIcon(net.minecraft.world.effect.MobEffectInstance instance, net.minecraft.client.gui.Gui gui,
                    net.minecraft.client.gui.GuiGraphics gfx, int x, int y, float z, float alpha) {
                com.hbm_m.effect.render.PotionSheetRenderer.renderHud(gfx, iconU, iconV, x, y, (int) z, alpha);
                return true;
            }
        });
    }
}
