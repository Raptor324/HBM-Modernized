package com.hbm_m.mixin.client;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

@Mixin(DeathScreen.class)
public abstract class DeathScreenMixin {

    @Shadow
    @Final
    @Nullable
    private Component causeOfDeath;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void hbm$customizeBrdmAirdropTitle(Component causeOfDeath, boolean hardcore, CallbackInfo ci) {
        if (this.causeOfDeath != null
                && this.causeOfDeath.getContents() instanceof TranslatableContents tc
                && "death.attack.brdm_airdrop".equals(tc.getKey())) {
            ((ScreenTitleAccessor) this).hbm$setTitle(
                    Component.translatable("deathScreen.hbm_m.brdm_airdrop.title").withStyle(ChatFormatting.YELLOW));
        }
    }
}
