package com.hbm_m.main;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.config.ModClothConfig;
import com.hbm_m.creativetabs.MissileTab;
import com.hbm_m.creativetabs.NightlyTab;
import com.hbm_m.creativetabs.NukeTab;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.material.MaterialShape;
import com.hbm_m.item.material.ModMaterialItems;
import com.hbm_m.item.material.ModMaterials;
import com.hbm_m.lib.RefStrings;

import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.ResourceLocation;

/**
 * Вкладки повторяют оригинальный 1.7.10 (MainRegistry: parts/control/template/blocks/
 * machine/nuke/missile/weapon/consumable) — и состав, и порядок вкладок.
 */
public class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
        DeferredRegister.create(RefStrings.MODID, Registries.CREATIVE_MODE_TAB);

    private static CreativeModeTab.Builder tabBuilder() {
        return CreativeModeTab.builder();
    }

    /**
     * Forge/NeoForge: {@code withTabsBefore} — порядок вкладок (не по registry ID).
     */
    private static CreativeModeTab.Builder tabBuilderAfter(String previousTabId) {
        return CreativeModeTab.builder()
                .withTabsBefore(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, previousTabId));
    }

    // Оригинал: PartsTab (иконка — ingot_uranium)
    public static final RegistrySupplier<CreativeModeTab> NTM_PARTS_TAB = CREATIVE_MODE_TABS.register("ntm_parts_tab",
            () -> tabBuilder()
                    .title(Component.translatable("itemGroup." + RefStrings.MODID + ".ntm_resources_tab"))
                    .icon(() -> new ItemStack(ModMaterialItems.item(ModMaterials.URANIUM, MaterialShape.INGOT)))
                    .displayItems((params, output) -> CreativeModeTabEventHandler.populatePartsTab(CreativeModeTabEventHandler.deduplicated(output::accept)))
                    .build());

    // Оригинал: ControlTab (иконка — pellet_rtg)
    public static final RegistrySupplier<CreativeModeTab> NTM_CONTROL_TAB = CREATIVE_MODE_TABS.register("ntm_control_tab",
            () -> tabBuilderAfter("ntm_parts_tab")
                    .title(Component.translatable("itemGroup." + RefStrings.MODID + ".ntm_fuel_tab"))
                    .icon(() -> new ItemStack(ModItems.PELLET_RTG.get()))
                    .displayItems((params, output) -> CreativeModeTabEventHandler.populateControlTab(CreativeModeTabEventHandler.deduplicated(output::accept)))
                    .build());

    // Оригинал: TemplateTab (иконка — blueprints)
    public static final RegistrySupplier<CreativeModeTab> NTM_TEMPLATE_TAB = CREATIVE_MODE_TABS.register("ntm_template_tab",
            () -> tabBuilderAfter("ntm_control_tab")
                    .title(Component.translatable("itemGroup." + RefStrings.MODID + ".ntm_templates_tab"))
                    .icon(() -> new ItemStack(ModItems.BLUEPRINTS.get()))
                    .displayItems((params, output) -> CreativeModeTabEventHandler.populateTemplatesTab(CreativeModeTabEventHandler.deduplicated(output::accept)))
                    .build());

    // Оригинал: BlockTab (иконка — ore_uranium)
    public static final RegistrySupplier<CreativeModeTab> NTM_BLOCKS_TAB = CREATIVE_MODE_TABS.register("ntm_blocks_tab",
            () -> tabBuilderAfter("ntm_template_tab")
                    .title(Component.translatable("itemGroup." + RefStrings.MODID + ".ntm_ores_tab"))
                    .icon(() -> new ItemStack(ModBlocks.URANIUM_ORE.get()))
                    .displayItems((params, output) -> CreativeModeTabEventHandler.populateBlocksTab(CreativeModeTabEventHandler.deduplicated(output::accept)))
                    .build());

    // Оригинал: MachineTab (иконка — pwr_controller)
    public static final RegistrySupplier<CreativeModeTab> NTM_MACHINE_TAB = CREATIVE_MODE_TABS.register("ntm_machine_tab",
            () -> tabBuilderAfter("ntm_blocks_tab")
                    .title(Component.translatable("itemGroup." + RefStrings.MODID + ".ntm_machines_tab"))
                    .icon(() -> new ItemStack(ModBlocks.PWR_CONTROLLER.get()))
                    .displayItems((params, output) -> CreativeModeTabEventHandler.populateMachinesTab(CreativeModeTabEventHandler.deduplicated(output::accept)))
                    .build());

    // Оригинал: NukeTab (иконка — nuke_man)
    public static final RegistrySupplier<CreativeModeTab> NTM_NUKE_TAB = CREATIVE_MODE_TABS.register("ntm_nuke_tab",
            () -> {
                CreativeModeTab.Builder builder = tabBuilderAfter("ntm_machine_tab")
                        .title(Component.translatable("itemGroup." + RefStrings.MODID + ".ntm_bombs_tab"))
                        .icon(() -> new ItemStack(ModBlocks.NUKE_FAT_MAN.get()))
                        .displayItems((params, output) -> CreativeModeTabEventHandler.populateNukeTab(CreativeModeTabEventHandler.deduplicated(output::accept)));
                NukeTab.applyBackgroundTexture(builder);
                return builder.build();
            });

    // Оригинал: MissileTab (иконка — missile_nuclear)
    public static final RegistrySupplier<CreativeModeTab> NTM_MISSILE_TAB = CREATIVE_MODE_TABS.register("ntm_missile_tab",
            () -> tabBuilderAfter("ntm_nuke_tab")
                    .title(Component.translatable("itemGroup." + RefStrings.MODID + ".ntm_missiles_tab"))
                    .icon(() -> new ItemStack(ModItems.MISSILE_NUCLEAR.get()))
                    .displayItems((params, output) -> CreativeModeTabEventHandler.populateMissilesTab(CreativeModeTabEventHandler.deduplicated(output::accept)))
                    .build());

    // Оригинал: WeaponTab (иконка — gun_greasegun)
    public static final RegistrySupplier<CreativeModeTab> NTM_WEAPON_TAB = CREATIVE_MODE_TABS.register("ntm_weapon_tab",
            () -> tabBuilderAfter("ntm_missile_tab")
                    .title(Component.translatable("itemGroup." + RefStrings.MODID + ".ntm_weapons_tab"))
                    .icon(() -> new ItemStack(com.hbm_m.creativetabs.WeaponTab.getTabIconItem()))
                    .displayItems((params, output) -> CreativeModeTabEventHandler.populateWeaponsTab(CreativeModeTabEventHandler.deduplicated(output::accept)))
                    .build());

    // Оригинал: ConsumableTab (иконка — bottle_nuka)
    public static final RegistrySupplier<CreativeModeTab> NTM_CONSUMABLE_TAB = CREATIVE_MODE_TABS.register("ntm_consumable_tab",
            () -> tabBuilderAfter("ntm_weapon_tab")
                    .title(Component.translatable("itemGroup." + RefStrings.MODID + ".ntm_consumables_tab"))
                    .icon(() -> new ItemStack(ModItems.BOTTLE_NUKA.get()))
                    .displayItems((params, output) -> CreativeModeTabEventHandler.populateConsumablesTab(CreativeModeTabEventHandler.deduplicated(output::accept)))
                    .build());



    // DEV-вкладка: автонаполнение всеми предметами мода, сгруппированными по типам.
    // Регистрируется в init() (после ModClothConfig.load()) только при включённой опции
    // enableDevCreativeTab (требует перезапуска), чтобы на Forge 1.20.1 не оставалось
    // пустой ячейки/страницы в CreativeTabsScreenPage.
    public static RegistrySupplier<CreativeModeTab> NTM_DEV_TAB;



