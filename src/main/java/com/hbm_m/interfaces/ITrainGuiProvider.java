package com.hbm_m.interfaces;

import net.minecraft.server.level.ServerPlayer;

/** Original: {@code EntityRailCarBase} with {@code IGUIProvider} - the train key opens the railcar GUI. */
public interface ITrainGuiProvider {
    void openTrainGui(ServerPlayer player);
}
