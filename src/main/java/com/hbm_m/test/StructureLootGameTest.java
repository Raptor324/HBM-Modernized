package com.hbm_m.test;

import com.hbm_m.itempool.ItemPool;
import com.hbm_m.util.LootGenerator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Every loot pool referenced by a loot wand (wand_loot) in the NTM structures exists in the port
 * and resolves to real entries. A missing or empty pool silently falls back to the
 * fallback pool, then the chest would have completely different loot than in the original.
 */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class StructureLootGameTest {

    private StructureLootGameTest() {}

    /** All pool names of wand_loot blocks in assets/hbm_m/structures (state of the original structures). */
    private static final String[] STRUCTURE_POOLS = {
            "POOL_AMMO", "POOL_ANTENNA", "POOL_BLUEPRINTS", "POOL_EXPENSIVE", "POOL_FILING_CABINET",
            "POOL_MACHINE_PARTS", "POOL_NUKE_FUEL", "POOL_OFFICE_TRASH", "POOL_OIL_RIG", "POOL_PILE_BONES",
            "POOL_REPAIR_MATERIALS", "POOL_RTG", "POOL_SILO", "POOL_SOLID_FUEL", "POOL_SUPPLIES",
            "POOL_VAULT_LAB", "POOL_VAULT_RUSTY", "POOL_VERTIBIRD", "POOL_WEAPONS" };

    private static final String[] STRUCTURE_PILES = {
            "LOOT_BONES", "LOOT_CAPNUKE", "LOOT_CAPSTASH", "LOOT_FLAREGUN", "LOOT_MAKESHIFT_GUN",
            "LOOT_MECHANICAL", "LOOT_MEDICINE", "LOOT_SHIT", "LOOT_SUPPLIES" };

    private static String signature(ItemPool.WeightedContent[] pool) {
        StringBuilder sb = new StringBuilder();
        for (ItemPool.WeightedContent c : pool) sb.append(c.stack.getItem()).append(c.weight).append(';');
        return sb.toString();
    }

    @GameTest(template = "empty3x3x3", batch = "structure_loot")
    public static void structureLootPoolsResolve(GameTestHelper helper) {
        String backup = signature(ItemPool.getPool("__kein_pool__"));
        List<String> bad = new ArrayList<>();
        for (String name : STRUCTURE_POOLS) {
            // POOL_AMMO, POOL_SUPPLIES, and POOL_WEAPONS are C130 pools in the original; the port keeps
            // them in EntityC130. If one of them is not found in ItemPool, structure chests
            // fall back to the fallback pool.
            ItemPool.WeightedContent[] pool = ItemPool.getPool(name);
            if (pool.length == 0 || signature(pool).equals(backup)) bad.add(name);
        }
        List<String> piles = Arrays.asList(LootGenerator.getLootNames());
        for (String name : STRUCTURE_PILES) {
            if (!piles.contains(name)) bad.add(name);
        }
        if (!bad.isEmpty()) throw new GameTestAssertException("Lootpools fehlen oder fallen auf den Ersatzpool zurueck: " + bad);
        helper.succeed();
    }
}
