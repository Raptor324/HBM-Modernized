package com.hbm_m.test;

import com.hbm_m.item.ModItems;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Ruestung verliert Haltbarkeit wie im Original.
 *
 * <p>Im Release v0.3.0-beta.2 bekam auf NeoForge 1.21.1 keine HBM-Ruestung eine Haltbarkeit
 * (ArmorItem nimmt sie dort nicht mehr aus dem Material), Stahl- und Titanruestung nutzten sich
 * also nie ab. Diese Tests halten den Fix (ModArmorMaterialsAccess.withDurability) fest.
 */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class ArmorDurabilityGameTest {

    private ArmorDurabilityGameTest() {}

    private static final EquipmentSlot[] SLOTS = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };

    private static void check(boolean cond, String msg) {
        if (!cond) throw new GameTestAssertException(msg);
    }

    private static Player survivalPlayer(GameTestHelper helper) {
        //? if < 1.21.1 {
        return new Player(helper.getLevel(), BlockPos.ZERO, 0.0F,
                new com.mojang.authlib.GameProfile(UUID.randomUUID(), "armor-test-player")) {
            @Override
            public boolean isSpectator() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return false;
            }
        };
        //?} else {
        /*return helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
         *///?}
    }

    /** Original {@code setMaxDamage(0)}: No9 (ArmorNo9), Taurun (ArmorTaurun), Trenchmaster (ArmorTrenchmaster). */
    private static final java.util.Set<String> UNBREAKABLE_IN_ORIGINAL = java.util.Set.of("no9",
            "taurun_helmet", "taurun_plate", "taurun_legs", "taurun_boots",
            "trenchmaster_helmet", "trenchmaster_plate", "trenchmaster_legs", "trenchmaster_boots");

    /**
     * Jedes HBM-Ruestungsteil hat eine Haltbarkeit wie im Original. Ausnahmen wie im Original: die Teile mit
     * {@code setMaxDamage(0)} und Powerruestung ({@code ArmorFSBPowered.setDamage} entlaedt den Akku statt zu verschleissen).
     */
    @GameTest(template = "empty3x3x3", batch = "armor_durability")
    public static void allHbmArmorHasDurability(GameTestHelper helper) {
        List<String> bad = new ArrayList<>();
        int checked = 0;
        for (Item item : BuiltInRegistries.ITEM) {
            if (!(item instanceof ArmorItem)) continue;
            if (!"hbm_m".equals(BuiltInRegistries.ITEM.getKey(item).getNamespace())) continue;
            checked++;
            if (item instanceof com.hbm_m.powerarmor.ModArmorFSBPowered) continue;
            if (UNBREAKABLE_IN_ORIGINAL.contains(BuiltInRegistries.ITEM.getKey(item).getPath())) continue;
            if (new ItemStack(item).getMaxDamage() <= 0) bad.add(BuiltInRegistries.ITEM.getKey(item).getPath());
        }
        check(checked > 20, "zu wenige HBM-Ruestungsteile gefunden: " + checked);
        check(bad.isEmpty(), "Ruestung ohne Haltbarkeit: " + bad);
        helper.succeed();
    }

    private static void setLosesDurability(GameTestHelper helper, String name, Item... set) {
        Player player = survivalPlayer(helper);
        for (int i = 0; i < 4; i++) player.setItemSlot(SLOTS[i], new ItemStack(set[i]));
        Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
        check(zombie != null, "Zombie muss erzeugbar sein");

        // 10 Schaden liegt ueber der Schadensschwelle des Sets (Stahl 2, Titan 3), der Treffer kommt also durch.
        player.hurt(helper.getLevel().damageSources().mobAttack(zombie), 10.0F);

        for (int i = 0; i < 4; i++) {
            ItemStack worn = player.getItemBySlot(SLOTS[i]);
            check(worn.getMaxDamage() > 0, name + " " + SLOTS[i].getName() + " hat keine Haltbarkeit");
            check(worn.getDamageValue() > 0, name + " " + SLOTS[i].getName() + " hat nach einem Treffer keine Haltbarkeit verloren");
        }
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", batch = "armor_durability")
    public static void steelArmorLosesDurability(GameTestHelper helper) {
        setLosesDurability(helper, "Stahl", ModItems.STEEL_HELMET.get(), ModItems.STEEL_PLATE.get(),
                ModItems.STEEL_LEGS.get(), ModItems.STEEL_BOOTS.get());
    }

    @GameTest(template = "empty3x3x3", batch = "armor_durability")
    public static void titaniumArmorLosesDurability(GameTestHelper helper) {
        setLosesDurability(helper, "Titan", ModItems.TITANIUM_HELMET.get(), ModItems.TITANIUM_PLATE.get(),
                ModItems.TITANIUM_LEGS.get(), ModItems.TITANIUM_BOOTS.get());
    }
}
