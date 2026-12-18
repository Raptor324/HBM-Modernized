package com.hbm_m.test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.bomb.BombMultiBlockEntity;
import com.hbm_m.entity.ModEntities;
import com.hbm_m.entity.mob.EntityMaskMan;
import com.hbm_m.entity.mob.EntityUFO;
import com.hbm_m.entity.projectile.EntityBulletBaseNT;
import com.hbm_m.inventory.fluid.WorldFluids;
import com.hbm_m.inventory.menu.BombMultiMenu;
import com.hbm_m.item.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Merge damage repaired in FFA: multi purpose bomb, sounds, toxic waste, MaskMan and UFO projectiles. */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class BugfixEuropaGameTest {

    private BugfixEuropaGameTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new GameTestAssertException(msg);
    }

    private static Player makePlayer(GameTestHelper helper) {
        //? if < 1.21.1 {
        return helper.makeMockPlayer();
        //?} else {
        /*return helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        *///?}
    }

    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void loadMultiBombByMenu(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        ServerLevel level = helper.getLevel();
        level.setBlock(pos, ModBlocks.BOMB_MULTI.get().defaultBlockState(), Block.UPDATE_ALL);
        BombMultiBlockEntity be = (BombMultiBlockEntity) level.getBlockEntity(pos);
        Player player = makePlayer(helper);
        BombMultiMenu menu = (BombMultiMenu) be.createMenu(1, player.getInventory(), player);

        ItemStack[] load = {
                new ItemStack(Items.TNT), new ItemStack(Items.TNT), new ItemStack(Items.GUNPOWDER),
                new ItemStack(Items.TNT), new ItemStack(Items.TNT), new ItemStack(Items.GUNPOWDER) };

        for (int slot = 0; slot < load.length; slot++) {
            menu.setCarried(load[slot].copy());
            menu.clicked(slot, 0, ClickType.PICKUP, player);
            check(be.getItem(slot).is(load[slot].getItem()) && menu.getCarried().isEmpty(), "slot " + slot + " rejects its part");
            for (Direction side : Direction.values())
                check(!be.canPlaceItemThroughFace(slot, load[slot], side), "open to automation: slot " + slot);
        }
        check(be.isReady(), "fully loaded bomb is not ready");
        check(be.return2type() == 1 && be.return5type() == 1, "gunpowder modules not recognised");

        menu.quickMoveStack(player, 0);
        check(be.getItem(0).isEmpty() && !be.isReady(), "shift click does not unload the bomb");

        be.clearContent();
        level.removeBlock(pos, false);
        helper.succeed();
    }

    /** Every registered sound event needs an entry in sounds.json, otherwise it is silent. */
    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void soundEventsHaveEntries(GameTestHelper helper) {
        Set<String> keys;
        try (InputStream in = BugfixEuropaGameTest.class.getResourceAsStream("/assets/hbm_m/sounds.json")) {
            JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            keys = json.keySet();
        } catch (Exception ex) {
            throw new GameTestAssertException("sounds.json not readable: " + ex);
        }
        List<String> missing = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.SOUND_EVENT.keySet())
            if (id.getNamespace().equals("hbm_m") && !keys.contains(id.getPath())) missing.add(id.getPath());
        check(missing.isEmpty(), "silent sounds: " + missing);
        helper.succeed();
    }

    /** Each sounds.json entry points at an existing .ogg and its subtitle has an English translation. */
    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void soundFilesAndSubtitlesExist(GameTestHelper helper) {
        JsonObject sounds, lang;
        try (InputStream in = BugfixEuropaGameTest.class.getResourceAsStream("/assets/hbm_m/sounds.json");
             InputStream langIn = BugfixEuropaGameTest.class.getResourceAsStream("/assets/hbm_m/lang/en_us.json")) {
            sounds = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            lang = JsonParser.parseReader(new InputStreamReader(langIn, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception ex) {
            throw new GameTestAssertException("sounds.json or en_us.json not readable: " + ex);
        }
        List<String> missingFiles = new ArrayList<>();
        List<String> missingSubtitles = new ArrayList<>();
        for (String event : sounds.keySet()) {
            JsonObject entry = sounds.getAsJsonObject(event);
            if (entry.has("subtitle") && !lang.has(entry.get("subtitle").getAsString()))
                missingSubtitles.add(entry.get("subtitle").getAsString());
            if (!entry.has("sounds")) continue;
            for (var sound : entry.getAsJsonArray("sounds")) {
                JsonObject obj = sound.isJsonObject() ? sound.getAsJsonObject() : null;
                if (obj != null && obj.has("type") && obj.get("type").getAsString().equals("event")) continue;
                ResourceLocation id = ResourceLocation.tryParse(obj != null ? obj.get("name").getAsString() : sound.getAsString());
                boolean ownFile = BugfixEuropaGameTest.class.getResource("/assets/hbm_m/sounds/" + id.getPath() + ".ogg") != null;
                // hbm_m: file must exist; minecraft: an own file with that path means the "hbm_m:" prefix was forgotten
                if (id.getNamespace().equals("hbm_m") ? !ownFile : id.getNamespace().equals("minecraft") && ownFile)
                    missingFiles.add(event + " -> " + id);
            }
        }
        check(missingFiles.isEmpty(), "sound files missing: " + missingFiles);
        check(missingSubtitles.isEmpty(), "subtitles without translation: " + missingSubtitles);
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void toxicBlockIsLiquid(GameTestHelper helper) {
        var fluid = ModBlocks.TOXIC_BLOCK.get().defaultBlockState().getFluidState();
        check(fluid.is(WorldFluids.TOXIC.getSource()) && fluid.isSource(), "toxic_block is not the toxic fluid: " + fluid);
        check(WorldFluids.TOXIC.getSource().defaultFluidState().createLegacyBlock().is(ModBlocks.TOXIC_BLOCK.get()),
                "toxic fluid does not place toxic_block");
        check(BuiltInRegistries.BLOCK.getKey(ModBlocks.TOXIC_BLOCK.get()).getPath().equals("toxic_block"), "wrong id");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void maskManFiresOwnBullets(GameTestHelper helper) {
        EntityMaskMan boss = new EntityMaskMan(ModEntities.MASKMAN.get(), helper.getLevel());
        List<Entity> shots = shoot(helper, boss, target -> {
            boss.setTarget(target);
            for (int i = 0; i < 4; i++) boss.tick();
        });
        checkBullets(shots, boss);
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void ufoFiresOwnBullets(GameTestHelper helper) {
        EntityUFO ufo = new EntityUFO(ModEntities.UFO.get(), helper.getLevel());
        for (String attack : new String[] { "laserAttack", "rocketAttack" }) {
            int[] id = new int[1];
            List<Entity> shots = shoot(helper, ufo, target -> {
                id[0] = target.getId();
                try {
                    Method method = EntityUFO.class.getDeclaredMethod(attack, Entity.class);
                    method.setAccessible(true);
                    method.invoke(ufo, target);
                } catch (ReflectiveOperationException ex) {
                    throw new GameTestAssertException(attack + ": " + ex);
                }
            });
            checkBullets(shots, ufo);
            check(!attack.equals("rocketAttack") || ((EntityBulletBaseNT) shots.get(0)).homingTarget == id[0],
                    "UFO rocket does not home in on its target");
        }
        helper.succeed();
    }

    /** Die fuenf Seeminen des Flugzeugtraegers; die Vorlage nannte sie noch naval_mine, das auf Forge zu Luft wird. */
    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void aircraftCarrierHasNavalMines(GameTestHelper helper) {
        int mines = helper.getLevel().getServer().getStructureManager()
                .getOrCreate(ResourceLocation.fromNamespaceAndPath("hbm_m", "aircraft_carrier"))
                .filterBlocks(BlockPos.ZERO, new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings(),
                        ModBlocks.MINE_NAVAL.get()).size();
        check(mines == 5, "aircraft carrier must contain 5 naval mines, found " + mines);
        helper.succeed();
    }

    /** Minen, Gas und Blindgaenger kommen nur aus HbmWorldGen, nicht zusaetzlich aus dem Datapack. */
    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void minesAndGasAreNotPlacedTwice(GameTestHelper helper) {
        var placed = helper.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.PLACED_FEATURE);
        for (String name : new String[] { "mine_ap", "gas_flammable", "dud_conventional", "dud_nuke", "dud_salted" })
            check(!placed.containsKey(ResourceLocation.fromNamespaceAndPath("hbm_m", name)), name + " is still a placed feature");
        helper.succeed();
    }

    /**
     * Verschmutzung kommt im Raster an: direkt, ueber den Rauchtank-Ueberlauf (Maschinen) und ueber
     * das Verbrennen eines Treibstoffs (FT_Polluting); die Ausbreitung haelt die Werte.
     */
    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void pollutionReachesGrid(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1)).offset(100_000, 0, 100_000);
        var types = com.hbm_m.inventory.fluid.trait.PollutionType.values();
        float[] before = new float[types.length];
        for (var t : types) before[t.ordinal()] = com.hbm_m.handler.pollution.PollutionHandler.getPollution(level, pos, t);

        var soot = com.hbm_m.inventory.fluid.trait.PollutionType.SOOT;
        var poison = com.hbm_m.inventory.fluid.trait.PollutionType.POISON;
        var heavy = com.hbm_m.inventory.fluid.trait.PollutionType.HEAVYMETAL;
        com.hbm_m.handler.pollution.PollutionHandler.incrementPollution(level, pos, poison, 2F);
        // 50 mB Puffer, 3 Einheiten = 300 mB -> 250 mB Ueberlauf = 2.5 Schwermetall
        new com.hbm_m.blockentity.SmokeTankSet(50).pollute(level, pos, heavy, 3F);
        com.hbm_m.blockentity.SmokeTankSet tanks = new com.hbm_m.blockentity.SmokeTankSet(0);
        tanks.pollute(level, pos, com.hbm_m.inventory.fluid.ModFluids.DIESEL.getSource(),
                com.hbm_m.inventory.fluid.trait.FluidTrait.FluidReleaseType.BURN, 100F);

        float dPoison = com.hbm_m.handler.pollution.PollutionHandler.getPollution(level, pos, poison) - before[poison.ordinal()];
        float dHeavy = com.hbm_m.handler.pollution.PollutionHandler.getPollution(level, pos, heavy) - before[heavy.ordinal()];
        float dSoot = com.hbm_m.handler.pollution.PollutionHandler.getPollution(level, pos, soot) - before[soot.ordinal()];
        check(Math.abs(dPoison - 2F) < 0.01F, "poison not stored in grid: " + dPoison);
        check(Math.abs(dHeavy - 2.5F) < 0.01F, "smoke tank overflow not stored in grid: " + dHeavy);
        check(dSoot > 0F, "burning diesel produced no soot");

        com.hbm_m.handler.pollution.PollutionHandler.updateSystem(level);
        check(com.hbm_m.handler.pollution.PollutionHandler.getPollution(level, pos, heavy) > 0F, "grid lost heavy metal after spread tick");
        helper.succeed();
    }

    /**
     * 1.7.10 FluidTrait.onRelease: every trait reacts, scaled by the released amount
     * (FT_Polluting soot for flue gas, FT_VentRadiation for UF6).
     */
    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void fluidReleaseScalesAndRadiates(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1)).offset(-100_000, 0, 100_000);
        var soot = com.hbm_m.inventory.fluid.trait.PollutionType.SOOT;
        var release = com.hbm_m.inventory.fluid.trait.FluidTrait.FluidReleaseType.SPILL;
        var flue = com.hbm_m.inventory.fluid.ModFluids.FLUE.getSource();
        var uf6 = com.hbm_m.inventory.fluid.ModFluids.UF6.getSource();

        float sootBefore = com.hbm_m.handler.pollution.PollutionHandler.getPollution(level, pos, soot);
        com.hbm_m.inventory.fluid.trait.FluidTrait.onRelease(level, pos, flue, null, release, 100);
        float dSoot = com.hbm_m.handler.pollution.PollutionHandler.getPollution(level, pos, soot) - sootBefore;
        float expected = com.hbm_m.api.fluids.bootstrap.ModFluidPollutionPresets.SOOT_GAS * 5F * 100F;
        check(Math.abs(dSoot - expected) < expected * 0.01F + 1E-4F, "flue spill of 100 mB: soot " + dSoot + " expected " + expected);

        BlockPos inside = helper.absolutePos(new BlockPos(1, 1, 1));
        float radBefore = com.hbm_m.radiation.ChunkRadiationManager.getRadiation(level, inside.getX(), inside.getY(), inside.getZ());
        com.hbm_m.inventory.fluid.trait.FluidTrait.onRelease(level, inside, uf6, null, release, 100);
        float dRad = com.hbm_m.radiation.ChunkRadiationManager.getRadiation(level, inside.getX(), inside.getY(), inside.getZ()) - radBefore;
        check(dRad > 1F, "uf6 spill of 100 mB released no radiation: " + dRad);
        helper.succeed();
    }

    /**
     * Original-Strukturen mit NBT-Vorlage entstehen nur ueber das ntm-Raster (NTMWorldGenerator, Haeufigkeit wie
     * im Original), nicht zusaetzlich als eigener Jigsaw-Strukturdatensatz.
     */
    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void originalStructuresAreNotPlacedTwice(GameTestHelper helper) {
        var sets = helper.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET);
        check(sets.containsKey(ResourceLocation.fromNamespaceAndPath("hbm_m", "ntm_structures")), "ntm grid structure set is missing");
        List<String> twice = new ArrayList<>();
        for (String name : new String[] { "ntm_ruins_a", "ntm_ruins_j", "desert_shack_1", "desert_shack_2", "desert_shack_3",
                "aircraft_carrier", "beached_patrol", "broadcasting_tower", "crane", "crashed_plane_1", "crashed_plane_2",
                "crashed_vertibird", "dead_dish_small", "dish", "factory", "forest_chem", "forest_post", "laboratory",
                "lighthouse", "oil_rig", "radio_house", "spire", "tower_base", "vertibird", "water_pump", "meteor_dungeon" })
            if (sets.containsKey(ResourceLocation.fromNamespaceAndPath("hbm_m", name))) twice.add(name);
        check(twice.isEmpty(), "also placed as jigsaw structure set: " + twice);
        helper.succeed();
    }

    /** Jede Block-ID in den Strukturvorlagen existiert; unbekannte IDs werden beim Laden still zu Luft. */
    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void structureTemplatesUseKnownBlocks(GameTestHelper helper) {
        // 1.20.1: data/hbm_m/structures, ab 1.21: data/hbm_m/structure (der Build benennt den Ordner um)
        var rm = helper.getLevel().getServer().getResourceManager();
        java.util.Map<ResourceLocation, net.minecraft.server.packs.resources.Resource> resources = new java.util.HashMap<>();
        for (String dir : new String[] { "structures", "structure" })
            resources.putAll(rm.listResources(dir, rl -> rl.getNamespace().equals("hbm_m") && rl.getPath().endsWith(".nbt")));
        check(!resources.isEmpty(), "no hbm_m structure templates found");
        List<String> unknown = new ArrayList<>();
        for (var entry : resources.entrySet()) {
            try (InputStream in = entry.getValue().open()) {
                unknownBlocks(in, entry.getKey().getPath(), unknown);
            } catch (Exception ex) {
                unknown.add(entry.getKey() + " unreadable: " + ex);
            }
        }
        // ntm-Raster (assets): die Vorlage, deren HEV-Batterie falsch hiess
        try (InputStream in = BugfixEuropaGameTest.class.getResourceAsStream("/assets/hbm_m/structures/tower_base.nbt")) {
            check(in != null, "assets tower_base.nbt missing");
            unknownBlocks(in, "assets/tower_base", unknown);
        } catch (java.io.IOException ex) {
            throw new GameTestAssertException("assets tower_base.nbt unreadable: " + ex);
        }
        check(unknown.isEmpty(), "unknown block ids in structure templates: " + unknown);
        helper.succeed();
    }

    private static void unknownBlocks(InputStream in, String file, List<String> unknown) throws java.io.IOException {
        //? if < 1.21.1 {
        net.minecraft.nbt.CompoundTag data = net.minecraft.nbt.NbtIo.readCompressed(in);
        //?} else {
        /*net.minecraft.nbt.CompoundTag data = net.minecraft.nbt.NbtIo.readCompressed(in, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
        *///?}
        var palette = data.getList("palette", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < palette.size(); i++) {
            // Wie beim Laden: NBTStructure uebersetzt alte Namen (bed, grass ab 1.21, chain ab 26.x)
            String name = com.hbm_m.world.gen.nbt.NBTStructure.substitute(palette.getCompound(i).getString("Name"));
            ResourceLocation id = ResourceLocation.tryParse(name);
            // Vorlagen mit DataVersion 1.20.1: Vanilla wandelt minecraft:grass ab 1.21 beim Laden in short_grass um
            if (name.equals("minecraft:grass") && BuiltInRegistries.BLOCK.containsKey(ResourceLocation.withDefaultNamespace("short_grass"))) continue;
            if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) unknown.add(file + ": " + name);
        }
    }

    /** Original IEnergyReceiverMK2: Ladetempo = Speichergroesse; Montagemaschine waechst wie das Chemiewerk mit. */
    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void machinesChargeAsFastAsOriginal(GameTestHelper helper) {
        BlockPos p = helper.absolutePos(BlockPos.ZERO);
        List<String> bad = new ArrayList<>();
        List<com.hbm_m.blockentity.BaseMachineBlockEntity> machines = List.of(
                new com.hbm_m.blockentity.machines.MachineShredderBlockEntity(p, ModBlocks.SHREDDER.get().defaultBlockState()),
                new com.hbm_m.blockentity.machines.MachineCyclotronBlockEntity(p, ModBlocks.CYCLOTRON.get().defaultBlockState()),
                new com.hbm_m.blockentity.machines.MachineDeuteriumTowerBlockEntity(p, ModBlocks.DEUTERIUM_TOWER.get().defaultBlockState()),
                new com.hbm_m.blockentity.machines.SoyuzLauncherBlockEntity(p, ModBlocks.SOYUZ_LAUNCHER.get().defaultBlockState()),
                new com.hbm_m.blockentity.machines.MachineChemicalPlantBlockEntity(p, ModBlocks.CHEMICAL_PLANT.get().defaultBlockState()),
                new com.hbm_m.blockentity.machines.MachineAdvancedAssemblerBlockEntity(p, ModBlocks.ADVANCED_ASSEMBLY_MACHINE.get().defaultBlockState()));
        for (var be : machines)
            if (be.getReceiveSpeed() != be.getMaxEnergyStored())
                bad.add(be.getClass().getSimpleName() + " " + be.getReceiveSpeed() + "/" + be.getMaxEnergyStored());
        check(bad.isEmpty(), "receive speed differs from capacity: " + bad);
        helper.succeed();
    }

    /** Rezepte wie im Original: DFC-Emitter, Elektrolyseur, Pyrolyseofen, ass.nitra (Zufallsausgabe). */
    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void recipesMatchOriginal(GameTestHelper helper) {
        var rm = helper.getLevel().getRecipeManager();
        check(countOf(rm, "plasma_forge/core_emitter", ModItems.CIRCUIT_CRYSTAL.get()) == 4, "core emitter: 4 crystal circuits expected");
        check(countOf(rm, "assembler/electrolyzer", ModItems.ARC_ELECTRODE.get()) == 1, "electrolyzer: 1 arc electrode expected");
        check(countOf(rm, "assembler/electrolyzer", ModItems.INTEGRATED_CIRCUIT.get()) == 4, "electrolyzer: 4 basic circuits expected");
        check(countOf(rm, "assembler/pyrooven", BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("hbm_m", "cft_ingot"))) == 0, "pyrooven: no CFT expected");
        var nitra = com.hbm_m.platform.recipe.RecipeHooks.getRecipeByKey(rm, ResourceLocation.fromNamespaceAndPath("hbm_m", "assembler/nitra"));
        check(nitra.isPresent() && nitra.get() instanceof com.hbm_m.recipe.AssemblerRecipe, "assembler/nitra missing");
        var groups = ((com.hbm_m.recipe.AssemblerRecipe) nitra.get()).getChanceOutputs();
        check(groups.size() == 1 && groups.get(0).size() == 10, "nitra: one group with 10 variants expected, got " + groups);
        helper.succeed();
    }

    private static int countOf(net.minecraft.world.item.crafting.RecipeManager rm, String path, net.minecraft.world.item.Item item) {
        var r = com.hbm_m.platform.recipe.RecipeHooks.getRecipeByKey(rm, ResourceLocation.fromNamespaceAndPath("hbm_m", path));
        check(r.isPresent(), "recipe missing: " + path);
        int n = 0;
        var ingredients = r.get() instanceof com.hbm_m.recipe.AssemblerRecipe a ? a.getIngredients()
                : ((com.hbm_m.recipe.PlasmaForgeRecipe) r.get()).getIngredients();
        for (var ing : ingredients) if (ing.test(new ItemStack(item))) n++;
        return n;
    }

    /** Morning Glory 30 Schaden, Smaragd-Munition Ruestungsdurchschlag 50/75/50 wie im Original. */
    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void morningGloryMatchesOriginal(GameTestHelper helper) {
        check(com.hbm_m.item.weapon.sedna.factory.XFactoryEnergy.energy_emerald.armorThresholdNegation == 50F
                && com.hbm_m.item.weapon.sedna.factory.XFactoryEnergy.energy_emerald_overcharge.armorThresholdNegation == 75F
                && com.hbm_m.item.weapon.sedna.factory.XFactoryEnergy.energy_emerald_ir.armorThresholdNegation == 50F,
                "emerald threshold negation differs from 50/75/50");
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("hbm_m", "gun_laser_pistol_morning_glory"));
        check(item instanceof com.hbm_m.item.weapon.sedna.ItemGunBaseNT, "morning glory missing: " + item);
        ItemStack stack = new ItemStack(item);
        float dmg = ((com.hbm_m.item.weapon.sedna.ItemGunBaseNT) item).getConfig(stack, 0).getReceivers(stack)[0].getBaseDamage(stack);
        check(dmg == 30F, "morning glory damage " + dmg + " instead of 30");
        helper.succeed();
    }

    /** Maxwell wie im Original: Reichweite 64 + 3 je Effekt-Stufe (addiert), Verbrauch 10000 - 300 je Power-Stufe, 5G 10. */
    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void maxwellUpgradesMatchOriginal(GameTestHelper helper) {
        var be = com.hbm_m.blockentity.machines.TurretBaseBlockEntity.createMaxwell(helper.absolutePos(BlockPos.ZERO),
                ModBlocks.TURRET_MAXWELL.get().defaultBlockState());
        be.setLevel(helper.getLevel());
        check(be.getDetectorRange() == 64D, "maxwell base range " + be.getDetectorRange() + " instead of 64");
        check(be.getMaxwellConsumption() == 10_000L, "maxwell base consumption " + be.getMaxwellConsumption());
        be.getInventory().setStackInSlot(0, new ItemStack(ModItems.UPGRADE_EFFECT_3.get()));
        be.getInventory().setStackInSlot(1, new ItemStack(ModItems.UPGRADE_EFFECT_2.get()));
        be.getInventory().setStackInSlot(2, new ItemStack(ModItems.UPGRADE_POWER_3.get()));
        be.getInventory().setStackInSlot(3, new ItemStack(ModItems.UPGRADE_POWER_1.get()));
        helper.runAfterDelay(25, () -> {
            check(be.getDetectorRange() == 64D + 5 * 3, "maxwell range with effect 3+2: " + be.getDetectorRange());
            check(be.getMaxwellConsumption() == 10_000L - 4 * 300L, "maxwell consumption with power 3+1: " + be.getMaxwellConsumption());
            helper.succeed();
        });
    }

    /**
     * Die grossen Bauwerke aus HbmWorldGen (Wuesten-Kraftwerk, Raumschiff, Dschungelverlies, Pyramide) behalten die
     * Haeufigkeit des Originals (1 in n Chunks): spacing^2 = n, je ein eigenes Set. Kein Raster mit Abstand 1, sonst
     * prueft /locate jeden Chunk.
     */
    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void legacyDungeonsKeepOriginalRate(GameTestHelper helper) {
        var sets = helper.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET);
        List<String> bad = new ArrayList<>();
        for (var kind : com.hbm_m.world.gen.LegacyDungeonStructure.Kind.values()) {
            String dungeon = kind.id;
            int found = 0;
            for (var entry : sets.entrySet()) {
                var set = entry.getValue();
                boolean has = set.structures().stream().anyMatch(s -> s.structure().is(ResourceLocation.fromNamespaceAndPath("hbm_m", dungeon)));
                if (!has) continue;
                found++;
                if (!(set.placement() instanceof net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement rs)
                        || Math.abs(rs.spacing() * rs.spacing() - kind.gridFrequency) > kind.gridFrequency / 20)
                    bad.add(dungeon + " in " + entry.getKey().location() + " off the original rate 1/" + kind.gridFrequency);
                if (set.structures().size() != 1) bad.add(dungeon + " shares " + entry.getKey().location());
            }
            if (found != 1) bad.add(dungeon + " in " + found + " sets");
        }
        check(bad.isEmpty(), bad.toString());
        // Die Erzvorkommen der frueher gemeinsamen Sets haben je ein eigenes Set
        for (String ore : new String[] { "buraxclaster", "multiclaster", "cinnabarclaster", "bedrockoiltest", "recon_outpost_k14" }) {
            boolean placed = sets.stream().anyMatch(set -> set.structures().stream()
                    .anyMatch(s -> s.structure().is(ResourceLocation.fromNamespaceAndPath("hbm_m", ore))));
            check(placed, ore + " lost its structure set");
        }
        // hbm_spread darf sehr dichten Sets (Abstand 1) nicht ausweichen, sonst entsteht keine dieser Strukturen mehr
        var state = helper.getLevel().getChunkSource().getGeneratorState();
        var silo = sets.get(ResourceLocation.fromNamespaceAndPath("hbm_m", "silo"));
        check(silo != null && silo.placement() instanceof com.hbm_m.world.gen.HbmSpreadPlacement, "silo is not on hbm_spread");
        var spread = (com.hbm_m.world.gen.HbmSpreadPlacement) silo.placement();
        int placed = 0;
        for (int cx = 0; cx < 40; cx++)
            for (int cz = 0; cz < 40; cz++) {
                var c = spread.getPotentialStructureChunk(state.getLevelSeed(), cx * spread.spacing(), cz * spread.spacing());
                if (spread.isStructureChunk(state, c.getMinBlockX() >> 4, c.getMinBlockZ() >> 4)) placed++;
            }
        check(placed > 0, "hbm_spread places nothing: every silo candidate is avoided");
        helper.succeed();
    }

    /** /locate und hbm_spread fragen das NTM-Raster mit Chunk-Koordinaten; die Antwort muss in derselben Zelle liegen. */
    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void ntmGridAnswersInChunkCoordinates(GameTestHelper helper) {
        var sets = helper.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET);
        var set = sets.get(ResourceLocation.fromNamespaceAndPath("hbm_m", "ntm_structures"));
        check(set != null && set.placement() instanceof com.hbm_m.world.gen.nbt.NBTStructureGen.GridPlacement, "ntm grid placement is missing");
        var grid = (com.hbm_m.world.gen.nbt.NBTStructureGen.GridPlacement) set.placement();
        int size = grid.spacing();
        for (int[] c : new int[][] { { 0, 0 }, { 100, -100 }, { -1, 1 }, { 4097, 8191 }, { -5000, -333 } }) {
            var found = grid.getPotentialStructureChunk(42L, c[0], c[1]);
            check(Math.floorDiv(found.getMinBlockX() >> 4, size) == Math.floorDiv(c[0], size)
                    && Math.floorDiv(found.getMinBlockZ() >> 4, size) == Math.floorDiv(c[1], size),
                    "grid chunk " + found + " is outside the cell of " + c[0] + "," + c[1]);
        }
        helper.succeed();
    }

    /**
     * RBMK teilweise in nicht tickenden Chunks: der ganze Reaktor friert ein (keine Waerme, kein Kuehlen) und laeuft
     * danach mit denselben Werten weiter. Den nicht tickenden Chunk stellt TEST_NOT_TICKING nach.
     */
    @GameTest(template = "empty15x7x15", batch = "bugfix_europa_rbmk", timeoutTicks = 200)
    public static void rbmkFreezesWhenPartlyNotTicking(GameTestHelper helper) {
        var cols = new ArrayList<com.hbm_m.blockentity.machines.rbmk.RBMKColumnBlockEntity>();
        for (int x = 5; x <= 7; x++) {
            BlockPos p = helper.absolutePos(new BlockPos(x, 1, 7));
            helper.getLevel().setBlock(p, ModBlocks.RBMK_BLANK.get().defaultBlockState(), Block.UPDATE_ALL);
            check(helper.getLevel().getBlockEntity(p) instanceof com.hbm_m.blockentity.machines.rbmk.RBMKColumnBlockEntity, "no rbmk column at " + p);
            cols.add((com.hbm_m.blockentity.machines.rbmk.RBMKColumnBlockEntity) helper.getLevel().getBlockEntity(p));
        }
        var hot = cols.get(0);
        var far = cols.get(2);
        hot.heat = 500;
        com.hbm_m.blockentity.machines.rbmk.RBMKColumnBlockEntity.TEST_NOT_TICKING.add(far.getBlockPos());
        helper.runAfterDelay(20, () -> {
            try {
                check(hot.heat == 500 && cols.get(1).heat == 20 && far.heat == 20,
                        "frozen reactor changed heat: " + hot.heat + " / " + cols.get(1).heat + " / " + far.heat);
                check(hot.isFrozen(helper.getLevel()), "column far from the non-ticking part is not frozen");
            } finally {
                com.hbm_m.blockentity.machines.rbmk.RBMKColumnBlockEntity.TEST_NOT_TICKING.clear();
            }
        });
        helper.runAfterDelay(40, () -> {
            check(!hot.isFrozen(helper.getLevel()), "reactor stays frozen after the chunk ticks again");
            check(hot.heat < 500 && cols.get(1).heat > 20, "reactor did not resume: " + hot.heat + " / " + cols.get(1).heat);
            helper.succeed();
        });
    }

    /** Alter Soyuz-Launcher: mit dem Item setzen und ein paar Sekunden ticken lassen (Absturz nach dem Platzieren). */
    @GameTest(template = "empty15x7x15", batch = "bugfix_europa_soyuz", timeoutTicks = 200)
    public static void soyuzLauncherPlacesAndTicks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // Die volle Struktur ragt bis zu 2 Bloecke ueber die 15x15-Flaeche hinaus; am Boden steht dort unter
        // 1.21.1 der Testrahmen im Weg. Deshalb auf einem eigenen Block hoch ueber der Testflaeche setzen.
        BlockPos floor = helper.absolutePos(new BlockPos(7, 12, 7));
        level.setBlock(floor, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
        Player player = makePlayer(helper);
        ItemStack item = new ItemStack(ModItems.SOYUZ_LAUNCHER.get());
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, item);
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false);
        var ctx = new net.minecraft.world.item.context.BlockPlaceContext(level, player, net.minecraft.world.InteractionHand.MAIN_HAND, item, hit);
        var result = ((net.minecraft.world.item.BlockItem) item.getItem()).place(ctx);
        check(result.consumesAction(), "Soyuz-Launcher nicht gesetzt: " + result);
        BlockPos core = null;
        for (BlockPos p : BlockPos.betweenClosed(floor.offset(-2, 0, -2), floor.offset(2, 6, 2))) {
            if (level.getBlockEntity(p) instanceof com.hbm_m.blockentity.machines.SoyuzLauncherBlockEntity) { core = p.immutable(); break; }
        }
        check(core != null, "kein SoyuzLauncherBlockEntity nach dem Setzen");
        final BlockPos c = core;
        helper.runAfterDelay(60, () -> {
            check(level.getBlockEntity(c) instanceof com.hbm_m.blockentity.machines.SoyuzLauncherBlockEntity, "Launcher nach 60 Ticks weg");
            level.destroyBlock(c, false);
            level.removeBlock(floor, false);
            helper.succeed();
        });
    }

    private static void checkBullets(List<Entity> shots, Entity shooter) {
        check(!shots.isEmpty(), shooter.getType() + " fired nothing");
        for (Entity shot : shots)
            check(shot instanceof EntityBulletBaseNT, shooter.getType() + " fired a placeholder: " + shot.getType());
    }

    /** Lets a mob attack a pig 12 blocks away and takes the new entities out of the world before they can tick. */
    private static List<Entity> shoot(GameTestHelper helper, LivingEntity mob, Consumer<LivingEntity> attack) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        mob.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        LivingEntity target = helper.spawn(EntityType.PIG, new BlockPos(1, 2, 1));
        target.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 12.5);

        AABB area = new AABB(pos).inflate(16);
        List<Entity> before = level.getEntities((Entity) null, area, e -> true);
        attack.accept(target);
        List<Entity> shots = new ArrayList<>(level.getEntities((Entity) null, area, e -> true));
        shots.removeAll(before);
        shots.forEach(Entity::discard);
        target.discard();
        return shots;
    }
}
