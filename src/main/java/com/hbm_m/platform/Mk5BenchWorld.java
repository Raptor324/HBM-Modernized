package com.hbm_m.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

public final class Mk5BenchWorld {
    private Mk5BenchWorld() {}

    public static void openReport(java.nio.file.Path path) {
        //? if >=26.1 {
        /*com.mojang.blaze3d.Blaze3D.openPath(path);
        *///?} else {
        net.minecraft.Util.getPlatform().openFile(path.toFile());
        //?}
    }

    public static void create(Minecraft mc, long seed) {
        String name = "MK5Bench";
        WorldOptions options = new WorldOptions(seed, true, false);
        //? if >=26.1 {
        /*LevelSettings settings = new LevelSettings(name, GameType.SPECTATOR,
                new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT);
        *///?} else {
        LevelSettings settings = new LevelSettings(name, GameType.SPECTATOR, false,
                Difficulty.PEACEFUL, true, new net.minecraft.world.level.GameRules(), WorldDataConfiguration.DEFAULT);
        //?}
        //? if forge {
        mc.createWorldOpenFlows().createFreshLevel(name, settings, options, WorldPresets::createNormalWorldDimensions);
        //?} else {
        /*mc.createWorldOpenFlows().createFreshLevel(name, settings, options, WorldPresets::createNormalWorldDimensions, mc.screen);
        *///?}
    }
}
