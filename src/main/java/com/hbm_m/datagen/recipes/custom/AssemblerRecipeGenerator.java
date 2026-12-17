package com.hbm_m.datagen.recipes.custom;
//? if forge {
import java.util.function.Consumer;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.datagen.recipes.ModRecipeProvider;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.material.MaterialShape;
import com.hbm_m.item.material.ModMaterialItems;
import com.hbm_m.item.material.ModMaterials;
import com.hbm_m.lib.RefStrings;

import net.minecraft.data.recipes.FinishedRecipe;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.Tags;

/**
 * Port-Notbehelfe fuer die Montagemaschine. Die Originalrezepte stehen 1:1 in {@link AssemblyMachineRecipeGenerator};
 * hier bleiben nur Rezepte fuer Dinge, die das Original NICHT in der Montagemaschine baut (Amboss-Konstruktion,
 * Werkbank, Lichtbogenschweisser), deren Original-Rezeptweg im Port aber noch fehlt - sonst waeren sie im
 * Survival nicht herstellbar - sowie Port-eigene Inhalte (9M723, Topol, mobile Startrampe). Sobald der
 * Original-Weg portiert ist, gehoert das jeweilige Rezept hier entfernt.
 */
public final class AssemblerRecipeGenerator {

    private AssemblerRecipeGenerator() {
    }

    public static void generate(Consumer<FinishedRecipe> writer) {
        registerMainRecipes(writer);
        registerElectronics(writer);
        registerPlateRecipes(writer);
        registerCastPlateRecipes(writer);
        registerDoorRecipes(writer);
        registerMissileRecipes(writer);
        registerMachineParts(writer);
        registerMachines(writer);
        registerGenerators(writer);
        registerAccelerators(writer);
        registerReactors(writer);
        registerUpgrades(writer);
        registerBombParts(writer);
        registerMissileParts(writer);
        registerAmmo(writer);
        registerSpace(writer);
        registerTurrets(writer);
        registerGapMachines(writer);

        // Genuinely blocked — original recipe needs an item/block/enum system that doesn't exist in this
        // port yet (ItemExpensive, colored keys, BLOCK_CAP, modular missile parts, nuke output
        // blocks, ore-dict-style tag aggregates like ANY_RESISTANTALLOY/ANY_HIGHEXPLOSIVE, PA_COIL, etc.).
        // See AssemblerRecipeGenerator gap-analysis notes for the full skipped list.
    }

    /**
     * MVP-Turret-Varianten (Original: Assembly-Machine-Rezepte in AssemblyMachineRecipes.java,
     * ass.turretX). Exakte Original-Zutaten nicht 1:1 uebernommen (das Original nutzt materialspezifische
     * Formen wie GUNMETAL.mechanism(), die es in diesem Port nicht gibt) - stattdessen plausible,
     * nach Tier skalierte Annaeherung mit vorhandenen Items.
     */
    private static void registerTurrets(Consumer<FinishedRecipe> writer) {

    }

