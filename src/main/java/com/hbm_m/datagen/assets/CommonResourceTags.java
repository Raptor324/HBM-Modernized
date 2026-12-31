package com.hbm_m.datagen.assets;
//? if forge {
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.inventory.material.MaterialType;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import static com.hbm_m.block.ModBlocks.*;

/** Shared block and BlockItem membership. Resolve suppliers only during data generation. */
final class CommonResourceTags {
    private final Map<String, Set<Block>> tags = new LinkedHashMap<>();

    static Map<String, Set<Block>> create() {
        CommonResourceTags resources = new CommonResourceTags();
        resources.storageBlocks();
        resources.ores();
        return resources.tags;
    }

    private void add(String path, Block block) {
        tags.computeIfAbsent(path, ignored -> new LinkedHashSet<>()).add(block);
    }

    private void storage(String name, Block block) {
        add("storage_blocks", block);
        add("storage_blocks/" + name, block);
    }

    private void storageBlocks() {
        ModBlocks.INGOT_BLOCKS.forEach((material, supplier) -> {
            storage(material.getId(), supplier.get());
            // Casting recipes also use the historical MaterialType name.
            MaterialType type = MaterialType.of(material);
            if (type != null && !type.name.equals(material.getId())) storage(type.name, supplier.get());
        });
        storage("graphite", BLOCK_GRAPHITE.get());
        storage("fluorite", BLOCK_FLUORITE.get());
        storage("sulfur", BLOCK_SULFUR.get());
        storage("lithium", BLOCK_LITHIUM.get());
        storage("coltan", BLOCK_COLTAN.get());
        storage("potassium_nitrate", BLOCK_NITER.get());
        storage("asbestos", BLOCK_ASBESTOS.get());
        storage("rubber", BLOCK_RUBBER.get());
        storage("coal_coke", BLOCK_COKE_COAL.get());
    }

    private void ore(String material, String ground, Block... blocks) {
        for (Block block : blocks) {
            add("ores", block);
            add("ores/" + material, block);
            add("ores_in_ground/" + ground, block);
        }
    }

    private void pair(String material, Block stone, Block deepslate) {
        ore(material, "stone", stone);
        ore(material, "deepslate", deepslate);
    }

    private void ores() {
        pair("iron", Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE);
        pair("gold", Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE);
        ore("gold", "netherrack", Blocks.NETHER_GOLD_ORE);
        pair("coal", Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE);
        pair("aluminum", ALUMINUM_ORE.get(), ALUMINUM_ORE_DEEPSLATE.get());
        pair("asbestos", ASBESTOS_ORE.get(), ASBESTOS_ORE_DEEPSLATE.get());
        pair("beryllium", BERYLLIUM_ORE.get(), BERYLLIUM_ORE_DEEPSLATE.get());
        pair("cinnabar", CINNABAR_ORE.get(), CINNABAR_ORE_DEEPSLATE.get());
        pair("cobalt", COBALT_ORE.get(), COBALT_ORE_DEEPSLATE.get());
        pair("coltan", COLTAN_ORE.get(), COLTAN_ORE_DEEPSLATE.get());
        pair("fluorite", FLUORITE_ORE.get(), FLUORITE_ORE_DEEPSLATE.get());
        pair("lead", LEAD_ORE.get(), LEAD_ORE_DEEPSLATE.get());
        pair("lignite", LIGNITE_ORE.get(), LIGNITE_ORE_DEEPSLATE.get());
        pair("lithium", LITHIUM_ORE.get(), LITHIUM_ORE_DEEPSLATE.get());
        pair("potassium_nitrate", NITER_ORE.get(), NITER_ORE_DEEPSLATE.get());
        pair("rareground", RAREGROUND_ORE.get(), RAREGROUND_ORE_DEEPSLATE.get());
        pair("sulfur", SULFUR_ORE.get(), SULFUR_ORE_DEEPSLATE.get());
        pair("thorium", THORIUM_ORE.get(), THORIUM_ORE_DEEPSLATE.get());
        pair("titanium", TITANIUM_ORE.get(), TITANIUM_ORE_DEEPSLATE.get());
        pair("tungsten", TUNGSTEN_ORE.get(), TUNGSTEN_ORE_DEEPSLATE.get());
        pair("uranium", URANIUM_ORE.get(), URANIUM_ORE_DEEPSLATE.get());
        ore("schrabidium", "stone", SCHRABIDIUM_ORE.get());
        ore("copper", "stone", ORE_COPPER.get());
        ore("alexandrite", "stone", ALEXANDRITE_ORE.get());
        ore("australium", "stone", AUSTRALIUM_ORE.get());
        pair("rare_earth", RAREGROUND_ORE.get(), RAREGROUND_ORE_DEEPSLATE.get());
        ore("rare_earth", "gneiss", GNEISS_RARE_ORE.get());
        ore("schrabidium", "gneiss", SCHRABIDIUM_ORE_GNEISS.get());
        ore("iron", "gneiss", GNEISS_IRON_ORE.get());
        ore("gold", "gneiss", GNEISS_GOLD_ORE.get());
        ore("copper", "gneiss", GNEISS_COPPER_ORE.get());
        ore("uranium", "gneiss", GNEISS_URANIUM_ORE.get());
        ore("asbestos", "gneiss", GNEISS_ASBESTOS_ORE.get());
        ore("lithium", "gneiss", GNEISS_LITHIUM_ORE.get());
        ore("schrabidium", "netherrack", SCHRABIDIUM_ORE_NETHER.get());
        ore("tungsten", "netherrack", NETHER_TUNGSTEN_ORE.get());
        ore("plutonium", "netherrack", NETHER_PLUTONIUM_ORE.get());
        ore("coal", "netherrack", NETHER_COAL_ORE.get());
        ore("cobalt", "netherrack", NETHER_COBALT_ORE.get());
        ore("sulfur", "netherrack", NETHER_SULFUR_ORE.get());
        ore("uranium", "netherrack", NETHER_URANIUM_ORE.get());
        ore("asbestos", "basalt", ORE_BASALT_ASBESTOS.get());
        ore("sulfur", "basalt", ORE_BASALT_SULFUR.get());
        ore("fluorite", "basalt", ORE_BASALT_FLUORITE.get());
        ore("molysite", "basalt", ORE_BASALT_MOLYSITE.get());
        // Original 1.7.10 OreDictManager parity for stone_resource and depth_cinnebar.
        ore("asbestos", "stone", STONE_RESOURCE_ASBESTOS.get());
        ore("sulfur", "stone", STONE_RESOURCE_SULFUR.get());
        ore("cinnabar", "stone", DEPTH_CINNABAR.get());
        ore("limestone", "stone", STONE_RESOURCE_LIMESTONE.get());
        ore("hematite", "stone", STONE_RESOURCE_HEMATITE.get());
        ore("malachite", "stone", STONE_RESOURCE_MALACHITE.get());
        ore("bauxite", "stone", STONE_RESOURCE_BAUXITE.get());
    }
}
//?}
