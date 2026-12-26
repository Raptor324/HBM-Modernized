package com.hbm_m.platform;

import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;

/** Only expose vehicle definitions to a loader that understands them. */
public final class SbwVehiclePack {
    private SbwVehiclePack() {}

    //? if forge {
    public static void register(net.minecraftforge.event.AddPackFindersEvent event) {
        if (event.getPackType() != PackType.SERVER_DATA || SbwSupport.current() != SbwSupport.ENABLED) return;
        var root = net.minecraftforge.fml.ModList.get().getModFileById("hbm_m").getFile().findResource("packs/sbw");
        event.addRepositorySource(output -> {
            var pack = Pack.readMetaAndCreate("hbm_m:sbw", Component.literal("HBM Superb Warfare vehicles"), true,
                    id -> new net.minecraft.server.packs.PathPackResources(id, root, true),
                    PackType.SERVER_DATA, Pack.Position.BOTTOM, PackSource.BUILT_IN);
            if (pack != null) output.accept(pack);
        });
    }
    //?} else {
    /*public static void register(net.neoforged.neoforge.event.AddPackFindersEvent event) {
        if (event.getPackType() != PackType.SERVER_DATA || SbwSupport.current() != SbwSupport.ENABLED) return;
        event.addPackFinders(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("hbm_m", "packs/sbw"),
                PackType.SERVER_DATA, Component.literal("HBM Superb Warfare vehicles"),
                PackSource.BUILT_IN, true, Pack.Position.BOTTOM);
    }
    *///?}
}