//     public static final RegistrySupplier<CreativeModeTab> NTM_INSTRUMENTS_TAB = CREATIVE_MODE_TABS.register("ntm_instruments_tab",

//             () -> CreativeModeTab.builder()

//                     .title(Component.translatable("itemGroup." + RefStrings.MODID + ".ntm_instruments_tab"))

//                     .icon(() -> new ItemStack(ModItems.GEIGER_COUNTER.get()))

//                     .build());



    // Служебная вкладка «портировано за ночь» (нет в оригинале): наполняют портирующие агенты.
    // ОТКЛЮЧЕНА 2026-11-22: ночное портирование завершено, все машины перенесены в свои канонические вкладки.
    // Быстрый возврат (для следующего ночного прогона): раскомментировать блок ниже.
//    public static final RegistrySupplier<CreativeModeTab> NTM_NIGHTLY_TAB = CREATIVE_MODE_TABS.register("ntm_nightly_tab",
//            () -> tabBuilderAfter("ntm_dev_tab")
//                    .title(Component.translatable("itemGroup." + RefStrings.MODID + ".ntm_nightly_tab"))
//                    .icon(() -> new ItemStack(ModBlocks.BLOCK_GRAPHITE_DETECTOR.get()))
//                    .displayItems((params, output) -> NightlyTab.populate(CreativeModeTabEventHandler.deduplicated(output::accept)))
//                    .build());

    public static void init() {
        if (ModClothConfig.get().enableDevCreativeTab && NTM_DEV_TAB == null) {
            NTM_DEV_TAB = CREATIVE_MODE_TABS.register("ntm_dev_tab",
                    () -> tabBuilderAfter("ntm_consumable_tab")
                            .title(Component.translatable("itemGroup." + RefStrings.MODID + ".ntm_dev_tab"))
                            .icon(() -> new ItemStack(ModBlocks.BROADCASTER_PC.get()))
                            .displayItems((params, output) -> CreativeModeTabEventHandler.populateDevItemsTab(CreativeModeTabEventHandler.deduplicated(output::accept)))
                            .build());
        }
        CREATIVE_MODE_TABS.register();
    }
}
