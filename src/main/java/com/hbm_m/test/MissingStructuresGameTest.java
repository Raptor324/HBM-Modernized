package com.hbm_m.test;

import java.io.InputStream;

import com.hbm_m.config.StructureConfig;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** N1: die vier Strukturen aus dem Original (Schutzbunker-Haus, Arktisstation, Militaerbasis, U-Boot). */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class MissingStructuresGameTest {

    private MissingStructuresGameTest() {}

    private static final String[] NAMES = { "falloutshelter_house", "abandoned_arcticstation", "military_base", "submarine" };

    private static void check(boolean ok, String msg) {
        if (!ok) throw new GameTestAssertException(msg);
    }

    /** Jede Datei laesst sich lesen und nennt nur Bloecke, die es in dieser Version gibt (sonst wuerde Luft gebaut). */
    @GameTest(template = "empty3x3x3", batch = "missing_structures")
    public static void missingStructures_blocksExist(GameTestHelper h) throws Exception {
        for (String name : NAMES) {
            try (InputStream in = MissingStructuresGameTest.class.getResourceAsStream("/assets/hbm_m/structures/" + name + ".nbt")) {
                check(in != null, name + ".nbt fehlt");
                //? if < 1.21.1 {
                CompoundTag data = NbtIo.readCompressed(in);
                //?} else {
                /*CompoundTag data = NbtIo.readCompressed(in, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
                *///?}
                ListTag size = data.getList("size", Tag.TAG_INT);
                check(size.size() == 3 && size.getInt(0) > 0 && size.getInt(1) > 0 && size.getInt(2) > 0, name + ": Groesse " + size);
                ListTag palette = data.getList("palette", Tag.TAG_COMPOUND);
                int solid = 0;
                for (int i = 0; i < palette.size(); i++) {
                    String block = com.hbm_m.world.gen.nbt.NBTStructure.substitute(palette.getCompound(i).getString("Name"));
                    ResourceLocation id = ResourceLocation.tryParse(block);
                    check(id != null && BuiltInRegistries.BLOCK.containsKey(id), name + ": unbekannter Block " + block);
                    if (!block.equals("minecraft:air")) solid++;
                }
                check(solid >= 20, name + ": nur " + solid + " Blockarten");
                check(data.getList("blocks", Tag.TAG_COMPOUND).size() > 1000, name + ": zu wenige Bloecke");
            }
        }
        h.succeed();
    }

    /**
     * Mehrblock-Maschinen (Frachttor, Getraenkeautomat, Silo-Luke, rostige Startrampe) stehen in der Richtung aus den
     * Original-Metadaten: Mit falscher Richtung passen die Dummies des Originals nicht zur Schablone und werden verworfen.
     */
    @GameTest(template = "empty3x3x3", batch = "missing_structures")
    public static void missingStructures_multiblocksFit(GameTestHelper h) {
        int[] mil = com.hbm_m.main.StructureManager.military_base.getMultiblockStats();
        int[] sub = com.hbm_m.main.StructureManager.submarine.getMultiblockStats();
        String info = "Militaerbasis " + java.util.Arrays.toString(mil) + ", U-Boot " + java.util.Arrays.toString(sub)
                + " {Steuerbloecke, Teile, neu, verworfen, blockiert}";
        check(mil[0] == 4 && sub[0] == 2, "Steuerbloecke fehlen: " + info);
        check(mil[3] == 0 && sub[3] == 0, "Dummies passen nicht zur Richtung: " + info);
        h.succeed();
    }

    /**
     * N5: Im Original zaehlt der Standard aus createConfigInt (z. B. meteoriteSpawn 200), nicht der Feldwert (500),
     * der beim Laden ueberschrieben wird. Die Werte des Ports stimmen damit ueberein und sollen so bleiben.
     */
    @GameTest(template = "empty3x3x3", batch = "missing_structures")
    public static void configDefaults_likeOriginalConfig(GameTestHelper h) {
        check(com.hbm_m.config.WorldConfig.meteoriteSpawn == 200, "meteoriteSpawn " + com.hbm_m.config.WorldConfig.meteoriteSpawn);
        check(com.hbm_m.config.WorldConfig.asbestosSpawn == 2, "asbestosSpawn " + com.hbm_m.config.WorldConfig.asbestosSpawn);
        check(com.hbm_m.config.WorldConfig.uraniumSpawn == 7, "uraniumSpawn " + com.hbm_m.config.WorldConfig.uraniumSpawn);
        check(StructureConfig.dishSpawnWeight == 10 && StructureConfig.lighthouseSpawnWeight == 1 && StructureConfig.radioSpawnWeight == 25,
                "dish/lighthouse/radio " + StructureConfig.dishSpawnWeight + "/" + StructureConfig.lighthouseSpawnWeight + "/" + StructureConfig.radioSpawnWeight);
        check(StructureConfig.plainsNullWeight == 20 && StructureConfig.oceanNullWeight == 35 && StructureConfig.structureMaxChunks == 16,
                "plainsNull/oceanNull/maxChunks " + StructureConfig.plainsNullWeight + "/" + StructureConfig.oceanNullWeight + "/" + StructureConfig.structureMaxChunks);
        h.succeed();
    }

    /** Gewichte wie im Original (StructureConfig 5.44/5.45/5.46/5.49). */
    @GameTest(template = "empty3x3x3", batch = "missing_structures")
    public static void missingStructures_originalWeights(GameTestHelper h) {
        check(StructureConfig.falloutShelterHouseSpawnWeight == 15, "falloutShelterHouse " + StructureConfig.falloutShelterHouseSpawnWeight);
        check(StructureConfig.abandonedArcticStationSpawnWeight == 5, "abandonedArcticStation " + StructureConfig.abandonedArcticStationSpawnWeight);
        check(StructureConfig.militaryBaseSpawnWeight == 1, "militaryBase " + StructureConfig.militaryBaseSpawnWeight);
        check(StructureConfig.submarineSpawnWeight == 2, "submarine " + StructureConfig.submarineSpawnWeight);
        h.succeed();
    }
}
