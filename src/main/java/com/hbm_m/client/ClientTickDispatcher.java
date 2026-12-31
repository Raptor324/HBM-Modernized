package com.hbm_m.client;

import java.util.Arrays;
import java.util.function.Consumer;

import com.hbm_m.lib.RefStrings;

import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.eventbus.api.SubscribeEvent;
//? if forge {
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.common.Mod;
//?} elif neoforge {
/*import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
*///?}

/**
 * Centralized native client tick dispatcher replacing Architectury's
 * {@code ClientTickEvent.CLIENT_PRE/POST} proxy (which invoked
 * {@code MethodHandles.Lookup.unreflect()} on every tick).
 */
@OnlyIn(Dist.CLIENT)
//? if forge {
@Mod.EventBusSubscriber(modid = RefStrings.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
//?} elif neoforge {
/*@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
*///?}
public final class ClientTickDispatcher {

    @SuppressWarnings("unchecked")
    private static final Consumer<Minecraft>[] EMPTY = new Consumer[0];

    private static volatile Consumer<Minecraft>[] preListeners = EMPTY;
    private static volatile Consumer<Minecraft>[] postListeners = EMPTY;

    private ClientTickDispatcher() {}

    public static synchronized void registerPre(Consumer<Minecraft> listener) {
        if (listener == null) return;
        Consumer<Minecraft>[] current = preListeners;
        Consumer<Minecraft>[] next = Arrays.copyOf(current, current.length + 1);
        next[current.length] = listener;
        preListeners = next;
    }

    public static synchronized void registerPost(Consumer<Minecraft> listener) {
        if (listener == null) return;
        Consumer<Minecraft>[] current = postListeners;
        Consumer<Minecraft>[] next = Arrays.copyOf(current, current.length + 1);
        next[current.length] = listener;
        postListeners = next;
    }

    private static void dispatchPre() {
        Consumer<Minecraft>[] listeners = preListeners;
        if (listeners.length == 0) return;
        Minecraft mc = Minecraft.getInstance();
        for (int i = 0; i < listeners.length; i++) {
            listeners[i].accept(mc);
        }
    }

    private static void dispatchPost() {
        Consumer<Minecraft>[] listeners = postListeners;
        if (listeners.length == 0) return;
        Minecraft mc = Minecraft.getInstance();
        for (int i = 0; i < listeners.length; i++) {
            listeners[i].accept(mc);
        }
    }

    //? if forge {
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            dispatchPre();
        } else if (event.phase == TickEvent.Phase.END) {
            dispatchPost();
        }
    }
    //?} elif neoforge {
    /*@SubscribeEvent
    public static void onClientTickPre(ClientTickEvent.Pre event) {
        dispatchPre();
    }

    @SubscribeEvent
    public static void onClientTickPost(ClientTickEvent.Post event) {
        dispatchPost();
    }
    *///?}
}