    /**
     * Gap-fill: machines that were fully implemented (block/blockentity/menu/GUI) but had no way to be
     * crafted in survival. Ported from 1.7.10 AssemblyMachineRecipes.java where a matching ass.* entry
     * exists; ANY_RESISTANTALLOY is substituted with ADVANCED_ALLOY (no oredict tag-aggregate equivalent
     * in this port, same substitution convention as elsewhere in this file), ANY_TAR with RUBBER (no
     * tar-specific material exists in this port). ass.combinationoven / ass.deuttower did not exist as
     * Assembler recipes in the original — the combination oven was an Anvil-construction recipe and the
     * fraction tower a plain shaped crafting-table recipe; both are adapted here into Assembler recipes
     * using their original ingredient lists (fluid costs, where present, are omitted, matching how
     * registerAmmo() already handles gas-fluid costs elsewhere in this file). The plain reactor Breeder
     * (not Fusion Breeder) had no craftable recipe anywhere in the original (loot/starter-kit only) — its
     * recipe below is invented, scaled to the same tier as the other reactor multiblock parts in
     * registerReactors().
     */
    private static void registerGapMachines(Consumer<FinishedRecipe> writer) {

        // Compressor already has an Assembler recipe registered further down this file (from an
        // earlier pass) - not duplicating it here.

        // Industrial Generator — no ass.* recipe existed in the original 1.7.10 either; invented here.
        AssemblerRecipeBuilder.assemblerRecipe(new ItemStack(ModBlocks.INDUSTRIAL_GENERATOR.get(), 1), 200, 120)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.INGOT), 24)
                .addIngredient(ModMaterialItems.item(ModMaterials.IRON, MaterialShape.PLATE), 12)
                .addIngredient(ModItems.MOTOR.get(), 2)
                .addIngredient(ModItems.PIPE_STEEL.get(), 4)
                .save(writer, "industrial_generator");

        // Breeder (plain fission reactor breeder, not Fusion Breeder) — genuinely had no craftable recipe
        // anywhere in the original (obtainable only via loot/starter kit). Invented here, scaled to the
        // same tier as the other reactor multiblock components in registerReactors().
        AssemblerRecipeBuilder.assemblerRecipe(new ItemStack(ModBlocks.BREEDER.get(), 1), 300, 100)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE_CAST), 8)
                .addIngredient(ModMaterialItems.item(ModMaterials.LEAD, MaterialShape.PLATE), 8)
                .addIngredient(ModItems.NEUTRON_REFLECTOR.get(), 4)
                .addIngredient(ModItems.PIPE_STEEL.get(), 6)
                .addIngredient(ModItems.MOTOR.get(), 2)
                .addIngredient(ModItems.ANALOG_CIRCUIT.get(), 2)
                .save(writer, "breeder");

        // Das Original hat fuer das Steuerpult weder Bauplan noch Kreativreiter-Eintrag
        // (setCreativeTab(null)); hier ein Rezept auf dem Niveau der uebrigen Reaktorbauteile,
        // damit der Block ueberhaupt erreichbar ist.
        AssemblerRecipeBuilder.assemblerRecipe(new ItemStack(ModBlocks.MACHINE_CONTROLLER.get(), 1), 200, 100)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE), 4)
                .addIngredient(ModItems.ANALOG_CIRCUIT.get(), 2)
                .addIngredient(ModItems.REACTOR_SENSOR.get(), 1)
                .addIngredient(ModMaterialItems.item(ModMaterials.RED_COPPER, MaterialShape.WIRE), 6)
                .save(writer, "machine_controller");


        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModBlocks.LPW2.get().asItem(), 1), 600, 500)
                .addIngredient(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.PLATE), 24)
                .addIngredient(ModItems.COIL_TUNGSTEN.get(), 12)
                .addIngredient(ModItems.ADVANCED_CIRCUIT.get(), 6)
                .addIngredient(ModItems.CRT_DISPLAY.get(), 1)
                .save(writer, "lpw2");

        registerParticleAccelerator(writer);
    }

    /** Bauteile und Spulen des Teilchenbeschleunigers. Das Original hat dafuer keine Rezepte. */
    private static void registerParticleAccelerator(java.util.function.Consumer<FinishedRecipe> writer) {

    }

    private static void coil(java.util.function.Consumer<FinishedRecipe> writer,
                             net.minecraft.world.item.Item result, ModMaterials material,
                             MaterialShape wireShape) {
        AssemblerRecipeBuilder.assemblerRecipe(new ItemStack(result, 1), 200, 100)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE), 2)
                .addIngredient(ModMaterialItems.item(material, wireShape),
                        wireShape == MaterialShape.WIRE ? 16 : 8)
                .save(writer, "pa_coil_" + material.name().toLowerCase(java.util.Locale.ROOT));
    }

    /** Cloth / small parts — port of 1.7.10 ass.platemixed, ass.hazcloth, ass.firecloth, ass.filtercoal. */
    private static void registerMachineParts(Consumer<FinishedRecipe> writer) {

    }

    /** Standalone machines — port of 1.7.10 pumpjack/flarestack/crackingtower/coker/compressor/silex/drillbits/slopper/mininglaser/strandcaster. */
    private static void registerMachines(Consumer<FinishedRecipe> writer) {

    }

    /** Generators / pistons — port of 1.7.10 dieselgen, pistonset(steel/desh/starmetal), hephaestus. */
    private static void registerGenerators(Consumer<FinishedRecipe> writer) {

    }

    /** Particle accelerator components — port of 1.7.10 beamline/rfc/quadrupole/dipole/source/detector/exposurechamber. */
    private static void registerAccelerators(Consumer<FinishedRecipe> writer) {

    }

    /** RBMK / PWR reactor components — port of 1.7.10 ass.rbmk and the pwr* family. */
    private static void registerReactors(Consumer<FinishedRecipe> writer) {

    }

    // Die Fusionsreaktor-Rezepte stehen jetzt vollstaendig in FusionAssemblerRecipeGenerator:
    // dort sind alle elf Originalrezepte enthalten (inkl. Klystron, MHDT, Koppler, Plasmaschmiede
    // und Torus-Kern) und die ANY_RESISTANTALLOY-/Schaltkreis-Zuordnung entspricht dem Original.

    /** WATZ reactor rods — port of 1.7.10 ass.watzrod / ass.watzcooler. */
    private static void registerUpgrades(Consumer<FinishedRecipe> writer) {

    }

    /** Nuclear bomb components — port of 1.7.10 wiring/core1/boyshield/boytarget/boybullet/manigniter/mancore/mikecore/mikedeut/mikecooler/fleijacore/soliniumcore. */
    private static void registerBombParts(Consumer<FinishedRecipe> writer) {

    }

    /** Missile warheads/thrusters — port of 1.7.10 warheadhe1/warheadcl1-3/thrusternerva. */
    private static void registerMissileParts(Consumer<FinishedRecipe> writer) {

    }

    /** Chemical artillery shells — port of 1.7.10 shellchlorine/shellphosgene/shellmustard.
     * NOTE: original recipes also consumed 4000mB of the respective gas fluid; the assembler recipe
     * system in this port has no fluid-input support, so the fluid cost is omitted here. */
    private static void registerAmmo(Consumer<FinishedRecipe> writer) {

    }

    /** Space program — port of 1.7.10 soyuzcore/satellitemapper/satellitescanner/satelliteradar/satelliteresonator. */
    private static void registerSpace(Consumer<FinishedRecipe> writer) {

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.SAT_HEAD_MAPPER.get(), 1), 600, 100)
                .addIngredient(ModItems.SHELL_STEEL.get(), 3)
                .addIngredient(ModMaterialItems.item(ModMaterials.DESH, MaterialShape.PLATE), 4)
                .addIngredient(ModItems.ADVANCED_CIRCUIT.get(), 4)
                .addIngredient(ModBlocks.GLASS_QUARTZ.get().asItem(), 8)
                .save(writer, "satellitemapper");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.SAT_HEAD_SCANNER.get(), 1), 600, 100)
                .addIngredient(ModItems.SHELL_STEEL.get(), 3)
                .addIngredient(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.PLATE_CAST), 8)
                .addIngredient(ModMaterialItems.item(ModMaterials.DESH, MaterialShape.PLATE), 4)
                .addIngredient(ModItems.MAGNETRON.get(), 8)
                .addIngredient(ModItems.ADVANCED_CIRCUIT.get(), 8)
                .save(writer, "satellitescanner");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.SAT_HEAD_RADAR.get(), 1), 600, 100)
                .addIngredient(ModItems.SHELL_STEEL.get(), 3)
                .addIngredient(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.PLATE_CAST), 12)
                .addIngredient(ModItems.MAGNETRON.get(), 12)
                .addIngredient(ModItems.COIL_GOLD.get(), 16)
                .addIngredient(ModItems.ADVANCED_CIRCUIT.get(), 4)
                .save(writer, "satelliteradar");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.SAT_HEAD_RESONATOR.get(), 1), 600, 100)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE_CAST), 6)
                .addIngredient(ModMaterialItems.item(ModMaterials.STARMETAL, MaterialShape.INGOT), 12)
                .addIngredient(ModMaterialItems.item(ModMaterials.POLYMER, MaterialShape.INGOT), 48)
                .addIngredient(ModMaterialItems.item(ModMaterials.XEN, MaterialShape.CRYSTAL), 1)
                .addIngredient(ModItems.ADVANCED_CIRCUIT.get(), 16)
                .save(writer, "satelliteresonator");
    }


    private static void registerMainRecipes(Consumer<FinishedRecipe> writer) {

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.GRENADE_NUC.get(), 3), 160, 250)
                .addIngredient(ModMaterialItems.item(ModMaterials.PLUTONIUM, MaterialShape.BILLET), 1)
                .addIngredient(ModMaterialItems.item(ModMaterials.RED_COPPER, MaterialShape.WIRE), 6)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE), 3)
                .addIngredient(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.PLATE), 3)
                .save(writer, "grenade_nuc");

        // machine_large_turbine — no ass.machineLargeTurbine recipe existed in the original 1.7.10 either; invented here.
        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModBlocks.MACHINE_LARGE_TURBINE.get(), 1), 320, 500)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE), 24)
                .addIngredient(ModMaterialItems.item(ModMaterials.RUBBER, MaterialShape.INGOT), 8)
                .addIngredient(ModItems.TURBINE_TUNGSTEN.get(), 4)
                .addIngredient(ModMaterialItems.item(ModMaterials.GOLD, MaterialShape.WIRE_DENSE), 8)
                .addIngredient(ModItems.PIPE_DURA_STEEL.get(), 8)
                .addIngredient(ModItems.INTEGRATED_CIRCUIT.get(), 4)
                .save(writer, "machine_large_turbine");

        // reactor_research — no ass.reactorResearch recipe existed in the original 1.7.10 either; invented here.
        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.REACTOR_RESEARCH.get(), 1), 200, 350)
                .addIngredient(ModMaterialItems.item(ModMaterials.LEAD, MaterialShape.PLATE), 8)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE), 8)
                .addIngredient(ModMaterialItems.item(ModMaterials.GRAPHITE, MaterialShape.INGOT), 8)
                .addIngredient(ModItems.INTEGRATED_CIRCUIT.get(), 2)
                .save(writer, "reactor_research");

    }

    private static void registerDoorRecipes(Consumer<FinishedRecipe> writer) {

    }

    private static void registerElectronics(Consumer<FinishedRecipe> writer) {

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModBlocks.MACHINE_BATTERY.get(), 1), 80, 150)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE), 12)
                .addIngredient(ModItems.SULFUR.get(), 12)
                .addIngredient(ModMaterialItems.item(ModMaterials.LEAD, MaterialShape.POWDER), 12)
                .save(writer, "battery");

    }
    private static void registerBombRecipes(Consumer<FinishedRecipe> writer) {
        AssemblerRecipeBuilder.assemblerRecipe(  //TODO: WIP RECIPES, NEEDS REWORK WHEN FULL PROCESSING IS PORTED
                        new ItemStack(ModItems.BALL_TNT.get(), 10), 80, 150)
                .addIngredient(Ingredient.of(ModBlocks.FREAKY_ALIEN_BLOCK.get()), 1)
                .addIngredient(ModItems.SULFUR.get(), 4)
                .addIngredient(ModMaterialItems.item(ModMaterials.LEAD, MaterialShape.POWDER), 4)
                .save(writer, "ball_tnt");

        AssemblerRecipeBuilder.assemblerRecipe(  //TODO: WIP RECIPES, NEEDS REWORK WHEN FULL PROCESSING IS PORTED
                        new ItemStack(ModBlocks.NUKE_FAT_MAN.get(), 1), 80, 150)
                .addIngredient(ModMaterialItems.item(ModMaterials.ADVANCED_ALLOY, MaterialShape.PLATE), 16)
                .addIngredient(ModMaterialItems.item(ModMaterials.IRON, MaterialShape.PLATE), 40)
                .addIngredient(ModMaterialItems.item(ModMaterials.COPPER, MaterialShape.WIRE), 10)
                .addIngredient(ModMaterialItems.item(ModMaterials.LEAD, MaterialShape.POWDER), 4)
                .save(writer, "nuke_fat_man");

        AssemblerRecipeBuilder.assemblerRecipe(  //TODO: WIP RECIPES, NEEDS REWORK WHEN FULL PROCESSING IS PORTED
                        new ItemStack(ModBlocks.NUKE_PROTOTYPE.get(), 1), 80, 150)
                .addIngredient(ModMaterialItems.item(ModMaterials.ADVANCED_ALLOY, MaterialShape.PLATE), 16)
                .addIngredient(ModMaterialItems.item(ModMaterials.IRON, MaterialShape.PLATE), 40)
                .addIngredient(ModMaterialItems.item(ModMaterials.COPPER, MaterialShape.WIRE), 10)
                .addIngredient(ModMaterialItems.item(ModMaterials.LEAD, MaterialShape.POWDER), 4)
                .save(writer, "nuke_prototype");

        // ─── Большие ядерные бомбы ───

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModBlocks.NUKE_GADGET.get(), 1), 120, 100)
                .addIngredient(ModMaterialItems.item(ModMaterials.IRON, MaterialShape.PLATE), 24)
                .addIngredient(ModMaterialItems.item(ModMaterials.ALUMINUM, MaterialShape.PLATE), 12)
                .addIngredient(ModMaterialItems.item(ModMaterials.COPPER, MaterialShape.WIRE), 16)
                .addIngredient(ModItems.GADGET_WIREING.get(), 1)
                .addIngredient(ModItems.GADGET_CORE.get(), 1)
                .addIngredient(ModItems.FAT_MAN_EXPLOSIVE.get(), 1)
                .save(writer, "nuke_gadget");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModBlocks.NUKE_BOY.get(), 1), 120, 100)
                .addIngredient(ModMaterialItems.item(ModMaterials.IRON, MaterialShape.PLATE), 24)
                .addIngredient(ModMaterialItems.item(ModMaterials.COPPER, MaterialShape.WIRE), 12)
                .addIngredient(ModItems.BOY_SHIELDING.get(), 1)
                .addIngredient(ModItems.BOY_TARGET.get(), 1)
                .addIngredient(ModItems.BOY_BULLET.get(), 1)
                .addIngredient(ModItems.BOY_PROPELLANT.get(), 1)
                .addIngredient(ModItems.BOY_IGNITER.get(), 1)
                .save(writer, "nuke_boy");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModBlocks.NUKE_MIKE.get(), 1), 200, 100)
                .addIngredient(ModMaterialItems.item(ModMaterials.ADVANCED_ALLOY, MaterialShape.PLATE), 16)
                .addIngredient(ModMaterialItems.item(ModMaterials.IRON, MaterialShape.PLATE), 48)
                .addIngredient(ModItems.EXPLOSIVE_LENSES.get(), 1)
                .addIngredient(ModItems.FAT_MAN_CORE.get(), 1)
                .addIngredient(ModItems.MIKE_CORE.get(), 1)
                .addIngredient(ModItems.MIKE_DEUT.get(), 1)
                .addIngredient(ModItems.MIKE_COOLING_UNIT.get(), 1)
                .save(writer, "nuke_mike");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModBlocks.NUKE_TSAR.get(), 1), 400, 100)
                .addIngredient(ModMaterialItems.item(ModMaterials.ADVANCED_ALLOY, MaterialShape.PLATE), 32)
                .addIngredient(ModMaterialItems.item(ModMaterials.IRON, MaterialShape.PLATE), 64)
                .addIngredient(ModItems.EXPLOSIVE_LENSES.get(), 1)
                .addIngredient(ModItems.FAT_MAN_CORE.get(), 1)
                .addIngredient(ModItems.TSAR_CORE.get(), 1)
                .save(writer, "nuke_tsar");

        // ─── Специальные заряды ───

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModBlocks.NUKE_FLEIJA.get(), 1), 250, 100)
                .addIngredient(ModMaterialItems.item(ModMaterials.ADVANCED_ALLOY, MaterialShape.PLATE), 20)
                .addIngredient(ModItems.FLEIJA_IGNITER.get(), 2)
                .addIngredient(ModItems.FLEIJA_PROPELLANT.get(), 3)
                .addIngredient(ModItems.FLEIJA_CORE.get(), 6)
                .save(writer, "nuke_fleija");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModBlocks.NUKE_SOLINIUM.get(), 1), 300, 100)
                .addIngredient(ModMaterialItems.item(ModMaterials.ADVANCED_ALLOY, MaterialShape.PLATE), 20)
                .addIngredient(ModItems.SOLINIUM_IGNITER.get(), 4)
                .addIngredient(ModItems.SOLINIUM_PROPELLANT.get(), 4)
                .addIngredient(ModItems.SOLINIUM_CORE.get(), 1)
                .save(writer, "nuke_solinium");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModBlocks.NUKE_N2.get(), 1), 150, 100)
                .addIngredient(ModMaterialItems.item(ModMaterials.IRON, MaterialShape.PLATE), 32)
                .addIngredient(ModItems.N2_CHARGE.get(), 12)
                .save(writer, "nuke_n2");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModBlocks.NUKE_FSTBMB.get(), 1), 350, 100)
                .addIngredient(ModMaterialItems.item(ModMaterials.ADVANCED_ALLOY, MaterialShape.PLATE), 16)
                .addIngredient(ModMaterialItems.item(ModMaterials.IRON, MaterialShape.PLATE), 32)
                .addIngredient(ModItems.EGG_BALEFIRE.get(), 1)
                .addIngredient(Ingredient.of(
                        ModItems.BATTERY_SPARK.get(),
                        ModItems.BATTERY_TRIXITE.get()), 1)
                .save(writer, "nuke_fstbmb");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModBlocks.NUKE_CUSTOM.get(), 1), 100, 100)
                .addIngredient(ModMaterialItems.item(ModMaterials.IRON, MaterialShape.PLATE), 24)
                .addIngredient(ModMaterialItems.item(ModMaterials.ALUMINUM, MaterialShape.PLATE), 12)
                .addIngredient(ModItems.ADVANCED_CIRCUIT.get(), 4)
                .addIngredient(ModMaterialItems.item(ModMaterials.COPPER, MaterialShape.WIRE), 16)
                .save(writer, "nuke_custom");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModBlocks.BOMB_MULTI.get(), 1), 60, 100)
                .addIngredient(net.minecraft.world.item.Items.TNT, 4)
                .addIngredient(net.minecraft.world.item.Items.GUNPOWDER, 8)
                .addIngredient(ModMaterialItems.item(ModMaterials.IRON, MaterialShape.PLATE), 8)
                .save(writer, "bomb_multi");
    }

    private static void registerCastPlateRecipes(Consumer<FinishedRecipe> writer) {

    }

    private static void registerPlateRecipes(Consumer<FinishedRecipe> writer) {

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModMaterialItems.item(ModMaterials.GUNSTEEL, MaterialShape.PLATE), 2), 60, 100)
                .addIngredient(ModMaterialItems.item(ModMaterials.GUNSTEEL, MaterialShape.INGOT), 3)
                .withBlueprintPool("plates")
                .save(writer, "plate_gunsteel_from_ingots");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModMaterialItems.item(ModMaterials.ADVANCED_ALLOY, MaterialShape.PLATE), 2), 60, 100)
                .addIngredient(ModMaterialItems.item(ModMaterials.ADVANCED_ALLOY, MaterialShape.INGOT), 3)
                .withBlueprintPool("plates")
                .save(writer, "plate_advanced_alloy_from_ingots");

    }

    private static void registerMissileRecipes(Consumer<FinishedRecipe> writer) { // TODO: WIP RECIPES, NEEDS REWORK WHEN FULL PROCESSING IS PORTED
        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.LAUNCH_PAD.get(), 1), 200, 100)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE_CAST), 6)
                .addIngredient(Ingredient.of(ModBlocks.CONCRETE.get(),
                                             Blocks.WHITE_CONCRETE), 64)
                .addIngredient(Ingredient.of(
                        ModMaterialItems.item(ModMaterials.POLYMER, MaterialShape.INGOT),
                        ModMaterialItems.item(ModMaterials.BAKELITE, MaterialShape.INGOT),
                        ModMaterialItems.item(ModMaterials.IRON, MaterialShape.PLATE)), 16)
                .addIngredient(Ingredient.of(ModBlocks.DECO_STEEL_SCAFFOLD.get()), 24)
                .addIngredient(ModItems.ADVANCED_CIRCUIT.get(), 2)
                .save(writer, "assembler/launch_pad");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.WARHEAD_GENERIC_MEDIUM.get(), 1), 200, 100)
                .addIngredient(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.PLATE), 8)
                .addIngredient(ModItems.BALL_TNT.get(), 4)
                .addIngredient(ModItems.ANALOG_CIRCUIT.get(), 1)
                .save(writer, "assembler/warhead_generic_medium");

        // Tier 0 — micro / ABM (cheap test crafts)
        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.MISSILE_TEST.get(), 1), 60, 100)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE), 2)
                .addIngredient(Items.IRON_INGOT, 4)
                .addIngredient(Items.REDSTONE, 2)
                .addIngredient(Items.GUNPOWDER, 4)
                .save(writer, "missile_test");

        // Tier 2 — strong (missile_strong собирается в дуговой сварке из warhead/fuel_tank/thruster)

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.MISSILE_DOOMSDAY_RUSTED.get(), 1), 160, 300)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE), 8)
                .addIngredient(ModMaterialItems.item(ModMaterials.PLUTONIUM, MaterialShape.BILLET), 2)
                .addIngredient(Items.IRON_NUGGET, 16)
                .addIngredient(ModItems.BALL_TNT.get(), 2)
                .save(writer, "missile_doomsday_rusted");


        // ─── Port-eigene Inhalte aus FFA: Iskander-9M723, Topol-M, mobile Startrampe ───
        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.MISSILE_9M723.get(), 1), 160, 250)
                .addIngredient(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.PLATE), 8)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE), 6)
                .addIngredient(ModItems.ANALOG_CIRCUIT.get(), 2)
                .addIngredient(ModItems.BALL_TNT.get(), 4)
                .save(writer, "missile_9m723");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.MISSILE_9M723_BUSTER.get(), 1), 160, 250)
                .addIngredient(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.PLATE), 8)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE), 6)
                .addIngredient(ModItems.ANALOG_CIRCUIT.get(), 2)
                .addIngredient(ModItems.DRILL_TITANIUM.get(), 1)
                .save(writer, "missile_9m723_buster");

        // Mobile Startrampe: Fahrgestell aus Stahl und Titan, dazu die Elektronik der Rampe.
        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.MOBILE_LAUNCH_PAD.get(), 1), 400, 400)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE), 24)
                .addIngredient(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.PLATE), 16)
                .addIngredient(ModItems.MOTOR.get(), 8)
                .addIngredient(ModItems.ANALOG_CIRCUIT.get(), 6)
                .save(writer, "mobile_launch_pad");

        // Topol-M-Werfer: das groesste Fahrzeug der Mod, entsprechend teuer.
        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.TOPOL_LAUNCH_PAD.get(), 1), 600, 600)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE), 48)
                .addIngredient(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.PLATE), 32)
                .addIngredient(ModItems.MOTOR.get(), 16)
                .addIngredient(ModItems.ANALOG_CIRCUIT.get(), 12)
                .save(writer, "topol_launch_pad");

        // Pantsir-S1: kleiner als der Topol, dafuer mehr Elektronik.
        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.PANTSIR_S1.get(), 1), 500, 500)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE), 32)
                .addIngredient(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.PLATE), 24)
                .addIngredient(ModItems.MOTOR.get(), 12)
                .addIngredient(ModItems.ANALOG_CIRCUIT.get(), 16)
                .save(writer, "pantsir_s1");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.KA52.get(), 1), 600, 600)
                .addIngredient(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.PLATE), 32)
                .addIngredient(ModItems.MOTOR.get(), 8)
                .addIngredient(ModItems.ANALOG_CIRCUIT.get(), 12)
                .save(writer, "ka52");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.AH64.get(), 1), 600, 600)
                .addIngredient(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.PLATE), 32)
                .addIngredient(ModItems.MOTOR.get(), 8)
                .addIngredient(ModItems.ANALOG_CIRCUIT.get(), 16)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE), 16)
                .save(writer, "ah64");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.SU47.get(), 1), 800, 800)
                .addIngredient(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.PLATE), 48)
                .addIngredient(ModItems.MOTOR.get(), 12)
                .addIngredient(ModItems.ANALOG_CIRCUIT.get(), 24)
                .save(writer, "su47");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.LEOPARD_2A8.get(), 1), 700, 700)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE), 64)
                .addIngredient(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.PLATE), 16)
                .addIngredient(ModItems.MOTOR.get(), 12)
                .addIngredient(ModItems.ANALOG_CIRCUIT.get(), 12)
                .save(writer, "leopard2a8");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.NASAMS3_RADAR.get(), 1), 300, 400)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE), 16)
                .addIngredient(ModItems.MOTOR.get(), 4)
                .addIngredient(ModItems.ANALOG_CIRCUIT.get(), 16)
                .save(writer, "nasams3_radar");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.NASAMS3_LAUNCHER.get(), 1), 500, 500)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE), 32)
                .addIngredient(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.PLATE), 16)
                .addIngredient(ModItems.MOTOR.get(), 8)
                .addIngredient(ModItems.ANALOG_CIRCUIT.get(), 12)
                .save(writer, "nasams3_launcher");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.DESERT_DEFENDER.get(), 1), 600, 600)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE), 48)
                .addIngredient(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.PLATE), 24)
                .addIngredient(ModItems.MOTOR.get(), 12)
                .addIngredient(ModItems.ANALOG_CIRCUIT.get(), 16)
                .save(writer, "desert_defender");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.MOBILE_RADAR_COMMAND_VEHICLE.get(), 1), 600, 700)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE), 40)
                .addIngredient(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.PLATE), 24)
                .addIngredient(ModItems.MOTOR.get(), 12)
                .addIngredient(ModItems.ANALOG_CIRCUIT.get(), 32)
                .save(writer, "mobile_radar_command_vehicle");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.MISSILE_AMRAAM.get(), 1), 100, 150)
                .addIngredient(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.PLATE), 4)
                .addIngredient(ModItems.ANALOG_CIRCUIT.get(), 3)
                .save(writer, "missile_amraam");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.MISSILE_57E6.get(), 1), 100, 150)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE), 6)
                .addIngredient(ModItems.ANALOG_CIRCUIT.get(), 2)
                .save(writer, "missile_57e6");

        AssemblerRecipeBuilder.assemblerRecipe(
                        new ItemStack(ModItems.MISSILE_TOPOL.get(), 1), 400, 500)
                .addIngredient(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.PLATE), 24)
                .addIngredient(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE), 16)
                .addIngredient(ModItems.ANALOG_CIRCUIT.get(), 4)
                .addIngredient(ModItems.MOTOR.get(), 4)
                .save(writer, "missile_topol");

        registerPile(writer);
    }

    /**
     * Uranmeiler. 1:1 aus {@code ass.pileblock} und der Gruppe {@code autoswitch.pilerod} (1.7.10).
     *
     * <p><b>Abweichung:</b> das Original nimmt fuer die beiden Quellstaebe die Barren
     * {@code billet_ra226be} und {@code billet_po210be}; die gibt es in diesem Port nicht, darum
     * stehen dort die gleichwertigen RBMK-Pellets derselben Isotope.</p>
     */
    private static void registerPile(java.util.function.Consumer<FinishedRecipe> writer) {

    }
}
//?}