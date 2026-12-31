package com.hbm_m.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

@Mixin(Screen.class)
public interface ScreenTitleAccessor {

    @Accessor("title")
    @Mutable
    void hbm$setTitle(Component title);
}
