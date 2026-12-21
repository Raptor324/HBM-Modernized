package com.hbm_m.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

@Mixin(DeathScreen.class)
public abstract class DeathScreenMixin {

    @Inject(method = "<init>(Lnet/minecraft/network/chat/Component;Z)V", at = @At("TAIL"), require = 0)
    private void hbm$customizeBrdmAirdropTitle(Component causeOfDeath, boolean hardcore, CallbackInfo ci) {
        if (this instanceof ScreenTitleAccessor screen && causeOfDeath != null
                && causeOfDeath.getContents() instanceof TranslatableContents tc
                && ("death.attack.brdm_airdrop".equals(tc.getKey())
                    || "death.attack.brdm_airdrop.player".equals(tc.getKey()))) {
            screen.hbm$setTitle(
                    Component.translatable("deathScreen.hbm_m.brdm_airdrop.title").withStyle(ChatFormatting.YELLOW));
        }
    }
}
