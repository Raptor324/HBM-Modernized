package com.hbm_m.datagen;
//? if forge {

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.material.MaterialShape;
import com.hbm_m.item.material.ModMaterialItems;
import com.hbm_m.item.material.ModMaterials;
import com.hbm_m.item.weapon.sedna.WeaponItems;
import com.hbm_m.lib.RefStrings;

import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.common.data.LanguageProvider;

public class ModLanguageProviderRu extends LanguageProvider {

    private boolean restportActive = false;

    /** Ключи, уже занятые add(...) — автоген-циклы материалов не перебивают явные переводы. */
    private final java.util.Set<String> claimedLangKeys = new java.util.HashSet<>();
    /** Отложенные автоген-имена: добавляются в конце addTranslations, только если ключ ещё свободен. */
    private final java.util.LinkedHashMap<String, String> deferredLangKeys = new java.util.LinkedHashMap<>();

    @Override
    public void add(String key, String value) {
        claimedLangKeys.add(key);
        deferredLangKeys.remove(key);
        if (!restportActive && RestportLang.has(key)) return;
        // The legacy laser and Sedna share the same message ID.
        if (key.equals("death.attack.laser.item")) value = "%1$s был превращён в пепел %2$s с помощью %3$s.";
        DeathMessageTranslations.deferVariants(key, value, deferredLangKeys, true);
        super.add(key, value);
    }


    public ModLanguageProviderRu(PackOutput output) {
        super(output, RefStrings.MODID, "ru_ru");
    }

    private void addIngotPowderTranslations(Set<ResourceLocation> translatedPowders) {
        for (ModMaterials mat : ModMaterials.values()) {
            RegistrySupplier<Item> powder = ModMaterialItems.get(mat, MaterialShape.POWDER);
            if (powder != null && powder.isPresent() && !translatedPowders.contains(powder.getId())) {
                add(powder.get(), buildPowderName(mat, false));
            }
            RegistrySupplier<Item> tiny = ModMaterialItems.get(mat, MaterialShape.POWDER_TINY);
            if (tiny != null && tiny.isPresent()) {
                add(tiny.get(), buildPowderName(mat, true));
            }
        }

        add(ModItems.DUST.get(), "Пыль");
        add(ModItems.DUST_TINY.get(), "Малая кучка пыли");
        add(ModItems.FALLOUT.get(), "Куча радиоактивных осадков");
    }

    private String buildPowderName(ModMaterials mat, boolean tiny) {
        String base = mat.getTranslation("ru_ru");
        if (base == null || base.isBlank()) {
            base = formatName(mat.getId());
        }

        String replaced = base.replace("Слиток", "Порошок").replace("слиток", "порошок");
        if (replaced.equals(base)) {
            replaced = "Порошок " + base;
        }
        String result = replaced.trim();
        if (tiny) {
            result = "Малая кучка " + result;
        }
        return result;
    }

    private String formatName(String name) {
        return Arrays.stream(name.replace('.', '_').split("_"))
                .filter(part -> !part.isEmpty())
                .map(part -> Character.toUpperCase(part.charAt(0)) + part.substring(1))
                .collect(Collectors.joining(" "));
    }

    private void addIngotBlockTranslations(Set<ResourceLocation> translatedBlocks) {
        for (ModMaterials mat : ModMaterials.values()) {
            if (mat.has(MaterialShape.BLOCK)) {
                RegistrySupplier<Block> block = ModBlocks.getIngotBlock(mat);
                if (block != null && !translatedBlocks.contains(block.getId())) {
                    add(block.get(), buildBlockName(mat));
                }
            }
        }
    }

    private String buildBlockName(ModMaterials mat) {
        String base = mat.getTranslation("ru_ru");
        if (base == null || base.isBlank()) {
            base = formatName(mat.getId());
        }

        String replaced = base.replace("Слиток", "Блок").replace("слиток", "блок");
        if (replaced.equals(base)) {
            replaced = "Блок " + base;
        }
        return replaced.trim();
    }

    private void addGameplayConfigTranslations() {
        add("config.hbm_m.field.enableMachineGravity", "Фундамент машин");
        add("gui.calc.calculatorResult", "§lРежим калькулятора §o(Tab, чтобы переключиться):§r");
        add("gui.calc.qmawResult", "§lРежим поиска QMAW §o(Tab, чтобы переключиться):§r");
        add("config.hbm_m.field.enableMachineGravity.tooltip", "Крупные машины без прочного основания наклоняются и ломаются даже вне режима 528.");
        add("config.hbm_m.field.mineApDamage", "Урон противопехотной мины");
        add("config.hbm_m.field.mineApDamage.tooltip", "Базовый урон при срабатывании противопехотной мины.");
        add("config.hbm_m.field.mineHeDamage", "Урон фугасной мины");
        add("config.hbm_m.field.mineHeDamage.tooltip", "Базовый урон фугасной мины.");
        add("config.hbm_m.field.mineShrapDamage", "Урон осколочной мины");
        add("config.hbm_m.field.mineShrapDamage.tooltip", "Базовый урон осколочной мины.");
        add("config.hbm_m.field.mineNukeDamage", "Урон ядерной мины");
        add("config.hbm_m.field.mineNukeDamage.tooltip", "Базовый урон ядерной мины.");
        add("config.hbm_m.field.mineNavalDamage", "Урон морской мины");
        add("config.hbm_m.field.mineNavalDamage.tooltip", "Базовый урон морской мины.");
        add("config.hbm_m.field.crateOpenHeld", "Открытие ящика в руке");
        add("config.hbm_m.field.crateOpenHeld.tooltip", "Позволяет открыть ящик, не устанавливая его в мире.");
        add("config.hbm_m.field.crateKeepContents", "Сохранение содержимого ящика");
        add("config.hbm_m.field.crateKeepContents.tooltip", "При разрушении ящика оставляет предметы внутри него.");
        add("config.hbm_m.field.itemHazardDropTickrate", "Интервал проверки опасных предметов");
        add("config.hbm_m.field.itemHazardDropTickrate.tooltip", "Число тиков между проверками опасных предметов, лежащих в мире.");
        add("config.hbm_m.field.enableMKU", "Режим MKU");
        add("config.hbm_m.field.enableMKU.tooltip", "Включает действие MKU на живых существ.");
        add("config.hbm_m.field.autocalMaxClock", "Предел разгона АВК");
        add("config.hbm_m.field.autocalMaxClock.tooltip", "Максимальная частота, которую можно задать в программе автокалькулятора.");
        add("config.hbm_m.field.potionSickness", "Тошнота от зелий");
        add("config.hbm_m.field.potionSickness.tooltip", "0 — выключено, 1 — обычная длительность, 2 — в 12 раз дольше.");
        add("config.hbm_m.field.polaroidOverride", "Номер фотографии");
        add("config.hbm_m.field.polaroidOverride.tooltip", "0 — случайный снимок, от 1 до 18 — конкретная фотография.");
        add("config.hbm_m.field.taczBridge.tooltip", "Включает интеграцию с установленным модом TACZ.");
        add("config.hbm_m.field.renderRebarSimple", "Упрощённая арматура");
        add("config.hbm_m.field.renderRebarSimple.tooltip", "Отображает только три прута. Требуется перезагрузка ресурсов.");
        add("config.hbm_m.field.renderReeds", "Стебли тростника до земли");
        add("config.hbm_m.field.renderReeds.tooltip", "Продлевает стебли до земли. Требуется перезагрузка чанков.");
        add("config.hbm_m.field.gunAnimsLegacy", "Старые анимации оружия");
        add("config.hbm_m.field.gunAnimsLegacy.tooltip", "Использует прежние анимации огнестрельного оружия.");
        add("config.hbm_m.field.gunModelFov", "Поле зрения оружия");
        add("config.hbm_m.field.gunModelFov.tooltip", "Использует поле зрения игрока вместо фиксированных 70°.");
        add("config.hbm_m.field.gunVisualRecoil", "Визуальная отдача");
        add("config.hbm_m.field.gunVisualRecoil.tooltip", "При стрельбе камера отклоняется от отдачи.");
        add("config.hbm_m.field.gunCrazyRecoil", "Десятикратная отдача");
        add("config.hbm_m.field.gunCrazyRecoil.tooltip", "Увеличивает отдачу всего оружия в десять раз.");
        add("config.hbm_m.field.gunAnimationSpeed", "Скорость анимаций оружия");
        add("config.hbm_m.field.gunAnimationSpeed.tooltip", "Множитель скорости воспроизведения анимаций оружия.");
        add("config.hbm_m.field.renderRebarLimit", "Лимит отрисовки бетона");
        add("config.hbm_m.field.renderRebarLimit.tooltip", "Сколько блоков арматуры могут отображать бетонное заполнение за кадр.");
        add("config.hbm_m.field.enableCataclysm", "Катаклизм");
        add("config.hbm_m.field.enableCataclysm.tooltip", "При гибели моба с орбиты падает спутник.");
        add("config.hbm_m.field.enableVirus", "Распространение вируса");
        add("config.hbm_m.field.enableVirus.tooltip", "Позволяет вирусным блокам заражать соседние блоки.");
        add("config.hbm_m.field.capsuleStructure", "Спускаемые капсулы");
        add("config.hbm_m.field.capsuleStructure.tooltip", "Среднее число чанков на одну спускаемую капсулу.");
        add("config.hbm_m.field.enableMeteorStrikes", "Падение метеоров");
        add("config.hbm_m.field.enableMeteorStrikes.tooltip", "Разрешает падение метеоров в мире.");
        add("config.hbm_m.field.enableMycelium", "Рост светящегося мицелия");
        add("config.hbm_m.field.enableMycelium.tooltip", "Позволяет светящемуся мицелию распространяться.");
        add("config.hbm_m.field.cleanupDeadDirt", "Разложение мёртвого дёрна");
        add("config.hbm_m.field.cleanupDeadDirt.tooltip", "Со временем превращает мёртвый дёрн и мицелий в землю.");
        add("config.hbm_m.field.enableMeteorShowers", "Метеорные дожди");
        add("config.hbm_m.field.enableMeteorShowers.tooltip", "Разрешает периоды учащённого падения метеоров.");
        add("config.hbm_m.field.enableMeteorTails", "Следы метеоров");
        add("config.hbm_m.field.enableMeteorTails.tooltip", "Отображает частицы за падающими метеорами.");
        add("config.hbm_m.field.enableSpecialMeteors", "Особые метеоры");
        add("config.hbm_m.field.enableSpecialMeteors.tooltip", "Разрешает редкие метеоры с особыми последствиями удара.");
        add("config.hbm_m.field.meteorStrikeChance", "Интервал падения метеоров");
        add("config.hbm_m.field.meteorStrikeChance.tooltip", "Среднее число тиков между падениями вне метеорного дождя.");
        add("config.hbm_m.field.meteorShowerChance", "Интервал метеоров во время дождя");
        add("config.hbm_m.field.meteorShowerChance.tooltip", "Среднее число тиков между падениями во время дождя.");
        add("config.hbm_m.field.meteorShowerDuration", "Длительность метеорного дождя");
        add("config.hbm_m.field.meteorShowerDuration.tooltip", "Максимальная продолжительность дождя в тиках.");
        add("config.hbm_m.field.enableMaskman", "Человек в маске");
        add("config.hbm_m.field.enableMaskman.tooltip", "Разрешает появление человека в маске.");
        add("config.hbm_m.field.maskmanDelay", "Задержка появления человека в маске");
        add("config.hbm_m.field.maskmanDelay.tooltip", "Сколько секунд должны выполняться условия появления.");
        add("config.hbm_m.field.maskmanMinRad", "Порог радиации для человека в маске");
        add("config.hbm_m.field.maskmanMinRad.tooltip", "Минимальная радиация для появления человека в маске.");
        add("config.hbm_m.field.maskmanUnderground", "Только под землёй");
        add("config.hbm_m.field.maskmanUnderground.tooltip", "Для появления человека в маске игрок должен находиться под землёй.");
        add("config.hbm_m.field.enableElementals", "Радиационные элементали");
        add("config.hbm_m.field.enableElementals.tooltip", "Разрешает появление радиационных элементалей.");
        add("config.hbm_m.field.elementalDelay", "Интервал проверки элементалей");
        add("config.hbm_m.field.elementalDelay.tooltip", "Число тиков между проверками условий появления.");
        add("config.hbm_m.field.elementalChance", "Шанс появления элементалей");
        add("config.hbm_m.field.elementalChance.tooltip", "Один шанс из указанного числа при каждой проверке.");
        add("config.hbm_m.field.elementalAmount", "Размер группы элементалей");
        add("config.hbm_m.field.elementalAmount.tooltip", "Число элементалей за одно появление.");
        add("config.hbm_m.field.enableRaids", "Рейды ФБР");
        add("config.hbm_m.field.enableRaids.tooltip", "Агенты ФБР могут атаковать игрока и его машины.");
        add("config.hbm_m.field.raidDelay", "Интервал проверки рейдов");
        add("config.hbm_m.field.raidDelay.tooltip", "Число тиков между проверками возможности рейда.");
        add("config.hbm_m.field.raidChance", "Шанс рейда");
        add("config.hbm_m.field.raidChance.tooltip", "Один шанс из указанного числа при каждой проверке.");
        add("config.hbm_m.field.raidAmount", "Агенты в рейде");
        add("config.hbm_m.field.raidAmount.tooltip", "Сколько агентов участвует в одном рейде.");
        add("config.hbm_m.field.raidAttackDelay", "Интервал атак на машины");
        add("config.hbm_m.field.raidAttackDelay.tooltip", "Время между попытками сломать машину.");
        add("config.hbm_m.field.raidAttackReach", "Дальность атаки на машины");
        add("config.hbm_m.field.raidAttackReach.tooltip", "Максимальное расстояние до атакуемой машины в блоках.");
        add("config.hbm_m.field.raidAttackDistance", "Дистанция появления агентов");
        add("config.hbm_m.field.raidAttackDistance.tooltip", "Расстояние от игрока до места появления агентов в блоках.");
        add("config.hbm_m.field.raidDrones", "Дроны в рейде");
        add("config.hbm_m.field.raidDrones.tooltip", "Сколько квадрокоптеров сопровождает агентов.");
        add("config.hbm_m.field.enableHives", "Ульи глифидов");
        add("config.hbm_m.field.enableHives.tooltip", "Разрешает генерацию ульев глифидов.");
        add("config.hbm_m.field.hiveSpawn", "Чанков на улей");
        add("config.hbm_m.field.hiveSpawn.tooltip", "Среднее число чанков на один улей.");
        add("config.hbm_m.field.enableBomberShortMode", "Ближний вылет бомбардировщика");
        add("config.hbm_m.field.enableBomberShortMode.tooltip", "Бомбардировщики появляются ближе к цели.");
        add("config.hbm_m.field.scoutThreshold", "Порог сажи для разведчиков");
        add("config.hbm_m.field.scoutThreshold.tooltip", "Минимальный уровень сажи для появления разведчиков.");
        add("config.hbm_m.field.spawnMax", "Лимит глифидов");
        add("config.hbm_m.field.spawnMax.tooltip", "Максимальное число одновременно существующих глифидов при обычном спавне.");
        add("config.hbm_m.field.targetingThreshold", "Порог расширенного поиска целей");
        add("config.hbm_m.field.targetingThreshold.tooltip", "Уровень сажи, при котором глифиды расширяют поиск целей.");
        add("config.hbm_m.field.scoutSwarmSpawnChance", "Шанс разведчиков в рое");
        add("config.hbm_m.field.scoutSwarmSpawnChance.tooltip", "Один шанс из указанного числа добавить разведчиков в рой.");
        add("config.hbm_m.field.largeHiveChance", "Шанс крупного улья");
        add("config.hbm_m.field.largeHiveChance.tooltip", "Один шанс из указанного числа создать крупный улей.");
        add("config.hbm_m.field.waypointDebug", "Метки пути глифидов");
        add("config.hbm_m.field.waypointDebug.tooltip", "Показывает промежуточные точки маршрутов глифидов.");
        add("config.hbm_m.field.baseSwarmSize", "Базовый размер роя");
        add("config.hbm_m.field.baseSwarmSize.tooltip", "Число глифидов в рое при отсутствии сажи.");
        add("config.hbm_m.field.swarmScalingMult", "Множитель роста роя");
        add("config.hbm_m.field.swarmScalingMult.tooltip", "Изменение размера роя за каждый шаг накопления сажи.");
        add("config.hbm_m.field.sootStep", "Шаг накопления сажи");
        add("config.hbm_m.field.sootStep.tooltip", "Сколько сажи требуется для очередного увеличения роя.");
        add("config.hbm_m.field.swarmCooldown", "Интервал между роями");
        add("config.hbm_m.field.swarmCooldown.tooltip", "Время между появлениями роёв в секундах.");
        add("config.hbm_m.field.rampantMode", "Режим Rampant");
        add("config.hbm_m.field.rampantMode.tooltip", "Активирует дополнительные правила поведения глифидов.");
        add("config.hbm_m.field.rampantNaturalScoutSpawn", "Естественное появление разведчиков");
        add("config.hbm_m.field.rampantNaturalScoutSpawn.tooltip", "Разведчики могут появляться вместе с обычными мобами.");
        add("config.hbm_m.field.rampantScoutSpawnThresh", "Порог сажи для появления разведчиков");
        add("config.hbm_m.field.rampantScoutSpawnThresh.tooltip", "Сколько сажи требуется для естественного появления разведчиков.");
        add("config.hbm_m.field.rampantScoutSpawnChance", "Шанс появления разведчиков");
        add("config.hbm_m.field.rampantScoutSpawnChance.tooltip", "Один шанс из указанного числа при естественном спавне мобов.");
        add("config.hbm_m.field.rampantExtendedTargetting", "Постоянный расширенный поиск целей");
        add("config.hbm_m.field.rampantExtendedTargetting.tooltip", "Глифиды используют расширенный поиск независимо от количества сажи.");
        add("config.hbm_m.field.rampantDig", "Рытьё туннелей");
        add("config.hbm_m.field.rampantDig.tooltip", "Позволяет глифидам прокапывать путь к цели.");
        add("config.hbm_m.field.rampantGlyphidGuidance", "Движение к точке возрождения");
        add("config.hbm_m.field.rampantGlyphidGuidance.tooltip", "Глифиды расширяют территорию в сторону точки возрождения игрока.");
        add("config.hbm_m.field.rampantSmokeStackOverride", "Множитель сажи дымовой трубы");
        add("config.hbm_m.field.rampantSmokeStackOverride.tooltip", "Множитель выбросов сажи дымовой трубой в режиме Rampant.");
        add("config.hbm_m.field.enableMobWeapons", "Огнестрельное оружие скелетов");
        add("config.hbm_m.field.enableMobWeapons.tooltip", "Скелеты могут появляться с огнестрельным оружием вместо лука.");
        add("config.hbm_m.field.mobWeaponSootReduction", "Снижение порога сажи для оружия");
        add("config.hbm_m.field.mobWeaponSootReduction.tooltip", "На сколько снизить требуемое количество сажи для вооружённых скелетов.");
        add("config.hbm_m.field.rbmkDials.passiveCooling.tooltip", "Пассивная потеря тепла в РБМК.");
        add("config.hbm_m.field.rbmkDials.passiveCoolingInner.tooltip", "Пассивная потеря тепла внутри реактора в РБМК.");
        add("config.hbm_m.field.rbmkDials.columnHeatFlow.tooltip", "Теплообмен между колоннами в РБМК.");
        add("config.hbm_m.field.rbmkDials.fuelDiffusionMod.tooltip", "Скорость передачи тепла внутри топлива в РБМК.");
        add("config.hbm_m.field.rbmkDials.heatProvision.tooltip", "Теплоотдача топлива в РБМК.");
        add("config.hbm_m.field.rbmkDials.boilerHeatConsumption.tooltip", "Расход тепла котлами в РБМК.");
        add("config.hbm_m.field.rbmkDials.controlSpeedMod.tooltip", "Скорость движения стержней управления в РБМК.");
        add("config.hbm_m.field.rbmkDials.reactivityMod.tooltip", "Реактивность топлива в РБМК.");
        add("config.hbm_m.field.rbmkDials.outgasserMod.tooltip", "Скорость работы дегазатора в РБМК.");
        add("config.hbm_m.field.rbmkDials.surgeMod.tooltip", "Интенсивность скачков мощности в РБМК.");
        add("config.hbm_m.field.rbmkDials.reasimBoilerSpeed.tooltip", "Скорость работы котлов ReaSim в РБМК.");
        add("config.hbm_m.field.rbmkDials.moderatorEfficiency.tooltip", "Эффективность замедления нейтронов в РБМК.");
        add("config.hbm_m.field.rbmkDials.absorberEfficiency.tooltip", "Эффективность поглощения нейтронов в РБМК.");
        add("config.hbm_m.field.rbmkDials.reflectorEfficiency.tooltip", "Эффективность отражения нейтронов в РБМК.");
        add("config.hbm_m.field.rbmkDials.absorberHeatConversion.tooltip", "Преобразование поглощённых нейтронов в тепло в РБМК.");
        add("config.hbm_m.field.enableGuns", "Стрельба из оружия");
        add("config.hbm_m.field.enableGuns.tooltip", "Разрешает стрельбу из оружия новой системы.");
        add("config.hbm_m.field.toolRecursionDepth", "Глубина поиска жил");
        add("config.hbm_m.field.toolRecursionDepth.tooltip", "Ограничивает глубину рекурсивного поиска соседних блоков.");
        add("config.hbm_m.field.toolRecursiveStone", "Добыча камня по цепочке");
        add("config.hbm_m.field.toolRecursiveStone.tooltip", "Разрешает добывать обычный камень целой жилой.");
        add("config.hbm_m.field.toolRecursiveNetherrack", "Добыча незерака по цепочке");
        add("config.hbm_m.field.toolRecursiveNetherrack.tooltip", "Разрешает добывать незерак целой жилой.");
        add("config.hbm_m.field.toolAbilityHammer", "Удар по площади");
        add("config.hbm_m.field.toolAbilityHammer.tooltip", "Позволяет инструментам разрушать несколько блоков одним ударом.");
        add("config.hbm_m.field.toolAbilityVein", "Добыча всей жилы");
        add("config.hbm_m.field.toolAbilityVein.tooltip", "Разрешает добычу связанных блоков жилы за одно действие.");
        add("config.hbm_m.field.toolAbilityLuck", "Удача");
        add("config.hbm_m.field.toolAbilityLuck.tooltip", "Разрешает инструментам увеличивать количество выпадающих ресурсов.");
        add("config.hbm_m.field.toolAbilitySilk", "Шёлковое касание");
        add("config.hbm_m.field.toolAbilitySilk.tooltip", "Позволяет добывать блоки в исходном виде.");
        add("config.hbm_m.field.toolAbilityFurnace", "Автоплавка");
        add("config.hbm_m.field.toolAbilityFurnace.tooltip", "Разрешает автоматически переплавлять добычу.");
        add("config.hbm_m.field.toolAbilityShredder", "Автодробление");
        add("config.hbm_m.field.toolAbilityShredder.tooltip", "Разрешает автоматически дробить добычу.");
        add("config.hbm_m.field.toolAbilityCentrifuge", "Автоцентрифугирование");
        add("config.hbm_m.field.toolAbilityCentrifuge.tooltip", "Разрешает сразу обрабатывать добычу в центрифуге.");
        add("config.hbm_m.field.toolAbilityCrystallizer", "Автокристаллизация");
        add("config.hbm_m.field.toolAbilityCrystallizer.tooltip", "Разрешает автоматическую кристаллизацию добычи.");
        add("config.hbm_m.field.toolAbilityMercury", "Ртутное касание");
        add("config.hbm_m.field.toolAbilityMercury.tooltip", "При добыче красного камня можно получить ртуть.");
        add("config.hbm_m.field.toolAbilityExplosion", "Взрывная добыча");
        add("config.hbm_m.field.toolAbilityExplosion.tooltip", "Разрешает инструментам разрушать блоки взрывом.");
        add("config.hbm_m.field.dropCrys", "Выброшенные кристаллы Зена");
        add("config.hbm_m.field.dropCrys.tooltip", "Выброшенные кристаллы Зена могут перемещать блоки.");
        add("config.hbm_m.field.dropDead", "Выброшенная взрывчатка мертвеца");
        add("config.hbm_m.field.dropDead.tooltip", "Взрывчатка мертвеца срабатывает при выбрасывании.");
        add("config.hbm_m.field.enableNukeNBTSaving", "Снимки взрыва MK5");
        add("config.hbm_m.field.enableNukeNBTSaving.tooltip", "Зарезервировано. После загрузки мира взрыв MK5 рассчитывается заново.");
        add("config.hbm_m.field.enable528ColtanDeposit", "Месторождение колтана");
        add("config.hbm_m.field.enable528ColtanDeposit.tooltip", "Создаёт крупное месторождение колтана в одном месте.");
        add("config.hbm_m.field.enable528MachineGravity", "Фундамент машин в режиме 528");
        add("config.hbm_m.field.enable528MachineGravity.tooltip", "В режиме 528 крупным машинам требуется прочное основание.");
        add("config.hbm_m.field.enable528ColtanSpawn", "Рассеянный колтан");
        add("config.hbm_m.field.enable528ColtanSpawn.tooltip", "Разрешает отдельные жилы колтана по всему миру.");
        add("config.hbm_m.field.coltanRate", "Частота жил колтана");
        add("config.hbm_m.field.coltanRate.tooltip", "Ожидаемое количество жил колтана в чанке.");
        add("config.hbm_m.field.enable528NetherBurn", "Горение в Нижнем мире");
        add("config.hbm_m.field.enable528NetherBurn.tooltip", "В режиме 528 игроки загораются в Нижнем мире.");
        add("config.hbm_m.field.toolHudIndicatorX", "Смещение индикатора инструмента по X");
        add("config.hbm_m.field.toolHudIndicatorX.tooltip", "Горизонтальное смещение индикатора способности инструмента.");
        add("config.hbm_m.field.toolHudIndicatorY", "Смещение индикатора инструмента по Y");
        add("config.hbm_m.field.toolHudIndicatorY.tooltip", "Вертикальное смещение индикатора способности инструмента.");
        add("config.hbm_m.field.enablePlutoniumOre", "Плутоний в Нижнем мире");
        add("config.hbm_m.field.enablePlutoniumOre.tooltip", "Разрешает генерацию плутониевой руды в Нижнем мире.");
        add("config.hbm_m.field.enableDungeons", "Старые подземелья");
        add("config.hbm_m.field.enableDungeons.tooltip", "0 — выключено, 1 — включено, 2 — по настройке генерации сооружений мира.");
        add("config.hbm_m.field.enableMDOres", "Руды в других измерениях");
        add("config.hbm_m.field.enableMDOres.tooltip", "Разрешает генерацию руд NTM в измерениях других модов.");
        add("config.hbm_m.field.enableMines", "Минные поля");
        add("config.hbm_m.field.enableMines.tooltip", "Разрешает генерацию мин в мире.");
        add("config.hbm_m.field.enableRad", "Очаги радиации");
        add("config.hbm_m.field.enableRad.tooltip", "Создаёт участки с повышенной радиацией.");
        add("config.hbm_m.field.enableVaults", "Запертые сейфы");
        add("config.hbm_m.field.enableVaults.tooltip", "Разрешает генерацию сейфов с замком.");
        add("config.hbm_m.field.enableSkyboxes", "Небо NTM");
        add("config.hbm_m.field.enableSkyboxes.tooltip", "Использует собственное небо NTM.");
        add("config.hbm_m.field.enableImpactWorldProvider", "Освещение после удара");
        add("config.hbm_m.field.enableImpactWorldProvider.tooltip", "Изменяет освещение мира после удара.");
        add("config.hbm_m.field.enableExpensiveMode", "Дорогие рецепты");
        add("config.hbm_m.field.enableExpensiveMode.tooltip", "Использует более затратные варианты рецептов.");
        add("config.hbm_m.field.enableFluidContainerCompat", "Совместимость ёмкостей");
        add("config.hbm_m.field.enableFluidContainerCompat.tooltip", "Позволяет заменять совместимые ёмкости с одинаковой жидкостью.");
        add("config.hbm_m.field.enable528ReasimBoilers", "Котлы ReaSim");
        add("config.hbm_m.field.enable528ReasimBoilers.tooltip", "Принудительно включает котлы ReaSim в РБМК.");
        add("config.hbm_m.field.enable528BosniaSimulator", "Симулятор Боснии");
        add("config.hbm_m.field.enable528BosniaSimulator.tooltip", "Разрешает генерацию противотанковых мин по всему миру.");
        add("config.hbm_m.field.enable528PressurizedRecipes", "Рецепты с жидкостями под давлением");
        add("config.hbm_m.field.enable528PressurizedRecipes.tooltip", "Некоторые химические рецепты требуют жидкости под давлением.");
        add("config.hbm_m.field.enableLBSM", "Режим LBSM");
        add("config.hbm_m.field.enableLBSM.tooltip", "Упрощает развитие. Режим 528 имеет приоритет.");
        add("config.hbm_m.field.enableLBSMShorterDecay", "Ускоренный распад");
        add("config.hbm_m.field.enableLBSMShorterDecay.tooltip", "Ускоряет распад нестабильных материалов.");
        add("config.hbm_m.field.enableLBSMSimpleArmorRecipes", "Упрощённые рецепты брони");
        add("config.hbm_m.field.enableLBSMSimpleArmorRecipes.tooltip", "Снижает стоимость изготовления комплектов брони.");
        add("config.hbm_m.field.enableLBSMSimpleToolRecipes", "Упрощённые рецепты инструментов");
        add("config.hbm_m.field.enableLBSMSimpleToolRecipes.tooltip", "Снижает стоимость изготовления инструментов.");
        add("config.hbm_m.field.enableLBSMSimpleAlloy", "Простые сплавы");
        add("config.hbm_m.field.enableLBSMSimpleAlloy.tooltip", "Добавляет упрощённые рецепты доменной печи.");
        add("config.hbm_m.field.enableLBSMSimpleChemsitry", "Упрощённые химические рецепты");
        add("config.hbm_m.field.enableLBSMSimpleChemsitry.tooltip", "Упрощает часть рецептов химического завода.");
        add("config.hbm_m.field.enableLBSMSimpleCentrifuge", "Повышенный выход центрифуги");
        add("config.hbm_m.field.enableLBSMSimpleCentrifuge.tooltip", "Позволяет получать больше редких материалов при центрифугировании.");
        add("config.hbm_m.field.enableLBSMUnlockAnvil", "Все рецепты наковальни");
        add("config.hbm_m.field.enableLBSMUnlockAnvil.tooltip", "Открывает все рецепты уже на наковальне первого уровня.");
        add("config.hbm_m.field.enableLBSMSimpleCrafting", "Упрощённый крафт");
        add("config.hbm_m.field.enableLBSMSimpleCrafting.tooltip", "Добавляет доступные рецепты для дорогих и ранее несоздаваемых предметов.");
        add("config.hbm_m.field.enableLBSMSimpleMedicineRecipes", "Упрощённые рецепты лекарств");
        add("config.hbm_m.field.enableLBSMSimpleMedicineRecipes.tooltip", "Снижает стоимость изготовления некоторых лекарств.");
        add("config.hbm_m.field.enableLBSMSafeCrates", "Ящики без радиации");
        add("config.hbm_m.field.enableLBSMSafeCrates.tooltip", "Предотвращает радиоактивное загрязнение ящиков.");
        add("config.hbm_m.field.schrabRate", "Расход урана на шрабидий");
        add("config.hbm_m.field.schrabRate.tooltip", "Среднее количество урановой руды для получения одной руды шрабидия.");
        add("config.hbm_m.field.bedrockGlowstoneSpawn", "Светокамень в бедроке");
        add("config.hbm_m.field.bedrockGlowstoneSpawn.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.bedrockPhosphorusSpawn", "Фосфор в бедроке");
        add("config.hbm_m.field.bedrockPhosphorusSpawn.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.bedrockQuartzSpawn", "Кварц в бедроке");
        add("config.hbm_m.field.bedrockQuartzSpawn.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.overworldOre", "Руды Верхнего мира");
        add("config.hbm_m.field.overworldOre.tooltip", "Управляет генерацией обычных руд NTM в этом измерении.");
        add("config.hbm_m.field.netherOre", "Руды Нижнего мира");
        add("config.hbm_m.field.netherOre.tooltip", "Управляет генерацией обычных руд NTM в этом измерении.");
        add("config.hbm_m.field.endOre", "Руды Края");
        add("config.hbm_m.field.endOre.tooltip", "Управляет генерацией обычных руд NTM в этом измерении.");
        add("config.hbm_m.field.uraniumSpawn", "Уран");
        add("config.hbm_m.field.uraniumSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.thoriumSpawn", "Торий");
        add("config.hbm_m.field.thoriumSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.titaniumSpawn", "Титан");
        add("config.hbm_m.field.titaniumSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.sulfurSpawn", "Сера");
        add("config.hbm_m.field.sulfurSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.aluminiumSpawn", "Алюминий");
        add("config.hbm_m.field.aluminiumSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.copperSpawn", "Медь");
        add("config.hbm_m.field.copperSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.fluoriteSpawn", "Флюорит");
        add("config.hbm_m.field.fluoriteSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.niterSpawn", "Селитра");
        add("config.hbm_m.field.niterSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.tungstenSpawn", "Вольфрам");
        add("config.hbm_m.field.tungstenSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.leadSpawn", "Свинец");
        add("config.hbm_m.field.leadSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.berylliumSpawn", "Бериллий");
        add("config.hbm_m.field.berylliumSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.ligniteSpawn", "Лигнит");
        add("config.hbm_m.field.ligniteSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.asbestosSpawn", "Асбест");
        add("config.hbm_m.field.asbestosSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.rareSpawn", "Редкоземельная руда");
        add("config.hbm_m.field.rareSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.lithiumSpawn", "Литий в сланце");
        add("config.hbm_m.field.lithiumSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.cinnebarSpawn", "Киноварь");
        add("config.hbm_m.field.cinnebarSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.gassshaleSpawn", "Горючий сланец");
        add("config.hbm_m.field.gassshaleSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.gasbubbleSpawn", "Газовые карманы");
        add("config.hbm_m.field.gasbubbleSpawn.tooltip", "Среднее число чанков на один объект. Чем больше значение, тем реже он встречается.");
        add("config.hbm_m.field.explosivebubbleSpawn", "Взрывоопасные газовые карманы");
        add("config.hbm_m.field.explosivebubbleSpawn.tooltip", "Среднее число чанков на один объект. Чем больше значение, тем реже он встречается.");
        add("config.hbm_m.field.cobaltSpawn", "Кобальт");
        add("config.hbm_m.field.cobaltSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.oilSpawn", "Нефтяные залежи");
        add("config.hbm_m.field.oilSpawn.tooltip", "Среднее число чанков на один объект. Чем больше значение, тем реже он встречается.");
        add("config.hbm_m.field.bedrockOilSpawn", "Нефть в бедроке");
        add("config.hbm_m.field.bedrockOilSpawn.tooltip", "Среднее число чанков на один объект. Чем больше значение, тем реже он встречается.");
        add("config.hbm_m.field.meteoriteSpawn", "Упавшие метеориты");
        add("config.hbm_m.field.meteoriteSpawn.tooltip", "Среднее число чанков на один объект. Чем больше значение, тем реже он встречается.");
        add("config.hbm_m.field.ironClusterSpawn", "Скопления железа");
        add("config.hbm_m.field.ironClusterSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.titaniumClusterSpawn", "Скопления титана");
        add("config.hbm_m.field.titaniumClusterSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.aluminiumClusterSpawn", "Скопления алюминия");
        add("config.hbm_m.field.aluminiumClusterSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.copperClusterSpawn", "Скопления меди");
        add("config.hbm_m.field.copperClusterSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.alexandriteSpawn", "Александрит");
        add("config.hbm_m.field.alexandriteSpawn.tooltip", "Среднее число чанков на один объект. Чем больше значение, тем реже он встречается.");
        add("config.hbm_m.field.limestoneSpawn", "Известняк");
        add("config.hbm_m.field.limestoneSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.netherUraniumuSpawn", "Уран Нижнего мира");
        add("config.hbm_m.field.netherUraniumuSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.netherTungstenSpawn", "Вольфрам Нижнего мира");
        add("config.hbm_m.field.netherTungstenSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.netherSulfurSpawn", "Сера Нижнего мира");
        add("config.hbm_m.field.netherSulfurSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.netherPhosphorusSpawn", "Фосфор Нижнего мира");
        add("config.hbm_m.field.netherPhosphorusSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.netherCoalSpawn", "Уголь Нижнего мира");
        add("config.hbm_m.field.netherCoalSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.netherPlutoniumSpawn", "Плутониевая руда Нижнего мира");
        add("config.hbm_m.field.netherPlutoniumSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.netherCobaltSpawn", "Кобальт Нижнего мира");
        add("config.hbm_m.field.netherCobaltSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.endTikiteSpawn", "Триксит Края");
        add("config.hbm_m.field.endTikiteSpawn.tooltip", "Число попыток генерации жил на чанк.");
        add("config.hbm_m.field.enableHematite", "Залежи гематита");
        add("config.hbm_m.field.enableHematite.tooltip", "Разрешает появление этого типа залежей или пещер в новых чанках.");
        add("config.hbm_m.field.enableMalachite", "Залежи малахита");
        add("config.hbm_m.field.enableMalachite.tooltip", "Разрешает появление этого типа залежей или пещер в новых чанках.");
        add("config.hbm_m.field.enableBauxite", "Залежи бокситов");
        add("config.hbm_m.field.enableBauxite.tooltip", "Разрешает появление этого типа залежей или пещер в новых чанках.");
        add("config.hbm_m.field.enableSulfurCave", "Серные пещеры");
        add("config.hbm_m.field.enableSulfurCave.tooltip", "Разрешает появление этого типа залежей или пещер в новых чанках.");
        add("config.hbm_m.field.enableAsbestosCave", "Асбестовые пещеры");
        add("config.hbm_m.field.enableAsbestosCave.tooltip", "Разрешает появление этого типа залежей или пещер в новых чанках.");
        add("config.hbm_m.field.antennaStructure", "Антенны");
        add("config.hbm_m.field.antennaStructure.tooltip", "Среднее число чанков на один объект. Чем больше значение, тем реже он встречается.");
        add("config.hbm_m.field.atomStructure", "Электростанции");
        add("config.hbm_m.field.atomStructure.tooltip", "Среднее число чанков на один объект. Чем больше значение, тем реже он встречается.");
        add("config.hbm_m.field.dungeonStructure", "Подземные библиотеки");
        add("config.hbm_m.field.dungeonStructure.tooltip", "Среднее число чанков на один объект. Чем больше значение, тем реже он встречается.");
        add("config.hbm_m.field.dudStructure", "Неразорвавшиеся бомбы");
        add("config.hbm_m.field.dudStructure.tooltip", "Среднее число чанков на один объект. Чем больше значение, тем реже он встречается.");
        add("config.hbm_m.field.spaceshipStructure", "Космические корабли");
        add("config.hbm_m.field.spaceshipStructure.tooltip", "Среднее число чанков на один объект. Чем больше значение, тем реже он встречается.");
        add("config.hbm_m.field.barrelStructure", "Резервуары с отходами");
        add("config.hbm_m.field.barrelStructure.tooltip", "Среднее число чанков на один объект. Чем больше значение, тем реже он встречается.");
        add("config.hbm_m.field.geyserChlorine", "Ядовитые гейзеры");
        add("config.hbm_m.field.geyserChlorine.tooltip", "Среднее число чанков на один объект. Чем больше значение, тем реже он встречается.");
        add("config.hbm_m.field.arcticStructure", "Арктическое хранилище кода");
        add("config.hbm_m.field.arcticStructure.tooltip", "Среднее число чанков на один объект. Чем больше значение, тем реже он встречается.");
        add("config.hbm_m.field.jungleStructure", "Подземелья джунглей");
        add("config.hbm_m.field.jungleStructure.tooltip", "Среднее число чанков на один объект. Чем больше значение, тем реже он встречается.");
        add("config.hbm_m.field.pyramidStructure", "Пирамиды");
        add("config.hbm_m.field.pyramidStructure.tooltip", "Среднее число чанков на один объект. Чем больше значение, тем реже он встречается.");
        add("config.hbm_m.field.broadcaster", "Повреждённые передатчики");
        add("config.hbm_m.field.broadcaster.tooltip", "Среднее число чанков на один объект. Чем больше значение, тем реже он встречается.");
        add("config.hbm_m.field.minefreq", "Противопехотные мины");
        add("config.hbm_m.field.minefreq.tooltip", "Среднее число чанков на один объект. Чем больше значение, тем реже он встречается.");
        add("config.hbm_m.field.radfreq", "Радиоактивные зоны");
        add("config.hbm_m.field.radfreq.tooltip", "Среднее число чанков на один объект. Чем больше значение, тем реже он встречается.");
        add("config.hbm_m.field.vaultfreq", "Сейфы");
        add("config.hbm_m.field.vaultfreq.tooltip", "Среднее число чанков на один объект. Чем больше значение, тем реже он встречается.");
        add("config.hbm_m.field.enableStructures", "Новые сооружения");
        add("config.hbm_m.field.enableStructures.tooltip", "0 — выключено, 1 — включено, 2 — по настройке генерации сооружений мира.");
        add("config.hbm_m.field.structureMinChunks", "Минимальное расстояние между сооружениями");
        add("config.hbm_m.field.structureMinChunks.tooltip", "Минимальный интервал между сооружениями в чанках.");
        add("config.hbm_m.field.structureMaxChunks", "Максимальное расстояние между сооружениями");
        add("config.hbm_m.field.structureMaxChunks.tooltip", "Максимальный интервал между сооружениями в чанках.");
        add("config.hbm_m.field.lootAmountFactor", "Множитель добычи");
        add("config.hbm_m.field.lootAmountFactor.tooltip", "Множитель количества добычи в контейнерах сооружений.");
        add("config.hbm_m.field.enableRuins", "Руины");
        add("config.hbm_m.field.enableRuins.tooltip", "Разрешает генерацию всех вариантов руин от A до J.");
        add("config.hbm_m.field.enableOceanStructures", "Океанские сооружения");
        add("config.hbm_m.field.enableOceanStructures.tooltip", "Разрешает генерацию авианосцев, платформ и других морских сооружений.");
        add("config.hbm_m.field.ruinsASpawnWeight", "Руины A");
        add("config.hbm_m.field.ruinsASpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.ruinsBSpawnWeight", "Руины B");
        add("config.hbm_m.field.ruinsBSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.ruinsCSpawnWeight", "Руины C");
        add("config.hbm_m.field.ruinsCSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.ruinsDSpawnWeight", "Руины D");
        add("config.hbm_m.field.ruinsDSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.ruinsESpawnWeight", "Руины E");
        add("config.hbm_m.field.ruinsESpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.ruinsFSpawnWeight", "Руины F");
        add("config.hbm_m.field.ruinsFSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.ruinsGSpawnWeight", "Руины G");
        add("config.hbm_m.field.ruinsGSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.ruinsHSpawnWeight", "Руины H");
        add("config.hbm_m.field.ruinsHSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.ruinsISpawnWeight", "Руины I");
        add("config.hbm_m.field.ruinsISpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.ruinsJSpawnWeight", "Руины J");
        add("config.hbm_m.field.ruinsJSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.plane1SpawnWeight", "Самолёт 1");
        add("config.hbm_m.field.plane1SpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.plane2SpawnWeight", "Самолёт 2");
        add("config.hbm_m.field.plane2SpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.desertShack1SpawnWeight", "Хижина в пустыне 1");
        add("config.hbm_m.field.desertShack1SpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.desertShack2SpawnWeight", "Хижина в пустыне 2");
        add("config.hbm_m.field.desertShack2SpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.desertShack3SpawnWeight", "Хижина в пустыне 3");
        add("config.hbm_m.field.desertShack3SpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.laboratorySpawnWeight", "Лаборатория");
        add("config.hbm_m.field.laboratorySpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.lighthouseSpawnWeight", "Маяк");
        add("config.hbm_m.field.lighthouseSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.oilRigSpawnWeight", "Нефтяная платформа");
        add("config.hbm_m.field.oilRigSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.broadcastingTowerSpawnWeight", "Радиовышка");
        add("config.hbm_m.field.broadcastingTowerSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.waterPumpSpawnWeight", "Водяной насос");
        add("config.hbm_m.field.waterPumpSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.deadDishSmallSpawnWeight", "Малая разрушенная антенна");
        add("config.hbm_m.field.deadDishSmallSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.beachedPatrolSpawnWeight", "Патрульный катер на мели");
        add("config.hbm_m.field.beachedPatrolSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.vertibirdSpawnWeight", "Винтокрыл");
        add("config.hbm_m.field.vertibirdSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.vertibirdCrashedSpawnWeight", "Разбившийся винтокрыл");
        add("config.hbm_m.field.vertibirdCrashedSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.factorySpawnWeight", "Завод");
        add("config.hbm_m.field.factorySpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.radioSpawnWeight", "Радиостанция");
        add("config.hbm_m.field.radioSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.forestChemSpawnWeight", "Химическая станция в лесу");
        add("config.hbm_m.field.forestChemSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.forestPostSpawnWeight", "Лесной пост");
        add("config.hbm_m.field.forestPostSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.towerBaseSpawnWeight", "Основание башни");
        add("config.hbm_m.field.towerBaseSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.falloutShelterHouseSpawnWeight", "Дом с убежищем");
        add("config.hbm_m.field.falloutShelterHouseSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.abandonedArcticStationSpawnWeight", "Заброшенная полярная станция");
        add("config.hbm_m.field.abandonedArcticStationSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.militaryBaseSpawnWeight", "Военная база");
        add("config.hbm_m.field.militaryBaseSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.submarineSpawnWeight", "Подлодка");
        add("config.hbm_m.field.submarineSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.spireSpawnWeight", "Шпиль");
        add("config.hbm_m.field.spireSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.craneSpawnWeight", "Кран");
        add("config.hbm_m.field.craneSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.bunkerSpawnWeight", "Бункер");
        add("config.hbm_m.field.bunkerSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.dishSpawnWeight", "Спутниковая тарелка");
        add("config.hbm_m.field.dishSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.featuresSpawnWeight", "Малые объекты");
        add("config.hbm_m.field.featuresSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.aircraftCarrierSpawnWeight", "Авианосец");
        add("config.hbm_m.field.aircraftCarrierSpawnWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.plainsNullWeight", "Пустой участок на равнине");
        add("config.hbm_m.field.plainsNullWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.oceanNullWeight", "Пустой участок в океане");
        add("config.hbm_m.field.oceanNullWeight.tooltip", "Относительный вес при выборе варианта. Чем он выше, тем чаще выпадает этот вариант.");
        add("config.hbm_m.field.enableContamination", "Радиоактивное загрязнение");
        add("config.hbm_m.field.enableContamination.tooltip", "Включает загрязнение игроков и негативные эффекты радиации.");
        add("config.hbm_m.field.disableAsbestos", "Отключить вред асбеста");
        add("config.hbm_m.field.disableAsbestos.tooltip", "Защищает от воздействия асбестовой пыли.");
        add("config.hbm_m.field.disableCoal", "Отключить вред угольной пыли");
        add("config.hbm_m.field.disableCoal.tooltip", "Защищает от воздействия угольной пыли.");
        add("config.hbm_m.field.disableHot", "Отключить ожоги");
        add("config.hbm_m.field.disableHot.tooltip", "Убирает ожоги от горячих предметов.");
        add("config.hbm_m.field.disableExplosive", "Отключить взрывоопасность");
        add("config.hbm_m.field.disableExplosive.tooltip", "Отключает опасные эффекты взрывоопасных предметов.");
        add("config.hbm_m.field.disableHydro", "Отключить реакцию с водой");
        add("config.hbm_m.field.disableHydro.tooltip", "Предотвращает опасные реакции предметов с водой.");
        add("config.hbm_m.field.disableBlinding", "Отключить ослепление");
        add("config.hbm_m.field.disableBlinding.tooltip", "Убирает ослепление от опасных предметов.");
        add("config.hbm_m.field.enableSootFog", "Смог");
        add("config.hbm_m.field.enableSootFog.tooltip", "Показывает смог при накоплении сажи.");
        add("config.hbm_m.field.sootFogThreshold", "Порог появления смога");
        add("config.hbm_m.field.sootFogThreshold.tooltip", "Минимальное количество сажи для появления смога.");
        add("config.hbm_m.field.sootFogDivisor", "Делитель плотности смога");
        add("config.hbm_m.field.sootFogDivisor.tooltip", "Чем больше значение, тем больше сажи нужно для той же плотности смога.");
        add("config.hbm_m.field.scaleRTGPower", "Снижение мощности РИТЭГ");
        add("config.hbm_m.field.scaleRTGPower.tooltip", "Мощность РИТЭГ и бетавольтаических элементов падает по мере распада топлива.");
        add("config.hbm_m.field.doRTGsDecay", "Распад топлива РИТЭГ");
        add("config.hbm_m.field.doRTGsDecay.tooltip", "Позволяет топливу РИТЭГ и бетавольтаических элементов распадаться.");
        add("config.hbm_m.field.enableDucks", "Пригибание");
        add("config.hbm_m.field.enableDucks.tooltip", "Позволяет пригибаться нажатием клавиши O.");
        add("config.hbm_m.field.enableMobGear", "Снаряжение мобов");
        add("config.hbm_m.field.enableMobGear.tooltip", "Зомби и скелеты могут появляться с дополнительным снаряжением.");
        add("config.hbm_m.field.ciwsHitrate", "Точность CIWS");
        add("config.hbm_m.field.ciwsHitrate.tooltip", "Дополнительный коэффициент точности перехвата целей CIWS.");
        add("config.hbm_m.field.dropStar", "Выброшенные ячейки звёздного бластера");
        add("config.hbm_m.field.dropStar.tooltip", "Заминированные ячейки взрываются при выбрасывании.");
        add("config.hbm_m.field.geigerOffsetHorizontal", "Смещение счётчика Гейгера по X");
        add("config.hbm_m.field.geigerOffsetHorizontal.tooltip", "Горизонтальное смещение счётчика Гейгера на экране.");
        add("config.hbm_m.field.geigerOffsetVertical", "Смещение счётчика Гейгера по Y");
        add("config.hbm_m.field.geigerOffsetVertical.tooltip", "Вертикальное смещение счётчика Гейгера на экране.");
        add("config.hbm_m.field.infoOffsetHorizontal", "Смещение уведомлений по X");
        add("config.hbm_m.field.infoOffsetHorizontal.tooltip", "Горизонтальное смещение информационного окна.");
        add("config.hbm_m.field.infoOffsetVertical", "Смещение уведомлений по Y");
        add("config.hbm_m.field.infoOffsetVertical.tooltip", "Вертикальное смещение информационного окна.");
        add("config.hbm_m.field.infoPosition", "Положение уведомлений");
        add("config.hbm_m.field.infoPosition.tooltip", "0 — слева вверху, 1 — справа вверху, 2 — справа от прицела, 3 — слева от прицела.");
        add("config.hbm_m.field.itemTooltipShowOredict", "Теги предметов");
        add("config.hbm_m.field.itemTooltipShowOredict.tooltip", "Показывает теги предмета во всплывающей подсказке.");
        add("config.hbm_m.field.itemTooltipShowCustomNuke", "Параметры сборной бомбы");
        add("config.hbm_m.field.itemTooltipShowCustomNuke.tooltip", "Показывает характеристики компонентов сборной ядерной бомбы.");
        add("config.hbm_m.field.renderCableHang", "Провисание проводов");
        add("config.hbm_m.field.renderCableHang.tooltip", "Отображает провисание проводов между опорами.");
        add("config.hbm_m.field.nukeHudFlash", "Вспышка ядерного взрыва");
        add("config.hbm_m.field.nukeHudFlash.tooltip", "Экран вспыхивает при ядерном взрыве.");
        add("config.hbm_m.field.nukeHudShake", "Тряска интерфейса при взрыве");
        add("config.hbm_m.field.nukeHudShake.tooltip", "При ядерном взрыве элементы интерфейса дрожат.");
        add("config.hbm_m.field.coolingTowerParticles", "Пар градирен");
        add("config.hbm_m.field.coolingTowerParticles.tooltip", "Отображает частицы пара над градирнями.");
        add("config.hbm_m.field.renderHeliostatBeamLimit", "Лимит лучей гелиостатов");
        add("config.hbm_m.field.renderHeliostatBeamLimit.tooltip", "Максимальное число лучей, отображаемых для одного солнечного котла.");
        add("config.hbm_m.field.badgesHud", "Значки режимов");
        add("config.hbm_m.field.badgesHud.tooltip", "Показывает значки режимов 528, дорогих рецептов и Rampant слева вверху.");
    }

    private void addConfigTranslations() {
        addGameplayConfigTranslations();
        add("config.hbm_m.field.fogRad", "Порог радиационного тумана");
        add("config.hbm_m.field.fogRad.tooltip", "Уровень радиации в RAD, необходимый для появления тумана.");
        add("config.hbm_m.field.fogCh", "Вероятность радиационного тумана");
        add("config.hbm_m.field.fogCh.tooltip", "Вероятность появления тумана каждую секунду: один шанс из указанного числа.");
        add("config.hbm_m.tab.client.tooltip", "Клиентские настройки — хранятся локально в client.json");
        add("config.hbm_m.tab.server.tooltip", "Серверные настройки. Доступны в одиночной игре или с правами оператора.");
        add("config.hbm_m.category.general.tooltip", "Common toggles: client - visuals, guns, MOTD and tips; server - machine gravity, energy ratio, mines, crates.");
        add("config.hbm_m.category.weapons.tooltip", "Weapons, tools and item-drop behaviour.");
        add("config.hbm_m.category.machines.tooltip", "Machine tuning: fracking tower, RTG fuel.");
        add("config.hbm_m.category.nukes.tooltip", "Explosive radii, explosion engine and missile tracking.");
        add("config.hbm_m.category.debug.tooltip", "All diagnostics in one place: logging master switch, radiation debug overlay, MDI log level, cull visualisation. Keep off in normal play.");
        add("config.hbm_m.category.rendering.tooltip", "Client rendering: distances, culling, Nucleus pipeline, graphic effects.");

        add("config.hbm_m.field.occlusionCullingMode", "GPU-окклюзия мультиблоков");
        add("config.hbm_m.field.occlusionCullingMode.tooltip", "Режим окклюзии для мультиблоков.\nGPU: Иерархическая Z-пирамида глубины через compute-шейдеры OpenGL 4.3.\nCPU: Трассировка вокселей по блокам мира.\nOFF: Окклюзия выключена.\nСовет: включайте CPU, когда много машин скрыто за блоками/террейном — это экономит GPU. В открытых биомах прироста почти нет, но расходуется CPU.");
        add("config.hbm_m.rendering.occlusionCullingMode.gpu_unsupported", "GPU-окклюзия не поддерживается вашим видеоадаптером: %s");
        add("text.autoconfig.hbm_m.option.occlusionCullingMode", "GPU-окклюзия мультиблоков");
        add("text.autoconfig.hbm_m.option.occlusionCullingMode.@Tooltip", "Режим окклюзии для мультиблоков.\nGPU: Иерархическая Z-пирамида глубины через compute-шейдеры OpenGL 4.3.\nCPU: Трассировка вокселей по блокам мира.\nOFF: Окклюзия выключена.\nСовет: включайте CPU, когда много машин скрыто за блоками/террейном — это экономит GPU. В открытых биомах прироста почти нет, но расходуется CPU.");
        add("text.autoconfig.hbm_m.option.occlusionCullingMode.GPU", "GPU");
        add("text.autoconfig.hbm_m.option.occlusionCullingMode.CPU", "CPU");
        add("text.autoconfig.hbm_m.option.occlusionCullingMode.OFF", "ВЫКЛ");
        // ── Реорганизация конфига: debug в одной вкладке, новые категории ──
        add("config.hbm_m.category.world", "События мира");
        add("config.hbm_m.category.world.tooltip", "Метеоры, катаклизм, вирусные блоки, спускаемая капсула, минные поля, очаги радиации.");
        add("config.hbm_m.category.modes", "Режимы (528 / LBSM)");
        add("config.hbm_m.category.modes.tooltip", "Режим 528, LBSM и режим expensive с их подтумблерами.");
        add("config.hbm_m.field.enableDebugLogging", "Отладочный лог (главный переключатель)");
        add("config.hbm_m.field.enableDebugLogging.tooltip", "Включает всю диагностику сразу: логи радиации и спавна, дамп клипа дверей, статистика кэша анимаций Nucleus, лог структур мира и дамп конфига при входе в мир. Очень шумный — в обычной игре держите выключенным.");
        add("config.hbm_m.field.enableDevCreativeTab", "Креативная вкладка Dev Items");
        add("config.hbm_m.field.enableDevCreativeTab.tooltip", "Показывать отладочную креативную вкладку «Dev Items» со всеми предметами мода, сгруппированными по типам. По умолчанию выключена в продакшене. Требуется перезапуск игры.");
        add("config.hbm_m.field.structureDebug", "Отладка жезла структур");
        add("config.hbm_m.field.structureDebug.tooltip", "Отладочный режим жезла структур: специальные блоки структур не заменяются после генерации. [Original: STRUCTURE_DEBUG]");
        add("config.hbm_m.group.radiationDebug", "Отладочный оверлей радиации");
        add("config.hbm_m.field.radiationDebug.mode", "Оверлей радиации чанков");
        add("config.hbm_m.field.radiationDebug.mode.tooltip", "Отладочный оверлей радиации по чанкам (удерживайте F3). Настройка серверная: сервер шлёт данные, только пока режим не OFF.\nOFF: выключен.\nCREATIVE: только в креативе/спектаторе.\nALWAYS: в любом режиме.");
        add("text.autoconfig.hbm_m.option.radiationDebug.mode.OFF", "Выкл.");
        add("text.autoconfig.hbm_m.option.radiationDebug.mode.CREATIVE", "Только креатив");
        add("text.autoconfig.hbm_m.option.radiationDebug.mode.ALWAYS", "Всегда");
        add("config.hbm_m.field.radiationDebug.textSize", "Размер текста оверлея");
        add("config.hbm_m.field.radiationDebug.textSize.tooltip", "Масштаб текста отладочного оверлея радиации.");
        add("config.hbm_m.field.radiationDebug.distance", "Дистанция оверлея");
        add("config.hbm_m.field.radiationDebug.distance.tooltip", "Сколько чанков вокруг игрока показывает отладочный оверлей.");
        add("config.hbm_m.field.mdiDebugLogLevel", "Уровень лога MDI (Nucleus)");
        add("config.hbm_m.field.mdiDebugLogLevel.tooltip", "Диагностика инстансного рендера машин.\nOFF: без лога.\nDISPATCH: строка INFO на каждый MDI-dispatch (число sub-draw, инстансов, атлас).\nVERBOSE: плюс строка на каждую MDI-команду (тег части, baseInstance).");
        add("text.autoconfig.hbm_m.option.mdiDebugLogLevel.OFF", "Выкл.");
        add("text.autoconfig.hbm_m.option.mdiDebugLogLevel.DISPATCH", "Диспетчи");
        add("text.autoconfig.hbm_m.option.mdiDebugLogLevel.VERBOSE", "Каждая команда");
        add("config.hbm_m.field.nucleusDebugCullRender", "Визуализация GPU-куллинга");
        add("config.hbm_m.field.nucleusDebugCullRender.tooltip", "Отладочный рендер compute-куллера: закуленные инстансы не отрезаются, а заливаются ярко-зелёным и рисуются поверх мира без теста глубины.");
    }

        @Override
    protected void addTranslations() {
        // Originaltexte aus dem Restport zuerst; spaetere Port-Eintraege mit gleichem Schluessel
        // werden in add(...) uebersprungen (Original hat Vorrang vor erfundenen Texten).
        restportActive = true;
        RestportLang.addAll(this::add, true);
        restportActive = false;
        addConfigTranslations();
        addCanneryTranslations();
        addCanneryOilTranslations();

        // Автоматическая локализация слитков
        // Оверрайды формата ориг. item.ingot_raw.name = "Слиток (%s)" (автоген MAT_STRONTIUM/MAT_NEODYMIUM).
        Map<ModMaterials, String> ingotOverrides = new LinkedHashMap<>();
        ingotOverrides.put(ModMaterials.STRONTIUM, "Слиток (Стронций)");
        ingotOverrides.put(ModMaterials.NEODYMIUM, "Слиток (Неодим)");
        for (ModMaterials mat : ModMaterials.values()) {
            RegistrySupplier<Item> ingotItem = ModMaterialItems.get(mat, MaterialShape.INGOT);
            if (ingotItem != null && ingotItem.isPresent()) {
                String translation = ingotOverrides.containsKey(mat) ? ingotOverrides.get(mat) : mat.getTranslation("ru_ru");
                if (translation != null) {
                    // откладываем: явные add(...) ниже файла имеют приоритет над автогеном
                    deferredLangKeys.put("item.hbm_m." + ingotItem.getId().getPath(), translation);
                }
            }
        }

        Set<ResourceLocation> translatedPowders = new HashSet<>();

        // Автоматическая локализация порошков (ручные оверрайды шести порошков)
        Map<ModMaterials, String> powderOverrides = new LinkedHashMap<>();
        powderOverrides.put(ModMaterials.IRON, "Железный порошок");
        powderOverrides.put(ModMaterials.GOLD, "Золотой порошок");
        powderOverrides.put(ModMaterials.COAL, "Угольный порошок");
        powderOverrides.put(ModMaterials.CEMENT, "Цемент");
        powderOverrides.put(ModMaterials.ALUMINUM, "Алюминиевый порошок");
        powderOverrides.put(ModMaterials.LIMESTONE, "Известняковый порошок");
        // Порошки, принятые в единый реестр из ручных регистраций (переводы из ModPowders)
        powderOverrides.put(ModMaterials.COPPER, "Медный порошок");
        powderOverrides.put(ModMaterials.DIAMOND, "Алмазная пыль");
        powderOverrides.put(ModMaterials.EMERALD, "Изумрудная пыль");
        powderOverrides.put(ModMaterials.LAPIS, "Лазуритовая пыль");
        powderOverrides.put(ModMaterials.QUARTZ, "Кварцевый порошок");
        powderOverrides.put(ModMaterials.LITHIUM, "Порошок лития");
        // Дозарегистрированные полноразмерные порошки (имена 1:1 из ru_RU.lang оригинала)
        powderOverrides.put(ModMaterials.I131, "Порошок йода-131");
        powderOverrides.put(ModMaterials.XE135, "Порошок ксенона-135");
        powderOverrides.put(ModMaterials.CS137, "Порошок цезия-137");
        powderOverrides.put(ModMaterials.PALEOGENITE, "Порошок палеогенита");
        powderOverrides.put(ModMaterials.AT209, "Порошок астата-209");
        // Ориг. item.powder_lanthanium.name = "Лантановый порошок" ("Полустабильный" — только слиток).
        powderOverrides.put(ModMaterials.LANTHANIUM, "Лантановый порошок");
        for (Map.Entry<ModMaterials, String> entry : powderOverrides.entrySet()) {
            RegistrySupplier<Item> powderItem = ModMaterialItems.get(entry.getKey(), MaterialShape.POWDER);
            if (powderItem != null && powderItem.isPresent()) {
                add(powderItem.get(), entry.getValue());
                translatedPowders.add(powderItem.getId());
            }
        }

        // Tiny-порошки с историческими именами (1:1 из ручных регистраций)
        Set<ResourceLocation> translatedTinies = new HashSet<>();
        Map<ModMaterials, String> tinyOverrides = new LinkedHashMap<>();
        tinyOverrides.put(ModMaterials.COAL, "Маленькая кучка угольной пыли");
        tinyOverrides.put(ModMaterials.CS137, "Маленькая кучка цезия-137");
        tinyOverrides.put(ModMaterials.I131, "Маленькая кучка йода-131");
        tinyOverrides.put(ModMaterials.LITHIUM, "Маленькая кучка лития");
        tinyOverrides.put(ModMaterials.PALEOGENITE, "Маленькая кучка палеогенита");
        tinyOverrides.put(ModMaterials.XE135, "Маленькая кучка ксенона-135");
        tinyOverrides.put(ModMaterials.LANTHANIUM, "Кучка лантанового порошка"); // item.powder_lanthanium_tiny.name
        for (Map.Entry<ModMaterials, String> entry : tinyOverrides.entrySet()) {
            RegistrySupplier<Item> tinyItem = ModMaterialItems.get(entry.getKey(), MaterialShape.POWDER_TINY);
            if (tinyItem != null && tinyItem.isPresent()) {
                add(tinyItem.get(), entry.getValue());
                translatedTinies.add(tinyItem.getId());
            }
        }

        // Автоматическая локализация порошков из слитков
        for (ModMaterials mat : ModMaterials.values()) {
            RegistrySupplier<Item> powder = ModMaterialItems.get(mat, MaterialShape.POWDER);
            if (powder != null && powder.isPresent() && !translatedPowders.contains(powder.getId())) {
                deferredLangKeys.put("item.hbm_m." + powder.getId().getPath(), buildPowderName(mat, false));
            }
            RegistrySupplier<Item> tiny = ModMaterialItems.get(mat, MaterialShape.POWDER_TINY);
            if (tiny != null && tiny.isPresent() && !translatedTinies.contains(tiny.getId())) {
                deferredLangKeys.put("item.hbm_m." + tiny.getId().getPath(), buildPowderName(mat, true));
            }
        }

        // DEV / Боеприпасы / Порошки (из старого if ("ru_ru".equals(this.locale)))
        // Имена — дословно из ru_RU.lang оригинала (item.powder_*.name).
        add(ModItems.POWDER_SAWDUST.get(), "Опилки");
        add(ModItems.POWDER_YELLOWCAKE.get(), "Yellowcake");
        add(ModItems.POWDER_BALEFIRE.get(), "Термоядерный пепел");
        add(ModItems.POWDER_THERMITE.get(), "Термит");
        add(ModItems.POWDER_FERTILIZER.get(), "Удобрение");
        add(ModItems.POWDER_FLUX.get(), "Флюс");
        add(ModItems.POWDER_MAGIC.get(), "Измельчённое зачарование");
        add(ModItems.POWDER_ICE.get(), "Крио-порошок");
        add(ModItems.POWDER_SPARK_MIX.get(), "Спарк-смесь");
        add(ModItems.POWDER_SEMTEX_MIX.get(), "Смесь семтекса");
        add(ModItems.POWDER_DESH_READY.get(), "ГотоваяДеш™ смесь");
        // Оригинал: 4310 powder_coltan_ore "Измельчённый колтан" / 4311 powder_coltan "Очищенный танталит".
        add(ModItems.POWDER_COLTAN.get(), "Измельчённый колтан");
        add(ModItems.TURRET_AMMO.get(), "Патроны для турели");
        add(ModItems.ROCKET_TURRET_STANDARD.get(), "Ракета турели (наведение)");
        add(ModItems.ROCKET_HIMARS_STANDARD.get(), "Ракета HIMARS (стандартная)");
        add(ModItems.ROCKET_HIMARS_HE.get(), "Ракета HIMARS (фугасная)");
        add(ModItems.ROCKET_HIMARS_LAVA.get(), "Ракета HIMARS (лава)");
        add(ModItems.ROCKET_HIMARS_MINI_NUKE.get(), "Ракета HIMARS (мини-ядерная)");
        add(ModItems.ROCKET_HIMARS_WP.get(), "Ракета HIMARS (белый фосфор)");
        add(ModItems.ROCKET_HIMARS_THERMOBARIC.get(), "Ракета HIMARS (термобарическая)");
        add(ModItems.MISSILE_FUSELAGE.get(), "Фюзеляж ракеты");
        add(ModItems.MISSILE_CHIP.get(), "Чип наведения ракеты");

        // КРЕАТИВНЫЕ ВКЛАДКИ
        add("itemGroup.hbm_m.ntm_resources_tab", "Слитки и ресурсы NTM");
        add("itemGroup.hbm_m.ntm_fuel_tab", "Топливо и элементы механизмов NTM");
        add("itemGroup.hbm_m.ntm_templates_tab", "Шаблоны и штампы NTM");
        add("itemGroup.hbm_m.ntm_ores_tab", "Руды и блоки NTM");
        add("itemGroup.hbm_m.ntm_building_tab", "Строительные блоки NTM");
        add("itemGroup.hbm_m.ntm_machines_tab", "Механизмы и станки NTM");
        add("itemGroup.hbm_m.ntm_instruments_tab", "Броня и инструменты NTM");
        add("itemGroup.hbm_m.ntm_spareparts_tab", "Запчасти NTM");
        add("itemGroup.hbm_m.ntm_bombs_tab", "Бомбы NTM");
        add("itemGroup.hbm_m.ntm_missiles_tab", "Ракеты и спутники NTM");
        add("itemGroup.hbm_m.ntm_weapons_tab", "Оружие и турели NTM");
        add("itemGroup.hbm_m.ntm_consumables_tab", "Расходники и снаряжение NTM");
        add("itemGroup.hbm_m.ntm_dev_tab", "Dev Items");
        add("itemGroup.hbm_m.ntm_nightly_tab", "Портировано за ночь");

        // СНАРЯГА
        add("item.hbm_m.alloy_sword", "Меч из продвинутого сплава");
        add("item.hbm_m.alloy_pickaxe", "Кирка из продвинутого сплава");
        add("item.hbm_m.alloy_axe", "Топор из продвинутого сплава");
        add("item.hbm_m.alloy_hoe", "Мотыга из продвинутого сплава");
        add("item.hbm_m.alloy_shovel", "Лопата из продвинутого сплава");

        add("item.hbm_m.meteorite_sword", "Метеоритовый меч");
        add("item.hbm_m.meteorite_sword_seared", "Метеоритовый меч (Опалённый)");
        add("item.hbm_m.meteorite_sword_hardened", "Метеоритовый меч (Закалённый)");
        add("item.hbm_m.meteorite_sword_alloyed", "Метеоритовый меч (Легированный)");
        add("item.hbm_m.meteorite_sword_irradiated", "Метеоритовый меч (Облучённый)");
        add("item.hbm_m.meteorite_sword_fused", "Метеоритовый меч (Сплавленный)");

        add("item.hbm_m.steel_sword", "Стальной меч");
        add("item.hbm_m.steel_pickaxe", "Стальная кирка");
        add("item.hbm_m.steel_axe", "Стальной топор");
        add("item.hbm_m.steel_hoe", "Стальная мотыга");
        add("item.hbm_m.steel_shovel", "Стальная лопата");

        add("item.hbm_m.titanium_sword", "Титановый меч");
        add("item.hbm_m.titanium_pickaxe", "Титановая кирка");
        add("item.hbm_m.drill_titanium", "Титановый бур");
        add("item.hbm_m.titanium_axe", "Титановый топор");
        add("item.hbm_m.titanium_hoe", "Титановая мотыга");
        add("item.hbm_m.titanium_shovel", "Титановая лопата");

        add("item.hbm_m.starmetal_sword", "Меч из звёздного металла");
        add("item.hbm_m.starmetal_pickaxe", "Кирка из звёздного металла");
        add("item.hbm_m.starmetal_axe", "Топор из звёздного металла");
        add("item.hbm_m.starmetal_hoe", "Мотыга из звёздного металла");
        add("item.hbm_m.starmetal_shovel", "Лопата из звёздного металла");

        // ПРОТОТИП РАКЕТЫ
        add("item.hbm_m.missile_test", "Тестовая баллистическая ракета");
        add("item.hbm_m.missile_anti_ballistic", "Противобаллистическая ракета");
        add("item.hbm_m.missile_micro", "Микроядерная ракета");
        add("item.hbm_m.missile_schrabidium", "Ракета со шрабидием");
        add("item.hbm_m.missile_bhole", "Ракета с чёрной дырой");
        add(ModItems.BLACK_HOLE.get(), "Миниатюрная чёрная дыра");
        add(ModItems.PELLET_ANTIMATTER.get(), "Кластер антиматерии");
        add(ModItems.FLAME_PONY.get(), "Картинка цветной лошади");
        add("death.attack.black_hole", "%1$s превратился в спагетти.");
        add("item.hbm_m.missile_taint", "Ракета с заражением");
        add("item.hbm_m.missile_emp", "ЭМИ-ракета");
        add("item.hbm_m.missile_generic", "Ракета общего назначения");
        add("item.hbm_m.missile_incendiary", "Зажигательная ракета");
        add("item.hbm_m.missile_cluster", "Кассетная ракета");
        add("item.hbm_m.missile_buster", "Бункерная ракета");
        add("item.hbm_m.missile_decoy", "Ложная ракета");
        add("item.hbm_m.missile_stealth", "Стелс-ракета");
        add("item.hbm_m.missile_strong", "Мощная ракета");
        add("item.hbm_m.missile_incendiary_strong", "Мощная зажигательная ракета");
        add("item.hbm_m.missile_cluster_strong", "Мощная кассетная ракета");
        add("item.hbm_m.missile_buster_strong", "Мощная бункерная ракета");
        add("item.hbm_m.missile_emp_strong", "Мощная ЭМИ-ракета");
        add("item.hbm_m.missile_burst", "Ракета Burst");
        add("item.hbm_m.missile_inferno", "Ракета Inferno");
        add("item.hbm_m.missile_rain", "Ракета Rain");
        add("item.hbm_m.missile_drill", "Ракета Drill");
        add("item.hbm_m.missile_shuttle", "Шаттл-ракета");
        add("item.hbm_m.missile_nuclear", "Ядерная ракета Atlas");
        // Warheads (имена 1:1 из item.warhead_* оригинального ru_RU.lang)
        add(ModItems.WARHEAD_BUSTER_LARGE.get(), "Большая противобункерная боеголовка");
        add(ModItems.WARHEAD_BUSTER_MEDIUM.get(), "Средняя противобункерная боеголовка");
        add(ModItems.WARHEAD_BUSTER_SMALL.get(), "Малая противобункерная боеголовка");
        add(ModItems.WARHEAD_CLUSTER_LARGE.get(), "Большая кассетная боеголовка");
        add(ModItems.WARHEAD_CLUSTER_MEDIUM.get(), "Средняя кассетная боеголовка");
        add(ModItems.WARHEAD_CLUSTER_SMALL.get(), "Малая кассетная боеголовка");
        add(ModItems.WARHEAD_GENERIC_LARGE.get(), "Большая боеголовка");
        add(ModItems.WARHEAD_GENERIC_MEDIUM.get(), "Средняя боеголовка");
        add(ModItems.WARHEAD_GENERIC_SMALL.get(), "Малая боеголовка");
        add(ModItems.WARHEAD_INCENDIARY_LARGE.get(), "Большая зажигательная боеголовка");
        add(ModItems.WARHEAD_INCENDIARY_MEDIUM.get(), "Средняя зажигательная боеголовка");
        add(ModItems.WARHEAD_INCENDIARY_SMALL.get(), "Малая зажигательная боеголовка");
        add(ModItems.WARHEAD_MIRV.get(), "Термоядерная боеголовка");
        add(ModItems.WARHEAD_NUCLEAR.get(), "Ядерная боеголовка");
        add(ModItems.WARHEAD_VOLCANO.get(), "Тектоническая боеголовка");
        add("item.hbm_m.missile_nuclear_cluster", "Кассетная ядерная ракета");
        add("item.hbm_m.missile_volcano", "Ракета Volcano");
        add("item.hbm_m.missile_doomsday", "Ракета Doomsday");
        add("item.hbm_m.missile_doomsday_rusted", "Ржавая ракета Doomsday");
        add("item.hbm_m.missile.tier.tier0", "Ракета: уровень 0");
        add("item.hbm_m.missile.tier.tier1", "Ракета: уровень 1");
        add("item.hbm_m.missile.tier.tier2", "Ракета: уровень 2");
        add("item.hbm_m.missile.tier.tier3", "Ракета: уровень 3");
        add("item.hbm_m.missile.tier.tier4", "Ракета: уровень 4");
        add("item.hbm_m.missile.desc.notLaunchable", "Нельзя запустить с пусковой площадки");
        add("item.hbm_m.missile.desc.fuel", "Топливо");
        add("item.hbm_m.missile.desc.fuelCapacity", "Запас топлива");
        add("item.hbm_m.missile.fuel.solid.prefueled", "Твёрдое топливо (заправлена)");
        add("item.hbm_m.missile.fuel.ethanol_peroxide", "Этанол + пероксид");
        add("item.hbm_m.missile.fuel.kerosene_peroxide", "Керосин + пероксид");
        add("item.hbm_m.missile.fuel.kerosene_loxy", "Керосин + жидкий кислород");
        add("item.hbm_m.missile.fuel.jetfuel_loxy", "Реактивное топливо + жидкий кислород");
        
        add("gui.hbm_m.energy", "Энергия: %s/%s HE");
        add("gui.hbm_m.burn_time", "Время горения: %s%%");
        add("container.hbm_m.gas_centrifuge", "Газовая центрифуга");
        // GUI titles that had no entry at all: the screens showed the raw key.
        add("container.frackingTower", "Фрекинговая вышка");
        add("container.hbm_m.ashpit", "Зольник");
        add("container.hbm_m.barrel", "Бочка");
        add("container.hbm_m.coker", "Коксователь");
        add("container.hbm_m.condenser_powered", "Электрический конденсатор");
        add("container.hbm_m.conveyor_press", "Конвейерный пресс");
        add("container.hbm_m.electric_furnace", "Электропечь");
        add("container.hbm_m.furnace_brick", "Кирпичная печь");
        add("container.hbm_m.machine_large_turbine", "Промышленная паровая турбина");
        add("container.hbm_m.machine_satlinker", "Менеджер ID спутников");
        add("container.hbm_m.missile_assembly", "Ракетосборочная станция");
        add("container.hbm_m.mixer", "Промышленный миксер");
        add("container.hbm_m.pyrooven", "Пиролизная печь");
        add("container.hbm_m.radgen", "Радиационный двигатель");
        add("container.hbm_m.reactor_research", "Исследовательский реактор");
        add("container.hbm_m.refinery", "Нефтеперерабатывающий завод");
        add("container.hbm_m.solidifier", "Затвердитель");
        add("container.hbm_m.soyuz_launcher", "Стартовая платформа \"Союза\"");
        add("container.hbm_m.turbinegas", "Газовая турбина");
        add("gui.hbm_m.assembler_recipe_selector", "Выбор рецепта");
        add("gui.hbm_m.fluid_identifier", "Идентификатор жидкости");
        add("jei.hbm_m.crucible_smelting", "Плавка в тигле");
        add("jei.hbm_m.cyclotron", "Циклотрон");
        add("jei.hbm_m.solidifier", "Промышленный отвердитель");
        add("container.hbm_m.book", "Книга Вагонов");
        add("container.hbm_m.book.extended_crafting", "Расширенный крафт на 4 слота");
        add("container.hbm_m.book.standard_inventory", "Обычный инвентарь");
        add(ModItems.BOOK_OF_.get(), "Книга Вагонов");
        add("item.hbm_m.book_of_.desc", "Издание 4, страницы с золотым обрезом");
        add("desc.gui.gasCent.enrichment", "Обогащение");
        add("desc.gui.gasCent.output", "Выход");
        add("pseudofluid.hbm_m.none", "Нет");
        add("pseudofluid.hbm_m.nuf6", "UF6 (природный)");
        add("pseudofluid.hbm_m.leuf6", "UF6 (низкообогащённый)");
        add("pseudofluid.hbm_m.meuf6", "UF6 (среднеобогащённый)");
        add("pseudofluid.hbm_m.heuf6", "UF6 (высокообогащённый)");
        add("pseudofluid.hbm_m.pf6", "PuF6 (обогащённый)");
        add("pseudofluid.hbm_m.mud", "Отходы WATZ");
        add("pseudofluid.hbm_m.mud_heavy", "Отходы WATZ (концентрат)");
        add("jei.hbm_m.gas_centrifuge.info", "Требуется %s центрифуг(и)");
        add("jei.hbm_m.gas_centrifuge.info_high_speed", "Требуется %s центрифуг(и) (ускоренная)");
        add("tooltip.hbm_m.satchip.freq", "Частота: %s");
        add("message.hbm_m.satchip.freq_set", "Частота установлена: %s");
        add("jei.hbm_m.crucible_alloying", "Сплавы в тигле");
        add("jei.hbm_m.crucible_casting", "Литьё в тигле");
        // gas_centrifuge.info / info_high_speed уже добавлены выше — дубль удалён
        add("gui.launchPad.notReady", "Не готова");
        add("gui.launchPad.loading", "Загрузка...");
        add("gui.launchPad.ready", "Готова");
        add("container.launchPad", "Пусковая площадка");
        add("container.launchPadLarge", "Большая пусковая площадка");
        add("container.launchPadRusted", "Ржавая пусковая площадка");
        add("container.hbm_m.shredder", "Измельчитель");
        add("gui.hbm_m.shredder.blade_warning.title", "Нет лезвий!");
        add("gui.hbm_m.shredder.blade_warning.desc", "Установите или отремонтируйте лезвия шреддера.");
        // БРОНЯ
        add("item.hbm_m.alloy_helmet", "Шлем из продвинутого сплава");
        add("item.hbm_m.alloy_chestplate", "Нагрудник из продвинутого сплава");
        add("item.hbm_m.alloy_leggings", "Поножи из продвинутого сплава");
        add("item.hbm_m.alloy_boots", "Ботинки из продвинутого сплава");

        add("item.hbm_m.cobalt_helmet", "Кобальтовый шлем");
        add("item.hbm_m.cobalt_chestplate", "Кобальтовый нагрудник");
        add("item.hbm_m.cobalt_leggings", "Кобальтовые поножи");
        add("item.hbm_m.cobalt_boots", "Кобальтовые ботинки");

        add("item.hbm_m.titanium_helmet", "Титановый шлем");
        add("item.hbm_m.titanium_chestplate", "Титановый нагрудник");
        add("item.hbm_m.titanium_leggings", "Титановые поножи");
        add("item.hbm_m.titanium_boots", "Титановые ботинки");

        add("item.hbm_m.security_helmet", "Шлем охранника");
        add("item.hbm_m.security_chestplate", "Нагрудник охранника");
        add("item.hbm_m.security_leggings", "Поножи охранника");
        add("item.hbm_m.security_boots", "Ботинки охранника");

        add("item.hbm_m.steel_helmet", "Стальной шлем");
        add("item.hbm_m.steel_chestplate", "Стальной нагрудник");
        add("item.hbm_m.steel_leggings", "Стальные поножи");
        add("item.hbm_m.steel_boots", "Стальные ботинки");

        add("item.hbm_m.asbestos_helmet", "Огнезащитный шлем");
        add("item.hbm_m.asbestos_chestplate", "Огнезащитный нагрудник");
        add("item.hbm_m.asbestos_leggings", "Огнезащитные поножи");
        add("item.hbm_m.asbestos_boots", "Огнезащитные ботинки");

        add("item.hbm_m.hazmat_helmet", "Защитный шлем");
        add("item.hbm_m.hazmat_chestplate", "Защитный нагрудник");
        add("item.hbm_m.hazmat_leggings", "Защитные поножи");
        add("item.hbm_m.hazmat_boots", "Защитные ботинки");

        add("item.hbm_m.liquidator_helmet", "Шлем костюма Ликвидатора");
        add("item.hbm_m.liquidator_chestplate", "Нагрудник костюма Ликвидатора");
        add("item.hbm_m.liquidator_leggings", "Поножи костюма Ликвидатора");
        add("item.hbm_m.liquidator_boots", "Ботинки костюма Ликвидатора");

        add("item.hbm_m.paa_helmet", "Боевой защитный шлем PaA");
        add("item.hbm_m.paa_chestplate", "Защищающая нагрудная пластина из PaA");
        add("item.hbm_m.paa_leggings", "Укреплённые поножи из PaA");
        add("item.hbm_m.paa_boots", "''Старые добрые ботинки'' из PaA");

        add("item.hbm_m.starmetal_helmet", "Шлем из звёздного металла");
        add("item.hbm_m.starmetal_chestplate", "Нагрудник из звёздного металла");
        add("item.hbm_m.starmetal_leggings", "Поножи из звёздного металла");
        add("item.hbm_m.starmetal_boots", "Ботинки из звёздного металла");

        add(ModItems.T51_HELMET.get(), "Шлем силовой брони T-51b");
        add(ModItems.T51_CHESTPLATE.get(), "Нагрудник силовой брони T-51b");
        add(ModItems.T51_LEGGINGS.get(), "Поножи силовой брони T-51b");
        add(ModItems.T51_BOOTS.get(), "Ботинки силовой брони T-51b");

        add(ModItems.AJR_HELMET.get(), "Шлем Стальных Рейнджеров");
        add(ModItems.AJR_CHESTPLATE.get(), "Нагрудник Стальных Рейнджеров");
        add(ModItems.AJR_LEGGINGS.get(), "Поножи Стальных Рейнджеров");
        add(ModItems.AJR_BOOTS.get(), "Ботинки Стальных Рейнджеров");

        add(ModItems.BISMUTH_HELMET.get(), "Висмутовый шлем силовой брони");
        add(ModItems.BISMUTH_CHESTPLATE.get(), "Висмутовый нагрудник силовой брони");
        add(ModItems.BISMUTH_LEGGINGS.get(), "Висмутовые поножи силовой брони");
        add(ModItems.BISMUTH_BOOTS.get(), "Висмутовые ботинки силовой брони");

        add(ModItems.AJRO_HELMET.get(), "Шлем силовой брони AJR");
        add(ModItems.AJRO_CHESTPLATE.get(), "Нагрудник силовой брони AJR");
        add(ModItems.AJRO_LEGGINGS.get(), "Поножи силовой брони AJR");
        add(ModItems.AJRO_BOOTS.get(), "Ботинки силовой брони AJR");

        add(ModItems.DNT_HELMET.get(), "Шлем DNT-Нанокостюма");
        add(ModItems.DNT_CHESTPLATE.get(), "Нагрудник DNT-Нанокостюма");
        add(ModItems.DNT_LEGGINGS.get(), "Поножи DNT-Нанокостюма");
        add(ModItems.DNT_BOOTS.get(), "Ботинки DNT-Нанокостюма");

        add("item.hbm_m.geiger_counter", "Счетчик Гейгера");
        add("item.hbm_m.dosimeter", "Дозиметр");
        add(ModItems.DIGAMMA_DIAGNOSTIC.get(), "Диагностика Диггама");
        add(ModItems.MUSIC_DISC_GLASS.get(), "Стеклянная пластинка");
        add("item.hbm_m.music_disc_glass.desc", "Увертюра 1812 года");
        add("item.hbm_m.battery_creative", "Бесконечная батарейка");
        add("tooltip.hbm_m.creative_battery_desc","Предоставляет бесконечное количество энергии");
        add("tooltip.hbm_m.creative_battery_flavor","Бесконечность - не предел!!");
        add(ModItems.COIL_TUNGSTEN.get(), "Нагревательный элемент");
        // ПРЕДМЕТЫ
        add(ModItems.BATTERY_POTATO.get(), "Картофельная батарейка");
        add(ModItems.BATTERY.get(), "Батарейка");
        add(ModItems.BATTERY_RED_CELL.get(), "Красная энергоячейка");
        add(ModItems.BATTERY_RED_CELL_6.get(), "Красная энергоячейка x6");
        add(ModItems.BATTERY_RED_CELL_24.get(), "Красная энергоячейка x24");

        // Большие батареи-паки (бэкпорт оригинала)
        add(ModItems.BATTERY_PACK_BATTERY_REDSTONE.get(), "Редстоуновый аккумулятор");
        add(ModItems.BATTERY_PACK_BATTERY_LEAD.get(), "Свинцово-серный аккумулятор");
        add(ModItems.BATTERY_PACK_BATTERY_LITHIUM.get(), "Литий-ионный аккумулятор");
        add(ModItems.BATTERY_PACK_BATTERY_SODIUM.get(), "Натриево-железный аккумулятор");
        add(ModItems.BATTERY_PACK_BATTERY_SCHRABIDIUM.get(), "Шрабидиевый аккумулятор");
        add(ModItems.BATTERY_PACK_BATTERY_QUANTUM.get(), "Квантовый аккумулятор");
        add(ModItems.BATTERY_PACK_CAPACITOR_COPPER.get(), "Медный конденсатор");
        add(ModItems.BATTERY_PACK_CAPACITOR_GOLD.get(), "Золотой конденсатор");
        add(ModItems.BATTERY_PACK_CAPACITOR_NIOBIUM.get(), "Ниобиевый конденсатор");
        add(ModItems.BATTERY_PACK_CAPACITOR_TANTALUM.get(), "Танталовый конденсатор");
        add(ModItems.BATTERY_PACK_CAPACITOR_BISMUTH.get(), "Висмутовый конденсатор");
        add(ModItems.BATTERY_PACK_CAPACITOR_SPARK.get(), "Спарк-конденсатор");
        add("tooltip.hbm_m.battery_pack.time_for_full_charge", "Время полной зарядки: %s мин");
        add("tooltip.hbm_m.battery_pack.charge_lasts_for", "Заряда хватит на: %s мин");
        add(ModItems.BATTERY_ADVANCED.get(), "Продвинутая батарея");
        add(ModItems.BATTERY_ADVANCED_CELL.get(), "Продвинутая энергоячейка");
        add(ModItems.BATTERY_ADVANCED_CELL_4.get(), "Продвинутая энергоячейка x4");
        add(ModItems.BATTERY_ADVANCED_CELL_12.get(), "Продвинутая энергоячейка x12");
        add(ModItems.BATTERY_LITHIUM.get(), "Литиевая батарея");
        add(ModItems.BATTERY_LITHIUM_CELL.get(), "Литиевая энергоячейка");
        add(ModItems.BATTERY_LITHIUM_CELL_3.get(), "Литиевая энергоячейка x3");
        add(ModItems.BATTERY_LITHIUM_CELL_6.get(), "Литиевая энергоячейка x6");
        add(ModItems.BATTERY_SCHRABIDIUM_CELL.get(), "Шрабидиевая энергоячейка");
        add(ModItems.BATTERY_SCHRABIDIUM_CELL_2.get(), "Шрабидиевая энергоячейка x2");
        add(ModItems.BATTERY_SCHRABIDIUM_CELL_4.get(), "Шрабидиевая энергоячейка x4");
        add(ModItems.BATTERY_SPARK.get(), "Спарк батарея");
        add(ModItems.BATTERY_TRIXITE.get(), "Нефритовый стержень спарк батарей оригинал");
        add(ModItems.BATTERY_SPARK_CELL_6.get(), "Спарк энергоячейка");
        add(ModItems.BATTERY_SPARK_CELL_25.get(), "Спарк магический аккумулятор");
        add(ModItems.BATTERY_SPARK_CELL_100.get(), "Спарк магический массив хранения энергии");
        add(ModItems.BATTERY_SPARK_CELL_1000.get(), "Спарк магическая масс-энергитическая пустота");
        add(ModItems.BATTERY_SPARK_CELL_2500.get(), "Спарк магическое море Дирака");
        add(ModItems.BATTERY_SPARK_CELL_10000.get(), "Устойчивый пространственно-временной спарк кристалл");
        add(ModItems.BATTERY_SPARK_CELL_POWER.get(), "Абсурдный физический спарк блок накопления энергии");

        // Ориг. wire_fine meta31 (MAT_MINGRADE, ru "Красная медь").
        add(ModMaterialItems.item(ModMaterials.RED_COPPER, MaterialShape.WIRE), "Провод (Красная медь)");
        add(ModMaterialItems.item(ModMaterials.RED_COPPER, MaterialShape.WIRE_DENSE), "Плотный провод (Красная медь)");
        add(ModMaterialItems.item(ModMaterials.COPPER, MaterialShape.WIRE), "Медный провод");
        add(ModMaterialItems.item(ModMaterials.ALUMINIUM, MaterialShape.WIRE), "Алюминиевый провод");
        add(ModMaterialItems.item(ModMaterials.GOLD, MaterialShape.WIRE), "Золотой провод");
        add(ModMaterialItems.item(ModMaterials.TUNGSTEN, MaterialShape.WIRE), "Вольфрамовый провод");
        add(ModMaterialItems.item(ModMaterials.MAGNETIZED_TUNGSTEN, MaterialShape.WIRE), "Провод из намагниченного вольфрама");
        add(ModItems.WIRE_FINE.get(), "Железный провод");
        add(ModMaterialItems.item(ModMaterials.CARBON, MaterialShape.WIRE), "Провод (Углерод)");
        add(ModMaterialItems.item(ModMaterials.SCHRABIDIUM, MaterialShape.WIRE), "Шрабидиевый провод");
        add(ModMaterialItems.item(ModMaterials.ADVANCED_ALLOY, MaterialShape.WIRE), "Провод из продвинутого сплава");
        // Дозарегистрированные провода (ориг. wire_fine, 4545: PB/ZR)
        add(ModMaterialItems.item(ModMaterials.LEAD, MaterialShape.WIRE), "Свинцовый провод");
        add(ModMaterialItems.item(ModMaterials.ZIRCONIUM, MaterialShape.WIRE), "Циркониевый провод");
        // Дозарегистрированные плотные провода (ориг. wire_dense, 4546)
        add(ModMaterialItems.item(ModMaterials.SCHRABIDATE, MaterialShape.WIRE_DENSE), "Плотный шрабидатовый провод");
        add(ModMaterialItems.item(ModMaterials.TUNGSTEN, MaterialShape.WIRE_DENSE), "Плотный вольфрамовый провод");
        add(ModMaterialItems.item(ModMaterials.NEODYMIUM, MaterialShape.WIRE_DENSE), "Плотный неодимовый провод");
        add(ModMaterialItems.item(ModMaterials.NIOBIUM, MaterialShape.WIRE_DENSE), "Плотный ниобиевый провод");
        add(ModMaterialItems.item(ModMaterials.STAR_METAL, MaterialShape.WIRE_DENSE), "Плотный провод из звёздного металла");
        add(ModMaterialItems.item(ModMaterials.BSCCO, MaterialShape.WIRE_DENSE), "Плотный BSCCO-провод");
        add(ModMaterialItems.item(ModMaterials.MAGNETIZED_TUNGSTEN, MaterialShape.WIRE_DENSE), "Плотный провод из намагниченного вольфрама");
        add(ModMaterialItems.item(ModMaterials.DNT, MaterialShape.WIRE_DENSE), "Плотный провод (Динейтроний)"); // hbmmat.dineutronium
        // Дозарегистрированные плотные провода (формат ориг. item.wire_dense.name = "Плотный провод (%s)")
        add(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.WIRE_DENSE), "Плотный стальной провод");
        add(ModMaterialItems.item(ModMaterials.ADVANCED_ALLOY, MaterialShape.WIRE_DENSE), "Плотный провод из продвинутого сплава");
        add(ModMaterialItems.item(ModMaterials.SCHRABIDIUM, MaterialShape.WIRE_DENSE), "Плотный шрабидиевый провод");
        add(ModMaterialItems.item(ModMaterials.SATURNITE, MaterialShape.WIRE_DENSE), "Плотный сатурнитовый провод");
        add(ModMaterialItems.item(ModMaterials.LEAD, MaterialShape.WIRE_DENSE), "Плотный свинцовый провод");
        add(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.WIRE_DENSE), "Плотный титановый провод");
        add(ModMaterialItems.item(ModMaterials.COMBINE_STEEL, MaterialShape.WIRE_DENSE), "Плотный провод из Стали Альянса");
        add(ModMaterialItems.item(ModMaterials.IRON, MaterialShape.WIRE_DENSE), "Плотный железный провод");
        add(ModMaterialItems.item(ModMaterials.GOLD, MaterialShape.WIRE_DENSE), "Плотный золотой провод");
        add(ModMaterialItems.item(ModMaterials.COPPER, MaterialShape.WIRE_DENSE), "Плотный медный провод");
        add(ModMaterialItems.item(ModMaterials.ALUMINIUM, MaterialShape.WIRE_DENSE), "Плотный алюминиевый провод");
        add(ModMaterialItems.item(ModMaterials.DEMOMAT, MaterialShape.WIRE_DENSE), "Плотный провод (Кастомный металл демо)");
        // Стальной провод (ориг. wire_fine, 4545/30 MAT_STEEL; формат ориг. "Провод (%s)")
        add(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.WIRE), "Провод (Сталь)");
        // Провода без аналога в оригинале (используются в recipes Arc Welder).
        add(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.WIRE), "Провод (Титан)");
        add(ModMaterialItems.item(ModMaterials.SATURNITE, MaterialShape.WIRE), "Провод (Сатурнит)");
        add(ModMaterialItems.item(ModMaterials.COMBINE_STEEL, MaterialShape.WIRE), "Провод (Сталь Альянса)");
        add(ModMaterialItems.item(ModMaterials.IRON, MaterialShape.WIRE), "Провод (Железо)");
        // Дозарегистрированные литые пластины (ориг. plate_cast, 4531; формат ориг. "Литая пластина (%s)")
        add(ModMaterialItems.item(ModMaterials.SCHRABIDATE, MaterialShape.PLATE_CAST), "Шрабидатовая литая пластина");
        add(ModMaterialItems.item(ModMaterials.LEAD, MaterialShape.PLATE_CAST), "Свинцовая литая пластина");
        add(ModMaterialItems.item(ModMaterials.FERROURANIUM, MaterialShape.PLATE_CAST), "Ферроурановая литая пластина");
        add(ModMaterialItems.item(ModMaterials.WEAPONSTEEL, MaterialShape.PLATE_CAST), "Литая пластина из боевой стали");
        add(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE_CAST), "Литая пластина (Сталь)");
        add(ModMaterialItems.item(ModMaterials.SCHRABIDIUM, MaterialShape.PLATE_CAST), "Литая пластина (Шрабидий)");
        add(ModMaterialItems.item(ModMaterials.SATURNITE, MaterialShape.PLATE_CAST), "Литая пластина (Сатурнит)");
        add(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.PLATE_CAST), "Литая пластина (Титан)");
        add(ModMaterialItems.item(ModMaterials.TUNGSTEN, MaterialShape.PLATE_CAST), "Литая пластина (Вольфрам)");
        add(ModMaterialItems.item(ModMaterials.DESH, MaterialShape.PLATE_CAST), "Литая пластина (Деш)");
        add(ModMaterialItems.item(ModMaterials.DURA_STEEL, MaterialShape.PLATE_CAST), "Литая пластина (Быстрорежущая сталь)");
        add(ModMaterialItems.item(ModMaterials.ZIRCONIUM, MaterialShape.PLATE_CAST), "Литая пластина (Цирконий)");
        add(ModMaterialItems.item(ModMaterials.OSMIRIDIUM, MaterialShape.PLATE_CAST), "Литая пластина (Осмиридий)");
        add(ModMaterialItems.item(ModMaterials.TCALLOY, MaterialShape.PLATE_CAST), "Литая пластина (Технециевая сталь)");
        add(ModMaterialItems.item(ModMaterials.CDALLOY, MaterialShape.PLATE_CAST), "Литая пластина (Кадмиевая сталь)");
        add(ModMaterialItems.item(ModMaterials.IRON, MaterialShape.PLATE_CAST), "Литая пластина (Железо)");
        add(ModMaterialItems.item(ModMaterials.GOLD, MaterialShape.PLATE_CAST), "Литая пластина (Золото)");
        add(ModMaterialItems.item(ModMaterials.COPPER, MaterialShape.PLATE_CAST), "Литая пластина (Медь)");
        add(ModMaterialItems.item(ModMaterials.ALUMINIUM, MaterialShape.PLATE_CAST), "Литая пластина (Алюминий)");
        add(ModMaterialItems.item(ModMaterials.CMB, MaterialShape.PLATE_CAST), "Литая пластина (Сталь Альянса)");
        add(ModMaterialItems.item(ModMaterials.ABRONZE, MaterialShape.PLATE_CAST), "Литая пластина (Мышьяковая бронза)");
        add(ModMaterialItems.item(ModMaterials.BBRONZE, MaterialShape.PLATE_CAST), "Литая пластина (Висмутовая бронза)");
        add(ModMaterialItems.item(ModMaterials.STAR_METAL, MaterialShape.PLATE_CAST), "Литая пластина (Звёздный металл)");
        add(ModMaterialItems.item(ModMaterials.ALLOY, MaterialShape.PLATE_CAST), "Литая пластина (Продвинутый сплав)");
        add(ModMaterialItems.item(ModMaterials.DEMOMAT, MaterialShape.PLATE_CAST), "Литая пластина (Кастомный металл демо)");
        // Сварные пластины (ориг. plate_welded, 4532; формат ориг. "Сваренная пластина (%s)")
        add(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE_WELDED), "Сваренная пластина (Сталь)");
        add(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.PLATE_WELDED), "Сваренная пластина (Титан)");
        add(ModMaterialItems.item(ModMaterials.TUNGSTEN, MaterialShape.PLATE_WELDED), "Сваренная пластина (Вольфрам)");
        add(ModMaterialItems.item(ModMaterials.ZIRCONIUM, MaterialShape.PLATE_WELDED), "Сваренная пластина (Цирконий)");
        add(ModMaterialItems.item(ModMaterials.OSMIRIDIUM, MaterialShape.PLATE_WELDED), "Сваренная пластина (Осмиридий)");
        add(ModMaterialItems.item(ModMaterials.TCALLOY, MaterialShape.PLATE_WELDED), "Сваренная пластина (Технециевая сталь)");
        add(ModMaterialItems.item(ModMaterials.CDALLOY, MaterialShape.PLATE_WELDED), "Сваренная пластина (Кадмиевая сталь)");
        add(ModMaterialItems.item(ModMaterials.IRON, MaterialShape.PLATE_WELDED), "Сваренная пластина (Железо)");
        add(ModMaterialItems.item(ModMaterials.COPPER, MaterialShape.PLATE_WELDED), "Сваренная пластина (Медь)");
        add(ModMaterialItems.item(ModMaterials.ALUMINIUM, MaterialShape.PLATE_WELDED), "Сваренная пластина (Алюминий)");
        add(ModMaterialItems.item(ModMaterials.CMB, MaterialShape.PLATE_WELDED), "Сваренная пластина (Сталь Альянса)");
        add(ModMaterialItems.item(ModMaterials.DEMOMAT, MaterialShape.PLATE_WELDED), "Сваренная пластина (Кастомный металл демо)");

        add(ModItems.BATTERY_SCHRABIDIUM.get(), "Шрабидиевая батарейка");

        add(ModItems.STAMP_STONE_FLAT.get(), "Плоский каменный штамп");
        add(ModItems.STAMP_STONE_PLATE.get(), "Каменный штамп пластины");
        add(ModItems.STAMP_STONE_WIRE.get(), "Каменный штамп провода");
        add(ModItems.STAMP_STONE_CIRCUIT.get(), "Каменный штамп чипа");
        add(ModItems.STAMP_IRON_FLAT.get(), "Плоский железный штамп");
        add(ModItems.STAMP_IRON_PLATE.get(), "Железный штамп пластины");
        add(ModItems.STAMP_IRON_WIRE.get(), "Железный штамп провода");
        add(ModItems.STAMP_IRON_CIRCUIT.get(), "Железный штамп чипа");
        add(ModItems.STAMP_STEEL_FLAT.get(), "Плоский стальной штамп");
        add(ModItems.STAMP_STEEL_PLATE.get(), "Стальной штамп пластины");
        add(ModItems.STAMP_STEEL_WIRE.get(), "Стальной штамп провода");
        add(ModItems.STAMP_STEEL_CIRCUIT.get(), "Стальной штамп чипа");
        add(ModItems.STAMP_TITANIUM_FLAT.get(), "Плоский титановый штамп");
        add(ModItems.STAMP_TITANIUM_PLATE.get(), "Титановый штамп пластины");
        add(ModItems.STAMP_TITANIUM_WIRE.get(), "Титановый штамп провода");
        add(ModItems.STAMP_TITANIUM_CIRCUIT.get(), "Титановый штамп чипа");
        add(ModItems.STAMP_OBSIDIAN_FLAT.get(), "Плоский обсидиановый штамп");
        add(ModItems.STAMP_OBSIDIAN_PLATE.get(), "Обсидиановый штамп пластины");
        add(ModItems.STAMP_OBSIDIAN_WIRE.get(), "Обсидиановый штамп провода");
        add(ModItems.STAMP_OBSIDIAN_CIRCUIT.get(), "Обсидиановый штамп чипа");
        add(ModItems.STAMP_DESH_FLAT.get(), "Плоский деш штамп");
        add(ModItems.STAMP_DESH_PLATE.get(), "Деш штамп пластины");
        add(ModItems.STAMP_DESH_WIRE.get(), "Деш штамп провода");
        add(ModItems.STAMP_DESH_CIRCUIT.get(), "Деш штамп чипа");
        add(ModItems.STAMP_DESH_9.get(), "Деш штамп 9мм");
        add(ModItems.STAMP_DESH_44.get(), "Деш штамп .44 Magnum");
        add(ModItems.STAMP_DESH_50.get(), "Деш штамп .50 BMG");
        add(ModItems.STAMP_DESH_357.get(), "Деш штамп .357 Magnum");
        add(ModItems.STAMP_IRON_357.get(), "Железный штамп .357 Magnum");
        add(ModItems.STAMP_IRON_44.get(), "Железный штамп .44 Magnum");
        add(ModItems.STAMP_IRON_50.get(), "Железный штамп .50 BMG");
        add(ModItems.STAMP_IRON_9.get(), "Железный штамп 9мм");
        add(ModItems.HEART_PIECE.get(), "Частичка сердца");
        add(ModItems.HEART_CONTAINER.get(), "Контейнер для сердца");
        add(ModItems.HEART_BOOSTER.get(), "Усилитель сердца");
        add(ModItems.HEART_FAB.get(), "Фаб-сердце");
        add(ModItems.BLACK_DIAMOND.get(), "Черный алмаз");
        add(ModBlocks.SMOKE_BOMB.get(), "Семтекс");
        add(ModItems.TEMPLATE_FOLDER.get(), "Папка шаблонов машин");
        add(ModItems.ASSEMBLY_TEMPLATE.get(), "Шаблон сборочной машины: %s");
        add("tooltip.hbm_m.template_broken", "Шаблон сломан!");
        add("tooltip.hbm_m.created_with_template_folder", "Создано с помощью Папки шаблонов машин");
        add("tooltip.hbm_m.output", "Выход: ");
        add("tooltip.hbm_m.input", "Вход: ");
        add("tooltip.hbm_m.production_time", "Время производства: ");
        add("tooltip.hbm_m.seconds", "секунд");
        add("tooltip.hbm_m.energy_consumption", "Потребление энергии:");
        add("tooltip.hbm_m.tags", "Теги (OreDict):");
        add("item.hbm_m.template_folder.desc", "Шаблоны машин: Бумага + Краситель$Идентификатор: Железная пластина + Краситель$Штамп для пресса: Плоский штамп$Трек сирены: Изолятор + Стальная пластина");
        add("desc.gui.template", "Вставьте сборочный шаблон");
        add("desc.gui.assembler.warning", "Некорректный шаблон!");
        add("desc.gui.upgrade", "Улучшения");
        add("desc.gui.upgrade.speed", "Скорость: -25% времени за уровень");
        add("desc.gui.upgrade.power", "Мощность: -25% потребления за уровень");
        add("desc.gui.upgrade.effectiveness", "Эффективность: шанс бесплатного крафта");
        add("desc.gui.upgrade.afterburner", "Форсаж: дополнительные эффекты");
        add("desc.gui.upgrade.overdrive", "Овердрайв: x2 циклов за тик за уровень");

        // Upgrade items
        add("item.hbm_m.upgrade_speed_1", "Апгрейд скорости Mk.I");
        add("item.hbm_m.upgrade_speed_2", "Апгрейд скорости Mk.II");
        add("item.hbm_m.upgrade_speed_3", "Апгрейд скорости Mk.III");
        add("item.hbm_m.upgrade_effect_1", "Апгрейд эффективности Mk.I");
        add("item.hbm_m.upgrade_effect_2", "Апгрейд эффективности Mk.II");
        add("item.hbm_m.upgrade_effect_3", "Апгрейд эффективности Mk.III");
        add("item.hbm_m.upgrade_power_1", "Апгрейд мощности Mk.I");
        add("item.hbm_m.upgrade_power_2", "Апгрейд мощности Mk.II");
        add("item.hbm_m.upgrade_power_3", "Апгрейд мощности Mk.III");
        add("item.hbm_m.upgrade_fortune_1", "Апгрейд удачи Mk.I");
        add("item.hbm_m.upgrade_fortune_2", "Апгрейд удачи Mk.II");
        add("item.hbm_m.upgrade_fortune_3", "Апгрейд удачи Mk.III");
        add("item.hbm_m.upgrade_afterburn_1", "Апгрейд форсажа Mk.I");
        add("item.hbm_m.upgrade_afterburn_2", "Апгрейд форсажа Mk.II");
        add("item.hbm_m.upgrade_afterburn_3", "Апгрейд форсажа Mk.III");
        add("item.hbm_m.upgrade_overdrive_1", "Апгрейд овердрайва Mk.I");
        add("item.hbm_m.upgrade_overdrive_2", "Апгрейд овердрайва Mk.II");
        add("item.hbm_m.upgrade_overdrive_3", "Апгрейд овердрайва Mk.III");

        // Upgrade tooltips
        add("tooltip.hbm_m.upgrade.type.speed", "Скорость: ускоряет работу, увеличивает потребление");
        add("tooltip.hbm_m.upgrade.type.effect", "Эффективность: увеличивает радиус/эффект");
        add("tooltip.hbm_m.upgrade.type.power", "Мощность: снижает потребление энергии");
        add("tooltip.hbm_m.upgrade.type.fortune", "Удача: увеличивает выход продукции");
        add("tooltip.hbm_m.upgrade.type.afterburn", "Форсаж: добавляет дополнительные эффекты");
        add("tooltip.hbm_m.upgrade.type.overdrive", "Овердрайв: экстремальное ускорение");
        add("tooltip.hbm_m.upgrade.tier", "Уровень: %d");

        // === ИНСТРУМЕНТЫ И УСТРОЙСТВА ===
        add("tooltip.hbm_m.gigadet.line1", "Был создан по приколу");
        add("tooltip.hbm_m.nuclear_charge.line1", "Ядерное оружие высокой мощности!");
        add("tooltip.hbm_m.nuclear_charge.line2", "На данный момент, это самый");
        add("tooltip.hbm_m.nuclear_charge.line3", "разрушительный блок в нашем моде");
        add("tooltip.hbm_m.nuclear_charge.line4", "Если кратер загрузился некорректно");
        add("tooltip.hbm_m.nuclear_charge.line5", "или без биомов, то перезапустите мир");

        add("tooltip.hbm_m.detminer.line1", "Не наносит урон сущностям и игрокам");
        add("tooltip.hbm_m.detminer.line4", "Позволяет добывать глубинные руды и камень");

        add("tooltip.hbm_m.dudnuke.line1", "Ядерное оружие высокой мощности!");
        add("tooltip.hbm_m.dudnuke.line4", "Если кратер загрузился некорректно");
        add("tooltip.hbm_m.dudnuke.line5", "или без биомов, то перезапустите мир");
        add("tooltip.hbm_m.dudnuke.line6", "Может быть обезврежена");

        add("tooltip.hbm_m.dudsalted.line1", "Ядерное оружие высокой мощности!");
        add("tooltip.hbm_m.dudsalted.line4", "Если кратер загрузился некорректно");
        add("tooltip.hbm_m.dudsalted.line5", "или без биомов, то перезапустите мир");
        add("tooltip.hbm_m.dudsalted.line6", "Может быть обезврежена");

        add("tooltip.hbm_m.dudfugas.line1", "Фугасная бомба высокой мощности!");
        add("tooltip.hbm_m.dudfugas.line6", "Может быть обезврежена");

        add("tooltip.hbm_m.defuser.line1", "Устройство для обезвреживания мин и бомб");

        add("tooltip.hbm_m.crowbar.line1", "Инструмент для вскрытия контейнеров");
        add("tooltip.hbm_m.crowbar.line2", "Открывает ящики по нажатию ПКМ");

        add("tooltip.hbm_m.mine_nuke.line1", "Ядерное оружие!");
        add("tooltip.hbm_m.mine_nuke.line2", "Радиус поражения: 35 метров");
        add("tooltip.hbm_m.mine_nuke.line3", "Может быть обезврежена");

        add("tooltip.hbm_m.mine.line1", "Может быть обезврежена");
        add("tooltip.hbm_m.naval_mine.line1", "Взрывается при контакте с игроком");

        // Сигарета (порт ItemCigarette, 1.7.10)
        add("tooltip.hbm_m.cigarette.line1", "✓ Асбестовый фильтр");
        add("tooltip.hbm_m.cigarette.line2", "✓ Высокое содержание смол");
        add("tooltip.hbm_m.cigarette.line3", "✓ Табак содержит 100% полония-210");
        add("tooltip.hbm_m.cigarette.line4", "✓ Вкусно");

// ДЕТОНАТОР
        add("tooltip.hbm_m.detonator.target", "Цель: ");
        add("tooltip.hbm_m.detonator.no_target", "Нет цели");
        add("tooltip.hbm_m.detonator.right_click", "ПКМ - активировать");
        add("tooltip.hbm_m.detonator.shift_right_click", "Shift+ПКМ - установить");

// СКАНЕР КЛАСТЕРОВ
        add("tooltip.hbm_m.depth_ores_scanner.scans_chunks", "Сканирует чанки в поисках");
        add("tooltip.hbm_m.depth_ores_scanner.deep_clusters", "глубинных кластеров под игроком");
        add("tooltip.hbm_m.depth_ores_scanner.depth_warning", "Работает на глубине -30 и ниже!");
        add("tooltip.hbm_m.explosion_defense.unbreakable", "§6Взрывоустойчивость: §cНЕДОЕМИЕ§r");
        add("tooltip.hbm_m.explosion_defense.value", "§6Взрывоустойчивость: §e%s§r");

        add("tooltip.hbm_m.airstrike.common", "Вызывает авиаудар в целевую точку");
        add("tooltip.hbm_m.airstrike.normal", "Дождь из случайных гранат");
        add("tooltip.hbm_m.airstrike.heavy", "3 мощных фугасных бомбы");
        add("tooltip.hbm_m.airstrike.agent", "Химическое оружие 'Agent Orange'");
        add("tooltip.hbm_m.airstrike.nuke", "1 тактическая ядерная бомба");

        add("message.hbm_m.airstrike.not_loaded", "Целевой чанк не загружен!");
        add("message.hbm_m.airstrike.called", "Авиаудар вызван на координатах: %d, %d, %d");
        add("message.hbm_m.door_locked", "Дверь заперта");
        add("message.hbm_m.airstrike.no_target", "Нет целевого блока в видимости!");
        // DEPTH ORES SCANNER (сообщения)
        add("message.hbm_m.depth_ores_scanner.invalid_height", "Сканер работает только на высоте -30 или ниже!");
        add("message.hbm_m.depth_ores_scanner.directly_below", "Глубинный кластер прямо под нами!");
        add("message.hbm_m.depth_ores_scanner.in_chunk", "В нашем чанке обнаружен глубинный кластер!");
        add("message.hbm_m.depth_ores_scanner.adjacent_chunk", "В соседнем чанке обнаружен глубинный кластер!");
        add("message.hbm_m.depth_ores_scanner.none_found", "Не обнаружено глубинных кластеров поблизости");

// MULTI DETONATOR TOOLTIPS
        add("tooltip.hbm_m.multi_detonator.active_point", "➤ %s:");
        add("tooltip.hbm_m.multi_detonator.point_set", " %s:");
        add("tooltip.hbm_m.multi_detonator.coordinates", "   %d, %d, %d");
        add("tooltip.hbm_m.multi_detonator.point_empty", "○ Точка %d:");
        add("tooltip.hbm_m.multi_detonator.not_set", "   Не установлена");
        add("tooltip.hbm_m.multi_detonator.key_r", "R - открыть меню");
        add("tooltip.hbm_m.multi_detonator.shift_rmb", "Shift+ПКМ - сохранить в активную точку");
        add("tooltip.hbm_m.multi_detonator.shift_air_clear", "Shift+ПКМ в воздухе - очистить позиции");
        add("tooltip.hbm_m.multi_detonator.rmb_activate", "ПКМ - активировать активную точку");

// MULTI DETONATOR MESSAGES
        add("bomb.detonated", "Успешно взорвано!");
        add("bomb.incompatible", "Устройство не может быть активировано!");
        add("bomb.launched", "Успешно запущено!");
        add("bomb.missingComponent", "Отсутствует компонент!");
        add("bomb.nobomb", "Позиция не совместима или не прогружена!");
        add("bomb.triggered", "Успешно активировано!");

        add("desc.misc.posSet", "Позиция установлена!");
        add("desc.misc.noPos", "Позиция не установлена!");
        add("desc.misc.locationsCleared", "Позиции очищены!");

        add("message.hbm_m.multi_detonator.position_saved", "Позиция '%s' сохранена: %d, %d, %d");
        add("message.hbm_m.multi_detonator.no_coordinates", "Нет заданных координат!");
        add("message.hbm_m.multi_detonator.point_not_set", "Точка %d не установлена!");
        add("message.hbm_m.multi_detonator.chunk_not_loaded", "Позиция не загружена!");
        add("message.hbm_m.multi_detonator.activated", "%s активирован!");
        add("message.hbm_m.multi_detonator.activation_error", "Ошибка при активации!");
        add("message.hbm_m.multi_detonator.incompatible_block", "Блок несовместим!");
        add("message.hbm_m.multi_detonator.not_found", "Мульти-детонатор не найден!");
        add("message.hbm_m.multi_detonator.batch_success", "%s: Успешно активировано");
        add("message.hbm_m.multi_detonator.batch_failed", "%s: Активация не удалась");
        add("message.hbm_m.multi_detonator.batch_incompatible", "%s: Блок несовместим");
        add("message.hbm_m.multi_detonator.batch_error", "%s: Ошибка при активации");
        add("message.hbm_m.multi_detonator.batch_summary", "Активировано %d/%d!");

// ДЕТЕКТОР НЕФТИ (тултип)
        add("tooltip.hbm_m.oil_detector.scans_chunks", "Сканирует чанки в поисках");
        add("tooltip.hbm_m.oil_detector.oil_deposits", "нефтяных залеж под игроком");

// ДЕТЕКТОР НЕФТИ (сообщения использования)
        add("message.hbm_m.oil_detector.directly_below", "Залежи нефти прямо под нами!");
        add("message.hbm_m.oil_detector.in_chunk", "В нашем чанке обнаружена нефть!");
        add("message.hbm_m.oil_detector.adjacent_chunk", "В соседнем чанке обнаружены залежи нефти!");
        add("message.hbm_m.oil_detector.none_found", "Не обнаружено залежь нефти поблизости");

        // RANGE DETONATOR
        add("tooltip.hbm_m.range_detonator.desc", "Активирует совместимые блоки");
        add("tooltip.hbm_m.range_detonator.hint", "по лучу до 256 блоков.");
        add("message.hbm_m.range_detonator.pos_not_loaded", "Позиция несовместима или не прогружена");
        add("message.hbm_m.range_detonator.activated", "Успешно активировано");
        add("message.hbm_m.detonator.saved", "Позиция сохранена: %d, %d, %d");
        add("message.hbm_m.detonator.pos_not_compatible", "Позиция несовместима или не прогружена");
        add("message.hbm_m.detonator.activated", "Успешно активировано");

        add("tooltip.hbm_m.grenade_nuc.line1", "Ядерное оружие!");
        add("tooltip.hbm_m.grenade_nuc.line2", "Зона поражения: 25 метров");
        add("tooltip.hbm_m.grenade_nuc.line3", "Задержка: 6с");

        add("tooltip.hbm_m.grenade.common.line1", "Ручная граната");

        add("tooltip.hbm_m.grenade.smart.line2", "Детонирует при прямом попадании в сущность");
        add("tooltip.hbm_m.grenade.fire.line2", "Оставляет огонь после детонации");
        add("tooltip.hbm_m.grenade.slime.line2", "Сильно отскакивает от поверхностей");
        add("tooltip.hbm_m.grenade.standard.line2", "Слабый осколочный взрыв");
        add("tooltip.hbm_m.grenade.he.line2", "Усиленный фугасный взрыв");
        add("tooltip.hbm_m.grenade.default.line2", "Кидайте и взрывайте!");

        add("tooltip.hbm_m.grenade_if.common.line1", "IF-Граната");

        add("tooltip.hbm_m.grenade_if.he.line2", "Мощный фугасный взрыв");
        add("tooltip.hbm_m.grenade_if.slime.line2", "Сильно отскакивает от поверхностей");
        add("tooltip.hbm_m.grenade_if.fire.line2", "Оставляет огонь после детонации");
        add("tooltip.hbm_m.grenade_if.standard.line2", "Стандартный взрыв с таймером");
        add("tooltip.hbm_m.grenade_if.default.line2", "Аллах одобряет!");

        // ru_ru case
        add(ModBlocks.BARREL_IRON.get(), "Железная бочка");
        add(ModBlocks.BARREL_STEEL.get(), "Стальная бочка");
        add(ModBlocks.BARREL_TCALLOY.get(), "Бочка из технециевой стали");
        add(ModItems.ZIRCONIUM_SHARP.get(), "Осколок циркония");
        add(ModBlocks.CRATE_CONSERVE.get(), "Ящик с консервами");
        add(ModBlocks.CAGE_LAMP.get(), "Лампа в клетке");
        add(ModBlocks.FLOOD_LAMP.get(), "Прожектор");
        add(ModBlocks.B29.get(), "B-29");
        add(ModBlocks.DORNIER.get(), "Dornier");
        add(ModBlocks.FILE_CABINET.get(), "Шкафчик");
        add(ModBlocks.TAPE_RECORDER.get(), "Магнитофон");
        add(ModBlocks.CRT_BROKEN.get(), "Сломанный монитор");
        add(ModBlocks.CRT_BSOD.get(), "BSOD Монитор ");
        add(ModBlocks.CRT_CLEAN.get(), "Монитор");
        add(ModBlocks.TOASTER.get(), "Тостер");
        add(ModBlocks.STEEL_POLE.get(), "Antenna Pole"); //NEEDS TRANSLATION
        add(ModBlocks.ANTENNA_TOP.get(), "Antenna Top"); //NEEDS TRANSLATION
        add(ModBlocks.PUTER.get(), "(PC) Personal Computer"); //NEEDS TRANSLATION
        add(ModBlocks.BARREL_CORRODED.get(), "Проржавевшая бочка");
        add(ModBlocks.BARREL_LOX.get(), "Бочка с жидким кислородом");
        add(ModBlocks.BARREL_ANTIMATTER.get(), "Магнитный контейнер");
        add(ModBlocks.BARREL_PLASTIC.get(), "Безопасный бочонок™");
        add(ModBlocks.BARREL_PINK.get(), "Бочка с керосином");
        add(ModBlocks.BARREL_YELLOW.get(), "Бочка с ядерными отходами");
        add(ModBlocks.BARREL_VITRIFIED.get(), "Бочка с остеклованными ядерными отходами");
        add(ModBlocks.BARREL_TAINT.get(), "Бочка с говном");
        add(ModBlocks.TAINT.get(), "Порча");
        add("effect.hbm_m.taint", "Порча");
        add("entity.hbm_m.entity_mob_tainted_creeper", "Заражённый порчей крипер");
        add("item.hbm_m.entity_mob_tainted_creeper_spawn_egg", "Яйцо призыва заражённого крипера");
        add("entity.hbm_m.entity_mob_volatile_creeper", "Возгораемый крипер");
        add("item.hbm_m.entity_mob_volatile_creeper_spawn_egg", "Яйцо призыва возгораемого крипера");
        add("entity.hbm_m.entity_mob_phosgene_creeper", "Фосгеновый крипер");
        add("item.hbm_m.entity_mob_phosgene_creeper_spawn_egg", "Яйцо призыва фосгенового крипера");
        add("entity.hbm_m.entity_mob_gold_creeper", "Золотой крипер");
        add("item.hbm_m.entity_mob_gold_creeper_spawn_egg", "Яйцо призыва золотого крипера");
        add("entity.hbm_m.entity_mob_nuclear_creeper", "Ядерный крипер");
        add("item.hbm_m.entity_mob_nuclear_creeper_spawn_egg", "Яйцо призыва ядерного крипера");
        add("entity.hbm_m.bot_prime_body", "Сегмент BOT Prime");
        add("entity.hbm_m.bot_prime_head", "BOT Prime");
        add("entity.hbm_m.digamma_spear", "Копьё дигаммы");
        add("entity.hbm_m.maskman", "Человек в маске");
        add("entity.hbm_m.rad_beast", "РАД-зверь");
        add("entity.hbm_m.ufo", "НЛО");
        add("gui.hbm_m.jei.rbmk_disassembly", "Разборка ТВЭЛ РБМК");
        add("gui.hbm_m.jei.rbmk_outgasser", "Нейтронная активация РБМК");
        add("gui.hbm_m.jei.rbmk_waste_decay", "Распад ядерных отходов");
        add("item.hbm_m.bot_prime_spawn_egg", "Яйцо призыва BOT Prime");
        add("item.hbm_m.circuit_numitron", "Нумитронная схема");
        add("item.hbm_m.maskman_spawn_egg", "Яйцо призыва человека в маске");
        add("item.hbm_m.music_disc_ch", "Пластинка: Швейцария");
        add("item.hbm_m.music_disc_ch.desc", "Швейцарский псалом");
        add("item.hbm_m.music_disc_ch.flavour", "Great since 1291 , Motherland of the Dev FuchsDev");
        add("item.hbm_m.oil_tar_coal", "Каменноугольная смола");
        add("item.hbm_m.oil_tar_crack", "Крекинговая смола");
        add("item.hbm_m.oil_tar_crude", "Сырая нефтяная смола");
        add("item.hbm_m.oil_tar_paraffin", "Парафин");
        add("item.hbm_m.oil_tar_wax", "Хлорированный смоляной воск");
        add("item.hbm_m.oil_tar_wood", "Древесная смола");
        add("item.hbm_m.rad_beast_spawn_egg", "Яйцо призыва РАД-зверя");
        add("item.hbm_m.rocket_himars_single", "Ракета HIMARS (одиночная)");
        add("item.hbm_m.rocket_himars_single_tb", "Ракета HIMARS (одиночная термобарическая)");
        add("item.hbm_m.rocket_turret_demo", "Ракета турели (фугасная)");
        add("item.hbm_m.rocket_turret_heat", "Ракета турели (кумулятивная)");
        add("item.hbm_m.rocket_turret_inc", "Ракета турели (зажигательная)");
        add("item.hbm_m.rocket_turret_phosphorus", "Ракета турели (фосфорная)");
        add("item.hbm_m.ufo_spawn_egg", "Яйцо призыва НЛО");
        add("item.hbm_m.upgrade_5g", "Улучшение 5G");
        add("item.hbm_m.upgrade_screm", "Кричащее улучшение");
        add("rbmk.screen.temp", "Темп: %s");
        add("rbmk.screen.core", "Ядро: %s");
        add("rbmk.screen.depletion", "Истощ: %s");
        add("rbmk.screen.xenon", "Ксенон: %s");
        add("rbmk.screen.rod", "Управ: %s");
        add("rbmk.heat", "Температура компонента: %s");
        add("rbmk.rod.depletion", "Обеднение: %s");
        add("rbmk.rod.xenon", "Ксеноновое отравление: %s");
        add("rbmk.rod.coreTemp", "Температура стержня: %s");
        add("rbmk.rod.skinTemp", "Температура оболочки стержня: %s / %s");
        add("rbmk.boiler.water", "Вода: %s / %s");
        add("rbmk.boiler.steam", "Пар: %s / %s");
        add("rbmk.boiler.type", "Сжатие: %s");
        add("rbmk.control.level", "%s");
        add("rbmk.control.red", "§cКрасная группа");
        add("rbmk.control.yellow", "§eЖёлтая группа");
        add("rbmk.control.green", "§aЗелёная группа");
        add("rbmk.control.blue", "§1Синяя группа");
        add("rbmk.control.purple", "§5Фиолетовая группа");
        add("rbmk.moderated", "Замедленно");
        add("msg.hbm_m.rbmk_console.linked_invalid", "Колонна РБМК не найдена в %s, %s, %s - нажмите ПКМ на колонну снова");
        add("sounds.hbm_m.subtitle.d_flash", "Вспышка дигаммы");
        add("sounds.hbm_m.subtitle.rbmk_az5_cover", "Крышка АЗ-5 откидывается");
        add("sounds.hbm_m.subtitle.rbmk_explosion", "Реактор взрывается");
        add("sounds.hbm_m.subtitle.steam_engine_operate", "Выпуск пара");
        
// MULTIBLOCK DOORS
        add(ModBlocks.LARGE_VEHICLE_DOOR.get(), "Дверь для крупногабаритного транспорта");
        add(ModBlocks.ROUND_AIRLOCK_DOOR.get(), "Круглая воздушная дверь");
        add(ModBlocks.TRANSITION_SEAL.get(), "Транзитный люк");
        add(ModBlocks.SLIDE_DOOR.get(), "Раздвижная дверь");
        add(ModBlocks.FIRE_DOOR.get(), "Пожарная дверь");
        add(ModBlocks.SLIDING_SEAL_DOOR.get(), "Скользящая герметичная дверь");
        add(ModBlocks.SECURE_ACCESS_DOOR.get(), "Усиленная дверь");
        add(ModBlocks.QE_CONTAINMENT.get(), "QE дверь биологического сдерживания");
        add(ModBlocks.QE_SLIDING.get(), "QE раздвижная дверь");
        add(ModBlocks.VAULT_DOOR.get(), "Дверь убежища Vault-Tec");
        add(ModBlocks.WATER_DOOR.get(), "Подводный люк");
        add(ModBlocks.SILO_HATCH.get(), "Малый люк");
        add(ModBlocks.SILO_HATCH_LARGE.get(), "Люк ракетной шахты");
        add(ModBlocks.CARGO_DOOR.get(), "Грузовая дверь");
        add(ModBlocks.BLAST_DOOR.get(), "Раздвижные двери");

        add(ModBlocks.DUD_SALTED.get(), "Неразорвавшаяся солёная бомба");
        add(ModBlocks.DUD_NUKE.get(), "Неразорвавшаяся ядерная бомба");
        add(ModBlocks.DUD_CONVENTIONAL.get(), "Неразорвавшаяся фугасная бомба");
        add(ModBlocks.MINE_FAT.get(), "Мина 'Толстяк'");
        add(ModBlocks.NUKE_FAT_MAN.get(), "Ядерная бомба 'Толстяк'");
        add(ModItems.NUKE_PROTOTYPE.get(), "Прототип атомной бомбы");
        add("container.hbm_m.nuke_prototype", "Прототип");
        add(ModItems.IGNITER.get(), "Детонатор");
        add(ModItems.CELL_SAS3.get(), "Топливная ячейка СА-С3");
        add(ModItems.ROD_QUAD_LEAD.get(), "Четырёхкратный свинцовый стержень");
        add(ModItems.ROD_QUAD_NP237.get(), "Четырёхкратный стержень Нп-237");
        add(ModItems.ROD_QUAD_URANIUM.get(), "Четырёхкратный урановый стержень");
        add(ModItems.FAT_MAN_EXPLOSIVE.get(), "Набор взрывных линз первого поколения");
        add(ModItems.FAT_MAN_IGNITER.get(), "Зажигатель");
        add(ModItems.FAT_MAN_CORE.get(), "Плутониевое ядро");
        add("container.hbm_m.nuke_fat_man", "Ядерная бомба 'Толстяк'");
        add("gui.hbm_m.nuke_fat_man.requires", "Требует:");
        add("gui.hbm_m.nuke_fat_man.line_lenses", " * 4 набора взрывных линз первого поколения");
        add("gui.hbm_m.nuke_fat_man.line_core", " * Плутониевое ядро");
        add("gui.hbm_m.nuke_fat_man.line_igniter", " * Зажигатель");
        // Тултип предмета «линзы» (как early_explosive_lenses.desc, 1.7.10)
        add("tooltip.hbm_m.fat_man_explosive.desc1", "Сборка из 8 осколочно-фугасных линз с алюминиевым");
        add("tooltip.hbm_m.fat_man_explosive.desc2", "толкателем, дюралюминиевой оболочкой и проволочными детонаторами.");
        // Большие ядерные бомбы
        add(ModBlocks.NUKE_GADGET.get(), "«Устройство»");
        add(ModBlocks.NUKE_BOY.get(), "Малыш");
        add(ModBlocks.NUKE_MIKE.get(), "Айви Майк");
        add(ModBlocks.NUKE_TSAR.get(), "Царь-бомба");
        add("container.hbm_m.nuke_gadget", "«Устройство»");
        add("container.hbm_m.nuke_boy", "Ядерная бомба 'Малыш'");
        add("container.hbm_m.nuke_mike", "Ядерная бомба 'Айви Майк'");
        add("container.hbm_m.nuke_tsar", "Царь-бомба");
        // Thin Man
        add(ModBlocks.NUKE_THIN_MAN.get(), "Ядерная бомба 'Худыш'");
        add("container.hbm_m.nuke_thin_man", "Ядерная бомба 'Худыш'");
        add("tooltip.hbm_m.nuke_thin_man", "Let's go gambling!");
        add("gui.hbm_m.nuke_thin_man.requires", "Требует:");
        add("gui.hbm_m.nuke_thin_man.line_propellant", " * Взрывчатка");
        add("gui.hbm_m.nuke_thin_man.line_igniter", " * Воспламенитель");
        add("gui.hbm_m.nuke_thin_man.line_plutonium", " * 6 заготовок плутония");
        add("gui.hbm_m.nuke_thin_man.line_purity", " * Чем меньше Pu-240, тем надёжнее");
        add("gui.hbm_m.nuke_thin_man.empty", "Плутоний не загружен");
        add("gui.hbm_m.nuke_thin_man.pu240", "Pu-240: %s%%");
        add("gui.hbm_m.nuke_thin_man.fizzle", "Риск хлопка: %s%%");
        add("advancements.hbm_m.thin_man_fizzle.title", "Aw dang it!");
        add("advancements.hbm_m.thin_man_fizzle.description", "Станьте свидетелем хлопка «Худыша»");
        add("advancements.hbm_m.thin_man_jackpot.title", "Jackpot!");
        add("advancements.hbm_m.thin_man_jackpot.description", "Добейтесь полного взрыва «Худыша»");
        add("message.hbm_m.thin_man_fizzle", "Aw dang it!");
        add(ModItems.EXPLOSIVE_LENSES.get(), "Взрывные линзы");
        add(ModBlocks.NUKE_FLEIJA.get(), "Ф.Л.Е.Й.Д.Ж.А.");
        add("container.hbm_m.nuke_fleija", "Ф.Л.Е.Й.Д.Ж.А.");
        add(ModBlocks.NUKE_N2.get(), "Мина N²");
        add("container.hbm_m.nuke_n2", "Мина N²");
        add(ModBlocks.NUKE_SOLINIUM.get(), "«Синяя стирка»");
        add("container.hbm_m.nuke_solinium", "«Синяя стирка»");
        add(ModBlocks.NUKE_FSTBMB.get(), "Бомба бейлфайра");
        add("container.hbm_m.nuke_fstbmb", "Бомба бейлфайра");
        add(ModBlocks.NUKE_CUSTOM.get(), "Кастомная бомба");
        add("container.hbm_m.nuke_custom", "Кастомная бомба");
        add(ModBlocks.BOMB_MULTI.get(), "Многоцелевая бомба");
        add("container.hbm_m.bomb_multi", "Многоцелевая бомба");
        add("gui.hbm_m.bomb_multi.ready", "ГОТОВА — не подносить к редстоуну");
        add("gui.hbm_m.nuke_fstbmb.start", "Взвести");
        add("gui.hbm_m.nuke_fstbmb.timer", "Подрыв через %s");
        add("gui.hbm_m.nuke_custom.euph", "Заряд: ЭЙФЕМИУМ — полное стирание");
        add("gui.hbm_m.nuke_custom.schrab", "Заряд: ШРАБИДИУМ, радиус %s");
        add("gui.hbm_m.nuke_custom.hydro", "Заряд: ВОДОРОД, радиус %s");
        add("gui.hbm_m.nuke_custom.nuke", "Заряд: ЯДЕРНЫЙ, радиус %s");
        add("gui.hbm_m.nuke_custom.tnt_big", "Заряд: КОНВЕНЦИОНАЛЬНЫЙ, радиус %s");
        add("gui.hbm_m.nuke_custom.tnt_small", "Заряд: слабое конвенциональное ВВ");
        add("gui.hbm_m.nuke_custom.empty", "Заряд: пусто");
        add(ModBlocks.MINE_AP.get(), "Противопехотная мина");
        add(ModItems.GRENADE_NUC.get(), "Ядерная граната");
        add(ModItems.GRENADE_IF_HE.get(), "IF-Граната: фугасная");
        add(ModItems.GRENADE_IF_FIRE.get(), "IF-Граната: зажигательная");
        add(ModItems.GRENADE_IF_SLIME.get(), "IF-Граната: прыгучая");
        add(ModItems.MULTI_DETONATOR.get(), "Мульти-детонатор");
        add(ModItems.RANGEFINDER.get(), "Дальномер");
        add(ModItems.CONFETTI_TESTER.get(), "Тестер *конфетти* эффектов");
        add(ModItems.RANGE_DETONATOR.get(), "Детонатор дальнего действия");
        add(ModItems.DETONATOR.get(), "Детонатор");
        add(ModBlocks.BARBED_WIRE_POISON.get(), "Колючая проволока (яд)");
        add(ModBlocks.BARBED_WIRE_FIRE.get(), "Колючая проволока (огонь)");
        add(ModBlocks.BARBED_WIRE_RAD.get(), "Колючая проволока (радиация)");
        add(ModBlocks.BARBED_WIRE.get(), "Колючая проволока");
        add(ModBlocks.BARBED_WIRE_WITHER.get(), "Колючая проволока (иссушение)");
        add(ModBlocks.WASTE_CHARGE.get(), "Отходный заряд");
        add(ModBlocks.GIGA_DET.get(), "Чёртов заряд горняка");
        add(ModBlocks.C4.get(), "Заряд C4");
        add(ModItems.DEFUSER.get(), "Устройство для разминирования");
        add(ModItems.CROWBAR.get(), "Mk.V Устройство Для Вскрытия Ящиков ''Лом''");
        add(ModItems.DEPTH_ORES_SCANNER.get(), "Сканер глубинных кластеров");
        add(ModItems.OIL_DETECTOR.get(), "Детектор нефти");

        add(ModItems.GHIORSIUM_CLADDING.get(), "Прокладка из гиорсия");
        add(ModItems.DESH_CLADDING.get(), "Обшивка из деш");
        add(ModItems.RUBBER_CLADDING.get(), "Резиновая обшивка");
        add(ModItems.LEAD_CLADDING.get(), "Свинцовая обшивка");
        add(ModItems.PAINT_CLADDING.get(), "Свинцовая краска");
        add(ModItems.CRT_DISPLAY.get(), "Электро-лучевая трубка");
        add(ModItems.MAGNETRON.get(), "Магнетрон");
        add(ModItems.TURBINE_TITANIUM.get(), "Титановая турбина");
        add(ModItems.GRENADESMART.get(), "УМная отскок граната");
        add(ModItems.GRENADESLIME.get(), "Отскок-отскок граната");
        add(ModItems.GRENADE.get(), "Отскок граната");
        add(ModItems.GRENADEHE.get(), "Мощная отскок граната");
        add(ModItems.GRENADEFIRE.get(), "Зажигательная отскок граната");

        add(ModItems.GRENADE_IF.get(), "IF граната");

        add("item.hbm_m.radaway", "Антирадин");
        add("item.hbm_m.wood_ash_powder", "Древесный пепел");
        add("effect.hbm_m.radaway", "Очищение от радиации");
        add("effect.hbm_m.radiation", "Излучение");


// ru_ru case
        // (фрагмент ниже ранее дублировал battery-блоки/asphalt/barricade — дубль удалён)
        add(ModBlocks.MACHINE_BATTERY_DINEUTRONIUM.get(), "Динейтрониевое энергохранилище");
        add(ModBlocks.MACHINE_BATTERY_SCHRABIDIUM.get(), "Шрабидиевое энергохранилище");
        add(ModBlocks.MACHINE_BATTERY_LITHIUM.get(), "Литиевое энергохранилище");
        // русский:
        add(ModBlocks.ASPHALT.get(), "Асфальт");
        add(ModBlocks.CONCRETE_PILLAR.get(), "Колонна из бетона");
        add(ModBlocks.BASALT_BRICK.get(), "Базальтовые кирпичи");
        add(ModBlocks.BASALT_POLISHED.get(), "Отполированный базальт");
        add(ModBlocks.BRICK_BASE.get(), "Отполированные кирпичи");
        add(ModBlocks.BRICK_DUCRETE.get(), "Дюкритовые кирпичи");
        add(ModBlocks.BRICK_FIRE.get(), "Огнеупорные кирпичи");
        add(ModBlocks.BRICK_LIGHT.get(), "Легкие кирпичи");
        add(ModBlocks.BRICK_OBSIDIAN.get(), "Обсидиановые кирпичи");
        add(ModBlocks.CONCRETE_ASBESTOS.get(), "Асбестобетон");
        add(ModBlocks.CONCRETE_BLACK.get(), "Чёрный бетон");
        add(ModBlocks.CONCRETE_BLUE.get(), "Синий бетон");
        add(ModBlocks.CONCRETE_BROWN.get(), "Коричневый бетон");
        add(ModBlocks.CONCRETE_COLORED_BRONZE.get(), "Бронзовый бетон");
        add(ModBlocks.CONCRETE_COLORED_INDIGO.get(), "Индиго бетон");
        add(ModBlocks.CONCRETE_COLORED_MACHINE.get(), "Бетон 'Выбор Пломбира'");
        add(ModBlocks.CONCRETE_COLORED_MACHINE_STRIPE.get(), "Полосатый бетон 'Выбор Пломбира'");
        add(ModBlocks.CONCRETE_COLORED_PINK.get(), "Розовый бетон");
        add(ModBlocks.CONCRETE_COLORED_PURPLE.get(), "Фиолетовый бетон");
        add(ModBlocks.CONCRETE_COLORED_SAND.get(), "Бетон 'Техас'");
        add(ModBlocks.CONCRETE_CYAN.get(), "Бирюзовый бетон");
        add(ModBlocks.CONCRETE_GRAY.get(), "Серый бетон");
        add(ModBlocks.CONCRETE_GREEN.get(), "Зелёный бетон");
        add(ModBlocks.CONCRETE_LIGHT_BLUE.get(), "Голубой бетон");
        add(ModBlocks.CONCRETE_LIME.get(), "Лаймовый бетон");
        add(ModBlocks.CONCRETE_MAGENTA.get(), "Пурпурный бетон");
        add(ModBlocks.CONCRETE_ORANGE.get(), "Оранжевый бетон");
        add(ModBlocks.CONCRETE_PINK.get(), "Розовый бетон");
        add(ModBlocks.CONCRETE_PURPLE.get(), "Фиолетовый бетон");
        add(ModBlocks.CONCRETE_REBAR.get(), "Грубый бетон");
        add(ModBlocks.CONCRETE_REBAR_ALT.get(), "Бетон с арматурой");
        add(ModBlocks.CONCRETE_RED.get(), "Красный бетон");
        add(ModBlocks.CONCRETE_SILVER.get(), "Серебристый бетон");
        add(ModBlocks.CONCRETE_SUPER.get(), "Супер бетон");
        add(ModBlocks.CONCRETE_SUPER_BROKEN.get(), "Разбитый супер бетон");
        add(ModBlocks.CONCRETE_SUPER_M0.get(), "Супер бетон M0");
        add(ModBlocks.CONCRETE_SUPER_M1.get(), "Супер бетон M1");
        add(ModBlocks.CONCRETE_SUPER_M2.get(), "Супер бетон M2");
        add(ModBlocks.CONCRETE_SUPER_M3.get(), "Супер бетон M3");
        add(ModBlocks.CONCRETE_TILE.get(), "Бетонная плитка");
        add(ModBlocks.CONCRETE_TILE_TREFOIL.get(), "Помеченная бетонная плитка");
        add(ModBlocks.CONCRETE_WHITE.get(), "Белый бетон");
        add(ModBlocks.CONCRETE_YELLOW.get(), "Жёлтый бетон");
        add(ModBlocks.CONCRETE_FLAT.get(), "Плоский бетон");
        add(ModBlocks.DEPTH_BRICK.get(), "Глубинные кирпичи");
        add(ModBlocks.DEPTH_NETHER_BRICK.get(), "Адские глубинные кирпичи");
        add(ModBlocks.DEPTH_NETHER_TILES.get(), "Адская глубинная плитка");
        add(ModBlocks.DEPTH_TILES.get(), "Глубинная плитка");
        // FFA merge loss restore: пропущенные глубинные руды и бедроковая нефть
        add(ModBlocks.DEPTH_IRON.get(), "Глубинная железная руда");
        add(ModBlocks.DEPTH_TUNGSTEN.get(), "Глубинная вольфрамовая руда");
        add(ModBlocks.DEPTH_TITANIUM.get(), "Глубинная титановая руда");
        add(ModBlocks.BEDROCK_OIL.get(), "Бедроковая нефть");
        add(ModBlocks.GNEISS_BRICK.get(), "Кирпичи из графитового сланца");
        add(ModBlocks.GNEISS_CHISELED.get(), "Резной графитовый сланец");
        add(ModBlocks.GNEISS_TILE.get(), "Плитка из графитового сланца");
        add(ModBlocks.METEOR.get(), "Блок метеорита");
        add(ModBlocks.METEOR_BRICK.get(), "Метеоритные кирпичи");
        add(ModBlocks.METEOR_BRICK_CHISELED.get(), "Резные метеоритные кирпичи");
        add(ModBlocks.METEOR_BRICK_CRACKED.get(), "Треснутые метеоритные кирпичи");
        add(ModBlocks.METEOR_BRICK_MOSSY.get(), "Замшелые метеоритные кирпичи");
        add(ModBlocks.METEOR_COBBLE.get(), "Метеоритный булыжник");
        add(ModBlocks.METEOR_CRUSHED.get(), "Дроблёный метеорит");
        add(ModBlocks.METEOR_PILLAR.get(), "Метеоритная колонна");
        add(ModBlocks.METEOR_POLISHED.get(), "Отполированный метеорит");
        add(ModBlocks.METEOR_TREASURE.get(), "Блок метеоритных сокровищ");
        add(ModBlocks.VINYL_TILE.get(), "Виниловая плитка");
        add(ModBlocks.VINYL_TILE_SMALL.get(), "Мелкая виниловая плитка");

        add(ModBlocks.CONCRETE_ASBESTOS_SLAB.get(), "Плита из асбестобетона");
        add(ModBlocks.CONCRETE_BLACK_SLAB.get(), "Чёрная бетонная плита");
        add(ModBlocks.CONCRETE_BLUE_SLAB.get(), "Синяя бетонная плита");
        add(ModBlocks.CONCRETE_BROWN_SLAB.get(), "Коричневая бетонная плита");
        add(ModBlocks.CONCRETE_COLORED_BRONZE_SLAB.get(), "Плита из бронзового бетона");
        add(ModBlocks.CONCRETE_COLORED_INDIGO_SLAB.get(), "Плита из индиго бетона");
        add(ModBlocks.CONCRETE_COLORED_MACHINE_SLAB.get(), "Плита из бетона 'Выбор Пломбира'");
        add(ModBlocks.CONCRETE_COLORED_PINK_SLAB.get(), "Плита из розового бетона");
        add(ModBlocks.CONCRETE_COLORED_PURPLE_SLAB.get(), "Плита из фиолетового бетона");
        add(ModBlocks.CONCRETE_COLORED_SAND_SLAB.get(), "Плита из бетона 'Техас'");
        add(ModBlocks.CONCRETE_CYAN_SLAB.get(), "Бирюзовая бетонная плита");
        add(ModBlocks.CONCRETE_GRAY_SLAB.get(), "Серая бетонная плита");
        add(ModBlocks.CONCRETE_GREEN_SLAB.get(), "Зелёная бетонная плита");
        add(ModBlocks.CONCRETE_LIGHT_BLUE_SLAB.get(), "Голубая бетонная плита");
        add(ModBlocks.CONCRETE_LIME_SLAB.get(), "Лаймовая бетонная плита");
        add(ModBlocks.CONCRETE_MAGENTA_SLAB.get(), "Пурпурная бетонная плита");
        add(ModBlocks.CONCRETE_ORANGE_SLAB.get(), "Оранжевая бетонная плита");
        add(ModBlocks.CONCRETE_PINK_SLAB.get(), "Розовая бетонная плита");
        add(ModItems.AIRSTRIKE_TEST.get(), "Устройство для обозначения авиаудара");
        add(ModItems.AIRSTRIKE_HEAVY.get(), "Устройство для обозначения авиаудара");
        add(ModItems.AIRSTRIKE_AGENT.get(), "Устройство для обозначения авиаудара");
        add(ModItems.AIRSTRIKE_NUKE.get(), "Устройство для обозначения авиаудара");
        add(ModBlocks.CONCRETE_PURPLE_SLAB.get(), "Фиолетовая бетонная плита");
        add(ModBlocks.CONCRETE_RED_SLAB.get(), "Красная бетонная плита");
        add(ModBlocks.CONCRETE_SILVER_SLAB.get(), "Серебристая бетонная плита");
        add(ModBlocks.CONCRETE_WHITE_SLAB.get(), "Белая бетонная плита");
        add(ModBlocks.CONCRETE_YELLOW_SLAB.get(), "Жёлтая бетонная плита");
        add(ModBlocks.CONCRETE_SUPER_SLAB.get(), "Плита из супер бетона");
        add(ModBlocks.CONCRETE_SUPER_M0_SLAB.get(), "Плита из супер бетона M0");
        add(ModBlocks.CONCRETE_SUPER_M1_SLAB.get(), "Плита из супер бетона M1");
        add(ModBlocks.CONCRETE_SUPER_M2_SLAB.get(), "Плита из супер бетона M2");
        add(ModBlocks.CONCRETE_SUPER_M3_SLAB.get(), "Плита из супер бетона M3");
        add(ModBlocks.CONCRETE_SUPER_BROKEN_SLAB.get(), "Плита из разбитого супер бетона");
        add(ModBlocks.CONCRETE_REBAR_SLAB.get(), "Плита из грубого бетона");
        add(ModBlocks.CONCRETE_FLAT_SLAB.get(), "Плита из плоского бетона");
        add(ModBlocks.CONCRETE_TILE_SLAB.get(), "Плита из бетонной плитки");
        add(ModBlocks.DEPTH_BRICK_SLAB.get(), "Плита из глубинных кирпичей");
        add(ModBlocks.DEPTH_TILES_SLAB.get(), "Плита из глубинной плитки");
        add(ModBlocks.DEPTH_NETHER_BRICK_SLAB.get(), "Плита из адских глубинных кирпичей");
        add(ModBlocks.DEPTH_NETHER_TILES_SLAB.get(), "Плита из адской глубинной плитки");
        add(ModBlocks.GNEISS_TILE_SLAB.get(), "Плита из плитки графитового сланца");
        add(ModBlocks.GNEISS_BRICK_SLAB.get(), "Плита из кирпичей графитового сланца");
        add(ModBlocks.BRICK_BASE_SLAB.get(), "Плита из отполированных кирпичей");
        add(ModBlocks.BRICK_LIGHT_SLAB.get(), "Плита из легких кирпичей");
        add(ModBlocks.BRICK_FIRE_SLAB.get(), "Плита из огнеупорных кирпичей");
        add(ModBlocks.BRICK_OBSIDIAN_SLAB.get(), "Плита из обсидиановых кирпичей");
        add(ModBlocks.VINYL_TILE_SLAB.get(), "Плита из виниловой плитки");
        add(ModBlocks.VINYL_TILE_SMALL_SLAB.get(), "Плита из мелкой виниловой плитки");
        add(ModBlocks.BRICK_DUCRETE_SLAB.get(), "Плита из дюкритовых кирпичей");
        add(ModBlocks.ASPHALT_SLAB.get(), "Асфальтовая плита");
        add(ModBlocks.BASALT_POLISHED_SLAB.get(), "Плита из отполированного базальта");
        add(ModBlocks.BASALT_BRICK_SLAB.get(), "Плита из базальтовых кирпичей");
        add(ModBlocks.METEOR_POLISHED_SLAB.get(), "Плита из отполированного метеорита");
        add(ModBlocks.METEOR_BRICK_SLAB.get(), "Плита из метеоритных кирпичей");
        add(ModBlocks.METEOR_BRICK_CRACKED_SLAB.get(), "Плита из треснутых метеоритных кирпичей");
        add(ModBlocks.METEOR_BRICK_MOSSY_SLAB.get(), "Плита из замшелых метеоритных кирпичей");
        add(ModBlocks.METEOR_CRUSHED_SLAB.get(), "Плита из дроблёного метеорита");

        add(ModBlocks.CONCRETE_ASBESTOS_STAIRS.get(), "Ступени из асбестобетона");
        add(ModBlocks.CONCRETE_BLACK_STAIRS.get(), "Чёрные бетонные ступени");
        add(ModBlocks.CONCRETE_BLUE_STAIRS.get(), "Синие бетонные ступени");
        add(ModBlocks.CONCRETE_BROWN_STAIRS.get(), "Коричневые бетонные ступени");
        add(ModBlocks.CONCRETE_COLORED_BRONZE_STAIRS.get(), "Ступени из бронзового бетона");
        add(ModBlocks.CONCRETE_COLORED_INDIGO_STAIRS.get(), "Ступени из индиго бетона");
        add(ModBlocks.CONCRETE_COLORED_MACHINE_STAIRS.get(), "Ступени из бетона 'Выбор Пломбира'");
        add(ModBlocks.CONCRETE_COLORED_PINK_STAIRS.get(), "Ступени из розового бетона");
        add(ModBlocks.CONCRETE_COLORED_PURPLE_STAIRS.get(), "Ступени из фиолетового бетона");
        add(ModBlocks.CONCRETE_COLORED_SAND_STAIRS.get(), "Ступени из бетона 'Техас'");
        add(ModBlocks.CONCRETE_CYAN_STAIRS.get(), "Бирюзовые бетонные ступени");
        add(ModBlocks.CONCRETE_GRAY_STAIRS.get(), "Серые бетонные ступени");
        add(ModBlocks.CONCRETE_GREEN_STAIRS.get(), "Зелёные бетонные ступени");
        add(ModBlocks.CONCRETE_LIGHT_BLUE_STAIRS.get(), "Голубые бетонные ступени");
        add(ModBlocks.CONCRETE_LIME_STAIRS.get(), "Лаймовые бетонные ступени");
        add(ModBlocks.CONCRETE_MAGENTA_STAIRS.get(), "Пурпурные бетонные ступени");
        add(ModBlocks.CONCRETE_ORANGE_STAIRS.get(), "Оранжевые бетонные ступени");
        add(ModBlocks.CONCRETE_PINK_STAIRS.get(), "Розовые бетонные ступени");
        add(ModBlocks.CONCRETE_PURPLE_STAIRS.get(), "Фиолетовые бетонные ступени");
        add(ModBlocks.CONCRETE_RED_STAIRS.get(), "Красные бетонные ступени");
        add(ModBlocks.CONCRETE_SILVER_STAIRS.get(), "Серебристые бетонные ступени");
        add(ModBlocks.CONCRETE_WHITE_STAIRS.get(), "Белые бетонные ступени");
        add(ModBlocks.CONCRETE_YELLOW_STAIRS.get(), "Жёлтые бетонные ступени");
        add(ModBlocks.CONCRETE_SUPER_STAIRS.get(), "Ступени из супер бетона");
        add(ModBlocks.CONCRETE_SUPER_M0_STAIRS.get(), "Ступени из супер бетона M0");
        add(ModBlocks.CONCRETE_SUPER_M1_STAIRS.get(), "Ступени из супер бетона M1");
        add(ModBlocks.CONCRETE_SUPER_M2_STAIRS.get(), "Ступени из супер бетона M2");
        add(ModBlocks.CONCRETE_SUPER_M3_STAIRS.get(), "Ступени из супер бетона M3");
        add(ModBlocks.CONCRETE_SUPER_BROKEN_STAIRS.get(), "Ступени из разбитого супер бетона");
        add(ModBlocks.CONCRETE_REBAR_STAIRS.get(), "Ступени из грубого бетона");
        add(ModBlocks.CONCRETE_FLAT_STAIRS.get(), "Ступени из плоского бетона");
        add(ModBlocks.CONCRETE_TILE_STAIRS.get(), "Ступени из бетонной плитки");
        add(ModBlocks.DEPTH_BRICK_STAIRS.get(), "Ступени из глубинных кирпичей");
        add(ModBlocks.DEPTH_TILES_STAIRS.get(), "Ступени из глубинной плитки");
        add(ModBlocks.DEPTH_NETHER_BRICK_STAIRS.get(), "Ступени из адских глубинных кирпичей");
        add(ModBlocks.DEPTH_NETHER_TILES_STAIRS.get(), "Ступени из адской глубинной плитки");
        add(ModBlocks.GNEISS_TILE_STAIRS.get(), "Ступени из плитки графитового сланца");
        add(ModBlocks.GNEISS_BRICK_STAIRS.get(), "Ступени из кирпичей графитового сланца");
        add(ModBlocks.BRICK_BASE_STAIRS.get(), "Ступени из отполированных кирпичей");
        add(ModBlocks.BRICK_LIGHT_STAIRS.get(), "Ступени из легких кирпичей");

        // Декор структур (порт 1.7.10)
        add(ModBlocks.BLOCK_METEOR.get(), "Метеоритный блок");
        add(ModBlocks.BLOCK_METEOR_COBBLE.get(), "Метеоритный булыжник");
        add(ModBlocks.BLOCK_SCRAP.get(), "Блок металлолома");
        add(ModBlocks.BLOCK_ELECTRICAL_SCRAP.get(), "Электрический лом");
        add(ModBlocks.BLOCK_COAL_COKE.get(), "Блок угольного кокса");
        add(ModBlocks.BLOCK_LIGNITE_COKE.get(), "Блок бурого кокса");
        add(ModBlocks.BLOCK_PETROLEUM_COKE.get(), "Блок нефтяного кокса");
        add(ModBlocks.DECO_TITANIUM.get(), "Титановая отделка");
        add(ModBlocks.WOOD_STRUCTURE.get(), "Строительное дерево");
        add(ModBlocks.STEEL_BEAM.get(), "Стальная балка");
        add(ModBlocks.STEEL_GRATE.get(), "Стальная решётка");
        add(ModBlocks.STEEL_GRATE_WIDE.get(), "Широкая стальная решётка");
        add(ModBlocks.TOXIC_BLOCK.get(), "Токсичные отходы");
        add(ModBlocks.BALEFIRE.get(), "Адское пламя");
        add(ModBlocks.PLANT_DEAD.get(), "Мёртвое растение");
        add(ModBlocks.POLE_TOP.get(), "Верхушка антенны");
        add(ModBlocks.POLE_SATELLITE_RECEIVER.get(), "Спутниковая антенна");
        add(ModBlocks.DECO_LOOT.get(), "Груда хлама");
        add(ModBlocks.DECO_PIPE.get(), "Стальная труба");
        add(ModBlocks.DECO_PIPE_RUSTED.get(), "Ржавая стальная труба");
        add(ModBlocks.DECO_PIPE_RED.get(), "Красная стальная труба");
        add(ModBlocks.DECO_PIPE_MARKED.get(), "Маркированная стальная труба");
        add(ModBlocks.DECO_PIPE_QUAD.get(), "Квадро-труба");
        add(ModBlocks.DECO_PIPE_QUAD_RUSTED.get(), "Ржавая квадро-труба");
        add(ModBlocks.DECO_PIPE_QUAD_RED.get(), "Красная квадро-труба");
        add(ModBlocks.DECO_PIPE_QUAD_MARKED.get(), "Маркированная квадро-труба");
        add(ModBlocks.DECO_PIPE_FRAMED.get(), "Труба в обвязке");
        add(ModBlocks.DECO_PIPE_FRAMED_RUSTED.get(), "Ржавая труба в обвязке");
        add(ModBlocks.DECO_PIPE_FRAMED_RED.get(), "Красная труба в обвязке");
        add(ModBlocks.DECO_PIPE_FRAMED_GREEN_RUSTED.get(), "Зелёная ржавая труба в обвязке");
        add(ModBlocks.DECO_PIPE_RIM.get(), "Труба с ободом");
        add(ModBlocks.DECO_PIPE_RIM_RUSTED.get(), "Ржавая труба с ободом");
        add(ModBlocks.DECO_PIPE_RIM_MARKED.get(), "Маркированная труба с ободом");
        add(ModBlocks.BRICK_COMPOUND_STAIRS.get(), "Ступени из сложного кирпича");
        add(ModBlocks.REINFORCED_BRICK_STAIRS.get(), "Ступени из укреплённого кирпича");
        add(ModBlocks.LIGHTSTONE_BRICKS_STAIRS.get(), "Ступени из кирпичей светокамня");
        add(ModBlocks.REINFORCED_BRICK_SLAB.get(), "Плита из укреплённого кирпича");
        add(ModBlocks.BRICK_COMPOUND_SLAB.get(), "Плита из сложного кирпича");
        add(ModBlocks.BRICK_FIRE_STAIRS.get(), "Ступени из огнеупорных кирпичей");
        add(ModBlocks.BRICK_OBSIDIAN_STAIRS.get(), "Ступени из обсидиановых кирпичей");
        add(ModBlocks.VINYL_TILE_STAIRS.get(), "Ступени из виниловой плитки");
        add(ModBlocks.VINYL_TILE_SMALL_STAIRS.get(), "Ступени из мелкой виниловой плитки");
        add(ModBlocks.BRICK_DUCRETE_STAIRS.get(), "Ступени из дюкритовых кирпичей");
        add(ModBlocks.ASPHALT_STAIRS.get(), "Асфальтовые ступени");
        add(ModBlocks.BASALT_POLISHED_STAIRS.get(), "Ступени из отполированного базальта");
        add(ModBlocks.BASALT_BRICK_STAIRS.get(), "Ступени из базальтовых кирпичей");
        add(ModBlocks.METEOR_POLISHED_STAIRS.get(), "Ступени из отполированного метеорита");
        add(ModBlocks.METEOR_BRICK_STAIRS.get(), "Ступени из метеоритных кирпичей");
        add(ModBlocks.METEOR_BRICK_CRACKED_STAIRS.get(), "Ступени из треснутых метеоритных кирпичей");
        add(ModBlocks.METEOR_BRICK_MOSSY_STAIRS.get(), "Ступени из замшелых метеоритных кирпичей");
        add(ModBlocks.METEOR_CRUSHED_STAIRS.get(), "Ступени из дроблёного метеорита");


        add(ModBlocks.DEPTH_CINNABAR.get(), "Глубинная киноварная руда");
        add(ModBlocks.DEPTH_ZIRCONIUM.get(), "Глубинная циркониевая руда");
        add(ModBlocks.DEPTH_BORAX.get(), "Глубинная бура");
        add(ModBlocks.BURNED_GRASS.get(), "Выжженная трава");
        add(ModBlocks.WASTE_PLANKS.get(), "Выжженные доски");
        add(ModBlocks.WASTE_LOG.get(), "Выжженное бревно");
        add(ModBlocks.SELLAFIELD_SLAKED.get(), "Погашенный селлафит");
        add(ModBlocks.SELLAFIELD_SLAKED1.get(), "Погашенный селлафит I");
        add(ModBlocks.SELLAFIELD_SLAKED2.get(), "Погашенный селлафит II");
        add(ModBlocks.SELLAFIELD_SLAKED3.get(), "Погашенный селлафит III");
        add(ModBlocks.SELLAFIELD_BEDROCK.get(), "Селлафитовая коренная порода");
        add(ModBlocks.ORE_SELLAFIELD_DIAMOND.get(), "Sellafite алмазная руда");
        add(ModBlocks.ORE_SELLAFIELD_EMERALD.get(), "Sellafite изумрудная руда");
        add(ModBlocks.ORE_SELLAFIELD_URANIUM_SCORCHED.get(), "Sellafite обожжённая урановая руда");
        add(ModBlocks.ORE_SELLAFIELD_SCHRABIDIUM.get(), "Sellafite шрабидиевая руда");
        add(ModBlocks.ORE_SELLAFIELD_RADGEM.get(), "Sellafite радиоактивная руда");
        add(ModItems.COIL_MAGNETIZED_TUNGSTEN_TORUS.get(), "Кольцевая катушка из намагниченного вольфрама");
        add(ModItems.COIL_MAGNETIZED_TUNGSTEN.get(), "Катушка из намагниченного вольфрама");
        add(ModItems.COIL_ADVANCED_ALLOY_TORUS.get(), "Кольцевая катушка из продвинутого сплава");
        add(ModItems.COIL_ADVANCED_ALLOY.get(), "Катушка из продвинутого сплава");
        add(ModItems.COIL_COPPER_TORUS.get(), "Кольцевая медная катушка");
        add(ModItems.COIL_GOLD_TORUS.get(), "Кольцевая золотая катушка");
        add(ModItems.COIL_COPPER.get(), "Медная катушка");
        add(ModItems.COIL_GOLD.get(), "Медная катушка");
        // dust / dust_tiny / fallout уже добавлены в начале файла (строки 52-54) — дубли удалены
        add(ModMaterialItems.item(ModMaterials.SCRAP, MaterialShape.SCRAP), "Мусор");
        // Литейные отходы (порт ItemScraps, 4765; имена из таблицы ModMaterialItems)
        for (com.hbm_m.item.material.ModMaterialItems.ScrapEntry scrap : com.hbm_m.item.material.ModMaterialItems.scrapEntries()) {
            Item scrapItem = com.hbm_m.item.material.ModMaterialItems.scrapItem(scrap.mat());
            if (scrapItem != null) add(scrapItem, scrap.ru());
        }
        add(ModMaterialItems.item(ModMaterials.PLUTONIUM, MaterialShape.BILLET), "Заготовка плутония");
        add("item.hbm_m.fluid_barrel", "Жидкостная бочка: %s");
        add("item.hbm_m.fluid_barrel.empty", "Пустая бочка для жидкости");
        add("item.hbm_m.fluid_barrel_infinite", "Бесконечная жидкостная бочка");
        add(ModItems.PIPE_IRON.get(), "Железная труба");
        add(ModItems.PIPE_COPPER.get(), "Медная труба");
        add(ModItems.PIPE_GOLD.get(), "Золотая труба");
        add(ModItems.PIPE_LEAD.get(), "Свинцовая труба");
        add(ModItems.PIPE_STEEL.get(), "Стальная труба");
        add(ModItems.PIPE_TUNGSTEN.get(), "Вольфрамовая труба");
        add(ModItems.PIPE_TITANIUM.get(), "Титановая труба");
        add(ModItems.PIPE_ALUMINUM.get(), "Алюминиевая труба");
        add(ModItems.PIPE_DURA_STEEL.get(), "Труба (Быстрорежущая сталь)");
        
        add("item.hbm_m.fluid_identifier", "Мульти-жидкостный идентификатор: %s");
        add("item.hbm_m.fluid_identifier.none", "Мульти-жидкостный идентификатор");
        add("item.hbm_m.fluid_identifier.info", "Жидкостный идентификатор для:");
        add("item.hbm_m.fluid_identifier.info2", "Второй тип:");
        add("toast.hbm_m.fluid_identifier_active", "Текущий тип: %s");
        add("item.hbm_m.bucket_crude_oil", "Ведро сырой нефти (WIP)");
        add("item.hbm_m.inf_water", "Бочка с бесконечной водой");
        add("item.hbm_m.inf_water_mk2", "Бочка с бесконечной водой mk2");

        add("gui.hbm_m.fluid_tank.empty", "Пусто");
        add("gui.hbm_m.fluid_tank.empty_locked", "Пусто (тип цистерны: %s)");
        add("gui.hbm_m.fluid_tank.empty_filter", "Пусто (фильтр: %s)");
        add("gui.hbm_m.fluid_tank.filter_set", "Изменён тип на %s!");
        add("gui.hbm_m.fluid_tank.mode.0", "Режим: Только ввод");
        add("gui.hbm_m.fluid_tank.mode.1", "Режим: Буфер");
        add("gui.hbm_m.fluid_tank.mode.2", "Режим: Только вывод");
        add("gui.hbm_m.fluid_tank.mode.3", "Режим: Отключено");
        add("gui.hbm_m.fluid_tank.pressure", "Давление: %s PU");
        add("gui.hbm_m.fluid_tank.pressurized", "Под давлением — используйте компрессор!");
        add("gui.hbm_m.fluid_tank.hold_shift_more", "Удерживайте <LSHIFT> для подробностей");
        add("fluid.hbm_m.trait.polluting", "[Загрязняющая]");
        add("fluid.hbm_m.trait.polluting.when_spilled", "При разливе:");
        add("fluid.hbm_m.trait.polluting.when_burned", "При сжигании:");
        add("fluid.hbm_m.trait.polluting.line", "%s — %s");
        add("fluid.hbm_m.trait.heatable.thermal_capacity", "Теплоёмкость: %s TU на %s mB");
        add("fluid.hbm_m.trait.efficiency_pct", "КПД: %s%%");
        add("fluid.hbm_m.trait.pwr_flux_multiplier", "[Модератор потока PWR]");
        add("fluid.hbm_m.trait.core_flux_pct", "Поток в активной зоне: %s%%");
        add("fluid.hbm_m.trait.pheromone_glyphid", "[Феромоны — глифид]");
        add("fluid.hbm_m.trait.pheromone_modified", "[Феромоны — модифицированные]");
        add("fluid.hbm_m.trait.toxin_header", "[Токсин]");
        add("fluid.hbm_m.trait.toxic_fumes", "Токсичные испарения");
        add("fluid.hbm_m.toxin.chlorine.line1", "Повреждение лёгких (облако)");
        add("fluid.hbm_m.toxin.chlorine.line2", "Сильный раздражитель дыхательных путей");
        add("fluid.hbm_m.toxin.phosgene.line1", "Тяжёлое поражение лёгких (облако)");
        add("fluid.hbm_m.toxin.phosgene.line2", "Очень опасен при вдыхании");
        add("fluid.hbm_m.toxin.mustard.line1", "Кожные и лёгочные поражения");
        add("fluid.hbm_m.toxin.mustard.line2", "Возможны химические ожоги и отравление");
        add("fluid.hbm_m.toxin.estradiol.line1", "Опасные мелкодисперсные частицы");
        add("fluid.hbm_m.toxin.estradiol.line2", "Системное воздействие при контакте");
        add("fluid.hbm_m.toxin.redmud.line1", "Щёлочные и тяжёлые металлы");
        add("fluid.hbm_m.toxin.redmud.line2", "Кожные ожоги и системная интоксикация");


        add("tooltip.hbm_m.depthstone.line1", "Может быть добыт только взрывом");
        add("tooltip.hbm_m.depthstone.line4", "Глубинные кирки (бисмут и выше) могут добывать глубинную породу");
        add("tooltip.hbm_m.depth_rock_breaker", "Может ломать глубинную породу!");
        add(ModItems.MOTOR_BISMUTH.get(), "Висмутовый мотор");
        add(ModItems.MOTOR_DESH.get(), "Деш мотор");
        add(ModItems.MOTOR.get(), "Мотор");
        add(ModItems.BLADE_TEST.get(), "Деш лезвия");
        add(ModItems.BLADE_STEEL.get(), "Стальные лезвия");
        add(ModItems.BLADE_TITANIUM.get(), "Титановые лезвия");
        add(ModItems.BLADE_ALLOY.get(), "Лезвия из продвинутого сплава");
        add(ModItems.BORAX.get(), "Бура");
        // Заглушки диапазона вкладки Parts (id 4098–4500, раздел C отчёта parts_tab_report.md)
        add(ModItems.INGOT_HES.get(), "Слиток высокообогащённого шрабидиевого топлива");
        add(ModItems.INGOT_LES.get(), "Слиток низкообогащённого шрабидиевого топлива");
        add(ModMaterialItems.item(ModMaterials.LES_FUEL, MaterialShape.BILLET), "Брикет низкообогащённого шрабидиевого топлива");
        add(ModMaterialItems.item(ModMaterials.LES_FUEL, MaterialShape.NUGGET), "Самородок низкообогащённого шрабидиевого топлива");
        // Ориг. ingot_raw = "Слиток (%s)" (формат + имя материала hbmmat.*).
        add(ModItems.INGOT_REDSTONE.get(), "Слиток (Редстоун)");
        add(ModItems.INGOT_BORAX.get(), "Слиток (Бура)");
        add(ModItems.INGOT_SODIUM.get(), "Слиток (Натрий)");
        add(ModItems.INGOT_SLAG.get(), "Слиток (Шлак)");
        add(ModItems.COAL_COKE.get(), "Угольный кокс");
        add(ModItems.LIGNITE_COKE.get(), "Бурый кокс");
        add(ModItems.COAL_ETERNAL.get(), "Вечный уголь");
        add(ModItems.COAL_BRIQUETTE.get(), "Брикет угля");
        add(ModItems.LIGNITE_BRIQUETTE.get(), "Брикет бурого угля");
        add(ModItems.SAWDUST_BRIQUETTE.get(), "Брикет древесных опилок");
        add(ModItems.PEAT_BRIQUETTE.get(), "Торфяной брикет");
        add(ModItems.JETPACK_MODULAR.get(), "Модульный реактивный ранец");
        add("item.hbm_m.jetpack_modular.desc", "ПКМ — надеть, Shift+ПКМ — разобрать. Можно носить отдельно или как модуль брони.");
        add(ModItems.JETPACK_PART_TANK_COALGAS.get(), "Бак угольного бензина для ранца");
        add("item.hbm_m.jetpack_part_tank_coalgas.desc", "Вмещает 2 000 мБ угольного бензина. Скорость полёта: 75%");
        add(ModItems.JETPACK_PART_TANK_KEROSENE.get(), "Керосиновый бак для ранца");
        add("item.hbm_m.jetpack_part_tank_kerosene.desc", "Вмещает 4 000 мБ керосина. Скорость полёта: 100%");
        add(ModItems.JETPACK_PART_TANK_JETFUEL.get(), "Бак авиатоплива для ранца");
        add("item.hbm_m.jetpack_part_tank_jetfuel.desc", "Вмещает 8 000 мБ авиатоплива. Скорость полёта: 125%");
        add(ModItems.JETPACK_PART_EXTENSION_TANKS.get(), "Дополнительные баки для ранца");
        add("item.hbm_m.jetpack_part_extension_tanks.desc", "Добавляет 12 000 мБ объёма для топлива");
        add(ModItems.JETPACK_PART_THRUSTERS.get(), "Двигатели для ранца");
        add("item.hbm_m.jetpack_part_thrusters.desc", "Позволяет летать на тяге. Скорость: 100%, расход: 0.5 мБ/тик");
        add(ModItems.JETPACK_PART_THRUSTER_LARGE.get(), "Большой двигатель для ранца");
        add("item.hbm_m.jetpack_part_thruster_large.desc", "Позволяет летать на тяге. Скорость: 300%, расход: 2.5 мБ/тик");
        add(ModItems.JETPACK_PART_STABILIZER.get(), "Стабилизаторы для ранца");
        add("item.hbm_m.jetpack_part_stabilizer.desc", "Обеспечивает стабилизированный вертикальный полёт");
        add(ModItems.JETPACK_PART_WINGS.get(), "Крылья планера для ранца");
        add("item.hbm_m.jetpack_part_wings.desc", "Позволяет планировать в воздухе");
        add(ModItems.JETPACK_PART_WINGS_LMG.get(), "Крылья планера (лёгкие пулемёты)");
        add("item.hbm_m.jetpack_part_wings_lmg.desc", "Позволяет планировать. Два пулемёта 5.56мм с ленточным питанием");
        add(ModItems.JETPACK_PART_WINGS_HMG.get(), "Крылья планера (тяжёлые пулемёты)");
        add("item.hbm_m.jetpack_part_wings_hmg.desc", "Позволяет планировать. Два пулемёта .50 BMG с ленточным питанием");
        add(ModItems.JETPACK_PART_WINGS_LASER.get(), "Крылья планера (лазерные винтовки)");
        add("item.hbm_m.jetpack_part_wings_laser.desc", "Позволяет планировать. Две лазерные винтовки с ленточным питанием");
        add(ModItems.JETPACK_PART_WINGS_ROCKET.get(), "Крылья планера (самонаводящиеся ракеты)");
        add("item.hbm_m.jetpack_part_wings_rocket.desc", "Позволяет планировать. Вмещает 24 ракеты, перезарядка только на земле");
        add(ModItems.JETPACK_PART_WINGS_BOMB.get(), "Крылья планера (бомбодержатели)");
        add("item.hbm_m.jetpack_part_wings_bomb.desc", "Позволяет планировать. До двух мини-ядерных бомб, перезарядка только на земле");
        add("hbm.key.cycleJetpack", "Сменить режим ранца");
        add("hbm.key.throttleUp", "Увеличить тягу ранца");
        add("hbm.key.throttleDown", "Уменьшить тягу ранца");
        add("hbm.key.fireJetpack", "Огонь из оружия ранца");
        add("hbm.key.filmingMode", "Режим съёмки (скрыть HUD)");
        add("jetpack.tilt_controls", "Наклонное управление");
        add("jetpack.tilt_hover", "Наклонное зависание");
        add("jetpack.stabilizer_hover", "Стаб. зависание");
        add("jetpack.stabilizer", "Стабилизатор");
        add("jetpack.powered_glider", "Мотопланер");
        add("jetpack.glide", "Планирование");
        add(ModItems.NITER.get(), "Селитра");
        // Ориг. 4311 powder_coltan = "Очищенный танталит".
        add(ModItems.POWDER_COLTAN_PURE.get(), "Очищенный танталит");
        add(ModItems.POWDER_TEKTITE.get(), "Порошок тектита");
        add(ModItems.POWDER_IMPURE_OSMIRIDIUM.get(), "Порошок загрязнённого осмиридия");
        add(ModItems.POWDER_CHLOROPHYTE.get(), "Хлорофитовый порошок");
        add(ModItems.POWDER_TCALLOY.get(), "Порошок технециевой стали");
        add(ModItems.POWDER_POISON.get(), "Ядовитый порошок");
        add(ModItems.MOONSTONE.get(), "Лунный камень");
        // Замки-ключкарты (имена 1:1 из ru_RU.lang оригинала)
        add(ModItems.KEY_FAKE.get(), "Поддельный ключ");
        add(ModItems.KEY_KIT.get(), "Набор имитации ключей");
        add(ModItems.LITHIUM.get(), "Куб лития");
        add(ModItems.BEDROCK_ORE_BASE.get(), "Необработанная бедроковая руда");
        add(ModItems.BEDROCK_ORE_FRAGMENT_COAL.get(), "Фрагмент бедрок-руды (Уголь)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_LIGNITE.get(), "Фрагмент бедрок-руды (Лигнит)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_IRON.get(), "Фрагмент бедрок-руды (Железо)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_GOLD.get(), "Фрагмент бедрок-руды (Золото)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_REDSTONE.get(), "Фрагмент бедрок-руды (Красный камень)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_BAUXITE.get(), "Фрагмент бедрок-руды (Боксит)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_CRYOLITE.get(), "Фрагмент бедрок-руды (Криолит)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_ILMENITE.get(), "Фрагмент бедрок-руды (Ильменит)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_URANIUM.get(), "Фрагмент бедрок-руды (Уран)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_U238.get(), "Фрагмент бедрок-руды (Уран-238)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_PO210.get(), "Фрагмент бедрок-руды (Полоний-210)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_TC99.get(), "Фрагмент бедрок-руды (Технеций-99)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_TITANIUM.get(), "Фрагмент бедрок-руды (Титан)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_TUNGSTEN.get(), "Фрагмент бедрок-руды (Вольфрам)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_ALUMINIUM.get(), "Фрагмент бедрок-руды (Алюминий)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_BISMUTH.get(), "Фрагмент бедрок-руды (Висмут)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_NEODYMIUM.get(), "Фрагмент бедрок-руды (Неодим)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_NIOBIUM.get(), "Фрагмент бедрок-руды (Ниобий)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_BERYLLIUM.get(), "Фрагмент бедрок-руды (Бериллий)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_COBALT.get(), "Фрагмент бедрок-руды (Кобальт)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_BORON.get(), "Фрагмент бедрок-руды (Бор)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_BORAX.get(), "Фрагмент бедрок-руды (Бура)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_ZIRCONIUM.get(), "Фрагмент бедрок-руды (Цирконий)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_SODIUM.get(), "Фрагмент бедрок-руды (Натрий)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_STRONTIUM.get(), "Фрагмент бедрок-руды (Стронций)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_LITHIUM.get(), "Фрагмент бедрок-руды (Литий)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_SULFUR.get(), "Фрагмент бедрок-руды (Сера)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_FLUORITE.get(), "Фрагмент бедрок-руды (Флюорит)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_CHLOROCALCITE.get(), "Фрагмент бедрок-руды (Хлоркальцит)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_CINNABAR.get(), "Фрагмент бедрок-руды (Киноварь)");

        add("item.hbm_m.bedrock_ore.grade.base.name", "Бедроковая руда (%s)");
        add("item.hbm_m.bedrock_ore.grade.base_roasted.name", "Обожжённая бедроковая руда (%s)");
        add("item.hbm_m.bedrock_ore.grade.base_washed.name", "Промытая бедроковая руда (%s)");
        add("item.hbm_m.bedrock_ore.grade.primary.name", "Бедроковая руда (%s), первичная фракция");
        add("item.hbm_m.bedrock_ore.grade.primary_roasted.name", "Бедроковая руда (%s), обожжённая первичная фракция");
        add("item.hbm_m.bedrock_ore.grade.primary_sulfuric.name", "Бедроковая руда (%s), серная первичная фракция");
        add("item.hbm_m.bedrock_ore.grade.primary_nosulfuric.name", "Бедроковая руда (%s), отделённая серная первичная фракция");
        add("item.hbm_m.bedrock_ore.grade.primary_solvent.name", "Бедроковая руда (%s), растворённая первичная фракция");
        add("item.hbm_m.bedrock_ore.grade.primary_nosolvent.name", "Бедроковая руда (%s), отделённая растворенная первичная фракция");
        add("item.hbm_m.bedrock_ore.grade.primary_rad.name", "Бедроковая руда (%s), очищенная первичная фракция");
        add("item.hbm_m.bedrock_ore.grade.primary_norad.name", "Бедроковая руда (%s), отделённая очищенная первичная фракция");
        add("item.hbm_m.bedrock_ore.grade.primary_first.name", "Бедроковая руда (%s), первичная фракция, большой вес");
        add("item.hbm_m.bedrock_ore.grade.primary_second.name", "Бедроковая руда (%s), первичная фракция, малый вес");
        add("item.hbm_m.bedrock_ore.grade.crumbs.name", "Куски бедроковой руды (%s)");
        add("item.hbm_m.bedrock_ore.grade.sulfuric_byproduct.name", "Бедроковая руда (%s), серная побочка");
        add("item.hbm_m.bedrock_ore.grade.sulfuric_roasted.name", "Бедроковая руда (%s), обожжённая серная побочка");
        add("item.hbm_m.bedrock_ore.grade.sulfuric_arc.name", "Бедроковая руда (%s), переплавленная серная побочка");
        add("item.hbm_m.bedrock_ore.grade.sulfuric_washed.name", "Бедроковая руда (%s), промытая серная побочка");
        add("item.hbm_m.bedrock_ore.grade.solvent_byproduct.name", "Бедроковая руда (%s), растворённая побочка");
        add("item.hbm_m.bedrock_ore.grade.solvent_roasted.name", "Бедроковая руда (%s), обожжённая растворенная побочка");
        add("item.hbm_m.bedrock_ore.grade.solvent_arc.name", "Бедроковая руда (%s), переплавленная растворенная побочка");
        add("item.hbm_m.bedrock_ore.grade.solvent_washed.name", "Бедроковая руда (%s), промытая растворенная побочка");
        add("item.hbm_m.bedrock_ore.grade.rad_byproduct.name", "Бедроковая руда (%s), очищенная побочка");
        add("item.hbm_m.bedrock_ore.grade.rad_roasted.name", "Бедроковая руда (%s), обожжённая очищенная побочка");
        add("item.hbm_m.bedrock_ore.grade.rad_arc.name", "Бедроковая руда (%s), переплавленная очищенная побочка");
        add("item.hbm_m.bedrock_ore.grade.rad_washed.name", "Бедроковая руда (%s), промытая очищенная побочка");
        add("item.hbm_m.bedrock_ore.trait.arc", "§6Дуговая плавка");
        add("item.hbm_m.bedrock_ore.trait.centrifuged", "§9Центрифугированный");
        add("item.hbm_m.bedrock_ore.trait.rad", "§aОбработанный высокоэффективным растворителем");
        add("item.hbm_m.bedrock_ore.trait.roasted", "§eОбжиг в коксовой печи");
        add("item.hbm_m.bedrock_ore.trait.solvent", "§fОбработанный растворителем");
        add("item.hbm_m.bedrock_ore.trait.sulfuric", "§6Обработанный серной кислотой");
        add("item.hbm_m.bedrock_ore.trait.washed", "§bПромытый в окислителе водой");
        add("item.hbm_m.bedrock_ore.type.actinide.name", "Актинидная");
        add("item.hbm_m.bedrock_ore.type.crystal.name", "Кристаллическая");
        add("item.hbm_m.bedrock_ore.type.heavy.name", "Тяжёлая металлическая");
        add("item.hbm_m.bedrock_ore.type.light.name", "Лёгкая металлическая");
        add("item.hbm_m.bedrock_ore.type.nonmetal.name", "Неметаллическая");
        add("item.hbm_m.bedrock_ore.type.rare.name", "Редкоземельная");
        add("item.hbm_m.ore_density_scanner.verypoor", "Очень бедный");
        add("item.hbm_m.ore_density_scanner.poor", "Бедный");
        add("item.hbm_m.ore_density_scanner.low", "Низкий");
        add("item.hbm_m.ore_density_scanner.moderate", "Средний");
        add("item.hbm_m.ore_density_scanner.high", "Высокий");
        add("item.hbm_m.ore_density_scanner.veryhigh", "Очень высокий");
        add("item.hbm_m.ore_density_scanner.excellent", "Избыток");
        add(ModItems.BEDROCK_ORE_FRAGMENT_SILICON.get(), "Фрагмент бедрок-руды (Silicon)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_RARE_EARTH.get(), "Фрагмент бедрок-руды (Rare Earth)");
        // Дозарегистрированные 13 фрагментов бедрок-руды
        add(ModItems.BEDROCK_ORE_FRAGMENT_DIAMOND.get(), "Фрагмент бедрок-руды (Diamond)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_THORIUM.get(), "Фрагмент бедрок-руды (Thorium)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_RA226.get(), "Фрагмент бедрок-руды (Radium-226)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_COPPER.get(), "Фрагмент бедрок-руды (Copper)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_LEAD.get(), "Фрагмент бедрок-руды (Lead)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_TANTALIUM.get(), "Фрагмент бедрок-руды (Tantalium)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_EMERALD.get(), "Фрагмент бедрок-руды (Emerald)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_LANTHANIUM.get(), "Фрагмент бедрок-руды (Lanthanium)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_SODALITE.get(), "Фрагмент бедрок-руды (Sodalite)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_KNO.get(), "Фрагмент бедрок-руды (KNO)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_PHOSPHORUS.get(), "Фрагмент бедрок-руды (Phosphorus)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_MOLYSITE.get(), "Фрагмент бедрок-руды (Molysite)");
        add(ModItems.BEDROCK_ORE_FRAGMENT_ASBESTOS.get(), "Фрагмент бедрок-руды (Asbestos)");
        // Прочие дозарегистрированные предметы Parts
        add(ModItems.POWDER_POWER.get(), "Энерго-порошок");   // item.powder_power.name оригинала
        add(ModItems.FULLERENE.get(), "Фуллерен");            // item.powder_ash.fullerene.name оригинала
        add(ModItems.CRYOLITE_CHUNK.get(), "Кусок криолита"); // item.chunk_ore.cryolite.name оригинала
        add(ModItems.BALL_TNT.get(), "Взрывчатка");
        add(ModItems.BOLT_STEEL.get(), "Стержень (Сталь)");          // boltntm = "Стержень (%s)" + hbmmat.steel
        add(ModItems.BOLT_LEAD.get(), "Стержень (Свинец)");           // hbmmat.lead
        add(ModItems.BOLT_TUNGSTEN.get(), "Стержень (Вольфрам)");     // hbmmat.tungsten
        add(ModItems.BOLT_DURA_STEEL.get(), "Стержень (Быстрорежущая сталь)"); // boltntm-паттерн + hbmmat.durasteel оригинала
        // Ориг. item.powder_fire.name/.desc (ru_RU.lang).
        add("item.hbm_m.fire_powder", "Красный фосфор");
        // Ключи matshape.* оригинала (ru_RU.lang 1587-1594) — тултип количества ScrapItem.
        add("matshape.block", "Блок %s");
        add("matshape.blocks", "Блоки %s");
        add("matshape.ingot", "Слиток %s");
        add("matshape.ingots", "Слитки %s");
        add("matshape.nugget", "Самородок %s");
        add("matshape.nuggets", "Самородки %s");
        add("matshape.quantum", "Кванта %s");
        add("matshape.quanta", "Кванта %s");
        add("tooltip.hbm_m.fire_powder.desc1", "Используется в многоцелевых бомбах:");
        add("tooltip.hbm_m.fire_powder.desc2", "Зажигательные бомбы - это весело!");
        // Ориг. item.rag.name/.desc (ru_RU.lang, ItemRag.addInformation).
        add(ModItems.RAG.get(), "Тряпка");
        add("tooltip.hbm_m.rag.desc1", "Бросьте в воду, чтобы намочить.");
        add("tooltip.hbm_m.rag.desc2", "Нажмите ПКМ, чтобы помочиться на тряпку.");
        add(ModItems.INGOT_DURA_STEEL.get(), "Слиток быстрорежущей стали"); // item.ingot_dura_steel.name оригинала
        add(ModItems.INGOT_TUNGSTEN_CARBIDE.get(), "Карбид-вольфрамовый слиток"); // item.ingot_tungsten_carbide.name оригинала
        add(ModItems.CANNED_ASBESTOS.get(), "Консервированный асбест");
        add(ModItems.CANNED_ASS.get(), "Консервированная задница");
        add(ModItems.CANNED_BARK.get(), "Консервированная кора");
        add(ModItems.CANNED_BEEF.get(), "Консервированная говядина");
        add(ModItems.CANNED_BHOLE.get(), "Консервированная чёрная дыра");
        add("item.hbm_m.canned_bhole.desc", "Сделано из настоящих сингулярностей. Нет, правда.");
        add(ModItems.CANNED_CHEESE.get(), "Консервированный сыр");
        add(ModItems.CANNED_CHINESE.get(), "Консервированное китайское блюдо");
        add(ModItems.CANNED_DIESEL.get(), "Консервированный дизель");
        add(ModItems.CANNED_FIST.get(), "Консервированный кулак");
        add(ModItems.CANNED_FRIED.get(), "Жареная консерва");
        add(ModItems.CANNED_HOTDOGS.get(), "Консервированные хот-доги");
        add(ModItems.CANNED_JIZZ.get(), "Консервированное жеребцовое молочко");
        add(ModItems.CANNED_KEROSENE.get(), "Консервированный керосин");
        add(ModItems.CANNED_LEFTOVERS.get(), "Консервированные остатки");
        add(ModItems.CANNED_MILK.get(), "Консервированное молоко");
        add(ModItems.CANNED_MYSTERY.get(), "Консервированная загадка");
        add(ModItems.CANNED_NAPALM.get(), "Консервированный напалм");
        add(ModItems.CANNED_OIL.get(), "Консервированная нефть");
        add(ModItems.CANNED_PASHTET.get(), "Консервированный паштет");
        add(ModItems.CANNED_PIZZA.get(), "Консервированная пицца");
        add(ModItems.CANNED_RECURSION.get(), "Консервированная рекурсия");
        add(ModItems.CANNED_SPAM.get(), "Консервированный спам");
        add(ModItems.CANNED_STEW.get(), "Консервированное рагу");
        add(ModItems.CANNED_TOMATO.get(), "Консервированный томат");
        add(ModItems.CANNED_TUNA.get(), "Консервированный тунец");
        add(ModItems.CANNED_TUBE.get(), "Консервированная трубка");
        add(ModItems.CANNED_YOGURT.get(), "Консервированный йогурт");
        add(ModItems.CAN_BEPIS.get(), "Напиток Бепис");
        add(ModItems.CAN_BREEN.get(), "Напиток Breen");
        add(ModItems.CAN_CREATURE.get(), "Напиток Creature");
        add(ModItems.CAN_EMPTY.get(), "Пустая банка");
        add(ModItems.CAN_KEY.get(), "Консервный нож");
        add(ModItems.CAN_LUNA.get(), "Напиток Luna");
        add(ModItems.CAN_MRSUGAR.get(), "Напиток Mrsugar");
        add(ModItems.CAN_MUG.get(), "Напиток Mug");
        add(ModItems.CAN_OVERCHARGE.get(), "Напиток Overcharge");
        add(ModItems.CAN_REDBOMB.get(), "Напиток RedBomb");
        add(ModItems.CAN_SMART.get(), "Напиток Smart");


        add(ModItems.QUANTUM_CHIP.get(), "Квантовый чип");
        add(ModItems.QUANTUM_CIRCUIT.get(), "Квантовая микросхема");
        add(ModItems.QUANTUM_COMPUTER.get(), "Квантовый компьютер");
        add(ModItems.SILICON_CIRCUIT.get(), "Опечатанная кремниевая пластина");
        add(ModItems.BISMOID_CHIP.get(), "Передовой микрочип");
        add(ModItems.BISMOID_CIRCUIT.get(), "Передовая микросхема");
        add(ModItems.CONTROLLER_CHASSIS.get(), "Корпус контроллера");
        add(ModItems.CONTROLLER.get(), "Контроллер");
        add(ModItems.CONTROLLER_ADVANCED.get(), "Продвинутый контроллер");
        add(ModItems.CAPACITOR_BOARD.get(), "Конденсаторная плата");
        add(ModItems.CAPACITOR_TANTALUM.get(), "Танталовый конденсатор");
        add(ModItems.ANALOG_CIRCUIT.get(), "Аналоговая плата");
        add(ModItems.INTEGRATED_CIRCUIT.get(), "Интегральная схема");
        add(ModItems.ADVANCED_CIRCUIT.get(), "Военная микросхема");
        add(ModItems.MICROCHIP.get(), "Микрочип");
        add(ModItems.ATOMIC_CLOCK.get(), "Атомные часы");
        add(ModItems.VACUUM_TUBE.get(), "Вакуумная трубка");
        add(ModItems.CAPACITOR.get(), "Конденсатор");
        add(ModItems.PCB.get(), "Печатная плата");
        add(ModItems.INSULATOR.get(), "Изолятор");
        add(ModMaterialItems.item(ModMaterials.SILICON, MaterialShape.NUGGET), "Самородок кремния");
        add(ModMaterialItems.item(ModMaterials.TANTALIUM, MaterialShape.NUGGET), "Самородок тантала");
        add(ModMaterialItems.item(ModMaterials.SILICON, MaterialShape.BILLET), "Заготовка кремния");
        add(ModMaterialItems.item(ModMaterials.GH336, MaterialShape.INGOT), "Слиток гиорсия-336");
        add(ModMaterialItems.item(ModMaterials.GH336, MaterialShape.BILLET), "Заготовка гиорсия-336");
        add(ModMaterialItems.item(ModMaterials.GH336, MaterialShape.NUGGET), "Самородок гиорсия-336");

        add(ModItems.BATTLE_GEARS.get(), "Боевые детали");
        add(ModItems.BATTLE_CASING.get(), "Боевой корпус");
        add(ModItems.BATTLE_COUNTER.get(), "Боевой блок управления");
        add(ModItems.BATTLE_SENSOR.get(), "Боевой сенсор");
        add(ModItems.BATTLE_MODULE.get(), "Боевой модуль");
        add(ModItems.METAL_ROD.get(), "Металлический стержень");
        add(ModItems.STRAWBERRY.get(), "Клубника");
        add(ModMaterialItems.item(ModMaterials.GOLD, MaterialShape.PLATE), "Золотая пластина");
        add(ModMaterialItems.item(ModMaterials.GUNMETAL, MaterialShape.PLATE), "Пластина пушечной бронзы");
        add(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.PLATE), "Титановая пластина");
        add(ModMaterialItems.item(ModMaterials.GUNSTEEL, MaterialShape.PLATE), "Пластина оружейной стали");
        add(ModMaterialItems.item(ModMaterials.WEAPONSTEEL, MaterialShape.PLATE), "Пластина боевой стали");
        add(ModMaterialItems.item(ModMaterials.IRON, MaterialShape.PLATE), "Железная пластина");
        add(ModItems.PLATE_KEVLAR.get(), "Кевларовая пластина");
        add(ModMaterialItems.item(ModMaterials.LEAD, MaterialShape.PLATE), "Свинцовая пластина");
        add(ModItems.PLATE_MIXED.get(), "Композитная пластина");
        add(ModItems.PLATE_PAA.get(), "Пластина сплава РаА");
        add(ModMaterialItems.item(ModMaterials.SATURNITE, MaterialShape.PLATE), "Сатурнитовая пластина");
        add(ModMaterialItems.item(ModMaterials.SCHRABIDIUM, MaterialShape.PLATE), "Шрабидиевая пластина");
        add(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE), "Стальная пластина");
        add(ModMaterialItems.item(ModMaterials.ADVANCED_ALLOY, MaterialShape.PLATE), "Пластина из продвинутого сплава");
        add(ModMaterialItems.item(ModMaterials.ALUMINUM, MaterialShape.PLATE), "Алюминиевая пластина");
        add(ModMaterialItems.item(ModMaterials.COPPER, MaterialShape.PLATE), "Медная пластина");
        add(ModMaterialItems.item(ModMaterials.BISMUTH, MaterialShape.PLATE), "Висмутовая пластина");
        add(ModItems.PLATE_ARMOR_AJR.get(), "Броневая пластина AJR");
        add(ModItems.PLATE_ARMOR_DNT.get(), "Броневая пластина DNT");
        add(ModItems.PLATE_ARMOR_DNT_RUSTED.get(), "Ржавая броневая пластина DNT");
        add(ModItems.PLATE_ARMOR_FAU.get(), "Броневая пластина FAU");
        add(ModItems.PLATE_ARMOR_HEV.get(), "Броневая пластина HEV");
        add(ModItems.PLATE_ARMOR_LUNAR.get(), "Лунная броневая пластина");
        add(ModItems.PLATE_ARMOR_TITANIUM.get(), "Титановая броневая пластина");
        add(ModItems.PLATE_CAST.get(), "Литая пластина");
        add(ModItems.PLATE_CAST_ALT.get(), "Альтернативная литая пластина");
        add(ModMaterialItems.item(ModMaterials.BISMUTH, MaterialShape.PLATE_CAST), "Висмутовая литая пластина");
        add(ModItems.PLATE_CAST_DARK.get(), "Тёмная литая пластина");
        add(ModMaterialItems.item(ModMaterials.COMBINE_STEEL, MaterialShape.PLATE), "Пластина из комбинированной стали");
        add(ModMaterialItems.item(ModMaterials.DURA_STEEL, MaterialShape.PLATE), "Пластина из прочной стали");
        add(ModItems.PLATE_DALEKANIUM.get(), "Далеканиевая пластина");
        add(ModMaterialItems.item(ModMaterials.DESH, MaterialShape.PLATE), "Дешевая пластина");
        add(ModMaterialItems.item(ModMaterials.DINEUTRONIUM, MaterialShape.PLATE), "Динейтрониевая пластина");
        add(ModMaterialItems.item(ModMaterials.EUPHEMIUM, MaterialShape.PLATE), "Эуфемиевая пластина");
        add(ModItems.PLATE_FUEL_MOX.get(), "Топливная пластина MOX");
        add(ModItems.PLATE_FUEL_PU238BE.get(), "Топливная пластина Pu-238/Be");
        add(ModItems.PLATE_FUEL_PU239.get(), "Топливная пластина Pu-239");
        add(ModItems.PLATE_FUEL_RA226BE.get(), "Топливная пластина Ra-226/Be");
        add(ModItems.PLATE_FUEL_SA326.get(), "Топливная пластина SA-326");
        add(ModItems.PLATE_FUEL_U233.get(), "Топливная пластина U-233");
        add(ModItems.PLATE_FUEL_U235.get(), "Топливная пластина U-235");


        add("item.hbm_m.firebrick", "Шамотный кирпич");
        add("item.hbm_m.uranium_raw", "Рудный уран");
        add("item.hbm_m.tungsten_raw", "Рудный вольфрам");
        add("item.hbm_m.titanium_raw", "Рудный титан");
        add("item.hbm_m.thorium_raw", "Рудный торий");
        add("item.hbm_m.lead_raw", "Рудный свинец");
        add("item.hbm_m.cobalt_raw", "Рудный кобальт");
        add("item.hbm_m.beryllium_raw", "Рудный бериллий");
        add("item.hbm_m.aluminum_raw", "Рудный алюминий");
        add("item.hbm_m.sulfur", "Сера");
        add("item.hbm_m.rareground_ore_chunk", "Кусок редкоземельной руды");
        add("item.hbm_m.lignite", "Бурый уголь");
        add("item.hbm_m.fluorite", "Флюорит");
    
        // КРИСТАЛЛЫ
        add("item.hbm_m.crystal_aluminium", "Алюминиевый кристалл");
        add("item.hbm_m.crystal_beryllium", "Бериллиевый кристалл");
        add("item.hbm_m.crystal_charred", "Обугленный кристалл");
        add("item.hbm_m.crystal_cinnebar", "Киноварный кристалл");
        add("item.hbm_m.crystal_coal", "Углеродный кристалл");
        add("item.hbm_m.crystal_cobalt", "Кобальтовый кристалл");
        add("item.hbm_m.crystal_copper", "Медный кристалл");
        add("item.hbm_m.crystal_diamond", "Алмазный кристалл");
        add("item.hbm_m.crystal_fluorite", "Кристалл флюорита");
        add("item.hbm_m.crystal_gold", "Кристалл золота");
        add("item.hbm_m.crystal_hardened", "Упрочнённый кристалл");
        add("item.hbm_m.crystal_horn", "Кристальный рог");
        // Parts-вкладка: недостающие переводы (по ru_RU.lang оригинала)
        add("item.hbm_m.asbestos_cloth", "Огнеупорная ткань");
        add("item.hbm_m.assembly_nuke", "Оболочка ядерного минизаряда");
        add("item.hbm_m.ballistite", "Баллистит");
        add("item.hbm_m.ball_dynamite", "Динамит");
        add("item.hbm_m.ball_fireclay", "Шамотная глина");
        add("item.hbm_m.ball_resin", "Латекс");
        add("item.hbm_m.ball_tatb", "TATB");
        add("item.hbm_m.biomass", "Биомасса");
        add("item.hbm_m.biomass_compressed", "Сжатая биомасса");
        add("item.hbm_m.bio_wafer", "Вафля из водорослей");
        add("item.hbm_m.blade_meteorite", "Метеоритное лезвие");
        add("item.hbm_m.blade_tungsten", "Усиленная вольфрамом лопасть");
        add("item.hbm_m.bolt_spike", "Железнодорожный гвоздь");
        add("item.hbm_m.billet_uzh", "Заготовка уран-гидрид циркония");
        add("item.hbm_m.bottle_mercury", "Пузырёк ртути");
        add("item.hbm_m.catalyst_clay", "Глинистый катализатор");
        add("item.hbm_m.centrifuge_element", "Элемент центрифуги");
        add("item.hbm_m.chlorine_pinwheel", "Хлорная вертушка");
        add("item.hbm_m.cinnebar", "Киноварь");
        add("item.hbm_m.coal_infernal", "Адский уголь");
        add("item.hbm_m.cordite", "Кордит");
        add("item.hbm_m.deuterium_filter", "Дейтериевый фильтр");
        add("item.hbm_m.ducttape", "Скотч");
        add("item.hbm_m.dysfunctional_reactor", "Нерабочий ядерный реактор");
        add("item.hbm_m.entanglement_kit", "Комплект для квантового запутывания");
        add("item.hbm_m.filter_coal", "Фильтр с активированным углём");
        add("item.hbm_m.fins_big_steel", "Большие стальные рёбра решётки");
        add("item.hbm_m.fins_flat", "Плоский стальной кожух");
        add("item.hbm_m.fins_quad_titanium", "Маленькие титановые рёбра");
        add("item.hbm_m.fins_small_steel", "Малые стальные рёбра решётки");
        add("item.hbm_m.fins_tri_steel", "Большие стальные рёбра");
        add("item.hbm_m.flame_conspiracy", "Конспирологическая теория");
        add("item.hbm_m.flame_opinion", "Собственное мнение");
        add("item.hbm_m.flame_politics", "Политическая тема");
        add("item.hbm_m.flywheel_beryllium", "Бериллиевый маховик");
        add("item.hbm_m.fragment_actinium", "Актиниевый-227 осколок");
        add("item.hbm_m.fragment_boron", "Борный осколок");
        add("item.hbm_m.fragment_cerium", "Цериевый осколок");
        add("item.hbm_m.fragment_cobalt", "Кобальтовый осколок");
        add("item.hbm_m.fragment_coltan", "Колтан");
        add("item.hbm_m.fragment_lanthanium", "Лантановый осколок");
        add("item.hbm_m.fragment_meteorite", "Метеоритный осколок");
        add("item.hbm_m.fragment_neodymium", "Неодимовый осколок");
        add("item.hbm_m.fragment_niobium", "Ниобиевый осколок");
        add("item.hbm_m.fuel_tank_large", "Большой топливный бак");
        add("item.hbm_m.fuel_tank_medium", "Средний топливный бак");
        add("item.hbm_m.fuel_tank_small", "Малый топливный бак");
        add("item.hbm_m.gear_large", "Большая шестерня");
        add("item.hbm_m.gem_alexandrite", "Александрит");
        add("item.hbm_m.gem_rad", "Радиоактивный самоцвет");
        add("item.hbm_m.gem_sodalite", "Содалит");
        add("item.hbm_m.gem_tantalium", "Поликристалл тантала");
        add("item.hbm_m.gem_volcanic", "Вулканический самоцвет");
        add("item.hbm_m.hazmat_cloth", "Защитная ткань");
        add("item.hbm_m.hazmat_cloth_grey", "Освинцованная защитная ткань");
        add("item.hbm_m.hazmat_cloth_red", "Дополнительная защитная ткань");
        add("item.hbm_m.ingot_aluminium", "Алюминиевый слиток");
        add("item.hbm_m.launch_code", "Код запуска");
        add("item.hbm_m.launch_code_piece", "Кусок кода запуска");
        add("item.hbm_m.launch_key", "Ключ запуска");
        add("item.hbm_m.lignite_powder", "Порошок бурого угля");
        add("item.hbm_m.malachite_chunk", "Кусок малахита");
        add("item.hbm_m.ilmenite_chunk", "Кусок ильменита");
        add("item.hbm_m.missile_assembly", "Сборка малой ракеты");
        add("item.hbm_m.molysite", "Молизит");
        add("item.hbm_m.neutron_reflector", "Отражатель нейтронов");
        add("item.hbm_m.nitra", "Нитра");
        add("item.hbm_m.nitra_small", "Кучка нитры");
        add("item.hbm_m.nuclear_waste", "Ядерные отходы");
        add("item.hbm_m.nuclear_waste_tiny", "Маленькая кучка ядерных отходов");
        add("item.hbm_m.nuclear_waste_vitrified", "Остеклованные ядерные отходы");
        add("item.hbm_m.nuclear_waste_vitrified_tiny", "Кучка остеклованных ядерных отходов");
        add("item.hbm_m.nugget_mercury", "Капля ртути");
        add("item.hbm_m.nugget_mercury_tiny", "Маленькая капля ртути");
        add("item.hbm_m.pedestal_steel", "Стальная стойка");
        add("item.hbm_m.pellet_cluster", "Взрывчатые гранулы");
        add("item.hbm_m.pellet_gas", "Ядовитый газовый баллон");
        add("item.hbm_m.photo_panel", "Фотоэлектрическая панель");
        add("item.hbm_m.pipes_steel", "Стальные трубы");
        // plate_aluminium уже добавлен через ModMaterialItems.item(ALUMINUM, PLATE) — дубль удалён
        add("item.hbm_m.powder_chlorocalcite", "Хлоркальцит");
        add("item.hbm_m.powder_sodium", "Натрий");
        add("item.hbm_m.rag_damp", "Влажная тряпка");
        add("item.hbm_m.rag_piss", "Пропитанная мочой тряпка");
        add("item.hbm_m.reactor_core", "Активная зона реактора-размножителя");
        add("item.hbm_m.ring_starmetal", "§9Кольцо из Звёздного металла§r");
        add("item.hbm_m.rocket_fuel", "Твёрдое топливо (Ракетное)");
        add("item.hbm_m.rtg_unit", "РИТЭГ-элемент");
        add("item.hbm_m.rune_blank", "Пустая каталитическая матрица");
        add("item.hbm_m.rune_dagaz", "Сбалансированная каталитическая матрица");
        add("item.hbm_m.rune_hagalaz", "Грубая каталитическая матрица");
        add("item.hbm_m.rune_isa", "Охлаждающая каталитическая матрица");
        add("item.hbm_m.rune_jera", "Мультипликативная каталитическая матрица");
        add("item.hbm_m.rune_thurisaz", "Аддитивная каталитическая матрица");
        add("item.hbm_m.safety_fuse", "Фитиль");
        add("item.hbm_m.sawblade", "Лезвие пилорамы");
        add("item.hbm_m.seg_10", "Коннектор 10-го размера");
        add("item.hbm_m.seg_15", "Коннектор 15-го размера");
        add("item.hbm_m.seg_20", "Коннектор 20-го размера");
        add("item.hbm_m.shell_aluminum", "Алюминиевая гильза");
        add("item.hbm_m.shell_copper", "Медная гильза");
        add("item.hbm_m.shell_steel", "Стальная гильза");
        add("item.hbm_m.shell_titanium", "Титановая гильза");
        add("item.hbm_m.shimmer_axe_head", "Тяжёлое лезвие топора");
        add("item.hbm_m.shimmer_handle", "Усиленная полимерная ручка");
        add("item.hbm_m.shimmer_head", "Тяжёлая головка молота");
        add("item.hbm_m.solid_fuel", "Твёрдое топливо");
        add("item.hbm_m.solid_fuel_bf", "Твёрдое топливо (Жар-пламя)");
        add("item.hbm_m.solid_fuel_presto", "Топливное полено");
        add("item.hbm_m.solid_fuel_presto_bf", "Топливное полено (Жар-пламя)");
        add("item.hbm_m.solid_fuel_presto_triplet", "Сжатые топливные поленья");
        add("item.hbm_m.solid_fuel_presto_triplet_bf", "Сжатые топливные поленья (Жар-пламя)");
        add("item.hbm_m.sphere_steel", "Стальная сфера");
        add("item.hbm_m.tank_steel", "Стальной бак");
        add("item.hbm_m.thruster_large", "Большой двигатель");
        add("item.hbm_m.thruster_medium", "Средний двигатель");
        add("item.hbm_m.thruster_nuclear", "Ядерный ракетный двигатель LV-N");
        add("item.hbm_m.thruster_small", "Малый двигатель");
        add("item.hbm_m.trinitite", "Тринитит");
        add("item.hbm_m.turbine_tungsten", "Усиленные лопасти турбовентилятора");
        add("item.hbm_m.waste_mox", "Обеднённое топливо (МОКС)");
        add("item.hbm_m.waste_plutonium", "Обеднённое топливо (Топливный плутоний)");
        add("item.hbm_m.waste_schrabidium", "Обеднённое топливо (Шрабидий)");
        add("item.hbm_m.waste_thorium", "Обеднённое топливо (Топливный торий)");
        add("item.hbm_m.waste_uranium", "Обеднённое топливо (Топливный уран)");
        add("item.hbm_m.waste_zfb_mox", "Обеднённое топливо (ЦБР МОКС)");
        add("item.hbm_m.wiring_red_copper", "Моток провода");
        add("item.hbm_m.wrench", "Газовый ключ");
        add("tooltip.hbm_m.crystal_charred.desc1", "Высококачественный силикат, слегка обожжённый.");
        add("tooltip.hbm_m.crystal_horn.desc1", "Не настоящий рог.");
        add("item.hbm_m.crystal_iron", "Кристалл железа");
        add("item.hbm_m.crystal_lapis", "Кристалл лазурита");
        add("item.hbm_m.crystal_lead", "Кристалл свинца");
        add("item.hbm_m.crystal_lithium", "Кристалл лития");
        add("item.hbm_m.crystal_niter", "Кристалл селитры");
        add("item.hbm_m.crystal_osmiridium", "Кристалл осмиридия");
        add("item.hbm_m.crystal_phosphorus", "Кристалл фосфора");
        add("item.hbm_m.crystal_plutonium", "Кристалл плутония");
        add("item.hbm_m.crystal_pulsar", "Импульсный кристалл");
        add("item.hbm_m.crystal_rare", "Кристалл редкоземельного металла");
        add("item.hbm_m.crystal_redstone", "Редстоуновый кристалл");
        add("item.hbm_m.crystal_schrabidium", "Шрабидиевый кристалл");
        add("item.hbm_m.crystal_schraranium", "Кристалл шрарания");
        add("item.hbm_m.crystal_starmetal", "Кристалл звёздного металла");
        add("item.hbm_m.crystal_sulfur", "Кристалл серы");
        add("item.hbm_m.crystal_thorium", "Кристалл тория");
        add("item.hbm_m.crystal_titanium", "Кристалл титана");
        add("item.hbm_m.crystal_trixite", "Кристалл триксита");
        add("item.hbm_m.crystal_tungsten", "Кристалл вольфрама");
        add("item.hbm_m.crystal_uranium", "Кристалл урана");
        add("item.hbm_m.crystal_virus", "Кристалл вируса");
        add("item.hbm_m.crystal_xen", "Ксеноновый кристалл");

        add("item.hbm_m.blueprint_folder", "Папка шаблонов");
        add("chem.hydrogen", "Водород");
        add("chem.hydrogencoke", "Водород из кокса");
        add("chem.oxygen", "Кислород");
        add("chem.xenon", "Ксенон");
        add("chem.helium3", "Гелий-3");
        add("chem.ethanol", "Этанол");
        add("chem.biogas", "Биогаз");
        add("chem.biofuel", "Переэтерификация биотоплива");
        add("chem.reoil", "Регенерированное масло");
        add("chem.gasoline", "Газолин");
        add("chem.tarsand", "Битум из битуминозного песка");
        add("chem.meatprocessing", "Переработка мяса глифидов");
        add("chem.deshcracked", "Деш-слиток из крекированной нефти");
        add("chem.lightconstruction", "Облегчённый авиационный композит");
        add("chem.carboncarbon", "Авиационный композит из углеволокна");
        add("chem.xenonoxy", "Ксенон (Охлаждённый)");
        add("chem.aggregate", "Мгновенный агрегат");
        add("chem.birkeland", "Азотная кислота из воздуха");
        add("chem.biooilsolidfuel", "Твёрдое топливо из нефти и биомассы");
        add("chem.biosolidfuel", "Твёрдое топливо из биомассы");
        add("chem.coallube", "Моторное масло из креозота");
        add("chem.heavylube", "Моторное масло из тяжёлой нефти");
        add("chem.oilelectrodes", "Мгновенные электроды (Мазут)");
        add("chem.lubeelectrodes", "Мгновенные электроды (Моторное масло)");
        add("item.hbm_m.blueprints.copy", "ПКМ — скопировать (нужна бумага)");
        add("item.hbm_m.blueprints.secret", "Нельзя скопировать!");
        add("item.hbm_m.blueprint_folder.named", "Папка шаблонов машин");
        add("item.hbm_m.blueprint_folder.empty", "Пустая папка");
        add("item.hbm_m.blueprint_folder.obsolete", "Устаревший шаблон (группа удалена)");
        add("item.hbm_m.blueprint_folder.desc", "Вставьте в Сборочную машину для разблокировки рецептов");
        add("item.hbm_m.blueprint_folder.recipes", "Содержит рецепты:");
        add("gui.hbm_m.recipe_from_group", "Из группы:");
        
        add("sounds.hbm_m.radaway_use", "Использование антирадина");
        
        
        add("armorMod.applicableTo", "Применяется к:");
        add("armorMod.all", "Всему");
        add("armorMod.helmets", "Шлему");
        add("armorMod.chestplates", "Нагруднику");
        add("armorMod.leggings", "Поножам");
        add("armorMod.boots", "Ботинкам");
        add("armorMod.insertHere", "Вставьте броню, чтобы её модифицировать...");
        add("armorMod.type.helmet", "Шлем");
        add("armorMod.type.chestplate", "Нагрудник");
        add("armorMod.type.leggings", "Поножи");
        add("armorMod.type.boots", "Ботинки");
        add("armorMod.type.servo", "Сервоприводы");
        add("armorMod.type.cladding", "Обшивка");
        add("armorMod.type.insert", "Пластина");
        add("armorMod.type.special", "Особое");
        add("armorMod.type.battery", "Аккумулятор");

        add("gui.hbm_m.blast_furnace.accepts", "Принимает предметы со стороны: %s");
        add("gui.hbm_m.blast_furnace.speed", "Скорость: %s%%");
        add("direction.hbm_m.down", "Вниз");
        add("direction.hbm_m.up", "Вверх");
        add("direction.hbm_m.north", "Север");
        add("direction.hbm_m.south", "Юг");
        add("direction.hbm_m.west", "Запад");
        add("direction.hbm_m.east", "Восток");
        add("gui.hbm_m.anvil.inputs", "Входы:");
        add("gui.hbm_m.anvil.outputs", "Выходы:");
        add("gui.hbm_m.anvil.search", "Поиск");
        add("gui.hbm_m.anvil.search_hint", "Поиск...");
        add("gui.hbm_m.anvil.filter.all", "Все рецепты");
        add("gui.hbm_m.anvil.filter.construction", "Строительство");
        add("gui.hbm_m.anvil.filter.recycling", "Разборка");
        add("gui.hbm_m.anvil.filter.smithing", "Ковка");
        add("gui.hbm_m.anvil.tier", "Требуемый уровень: %s");
        add("tier.hbm_m.anvil.iron", "Железо");
        add("tier.hbm_m.anvil.steel", "Сталь");
        add("tier.hbm_m.anvil.oil", "Нефтяной");
        add("tier.hbm_m.anvil.nuclear", "Ядерный");
        add("tier.hbm_m.anvil.rbmk", "РБМК");
        add("tier.hbm_m.anvil.fusion", "Термоядерный");
        add("tier.hbm_m.anvil.particle", "Частичный ускоритель");
        add("tier.hbm_m.anvil.gerald", "Джеральд");
        add("tier.hbm_m.anvil.murky", "Мрачный");

        // БЛОКИ
        add("block.hbm_m.anvil_block", "Индустриальная наковальня");
        add("block.hbm_m.anvil_iron", "Железная наковальня");
        add("block.hbm_m.anvil_lead", "Свинцовая наковальня");
        add("block.hbm_m.anvil_steel", "Стальная наковальня");
        add("block.hbm_m.steam_condenser", "Паровой конденсатор");
        add("block.hbm_m.anvil_desh", "Наковальня из деша");
        add("block.hbm_m.block_steel", "Стальной блок");
        add("block.hbm_m.anvil_ferrouranium", "Наковальня из ферроурания");
        add("block.hbm_m.anvil_saturnite", "Сатурнитовая наковальня");
        add("block.hbm_m.anvil_bismuth_bronze", "Наковальня из висмутовой бронзы");
        add("block.hbm_m.anvil_arsenic_bronze", "Наковальня из мышьяковой бронзы");
        add("block.hbm_m.anvil_schrabidate", "Шрабидатовая наковальня");
        add("block.hbm_m.anvil_dnt", "Наковальня DNT");
        add("block.hbm_m.anvil_osmiridium", "Осмиридиевая наковальня");
        add("block.hbm_m.anvil_murky", "Мрачная наковальня");
        add("block.hbm_m.door_office", "Офисная дверь");
        add("block.hbm_m.door_bunker", "Бункерная дверь");
        add("block.hbm_m.metal_door", "Металлическая дверь");
        add("block.hbm_m.demon_lamp", "Милая лампа (WIP)");
        add("block.hbm_m.det_miner", "Шахтёрский заряд");
        add("block.hbm_m.concrete_vent", "Вентиляция в бетоне");
        add("block.hbm_m.concrete_fan", "Вентилятор в бетоне");
        add("block.hbm_m.concrete_marked", "Помеченный бетон");
        add("block.hbm_m.concrete_cracked", "Потрескавшийся бетон");
        add("block.hbm_m.concrete_mossy", "Замшелый бетон");
        add("block.hbm_m.concrete", "Бетон");
        add("block.hbm_m.reinforced_glass", "Усиленное стекло");
        add("block.hbm_m.machine_siren", "Сирена");
        add("container.hbm_m.machine_siren", "Сирена");
        add("block.hbm_m.broadcaster", "Передатчик");
        add("block.hbm_m.crate", "Ящик");
        add("block.hbm_m.crate_lead", "Свинцовый ящик");
        add("block.hbm_m.crate_metal", "Металлический ящик");
        add("block.hbm_m.crate_weapon", "Ящик с оружием");
        add("block.hbm_m.plutonium_fuel_block", "Блок плутониевого топлива");
        add("block.hbm_m.block_polonium", "Блок полония-210");
        add("block.hbm_m.armor_table", "Стол модификации брони");
        add("block.hbm_m.machine_assembler", "Сборочная машина (LEGACY)");
        add("block.hbm_m.advanced_assembly_machine", "Сборочная машина");
        add("block.hbm_m.block_uranium", "Урановый блок");
        add(ModBlocks.FLUID_TANK.get(), "Цистерна");
        add(ModBlocks.BAT9000.get(), "Цистернище");
        add(ModBlocks.MACHINE_BATTERY_SOCKET.get(), "Аккумуляторный разъём");
        add(ModBlocks.FLUID_DUCT.get(), "Жидкостная труба (NEO)");
        add(ModBlocks.FLUID_DUCT_COLORED.get(), "Жидкостная труба (цветная)");
        add(ModBlocks.FLUID_DUCT_SILVER.get(), "Жидкостная труба (серебристая)");
        add("item.hbm_m.fluid_duct", "Жидкостная труба: %s");
        add("item.hbm_m.fluid_duct.empty", "Пустая жидкостная труба");
        add("item.hbm_m.fluid_duct_colored", "Цветная жидкостная труба: %s");
        add("item.hbm_m.fluid_duct_colored.empty", "Пустая цветная жидкостная труба");
        add("item.hbm_m.fluid_duct_silver", "Серебристая жидкостная труба: %s");
        add("item.hbm_m.fluid_duct_silver.empty", "Пустая серебристая жидкостная труба");
        add(ModBlocks.FLUID_VALVE.get(), "Жидкостный клапан");
        add(ModBlocks.FLUID_PUMP.get(), "Жидкостный насос");
        add(ModBlocks.FLUID_EXHAUST.get(), "Выхлопная труба");
        add("gui.hbm_m.fluid_duct.overlay.fluid_empty", "Жидкость не задана");
        add(ModBlocks.INDUSTRIAL_BOILER.get(), "Промышленный котел");
        add(ModBlocks.SOLAR_BOILER.get(), "Солнечный котел");
        add(ModBlocks.WATZ_POWERPLANT.get(), "Электростанция Ватц");
        add(ModBlocks.HYDROTREATER.get(), "Гидроочиститель (WIP)");
        add(ModBlocks.CATALYTIC_REFORMER.get(), "Каталитический риформер (WIP)");
        add(ModBlocks.DEUTERIUM_TOWER.get(), "Башня дейтерия (WIP)");
        add(ModBlocks.CHEMICAL_FACTORY.get(), "Химический завод (WIP)");
        add(ModBlocks.STEAM_TURBINE.get(), "Паровая турбина (WIP)");
        add(ModBlocks.LIQUEFACTOR.get(), "Сжижитель (WIP)");
        add(ModBlocks.CORE_EMITTER.get(), "Излучатель (РТС)");
        add(ModBlocks.CORE_INJECTOR.get(), "Топливный инжектор (РТС)");
        add(ModBlocks.CORE_RECEIVER.get(), "Приёмник (РТС)");
        add(ModBlocks.VACUUM_DISTILL.get(), "Вакуумная дистилляция (WIP)");
        add(ModBlocks.TURBOFAN.get(), "Турбовентилятор");
        add("desc.hbm_m.turbofan.efficiency", "Расход топлива:");
        add("desc.hbm_m.turbofan.aviation", "-Авиационный: 100%");

        // --- WIP Machines (3D OBJ models) ---
        add(ModBlocks.AMMO_PRESS.get(), "Пресс для патронов");
        add("container.hbm_m.ammo_press", "Пресс для патронов");
        add(ModBlocks.ANNIHILATOR.get(), "Аннигилятор");
        add("container.hbm_m.annihilator", "Аннигилятор");
        add("gui.hbm_m.annihilator.pool", "Пул: %s");
        add("gui.hbm_m.annihilator.destroyed", "Уничтожено: %s");
        add(ModBlocks.ARC_FURNACE.get(), "Дуговая печь");
        add(ModBlocks.ASSEMBLY_FACTORY.get(), "Сборочный завод (WIP)");
        add(ModBlocks.AUTOSAW.get(), "Автопила");
        add(ModBlocks.BEAMLINE.get(), "Канал пучка (WIP)");
        add(ModBlocks.BOILER.get(), "Котёл");
        add("container.hbm_m.boiler", "Котёл");
        add(ModBlocks.PUMP_STEAM.get(), "Паровой насос для грунтовых вод");
        add(ModBlocks.PUMP_ELECTRIC.get(), "Электрический насос для грунтовых вод");
        add("container.hbm_m.machine_pump_electric", "Электрический насос для грунтовых вод");
        add(ModBlocks.BOILER_FUSION.get(), "Термоядерный котёл (WIP)");
        add(ModBlocks.BREEDER_FUSION.get(), "Термоядерный бридер (WIP)");
        add(ModBlocks.CHIMNEY_BRICK.get(), "Кирпичная труба");
        add(ModBlocks.CHIMNEY_INDUSTRIAL.get(), "Промышленная труба");
        add("container.hbm_m.chimney", "Дымовая труба");
        add(ModBlocks.COKER.get(), "Коксователь");
        add(ModBlocks.COLLECTOR.get(), "Коллектор (WIP)");
        add(ModBlocks.COMBINATION_OVEN.get(), "Комбинированная печь");
        add("container.hbm_m.combination_oven", "Комбинированная печь");
        add("container.hbm_m.arc_furnace", "Дуговая печь");
        add(ModBlocks.COMBUSTION_ENGINE.get(), "Двигатель внутреннего сгорания");
        add("container.hbm_m.combustion_engine", "Двигатель внутреннего сгорания");
        add(ModBlocks.COMPRESSOR.get(), "Компрессор");
        add("container.hbm_m.compressor", "Компрессор");
        add(ModBlocks.CONDENSER_POWERED.get(), "Электрический конденсатор");
        add(ModBlocks.LPW2.get(), "LPW2");
        add(ModItems.COKE_PETROLEUM.get(), "Нефтяной кокс");
        add(ModItems.ASH_WOOD.get(), "Древесная зола");
        for (var scrap : ModItems.SCRAP_PLASTIC_VARIANTS.values()) add(scrap.get(), "Куски пластмассы");
        add(ModItems.INGOT_U238M2_1.get(), "ELEMENTS");
        add(ModItems.INGOT_U238M2_2.get(), "ARSENIC");
        add(ModItems.INGOT_U238M2_3.get(), "VAULT");
        add(ModItems.ASH_COAL.get(), "Угольная зола");
        add(ModItems.ASH_MISC.get(), "Пепел");
        add(ModItems.ASH_FLY.get(), "Летучая зола");
        add(ModItems.ASH_SOOT.get(), "Мелкая сажа");
        add(ModItems.WASTE_PLATE_U233.get(), "Обеднённая топливная пластина (Высокообогащённый уран-233)");
        add(ModItems.WASTE_PLATE_U235.get(), "Обеднённая топливная пластина (Высокообогащённый уран-235)");
        add(ModItems.WASTE_PLATE_PU239.get(), "Обеднённая топливная пластина (Высокообогащённый плутоний-239)");
        // Заглушки хвоста вкладки Parts (id 4502+)
        add(ModItems.BOLT.get(), "Болт");
        add(ModItems.CASING.get(), "Гильза");
        add(ModItems.CHEMICAL_DYE.get(), "Химический краситель");
        add(ModItems.CIRCUIT.get(), "Микросхема");
        add(ModItems.CRAYON.get(), "Мелок");
        add(ModItems.ITEM_EXPENSIVE.get(), "Очень дорогая вещь");
        add("tooltip.hbm_m.item_expensive.desc", "Предмет режима Expensive");
        add(ModItems.PART_GENERIC.get(), "Универсальная деталь");
        add(ModItems.PELLET_BUCKSHOT.get(), "Свинцовые гранулы");
        add(ModItems.PELLET_CHARGED.get(), "Ионизированные частицы");
        add(ModItems.PIPE.get(), "Труба");
        add(ModItems.PLANT_ITEM.get(), "Растение");
        add(ModItems.PLATE_WELDED.get(), "Сваренная пластина");
        add(ModItems.SHELL.get(), "Оболочка");
        add(ModItems.UPGRADE_MUFFLER.get(), "Улучшение «Глушитель»");
        add(ModItems.UPGRADE_TEMPLATE.get(), "Шаблон улучшения механизма");
        add(ModItems.UPGRADE_RADIUS.get(), "Улучшение радиуса силового поля");
        add(ModItems.UPGRADE_HEALTH.get(), "Улучшение прочности силового поля");
        add(ModItems.WASTE_NATURAL_URANIUM.get(), "Обеднённое топливо из природного урана");
        add(ModItems.WASTE_U233.get(), "Обеднённое топливо из урана-233");
        add(ModItems.WASTE_U235.get(), "Обеднённое топливо из урана-235");
        add(ModItems.WIRE_DENSE.get(), "Плотный провод");
        add(ModBlocks.CONVEYOR.get(), "Конвейерная лента");
        add(ModBlocks.CONVEYOR_DOUBLE.get(), "Двойная конвейерная лента");
        add(ModBlocks.CONVEYOR_EXPRESS.get(), "Скоростная конвейерная лента");
        add(ModBlocks.CONVEYOR_TRIPLE.get(), "Тройная конвейерная лента");
        add(ModBlocks.CONVEYOR_LIFT.get(), "Конвейерный подъёмник");
        add(ModBlocks.CONVEYOR_CHUTE.get(), "Конвейерный жёлоб");
        add(ModBlocks.CONVEYOR_PRESS.get(), "Конвейерный пресс");
        add(ModBlocks.COUPLER.get(), "Сцепка (WIP)");
        add(ModBlocks.DETECTOR.get(), "Детектор (WIP)");
        add(ModBlocks.DIESELGEN.get(), "Дизельный генератор");
        add("container.hbm_m.dieselgen", "Дизельный генератор");
        add(ModBlocks.DIPOLE.get(), "Дипольный магнит (WIP)");
        add(ModBlocks.DRONE.get(), "Дрон (WIP)");
        add(ModBlocks.ELECTRIC_HEATER.get(), "Электронагреватель");
        add("container.hbm_m.machine_electric_heater", "Электронагреватель");
        add(ModBlocks.ELECTROLYSER.get(), "Электролизер");
        add("container.hbm_m.electrolyser", "Электролизер");
        add(ModBlocks.EPRESS.get(), "Электрический пресс");
        add("container.hbm_m.epress", "Электрический пресс");
        add(ModBlocks.EXPOSURE_CHAMBER.get(), "Камера облучения");
        add("container.hbm_m.exposure_chamber", "Камера облучения");
        add(ModBlocks.FENSU.get(), "FEnSU (LEGACY)");
        add(ModBlocks.FENSU2.get(), "ЭМЭХ");
        add("container.hbm_m.machine_battery_redd", "Реддендитовая батарея");
        add("container.hbm_m.machine_fensu", "FEnSU");
        add(ModBlocks.FIREBOX.get(), "Топка");
        add("container.hbm_m.firebox", "Топка");
        add(ModBlocks.FRACTION_SPACER.get(), "Фракционный разделитель (WIP)");
        add(ModBlocks.FURNACE_IRON.get(), "Железная печь");
        add("container.hbm_m.furnace_iron", "Железная печь");
        add(ModBlocks.FURNACE_STEEL.get(), "Стальная печь");
        add("container.hbm_m.furnace_steel", "Стальная печь");
        add(ModBlocks.HEATEX.get(), "Теплообменник");
        add("container.hbm_m.heatex", "Теплообменник");
        add(ModBlocks.HEPHAESTUS.get(), "Гефест");
        add(ModBlocks.ICF.get(), "Инерциальный термоядерный синтез (WIP)");
        add(ModBlocks.INTAKE.get(), "Воздухозаборник (WIP)");
        add(ModBlocks.KLYSTRON.get(), "Клистрон (WIP)");
        add(ModBlocks.MHDT.get(), "МГД-турбина (WIP)");
        add(ModBlocks.MICROWAVE.get(), "Микроволновка");
        add("container.hbm_m.microwave", "Микроволновка");
        add(ModBlocks.MINING_LASER.get(), "Горнодобывающий лазер");
        add("container.hbm_m.mining_laser", "Горнодобывающий лазер");
        add("gui.hbm_m.mining_laser.depth", "Глубина: %d");
        add(ModBlocks.OILBURNER.get(), "Нефтяная горелка");
        add("container.hbm_m.oilburner", "Нефтяная горелка");
        add(ModBlocks.ORBUS.get(), "Орбус (WIP)");
        add(ModBlocks.ORE_SLOPPER.get(), "Рудный шлаппер");
        add("container.hbm_m.ore_slopper", "Рудный шлаппер");
        add(ModBlocks.PLASMA_FORGE.get(), "Плазменная кузница");
        add("container.hbm_m.plasma_forge", "Плазменная кузница");
        add("container.hbm_m.fusion_breeder", "Термоядерный бридер");
        add("container.hbm_m.fusion_klystron", "Клистрон");
        add("gui.hbm_m.recipe.set_recipe", "Нажмите, чтобы выбрать рецепт");
        add("gui.recipe.plasmaIn", "Энергия ввода плазмы");
        add("gui.recipe.fusionIn", "Входная энергия клистрона");
        add("gui.recipe.fusionOut", "Выходная энергия плазмы");
        add("gui.recipe.fusionFlux", "Выходной нейтронный поток");
        add("sounds.hbm_m.subtitle.fel", "Гудение клистрона");
        add("sounds.hbm_m.subtitle.fusion_reactor_spin", "Вращение термоядерного реактора");
        add(ModBlocks.PYROOVEN.get(), "Пиролизная печь");
        add(ModBlocks.QUADRUPOLE.get(), "Квадрупольный магнит (WIP)");
        add(ModBlocks.RADIOLYSIS.get(), "Камера радиолиза");
        add("container.hbm_m.radiolysis", "Камера радиолиза");
        add(ModBlocks.RFC.get(), "Генератор RFC (WIP)");
        add(ModBlocks.ROTARY_FURNACE.get(), "Вращающаяся печь");
        add(ModItems.ARC_ELECTRODE.get(), "Графитовый электрод");
        add(ModItems.ARC_ELECTRODE_LANTHANIUM.get(), "Лантановый электрод");
        add(ModItems.ARC_ELECTRODE_DESH.get(), "Электрод из деш");
        add(ModItems.ARC_ELECTRODE_SATURNITE.get(), "Сатурнитовый электрод");
        add(ModItems.ARC_ELECTRODE_BURNT_GRAPHITE.get(), "Расплавленный графитовый электрод");
        add(ModItems.ARC_ELECTRODE_BURNT_LANTHANIUM.get(), "Расплавленный лантановый электрод");
        add(ModItems.ARC_ELECTRODE_BURNT_DESH.get(), "Расплавленный электрод из деш");
        add(ModItems.ARC_ELECTRODE_BURNT_SATURNITE.get(), "Расплавленный сатурнитовый электрод");
        add("container.hbm_m.rotary_furnace", "Вращающаяся печь");
        add(ModBlocks.SAWMILL.get(), "Лесопилка на генераторе Стирлинга");
        add(ModBlocks.SOLIDIFIER.get(), "Затвердитель");
        add(ModBlocks.ASHPIT.get(), "Зольник");
        add(ModBlocks.REACTOR_RESEARCH.get(), "Исследовательский реактор");
        add(ModBlocks.MACHINE_RADGEN.get(), "Радиационный двигатель");
        add(ModBlocks.SOURCE.get(), "Источник нейтронов (WIP)");
        add(ModBlocks.INDUSTRIAL_GENERATOR.get(), "Промышленный генератор");
        add("container.hbm_m.industrial_generator", "Промышленный генератор");
        add(ModBlocks.STEAM_ENGINE.get(), "Паровой двигатель");
        add("container.hbm_m.steam_engine", "Паровой двигатель");
        add(ModBlocks.STIRLING.get(), "Двигатель Стирлинга");
        add(ModBlocks.STIRLING_CREATIVE.get(), "Креативный двигатель Стирлинга");
        add(ModBlocks.STIRLING_STEEL.get(), "Стальной двигатель Стирлинга");
        add("container.hbm_m.stirling", "Двигатель Стирлинга");
        add(ModBlocks.STRAND_CASTER.get(), "Машина непрерывного литья");
        add("container.hbm_m.strand_caster", "Машина непрерывного литья");
        add(ModBlocks.THRESHER.get(), "Молотилка");
        add(ModBlocks.MACHINE_AUTOCRAFTER.get(), "Автоматический верстак");
        add("container.hbm_m.autocrafter", "Автоматический верстак");
        add(ModBlocks.MACHINE_FUNNEL.get(), "Воронка-комбинатор");
        add("container.hbm_m.funnel", "Воронка-комбинатор");
        add(ModBlocks.PUREX.get(), "PUREX");
        add("container.hbm_m.purex", "PUREX");
        add(ModBlocks.TORUS.get(), "Тор");
        add("container.hbm_m.fusion_torus", "Термоядерный реактор");
        add(ModBlocks.TURBINEGAS.get(), "Газовая турбина");
        add(ModBlocks.WATZ_PUMP.get(), "Насос WATZ (WIP)");
        add(ModBlocks.MACHINE_SUPERCOMPUTER.get(), "Суперкомпьютер");
        add("container.hbm_m.machine_supercomputer", "Суперкомпьютер");
        add(ModBlocks.LAUNCHPAD_SOYUZ.get(), "Пусковая площадка Союза");
        add(ModBlocks.NETWORK_SEPARATOR.get(), "Сетевой разделитель");
        add(ModBlocks.FLOW_CONTROL_PUMP.get(), "Насос управления потоком");
        add(ModBlocks.MACHINE_CONVERTER_HE_RF.get(), "Преобразователь HE в RF");
        add(ModBlocks.MACHINE_CONVERTER_RF_HE.get(), "Преобразователь RF в HE");
        add("block.hbm_m.deco_computer", "Персональный компьютер IBM 300PL");
        // Milestone 5: Energy & Special Weapons
        add(ModItems.GUN_B92.get(), "§9Энергетический пистолет B92§r");
        add(ModItems.GUN_B92_AMMO.get(), "§9B92 Energy Cell§r");
        add(WeaponItems.gun("gun_tau"), "Тау-пушка");
        add(WeaponItems.gun("gun_coilgun"), "Гаусс-пушка");
        add(WeaponItems.gun("gun_n_i_4_n_i"), "Энергетический револьвер \"N I 4 N I\"");
        add(WeaponItems.gun("gun_folly"), "Пушка \"Folly\"");
        add(WeaponItems.gun("gun_aberrator"), "Пистолет \"Aberrator\"");
        add(WeaponItems.gun("gun_aberrator_eott"), "Пистолеты \"Eyes Of The Tempest\"");
        add(ModItems.GUN_FLIEGERFAUST.get(), "HIMRAAL");
        add(ModItems.AMMO_FIREEXT.get(), "Бак с водой для огнетушителя");
        add(ModItems.AMMO_FIREEXT_FOAM.get(), "Бак с пеной для огнетушителя");
        add(ModItems.AMMO_FIREEXT_SAND.get(), "Бак с песком для огнетушителя");
        add(ModItems.NUGGET_TITANIUM.get(), "Титановый самородок");
        add(ModItems.NUGGET_COPPER.get(), "Медный самородок");
        add(ModItems.NUGGET_TUNGSTEN.get(), "Вольфрамовый самородок");
        add(ModItems.NUGGET_ALUMINIUM.get(), "Алюминиевый самородок");
        add(ModItems.NUGGET_BORON.get(), "Борный самородок");
        add(ModItems.NUGGET_LITHIUM.get(), "Литиевый самородок");
        add(ModItems.NUGGET_SODIUM.get(), "Натриевый самородок");
        add(ModItems.NUGGET_STRONTIUM.get(), "Стронциевый самородок");
        add(ModItems.DEMOSHAPE_IRON.get(), "Демонстрация особой формы (Железо)");
        add(ModItems.DEMOSHAPE_STEEL.get(), "Демонстрация особой формы (Сталь)");
        add(ModItems.DEMOSHAPE_CUSTOM.get(), "Демонстрация особой формы (Особый металл)");
        add(ModMaterialItems.item(ModMaterials.COMBINE_SCRAP, MaterialShape.SCRAP), "Металлолом Альянса");
        add(ModMaterialItems.item(ModMaterials.SCRAP_OIL, MaterialShape.SCRAP), "Маслянистые отходы");
        add(ModMaterialItems.item(ModMaterials.SCRAP_NUCLEAR, MaterialShape.SCRAP), "Радиоактивный шлак");
        add(ModItems.MOLD_DEMOSHAPE.get(), "Литейная форма (Демонстрация особой формы)");
        add(ModBlocks.LAUNCHPAD_LAMBDA.get(), "Пусковая площадка Лямбды");
        add("container.hbm_m.launchpad_lambda", "Пусковая площадка Лямбды");
        add("container.hbm_m.launchpad_soyuz", "Пусковая площадка Союз");
        add("desc.gui.soyuz.idle", "Простой");
        add("desc.gui.soyuz.loading", "Загрузка");
        add("desc.gui.soyuz.fueling", "Заправка");
        add("desc.gui.soyuz.ready", "Готов");
        add(ModItems.MISSILE_LAMBDA.get(), "Лямбда-98");
        add("desc.gui.lambda.auto", "§4Автоматический режим$Запускает обратный отсчёт$автоматически, если возможно.");
        add("desc.gui.lambda.manual", "§4Ручной режим$Запуск ракеты нужно$начать кнопкой.");
        add(ModBlocks.MACHINE_TAPE_DRIVE.get(), "Стойка дата-накопителей");
        add("container.hbm_m.machine_tape_drive", "Стойка дата-накопителей");
        add(ModItems.SATELLITE_SCIENCE.get(), "Космическая лаборатория");
        add(ModItems.SATELLITE_SCIENCE_ASSEMBLER.get(), "Космическая лаборатория - Сборщик 0G");
        add(ModItems.SATELLITE_SCIENCE_SENSOR.get(), "Космическая лаборатория - Сенсорный ретранслятор");
        add(ModItems.ORBITAL_ASSEMBLY_CRYSTAL_CIRCUIT.get(), "Орбитальная сборка: Кристаллическая печатная плата");
        add(ModItems.CIRCUIT_CRYSTAL.get(), "Кристаллическая печатная плата");
        add("satellite.assemblers", "Установлено сборщиков: %s");
        add("satellite.cooldown", "Перезарядка: %s");
        add("satellite.data", "ДОСТУПНЫ ДАННЫЕ");
        add("satellite.pending", "Замеры ожидаются: %s");
        add("satellite.progress", "Процесс сборки: %s");
        add("satellite.queue", "Очередь рецептов: %s");
        add("satellite.ready", "ГОТОВ");
        add("satellite.minerprogress", "Прогресс добычи: %s");
        add("satellite.spent", "ИЗРАСХОДОВАН");
        add("tile.machine_satlink.freq", "Частота");
        add("tile.machine_satlink.connected", "Подключён");
        add("tile.machine_satlink.yes", "Да");
        add("tile.machine_satlink.no", "Нет");
        add("satellite.sensors", "Установлено ретрансляторов: %s");
        add(ModBlocks.MACHINE_ROCKMILL.get(), "Жерновая мельница");
        add("container.hbm_m.machine_rockmill", "Жерновая мельница");
        add(ModBlocks.CHUNGUS.get(), "Чангус (WIP)");

        add("block.hbm_m.machine_battery", "Энергохранилище");
        add("block.hbm_m.ore_oil", "Нефтеносная руда");
        add("block.hbm_m.geysir_dirt", "Гейзерный грунт");
        add("block.hbm_m.geysir_stone", "Гейзерный камень");
        add("block.hbm_m.nuclear_fallout", "Радиоактивный осадок");
        add("block.hbm_m.block_fallout", "Блок радиоактивных осадков");
        add("block.hbm_m.block_u233", "Блок урана-233");
        add("block.hbm_m.block_u235", "Блок урана-235");
        add("block.hbm_m.block_u238", "Блок урана-238");
        add("block.hbm_m.block_plutonium", "Плутониевый блок");
        add("block.hbm_m.block_pu238", "Блок плутония-238");
        add("block.hbm_m.block_pu239", "Блок плутония-239");
        add("block.hbm_m.block_pu240", "Блок плутония-240");
        add("block.hbm_m.block_pu241", "Блок плутония-241");
        add("block.hbm_m.block_actinium", "Актиниевый блок");
        add("block.hbm_m.block_advanced_alloy", "Блок продвинутого сплава");
        add("block.hbm_m.block_aluminum", "Алюминиевый блок");
        add("block.hbm_m.block_schrabidium", "Шрабидиевый блок");
        add("block.hbm_m.block_saturnite", "Сатурнитовый блок");
        add("block.hbm_m.block_lead", "Свинцовый блок");
        add("block.hbm_m.block_red_copper", "Блок красной меди");
        add("block.hbm_m.block_titanium", "Титановый блок");
        add("block.hbm_m.block_cobalt", "Кобальтовый блок");
        add("block.hbm_m.block_tungsten", "Вольфрамовый блок");
        add("block.hbm_m.block_starmetal", "Блок звёздного металла");
        add("block.hbm_m.block_beryllium", "Бериллиевый блок");
        add("block.hbm_m.block_bismuth", "Висмутовый блок");
        add("block.hbm_m.block_desh", "Блок деша");
        add("block.hbm_m.block_combine_steel", "Блок комбинированной стали");
        // Надо чекнуть верность перевода dura steel, ибо у нас предметы dura steel почему-то переведены как высокоскоростные
        add("block.hbm_m.block_dura_steel", "Блок высокопрочной стали");
        add("block.hbm_m.block_euphemium", "Эвфемиевый блок");
        add("block.hbm_m.block_dineutronium", "Динейтрониевый блок");
        add("block.hbm_m.block_australium", "Австралиевый блок");
        add("block.hbm_m.block_lanthanium", "Лантановый блок");
        add("block.hbm_m.block_niobium", "Ниобиевый блок");
        add("block.hbm_m.block_cadmium", "Кадмиевый блок");
        add("block.hbm_m.block_zirconium", "Циркониевый блок");
        add("block.hbm_m.block_neptunium", "Нептуниевый блок");
        add("block.hbm_m.block_boron", "Борный блок");
        add("block.hbm_m.block_ra226", "Блок радия-226");
        add("block.hbm_m.block_thorium", "Ториевый блок");
        add("block.hbm_m.block_mox_fuel", "Блок MOX-топлива");
        add("block.hbm_m.block_schrabidium_fuel", "Блок шрабидиевого топлива");
        add("block.hbm_m.block_schraranium", "Шрараниевый блок");
        add("block.hbm_m.block_schrabidate", "Шрабидатовый блок");
        add("block.hbm_m.block_solinium", "Солиниевый блок");
        add("block.hbm_m.block_schrabidium_cluster", "Шрабидиевый кластер");
        add("block.hbm_m.schrabidium_ore", "Шрабидиевая руда");
        add("block.hbm_m.schrabidium_ore_nether", "Адская шрабидиевая руда");
        add("block.hbm_m.schrabidium_ore_gneiss", "Гнейсовая шрабидиевая руда");
        add("block.hbm_m.block_uranium_fuel", "Блок уранового топлива");
        add("block.hbm_m.block_thorium_fuel", "Блок ториевого топлива");
        add("block.hbm_m.block_plutonium_fuel", "Блок плутониевого топлива");
        add("block.hbm_m.block_ferrouranium", "Ферроурановый блок");
        // перевод tc alloy block неточный
        add("block.hbm_m.block_tcalloy", "Блок TCalloy");
        // перевод cd alloy block также неточный
        add("block.hbm_m.block_cdalloy", "Блок CDalloy");
        add("block.hbm_m.deco_steel", "Стальной декоративный блок");
        add(ModBlocks.DECO_RUSTY_STEEL.get(), "Ржавый стальной декоративный блок");
        add("block.hbm_m.depth_stone_slab", "Плита из глубинного камня");
        add("block.hbm_m.depth_stone_nether_slab", "Плита из адского глубинного камня");
        add("block.hbm_m.depth_stone_stairs", "Ступеньки из глубинных кирпичей");
        add("block.hbm_m.barrel_red", "Красная бочка");
        add("block.hbm_m.airbomb", "Авиабомба");
        add("block.hbm_m.balebomb_test", "Жар-бомба");
        add("item.hbm_m.airbomb_a", "Авиабомба [снаряд]");
        add("item.hbm_m.airnukebomb_a", "Ядерная бомба [снаряд]");


        add("block.hbm_m.wire_coated", "Изолированный провод");
        // ══════════ Сеть длинной ЛЭП (порт 1.7.10) ══════════
        add("block.hbm_m.red_wire_coated", "Изолированный красный кабель");
        add("block.hbm_m.red_connector", "Красный разъём");
        add("block.hbm_m.red_connector_super", "Дальний красный разъём");
        add("block.hbm_m.red_pylon", "Пилон");
        add("block.hbm_m.red_pylon_steel", "Стальной пилон");
        add("block.hbm_m.red_pylon_medium_wood", "Средний деревянный пилон");
        add("block.hbm_m.red_pylon_medium_wood_transformer", "Средний деревянный пилон с трансформатором");
        add("block.hbm_m.red_pylon_medium_steel", "Средний стальной пилон");
        add("block.hbm_m.red_pylon_medium_steel_transformer", "Средний стальной пилон с трансформатором");
        add("block.hbm_m.red_pylon_large", "Большой пилон");
        add("block.hbm_m.red_cable", "Кабель");
        add("block.hbm_m.red_cable_classic", "Классический кабель");
        add("block.hbm_m.red_cable_paintable", "Красящийся кабель");
        add("block.hbm_m.red_cable_gauge", "Датчик энергии");
        add("tooltip.hbm_m.paintable", "ПКМ блоком — замаскировать. Shift+ПКМ пустой рукой — сбросить.");
        add("tooltip.hbm_m.connection_type", "Тип подключения: ");
        add("tooltip.hbm_m.connection_single", "Одинарное");
        add("tooltip.hbm_m.connection_triple", "Тройное");
        add("tooltip.hbm_m.connection_quad", "Четверное");
        add("tooltip.hbm_m.connection_range", "Дальность подключения: ");
        add("tooltip.hbm_m.wiring", "ПКМ по пилонам, чтобы соединить их");
        add("chat.hbm_m.wire_start", "Начало провода");
        add("chat.hbm_m.wire_end", "Провод подключён");
        add("chat.hbm_m.wire_error", "Ошибка провода");
        add("chat.hbm_m.wire_error_type", "Ошибка провода — пилоны разных типов");
        add("chat.hbm_m.wire_error_same", "Ошибка провода — нельзя соединить пилон с самим собой");
        add("chat.hbm_m.wire_error_far", "Ошибка провода — пион слишком далеко");

        add("block.hbm_m.wood_burner", "Дровяной генератор");
        add("block.hbm_m.shredder", "Измельчитель");
        add("block.hbm_m.blast_furnace", "Доменная печь (LEGACY)");
        add("block.hbm_m.blast_furnace_extension", "Расширение доменной печи (LEGACY)");
        add("block.hbm_m.heating_oven", "Нагревательная печь");
        add("block.hbm_m.press", "Пресс");
        add("block.hbm_m.geiger_counter_block", "Стационарный счетчик Гейгера");
        add("block.hbm_m.decon", "Обеззараживатель игрока");
        add("block.hbm_m.rad_absorber.base", "Поглотитель радиации");
        add("block.hbm_m.rad_absorber.red", "Усовершенствованный поглотитель радиации");
        add("block.hbm_m.rad_absorber.green", "Элитный поглотитель радиации");
        add("block.hbm_m.rad_absorber.pink", "Продвинутый поглотитель радиации");
        add("item.hbm_m.powder_desh_mix", "Смесь деш");
        add("item.hbm_m.powder_nitan_mix", "Нитановая смесь");
        add("block.hbm_m.freaky_alien_block", "Блок ебанутого инопланетянина");
        add("fluid.hbm_m.unstable_sanity", "Концентрат РЕН-ТВ");
        add("hbmfluid.trait.sanity", "(хмм пахнет как моча, странно)");
        add("block.hbm_m.reinforced_stone", "Уплотнённый камень");
        add("block.hbm_m.reinforced_stone_slab", "Плита из уплотнённого камня");
        add("block.hbm_m.reinforced_stone_stairs", "Ступеньки из уплотнённого камня");
        add("block.hbm_m.concrete_hazard", "Бетон ''Выбор строителя'' - Полоса опасности");
        add("block.hbm_m.concrete_hazard_slab", "Бетонная плита ''Выбор строителя'' - Полоса опасности");
        add("block.hbm_m.concrete_hazard_stairs", "Бетонные ступеньки ''Выбор строителя'' - Полоса опасности");
        add("block.hbm_m.concrete_stairs", "Бетонные ступеньки");
        add("block.hbm_m.concrete_slab", "Бетонная плита");
        add("block.hbm_m.concrete_cracked_slab", "Плита из треснутого бетона");
        add("block.hbm_m.concrete_cracked_stairs", "Ступени из треснутого бетона");
        add("block.hbm_m.concrete_mossy_slab", "Плита из замшелого бетона");
        add("block.hbm_m.concrete_mossy_stairs", "Ступени из замшелого бетона");
        add("block.hbm_m.switch", "Рубильник");
        add("block.hbm_m.strawberry_bush", "Куст клубники");
        add("block.hbm_m.strawberry", "Клубника");
        add("block.hbm_m.brick_concrete", "Бетонные кирпичи");
        add("block.hbm_m.brick_concrete_slab", "Плита из бетонных кирпичей");
        add("block.hbm_m.brick_concrete_stairs", "Ступени из бетонных кирпичей");
        add("block.hbm_m.brick_concrete_broken", "Сломанные бетонные кирпичи");
        add("block.hbm_m.brick_concrete_broken_slab", "Плита из сломанных бетонных кирпичей");
        add("block.hbm_m.brick_concrete_broken_stairs", "Ступени из сломанных бетонных кирпичей");
        add("block.hbm_m.brick_concrete_cracked", "Треснутые Бетонные кирпичи");
        add("block.hbm_m.brick_concrete_cracked_slab", "Плита из треснутых бетонных кирпичей");
        add("block.hbm_m.brick_concrete_cracked_stairs", "Ступени из треснутых бетонных кирпичей");
        add("block.hbm_m.brick_concrete_mossy", "Замшелые бетонные кирпичи");
        add("block.hbm_m.brick_concrete_mossy_slab", "Плита из замшелых бетонных кирпичей");
        add("block.hbm_m.brick_concrete_mossy_stairs", "Ступени из замшелых бетонных кирпичей");
        add("block.hbm_m.brick_concrete_marked", "Помеченные бетонные кирпичи");

        // ЖИДКОСТИ

        add("fluid.hbm_m.water", "Вода");
        add("fluid.hbm_m.air", "Воздух");
        add("fluid.hbm_m.crude_oil", "Сырая нефть");
        add("fluid.hbm_m.petroleum", "Нефть");
        add("fluid.hbm_m.diesel", "Дизель");
        add("fluid.hbm_m.diesel_crack", "Крекированный дизель");
        add("fluid.hbm_m.diesel_crack_reform", "Очищенный крекированный дизель");
        add("fluid.hbm_m.diesel_reform", "Риформинг-дизель");
        add("fluid.hbm_m.gasoline", "Бензин");
        add("fluid.hbm_m.gasoline_leaded", "Этилированный бензин");
        add("fluid.hbm_m.kerosene", "Керосин");
        add("fluid.hbm_m.kerosene_reform", "Риформинг-керосин");
        add("fluid.hbm_m.heavyoil", "Тяжёлая нефть");
        add("fluid.hbm_m.heavyoil_vacuum", "Вакуумная тяжёлая нефть");
        add("fluid.hbm_m.lightoil", "Лёгкая нефть");
        add("fluid.hbm_m.lightoil_crack", "Лёгкая крекированная нефть");
        add("fluid.hbm_m.lightoil_ds", "Обессеренная лёгкая нефть");
        add("fluid.hbm_m.lightoil_vacuum", "Вакуумная лёгкая нефть");
        add("fluid.hbm_m.heatingoil", "Мазут");
        add("fluid.hbm_m.heatingoil_vacuum", "Тяжёлый мазут");
        add("fluid.hbm_m.naphtha", "Нафта");
        add("fluid.hbm_m.naphtha_coker", "Коксовая нафта");
        add("fluid.hbm_m.naphtha_crack", "Крекированная нафта");
        add("fluid.hbm_m.naphtha_ds", "Обессеренная нафта");
        add("fluid.hbm_m.bitumen", "Битум");
        add("fluid.hbm_m.lubricant", "Смазка");
        add("fluid.hbm_m.crackoil", "Крекированная нефть");
        add("fluid.hbm_m.crackoil_ds", "Обессеренная крекированная нефть");
        add("fluid.hbm_m.hotcrackoil", "Горячая крекированная нефть");
        add("fluid.hbm_m.hotcrackoil_ds", "Обессеренная горячая крекированная нефть");
        add("fluid.hbm_m.hotoil", "Горячая нефть");
        add("fluid.hbm_m.hotoil_ds", "Обессеренная горячая нефть");
        add("fluid.hbm_m.oil_base", "Базовое масло");
        add("fluid.hbm_m.oil_coker", "Коксовая нефть");
        add("fluid.hbm_m.oil_ds", "Обессеренная нефть");
        add("fluid.hbm_m.reclaimed", "Регенерированное масло");
        add("fluid.hbm_m.slop", "Нефтяной шлак");
        add("fluid.hbm_m.lpg", "Сжиженный попутный газ (СПГ)");
        add("fluid.hbm_m.petroil", "Нефтяное масло");
        add("fluid.hbm_m.petroil_leaded", "Этилированное нефтяное масло");
        add("fluid.hbm_m.reformate", "Риформат");
        add("fluid.hbm_m.aromatics", "Ароматические углеводороды");
        add("fluid.hbm_m.unsaturateds", "Ненасыщенные углеводороды");
        add("fluid.hbm_m.xylene", "Ксилол");
        add("fluid.hbm_m.coalcreosote", "Угольный креозот");
        add("fluid.hbm_m.coaloil", "Синтетическое угольное топливо");
        add("fluid.hbm_m.woodoil", "Древесное масло");
        add("fluid.hbm_m.fishoil", "Рыбий жир");
        add("fluid.hbm_m.sunfloweroil", "Подсолнечное масло");
        add("fluid.hbm_m.gas", "Природный газ");
        add("fluid.hbm_m.gas_coker", "Коксовый газ");
        add("fluid.hbm_m.coalgas", "Угольный газ");
        add("fluid.hbm_m.coalgas_leaded", "Этилированный угольный газ");
        add("fluid.hbm_m.syngas", "Синтез-газ");
        add("fluid.hbm_m.reformgas", "Риформинг-газ");
        add("fluid.hbm_m.sourgas", "Высокосернистый газ");
        add("fluid.hbm_m.biogas", "Биогаз");
        add("fluid.hbm_m.hydrogen", "Водород");
        add("fluid.hbm_m.oxygen", "Кислород");
        add("fluid.hbm_m.carbondioxide", "Углекислый газ");
        add("fluid.hbm_m.nitrogen", "Азот");
        add("fluid.hbm_m.oxyhydrogen", "Гремучий газ");
        add("fluid.hbm_m.smoke", "Дым");
        add("fluid.hbm_m.smoke_leaded", "Этилированный дым");
        add("fluid.hbm_m.smoke_poison", "Ядовитый дым");
        add("fluid.hbm_m.wastegas", "Отработанный газ");
        add("fluid.hbm_m.chlorine", "Хлор");
        add("fluid.hbm_m.phosgene", "Фосген");
        add("fluid.hbm_m.mustardgas", "Иприт");
        add("fluid.hbm_m.xenon", "Ксенон");
        add("fluid.hbm_m.deuterium", "Дейтерий");
        add("fluid.hbm_m.tritium", "Тритий");
        add("fluid.hbm_m.helium3", "Гелий-3");
        add("fluid.hbm_m.helium4", "Гелий-4");
        add("fluid.hbm_m.uf6", "Гексафторид урана");
        add("fluid.hbm_m.puf6", "Гексафторид плутония");
        add("fluid.hbm_m.plasma_dt", "Дейтерий-Тритиевая плазма");
        add("fluid.hbm_m.plasma_hd", "Водород-Дейтериевая плазма");
        add("fluid.hbm_m.plasma_ht", "Водород-Тритиевая плазма");
        add("fluid.hbm_m.plasma_dh3", "Дейтерий-Гелий-3 плазма");
        add("fluid.hbm_m.plasma_xm", "Гелий-4-Кислородная плазма");
        add("fluid.hbm_m.plasma_bf", "Жар-плазма");
        add("fluid.hbm_m.steam", "Пар");
        add("fluid.hbm_m.airblast", "Воздушное дутьё");
        add("fluid.hbm_m.flue", "Дымовые газы");
        add("fluid.hbm_m.hotsteam", "Горячий пар");
        add("fluid.hbm_m.superhotsteam", "Перегретый пар");
        add("fluid.hbm_m.ultrahotsteam", "Раскалённый пар");
        add("fluid.hbm_m.spentsteam", "Пар низкого давления");
        add("fluid.hbm_m.heavywater", "Тяжёлая вода");
        add("fluid.hbm_m.heavywater_hot", "Горячая тяжёлая вода");
        add("fluid.hbm_m.coolant", "Хладагент");
        add("fluid.hbm_m.coolant_hot", "Горячий хладагент");
        add("fluid.hbm_m.cryogel", "Криогель");
        add("fluid.hbm_m.perfluoromethyl", "Перфторометан");
        add("fluid.hbm_m.perfluoromethyl_cold", "Холодный перфторометан");
        add("fluid.hbm_m.perfluoromethyl_hot", "Горячий перфторометан");
        add("fluid.hbm_m.sulfuric_acid", "Серная кислота");
        add("fluid.hbm_m.nitric_acid", "Азотная кислота");
        add("fluid.hbm_m.nitroglycerin", "Нитроглицерин");
        add("fluid.hbm_m.peroxide", "Пероксид водорода");
        add("fluid.hbm_m.lye", "Щёлок");
        add("fluid.hbm_m.vitriol", "Купорос");
        add("fluid.hbm_m.solvent", "Растворитель");
        add("fluid.hbm_m.fracksol", "Жидкость для гидроразрыва пласта");
        add("fluid.hbm_m.ethanol", "Этанол");
        add("fluid.hbm_m.biofuel", "Биотопливо");
        add("fluid.hbm_m.mercury", "Ртуть");
        add("fluid.hbm_m.lead", "Жидкий свинец");
        add("fluid.hbm_m.lead_hot", "Горячий жидкий свинец");
        add("fluid.hbm_m.sodium", "Жидкий натрий");
        add("fluid.hbm_m.sodium_hot", "Горячий жидкий натрий");
        add("fluid.hbm_m.calcium_solution", "Раствор кальция");
        add("fluid.hbm_m.titanium_tetrachloride", "Тетрахлорид титана");
        add("fluid.hbm_m.calcium_chloride", "Раствор хлорида кальция");
        add("fluid.hbm_m.potassium_chloride", "Раствор хлорида калия");
        add("fluid.hbm_m.chlorocalcite_solution", "Раствор хлоркальцита");
        add("fluid.hbm_m.chlorocalcite_mix", "Смешанный раствор хлоркальцита");
        add("fluid.hbm_m.chlorocalcite_cleaned", "Очищенный раствор хлоркальцита");
        add("fluid.hbm_m.bauxite_solution", "Раствор боксита");
        add("fluid.hbm_m.alumina", "Глинозём");
        add("fluid.hbm_m.sodium_aluminate", "Алюминат натрия");
        add("fluid.hbm_m.redmud", "Красный шлам");
        add("fluid.hbm_m.schrabidic", "Шрабидиевая кислота");
        add("fluid.hbm_m.aschrab", "Антишрабидий");
        add("fluid.hbm_m.sas3", "Трисульфид шрабидия");
        add("fluid.hbm_m.balefire", "Ракетное жар-топливо");
        add("fluid.hbm_m.amat", "Антиматерия");
        add("fluid.hbm_m.thorium_salt", "Жидкая ториевая соль");
        add("fluid.hbm_m.thorium_salt_hot", "Горячая жидкая ториевая соль");
        add("fluid.hbm_m.thorium_salt_depleted", "Обеднённая жидкая ториевая соль");
        add("fluid.hbm_m.watz", "Жидкий понос");
        add("fluid.hbm_m.lava", "Лава");
        add("fluid.hbm_m.concrete", "Цементный раствор");
        add("fluid.hbm_m.blood", "Кровь");
        add("fluid.hbm_m.blood_hot", "Горячая кровь");
        add("fluid.hbm_m.colloid", "Коллоидный раствор");
        add("fluid.hbm_m.smear", "Промышленное масло");
        add("fluid.hbm_m.wastefluid", "Жидкие ядерные отходы");
        add("fluid.hbm_m.radiosolvent", "Высокоэффективный растворитель");
        add("fluid.hbm_m.salient", "Зелёный сойлент");
        add("fluid.hbm_m.iongel", "Ионный гель");
        add("fluid.hbm_m.fullerene", "Раствор фуллерена");
        add("fluid.hbm_m.nitan", "100-октановое сверхтопливо NITAN©");
        add("fluid.hbm_m.dhc", "Дейтерированный углеводород");
        add("fluid.hbm_m.egg", "Растворенное яйцо");
        add("fluid.hbm_m.cholesterol", "Раствор холестерина");
        add("fluid.hbm_m.estradiol", "Раствор эстрадиола");
        add("fluid.hbm_m.pheromone", "Феромон-бустер");
        add("fluid.hbm_m.pheromone_m", "Модифицированный феромон-бустер");
        add("fluid.hbm_m.custom_demo", "Кастомный флюид демо");
        add("fluid.hbm_m.seedslurry", "Жидкая рассада");
        add("fluid.hbm_m.enderjuice", "Эндер-сок");
        add("fluid.hbm_m.xpjuice", "Жидкий опыт");
        add("fluid.hbm_m.mug", "Квас \"Царские Припасы\"");
        add("fluid.hbm_m.mug_hot", "Горячий квас \"Царские Припасы\"");
        add("fluid.hbm_m.none", "Ничего");
        add("fluid.hbm_m.death", "Осмиридовый раствор");
        add("fluid.hbm_m.pain", "Пандемониум(III) Раствор танталита");
        add("fluid.hbm_m.stellar_flux", "Звёздная материя");


        // РУДЫ

        add("block.hbm_m.uranium_ore", "Урановая руда");
        add("block.hbm_m.aluminum_ore", "Алюминиевая руда");
        add("block.hbm_m.aluminum_ore_deepslate", "Глубинная алюминиевая руда");
        add("block.hbm_m.cinnabar_ore_deepslate", "Глубинная киноварная руда");
        add("block.hbm_m.cobalt_ore_deepslate", "Глубинная кобальтовая руда");
        add("block.hbm_m.titanium_ore", "Титановая руда");
        add("block.hbm_m.titanium_ore_deepslate", "Глубинная титановая руда");
        add("block.hbm_m.tungsten_ore", "Вольфрамовая руда");
        add("block.hbm_m.asbestos_ore", "Асбестовая руда");
        add("block.hbm_m.sulfur_ore", "Серная руда");
        add("block.hbm_m.cobalt_ore", "Кобальтовая руда");
        add("block.hbm_m.lignite_ore", "Руда бурого угля");
        add("block.hbm_m.uranium_ore_deepslate", "Глубинная урановая руда");
        add("block.hbm_m.thorium_ore", "Ториевая руда");
        add("block.hbm_m.thorium_ore_deepslate", "Глубинная ториевая руда");
        add("block.hbm_m.rareground_ore", "Руда редкоземельных металлов");
        add("block.hbm_m.rareground_ore_deepslate", "Глубинная руда редкоземельных металлов");
        add("block.hbm_m.beryllium_ore", "Бериллиевая руда");
        add("block.hbm_m.beryllium_ore_deepslate", "Глубинная бериллиевая руда");
        add("block.hbm_m.fluorite_ore", "Флюоритовая руда");
        add("block.hbm_m.lead_ore", "Свинцовая руда");
        add("block.hbm_m.lead_ore_deepslate", "Глубинная свинцовая руда");
        add("block.hbm_m.cinnabar_ore", "Киноварная руда");
        // Руды паритета генерации с 1.7.10
        add("block.hbm_m.niter_ore", "Селитровая руда");
        add("block.hbm_m.niter_ore_deepslate", "Глубинная селитровая руда");
        add("block.hbm_m.lithium_ore", "Литиевая руда");
        add("block.hbm_m.lithium_ore_deepslate", "Глубинная литиевая руда");
        add("block.hbm_m.alexandrite_ore", "Александритовая руда");
        add("block.hbm_m.coltan_ore", "Колтановая руда");
        add("block.hbm_m.coltan_ore_deepslate", "Глубинная колтановая руда");
        add("block.hbm_m.sulfur_ore_deepslate", "Глубинная серная руда");
        add("block.hbm_m.tungsten_ore_deepslate", "Глубинная вольфрамовая руда");
        add("block.hbm_m.asbestos_ore_deepslate", "Глубинная асбестовая руда");
        add("block.hbm_m.fluorite_ore_deepslate", "Глубинная флюоритовая руда");
        add("block.hbm_m.lignite_ore_deepslate", "Глубинная руда бурого угля");
        add("block.hbm_m.nether_uranium_ore", "Адская урановая руда");
        add("block.hbm_m.nether_tungsten_ore", "Адская вольфрамовая руда");
        add("block.hbm_m.nether_sulfur_ore", "Адская серная руда");
        add("block.hbm_m.nether_fire_ore", "Адская фосфоритовая руда");
        add("block.hbm_m.nether_coal_ore", "Адская угольная руда");
        add("block.hbm_m.nether_cobalt_ore", "Адская кобальтовая руда");
        add("block.hbm_m.nether_plutonium_ore", "Адская плутониевая руда");
        add("block.hbm_m.nether_smoldering_ore", "Дымящаяся адская руда");
        add("block.hbm_m.depth_nether_neodymium", "Адская глубинная неодимовая руда");
        // Метеоритные руды (ориг. ru_RU.lang: tile.ore_meteor.*)
        add("block.hbm_m.ore_meteor_iron", "Метеоритная железная руда");
        add("block.hbm_m.ore_meteor_copper", "Метеоритная медная руда");
        add("block.hbm_m.ore_meteor_aluminium", "Метеоритная алюминиевая руда");
        add("block.hbm_m.ore_meteor_rareearth", "Метеоритная редкоземельная руда");
        add("block.hbm_m.ore_meteor_cobalt", "Метеоритная кобальтовая руда");
        // Руды базальта (ориг. ru_RU.lang: tile.ore_basalt_*)
        add("block.hbm_m.ore_basalt_sulfur", "Богатый серой базальт");
        add("block.hbm_m.ore_basalt_fluorite", "Богатый флюоритом базальт");
        add("block.hbm_m.ore_basalt_asbestos", "Богатый асбестом базальт");
        add("block.hbm_m.ore_basalt_gem", "Богатый самоцветами базальт");
        add("block.hbm_m.ore_basalt_molysite", "Богатый молизитом базальт");
        // ore_volcano (ориг. BlockFissure, ru_RU.lang: tile.ore_volcano.name)
        add("block.hbm_m.ore_volcano", "Геотермальный источник");
        add("block.hbm_m.tikite_ore", "Тикитовая руда");
        add("block.hbm_m.ore_oil_sand", "Нефтеносный песок");
        add("block.hbm_m.australium_ore", "Аустралиумовая руда");
        add("block.hbm_m.gneiss_iron_ore", "Гнейсовая железная руда");
        add("block.hbm_m.gneiss_gold_ore", "Гнейсовая золотая руда");
        add("block.hbm_m.gneiss_uranium_ore", "Гнейсовая урановая руда");
        add("block.hbm_m.gneiss_copper_ore", "Гнейсовая медная руда");
        add("block.hbm_m.gneiss_asbestos_ore", "Гнейсовая асбестовая руда");
        add("block.hbm_m.gneiss_lithium_ore", "Гнейсовая литиевая руда");
        add("block.hbm_m.gneiss_rare_ore", "Гнейсовая руда редкоземельных металлов");
        add("block.hbm_m.gneiss_gas_ore", "Гнейсовая газовая руда");
        add("block.hbm_m.crate_iron", "Железный ящик");
        add("block.hbm_m.crate_steel", "Стальной ящик");
        add("block.hbm_m.crate_desh", "Деш ящик");
        add("block.hbm_m.crate_tungsten", "Вольфрамовый ящик");
        add("block.hbm_m.crate_template", "Шаблонный ящик");

        add("block.hbm_m.waste_leaves", "Мёртвая листва");
        add("block.hbm_m.block_graphite", "Графитовый блок");
        add("block.hbm_m.block_slag", "Блок шлака");
        add("block.hbm_m.deco_rbmk", "Декоративный блок РБМК");
        add("block.hbm_m.deco_rbmk_panel", "Декоративная панель РБМК");
        add("block.hbm_m.deco_rbmk_panel_slab2", "Панельная плита РБМК");
        add("block.hbm_m.deco_rbmk_smooth", "Гладкий декоративный блок РБМК");
        add("block.hbm_m.deco_rbmk_smooth_panel", "Гладкая декоративная панель РБМК");
        add("block.hbm_m.deco_rbmk_smooth_panel_slab2", "Гладкая панельная плита РБМК");
        add("block.hbm_m.electric_furnace", "Электропечь");
        add("block.hbm_m.emp", "ЭМИ-устройство");
        add("block.hbm_m.furnace_brick", "Кирпичная печь");
        add(ModBlocks.MACHINE_GASCENT.get(), "Газовая центрифуга");
        add("block.hbm_m.machine_blast_furnace", "Доменная печь");
        add("block.hbm_m.oil_pipe", "Нефтепровод");
        add("block.hbm_m.ore_bedrock_mineral", "Коренное месторождение минералов");
        add("block.hbm_m.ore_bedrock_oil", "Коренное месторождение нефти");
        add("block.hbm_m.ore_oil_empty", "Истощённое месторождение нефти");
        add("block.hbm_m.refinery", "Нефтеперерабатывающий завод");
        add("block.hbm_m.slag", "Шлак");
        add("block.hbm_m.universal_machine_part", "Универсальная деталь машины");
        add("block.hbm_m.zirnox_deb_blank", "Обломки ZIRNOX");
        add("block.hbm_m.zirnox_deb_concrete", "Бетонные обломки ZIRNOX");
        add("block.hbm_m.zirnox_deb_element", "Топливные обломки ZIRNOX");
        add("block.hbm_m.zirnox_deb_exchanger", "Обломки теплообменника ZIRNOX");
        add("block.hbm_m.zirnox_deb_shrapnel", "Шрапнель ZIRNOX");
        add("block.hbm_m.zirnox_destroyed", "Разрушенный реактор ZIRNOX");
        add("block.hbm_m.ancient_scrap", "Древние обломки");
        add("block.hbm_m.ash_digamma", "Пепел");
        add("block.hbm_m.asphalt_light", "Асфальтированный светящийся камень");
        add("block.hbm_m.barbed_wire_acid", "Кислотная колючая проволока");
        add("block.hbm_m.barbed_wire_ultradeath", "Радиоактивная колючая проволока");
        add("block.hbm_m.basalt", "Базальт");
        add("block.hbm_m.basalt_smooth", "Гладкий базальт");
        add("block.hbm_m.basalt_tiles", "Базальтовая плитка");
        add("block.hbm_m.block_aluminium", "Алюминиевый блок");
        add("block.hbm_m.block_asbestos", "Асбест");
        add("block.hbm_m.block_bakelite", "Блок бакелита");
        add("block.hbm_m.block_c4", "Блок C-4");
        add("block.hbm_m.block_coltan", "Блок колтана");
        add("block.hbm_m.block_corium", "Кориум");
        add("block.hbm_m.block_corium_cobble", "Буриум");
        add("block.hbm_m.block_euphemium_cluster", "Эвфемиево-вытравленный кластер шрабидия");
        add("block.hbm_m.block_fiberglass", "Рулон стекловолокна");
        add("block.hbm_m.block_fluorite", "Флюоритовый блок");
        add("block.hbm_m.block_insulator", "Рулон изолятора");
        add("block.hbm_m.block_lithium", "Литиевый блок");
        add("block.hbm_m.block_magnetized_tungsten", "Блок намагниченного вольфрама");
        add("block.hbm_m.block_meteor_broken", "Разбитый блок метеорита");
        add("block.hbm_m.block_meteor_molten", "Горячий метеоритный булыжник");
        add("block.hbm_m.block_meteor_treasure", "Блок метеоритных сокровищ");
        add("block.hbm_m.block_niter", "Блок селитры");
        add("block.hbm_m.block_polymer", "Блок полимера");
        add("block.hbm_m.block_pu_mix", "Блок плутония реакторного качества");
        add("block.hbm_m.block_red_phosphorus", "Блок красного фосфора");
        add("block.hbm_m.block_rubber", "Блок резины");
        add("block.hbm_m.block_semtex", "Блок семтекса");
        add("block.hbm_m.block_smore", "Блок с'мора");
        add("block.hbm_m.block_sulfur", "Блок серы");
        add("block.hbm_m.block_tantalium", "Блок тантала");
        add("block.hbm_m.block_trinitite", "Тринититовый блок");
        add("block.hbm_m.block_tritium", "Блок тритиевых пробирок");
        add("block.hbm_m.block_waste", "Блок ядерных отходов");
        add("block.hbm_m.block_waste_vitrified", "Блок остеклованных ядерных отходов");
        add("block.hbm_m.block_white_phosphorus", "Блок белого фосфора");
        add("block.hbm_m.block_yellowcake", "Блок жёлтого кека");
        add("block.hbm_m.boxcar", "Грузовой вагон");
        add("block.hbm_m.brick_asbestos", "Асбестовые кирпичи");
        add("block.hbm_m.brick_compound", "Композитная сетка");
        add("block.hbm_m.brick_forgotten", "Блок");
        add("block.hbm_m.brick_jungle", "Энаргитовые кирпичи");
        add("block.hbm_m.brick_jungle_circle", "Круг Механиста");
        add("block.hbm_m.brick_jungle_cracked", "Потресканные энаргитовые кирпичи");
        add("block.hbm_m.brick_jungle_fragile", "Хрупкие энаргитовые кирпичи");
        add("block.hbm_m.brick_jungle_glyph", "Энаргитовые кирпичи с глифами");
        add("block.hbm_m.brick_jungle_lava", "Магматические энаргитовые кирпичи");
        add("block.hbm_m.brick_jungle_mystic", "Магические энаргитовые кирпичи");
        add("block.hbm_m.brick_jungle_ooze", "Радиоактивные энаргитовые кирпичи");
        add("block.hbm_m.brick_jungle_trap", "Энаргитовые кирпичи-ловушка");
        add("block.hbm_m.brick_red", "Кирпичи красной комнаты");
        add("block.hbm_m.broadcaster_pc", "Повреждённый передатчик");
        add("block.hbm_m.cable_detector", "Редстоун-рубильник");
        add("block.hbm_m.cable_diode", "Диод из красной меди");
        add("block.hbm_m.cable_switch", "Рубильник");
        add("block.hbm_m.capacitor_copper", "Старый конденсатор");
        // Сиблинги (bus/gold/niobium/schrabidate/tantalium) отсутствовали в ru_RU.lang оригинала,
        // но 1.7.10 падал в fallback на en_US — копируем EN-строки, чтобы воссоздать видимый
        // результат оригинала, иначе 1.20.1 рендерит сырые ключи.
        add("block.hbm_m.capacitor_bus", "Capacitor Bus (LEGACY)");
        add("block.hbm_m.capacitor_gold", "Golden Capacitor (LEGACY)");
        add("block.hbm_m.capacitor_niobium", "Niobium Capacitor (LEGACY)");
        add("block.hbm_m.capacitor_schrabidate", "Schrabidate Capacitor (LEGACY)");
        add("block.hbm_m.capacitor_tantalium", "Tantalum Capacitor (LEGACY)");
        add("container.hbm_m.machine_capacitor", "Capacitor");
        // Порт tile.capacitor.desc / tile.capacitor_bus.desc (ru_RU.lang 5047-5049) + статов.
        add("tooltip.hbm_m.capacitor.desc", "Вход: Сверху\nВыход: Снизу через шину");
        add("tooltip.hbm_m.capacitor_bus.desc", "Выходной блок для конденсаторов\nМожет быть подключен по прямой линии");
        add("tooltip.hbm_m.capacitor.capacity", "Вмещает до %s HE");
        add("tooltip.hbm_m.capacitor.charge_speed", "Скорость заряда: %s HE");
        add("tooltip.hbm_m.capacitor.discharge_speed", "Скорость разряда: %s HE");
        add("tooltip.hbm_m.capacitor.stored", "%s / %s HE");
        add("block.hbm_m.cargo_elevator", "Грузовой лифт");
        add("block.hbm_m.charge_c4", "Подрывной заряд");
        add("block.hbm_m.charge_dynamite", "Бомба с таймером");
        add("block.hbm_m.charge_miner", "Шахтёрский заряд с таймером");
        add("block.hbm_m.charge_semtex", "Шахтёрский заряд с семтексом");
        add("block.hbm_m.chlorine_gas", "Хлор");
        add("block.hbm_m.cluster_aluminium", "Алюминиевый рудный кластер");
        add("block.hbm_m.cluster_copper", "Медный рудный кластер");
        add("block.hbm_m.cluster_depth_iron", "Глубинный железорудный кластер");
        add("block.hbm_m.cluster_depth_titanium", "Глубинный титановый рудный кластер");
        add("block.hbm_m.cluster_depth_tungsten", "Глубинный вольфрамовый рудный кластер");
        add("block.hbm_m.cluster_iron", "Железорудный кластер");
        add("block.hbm_m.cluster_titanium", "Титановый рудный кластер");
        add("block.hbm_m.cm_flux", "Приёмник нейтронного потока");
        add("block.hbm_m.cm_heat", "Теплоприёмник");
        add("block.hbm_m.cmb_brick", "Плита из стали Альянса");
        add("block.hbm_m.cmb_brick_reinforced", "Усиленные кирпичи из стали Альянса");
        add("block.hbm_m.compact_launcher", "Компактная пусковая площадка");
        add("block.hbm_m.crane_boxer", "Конвейерный упаковщик");
        add("block.hbm_m.crane_extractor", "Конвейерный извлекатель");
        add("block.hbm_m.crane_grabber", "Конвейерный сборщик");
        add("block.hbm_m.crane_inserter", "Конвейерный вставщик");
        add("block.hbm_m.crane_partitioner", "Вставщик окислителя");
        add("block.hbm_m.crane_router", "Конвейерный сортировщик");
        add("block.hbm_m.crane_splitter", "Конвейерный разделитель");
        add("block.hbm_m.crane_unboxer", "Конвейерный распаковщик");
        add("block.hbm_m.crate_ammo", "Ящик из звёздного металла");
        add("block.hbm_m.crate_can", "Ящик с консервами");
        add("block.hbm_m.crate_jungle", "Ящик из энаргита");
        add("block.hbm_m.crate_red", "Красный ящик");
        add("block.hbm_m.deco_beryllium", "Бериллиевый декоративный блок");
        add("block.hbm_m.deco_lead", "Свинцовый декоративный блок");
        add("block.hbm_m.deco_red_copper", "Красномедный декоративный блок");
        add("block.hbm_m.deco_tungsten", "Вольфрамовый декоративный блок");
        add("block.hbm_m.depth_dnt", "ДНТ-усиленные глубинные кирпичи");
        add("block.hbm_m.det_charge", "Заряд взрывчатки");
        add("block.hbm_m.det_cord", "Детонирующий шнур");
        add("block.hbm_m.det_nuke", "Ядерный заряд");
        add("block.hbm_m.dfc_core", "Ядро реактора тёмного синтеза");
        add("block.hbm_m.dfc_emitter", "Излучатель РТС");
        add("block.hbm_m.dfc_injector", "Топливный инжектор РТС");
        add("block.hbm_m.dfc_receiver", "Приёмник РТС");
        add("block.hbm_m.dfc_stabilizer", "Стабилизатор РТС");
        add("block.hbm_m.dirt_dead", "Мёртвая земля");
        add("block.hbm_m.dirt_oily", "Пропитанная нефтью земля");
        add("block.hbm_m.drone_crate", "Пассивный ящик для дронов");
        add("block.hbm_m.drone_crate_provider", "Ящик снабжения для дронов");
        add("block.hbm_m.drone_crate_requester", "Ящик запроса для дронов");
        add("block.hbm_m.drone_dock", "Дрон-станция");
        add("block.hbm_m.drone_waypoint", "Путевая точка для дронов");
        add("block.hbm_m.drone_waypoint_request", "Логистическая путевая точка для дронов");
        add("block.hbm_m.ducrete", "Дюкретовая плитка");
        add(ModBlocks.DUCRETE_SLAB.get(), "Плита из дюкрета");
        add(ModBlocks.DUCRETE_TILE_SLAB.get(), "Плита из дюкретовой плитки");
        add("block.hbm_m.dynamite", "Динамит");
        add("block.hbm_m.factory_advanced_hull", "Корпус усовершенствованной фабрики");
        add("block.hbm_m.factory_titanium_hull", "Корпус базовой фабрики");
        add("block.hbm_m.fence_metal", "Проволочная сетка");
        add("block.hbm_m.fence_metal_post", "Столб проволочной сетки");
        add("block.hbm_m.field_disturber", "Подавитель высокоэнергетических полей");
        add("block.hbm_m.fire_digamma", "Затяжная Дигамма");
        add("block.hbm_m.fireworks", "Батарея фейерверков");
        add("block.hbm_m.fissure_bomb", "Вулканическая бомба");
        add("block.hbm_m.flame_war", "Война в коробке");
        add("block.hbm_m.fluid_counter_valve", "Жидкостный клапан со счётчиком");
        add("block.hbm_m.fluid_duct_box", "Универсальная жидкостная труба (Boxduct)");
        add("block.hbm_m.fluid_duct_exhaust", "Выхлопная труба");
        add("block.hbm_m.fluid_duct_paintable", "Окрашиваемая универсальная жидкостная труба");
        add("block.hbm_m.fluid_duct_paintable_block_exhaust", "Окрашиваемая покрытая выхлопная труба");
        add("block.hbm_m.fluid_switch", "Редстоун-жидкостный клапан");
        add("block.hbm_m.foundry_mold", "Малый литейный резервуар");
        add("block.hbm_m.foundry_outlet", "Литейный спуск");
        add("block.hbm_m.foundry_slagtap", "Литейный спуск для шлака");
        add("block.hbm_m.foundry_tank", "Литейный бассейн");
        add("block.hbm_m.frozen_dirt", "Замороженная земля");
        add("block.hbm_m.frozen_grass", "Замороженная трава");
        add("block.hbm_m.frozen_log", "Замороженное бревно");
        add("block.hbm_m.frozen_planks", "Замороженные доски");
        add("block.hbm_m.fusion_component", "Сверхпроводящие катушки (BSCCO)");
        add("block.hbm_m.fusion_hatch", "Люк доступа термоядерного реактора");
        add("block.hbm_m.fusion_heater", "Компонент нагревателя плазмы");
        add("block.hbm_m.gas_asbestos", "Частицы асбеста в воздухе");
        add("block.hbm_m.gas_coal", "Воздушная угольная пыль");
        add("block.hbm_m.gas_explosive", "Взрывоопасный газ");
        add("block.hbm_m.gas_flammable", "Горючий газ");
        add("block.hbm_m.gas_meltdown", "Газ из активной зоны");
        add("block.hbm_m.gas_monoxide", "Угарный газ");
        add("block.hbm_m.gas_radon", "Радон");
        add("block.hbm_m.gas_radon_dense", "Плотный радон");
        add("block.hbm_m.gas_radon_tomb", "Могильный газ");
        add("block.hbm_m.geiger", "Счётчик Гейгера");
        add("block.hbm_m.glass_ash", "Пепельное стекло");
        add("block.hbm_m.glass_boron", "Борное стекло");
        add("block.hbm_m.glass_lead", "Свинцовое стекло");
        add("block.hbm_m.glass_polarized", "Поляризованное стекло");
        add("block.hbm_m.glass_polonium", "Полониевое стекло");
        add("block.hbm_m.glass_quartz", "Кварцевое стекло");
        add("block.hbm_m.glass_trinitite", "Тринититовое стекло");
        add("block.hbm_m.glass_uranium", "Урановое стекло");
        add("block.hbm_m.glyphid_base", "Блок улья глифидов");
        add(ModBlocks.GLYPHID_BASE_INFESTED.get(), "Блок улья глифидов (Заражённый)");
        add(ModBlocks.GLYPHID_BASE_RADIOACTIVE.get(), "Блок улья глифидов (Радиоактивный)");
        add(ModBlocks.GLYPHID_SPAWNER.get(), "Спавнер улья глифидов");
        add(ModBlocks.GLYPHID_SPAWNER_INFESTED.get(), "Спавнер улья глифидов (Заражённый)");
        add(ModBlocks.GLYPHID_SPAWNER_RADIOACTIVE.get(), "Спавнер улья глифидов (Радиоактивный)");
        add("block.hbm_m.gravel_diamond", "Измельчённые алмазы");
        add("block.hbm_m.gravel_obsidian", "Измельчённый обсидиан");
        add("block.hbm_m.hadron_coil_alloy", "Плотная сверхпроводящая катушка");
        add("block.hbm_m.hadron_coil_chlorophyte", "Плотная хлорофитовая катушка");
        add("block.hbm_m.hadron_coil_gold", "Плотная золотая катушка");
        add("block.hbm_m.hadron_coil_magtung", "Плотная сверхпроводящая 4000K катушка");
        add("block.hbm_m.hadron_coil_mese", "Плотная месе катушка");
        add("block.hbm_m.hadron_coil_neodymium", "Плотная неодимовая катушка");
        add("block.hbm_m.hadron_coil_schrabidate", "Плотная шрабидатавая катушка");
        add("block.hbm_m.hadron_coil_schrabidium", "Плотная шрабидиевая катушка");
        add("block.hbm_m.hadron_coil_starmetal", "Плотная звёзднометаллическая катушка");
        add("block.hbm_m.hev_battery_block", "Батарея костюма");
        add("item.hbm_m.hev_battery", "Батарея костюма");
        add(ModBlocks.BOOK_GUIDE.get(), "Книга знаний");
        add("block.hbm_m.icf_block", "Лазер ICF");
        add("block.hbm_m.icf_component", "Стабилизатор ICF");
        add("block.hbm_m.icf_controller", "Контроллер лазера ICF");
        add("block.hbm_m.ladder_aluminium", "Алюминиевая лестница");
        add("block.hbm_m.ladder_cobalt", "Кобальтовая лестница");
        add("block.hbm_m.ladder_copper", "Медная лестница");
        add("block.hbm_m.ladder_gold", "Золотая лестница");
        add("block.hbm_m.ladder_iron", "Железная лестница");
        add("block.hbm_m.ladder_lead", "Свинцовая лестница");
        add("block.hbm_m.ladder_steel", "Стальная лестница");
        add("block.hbm_m.ladder_sturdy", "Прочная деревянная лестница");
        add("block.hbm_m.ladder_titanium", "Титановая лестница");
        add("block.hbm_m.ladder_tungsten", "Вольфрамовая лестница");
        add("block.hbm_m.lamp_demon", "Лампа из заряда-демона");
        add("block.hbm_m.lamp_tritium_blue_off", "Синяя тритиевая лампа");
        add("block.hbm_m.lamp_tritium_blue_on", "Синяя тритиевая лампа");
        add("block.hbm_m.lamp_tritium_green_off", "Зелёная тритиевая лампа");
        add("block.hbm_m.lamp_tritium_green_on", "Зелёная тритиевая лампа");
        add("block.hbm_m.launch_table", "Большая пусковая площадка");
        add("block.hbm_m.logic_block", "Блок действия подземелья");
        add("block.hbm_m.machine_boiler", "Бойлер");
        add("block.hbm_m.machine_controller", "Блок удалённого доступа к реактору");
        add("block.hbm_m.machine_crystallizer", "Рудный окислитель");
        add("block.hbm_m.machine_detector", "Детектор мощности");
        add("block.hbm_m.machine_drain", "Сливная труба");
        add("block.hbm_m.machine_epress", "Электрический пресс");
        add("block.hbm_m.machine_fluidtank", "Цистерна");
        add("block.hbm_m.machine_forcefield", "Излучатель силового поля");
        add("block.hbm_m.machine_icf_press", "Топливный пресс ICF");
        add("block.hbm_m.machine_keyforge", "Стол мастера по замкам");
        add("block.hbm_m.machine_microwave", "Микроволновка");
        add("block.hbm_m.machine_mining_laser", "Шахтёрский лазер");
        add("block.hbm_m.machine_missile_assembly", "Ракетосборочная станция");
        add("block.hbm_m.machine_press", "Твердотопливный пресс");
        add("block.hbm_m.machine_puf6_tank", "Бочка гексафторида плутония");
        add("block.hbm_m.machine_radar", "Радар");
        add("block.hbm_m.machine_refinery", "Нефтеперерабатывающий завод");
        add("block.hbm_m.machine_satlinker", "Менеджер ID спутников");
        add("block.hbm_m.machine_solar_boiler", "Бойлер солнечной башни");
        add("block.hbm_m.machine_storage_drum", "Бочка для захоронения ядерных отходов");
        add("block.hbm_m.machine_teleporter", "Телепорт");
        add("block.hbm_m.machine_transformer", "Трансформатор 10k-20Гц");
        add("block.hbm_m.machine_uf6_tank", "Бочка гексафторида урана");
        add("block.hbm_m.machine_waste_drum", "Бочка с отработанным топливом");
        add("block.hbm_m.mass_storage", "Накопительный блок");
        add("block.hbm_m.meteor_spawner", "Сборщик киберкрабов");
        add("block.hbm_m.mine_he", "Противотанковая мина");
        add("block.hbm_m.mine_naval", "Морская мина");
        add("block.hbm_m.mine_shrap", "Мина со шрапнелью");
        add("block.hbm_m.moon_turf", "Лунный грунт");
        add("block.hbm_m.mush", "Светящийся гриб");
        add("block.hbm_m.oil_spill", "Разлитая нефть");
        add("block.hbm_m.ore_gneiss_uranium_scorched", "Обожжённая сланцевая урановая руда");
        add("block.hbm_m.ore_nether_uranium_scorched", "Обожжённая адская урановая руда");
        add("block.hbm_m.ore_tektite_osmiridium", "Перемешанный с осмиридием тектит");
        add("block.hbm_m.ore_uranium_scorched", "Обожжённая урановая руда");
        add("block.hbm_m.pile_block", "Чикагская поленница");
        add("block.hbm_m.pile_brick", "Графитовые блоки Чикагской поленницы");
        // CP-1 pile channel blocks (NEXT не содержит русских названий — перевод best-effort)
        add("block.hbm_m.block_graphite_rod", "Управляющий стержень поленницы");
        add("block.hbm_m.block_graphite_detector", "Нейтронный детектор поленницы");
        add("block.hbm_m.block_graphite_drilled", "Просверленный графит");
        add("desc.shared.cp1FuelAssembly", "ТОПЛИВНАЯ СБОРКА CP1 %s %s %s");
        add("desc.shared.flux", "ФЛЮКС: %s");
        // Подсказки стержней CP-1 (NEXT ItemPileRod; desc.item.pileRod = NEXT ru_ru.json:2820
        // дословно — NEXT содержит только этот ключ, два .desc-ключа best-effort)
        add("desc.item.pileRod", "§eПКМ по просверлённому графиту для вставки\n§eПКМ отвёрткой чтобы извлечь\n");
        add("item.hbm_m.pile_rod_boron.desc", "§9[Поглотитель нейтронов]\n§eНажмите, чтобы переключить");
        add("item.hbm_m.pile_rod_detector.desc",
                "§9[Детектор/Поглотитель нейтронов]\n§eИспользуйте дефузер, чтобы увеличить/уменьшить лимит нейтронов\n§eИспользуйте отвёртку без Shift, чтобы проверить флюкс");
        // CP-1 fuel readout (NEXT не содержит русских переводов — best-effort)
        add("desc.block.graphiteFuel.depletion", "ВЫРАБОТКА: %s");
        add("desc.block.graphiteFuel.heat", "ТЕПЛО: %s");
        add("desc.block.graphiteFuel.pu239Rich", "ОБОГАЩЕНО PU-239");
        add("block.hbm_m.block_graphite_fuel", "Урановый топливный блок CP-1");
        add("block.hbm_m.block_graphite_plutonium", "Топливный блок CP-1 (плутоний)");
        // Нейтронный источник CP-1 (NEXT не содержит русских переводов — best-effort,
        // в стиле остальных блоков канала CP-1)
        add("block.hbm_m.block_graphite_source", "Нейтронный источник CP-1");
        add("block.hbm_m.pink_log", "Розовое дерево");
        add("block.hbm_m.pink_planks", "Розовые доски");
        add("block.hbm_m.pipe_anchor", "Труба с анкером");
        add("block.hbm_m.plasma_heater", "Нагреватель плазмы");
        add("block.hbm_m.pneumatic_storage_access", "Пневмосистема хранения - Терминал доступа");
        add("block.hbm_m.pneumatic_storage_clutter", "Пневмосистема хранения — Буферное хранилище");
        add("block.hbm_m.pneumatic_storage_exporter", "Пневмосистема хранения - Экспортёр");
        add("block.hbm_m.pneumatic_storage_importer", "Пневмосистема хранения - Импортёр");
        add("block.hbm_m.pneumatic_storage_mono", "Пневмосистема хранения - Монохранилище");
        add("block.hbm_m.pneumatic_tube", "Пневмотруба");
        add("block.hbm_m.pneumatic_tube_paintable", "Окрашиваемая пневмотруба");
        add("block.hbm_m.press_preheater", "Внешний нагреватель пресса");
        add("block.hbm_m.pwr_block", "Водо-водяной энергетический реактор (ВВЭР)");
        add("block.hbm_m.pwr_casing", "Внешняя обшивка ВВЭР");
        add("block.hbm_m.pwr_channel", "Каналы с охладителем ВВЭР");
        add("block.hbm_m.pwr_control", "Регулирующие стержни ВВЭР");
        add("block.hbm_m.pwr_controller", "Контроллер ВВЭР");
        add("block.hbm_m.pwr_fuel", "Топливный стержень ВВЭР");
        add("block.hbm_m.pwr_heatex", "Теплообменник ВВЭР");
        add("block.hbm_m.pwr_heatsink", "Радиатор ВВЭР");
        add("block.hbm_m.pwr_neutron_source", "Источник нейтронов ВВЭР");
        add("block.hbm_m.pwr_port", "Люк доступа ВВЭР");
        add("block.hbm_m.pwr_reflector", "Нейтронный отражатель ВВЭР");
        add("block.hbm_m.radio_autocal", "Автоматический калькулятор AUTOCAL");
        add("block.hbm_m.radio_telex", "Телекс");
        add("block.hbm_m.radio_torch_controller", "Редстоун-по-радио контроллер");
        add("block.hbm_m.radio_torch_counter", "Редстоун-по-радио счётчик предметов");
        add("block.hbm_m.radio_torch_logic", "Редстоун-по-радио логический приёмник");
        add("block.hbm_m.radio_torch_reader", "Редстоун-по-радио считыватель");
        add("block.hbm_m.radio_torch_receiver", "Редстоун-по-радио приёмник");
        add("block.hbm_m.radio_torch_sender", "Редстоун-по-радио передатчик");
        add("block.hbm_m.radiobox", "Коробка управления вредителями Розенберга");
        add("block.hbm_m.radiorec", "FM радио");
        add("block.hbm_m.rail_booster", "Ускоряющие высокоскоростные рельсы");
        add("block.hbm_m.rail_highspeed", "Высокоскоростные рельсы");
        add("block.hbm_m.rail_narrow", "Узкоколейные вагонеточные рельсы");
        add("block.hbm_m.rail_wood", "Деревянные рельсы");
        add("block.hbm_m.rebar", "Арматура");
        add("block.hbm_m.red_cable_box", "Провод из красной меди (Boxcable)");
        add("block.hbm_m.red_cable_box_1", "Провод из красной меди (Boxcable)");
        add("block.hbm_m.red_cable_box_2", "Провод из красной меди (Boxcable)");
        add("block.hbm_m.red_cable_box_3", "Провод из красной меди (Boxcable)");
        add("block.hbm_m.red_cable_box_4", "Провод из красной меди (Boxcable)");
        add("block.hbm_m.reinforced_brick", "Усиленный бетон");
        add("block.hbm_m.reinforced_ducrete", "Усиленный дюкрет");
        add("block.hbm_m.reinforced_glass_pane", "Усиленная стеклянная панель");
        add("block.hbm_m.reinforced_laminate", "Усиленный ламинат");
        add("block.hbm_m.reinforced_laminate_pane", "Усиленная ламинатная панель");
        add("block.hbm_m.reinforced_lamp_off", "Усиленная лампа");
        add("block.hbm_m.reinforced_lamp_on", "Усиленная лампа");
        add("block.hbm_m.reinforced_light", "Усиленный светящийся камень");
        add("block.hbm_m.reinforced_sand", "Усиленный песчаник");
        add("block.hbm_m.safe", "Сейф");
        add("block.hbm_m.sand_boron", "Борный песок");
        add("block.hbm_m.sand_dirty", "Пропитанный нефтью песок");
        add("block.hbm_m.sand_dirty_red", "Пропитанный нефтью красный песок");
        add("block.hbm_m.sand_lead", "Свинцовый песок");
        add("block.hbm_m.sand_polonium", "Полониевый песок");
        add("block.hbm_m.sand_quartz", "Кварцевый песок");
        add("block.hbm_m.sand_uranium", "Урановый песок");
        add("block.hbm_m.sandbags", "Мешки с песком");
        add("block.hbm_m.sat_dock", "Станция посадки груза");
        add("block.hbm_m.seal_controller", "Открыватель люка пусковой шахты");
        add("block.hbm_m.seal_frame", "Рама люка пусковой шахты");
        add("block.hbm_m.seal_hatch", "Люк пусковой шахты");
        add("block.hbm_m.semtex", "Семтекс");
        add("block.hbm_m.solar_mirror", "Зеркало-гелиостат");
        add("block.hbm_m.soyuz_capsule", "Грузовая посадочная капсула");
        add("block.hbm_m.soyuz_launcher", "Стартовая платформа \"Союза\"");
        add("block.hbm_m.spikes", "Шипы");
        add("block.hbm_m.steel_corner", "Стальной угол");
        add("block.hbm_m.steel_roof", "Плоская стальная крыша");
        add("block.hbm_m.steel_scaffold", "Стальные подмостки");
        add("block.hbm_m.steel_wall", "Стальная стенка");
        add("block.hbm_m.stone_cracked", "Треснутый камень");
        add("block.hbm_m.stone_depth", "Глубинный камень");
        add("block.hbm_m.stone_depth_nether", "Адский глубинный камень");
        add("block.hbm_m.stone_gneiss", "Графитовый сланец");
        add("block.hbm_m.stone_porous", "Пористый камень");
        add("block.hbm_m.struct_icf_core", "Ядро инерциального термоядерного реактора (ICF)");
        add("block.hbm_m.struct_launcher", "Блок-компонент пусковой площадки");
        add("block.hbm_m.struct_launcher_core", "Ядро компактной пусковой площадки");
        add("block.hbm_m.struct_launcher_core_large", "Ядро большой пусковой площадки");
        add("block.hbm_m.struct_scaffold", "Подмосток пусковой площадки");
        add("block.hbm_m.struct_soyuz_core", "Ядро стартовой площадки Союза");
        add("block.hbm_m.struct_torus_core", "Ядро основной камеры (Термоядерный реактор)");
        add("block.hbm_m.struct_watz_core", "Ядро Ватцз-реактора");
        add("block.hbm_m.tektite", "Тектит");
        add("block.hbm_m.teleanchor", "Телепортационный якорь");
        add("block.hbm_m.tesla", "Катушка Теслы");
        add("block.hbm_m.therm_endo", "Эндотермическая бомба");
        add("block.hbm_m.therm_exo", "Экзотермическая бомба");
        add("block.hbm_m.tile_lab", "Лабораторная плитка");
        add("block.hbm_m.tile_lab_broken", "Разбитая лабораторная плитка");
        add("block.hbm_m.tile_lab_cracked", "Треснувшая лабораторная плитка");
        add("block.hbm_m.trapdoor_steel", "Стальной люк");
        add("block.hbm_m.vacuum", "Вакуум");
        add("block.hbm_m.vent_chlorine", "Хлорный клапан");
        add("block.hbm_m.vent_chlorine_seal", "Хлорный уплотнитель");
        add("block.hbm_m.vent_cloud", "Воздушный клапан с облаком");
        add("block.hbm_m.vent_pink_cloud", "Воздушный клапан с розовым облаком");
        add("block.hbm_m.volcano_core", "Вулканическое ядро");
        add("block.hbm_m.volcano_rad_core", "Радиоактивное вулканическое ядро");
        // ru_RU.lang оригинала: обе лавы — «Вулканическая лава»
        add("block.hbm_m.volcanic_lava_block", "Вулканическая лава");
        add("block.hbm_m.rad_lava_block", "Вулканическая лава");
        add("block.hbm_m.wand_air", "Блок для структурной палочки (Air)");
        add("block.hbm_m.wand_jigsaw", "Блок для структурной палочки (Jigsaw)");
        add("block.hbm_m.wand_logic", "Блок для структурной палочки (Logic)");
        add("block.hbm_m.wand_loot", "Блок для структурной палочки (Lootable)");
        add("block.hbm_m.waste_earth", "Мёртвая трава");
        add("block.hbm_m.waste_mycelium", "Светящийся мицелий");
        add("block.hbm_m.waste_trinitite", "Тринититовый песок");
        add("block.hbm_m.waste_trinitite_red", "Красный тринититовый песок");
        add("block.hbm_m.watz_cooler", "Суперохладитель реактора Ватцза");
        add("block.hbm_m.watz_element", "Камера реакции Ватцза");
        add("block.hbm_m.watz_end", "Стабилизатор реактора Ватцза");
        add("block.hbm_m.watz_end_bolted", "Стабилизатор реактора Ватцза (Заклепанный)");
        add("block.hbm_m.wood_barrier", "Деревянный барьер");

        // MACHINE GUI
        
        add("tooltip.hbm_m.armor_table.main_slot", "Вставьте броню, чтобы её модифицировать...");
        add("tooltip.hbm_m.slot", "Слот");
        add("tooltip.hbm_m.armor_table.helmet_slot", "Шлем");
        add("tooltip.hbm_m.armor_table.chestplate_slot", "Нагрудник");
        add("tooltip.hbm_m.armor_table.leggings_slot", "Поножи");
        add("tooltip.hbm_m.armor_table.boots_slot", "Ботинки");
        add("tooltip.hbm_m.armor_table.battery_slot", "Аккумулятор");
        add("tooltip.hbm_m.armor_table.special_slot", "Особое");
        add("tooltip.hbm_m.armor_table.plating_slot", "Пластина");
        add("tooltip.hbm_m.armor_table.casing_slot", "Обшивка");
        add("tooltip.hbm_m.armor_table.servos_slot", "Сервоприводы");

        // POWER ARMOR CONTROLS
        add("key.hbm_m.power_armor_dash", "Рывок силовой брони");
        add("key.hbm_m.power_armor_vats", "VATS силовой брони");
        add("key.hbm_m.power_armor_thermal", "Тепловизор силовой брони");
        add("key.hbm_m.rbmk_crane_up", "РБМК Кран: вверх");
        add("key.hbm_m.rbmk_crane_down", "РБМК Кран: вниз");
        add("key.hbm_m.rbmk_crane_left", "РБМК Кран: влево");
        add("key.hbm_m.rbmk_crane_right", "РБМК Кран: вправо");
        add("key.hbm_m.rbmk_crane_load", "РБМК Кран: загрузка");
        add("key.hbm_m.copy_tool_alt", "Устройство настройки: Переключить вставку");
        add("key.hbm_m.copy_tool_ctrl", "Устройство настройки: Применить к трубам");

        // УСТРОЙСТВО НАСТРОЙКИ (ItemSettingsTool)
        add("tooltip.hbm_m.settings_tool.1", "Копирует настройки (фильтры, тип жидкости и т.д.) машин");
        add("tooltip.hbm_m.settings_tool.2", "Shift+ПКМ — копировать, ПКМ — вставить");
        add("tooltip.hbm_m.settings_tool.3", "Ctrl+ПКМ по трубам — вставить настройки в несколько труб");
        add("tooltip.hbm_m.settings_tool.none", " Пусто ");
        add("chat.hbm_m.settings_tool.copied", "Настройки скопированы: %s");
        add("chat.hbm_m.settings_tool.copy_failed", "Ошибка копирования, машина не поддерживает устройство настройки: %s");
        add("copytool.filter", "Фильтр");
        add("copytool.invertRedstone", "Инвертированный редстоун");
        add("copytool.invertFilter", "Инвертированный фильтр");
        add("copytool.speed", "Скорость");

        // ГАЗОВЫЙ ФАКЕЛ / ДВИГАТЕЛЬ ВНУТРЕННЕГО СГОРАНИЯ GUI (1:1 с оригинала)
        add("gui.hbm_m.flare.valve", "Пропускной клапан");
        add("gui.hbm_m.flare.ignition", "Сжигание");
        add("gui.hbm_m.engine.ignition", "Зажигание");
        // РЕЦЕПТЫ СПЛАВОВ ТИГЛЯ (заголовки тултипов селектора; 1:1 из оригинала)
        add("crucible.steel", "Производство стали");
        add("crucible.hematite", "Переплавка гематита в железо");
        add("crucible.malachite", "Переплавка малахита в медь");
        add("crucible.redcopper", "Производство красной меди");
        add("crucible.hss", "Производство быстрорежущей стали");
        add("crucible.ferro", "Производство ферроуранового сплава");
        add("crucible.tcalloy", "Производство технециевой стали");
        add("crucible.cdalloy", "Производство кадмиевой стали");
        add("crucible.bbronze", "Производство висмутовой бронзы");
        add("crucible.abronze", "Производство мышьяковой бронзы");
        add("crucible.cmb", "Производство стали Альянса");
        add("crucible.magtung", "Производство намагниченного вольфрама");
        add("crucible.bscco", "Производство BSCCO");


        // МАТЕРИАЛЫ ЛИТЕЙКИ (информер Устройства настройки; имена 1:1 из hbmmat.* оригинала)
        add("material.hbm_m.iron", "Железо");
        add("material.hbm_m.gold", "Золото");
        add("material.hbm_m.copper", "Медь");
        add("material.hbm_m.titanium", "Титан");
        add("material.hbm_m.aluminium", "Алюминий");
        add("material.hbm_m.tungsten", "Вольфрам");
        add("material.hbm_m.zirconium", "Цирконий");
        add("material.hbm_m.osmiridium", "Осмиридий");
        add("material.hbm_m.lead", "Свинец");
        add("material.hbm_m.bismuth", "Висмут");
        add("material.hbm_m.beryllium", "Бериллий");
        add("material.hbm_m.cobalt", "Кобальт");
        add("material.hbm_m.nickel", "Никель");
        add("material.hbm_m.arsenic", "Мышьяк");
        add("material.hbm_m.strontium", "Стронций");
        add("material.hbm_m.calcium", "Кальций");
        add("material.hbm_m.cadmium", "Кадмий");
        add("material.hbm_m.technetium", "Технеций");
        add("material.hbm_m.u238", "Уран-238");
        add("material.hbm_m.uranium", "Уран");
        add("material.hbm_m.schrabidium", "Шрабидий");
        add("material.hbm_m.steel", "Сталь");
        add("material.hbm_m.mingrade", "Красная медь");
        add("material.hbm_m.dura_steel", "Быстрорежущая сталь");
        add("material.hbm_m.saturnite", "Сатурнит");
        add("material.hbm_m.star_metal", "Звёздный металл");
        add("material.hbm_m.tcalloy", "Технециевая сталь");
        add("material.hbm_m.ferro", "Ферроуран");
        add("material.hbm_m.magtung", "Намагниченный вольфрам");
        add("material.hbm_m.cmb", "Сталь Альянса");
        add("material.hbm_m.cdalloy", "Кадмиевая сталь");
        add("material.hbm_m.bbronze", "Висмутовая бронза");
        add("material.hbm_m.abronze", "Мышьяковая бронза");
        add("material.hbm_m.bscco", "BSCCO");
        add("material.hbm_m.slag", "Шлак");
        add("material.hbm_m.alloy", "Продвинутый сплав");
        add("material.hbm_m.desh", "Деш");
        add("material.hbm_m.flux", "Флюс");
        add("material.hbm_m.hematite", "Гематит");
        add("material.hbm_m.malachite", "Малахит");
        add("material.hbm_m.carbon", "Углерод");
        add("material.hbm_m.mud", "Грязь");
        add("material.hbm_m.redstone", "Редстоун");

        add("hud.hbm_m.vats.on", "HUD: ON");
        add("hud.hbm_m.vats.off", "HUD: OFF");
        add("hud.hbm_m.thermal.on", "Тепловизор: ON");
        add("hud.hbm_m.thermal.off", "Тепловизор: OFF");
        add("hud.hbm_m.thermal.warning", "Внимание: шейдерная версия тепловизора экспериментальная и может быть нестабильной. В случае проблем переключитесь на более простую версию в конфиге (Alt + 0, вкладка Рендеринг). Чтобы включить тепловизор, нажмите еще раз. Это сообщение больше не будет показано для данного мира.");
        add("hud.hbm_m.dash.perform", "Рывок выполнен");
        add("text.autoconfig.hbm_m.option.graphicEffects.headlampQuality", "Качество света шахтёрской каски");
        add("text.autoconfig.hbm_m.option.graphicEffects.headlampQuality.@Tooltip", "Низкое — до 2 ламп без отражений. Среднее — до 4, с отражением своей лампы от первого лица. Высокое — до 8, с отражениями всех ламп и полным разрешением света.");
        add("text.autoconfig.hbm_m.option.graphicEffects.headlampQuality.LOW", "Низкое");
        add("text.autoconfig.hbm_m.option.graphicEffects.headlampQuality.MEDIUM", "Среднее");
        add("text.autoconfig.hbm_m.option.graphicEffects.headlampQuality.HIGH", "Высокое");
        add("text.autoconfig.hbm_m.option.graphicEffects.thermalRenderMode", "Режим рендера тепловизора");
        add("text.autoconfig.hbm_m.option.graphicEffects.thermalRenderMode.@Tooltip", "Выберите способ рендера тепловизора.");
        // FFA merge loss restore: подписи значений enum для настроек
        add("text.autoconfig.hbm_m.option.graphicEffects.thermalRenderMode.FULL_SHADER", "Полный шейдер");
        add("text.autoconfig.hbm_m.option.graphicEffects.thermalRenderMode.ORIGINAL_FALLBACK", "Спектральный фолбэк");
        add("text.autoconfig.hbm_m.option.radiationSystem", "Система радиации мира");
        add("text.autoconfig.hbm_m.option.radiationSystem.@Tooltip", "Raptor: классическая радиация по чанкам (по умолчанию). Advanced: поле радиации с карманами, порт из NTM Next (диффузия, экранирующие блоки, период полураспада). Вступает в силу после перезагрузки мира; у каждой системы свои сохранённые данные.");
        add("text.autoconfig.hbm_m.option.radiationSystem.RAPTOR", "Raptor (классическая)");
        add("text.autoconfig.hbm_m.option.radiationSystem.ADVANCED", "Advanced (на основе NTM Next)");

        // ARMOR BATTERIES
        add("item.hbm_m.armor_battery", "Батарея брони");
        add("item.hbm_m.armor_battery_mk2", "Батарея брони MK2");
        add("item.hbm_m.armor_battery_mk3", "Батарея брони MK3");

        // ARMOR MODIFICATIONS
        add("tooltip.hbm_m.mod.servos.description", "Увеличивает скорость движения");
        add("tooltip.hbm_m.mod.servos.effect", "+Скорость движения");
        add("tooltip.hbm_m.mod.cladding.description", "Защищает от коррозии и повреждений");
        add("tooltip.hbm_m.mod.cladding.effect", "+Защита от коррозии");
        add("tooltip.hbm_m.mod.kevlar.description", "Увеличивает защиту от пуль");
        add("tooltip.hbm_m.mod.kevlar.effect", "+Защита от пуль");
        add("tooltip.hbm_m.mod.extra.description", "Расширяет возможности брони");
        add("tooltip.hbm_m.mod.extra.effect", "+Дополнительные возможности");
        add("tooltip.hbm_m.mod.battery.description", "Увеличивает емкость батареи");
        add("tooltip.hbm_m.mod.battery.effect", "+25% емкость батареи");
        add("tooltip.hbm_m.mod.battery_mk2.effect", "+50% емкость батареи");
        add("tooltip.hbm_m.mod.battery_mk3.effect", "+100% емкость батареи");

        add("tooltip.hbm_m.rad_protection.value", "Сопротивление радиации: %s");

        add("container.hbm_m.armor_table", "Стол модификации брони");
        add("container.hbm_m.machine_assembler", "Сборочная машина (LEGACY)");
        add("container.hbm_m.advanced_assembly_machine", "Сборочная машина");
        add(ModBlocks.CRUCIBLE.get(), "Тигель");
        add(ModBlocks.FOUNDRY_BASIN.get(), "Литейный бассейн");
        add(ModBlocks.FOUNDRY_CHANNEL.get(), "Литейный канал");
        add("container.hbm_m.crucible", "Тигель");
        add(ModBlocks.LAUNCH_PAD.get(), "Пусковая площадка");
        add(ModBlocks.LAUNCH_PAD_RUSTED.get(), "Ржавая пусковая площадка");
        add(ModItems.DESIGNATOR.get(), "Целеуказатель");
        add(ModItems.DESIGNATOR_RANGE.get(), "Целеуказатель с дальномером");
        add(ModItems.DESIGNATOR_MANUAL.get(), "Ручной целеуказатель");
        add("tooltip.hbm_m.designator.target", "Координаты цели:");
        add("tooltip.hbm_m.designator.no_target", "Выберите цель.");
        add("message.hbm_m.designator.position_set", "Позиция установлена!");
        add("message.hbm_m.designator.position_set_xy", "Позиция установлена: X: %s, Z: %s");
        add("gui.hbm_m.designator", "Ручной целеуказатель");
        add("gui.hbm_m.designator.set_x", "Установить текущую позицию X...");
        add("gui.hbm_m.designator.set_z", "Установить текущую позицию Z...");
        add(ModBlocks.CRYSTALLIZER.get(), "Рудный окислитель");
        add(ModBlocks.BREEDER.get(), "Реактор-размножитель (WIP)");
        add(ModBlocks.HYDRAULIC_FRACKINING_TOWER.get(), "Башня гидроразрыва пласта");
        add(ModBlocks.COOLING_TOWER.get(), "Градирня");
        add(ModBlocks.TOWER_SMALL.get(), "Градирня (малая)");
        add("container.hbm_m.cooling_tower", "Градирня");
        add("info.hbm_m.cooling_tower.status", "Горячий теплоноситель: %d / %d мБ | Теплоноситель: %d / %d мБ | %s");
        add("info.hbm_m.cooling_tower.active", "Охлаждение");
        add("info.hbm_m.cooling_tower.idle", "Простой");
        add(ModBlocks.CYCLOTRON.get(), "Циклотрон (WIP)");
        add(ModBlocks.PA_SOURCE.get(), "Источник частиц");
        add(ModBlocks.PA_DETECTOR.get(), "Детектор частиц");
        add("container.hbm_m.particle_accelerator", "Ускоритель частиц");
        add(ModItems.PART_LITHIUM.get(),   "Частица лития");
        add(ModItems.PART_BERYLLIUM.get(), "Частица бериллия");
        add(ModItems.PART_CARBON.get(),    "Частица углерода");
        add(ModItems.PART_COPPER.get(),    "Частица меди");
        add(ModItems.PART_PLUTONIUM.get(), "Частица плутония");
        add(ModBlocks.ZIRNOX.get(), "Зирнокс (WIP)");
        add(ModBlocks.ARC_WELDER.get(), "Дуговой сварщик");
        add(ModBlocks.PUNCH_LASER.get(), "Координатно-пробивной лазер PL-5000");
        add("gui.hbm_m.punch_laser.cycle", "Цикл: %s / %s тиков");
        add("gui.hbm_m.punch_laser.stamp", "Штамп не расходуется");
        add("gui.hbm_m.punch_laser.gas", "На деталь: %s mB азота, %s mB CO2");
        add(ModBlocks.SOLDERING_STATION.get(), "Паяльная станция (WIP)");
        add(ModBlocks.MIXER.get(), "Промышленный миксер");
        add(ModBlocks.DERRICK.get(), "Деррик (WIP)");
        add(ModBlocks.RBMK_CONSOLE.get(), "Пульт РБМК (WIP)");
        add("msg.hbm_m.rbmk_console.linked", "Привязано к пульту РБМК");
        add("msg.hbm_m.rbmk_crane.linked", "Кран привязан к колонне");
        add("gui.hbm_m.save", "Сохранить");
        add("gui.hbm_m.close", "Закрыть");
        add("gui.hbm_m.rbmk_gauge", "РБМК Манометр");
        add("gui.hbm_m.rbmk_indicator", "РБМК Индикатор");
        add("gui.hbm_m.rbmk_numitron", "РБМК Нумитрон");
        add("gui.hbm_m.rbmk_graph", "РБМК График");
        add("gui.hbm_m.rbmk_lever", "РБМК Рычаг");
        add("gui.hbm_m.rbmk_keypad", "РБМК Клавиатура");
        add("gui.hbm_m.rbmk_terminal", "РБМК Терминал");
        add("sounds.hbm_m.subtitle.broadcast", "Повреждённая трансляция");
        add("sounds.hbm_m.subtitle.upgrade_plug", "Вставка топливного стержня");
        add("sounds.hbm_m.techbleep", "Технологический сигнал");
        add("msg.hbm_m.rbmk_console.no_console_found", "Поблизости нет пульта РБМК");
        add("msg.hbm_m.rbmk_tool.stored", "Позиция сохранена: %s, %s, %s");
        add("msg.hbm_m.rbmk_tool.set", "РБМК соединён!");
        add("msg.hbm_m.rbmk_tool.no_position", "Сначала нажмите на колонну ПКМ");
        add("upgrade.acid", "Требуется кислота %s");
        add("upgrade.burn", "Сжигает %smB/t за %sHE");
        add("upgrade.consumption", "Потребление %s");
        add("upgrade.coolantConsumption", "Потребление охладителя %s");
        add("upgrade.delay", "Время %s");
        add("upgrade.efficiency", "Эффективность %s");
        add("upgrade.fortune", "Удача %s");
        add("upgrade.overheatChance", "Шанс перегрева %s");
        add("upgrade.productivity", "Продуктивность %s");
        add("upgrade.range", "Радиус %s");
        add("upgrade.speed", "Скорость процесса %s");
        add("tooltip.hbm_m.rbmk_tool.stored", "Сохранённая позиция: %s, %s, %s");
        add("tooltip.hbm_m.rbmk_tool.empty", "Позиция не сохранена");
        add(ModBlocks.RBMK_ROD.get(), "РБМК Топливный канал");
        add(ModBlocks.RBMK_ROD_MOD.get(), "РБМК Топливный канал (с замедлителем)");
        add(ModBlocks.RBMK_ROD_REASIM.get(), "РБМК Топливный канал (ReaSim)");
        add(ModBlocks.RBMK_ROD_REASIM_MOD.get(), "РБМК Топливный канал (ReaSim, с замедлителем)");
        add(ModBlocks.RBMK_CONTROL.get(), "РБМК Стержень управления");
        add(ModBlocks.RBMK_CONTROL_AUTO.get(), "РБМК Автостержень управления");
        add(ModBlocks.RBMK_MODERATOR.get(), "РБМК Замедлитель");
        add(ModBlocks.RBMK_ABSORBER.get(), "РБМК Поглотитель");
        add(ModBlocks.RBMK_REFLECTOR.get(), "РБМК Отражатель");
        add(ModBlocks.RBMK_COOLER.get(), "РБМК Охладитель");
        add(ModBlocks.RBMK_BOILER.get(), "РБМК Паровой канал");
        add(ModBlocks.RBMK_HEATER.get(), "РБМК Нагреватель");
        add(ModBlocks.RBMK_OUTGASSER.get(), "РБМК Канал облучения");
        add(ModBlocks.RBMK_STORAGE.get(), "РБМК Хранилище");
        add(ModBlocks.RBMK_BLANK.get(), "РБМК Заглушка");
        add(ModBlocks.RBMK_CONTROL_MOD.get(),         "РБМК Стержень управления с замедлителем");
        add(ModBlocks.RBMK_CONTROL_REASIM.get(),      "РБМК Стержень управления (ReaSim)");
        add(ModBlocks.RBMK_CONTROL_REASIM_AUTO.get(), "РБМК Авто-стержень (ReaSim)");
        add(ModBlocks.RBMK_STEAM_INLET.get(),         "РБМК Вход пара");
        add(ModBlocks.RBMK_STEAM_OUTLET.get(),        "РБМК Выход пара");
        add(ModBlocks.RBMK_LOADER.get(),              "РБМК Паровой коннектор");
        add("block.hbm_m.rbmk_loader.desc0", "Позволяет РБМК иметь подключение и воды, и пара снизу");
        add("block.hbm_m.rbmk_loader.desc1", "Поставьте водяную трубу под колонну РБМК, затем коннектор,");
        add("block.hbm_m.rbmk_loader.desc2", "затем подключите паропровод к коннектору.");
        add(ModBlocks.RBMK_AUTOLOADER.get(),          "РБМК Автозагрузчик");
        add(ModBlocks.RBMK_CRANE_CONSOLE.get(),       "РБМК Пульт крана");
        add(ModBlocks.RBMK_DEBRIS.get(),              "РБМК Обломки");
        add(ModBlocks.RBMK_DEBRIS_BURNING.get(),      "РБМК Горящие обломки");
        add(ModBlocks.RBMK_DEBRIS_DIGAMMA.get(),      "РБМК Обломки (дигамма)");
        add(ModBlocks.RBMK_DEBRIS_RADIATING.get(),    "РБМК Радиоактивные обломки");
        add(ModBlocks.RBMK_CORIUM.get(),              "РБМК Кориум");
        add(ModBlocks.RBMK_DISPLAY.get(),             "РБМК Дисплей");
        add(ModBlocks.RBMK_GAUGE.get(),               "РБМК Манометр");
        add(ModBlocks.RBMK_INDICATOR.get(),           "РБМК Индикатор");
        add(ModBlocks.RBMK_LEVER.get(),               "РБМК Рычаг");
        add(ModBlocks.RBMK_NUMITRON.get(),            "РБМК Нумитрон");
        add(ModBlocks.RBMK_GRAPH.get(),               "РБМК Граф");
        add(ModBlocks.RBMK_TERMINAL.get(),            "РБМК Терминал");
        add(ModBlocks.RBMK_KEYPAD.get(),              "РБМК Клавиатура");
        add(ModBlocks.RBMK_DISPLAY_BLANK.get(),       "РБМК Пустая панель");
        add(ModBlocks.FLARE_STACK.get(), "Факельная башня (WIP)");
        add(ModBlocks.PUMPJACK.get(), "Станок-качалка (WIP)");
        add(ModBlocks.RADAR.get(), "Радар");
        add(ModBlocks.LARGE_RADAR.get(), "Большой радар");
        add(ModBlocks.RADAR_SCREEN.get(), "Экран радара");
        add(ModBlocks.CRACKING_TOWER.get(), "Башня каталитического крекинга");
        add(ModBlocks.FRACTION_TOWER.get(), "Фракционная башня (WIP)");
        add(ModBlocks.MINING_DRILL.get(), "Large Mining Drill");
        add(ModBlocks.FEL.get(), "Лазер на свободных электронах (FEL)");
        add("container.hbm_m.fel", "FEL");
        add(ModBlocks.SILEX.get(), "Камера лазерного разделения изотопов (SILEX)");
        add("container.hbm_m.silex", "SILEX");
        add("desc.hbm_m.pellet.recycling", "Пеллета для переработки");
        add("desc.hbm_m.pellet.brand_new", "Совершенно новая");
        add("desc.hbm_m.pellet.barely_depleted", "Едва истощена");
        add("desc.hbm_m.pellet.moderately_depleted", "Умеренно истощена");
        add("desc.hbm_m.pellet.highly_depleted", "Сильно истощена");
        add("desc.hbm_m.pellet.fully_depleted", "Полностью истощена");
        add("desc.hbm_m.pellet.xenon", "Сильное ксеноновое отравление");
        add("jei.hbm_m.radiolysis", "Радиолиз");
        add("jei.hbm_m.silex", "SILEX");
        add("jei.hbm_m.silex.fluid_alternative", "Альтернатива: %s (%s мБ)");
        add(ModBlocks.CHEMICAL_PLANT.get(), "Химическая установка");
        add(ModBlocks.MACHINE_CENTRIFUGE.get(), "Центрифуга");
        add(ModBlocks.INDUSTRIAL_TURBINE.get(), "Промышленная турбина");
        add(ModBlocks.SUBSTATION.get(), "Подстанция (WIP)");
        add("container.hbm_m.wood_burner", "Дровяной генератор");
        add(ModBlocks.TURRET_SENTRY.get(), "Турель \"Часовой\"");
        add("container.hbm_m.turret_sentry", "Турель \"Часовой\"");
        add(ModBlocks.TURRET_CHEKHOV.get(), "Турель \"Чехов\"");
        add("container.hbm_m.turret_chekhov", "Турель \"Чехов\"");
        add(ModBlocks.TURRET_FRIENDLY.get(), "Дружественная турель");
        add("container.hbm_m.turret_friendly", "Дружественная турель");
        add(ModBlocks.TURRET_JEREMY.get(), "Турель \"Джереми\"");
        add("container.hbm_m.turret_jeremy", "Турель \"Джереми\"");
        add(ModBlocks.TURRET_TAUON.get(), "Тау-турель");
        add("container.hbm_m.turret_tauon", "Тау-турель");
        add(ModBlocks.TURRET_RICHARD.get(), "Турель \"Ричард\"");
        add("container.hbm_m.turret_richard", "Турель \"Ричард\"");
        add(ModBlocks.TURRET_HOWARD.get(), "Турель \"Говард\"");
        add("container.hbm_m.turret_howard", "Турель \"Говард\"");
        add(ModBlocks.TURRET_MAXWELL.get(), "Турель \"Максвелл\"");
        add("container.hbm_m.turret_maxwell", "Турель \"Максвелл\"");
        add(ModBlocks.TURRET_FRITZ.get(), "Турель \"Фриц\"");
        add("container.hbm_m.turret_fritz", "Турель \"Фриц\"");
        add(ModBlocks.TURRET_ARTY.get(), "Артиллерийская турель");
        add("container.hbm_m.turret_arty", "Артиллерийская турель");
        add(ModBlocks.TURRET_HIMARS.get(), "Турель HIMARS");
        add("container.hbm_m.turret_himars", "Турель HIMARS");
        add("container.hbm_m.industrial_boiler", "Промышленный котел");
        add("gui.hbm_m.industrial_boiler.water", "Вода");
        add("gui.hbm_m.industrial_boiler.steam", "Пар");
        add("gui.hbm_m.industrial_boiler.heat", "Тепло");

        // Перенос ключей из удалённого ручного ru_ru.json
        add(ModBlocks.BLOCK_COPPER.get(), "Медный блок");
        add(ModBlocks.STONE_KEYHOLE.get(), "Каменная скважина");
        add(ModBlocks.DEEPSLATE_KEYHOLE.get(), "Странный глубинный сланец");
        add(ModBlocks.STONE_KEYHOLE_META.get(), "Скважина в красном кирпиче");
        add(ModBlocks.PEDESTAL.get(), "Постамент");
        add(ModBlocks.DOOR_RED_BLOCK.get(), "Красная дверь");
        add(ModItems.ITEM_SECRET_CANISTER.get(), "Секрет: Канистра");
        add(ModItems.ITEM_SECRET_CONTROLLER.get(), "Секрет: Контроллер");
        add(ModItems.ITEM_SECRET_SELENIUM_STEEL.get(), "Секрет: Селеновая сталь");
        add(ModItems.ITEM_SECRET_ABERRATOR.get(), "Секрет: Аберратор");
        add(ModItems.ITEM_SECRET_FOLLY.get(), "Секрет: Глупость");
        add(ModItems.ITEM_SECRET_GLOB.get(), "███████");
        add("item.hbm_m.gun_henry_counter", "0");
        add("item.hbm_m.gun_minigun_hell", "B█ll3t H3LL");
        add("item.hbm_m.gun_missile_launcher_laser", "Лазер█ное оружие");
        add("gui.weapon.quality.corrupted", "Искажённое");
        
        add("advancements.hbm_m.red_room.title", "Другая сторона");
        add("advancements.hbm_m.red_room.description", "Без ключа не войдёшь. Хотя бы треснутого.");
        add("advancements.hbm_m.acidizer.description", "Ой, больно, моя кожа");
        add("advancements.hbm_m.acidizer.title", "Кислотный");
        add("advancements.hbm_m.assembly.description", "Скрафти сборочную машину");
        add("advancements.hbm_m.assembly.title", "Требуется сборка");
        add("advancements.hbm_m.bismuth.description", "Получи висмут");
        add("advancements.hbm_m.bismuth.title", "Пепто-Бисмут");
        add("advancements.hbm_m.blast_furnace.description", "Скрафти доменную печь");
        add("advancements.hbm_m.blast_furnace.title", "Стальные нервы");
        add("advancements.hbm_m.boss_creeper.description", "Убей ядерного крипера");
        add("advancements.hbm_m.boss_creeper.title", "Убийца крипера");
        add("advancements.hbm_m.boss_maskman.description", "Убей человека в маске");
        add("advancements.hbm_m.boss_maskman.title", "Человек в маске");
        add("advancements.hbm_m.boss_meltdown.description", "Убей РАД-зверя");
        add("advancements.hbm_m.boss_meltdown.title", "Расплавление");
        add("advancements.hbm_m.boss_ufo.description", "Убей НЛО");
        add("advancements.hbm_m.boss_ufo.title", "Близкий контакт");
        add("advancements.hbm_m.boss_worm.description", "Убей BOT Prime");
        add("advancements.hbm_m.boss_worm.title", "Бездонная яма");
        add("advancements.hbm_m.breeding.description", "Получи америций");
        add("advancements.hbm_m.breeding.title", "Программа наработки");
        add("advancements.hbm_m.burner_press.description", "Скрафти обжиговый пресс");
        add("advancements.hbm_m.burner_press.title", "Пресс-папье");
        add("advancements.hbm_m.c20_5.description", "Узнай сам");
        add("advancements.hbm_m.c20_5.title", "C20-5");
        add("advancements.hbm_m.centrifuge.description", "Скрафти центрифугу");
        add("advancements.hbm_m.centrifuge.title", "По кругу");
        add("advancements.hbm_m.chemplant.description", "Скрафти химзавод");
        add("advancements.hbm_m.chemplant.title", "Химия - это жизнь");
        add("advancements.hbm_m.chicago_pile.description", "Скрафти плутониевый стержень");
        add("advancements.hbm_m.chicago_pile.title", "Чикагская поленница");
        add("advancements.hbm_m.concrete.description", "Скрафти гладкий или асбестовый бетон");
        add("advancements.hbm_m.concrete.title", "Высечено в бетоне");
        add("advancements.hbm_m.desh.description", "Получи деш");
        add("advancements.hbm_m.desh.title", "Плотная материя");
        add("advancements.hbm_m.digamma_feel.description", "Достигни 2 дигаммы");
        add("advancements.hbm_m.digamma_feel.title", "Ты чувствуешь это");
        add("advancements.hbm_m.digamma_kauai_moho.description", "Узри копьё дигаммы");
        add("advancements.hbm_m.digamma_kauai_moho.title", "Кауаи Мохо");
        add("advancements.hbm_m.digamma_know.description", "Достигни 10 дигаммы");
        add("advancements.hbm_m.digamma_know.title", "Ты знаешь это");
        add("advancements.hbm_m.digamma_see.description", "Получи первое облучение дигаммой");
        add("advancements.hbm_m.digamma_see.title", "Ты видишь это");
        add("advancements.hbm_m.digamma_up_on_top.description", "Переживи то, что будет дальше");
        add("advancements.hbm_m.digamma_up_on_top.title", "На вершине");
        add("advancements.hbm_m.fiend.description", "Возьми мерцающую кувалду");
        add("advancements.hbm_m.fiend.title", "Изверг");
        add("advancements.hbm_m.fiend2.description", "Возьми мерцающий топор");
        add("advancements.hbm_m.fiend2.title", "Изверг II");
        add("advancements.hbm_m.foeq.description", "Разверни спутник FOEQ");
        add("advancements.hbm_m.foeq.title", "Кулак яростной дрожи");
        add("advancements.hbm_m.fox_breeding.description", "Разведи двух лисиц");
        add("advancements.hbm_m.fox_breeding.title", "Славная с 1291 года");
        add("advancements.hbm_m.fusion.description", "Скрафти ядро термоядерного тора");
        add("advancements.hbm_m.fusion.title", "Как солнце");
        add("advancements.hbm_m.gas_cent.description", "Скрафти газовую центрифугу");
        add("advancements.hbm_m.gas_cent.title", "Центр обогащения");
        add("advancements.hbm_m.go_fish.description", "Поймай нечто необычное");
        add("advancements.hbm_m.go_fish.title", "Иди лови рыбу");
        add("advancements.hbm_m.hidden.description", "О некоторых вещах не объявляют");
        add("advancements.hbm_m.hidden.title", "Скрытое");
        add("advancements.hbm_m.horizons_bonus.description", "Заверши начатое Horizons");
        add("advancements.hbm_m.horizons_bonus.title", "За горизонтом");
        add("advancements.hbm_m.horizons_end.description", "Увидь, что нашёл Horizons");
        add("advancements.hbm_m.horizons_end.title", "Горизонт событий");
        add("advancements.hbm_m.horizons_start.description", "Выведи Horizons на орбиту");
        add("advancements.hbm_m.horizons_start.title", "Широкие горизонты");
        add("advancements.hbm_m.impossible.description", "Получи ничего");
        add("advancements.hbm_m.impossible.title", "Невозможно");
        add("advancements.hbm_m.inferno.description", "Подожги нефтеперерабатывающий завод");
        add("advancements.hbm_m.inferno.title", "Инферно");
        add("advancements.hbm_m.manhattan.description", "Взорви ядерное устройство");
        add("advancements.hbm_m.manhattan.title", "Теперь я стал смертью");
        add("advancements.hbm_m.no9.description", "Выкури Номер 9");
        add("advancements.hbm_m.no9.title", "Номер 9");
        add("advancements.hbm_m.omega12.description", "Скрафти частицу дигаммы");
        add("advancements.hbm_m.omega12.title", "Омега 12");
        add("advancements.hbm_m.polymer.description", "Получи полимер");
        add("advancements.hbm_m.polymer.title", "Пластик - это фантастика");
        add("advancements.hbm_m.potato.description", "Скрафти картофельную батарейку");
        add("advancements.hbm_m.potato.title", "Картофельная батарейка");
        add("advancements.hbm_m.rad_death.description", "Умереть от лучевой болезни");
        add("advancements.hbm_m.rad_death.title", "Ай, Радиация!");
        add("advancements.hbm_m.rad_poison.description", "Достигнуть уровня радиации в 200 РАД");
        add("advancements.hbm_m.rad_poison.title", "Ура, Радиация!");
        add("advancements.hbm_m.radium.description", "Выпей радиевый кофе");
        add("advancements.hbm_m.radium.title", "Свети и радуйся");
        add("advancements.hbm_m.rbmk.description", "Скрафти пустой ТВЭЛ РБМК");
        add("advancements.hbm_m.rbmk.title", "Реактор Большой Мощности Канальный");
        add("advancements.hbm_m.rbmk_boom.description", "Устрой аварию на РБМК");
        add("advancements.hbm_m.rbmk_boom.title", "3,6 рентгена");
        add("advancements.hbm_m.red_balloons.description", "Скрафти ядерную ракету");
        add("advancements.hbm_m.red_balloons.title", "99 красных шаров");
        add("advancements.hbm_m.root.description", "Расщепи пару атомов и живи с последствиями");
        add("advancements.hbm_m.root.title", "Ядерные технологии");
        add("advancements.hbm_m.sacrifice.description", "Пожертвуй чем-нибудь");
        add("advancements.hbm_m.sacrifice.title", "Жертва");
        add("advancements.hbm_m.schrab.description", "Получи шрабидий");
        add("advancements.hbm_m.schrab.title", "Элемент 126");
        add("advancements.hbm_m.selenium.description", "Скрафти селеновый поршень или винтовку Б92");
        add("advancements.hbm_m.selenium.title", "Селеновая сталь");
        add("advancements.hbm_m.silex.description", "Скрафти SILEX");
        add("advancements.hbm_m.silex.title", "Лазерный фокус");
        add("advancements.hbm_m.slimeball.description", "Подбери слизь");
        add("advancements.hbm_m.slimeball.title", "Слизень");
        add("advancements.hbm_m.some_wounds.description", "Используй нож-инъектор");
        add("advancements.hbm_m.some_wounds.title", "Некоторые раны не заживают");
        add("advancements.hbm_m.soyuz.description", "Запусти Союз с пассажиром");
        add("advancements.hbm_m.soyuz.title", "Картошка в космосе");
        add("advancements.hbm_m.space.description", "Достигни орбиты");
        add("advancements.hbm_m.space.title", "Космическая гонка");
        add("advancements.hbm_m.stratum.description", "Добудь гнейс");
        add("advancements.hbm_m.stratum.title", "Глубочайший пласт");
        add("advancements.hbm_m.sulfuric.description", "Искупайся в чём-то едком");
        add("advancements.hbm_m.sulfuric.title", "Серная");
        add("advancements.hbm_m.tantalum.description", "Получи танталий");
        add("advancements.hbm_m.tantalum.title", "Танталовы муки");
        add("advancements.hbm_m.taste_of_blood.description", "Выпей то, что не следовало");
        add("advancements.hbm_m.taste_of_blood.title", "Вкус крови");
        add("advancements.hbm_m.technetium.description", "Получи технеций");
        add("advancements.hbm_m.technetium.title", "Искусственный элемент");
        add("advancements.hbm_m.watz.description", "Скрафти ядро Watz");
        add("advancements.hbm_m.watz.title", "Watz Up");
        add("advancements.hbm_m.watz_boom.description", "Взорви установку Watz");
        add("advancements.hbm_m.watz_boom.title", "Фабрика шлама");
        add("advancements.hbm_m.zirnox_boom.description", "Взорви реактор ZIRNOX");
        add("advancements.hbm_m.zirnox_boom.title", "Не хорошо, но и не ужасно");
        add("advancements.hbm_m.still_minecraft.title", "Победа, победа и привкус железа!");
        add("advancements.hbm_m.still_minecraft.description", "Сбросить 7 тонн советской брони прямо в радиоактивную пустошь. На куриный ужин можно не рассчитывать...");
        add("entity.hbm_m.brdm_2", "БРДМ-2");
        add("block.hbm_m.brdm_wreck", "Остов БРДМ-2");
        add("tooltip.hbm_m.brdm_wreck", "Подбитый остов БРДМ-2. Можно разобрать на наковальне.");
        add("tooltip.hbm_m.brdm2.nbc_1", "Герметичный корпус с РХБЗ: полная защита от внешней радиации до 15 RAD/s, выше +2.0");
        add("tooltip.hbm_m.brdm2.nbc_2", "Защищает экипаж от химикатов, газов и негативных эффектов зелий");
        add("tooltip.hbm_m.brdm2.fuel", "Топливо: %1$s (%2$s / %3$s mB)");
        add("hud.hbm_m.brdm.no_fuel", "НЕТ ТОПЛИВА");
        add("hud.hbm_m.brdm.low_fuel", "МАЛО ТОПЛИВА");
        add("hud.hbm_m.brdm.overheat", "ПЕРЕГРЕВ!");
        add("message.hbm_m.brdm.fuel_status", "%1$s: %2$s / %3$s mB (%4$s%%)");
        add("message.hbm_m.brdm.fuel_full", "Топливный бак полон");
        add("message.hbm_m.brdm.fuel_empty", "Топливный бак пуст");
        add("message.hbm_m.brdm.fuel_flushed", "Остаток %1$s (%2$s mB) слит. Залито: %3$s (%4$s / %5$s mB)");
        add("message.hbm_m.brdm.fuel_mismatch", "В баке уже залит %1$s (%2$s mB) — слейте пустой канистрой");
        add("message.hbm_m.brdm.fuel_too_little", "В баке меньше %1$s mB (%2$s mB) — заберите пипеткой или залейте другое топливо для промывки");
        add("message.hbm_m.brdm.fuel_bad_container", "Эту жидкость нельзя слить в данную тару");
        add("message.hbm_m.brdm.reject.not_fuel", "%1$s не является топливом для двигателя");
        add("message.hbm_m.brdm.reject.aviation", "Авиационное топливо (%1$s) не подходит для двигателя БРДМ-2");
        add("message.hbm_m.brdm.reject.gaseous", "Газообразное или криогенное топливо (%1$s) не подходит для жидкостного бака");
        add("message.hbm_m.brdm.reject.too_heavy", "Тяжёлое топливо (%1$s) слишком вязкое для двигателя БРДМ-2");
        add("message.hbm_m.brdm.reject.lpg", "СПГ (%1$s) не поддерживается двигателем БРДМ-2");
        add("message.hbm_m.brdm.reject.hazardous", "Топливо %1$s слишком горячее или агрессивное для двигателя");
        add("tooltip.hbm_m.brdm2.shift_1", "«Броня для тех, кто не успел добежать до безопасной зоны.»");
        add("tooltip.hbm_m.brdm2.shift_2", "Поговаривают, что еще можно встретить на старых постах разведки.");
        add("tooltip.hbm_m.brdm2.shift_3", "А еще порой транспортники сбрасывают такие на зеленый огонь - но только там, где сходит с ума счетчик Гейгера.");
        add("info.hbm_m.mod_id", "NTM Modernized");
        add("message.hbm_m.airstrike.overworld_only", "Авиаудары и сбросы грузов доступны только в Верхнем мире!");
        add("advancements.hbm_m.brdm_airdrop_crush.title", "#2 / 100 — В следующий раз повезет!");
        add("advancements.hbm_m.brdm_airdrop_crush.description", "Погибнуть под собственным аирдропом");
        add("deathScreen.hbm_m.brdm_airdrop.title", "Повезет в следующий раз!");
        add("death.attack.brdm_airdrop", "%1$s был раздавлен падающим БРДМ-2");
        add("death.attack.brdm_airdrop.player", "%1$s был раздавлен падающим БРДМ-2 во время боя с %2$s");
        add("gui.hbm_m.solar_boiler.sunlight", "Солнечный свет");
        add("gui.hbm_m.solar_boiler.mirrors", "Активные зеркала: %s");
        add("container.hbm_m.solar_boiler", "Солнечный котел");
        add("tooltip.hbm_m.barrel.capacity", "Объём: %s мБ");
        add("tooltip.hbm_m.barrel.hot.yes", "Может хранить горячие жидкости");
        add("tooltip.hbm_m.barrel.hot.no", "Не может хранить горячие жидкости");
        add("tooltip.hbm_m.barrel.corrosive.yes", "Может хранить едкие жидкости");
        add("tooltip.hbm_m.barrel.corrosive.no", "Не может хранить едкие жидкости");
        add("tooltip.hbm_m.barrel.highly_corrosive.yes", "Может хранить сильно едкие жидкости");
        add("tooltip.hbm_m.barrel.highly_corrosive.no", "Не может хранить сильно едкие жидкости как следует");
        add("tooltip.hbm_m.barrel.antimatter.yes", "Может хранить антиматерию");
        add("tooltip.hbm_m.barrel.antimatter.no", "Не может хранить антиматерию");
        add("tooltip.hbm_m.barrel.leaky", "Даёт течь");
        add("msg.hbm_m.solar_mirror.sky_access", "Зеркало освещено солнцем");
        add("msg.hbm_m.solar_mirror.no_sky_access", "Зеркало затенено");
        add("container.hbm_m.watz_powerplant", "Электростанция Ватц");
        add("container.hbm_m.hydrotreater", "Гидроочиститель");
        add("container.hbm_m.catalytic_reformer", "Каталитический риформер");
        add("container.hbm_m.deuterium_tower", "Башня дейтерия");
        add("container.hbm_m.chemical_factory", "Химический завод");
        add("container.hbm_m.steam_turbine", "Паровая турбина");
        add("container.hbm_m.steam_condenser", "Паровой конденсатор");
        add("container.hbm_m.liquefactor", "Сжижитель");
        add("container.hbm_m.core_emitter", "Излучатель");
        add("container.hbm_m.core_injector", "Топливный инжектор");
        add("container.hbm_m.core_receiver", "Приёмник");
        add("container.hbm_m.vacuum_distill", "Вакуумная дистилляция");
        add("container.hbm_m.turbofan", "Турбовентилятор");
        add("container.hbm_m.industrial_turbine", "Промышленная турбина");
        add("container.hbm_m.radar", "Радар");
        add("chat.radar.tolow", "Радар должен быть установлен выше!");
        add("gui.hbm_m.radar.scan_missiles", "Сканировать ракеты");
        add("gui.hbm_m.radar.scan_players", "Сканировать игроков");
        add("gui.hbm_m.radar.smart_mode", "Умный режим");
        add("gui.hbm_m.radar.tooltip.detect_missiles", "Обнаружение ракет");
        add("gui.hbm_m.radar.tooltip.detect_shells", "Обнаружение снарядов");
        add("gui.hbm_m.radar.tooltip.detect_players", "Обнаружение игроков");
        add("gui.hbm_m.radar.tooltip.smart_mode", "Умный режим");
        add("gui.hbm_m.radar.tooltip.smart_mode.desc", "Выход редстоуна игнорирует восходящие ракеты");
        add("gui.hbm_m.radar.tooltip.red_mode", "Режим красного камня");
        add("gui.hbm_m.radar.tooltip.red_mode.on", "Включён: Сигнал редстоуна базируется на дальности");
        add("gui.hbm_m.radar.tooltip.red_mode.off", "Выключен: Сигнал редстоуна базируется на уровне цели");
        add("gui.hbm_m.radar.contact.velocity", "Скорость: %s б/т");
        add("gui.hbm_m.radar.contact.distance", "Дистанция: %s");
        add("gui.hbm_m.radar.contact.distance_h", "Гор.: %s");
        add("gui.hbm_m.radar.contact.coords", "X/Y/Z: %s / %s / %s");
        add("gui.hbm_m.radar.contact.alt", "Выс.: %s");
        add("gui.hbm_m.radar.slots", "Слоты");
        add("gui.hbm_m.radar.tooltip.show_map", "Показать карту");
        add("gui.hbm_m.radar.tooltip.toggle_gui", "Переключить интерфейс");
        add("gui.hbm_m.radar.tooltip.clear_map", "Очистить карту");
        add("radar.target.abm", "Антибаллистическая ракета");
        add("radar.target.custom10", "Ракета 10 размера");
        add("radar.target.custom1015", "Ракета 10/15 размера");
        add("radar.target.custom15", "Ракета 15 размера");
        add("radar.target.custom1520", "Ракета 15/20 размера");
        add("radar.target.custom20", "Ракета 20 размера");
        add("radar.target.custom", "Пользовательская ракета");
        add("radar.target.doomsday", "Ракета Судного Дня");
        add("radar.target.dropship", "Грузовой модуль доставки");
        add("radar.target.meteor", "Метеор");
        add("radar.target.shuttle", "Космический шаттл Reliant Robin");
        add("radar.target.tier0", "Ракета 0-го уровня");
        add("radar.target.tier1", "Ракета 1-го уровня");
        add("radar.target.tier2", "Ракета 2-го уровня");
        add("radar.target.tier3", "Ракета 3-го уровня");
        add("radar.target.tier4", "Ракета 4-го уровня");
        add("radar.target.mirvlet", "Боеголовка РГЧ ИН");
        add("radar.target.player", "Игрок");
        add("radar.target.artillery", "Артиллерийский снаряд");
        add("tooltip.hbm_m.radar_linker.linked", "Привязан к:");
        add("tooltip.hbm_m.radar_linker.not_linked", "Не привязан. ПКМ по пусковой установке.");
        add("message.hbm_m.radar_linker.linked", "Пусковая установка привязана к радару");
        add("container.hbm_m.fraction_tower", "Фракционная башня (WIP)");
        add("container.hbm_m.substation", "Подстанция (WIP)");
        add("container.hbm_m.heating_oven", "Нагревательная печь");
        add("container.hbm_m.machine_battery", "Энергохранилище");
        add("container.hbm_m.battery_socket", "Аккумуляторный разъём");
        add("container.hbm_m.press", "Пресс");
        add("container.hbm_m.anvil_block", "Индустриальная наковальня");
        add("container.hbm_m.anvil", "Наковальня %s");
        add("container.hbm_m.crate_iron", "Железный ящик");
        add("container.hbm_m.crate_steel", "Стальной ящик");
        add("container.hbm_m.crate_desh", "Деш ящик");
        add("container.hbm_m.crate_tungsten", "Вольфрамовый ящик");
        add("container.hbm_m.crate_template", "Шаблонный ящик");
        add("container.hbm_m.crystallizer", "Рудный окислитель");
        add("container.hbm_m.breeder", "Бридер");
        add("container.hbm_m.chemical_plant", "Химическая установка");
        add("container.hbm_m.centrifuge", "Центрифуга");

        add("gui.hbm_m.battery.priority.0", "Приоритет: Низкий");
        add("gui.hbm_m.battery.priority.0.desc", "Низший приоритет. Опустошается в первую очередь, заполняется в последнюю");
        add("gui.hbm_m.battery.priority.1", "Приоритет: Нормальный");
        add("gui.hbm_m.battery.priority.1.desc", "Стандартный приоритет для передачи энергии.");
        add("gui.hbm_m.battery.priority.2", "Приоритет: Высокий");
        add("gui.hbm_m.battery.priority.2.desc", "Высший приоритет. Заполняется первым, опустошается последним.");
        add("gui.hbm_m.battery.priority.recommended", "(Рекомендуется)");

        add("gui.hbm_m.battery.condition.no_signal", "Когда НЕТ редстоун-сигнала:");
        add("gui.hbm_m.battery.condition.with_signal", "Когда ЕСТЬ редстоун-сигнал:");

        add("gui.hbm_m.door_model_selection.title", "Выбор модели двери");
        add("door.model_type.hbm_m.legacy", "Классика");
        add("door.skin.hbm_m.round_airlock_door.default", "Новая");
        add("door.skin.hbm_m.round_airlock_door.clean", "Чистая");
        add("door.skin.hbm_m.round_airlock_door.green", "Зелёная");
        add("door.skin.hbm_m.fire_door.default", "Новая");
        add("door.skin.hbm_m.fire_door.black", "Чёрная");
        add("door.skin.hbm_m.fire_door.orange", "Оранжевая");
        add("door.skin.hbm_m.fire_door.trefoil", "Радиация");
        add("door.skin.hbm_m.fire_door.yellow", "Жёлтая");
        add("door.skin.hbm_m.secure_access_door.default", "Новая");
        add("door.skin.hbm_m.secure_access_door.gray", "Серая");
        add("door.skin.hbm_m.secure_access_door.black", "Черная");
        add("door.skin.hbm_m.secure_access_door.yellow", "Жёлтая");
        add("door.skin.hbm_m.sliding_blast_door.default", "Стандартная");
        add("door.skin.hbm_m.sliding_blast_door.variant1", "Вариант 1");
        add("door.skin.hbm_m.sliding_blast_door.variant2", "Вариант 2");
        add("door.skin.hbm_m.sliding_blast_door.industrial", "Индустриальная");
        add("door.skin.hbm_m.sliding_seal_door.default", "Новая");
        add("door.skin.hbm_m.sliding_seal_door.clean", "Чистая");
        add("door.skin.hbm_m.sliding_seal_door.trefoil", "Радиация");
        add("door.skin.hbm_m.sliding_seal_door.skull", "Череп");
        add("door.skin.hbm_m.large_vehicle_door.default", "Чистая");
        add("door.skin.hbm_m.large_vehicle_door.rad", "Радиация");
        add("door.skin.hbm_m.large_vehicle_door.clear", "Стандартная");
        add("door.skin.hbm_m.large_vehicle_door.black", "Чёрная");
        add("door.skin.hbm_m.large_vehicle_door.blue", "Синяя");
        add("door.skin.hbm_m.large_vehicle_door.red", "Красная");
        add("door.skin.hbm_m.water_door.default", "Новая");
        add("door.skin.hbm_m.water_door.clean", "Чистая");
        add("door.skin.hbm_m.qe_sliding_door.default", "Новая");
        add("door.skin.hbm_m.qe_sliding_door.black", "Чёрная");
        add("door.skin.hbm_m.qe_sliding_door.grid", "Решётчатая");
        add("door.skin.hbm_m.qe_sliding_door.plate", "Пластинчатая");
        add("door.skin.hbm_m.qe_sliding_door.white", "Белая");
        add("door.skin.hbm_m.qe_containment_door.default", "Новая");
        add("door.skin.hbm_m.qe_containment_door.trefoil", "Радиация");
        add("door.skin.hbm_m.qe_containment_door.trefoil_yellow", "Радиация 2");
        add("door.skin.hbm_m.vault_door.default", "Vault 101");
        add("door.skin.hbm_m.vault_door.skin_87", "Vault 87");
        add("door.skin.hbm_m.vault_door.skin_106", "Vault 106");
        add("door.skin.hbm_m.vault_door.skin_2", "Vault 2");
        add("door.skin.hbm_m.vault_door.skin_99", "Vault 99");
        add("door.skin.hbm_m.vault_door.skin_81", "Vault 81");
        add("door.skin.hbm_m.vault_door.skin_111", "Vault 111");
        add("door.skin.hbm_m.blast_door.default", "Стандартная");

        // item.undefined.name=Undefined (в ru_RU.lang оригинала перевода нет)
        add(ModItems.UNDEFINED.get(), "Undefined");

        add(ModItems.SCREWDRIVER.get(), "Отвёртка");
        add("tooltip.hbm_m.screwdriver", "Клик ПКМ - настройка машин или смена скина двери\nShift-клик - разобрать этаж грузового лифта");
        add("tooltip.hbm_m.door_skin", "Используй отвёртку, чтобы сменить скин!");

        add("gui.hbm_m.battery.mode.both", "Режим: Приём и Передача");
        add("gui.hbm_m.battery.mode.both.desc", "Разрешены все операции с энергией.");
        add("gui.hbm_m.battery.mode.input", "Режим: Только Приём");
        add("gui.hbm_m.battery.mode.input.desc", "Разрешён только приём энергии.");
        add("gui.hbm_m.battery.mode.output", "Режим: Только Передача");
        add("gui.hbm_m.battery.mode.output.desc", "Разрешена только отдача энергии.");
        add("gui.hbm_m.battery.mode.locked", "Режим: Заблокировано");
        add("gui.hbm_m.battery.mode.locked.desc", "Все операции с энергией отключены.");

        add("gui.recipe.setRecipe", "Выбрать рецепт");
        add("gui.recipe.duration", "Время");
        add("gui.recipe.consumption", "Потребление");
        add("gui.recipe.input", "Вход");
        add("gui.recipe.output", "Выход");
        add("gui.recipe.atPressure", "при давлении в");
        add("gui.hbm_m.fluid.empty", "Пусто");

        add("tooltip.hbm_m.battery.stored", "Хранится энергии:");
        add("tooltip.hbm_m.battery.transfer_rate", "Скорость зарядки: %1$s HE/t");
        add("tooltip.hbm_m.battery.discharge_rate", "Скорость разрядки: %1$s HE/t");

        add("tooltip.hbm_m.machine_battery.capacity", "Ёмкость: %1$s HE");
        add("tooltip.hbm_m.machine_battery.charge_speed", "Скорость зарядки: %1$s HE/т");
        add("tooltip.hbm_m.machine_battery.discharge_speed", "Скорость разрядки: %1$s HE/т");
        add("tooltip.hbm_m.machine_battery.stored", "Заряжено: %1$s / %2$s HE");
        add("tooltip.hbm_m.requires", "Требуется");


        add("trait.radioactive", "Радиоактивный");
        add("trait.asbestos", "Содержит асбест");
        // ── Болезнь лёгких / противогазы (порт 1.7.10) ──
        add("info.asbestos", "Мои лёгкие горят!");
        add("info.coaldust", "Здесь трудно дышать...");
        add("hazard.particleCoarse", "Взвесь в воздухе");
        add("hazard.particleFine", "Мелкодисперсные частицы");
        add("hazard.gasMonoxide", "Угарный газ");
        add("hazard.gasLung", "Удушающие газы");
        add("hazard.gasBlistering", "Кожно-нарывные вещества");
        add("hazard.bacteria", "Бактерии");
        add("hazard.sand", "Песок");
        add("hazard.light", "Вспышка");
        add("hazard.prot", "Защищает от:");
        add("hazard.neverProtects", "Не защищает от:");
        add("tooltip.hbm_m.mask.noFilter", "Фильтр не установлен!");
        add("curios.identifier.mask", "Маска");
        add("tooltip.hbm_m.mask.filter", "Установленный фильтр:");
        add("trait.hbm_m.rad_resistance", "Радиационное сопротивление: %s");
        add("tooltip.hbm_m.hazmat.mudco", "Предоставлено Mud Co. Hazmat Supplies");
        add("hud.hbm_m.mask.noFilter", "В маске нет фильтра!");
        add("tooltip.hbm_m.attachment.gasProtection", "Газовая защита");
        add("tooltip.hbm_m.attachment.slotHelmet", "Крепится к шлемам на столе модификаций брони");
        add("item.hbm_m.siox.desc", "Обращает мезотелиому вспять силой асбеста!");
        add("item.hbm_m.pill_herbal.desc", "Эффективное средство от болезней лёгких и лёгкого лучевого отравления. Имеет побочные эффекты.");
        add("trait.blinding", "Ослепление");
        add("trait.coal", "Угольная пыль");
        add("trait.digamma", "Дигамма-радиация");
        add("trait.explosive", "Воспламеняющийся / Взрывоопасный");
        add("trait.hot", "Пирофорный / Горячий");
        add("trait.hydro", "Гидрореактивный");
        add("trait.drop", "Опасно выкидывать");
        add("desc.item.wasteCooling", "Охладите в бочке с отработанным топливом");
        add("trait.rbmk.coreTemp", "Температура стержня: %s");
        add("trait.rbmk.depletion", "Обеднение: %s");
        add("trait.rbmk.diffusion", "Рассеивание: %s");
        add("trait.rbmk.fluxFunc", "Функция потока: %s");
        add("trait.rbmk.funcType", "Тип функции: %s");
        add("trait.rbmk.heat", "Тепло за тик при полной мощности: %s");
        add("trait.rbmk.melt", "Точка плавления: %s");
        add("trait.rbmk.neutron.any", "Любые нейтроны");
        add("trait.rbmk.neutron.fast", "Быстрые нейтроны");
        add("trait.rbmk.neutron.slow", "Медленные нейтроны");
        add("trait.rbmk.skinTemp", "Температура оболочки стержня: %s");
        add("trait.rbmk.source", "Самовоспламеняющийся");
        add("trait.rbmk.splitsInto", "Распадается на: %s");
        add("trait.rbmk.splitsWith", "Распадается с: %s");
        add("trait.rbmk.xenon", "Ксеноновое отравление: %s");
        add("trait.rbmk.xenonBurn", "Функция выгорания ксенона: %s");
        add("trait.rbmk.xenonGen", "Функция накопления ксенона: %s");
        add("sounds.hbm_m.subtitle.debris", "Обломки падают");
        add("hazard.hbm_m.radiation.format", "%s РАД/с");
        add("hazard.hbm_m.radiation.stack", "Стак: %s РАД/с");
        add("hazard.hbm_m.digamma", "[Дигамма]");
        add("hazard.hbm_m.digamma.format", "%s мДРХ/с");
        add("hazard.hbm_m.digamma.stack", "Стак: %s мДРХ/с");
        add("hazard.hbm_m.asbestos", "[Содержит асбест]");
        add("hazard.hbm_m.coal", "[Угольная пыль]");
        add("hazard.hbm_m.blinding", "[Ослепление]");
        add("hazard.hbm_m.hydro_reactive", "[Гидрореактивный]");
        add("hazard.hbm_m.explosive_on_fire", "[Воспламеняющийся / Взрывоопасный]");
        add("hazard.hbm_m.pyrophoric", "[Пирофорный / Горячий]");
        add("hazard.hbm_m.explosion_strength.format", " Сила взрыва - %s");
        add("hazard.hbm_m.stack", "Стак: %s");

        add("geiger.title", "СЧЁТЧИК ГЕЙГЕРА");
        add("geiger.title.dosimeter", "ДОЗИМЕТР");
        add("geiger.chunkRad", "Текущий уровень радиации в чанке:");
        add("geiger.envRad", "Общее радиационное заражение среды:");
        add("geiger.playerRad", "Уровень радиоактивного заражения игрока:");
        add("geiger.playerRes", "Защищённость игрока:");
        add("digamma.title", "ДИАГНОСТИКА ДИГАММЫ");
        add("digamma.playerDigamma", "Доза дигаммы:");
        add("digamma.playerHealth", "Влияние дигаммы:");
        add("digamma.playerRes", "Сопротивление к дигамме:");

        add("tooltip.hbm_m.abilities", "Способности:");
        add("tooltip.hbm_m.vein_miner", "Жилковый майнер (%s)");
        add("tooltip.hbm_m.aoe", "Зона действия %s");
        add("tooltip.hbm_m.silk_touch", "Шёлковое касание");
        add("tooltip.hbm_m.fortune", "Удача (%s)");
        add("tooltip.hbm_m.right_click", "ПКМ - переключить способность");
        add("tooltip.hbm_m.rbmk_fuel_drx", "Продвинутый ядерный топливный стержень с повышенной энергоотдачей");
        add("tooltip.hbm_m.shift_right_click", "Shift + ПКМ - выключить всё");

        add("message.hbm_m.vein_miner.enabled", "Жилковый майнер %s активирован!");
        add("message.hbm_m.vein_miner.disabled", "Жилковый майнер %s деактивирован!");
        add("message.hbm_m.aoe.enabled", "Зона действия %1$s x %1$s x %1$s активирована!");
        add("message.hbm_m.aoe.disabled", "Зона действия %s x %s x %s деактивирована!");
        add("message.hbm_m.silk_touch.enabled", "Шёлковое касание активировано!");
        add("message.hbm_m.silk_touch.disabled", "Шёлковое касание деактивировано!");
        add("message.hbm_m.fortune.enabled", "Удача %s активирована!");
        add("message.hbm_m.fortune.disabled", "Удача %s деактивирована!");
        add("message.hbm_m.disabled", "Все способности выключены!");
        add("message.hbm_m.loaded", "Мир загружен с %s %s для Minecraft %s!");
        add("message.hbm_m.modernized", "Hbm's Nuclear Tech Mod: Modernized");
        add("message.hbm_m.new_version", "Доступна новая версия %s!");
        add("message.hbm_m.download_now", "Скачать: ");
        add("message.hbm_m.button_modrinth", "[Modrinth]");
        add("message.hbm_m.button_curseforge", "[CurseForge]");
        add("message.hbm_m.support_pitch", "Нравится мод? Поддержите команду:");
        add("message.hbm_m.button_boosty", "[Boosty]");
        add("message.hbm_m.button_crypto", "[Crypto]");
        add("message.hbm_m.space_addon_pitch", "Также доступен наш порт аддона NTM Space:");

        add("message.hbm_m.tip_of_the_day", "Подсказка дня:");

        add("item.hbm_m.meter.rads_over_limit", ">%s RAD/s");
        add("tooltip.hbm_m.hold_shift_for_details", "<Зажмите SHIFT для деталей>");
        
        add("sounds.hbm_m.geiger_counter", "Щелчки счетчика Гейгера");
        add("sounds.hbm_m.tool.techboop", "Пик счетчика Гейгера");
        add("sounds.hbm_m.thermal_vision_on", "Включение тепловизора");
        add("sounds.hbm_m.thermal_vision_off", "Выключение тепловизора");
        
        add("commands.hbm_m.rad.cleared", "Радиация очищена у %s игроков.");
        add("commands.hbm_m.rad.cleared.self", "Ваша радиация очищена.");
        add("commands.hbm_m.rad.added", "Добавлено %s радиации %s игрокам.");
        add("commands.hbm_m.rad.added.self", "Вам добавлено %s радиации.");
        add("commands.hbm_m.rad.removed", "Убрано %s радиации у %s игроков.");
        add("commands.hbm_m.rad.removed.self", "У вас убрано %s радиации.");
        add("commands.hbm_m.explosion.success", "Вызван ядерный взрыв: %s");
        add("commands.hbm_m.explosion.unknown_type", "Неизвестный тип взрыва");
        add("commands.hbm_m.explosion.not_server_level", "Эта команда должна выполняться на серверном уровне");
        add("commands.hbm_m.explosion.greedy_too_short", "Ожидаются опции key:value и три координаты (x y z)");
        add("commands.hbm_m.explosion.bad_coord_suffix", "Нужны все три координаты (x y z) или ни одной - тогда позиция источника");
        add("commands.hbm_m.explosion.bad_key_value", "Неверный токен key:value или координаты");
        add("commands.hbm_m.explosion.unsupported_key", "Этот тип взрыва не поддерживает опцию: %s");

        // СООБЩЕНИЯ О СМЕРТИ
        add("death.attack.tau.item", "%1$s попал под поток отрицательно заряженных тауонов из %3$s в руках %2$s.");
        add("death.attack.boxcar.player", "%1$s был раздавлен падающим грузовым вагоном во время боя с %2$s. Ну что ж...");
        add("death.attack.cheater.player", "Во время боя с %2$s внутренности %1$s превратились в овёс. (???)");
        add("death.attack.ams.player", "Во время боя с %2$s %1$s искупался в смертельных частицах, ещё неизвестных науке.");
        add("death.attack.cloud.player", "Во время боя с %2$s %1$s растаял, как эскимо на солнце.");
        add("death.attack.flamethrower.item", "%1$s был кремирован %2$s с помощью %3$s.");
        add("death.attack.revolver_bullet.item", "%1$s получил пулю в голову от %2$s с помощью %3$s.");
        add("death.attack.acid_player.unowned", "%1$s растворился в кислоте.");
        add("death.attack.boil.unowned", "%1$s сварился заживо.");
        add("death.attack.ice.unowned", "%1$s превратился в эскимо.");
        add("death.attack.flamethrower.unowned", "%1$s сгорел дотла.");
        add("death.attack.plasma.unowned", "%1$s испарился в плазме.");
        add("death.attack.blast", "%1$s разлетелся на куски.");
        add("death.attack.boltgun", "%1$s был пригвождён выстрелом %2$s.");
        add("death.attack.cmb", "%1$s был продырявлен %2$s.");
        add("death.attack.enervation", "%1$s лишился всей энергии.");
        add("death.attack.nitan", "%1$s недооценил Нитан.");
        add("death.attack.tau", "%1$s был изрешечён %2$s при помощи отрицательно заряженных тауонов.");
        add("death.attack.vacuum", "%1$s задохнулся в вакууме.");
        add("death.attack.radiation", "Игрок %s умер от лучевой болезни");
        add("death.attack.asbestos", "%1$s теперь имеет право на финансовую компенсацию.");
        add("death.attack.blacklung", "%1$s умер от болезни чёрных лёгких.");
        // Строка байт-в-байт из оригинального ru_RU.lang (:897) и NEXT ru_ru.json (:2264).
        add("death.attack.broadcast", "%1$s растворил свой мозг.");
        add("death.attack.hardlanding_smash", "%1$s был раздавлен в лепешку %2$s");
        add("death.attack.taint", "%1$s умер от невероятного количества опухолей.");

        add("chat.hbm_m.structure.obstructed", "Другие блоки мешают установке структуры!!");
        add("chat.hbm_m.chungus.on", "Турбина Левиафан: ВКЛ");
        add("chat.hbm_m.chungus.off", "Турбина Левиафан: ВЫКЛ");


        add("text.autoconfig.hbm_m.title", "Настройки радиации (HBM Modernized)");

        // ── Config GUI (config.hbm_m.*) — собственное меню на vanilla-виджетах ──
        add("config.hbm_m.title", "Настройки HBM Modernized");
        add("config.hbm_m.tab.client", "Клиент");
        add("config.hbm_m.tab.server", "Сервер");
        add("config.hbm_m.save", "Сохранить");
        add("config.hbm_m.apply", "Применить");
        add("config.hbm_m.restart.title", "Требуется перезапуск");
        add("config.hbm_m.restart.message", "Некоторые изменения вступят в силу только после перезапуска игры или перезагрузки ресурсов (F3+T). Применить?");
        add("config.hbm_m.reset", "Сбросить");
        add("config.hbm_m.reset.all", "Сбросить всё");
        add("config.hbm_m.search", "Поиск");
        add("config.hbm_m.search.hint", "Поиск...");
        add("config.hbm_m.reset.title", "Сбросить настройки?");
        add("config.hbm_m.reset.message", "Сбросить все значения текущей стороны к значениям по умолчанию? Изменения применятся после сохранения.");

        add("text.autoconfig.hbm_m.category.general", "Общие настройки");
        add("text.autoconfig.hbm_m.option.enableRadiation", "Включить радиацию");
        add("text.autoconfig.hbm_m.option.enableChunkRads", "Включить радиацию в чанках");
        add("text.autoconfig.hbm_m.option.enableMOTD", "Сообщение при входе в мир (MOTD)");
        add("text.autoconfig.hbm_m.option.enableTips", "Подсказки на экране загрузки");
        add("text.autoconfig.hbm_m.option.enable528", "Включить режим 528");
        add("text.autoconfig.hbm_m.option.enable528.@Tooltip", "Главный переключатель режима 528; для большинства последующих тумблеров требуется TRUE.");

        add("text.autoconfig.hbm_m.option.enableRadFogEffect", "Радиоактивный туман в чанках");
        add("text.autoconfig.hbm_m.option.enableRadFogEffect.@Tooltip", "Разрешает туман в чанках с радиацией выше заданного порога. Шанс появления задаётся отдельно.");
        add("text.autoconfig.hbm_m.option.worldRadEffects", "Эффекты радиации на мир (изменения блоков)");
        add("text.autoconfig.hbm_m.option.worldRadEffects.@Tooltip", "Как в 1.7.10 (RadiationConfig.worldRadEffects): замена травы/листьев при ≥10 RAD в чанке, 5 чанков/тик, 10 проходов. Пороги не настраиваются.");
        add("text.autoconfig.hbm_m.option.taintTrails","Следы заражения");
        add("text.autoconfig.hbm_m.option.taintTrails.@Tooltip","При заражении игрок оставляет следы заражения под собой.");

        add("text.autoconfig.hbm_m.option.maxPlayerRad", "Максимальный уровень радиации у игрока");
        add("text.autoconfig.hbm_m.option.radDecay", "Скорость распада радиации у игрока");


        add("text.autoconfig.hbm_m.option.radiationPixelEffect", "Экранные помехи от радиации");
        add("text.autoconfig.hbm_m.option.radiationPixelEffect.enableRadiationPixelEffect", "Экранный эффект радиационных помех");
        add("text.autoconfig.hbm_m.option.radiationPixelEffect.radiationPixelEffectThreshold", "Порог срабатывания эффекта");
        add("text.autoconfig.hbm_m.option.radiationPixelEffect.radiationPixelMaxIntensityRad", "Максимальная интенсивность эффекта");
        add("text.autoconfig.hbm_m.option.radiationPixelEffect.radiationPixelEffectMaxDots", "Макс. количество пикселей");
        add("text.autoconfig.hbm_m.option.radiationPixelEffect.radiationPixelEffectGreenChance", "Шанс зеленого пикселя");
        add("text.autoconfig.hbm_m.option.radiationPixelEffect.radiationPixelMinLifetime", "Мин. время жизни пикселя");
        add("text.autoconfig.hbm_m.option.radiationPixelEffect.radiationPixelMaxLifetime", "Макс. время жизни пикселя");
        add("text.autoconfig.hbm_m.option.obstructionHighlight", "Подсветка препятствий мультиблоков");
        add("text.autoconfig.hbm_m.option.obstructionHighlight.enableObstructionHighlight", "Включить подсветку препятствий");
        add("text.autoconfig.hbm_m.option.obstructionHighlight.enableObstructionHighlight.@Tooltip", "Если включено, блоки, мешающие размещению мультиблока, \nбудут подсвечиваться красной рамкой.");
        add("text.autoconfig.hbm_m.option.obstructionHighlight.obstructionHighlightDuration", "Длительность подсветки (сек)");
        add("text.autoconfig.hbm_m.option.obstructionHighlight.obstructionHighlightDuration.@Tooltip", "Время в секундах, в течение которого будет видна подсветка препятствий.");
        add("text.autoconfig.hbm_m.option.obstructionHighlight.obstructionHighlightAlpha", "Непрозрачность подсветки препятствий");
        add("text.autoconfig.hbm_m.option.obstructionHighlight.obstructionHighlightAlpha.@Tooltip", "Устанавливает непрозрачность заливки подсветки.\n0% = Невидимая, 100% = Непрозрачная.");

        
        add("text.autoconfig.hbm_m.option.maxRad", "Максимальная радиация в чанке");
        add("text.autoconfig.hbm_m.option.radRandomizationFactor", "Фактор рандомизации радиации в чанке");

        add("text.autoconfig.hbm_m.category.rendering", "Рендеринг");

        add("text.autoconfig.hbm_m.option.modelUpdateDistance", "Дистанция для рендеринга динамических частей .obj моделей");
        add("text.autoconfig.hbm_m.option.modelStaticRenderDistance", "Дистанция для рендеринга статических частей .obj моделей");
        add("config.hbm_m.field.occlusionCullingMode.gpu_unsupported", "GPU-отсечение не поддерживается вашим видеоадаптером: %s");
        add("text.autoconfig.hbm_m.option.forceVanillaImmediatePath", "Ванильный immediate-путь (резерв)");
        add("text.autoconfig.hbm_m.option.mdiCleanFrameReuse", "MDI: переиспользование чистого кадра");
        add("text.autoconfig.hbm_m.option.mdiCleanFrameReuse.@Tooltip", "Переиспользовать MDI-снапшот инстансов, если данные не менялись с прошлого кадра (ноль аплоадов для статичной сцены). Отключать только для отладки.");
        add("text.autoconfig.hbm_m.option.nucleusAnimCache", "Nucleus: кэш дельт анимаций");
        add("text.autoconfig.hbm_m.option.nucleusAnimCache.@Tooltip", "Аниматоры частей исполняются один раз за кадр, второй проход (тень/основной) берёт кэшированную дельту. Отключать при глюках анимации станков.");
        add("text.autoconfig.hbm_m.option.nucleusParametricAnim", "Nucleus: GPU-параметрика анимации");
        add("text.autoconfig.hbm_m.option.nucleusParametricAnim.@Tooltip", "Движение деталей с одним суставом (вращение/сдвиг) считается в вершинном шейдере; CPU пишет только параметры сустава — работающая машина льёт 4 флоата на инстанс, стоящая — ноль. Отключать при артефактах анимации.");
        add("text.autoconfig.hbm_m.option.nucleusDitherFade", "Nucleus: дизеринг дистанционного фейда");
        add("text.autoconfig.hbm_m.option.nucleusDitherFade.@Tooltip", "Дистанционный фейд растворяет станки попиксельным экранным хешем вместо альфа-блендинга. Не нужны ни сортировка фейд-хвоста, ни проходы с блендингом — дешевле, но машины проявляются «зерном» в переходной полосе, а не плавно.");
        add("text.autoconfig.hbm_m.option.nucleusShadowInstancing", "Nucleus: теневой батч (Iris)");
        add("text.autoconfig.hbm_m.option.nucleusShadowInstancing.@Tooltip", "Геометрия станков в теневом проходе уходит пачкой инстансных дроуков вместо отрисовки per-BE. Отключать при мерцании/пропадании теней станков под шейдерпаком.");
        add("text.autoconfig.hbm_m.option.nucleusDoorSkinSharing", "Nucleus: шеринг скинов дверей");
        add("text.autoconfig.hbm_m.option.nucleusDoorSkinSharing.@Tooltip", "Один VBO на геометрию двери, скин — per-instance UV-ремап. Отключать при неправильных текстурах дверей (откат в per-skin VBO).");
        add("config.hbm_m.field.doorPartCulling", "Скрытие частей дверей");
        add("config.hbm_m.field.doorPartCulling.tooltip", "Скрывать части дверей при входе в карман корпуса — и покадрово (сегменты blast door), и рамкой-плоскостью на границе кармана. Выключите, чтобы вся геометрия дверей отрисовывалась целиком.");
        add("text.autoconfig.hbm_m.option.doorPartCulling", "Скрытие частей дверей");
        add("text.autoconfig.hbm_m.option.doorPartCulling.@Tooltip", "Скрывать части дверей при входе в карман корпуса — и покадрово (сегменты blast door), и рамкой-плоскостью на границе кармана. Выключите, чтобы вся геометрия дверей отрисовывалась целиком.");
        add("config.hbm_m.field.doddRbmkDiagnostic", "Диагностика DODD (RBMK)");
        add("config.hbm_m.field.doddRbmkDiagnostic.tooltip", "Зелёный оверлей «Dump of Ordered Data Diagnostic» (DODD) при взгляде на колонку RBMK. Как в 1.7.10, этот переключатель гейтит и всю систему прицельных подсказок (ILookOverlay).");
        add("text.autoconfig.hbm_m.option.doddRbmkDiagnostic", "Диагностика DODD (RBMK)");
        add("text.autoconfig.hbm_m.option.doddRbmkDiagnostic.@Tooltip", "Зелёный оверлей «Dump of Ordered Data Diagnostic» (DODD) при взгляде на колонку RBMK. Как в 1.7.10, этот переключатель гейтит и всю систему прицельных подсказок (ILookOverlay).");
        add("config.hbm_m.group.graphicEffects", "Графические эффекты");
        add("config.hbm_m.group.cinematicLighting", "Киноосвещение моделей");
        add("config.hbm_m.field.cinematicLighting.enabled", "Включить киноосвещение моделей");
        add("config.hbm_m.field.cinematicLighting.enabled.tooltip", "Подсвечивает модели без установки источников света в мире.");
        add("config.hbm_m.field.cinematicLighting.replayOnly", "Только в Flashback");
        add("config.hbm_m.field.cinematicLighting.replayOnly.tooltip", "Выключи, чтобы подсветка работала и в обычной игре.");
        add("config.hbm_m.field.cinematicLighting.cameraRelative", "Привязать свет к камере");
        add("config.hbm_m.field.cinematicLighting.cameraRelative.tooltip", "Учитывает наклон камеры. При отключении направления задаются в мировых координатах.");
        add("config.hbm_m.field.cinematicLighting.ambientIntensity", "Фоновый свет");
        add("config.hbm_m.field.cinematicLighting.keyLightIntensity", "Основной свет");
        add("config.hbm_m.field.cinematicLighting.keyLightColor", "Цвет основного света");
        add("config.hbm_m.field.cinematicLighting.keyLightColor.tooltip", "Цвет в формате #RRGGBB (#DCEBFF).");
        add("config.hbm_m.field.cinematicLighting.keyLightYaw", "Азимут основного света (°)");
        add("config.hbm_m.field.cinematicLighting.keyLightPitch", "Высота основного света (°)");
        add("config.hbm_m.field.cinematicLighting.fillLightIntensity", "Заполняющий свет");
        add("config.hbm_m.field.cinematicLighting.fillLightColor", "Цвет заполнения");
        add("config.hbm_m.field.cinematicLighting.fillLightColor.tooltip", "Цвет в формате #RRGGBB (#829AC4).");
        add("config.hbm_m.field.cinematicLighting.rimLightIntensity", "Контровой свет");
        add("config.hbm_m.field.cinematicLighting.rimLightColor", "Цвет контрового света");
        add("config.hbm_m.field.cinematicLighting.rimLightColor.tooltip", "Цвет в формате #RRGGBB (#FFD19A).");
        add("config.hbm_m.field.cinematicLighting.rimLightPower", "Резкость каймы");
        add("config.hbm_m.field.cinematicLighting.rimLightYaw", "Азимут контрового света (°)");
        add("config.hbm_m.field.cinematicLighting.rimLightPitch", "Высота контрового света (°)");
        add("config.hbm_m.field.cinematicLighting.followExplosion", "Направлять контровой свет к взрыву");
        add("config.hbm_m.field.cinematicLighting.followExplosion.tooltip", "Смещает контровой свет к самому яркому взрыву в кадре. В отсутствие взрыва действуют заданные углы.");
        add("config.hbm_m.field.cinematicLighting.specularIntensity", "Яркость блика");
        add("config.hbm_m.field.cinematicLighting.specularPower", "Резкость блика");
        add("text.autoconfig.hbm_m.option.graphicEffects", "Графические эффекты");
        add("config.hbm_m.dependency.disabled_by", "Отключено параметром: %s");
        add("config.hbm_m.dependency.overridden_by", "Переопределено параметром: %s");
        add("config.hbm_m.field.graphicEffects.disableNukeEffects", "Отключить все эффекты ядерного взрыва");
        add("config.hbm_m.field.graphicEffects.disableNukeEffects.tooltip", "Глобально отключает все визуальные эффекты ядерного взрыва (экранный свет, небесный ореол, кинематику, поствзрывную пыль, вспышку и тряску HUD). Само облако-гриб остаётся видимым.");
        add("text.autoconfig.hbm_m.option.graphicEffects.disableNukeEffects", "Отключить все эффекты ядерного взрыва");
        add("text.autoconfig.hbm_m.option.graphicEffects.disableNukeEffects.@Tooltip", "Глобально отключает свет, ореол, кинематику, пыль, вспышку и тряску HUD от ядерных взрывов.");
        add("config.hbm_m.field.graphicEffects.screenSpaceLightFill", "Свет ядерного взрыва");
        add("config.hbm_m.field.graphicEffects.screenSpaceLightFill.tooltip", "Позиционный свет ядерных взрывов поверх картинки шейдерпака (экранный пасс, инъекция в Iris/Oculus finalizeLevelRendering). Тумблер для A/B-тестов и аварийного отключения; ванильный рендер без пака не затрагивается.");
        add("text.autoconfig.hbm_m.option.graphicEffects.screenSpaceLightFill", "Свет ядерного взрыва");
        add("text.autoconfig.hbm_m.option.graphicEffects.screenSpaceLightFill.@Tooltip", "Позиционный свет ядерных взрывов поверх картинки шейдерпака (экранный пасс, инъекция в Iris/Oculus). Тумблер для A/B-тестов и аварийного отключения.");
        add("config.hbm_m.field.graphicEffects.nukeLightIntensity", "Интенсивность света взрыва");
        add("config.hbm_m.field.graphicEffects.nukeLightIntensity.tooltip", "Яркость позиционного света, добавляемая ПОСЛЕ тонемапа пака. Ориентиры: 1.5 едва заметно ночью, 4.0 по умолчанию, 50 - белая сатурация всего радиуса на всё время жизни гриба.");
        add("text.autoconfig.hbm_m.option.graphicEffects.nukeLightIntensity", "Интенсивность света взрыва");
        add("text.autoconfig.hbm_m.option.graphicEffects.nukeLightIntensity.@Tooltip", "Яркость позиционного света взрыва (0..50), добавляемая после тонемапа пака.");
        add("config.hbm_m.field.graphicEffects.nukeLightRadiusScale", "Масштаб ореола света");
        add("config.hbm_m.field.graphicEffects.nukeLightRadiusScale.tooltip", "Множитель размера ореола, независимый от яркости. Базовый радиус растёт с масштабом гриба (384..3840 блоков); это значение умножает его. Меньше 1 - компактный ореол, больше 1 - зарево до горизонта.");
        add("text.autoconfig.hbm_m.option.graphicEffects.nukeLightRadiusScale", "Масштаб ореола света");
        add("text.autoconfig.hbm_m.option.graphicEffects.nukeLightRadiusScale.@Tooltip", "Множитель размера ореола (0.1..8), независимый от настройки яркости.");
        add("config.hbm_m.field.graphicEffects.nukeCinematics", "Кинематика света");
        add("config.hbm_m.field.graphicEffects.nukeCinematics.tooltip", "Кинематографический слой света взрыва: альбедо-освещение поверхностей (текстуры сохраняют рельеф), спектр вспышки (белое ядро → янтарь → багровое тление), Mie-ореол, godrays за рельефом, преломляющая ударная волна с хроматической аберрацией. 0 - классический аддитивный свет.");
        add("text.autoconfig.hbm_m.option.graphicEffects.nukeCinematics", "Кинематика света");
        add("text.autoconfig.hbm_m.option.graphicEffects.nukeCinematics.@Tooltip", "Сила кинематографических эффектов (0..2). 0 отключает слой, 1 - стандарт.");
        add("config.hbm_m.field.graphicEffects.nukeHaloStrength", "Яркость ореола вокруг ядерного взрыва");
        add("config.hbm_m.field.graphicEffects.nukeHaloStrength.tooltip", "Небесный ореол вокруг взрыва (за пределами силуэта огненного гриба): зарево, освещающее небо и облака вокруг гриба. 0 - свет только внутри силуэта файербола и на земле, 1 - яркость по умолчанию, до 3 - зарево на весь горизонт. Общий множитель с интенсивностью света.");
        add("text.autoconfig.hbm_m.option.graphicEffects.nukeHaloStrength", "Сила небесного ореола");
        add("text.autoconfig.hbm_m.option.graphicEffects.nukeHaloStrength.@Tooltip", "Сила небесного ореола (0..3), общий множитель с интенсивностью света.");
        add("config.hbm_m.field.graphicEffects.nukePostBlastDust", "Поствзрывная пыль и мусор (эксперимент)");
        add("config.hbm_m.field.graphicEffects.nukePostBlastDust.tooltip", "Экспериментальный экранный слой пыли, пепла, искажения от порывов ветра и лёгкого обесцвечивания сцены после ядерного взрыва.");
        add("text.autoconfig.hbm_m.option.graphicEffects.nukePostBlastDust", "Поствзрывная пыль и мусор");
        add("text.autoconfig.hbm_m.option.graphicEffects.nukePostBlastDust.@Tooltip", "Экспериментальный слой пыли, пепла и ветровых искажений после взрыва.");
        add("text.autoconfig.hbm_m.option.nucleusDispatcherBypass", "Nucleus: байпас диспетчера");
        add("text.autoconfig.hbm_m.option.nucleusDispatcherBypass.@Tooltip", "Сбор станков фабрики плоским обходом вместо ванильного/Sodium-диспетчера BlockEntity. Отключать при исчезновении или задвоении станков.");
        add("text.autoconfig.hbm_m.option.nucleusGpuBake", "Nucleus: GPU-bake (Iris Tier 1)");
        add("text.autoconfig.hbm_m.option.nucleusGpuBake.@Tooltip", "Запекание инстансов станков в вершинный буфер compute-шейдером (один draw на part). Требует OpenGL 4.3; без поддержки автоматически используется Tier 2/3.");
        add("text.autoconfig.hbm_m.option.nucleusBakeHiZ", "Nucleus: Hi-Z окклюзия bake-cull");
        add("text.autoconfig.hbm_m.option.nucleusBakeHiZ.@Tooltip", "Добавляет окклюзию по глубине в bake-cull (Tier 1): инстансы, полностью скрытые за глубиной сцены (Hi-Z пирамида), пропускаются. Строго опционально; при недоступной глубине или ошибке GL тихо откатывается на frustum-only.");
        add("text.autoconfig.hbm_m.option.nucleusGpuScatter", "Nucleus: compute-скаттер аплоадов");
        add("text.autoconfig.hbm_m.option.nucleusGpuScatter.@Tooltip", "Заливка многих изменившихся span'ов одним compute-диспетчем вместо последовательных копий. Требует OpenGL 4.3 и не-Intel GPU; иначе DMA-путь.");
        add("text.autoconfig.hbm_m.option.nucleusGpuCullMinInstances", "Nucleus: порог GPU-окклюзии (инстансы)");
        add("text.autoconfig.hbm_m.option.nucleusGpuCullMinInstances.@Tooltip", "Общее число инстансов, выше которого GPU-culler включает окклюзию (перестройка Hi-Z пирамиды; гистерезис 2:1). Уменьшите, чтобы окклюзия включалась раньше; 0 = всегда.");
        add("text.autoconfig.hbm_m.option.nucleusGpuScatterMinSpans", "Nucleus: минимум span'ов для скаттера");
        add("text.autoconfig.hbm_m.option.nucleusGpuScatterMinSpans.@Tooltip", "Минимум изменившихся span'ов в окне, при котором заливка переключается с последовательных копий на compute-скаттер.");
        add("text.autoconfig.hbm_m.option.nucleusBakeCacheMB", "Nucleus: бюджет bake-кэша (МБ)");
        add("text.autoconfig.hbm_m.option.nucleusBakeCacheMB.@Tooltip", "Общий бюджет VRAM для bake-кэшей Tier 1 (output + record SSBO). Записи, не влезающие в бюджет после LRU-выселения, остаются на immediate-пути — бюджет не может трэшиться. 0 отключает кэширование.");
        add("text.autoconfig.hbm_m.option.glDebugOutput", "GL debug callback");
        add("text.autoconfig.hbm_m.option.glDebugOutput.@Tooltip", "Лог HIGH/MEDIUM сообщений OpenGL-драйвера через KHR_debug. Вступает в силу после перезапуска.");
        
        add("text.autoconfig.hbm_m.option.enableDhRenderBridge", "DH-мост рендера");
        add("text.autoconfig.hbm_m.option.enableDhRenderBridge.@Tooltip", "Рендер далеких ракет/частиц внутри фреймбуфера Distant Horizons. Отключите для при наличии артефактов (просвечивание пещер, порядок листвы).");
        add("text.autoconfig.hbm_m.option.enableExtendedLogging", "Расширенный лог действий");
        add("text.autoconfig.hbm_m.option.enableExtendedLogging.@Tooltip", "Логирует использование детонатора, ядерные взрывы, пуски ракет, гранаты и т.д.");
        add("text.autoconfig.hbm_m.option.nucleusRenderDirtySkip", "Nucleus: fast-path dirty-skip");
        add("text.autoconfig.hbm_m.option.nucleusRenderDirtySkip.@Tooltip", "Чистые машины не пересобираются каждый кадр, а подтверждаются roster-assert'ом; пересбор — только по dirty-событиям и периодическому TTL света/fade.");
        add("text.autoconfig.hbm_m.option.enablePollution", "Загрязнение");
        add("text.autoconfig.hbm_m.option.enablePollution.@Tooltip", "Главный выключатель сетки загрязнения.");
        add("text.autoconfig.hbm_m.option.pollutionMult", "Множитель загрязнения");
        add("text.autoconfig.hbm_m.option.pollutionMult.@Tooltip", "Множитель на каждую запись в сетку загрязнения.");
        add("text.autoconfig.hbm_m.option.buffMobThreshold", "Порог усиленных мобов");
        add("text.autoconfig.hbm_m.option.buffMobThreshold.@Tooltip", "При загрязнении чанка выше этого значения спавнятся усиленные монстры.");
        add("text.autoconfig.hbm_m.option.enablePoison", "Отравление");
        add("text.autoconfig.hbm_m.option.enablePoison.@Tooltip", "Эффект отравления у существ в загрязнённых чанках.");
        add("text.autoconfig.hbm_m.option.enableLeadPoisoning", "Отравление свинцом (воздух)");
        add("text.autoconfig.hbm_m.option.enableLeadPoisoning.@Tooltip", "Отравление свинцом от тяжёлой пыли в воздухе загрязнённых чанков.");
        add("text.autoconfig.hbm_m.option.enableLeadFromBlocks", "Отравление свинцом (добыча)");
        add("text.autoconfig.hbm_m.option.enableLeadFromBlocks.@Tooltip", "Отравление свинцом при добыче блоков в загрязнённых чанках.");
        add("text.autoconfig.hbm_m.option.energyRatioHe", "Курс HE:FE — единицы HE");
        add("text.autoconfig.hbm_m.option.energyRatioHe.@Tooltip", "Единиц HE за один FE (по умолчанию 5 HE = 1 FE).");
        add("text.autoconfig.hbm_m.option.energyRatioFe", "Курс HE:FE — единицы FE");
        add("text.autoconfig.hbm_m.option.energyRatioFe.@Tooltip", "Единиц FE за один HE (по умолчанию 5 HE = 1 FE).");
        add("text.autoconfig.hbm_m.option.netherAmbientRad", "Фоновая радиация Ада");
        add("text.autoconfig.hbm_m.option.netherAmbientRad.@Tooltip", "Фоновая радиация в Незере, RAD.");
        add("text.autoconfig.hbm_m.option.basaltDeltasRadMult", "Множитель радиации Базальтовых дельт");
        add("text.autoconfig.hbm_m.option.basaltDeltasRadMult.@Tooltip", "Множитель фоновой радиации в Базальтовых дельтах.");
        add("text.autoconfig.hbm_m.option.rbmkDials.passiveCooling", "RBMK: пассивное охлаждение");
        add("text.autoconfig.hbm_m.option.rbmkDials.passiveCoolingInner", "RBMK: внутреннее пассивное охлаждение");
        add("text.autoconfig.hbm_m.option.rbmkDials.columnHeatFlow", "RBMK: теплопоток колонны");
        add("text.autoconfig.hbm_m.option.rbmkDials.fuelDiffusionMod", "RBMK: модификатор диффузии топлива");
        add("text.autoconfig.hbm_m.option.rbmkDials.heatProvision", "RBMK: теплоподача");
        add("text.autoconfig.hbm_m.option.rbmkDials.boilerHeatConsumption", "RBMK: потребление тепла котлом");
        add("text.autoconfig.hbm_m.option.rbmkDials.controlSpeedMod", "RBMK: скорость стержней (мод.)");
        add("text.autoconfig.hbm_m.option.rbmkDials.reactivityMod", "RBMK: реактивность (мод.)");
        add("text.autoconfig.hbm_m.option.rbmkDials.outgasserMod", "RBMK: скорость дегазатора (мод.)");
        add("text.autoconfig.hbm_m.option.rbmkDials.surgeMod", "RBMK: всплеск стержней (мод.)");
        add("text.autoconfig.hbm_m.option.rbmkDials.reasimBoilerSpeed", "RBMK: скорость котла REASIM");
        add("text.autoconfig.hbm_m.option.rbmkDials.moderatorEfficiency", "RBMK: КПД замедлителя");
        add("text.autoconfig.hbm_m.option.rbmkDials.absorberEfficiency", "RBMK: КПД поглотителя");
        add("text.autoconfig.hbm_m.option.rbmkDials.reflectorEfficiency", "RBMK: КПД отражателя");
        add("text.autoconfig.hbm_m.option.rbmkDials.absorberHeatConversion", "RBMK: преобразование тепла поглотителем");

        add("text.autoconfig.hbm_m.option.vatsRenderDistanceChunks", "Дальность прорисовки VATS");

        add("text.autoconfig.hbm_m.category.debug", "Отладка");

        add("text.autoconfig.hbm_m.option.enableDebugLogging", "Включить отладочные логи");

        add("text.autoconfig.hbm_m.option.enableRadiation.@Tooltip", "Если выключено, вся радиация отключается (чанки, предметы)");
        add("text.autoconfig.hbm_m.option.enableChunkRads.@Tooltip", "Если выключено, радиация в чанках всегда 0");
        add("text.autoconfig.hbm_m.option.enableMOTD.@Tooltip", "Приветствие при входе в мир и уведомление, если на Modrinth есть более новая версия мода");
        add("text.autoconfig.hbm_m.option.enableTips.@Tooltip", "Жёлтая «подсказка дня» на экране загрузки мира; текст берётся с GitHub мода");

        add("text.autoconfig.hbm_m.option.maxPlayerRad.@Tooltip", "Максимальная радиация, которую может накопить игрок");
        add("text.autoconfig.hbm_m.option.radDecay.@Tooltip", "Скорость распада радиации у игрока за тик");

        add("text.autoconfig.hbm_m.option.radiationPixelEffect.enableRadiationPixelEffect.@Tooltip", "Включает/выключает эффект случайных мерцающих пикселей на экране, когда игрок подвергается радиационному облучению.");
        add("text.autoconfig.hbm_m.option.radiationPixelEffect.radiationPixelEffectThreshold.@Tooltip", "Минимальный уровень входящей радиации (в RAD/с), при котором начинает появляться эффект визуальных помех.");
        add("text.autoconfig.hbm_m.option.radiationPixelEffect.radiationPixelMaxIntensityRad.@Tooltip", "Уровень входящей радиации (в RAD/с), при котором эффект помех достигает своей максимальной силы (максимальное количество пикселей).");
        add("text.autoconfig.hbm_m.option.radiationPixelEffect.radiationPixelEffectMaxDots.@Tooltip", "Максимальное количество пикселей, которое может одновременно находиться на экране при пиковой интенсивности эффекта. Влияет на производительность на слабых системах.");
        add("text.autoconfig.hbm_m.option.radiationPixelEffect.radiationPixelEffectGreenChance.@Tooltip", "Вероятность (от 0.0 до 1.0), что новый появившийся пиксель будет зеленым, а не белым. Например, 0.1 = 10% шанс.");
        add("text.autoconfig.hbm_m.option.radiationPixelEffect.radiationPixelMinLifetime.@Tooltip", "Минимальное время (в тиках), которое один пиксель будет оставаться на экране. 20 тиков = 1 секунда.");
        add("text.autoconfig.hbm_m.option.radiationPixelEffect.radiationPixelMaxLifetime.@Tooltip", "Максимальное время (в тиках), которое один пиксель будет оставаться на экране. Для каждого пикселя выбирается случайное значение между минимальным и максимальным временем жизни.");
        add("text.autoconfig.hbm_m.option.infoToastOffsetX", "Положение подсказки: отступ слева");
        add("text.autoconfig.hbm_m.option.infoToastOffsetY", "Положение подсказки: отступ сверху");
        add("text.autoconfig.hbm_m.option.infoToastOffsetX.@Tooltip", "Расстояние от левого края экрана.");
        add("text.autoconfig.hbm_m.option.infoToastOffsetY.@Tooltip", "Расстояние от верхнего края экрана.");

        add("text.autoconfig.hbm_m.option.maxRad.@Tooltip", "Максимальная радиация в чанке");
        add("text.autoconfig.hbm_m.option.radRandomizationFactor.@Tooltip", "Фактор рандомизации радиации в чанке");

        add("text.autoconfig.hbm_m.option.modelUpdateDistance.@Tooltip", "Дистанция для рендеринга динамических частей .obj моделей (в чанках)");
        add("text.autoconfig.hbm_m.option.modelStaticRenderDistance.@Tooltip", "Дистанция для рендеринга статических частей .obj моделей (в чанках)");
        add("text.autoconfig.hbm_m.option.enableMissileNetworkTrack.@Tooltip", "Сервер передаёт координаты баллистических ракет, чтобы их было видно за пределами обычной дальности прорисовки.");
        add("text.autoconfig.hbm_m.option.forceVanillaImmediatePath.@Tooltip", "Рисовать все OBJ-станки ванильным immediate-путём (putBulkData) вместо автоматического VBO/инстансинг-пайплайна. Аварийный резерв, если станки рендерятся белыми/невидимыми или сломанными.");

        add("text.autoconfig.hbm_m.option.vatsRenderDistanceChunks.@Tooltip", "Дальность отрисовки полосок здоровья мобов (чанки). Больше значение - дальше видно, но выше нагрузка.");

        add("text.autoconfig.hbm_m.option.enableDebugLogging.@Tooltip", "Если выключено, будет активно глубокое логгирование игровых событий. Не стоит включать, если не испытываете проблем");

        // ── Недостающие категории и опции (weapons / machines / nukes / explosions / пробелы rendering) ──
        add("text.autoconfig.hbm_m.category.weapons", "Оружие");
        add("text.autoconfig.hbm_m.category.machines", "Станки и механизмы");
        add("text.autoconfig.hbm_m.category.nukes", "Ядерка");

        add("text.autoconfig.hbm_m.option.dropSingularity", "Сингулярность при падении предмета");
        add("text.autoconfig.hbm_m.option.dropSingularity.@Tooltip", "Создаёт сингулярность/чёрную дыру при падении предмета-сингулярности (WeaponConfig.dropSing).");
        add("text.autoconfig.hbm_m.option.dropCell", "Антиматерия при падении ячейки");
        add("text.autoconfig.hbm_m.option.dropCell.@Tooltip", "Вызывает аннигиляционный взрыв при падении антиматериальной ячейки/пеллета (WeaponConfig.dropCell).");

        add("text.autoconfig.hbm_m.option.frackingTower", "Фрекинговая вышка");
        add("text.autoconfig.hbm_m.option.frackingTower.maxPower", "Макс. энергия");
        add("text.autoconfig.hbm_m.option.frackingTower.maxPower.@Tooltip", "Максимальный запас энергии фрекинговой вышки.");
        add("text.autoconfig.hbm_m.option.frackingTower.consumption", "Потребление энергии");
        add("text.autoconfig.hbm_m.option.frackingTower.consumption.@Tooltip", "Энергия, потребляемая за одну операцию.");
        add("text.autoconfig.hbm_m.option.frackingTower.solutionRequired", "Требуется раствора");
        add("text.autoconfig.hbm_m.option.frackingTower.solutionRequired.@Tooltip", "Расход фрекингового раствора (мБ) за операцию.");
        add("text.autoconfig.hbm_m.option.frackingTower.delay", "Задержка операции");
        add("text.autoconfig.hbm_m.option.frackingTower.delay.@Tooltip", "Тиков между операциями фрекинга.");
        add("text.autoconfig.hbm_m.option.frackingTower.oilPerDeposit", "Нефть на месторождение");
        add("text.autoconfig.hbm_m.option.frackingTower.oilPerDeposit.@Tooltip", "Нефть (мБ) с обычного месторождения.");
        add("text.autoconfig.hbm_m.option.frackingTower.gasPerDepositMin", "Мин. газа на месторождение");
        add("text.autoconfig.hbm_m.option.frackingTower.gasPerDepositMin.@Tooltip", "Минимум газа (мБ) с обычного месторождения.");
        add("text.autoconfig.hbm_m.option.frackingTower.gasPerDepositMax", "Макс. газа на месторождение");
        add("text.autoconfig.hbm_m.option.frackingTower.gasPerDepositMax.@Tooltip", "Максимум газа (мБ) с обычного месторождения.");
        add("text.autoconfig.hbm_m.option.frackingTower.drainChance", "Шанс истощения");
        add("text.autoconfig.hbm_m.option.frackingTower.drainChance.@Tooltip", "Шанс (0–1), что операция истощает месторождение.");
        add("text.autoconfig.hbm_m.option.frackingTower.oilPerBedrockDeposit", "Нефть на бедрок-месторождение");
        add("text.autoconfig.hbm_m.option.frackingTower.oilPerBedrockDeposit.@Tooltip", "Нефть (мБ) с бедрок-месторождения.");
        add("text.autoconfig.hbm_m.option.frackingTower.gasPerBedrockDepositMin", "Мин. газа на бедрок-месторождение");
        add("text.autoconfig.hbm_m.option.frackingTower.gasPerBedrockDepositMin.@Tooltip", "Минимум газа (мБ) с бедрок-месторождения.");
        add("text.autoconfig.hbm_m.option.frackingTower.gasPerBedrockDepositMax", "Макс. газа на бедрок-месторождение");
        add("text.autoconfig.hbm_m.option.frackingTower.gasPerBedrockDepositMax.@Tooltip", "Максимум газа (мБ) с бедрок-месторождения.");
        add("text.autoconfig.hbm_m.option.frackingTower.destructionRange", "Радиус разрушения");
        add("text.autoconfig.hbm_m.option.frackingTower.destructionRange.@Tooltip", "Радиус взрыва при разрушении фрекинговой вышки.");

        add("text.autoconfig.hbm_m.option.gadgetRadius", "Радиус «Gadget»");
        add("text.autoconfig.hbm_m.option.gadgetRadius.@Tooltip", "Радиус взрыва «Gadget».");
        add("text.autoconfig.hbm_m.option.boyRadius", "Радиус «Little Boy»");
        add("text.autoconfig.hbm_m.option.boyRadius.@Tooltip", "Радиус взрыва «Little Boy».");
        add("text.autoconfig.hbm_m.option.manRadius", "Радиус «Fat Man»");
        add("text.autoconfig.hbm_m.option.manRadius.@Tooltip", "Радиус взрыва «Fat Man».");
        add("text.autoconfig.hbm_m.option.mikeRadius", "Радиус «Ivy Mike»");
        add("text.autoconfig.hbm_m.option.mikeRadius.@Tooltip", "Радиус взрыва «Ivy Mike».");
        add("text.autoconfig.hbm_m.option.tsarRadius", "Радиус «Царь-бомбы»");
        add("text.autoconfig.hbm_m.option.tsarRadius.@Tooltip", "Радиус взрыва «Царь-бомбы».");
        add("text.autoconfig.hbm_m.option.prototypeRadius", "Радиус «Prototype»");
        add("text.autoconfig.hbm_m.option.prototypeRadius.@Tooltip", "Радиус взрыва «Prototype».");
        add("text.autoconfig.hbm_m.option.fleijaRadius", "Радиус «F.L.E.I.J.A.»");
        add("text.autoconfig.hbm_m.option.fleijaRadius.@Tooltip", "Радиус взрыва «F.L.E.I.J.A.».");
        add("text.autoconfig.hbm_m.option.soliniumRadius", "Радиус «Solinium»");
        add("text.autoconfig.hbm_m.option.soliniumRadius.@Tooltip", "Радиус взрыва солиниевого заряда (blue rinse).");
        add("text.autoconfig.hbm_m.option.n2Radius", "Радиус N2-мины");
        add("text.autoconfig.hbm_m.option.n2Radius.@Tooltip", "Радиус взрыва N2-мины.");
        add("text.autoconfig.hbm_m.option.missileRadius", "Радиус ядерной ракеты");
        add("text.autoconfig.hbm_m.option.missileRadius.@Tooltip", "Радиус взрыва ядерной баллистической ракеты.");
        add("text.autoconfig.hbm_m.option.fatmanRadius", "Радиус гранатомёта «Fatman»");
        add("text.autoconfig.hbm_m.option.fatmanRadius.@Tooltip", "Радиус взрыва мини-ядерки гранатомёта «Fatman Launcher».");
        add("text.autoconfig.hbm_m.option.aSchrabRadius", "Радиус антишрабидия");
        add("text.autoconfig.hbm_m.option.aSchrabRadius.@Tooltip", "Радиус взрыва упавшего антишрабидия.");

        add("text.autoconfig.hbm_m.option.disableNukeGriefing", "Отключить гриф ядерками");
        add("text.autoconfig.hbm_m.option.disableNukeGriefing.@Tooltip", "Отключает разрушение и изменение территории ядерными взрывами (без кратеров, осадков, огня и смены биомов). Урон сущностям, радиация, звуки и визуал сохраняются.");
        add("text.autoconfig.hbm_m.option.mk5TickTimeMs", "Время тика MK5 (мс)");
        add("text.autoconfig.hbm_m.option.mk5TickTimeMs.@Tooltip", "Минимум миллисекунд на тик для обработки чанков взрывом MK5.");
        add("text.autoconfig.hbm_m.option.blastSpeed", "Скорость взрыва");
        add("text.autoconfig.hbm_m.option.blastSpeed.@Tooltip", "Базовая скорость взрыва MK3/Tom (блоков/тик).");
        add("text.autoconfig.hbm_m.option.falloutRangePercent", "Радиус осадков (%)");
        add("text.autoconfig.hbm_m.option.falloutRangePercent.@Tooltip", "Радиус зоны радиоактивных осадков в % от базового радиуса взрыва.");
        add("text.autoconfig.hbm_m.option.falloutDelay", "Задержка осадков");
        add("text.autoconfig.hbm_m.option.falloutDelay.@Tooltip", "Сколько тиков ждать перед следующим расчётом чанка осадков.");
        add("text.autoconfig.hbm_m.option.enableChunkLoading", "Прогрузка чанков");
        add("text.autoconfig.hbm_m.option.enableChunkLoading.@Tooltip", "Разрешает процедурным взрывам удерживать центральный чанк загруженным и генерировать новые чанки.");
        add("text.autoconfig.hbm_m.option.explosionAlgorithm", "Алгоритм взрыва");
        add("text.autoconfig.hbm_m.option.explosionAlgorithm.@Tooltip", "0 = Legacy (однопоточный, только уже загруженные чанки, без принудительной загрузки), 1 = Threaded DDA (асинхронная загрузка чанков, рекомендуется), 2 = Threaded DDA с накоплением урона.");
        add("text.autoconfig.hbm_m.option.enableCraterBiomes", "Биомы кратеров");
        add("text.autoconfig.hbm_m.option.enableCraterBiomes.@Tooltip", "Превращает кратер от ядерного взрыва в радиоактивные биомы кратеров.");
        add("text.autoconfig.hbm_m.option.craterBiomeInnerRad", "RAD/s внутреннего биома кратера");
        add("text.autoconfig.hbm_m.option.craterBiomeInnerRad.@Tooltip", "RAD/s для игрока внутри биома inner_crater.");
        add("text.autoconfig.hbm_m.option.craterBiomeRad", "RAD/s биома кратера");
        add("text.autoconfig.hbm_m.option.craterBiomeRad.@Tooltip", "RAD/s для игрока внутри биома crater.");
        add("text.autoconfig.hbm_m.option.craterBiomeOuterRad", "RAD/s внешнего биома кратера");
        add("text.autoconfig.hbm_m.option.craterBiomeOuterRad.@Tooltip", "RAD/s для игрока внутри биома outer_crater.");
        add("text.autoconfig.hbm_m.option.craterBiomeWaterMult", "Множитель осадков в воде");
        add("text.autoconfig.hbm_m.option.craterBiomeWaterMult.@Tooltip", "Множитель RAD/s в биомах кратера, когда игрок в воде или под дождём.");
        add("text.autoconfig.hbm_m.option.limitExplosionLifespan", "Лимит жизни взрыва");
        add("text.autoconfig.hbm_m.option.limitExplosionLifespan.@Tooltip", "Сколько секунд невыгруженный взрыв может просуществовать. 0 = без лимита.");
        add("text.autoconfig.hbm_m.option.blastChunksInFlight", "Чанков в полёте у взрыва");
        add("text.autoconfig.hbm_m.option.blastChunksInFlight.@Tooltip", "Максимум чанков, которые MK5-взрыв грузит одновременно. 0 = авто (max(64, ядра*8)).");
        add("text.autoconfig.hbm_m.option.bombMaxThreads", "Потоков расчёта взрывов");
        add("text.autoconfig.hbm_m.option.bombMaxThreads.@Tooltip", "Максимум потоков ForkJoinPool для трассировки лучей MK5. <=0 = ядра + значение (по умолчанию -1).");

        // Rendering — недостающие опции трекинга ракет и instanced-рендера
        add("text.autoconfig.hbm_m.option.enableMissileNetworkTrack", "Отслеживать ракеты по сети");
        add("text.autoconfig.hbm_m.option.missileTrackMaxRangeBlocks", "Макс. дальность трекинга ракет (блоки)");
        add("text.autoconfig.hbm_m.option.missileTrackMaxRangeBlocks.@Tooltip", "Максимальное расстояние (в блоках), на котором ракеты синхронизируются по сети. 0 = без лимита.");
        add("text.autoconfig.hbm_m.option.missileTrackInterval", "Интервал трекинга ракет");
        add("text.autoconfig.hbm_m.option.missileTrackInterval.@Tooltip", "Как часто (в тиках) позиции ракет отправляются клиентам.");
        add("text.autoconfig.hbm_m.option.maxInstancedInstancesPerPart", "Макс. инстансов на часть");
        add("text.autoconfig.hbm_m.option.maxInstancedInstancesPerPart.@Tooltip", "Максимум инстансов на одну OBJ-часть для instanced-рендера. Большие поля машин требуют 4096+.");

        // FSB ARMOR TOOLTIPS
        add("tooltip.hbm_m.fsb_bonus", "Бонусы полного набора брони:");
        add("tooltip.hbm_m.fsb_resistances", "Сопротивления при полном наборе брони:");
        add("tooltip.hbm_m.res.fire", "Огню");
        add("tooltip.hbm_m.res.phys", "Физическому");
        add("tooltip.hbm_m.res.expl", "Взрывам");
        add("tooltip.hbm_m.res.fall", "Падению");
        add("tooltip.hbm_m.res.proj", "Лазерам");
        add("tooltip.hbm_m.res.other", "Прочему");
        add("armor.fsb.geigerCounter", "Звуковой счётчик Гейгера");
        add("armor.fsb.geigerHUD", "HUD счётчика Гейгера");
        add("armor.fsb.vats", "Детектор врагов");
        add("armor.fsb.thermalVision", "Тепловизор");
        add("armor.fsb.hardLanding", "Жёсткая посадка");
        add("armor.fsb.stepSize", "Шаг: %d");
        add("armor.fsb.dash", "Дополнительных рывков: %d");

        // Мета-предметы вкладки Parts (PartTabMetaItems): имена из ru_RU.lang оригинала.
        for (com.hbm_m.item.PartTabMetaItems.Entry e : com.hbm_m.item.PartTabMetaItems.entries()) {
            dev.architectury.registry.registries.RegistrySupplier<Item> sup = com.hbm_m.item.PartTabMetaItems.get(e.id);
            if (sup != null && sup.isPresent()) {
                add(sup.get(), e.ru);
            }
        }
        add("tooltip.hbm_m.waste_cooling.desc", "Охладите в бочке с отработанным топливом");

        // ── Тигель / нагреватели (порт 2026-09) ──
        add("gui.hbm_m.crucible.empty", "Пусто");
        add("gui.hbm_m.crucible.recipe", "Рецепт сплава");
        add("gui.hbm_m.crucible.recipe.none", "Рецепт не выбран (всё в шлак)");
        add("gui.hbm_m.crucible.recipe.set", "Выбрать рецепт");
        add("gui.hbm_m.crucible.recipe.hint", "ЛКМ: следующий рецепт / Shift+ЛКМ: сброс");
        add("gui.hbm_m.electric_heater.setting", "Мощность: %s");
        add("gui.hbm_m.oilburner.setting", "Расход: %s");
        add("fuel.hbm_m.log", "Брёвна: время горения x%s, тепло x%s");
        add("fuel.hbm_m.wood", "Дерево: время горения x%s, тепло x%s");
        add("fuel.hbm_m.coal", "Уголь: время горения x%s, тепло x%s");
        add("fuel.hbm_m.lignite", "Лигнит: время горения x%s, тепло x%s");
        add("fuel.hbm_m.coke", "Кокс: время горения x%s, тепло x%s");
        add("fuel.hbm_m.solid_fuel", "Твёрдое топливо: время горения x%s, тепло x%s");
        add("fuel.hbm_m.rocket_fuel", "Ракетное топливо: время горения x%s, тепло x%s");
        add("fuel.hbm_m.balefire", "Бэйлфаер: время горения x%s, тепло x%s");

        // ── Литейка (порт 2026-09) ──
        add("foundry.hbm_m.noCast", "Нет изложницы");
        add("foundry.hbm_m.mold_small", "Литейная форма");
        add("foundry.hbm_m.mold_large", "Литейный бассейн");
        add(ModItems.MOLD_BASE.get(), "Пустая литейная форма");
        // ── Спуск (ориг. foundry.filter/inverted/invertFilter) ──
        add("foundry.hbm_m.redstone_open", "Спуск: открыт по умолчанию, закрывается редстоуном");
        add("foundry.hbm_m.redstone_closed", "Спуск: закрыт по умолчанию, открывается редстоуном");
        add("foundry.hbm_m.inverted", "Редстоун инвертирован");
        add("foundry.hbm_m.filter", "Фильтр: %s");
        add("foundry.hbm_m.filter_cleared", "Фильтр сброшен");
        add("foundry.hbm_m.filter_inverted", "Фильтр инвертирован");
        add("foundry.hbm_m.filter_normal", "Фильтр обычный");
        // ── RBMK DODD (ориг. tile.rbmk.dodd.*, ru_RU.lang) ──
        add("tile.rbmk.dodd.heat", "Температура колонны");
        add("tile.rbmk.dodd.reasimWater", "Вода РеаСим");
        add("tile.rbmk.dodd.reasimSteam", "Пар РеаСим");
        add("tile.rbmk.dodd.level", "Уровень");
        add("tile.rbmk.dodd.targetLevel", "Целевой уровень");
        add("tile.rbmk.dodd.startingLevel", "Начальный уровень");
        add("tile.rbmk.dodd.mult", "Мульт.");
        add("tile.rbmk.dodd.color", "Цвет");
        add("tile.rbmk.dodd.levelLower", "Уровень ниже");
        add("tile.rbmk.dodd.levelUpper", "Уровень выше");
        add("tile.rbmk.dodd.heatLower", "Температура ниже");
        add("tile.rbmk.dodd.heatUpper", "Температура выше");
        add("tile.rbmk.dodd.function", "Функция");
        add("tile.rbmk.dodd.fluxSlow", "Медленный поток");
        add("tile.rbmk.dodd.fluxFast", "Быстрый поток");
        add("tile.rbmk.dodd.hasRod", "Имеет стержень");
        add("tile.rbmk.dodd.progress", "Прогресс");
        add("tile.rbmk.dodd.gas", "Газ");
        add("tile.rbmk.dodd.cooled", "Охлажденный");
        add("tile.rbmk.dodd.burned", "Сожженный");
        add("tile.rbmk.dodd.feed", "Жидкость");
        add("tile.rbmk.dodd.steam", "Пар");
        add("tile.rbmk.dodd.cryo", "Крио");
        add("tile.rbmk.dodd.fuel", "Топливо");
        add("tile.rbmk.dodd.f_heat", "Температура топлива");
        add("tile.rbmk.dodd.f_xenon", "Отравление ксеноном");
        add("tile.rbmk.dodd.f_yield", "Выход топлива");
        add("tile.rbmk.dodd.feed_type", "Тип жидкости(ID)");
        add("tile.rbmk.dodd.steam_type", "Тип пара(ID)");
        add("tile.rbmk.dodd.cryo_type", "Тип крио(ID)");
        add("tile.rbmk.dodd.gas_type", "Тип газа(ID)");
        add("tile.rbmk.dodd.fuel_type", "Тип топлива(ID)");
        add("tile.rbmk.dodd.feed_p", "Давление");
        add("tile.rbmk.dodd.steam_p", "Давление пара");
        add("tile.rbmk.dodd.cryo_p", "Давление крио");
        add("tile.rbmk.dodd.gas_p", "Давление газа");
        add("tile.rbmk.dodd.fuel_p", "Давление топлива");
        add("tile.rbmk.dodd.feed_max", "Максимальное количество жидкости");
        add("tile.rbmk.dodd.steam_max", "Максимальное количество пара");
        add("tile.rbmk.dodd.cryo_max", "Максимальное количество крио");
        add("tile.rbmk.dodd.gas_max", "Максимальное количество газа");
        add("tile.rbmk.dodd.fuel_max", "Максимальное количество топлива");
        add("tile.rbmk.dodd.feed_amt", "Количество жидкости");
        add("tile.rbmk.dodd.steam_amt", "Количество пара");
        add("tile.rbmk.dodd.cryo_amt", "Количество крио");
        add("tile.rbmk.dodd.gas_amt", "Количество газа");
        add("tile.rbmk.dodd.fuel_amt", "Количество топлива");
        add("tile.rbmk.dodd.t0", "Количество холодный перфторометан");
        add("tile.rbmk.dodd.t0_max", "Максимально холодный перфторометан");
        add("tile.rbmk.dodd.t0_type", "Тип холодный перфторометан(ID)");
        add("tile.rbmk.dodd.t0_p", "Давление холодный перфторометан");
        add("tile.rbmk.dodd.t1", "Количество перфторометан");
        add("tile.rbmk.dodd.t1_max", "Максимально перфторометан");
        add("tile.rbmk.dodd.t1_type", "Тип перфторометан(ID)");
        add("tile.rbmk.dodd.t1_p", "Давление перфторометан");

        // Автоген-имена материалов: добавляем последними, только если ключ не занят явным add(...)
        for (Map.Entry<String, String> e : new java.util.LinkedHashMap<>(deferredLangKeys).entrySet()) {
            if (!claimedLangKeys.contains(e.getKey())) {
                add(e.getKey(), e.getValue());
            }
        }
        deferredLangKeys.clear();
    }

    /** WIAJ cannery demo texts (original {@code cannery.*} keys from ru_RU.lang). */
    private void addCanneryTranslations() {
        add("cannery.f1", "[ Нажмите %s для презентации ]");

        add("cannery.silex", "Лазер на свободных электронах и камера лазерного разделения изотопов");
        add("cannery.silex.0", "Лазер на свободных электронах (FEL) создаёт мощный лазерный луч с помощью лазерного кристалла и энергии.");
        add("cannery.silex.1", "Будьте осторожны! Лазер прожигает слабые блоки насквозь...");
        add("cannery.silex.2", "...однако, взрывоустойчивые блоки этому не подвержены.");
        add("cannery.silex.3", "FEL предназначен для питания камеры лазерного разделения изотопов (SILEX).  FEL и SILEX должны быть на расстоянии хотя бы 2 блоков.");
        add("cannery.silex.4", "Лазер должен проходить через стеклянные проёмы на SILEX. При неправильном выборе направления он просто сломается.");
        add("cannery.silex.5", "Через разъёмы по бокам в SILEX можно подавать жидкости. Для всех рецептов разделения нужен §eпероксид §eводорода§r.");
        add("cannery.silex.6", "Ещё один скрытый разъём находится снизу; из него можно вынимать предметы.");
        add("cannery.silex.7", "Каждый рецепт требует определённого кристалла. Если кристалл лучше нужного, процесс ускорится.");
        add("cannery.silex.8", "Один FEL может питать до 5 SILEX. SILEX нужно ставить минимум в одном блоке друг от друга.");

        add("cannery.firebox", "Топка");
        add("cannery.firebox.0", "Топка сжигает топливо для печи, создавая тепло.");
        add("cannery.firebox.1", "Она может сжечь любое топливо для печи, но топливо более высокого качества, вроде угля, кокса или твёрдого топлива, будет гореть дольше и лучше.");
        add("cannery.firebox.2", "Тепло передаётся через контакт сверху. Машины с таким же контактом снизу будут принимать это тепло, если поставить их на топку.");
        add("cannery.firebox.3", "Если тепло не используется, а буфер тепла полон, топка отключится, чтобы не тратить топливо.");
        add("cannery.firebox.4", "Одна машина, принимающая тепло–двигатель Стерлинга, превращающий его в электричество.");

        add("cannery.stirling", "Генератор Стирлинга");
        add("cannery.stirling.0", "Генератор Стирлинга создаёт энергию с помощью внешних источников тепла.");
        add("cannery.stirling.1", "Он ставится на машины, создающие тепло – например, топку.");
        add("cannery.stirling.2", "Однако, количество тепла, которое он может принять, ограничено. Если тепла будет слишком много, генератор сломается.");
        add("cannery.stirling.3", "Улучшенный вариант может выдержать намного больше тепла.");

        add("cannery.centrifuge", "Газовая цетрифуга");
        add("cannery.centrifuge.0", "В газовые центрифуги можно подать жидкость обычными жидкостными трубами.");
        add("cannery.centrifuge.1", "Большинство рецептов требуют несколько центрифуг. Промежуточные продукты нельзя передать по трубам.");
        add("cannery.centrifuge.2", "Из этой стороны промежуточный продукт идёт в следующую центрифугу.");
        add("cannery.centrifuge.3", "Гексафторид урана можно обрабатывать двумя центрифугами, но вы получите только U-238 и урановое топливо.");
        add("cannery.centrifuge.4", "Для его разделения на уран-235 и уран-238 вам понадобится 4 центрифуги.");
        add("cannery.centrifuge.5", "Некоторые рецепты требуют улучшение \"Разгон газовой центрифуги\".");

        add("cannery.crucible", "Литейный тигель");
        add("cannery.crucible.0", "Литейный тигель используется для того, чтобы плавить руды, слитки, или другие металлические предметы с целью создания сплавов и литья.");
        add("cannery.crucible.1", "Он требует внешний источник тепла, который должен быть подключён снизу, например, топку.");
        add("cannery.crucible.2", "После нагрева тигель может быть использован двумя способами: с шаблоном или без.");
        add("cannery.crucible.3", "Тигель имеет два буферных хранилища для материалов:");
        add("cannery.crucible.4", "Буфер слева предназначен для §aпобочных продуктов§r, все материалы, расплавленные без шаблона, окажутся здесь.");
        add("cannery.crucible.5", "Если рецепт установлен, материалы, не совпадающие с рецептом, также будут храниться здесь.");
        add("cannery.crucible.6", "Материалы в этом буфере не взаимодействуют друг с другом, они могут быть только выведены через зелёный выход для отливки.");
        add("cannery.crucible.7", "Буфер справа предназначен для §cрецептов§r, если рецепт установлен и этот конкретный материал соответствует выходу рецепта, он окажется здесь.");
        add("cannery.crucible.8", "Материалы будут медленно смешиваться, результат автоматически выльется из красного спуска.");
        add("cannery.crucible.9", "Обратите внимание, что только этот буфер поддерживает создание рецептов. Если шаблон был установлен после расплавления предметов, материалы в буфере для побочки не смешаются или не переместятся в буфер рецептов.");
        add("cannery.crucible.10", "Спуск будет выливать материал автоматически, если есть куда, например, литейный канал или форма.");
        add("cannery.crucible.11", "Как и с другими литейными блоками, можно использовать лопату для очистки тигеля.");

        add("cannery.foundryChannel", "Литейный канал");
        add("cannery.foundryChannel.0", "Литейные каналы используются для перемещения расплавленных материалов от тигеля или хранилища к формам.");
        add("cannery.foundryChannel.1", "Каналы могут принимать материалы сверху при помощи спуска или напрямую от тигеля. Также каналы могут принимать материалы сбоку от других каналов.");
        add("cannery.foundryChannel.2", "При транспортировке материалов каналы будут отдавать приоритет литейным спускам или малым формам.");
        add("cannery.foundryChannel.3", "Когда материал не может попасть в приоритетный блок, он потечёт в соседний канал.");
        add("cannery.foundryChannel.4", "Остатки материала могут быть убраны лопатой.");

        add("cannery.willow", "Горчичная ива");
        add("cannery.willow.0", "Горчичная ива - это растение, которое позволяет собирать металлический кадмий.");
        add("cannery.willow.1", "Ивы можно сажать на землю, траву или даже мёртвую/нефтяную землю, но для роста им требуется вода.");
        add("cannery.willow.2", "Ивы можно удобрять костной мукой или промышленным удобрением. Им не нужен свет, чтобы расти.");
        add("cannery.willow.3", "После второго этапа роста им понадобится дополнительный блок пространства над ними, чтобы расти дальше.");
        add("cannery.willow.4", "После четвертой стадии роста им требуется мёртвая или нефтяная земля под ними.");
        add("cannery.willow.5", "Это можно сделать либо вручную посадив ивы на мёртвую/нефтяную землю, либо установив поблизости башню гидроразрыва, которая постоянно загрязняет почву.");
        add("cannery.willow.6", "После достижения заключительной стадии ива удалит загрязнения с земли, превращая мёртвую/нефтяную землю обратно в обычную.");
        add("cannery.willow.7", "Теперь листья ивы можно собирать. Сломав верхний блок, вы уроните небольшое ивовое растение с 3-6 листьями и сохраните нижнюю часть растения неповрежденной.");
        add("cannery.willow.8", "Вскоре растение снова начнет расти, давая больше листьев, если землю заменить на нефтяную. Листья могут быть переработаны в порошок кадмия с помощью рудного окислителя.");
        add("cannery.willow.9", "Сбор ивовых листьев можно автоматизировать с помощью автоматической бензопилы, она будет ломать только те растения, которые готовы к сбору урожая.");

        add("cannery.cargo_elevator", "Грузовой лифт");
        add("cannery.cargo_elevator.0", "Грузовой лифт — это промышленный подъёмник 3×3, предназначенный для вертикального перемещения грузов и игроков.");
        add("cannery.cargo_elevator.1", "Его основание состоит из центрального блока-контроллера и 8 окружающих блоков-частей.");
        add("cannery.cargo_elevator.2", "Клик ПКМ блоком лифта по любой части уже установленного лифта добавляет дополнительный этаж.");
        add("cannery.cargo_elevator.3", "Шахта удлиняется этаж за этажом, автоматически наращивая направляющие стойки и поршень.");
        add("cannery.cargo_elevator.4", "Клик ПКМ пустой рукой переключает платформу между верхним и нижним этажом.");
        add("cannery.cargo_elevator.5", "Платформа движется со скоростью 2 блока/с и поднимает игроков, мобов, вагонетки и выпавшие предметы.");
        add("cannery.cargo_elevator.6", "Повторный клик во время движения немедленно меняет направление движения платформы на противоположное.");
        add("cannery.cargo_elevator.7", "Shift + ПКМ отвёрткой демонтирует верхний этаж. Блок лифта выпадает на землю.");
        add("cannery.cargo_elevator.8", "Поддерживает беспроводное радиоуправление (ROR): команда 'setextension <этаж>' отправляет платформу на заданную высоту.");
        add("cannery.cargo_elevator.ror.0", "Обычный клик ПКМ перемещает платформу только между крайними этажами (1-м и 3-м).");
        add("cannery.cargo_elevator.ror.1", "Установите у шахты Radio Torch Controller для приёма беспроводных команд Редстоун-по-радио (ROR).");
        add("cannery.cargo_elevator.ror.2", "Команда 'setextension!5' отправляет платформу на 2-й этаж, останавливая её вровень с промежуточной площадкой!");
        add("cannery.cargo_elevator.ror.3", "Команда 'setextension!10' поднимает платформу на 3-й этаж. ROR позволяет создавать полноценные многоэтажные системы вызова!");

        add("cannery.pa_basics", "Ускоритель частиц: Основы и GUI");
        add("cannery.pa_coils", "Ускоритель частиц: Катушки и Краши");
        add("cannery.pa_synchrotron", "Ускоритель частиц: Кольцо и Диполи");
        add("cannery.pa_cascade", "Ускоритель частиц: Каскад колец и Апгрейд");

        add("item.hbm_m.pa_coil.quad_range", "Рабочий диапазон квадруполя");
        add("item.hbm_m.pa_coil.dipole_range", "Рабочий диапазон диполя");
        add("item.hbm_m.pa_coil.min_side", "Мин. длина стороны диполя");
        add("item.hbm_m.pa_coil.warn_penalty", "Несоблюдение минимума увеличивает расход энергии в 10 раз!");
        add("item.hbm_m.pa_coil.warn_max", "Превышение максимума уничтожает частицу!");
        add("item.hbm_m.pa_coil.warn_double", "Частица разрушится в диполе при срабатывании обоих штрафов!");

        add("gui.hbm_m.pa.last_momentum", "Последний импульс");
        add("gui.hbm_m.pa.cancel", "Отменить цикл");
        add("gui.hbm_m.pa.player_orientation", "Ориентация игрока");
        add("gui.hbm_m.pa.output_orientation", "Направление выхода");
        add("gui.hbm_m.pa.momentum", "Импульс");

        add("cannery.pa.hud.momentum", "Импульс");
        add("cannery.pa.hud.defocus", "Расфокус");
        add("cannery.pa.hud.crash", "КРАШ");

        add("cannery.pa.intro.source", "§bИсточник частиц§r: запускает §e2 реагента§r в пучок и возвращает пустые капсулы.");
        add("cannery.pa.intro.beamline", "§eЛучепровод§r: вакуумная труба (3 блока) на уровне оси §bY+1§r. Не требует §eэлектричества§r и охлаждения.");
        add("cannery.pa.intro.rfc", "§bРФ-резонатор§r: разгоняет частицу (§a+100 Импульса§r), но добавляет §c+100 Расфокуса§r.");
        add("cannery.pa.intro.quadrupole", "§aКвадруполь§r: с установленной катушкой снимает §a-100 Расфокуса§r, сохраняя Импульс.");
        add("cannery.pa.intro.dipole", "§eДиполь§r: поворачивает пучок под углом §b90°§r и маршрутизирует его по порогу Импульса.");
        add("cannery.pa.intro.detector", "§aДетектор частиц§r: принимает пучок при §aРасфокусе = 0§r и выдаёт готовый продукт.");

        add("cannery.pa.0.intro", "§bМодульный ускоритель§r состоит из §eИсточника§r, §eЛучепроводов§r, §eРФ-резонаторов§r, §eКвадруполей§r, §eДиполей§r и §eДетектора§r.");
        add("cannery.pa.0.beamline_height", "Ось пучка идёт на §e1 блок ВЫШЕ§r пола! §bЛучепровод§r (длина 3) ставится в воздухе на уровне оси и не требует §eэлектричества§r или охлаждения.");
        add("cannery.pa.0.rfc", "§bРФ-резонатор§r (длина 9) даёт §a+100 Импульса§r и §e+100 Расфокуса§r. При §c1 000 Расфокуса§r частица разрушится!");
        add("cannery.pa.0.quadrupole", "§aКвадруполь§r (с катушкой внутри) снимает §a-100 Расфокуса§r, сохраняя Импульс. Детектор принимает частицы §cТОЛЬКО§r с §aРасфокусом = 0§r!");
        add("cannery.pa.0.detector_mismatch", "§cВнимание!§r Детектор высотой §e5 блоков§r, поэтому на одном полу с ускорителем его вход оказывается на §c1 блок ВЫШЕ§r оси!");
        add("cannery.pa.0.detector_pit", "Выкопайте под Детектор углубление §a9x5x1 блок§r (или поднимите остальной ускоритель на 1 блок) — теперь §aоси совпали§r!");
        add("cannery.pa.1.linear_run", "Линейный цикл: Источник (0) -> РФ (§a+100 Имп.§r, §e+100 Расф.§r) -> Квадруполь (§a-100 Расф.§r) -> Детектор (§aРасф.=0, успех!§r).");
        add("cannery.pa.1.linear_limit", "Для простых рецептов (§e300 Имп.§r) хватит 3 РФ и 3 Квадруполей в ряд. Для тяжёлых частиц (§b2 500–70 000§r) замкните трассу в §aкольцо Диполями§r!");
        add("cannery.pa.2.coolant_chain", "Хладагент — §bХолодный перфторметил (-150°C)§r. База делается в §eПромышленном миксере§r и сжимается в §b2 Компрессорах§r подряд (0 PU -> 1 PU -> -150°C).");
        add("cannery.pa.2.ports_and_draw", "Каждый активный модуль тратит §e5 mB/тик§r (100 mB/с) §cПОСТОЯННО§r! Возвращайте тёплый Перфторметил в Компрессор №1. Подключайте 3 линии: §bХолод§r, §7Возврат§r и §eэлектричество§r.");
        add("cannery.pa.3.cooling_leds", "Дождитесь охлаждения §aВСЕХ модулей§r с §c293K§r до §b123K§r и подачи §eэлектричества§r — индикаторы температуры и энергии должны гореть §aЗЕЛЁНЫМ§r.");
        add("cannery.pa.3.source_slots", "В верхние слоты Источника кладутся §e2 реагента§r. В нижние сразу возвращаются §bпустые капсулы§r — выгружайте их!");
        add("cannery.pa.3.source_buttons", "§bСиняя кнопка§r справа показывает текущий импульс и статус. §cКрасная кнопка 'X'§r принудительно отменяет зависший запуск.");
        add("cannery.pa.3.detector_capsules", "§cКРИТИЧНО!§r Загрузите §eПустые капсулы частиц§r в верхние слоты Детектора — без них реагенты и результат просто пропадут!");

        add("cannery.pa.coils.tier.gold", "§eЗолотая: §f0–2 200 | Сторона ≥ 15");
        add("cannery.pa.coils.tier.nbti", "§dNbTi: §f1 500–8 400 | Сторона ≥ 21");
        add("cannery.pa.coils.tier.bscco", "§bBSCCO: §f7 500–15 000 | Сторона ≥ 27");
        add("cannery.pa.coils.tier.chlorophyte", "§aХлорофитовая: §f14 500–75 000 | Сторона ≥ 51");

        add("cannery.pa.coils.penalty_length", "§eШтраф длины:§r сторона короче минимума катушки (§c9 < 15§r для Gold) увеличивает расход §eэлектричества§r Диполя в §c10 раз§r!");
        add("cannery.pa.coils.penalty_momentum", "§eШтраф низкого импульса:§r вход ниже минимума катушки (§c400 < 1 500§r для NbTi) также даёт §c×10§r к расходу §eэлектричества§r!");
        add("cannery.pa.coils.crash_double", "Если в Диполе нарушены §cОБА минимума§r (и длина стороны, и мин. импульс), штраф §c×100§r перегружает буфер -> §cКРАШ частицы!§r");
        add("cannery.pa.coils.crash_max", "§cПотолок катушки жёсткий:§r превышение макс. импульса (§c> 2 200§r для Gold) §cВСЕГДА§r мгновенно уничтожает частицу!");
        add("cannery.pa.coils.crash_defocus", "§cРасфокусировка ≥ 1 000§r в пути (или §c> 0§r на входе в Детектор) также уничтожает частицу — ставьте §aКвадруполи§r!");

        add("cannery.pa.sync.0.ring_math", "§bКольцо №1 (Gold, мин. сторона 15)§r: РФ(9)+2×Луч = 15; Квадр(3)+4×Луч = 15; пустые стороны по 5×Луч = 15. Ставьте Детектор строго §aПОСЛЕ Квадруполя§r!");
        add("cannery.pa.sync.1.dipole_compass", "§eНюанс GUI Диполя:§r стрелки поворачиваются §bОТНОСИТЕЛЬНО взгляда игрока§r! Наведите на кнопку, чтобы проверить сторону света.");
        add("cannery.pa.sync.1.dipole_threshold", "§aВыходной Диполь №3 (порог 400):§r верхняя стрелка (< 400) — обратно в кольцо; средняя (>= 400) — в §aДетектор§r! В остальных углах оставьте порог 0.");
        add("cannery.pa.sync.2.four_laps", "За 4 круга импульс вырастает до §a400§r, и Диполь №3 направляет пучок в Детектор. Рецепт требует §eНЕ МЕНЬШЕ§r указанного импульса (>=).");
        add("cannery.pa.sync.2.threshold_tip", "Порог §a400§r покроет и Антиматерию (300), и Антишрабидий (400). При пороге 300 Антишрабидий не скрафтится — ставьте порог по §eстаршему рецепту§r!");

        add("cannery.pa.cascade.0.redstone_switch", "Подведите §cRedstone-over-Radio§r СНИЗУ к Диполям #3 и #4. При §aРычаг=ВКЛ§r Диполь #3 (400) пускает пучок дальше, а Диполь #4 на §b1 500§r переводит его в Кольцо №2!");
        add("cannery.pa.cascade.1.lever_on", "§dКольцо №2 на NbTi:§r стороны ровно по §e21 блоку§r, выходной порог §a6 500§r (Мюон, Тахион, Бозон Хиггса). Один рычаг переключает оба режима!");
        add("cannery.pa.cascade.2.upgrade_3x", "§aУскоряем цикл в 3 раза:§r ставим §b3 РФ-резонатора§r (+300 Имп./круг) и ровно §a3 Квадруполя§r (-300 Расф.) строго ПЕРЕД выходным Диполем!");
        add("cannery.pa.cascade.2.checklist", "§eЧек-лист:§r\n1) Все блоки §b123K§r + §eэлектричество§r;\n2) Капсулы в Детекторе;\n3) Детектор в яме;\n4) Катушки и стороны 15/21/27/51;\n5) Зависло? Жмите 'X' в Источнике!");

        add("cannery.pa.note.src_to_rfc", "Источник -> РФ-резонатор");
        add("cannery.pa.note.rfc_gain", "РФ-резонатор: +100 Имп., +100 Расф.");
        add("cannery.pa.note.quad_focus", "Квадруполь: -100 Расф. (Сфокусирован!)");
        add("cannery.pa.note.det_success", "Детектор: Расфокус = 0 -> УСПЕХ!");
        add("cannery.pa.note.dipole3_loop", "Диполь #3: < 400 -> На новый круг!");
        add("cannery.pa.note.dipole3_det", "Диполь #3: 400 >= 400 -> ДЕТЕКТОР! (Успех)");
        add("cannery.pa.note.cascade_enter", "Диполь #4 (Рычаг ВКЛ): 1 500 -> В Кольцо №2!");
        add("cannery.pa.note.cascade_det2", "Диполь #7: 6 500 >= 6 500 -> ДЕТЕКТОР #2!");
        add("cannery.pa.note.penalty_len", "Длина 9 < 15 -> ×10 расход электричества!");
        add("cannery.pa.note.penalty_mom", "NbTi: Имп. 400 < 1 500 -> ×10 расход!");
        add("cannery.pa.note.crash_double", "ДВОЙНОЙ ШТРАФ -> КРАШ В ДИПОЛЕ!");

        add("cannery.rbmk_intro", "РБМК: Знакомство с колоннами");
        add("cannery.rbmk_basics", "РБМК: Основы и физика");
        add("cannery.rbmk_starter", "РБМК: Первый реактор (4 стержня)");
        add("cannery.rbmk_advanced", "РБМК: 16-стержневой MEP и переработка");

        add("cannery.rbmk.intro.fuel", "§eТопливный канал§r: вмещает §aтопливный стержень§r и испускает §6быстрые нейтроны§r на §b5 блоков§r в 4 стороны. Накрывайте §bстеклянной крышкой§r!");
        add("cannery.rbmk.intro.fuel_mod", "§eЗамедленный топливный канал§r: встроенный §bграфит§r сразу замедляет выходящие нейтроны, экономя место в активной зоне.");
        add("cannery.rbmk.intro.moderator", "§bГрафитовый замедлитель§r: превращает §6быстрые нейтроны§r в §bмедленные (тепловые)§r, нужные большинству урановых и плутониевых топлив.");
        add("cannery.rbmk.intro.reflector", "§eОтражатель нейтронов§r: возвращает вылетающие нейтроны §aобратно в ядро§r, повышая КПД. Ставится по периметру (кроме Дигаммы!).");
        add("cannery.rbmk.intro.absorber", "§cБорный поглотитель§r: полностью §cгасит нейтронный поток§r без нагрева. Нужен для экранирования и разделения секций.");
        add("cannery.rbmk.intro.control", "§eРучной рег. стержень§r: регулирует поток от §c0%% (закрыт)§r до §a100%% (открыт)§r. §bЦветовые группы§r позволяют управлять банками с Консоли.");
        add("cannery.rbmk.intro.control_auto", "§bАвто-регулятор§r: сам поднимает или опускает стержень по §eтемпературе§r. Не забывайте нажимать §a«Сохранить»§r!");
        add("cannery.rbmk.intro.boiler", "§dПаровой канал (Бойлер)§r: забирает тепло у соседей и кипятит §9воду§r в §dпар§r. Подключается снизу через воду и §eSteam Connector§r.");
        add("cannery.rbmk.intro.outgasser", "§dКанал облучения§r: использует проходящий поток нейтронов для §aоблучения предметов§r (например, Золото -> Золото-198).");
        add("cannery.rbmk.intro.cooler", "§bОхладитель РБМК§r: активно сбрасывает лишнее тепло с помощью §9хладагента§r, защищая мощные сборки от §cперегрева§r.");
        add("cannery.rbmk.intro.blank", "§7Структурная колонна§r: пустой блок-заглушка, который §aпередаёт тепло§r между соседними колоннами и пропускает нейтроны.");

        add("cannery.rbmk.hud.flux", "Поток");
        add("cannery.rbmk.note.mod_refl", "§bЗамедлитель§r тормозит нейтроны, §eотражатель§r возвращает их в топливо!");
        add("cannery.rbmk.note.meltdown", "§cРАСПЛАВЛЕНИЕ!§r Колонна §c> 1500°C§r или перегрев оболочки!");
        add("cannery.rbmk.note.need_source", "§cПоток = 0!§r Вставьте источник §aRa-226-Be§r для пуска!");
        add("cannery.rbmk.note.running", "§aЦепная реакция запущена§r — можно вернуть рабочий стержень!");

        add("cannery.rbmk.gui.control", "Рег. стержень");
        add("cannery.rbmk.gui.auto", "Авто-регулятор");
        add("cannery.rbmk.gui.save", "СОХРАНИТЬ!");
        add("cannery.rbmk.gui.console", "Консоль РБМК");
        add("cannery.rbmk.gui.funcs", "Функции топлива");
        add("cannery.rbmk.gui.cycle", "Переработка топлива");

        add("cannery.rbmk.basics.0.neutrons", "§eТопливная колонна§r испускает §6быстрые нейтроны§r в §b4 стороны (N/S/E/W)§r на дистанцию до §a5 блоков§r. Без окружения они улетают впустую.");
        add("cannery.rbmk.basics.1.mod_refl_abs", "§bГрафит§r замедляет нейтроны (нужно большинству топлив), §eОтражатель§r возвращает их в ядро, §cПоглотитель§r гасит луч, а §dКанал облучения§r создаёт редкие изотопы.");
        add("cannery.rbmk.basics.2.control_manual", "§eРегулирующий стержень§r: §c0%%§r — полностью блокирует нейтроны, §a100%%§r — пропускает поток. §bЦвета§r объединяют стержни в группы для §eКонсоли§r.");
        add("cannery.rbmk.basics.2.control_auto", "§bАвто-регулятор§r сам опускает стержень при росте температуры. §cВАЖНО:§r после ввода min/max обязательно нажмите кнопку §a«Сохранить»§r!");
        add("cannery.rbmk.basics.2.covers", "Всегда накрывайте колонны §eкрышками§r (обычными или §bрадиационно-безопасными стеклянными§r), иначе нейтронный поток вырвется вверх и §cзаразит базу§r!");
        add("cannery.rbmk.basics.3.functions", "Смотрите на §eфункцию топлива§r в описании: §aСигмоида/Эйлер (Торий)§r — безопасны, §eЛогарифм/Корень§r — средний риск, §cЛинейная§r — опасна, §dДигамма§r — ненавидит отражатели!");
        add("cannery.rbmk.basics.3.meltdown", "Если температура оболочки превысит предел или колонна нагреется выше §c1500°C§r — произойдёт §cмелтдаун§r и разлёт кориума. Держите рядом §aПоглотитель радиации§r!");

        add("cannery.rbmk.starter.0.core_layout", "Базовый §eРБМК на 4 стержня§r: топливо на расстоянии §b3 блоков§r, между ними §eРегулятор + Замедлитель + Бойлер§r. Снаружи — §bЗамедлители§r, §eОтражатели§r и §aКрышки§r.");
        add("cannery.rbmk.starter.1.steam_connector", "§bОбвязка снизу§r: под бойлером §9синяя труба Воды§r, ещё на блок ниже — §eПаровой проводник (Steam Connector)§r, и под ним §dтруба Пара§r. §aКрышки сверху остаются свободны!§r");
        add("cannery.rbmk.starter.2.turbine_loop", "Ставьте §eтурбины вплотную§r каскадом (§dUltra-Dense -> Super-Dense -> Dense -> Steam§r) — пар переходит напрямую. НД-пар идёт в §bГрадирню§r, а §9вода возвращается§r в реактор!");
        add("cannery.rbmk.starter.3.console_link", "Привяжите §eКонсоль§r через §bСвязыватель (Linker)§r (§eShift+ПКМ§r по центру ядра -> §eПКМ§r по консоли, лимит §a15×15§r). Здесь же переключается §dсжатие пара§r и находится кнопка §cАЗ-5§r!");
        add("cannery.rbmk.starter.3.kickstart", "Многие стержни (уран/плутоний) §cне стартуют сами§r. Временно поставьте источник нейтронов §aRa-226-Be§r, поднимите регуляторы на §e20%%§r — как пойдёт поток, верните §bтопливо§r!");

        add("cannery.rbmk.adv.0.mep16", "Симметричный §eРБМК на 16 стержней MEP-239§r (§bромб 11×11§r): §d12 бойлеров§r по диагоналям, замедлители и замкнутый §eконтур отражателей§r. §a~1000°C (безопасно)§r, выход до §a~30 MHE/s§r!");
        add("cannery.rbmk.adv.1.spent_pool", "Горячие отработанные стержни (§c>25%%§r) извлекайте §eКраном§r и охлаждайте в §bБарабане выдержки§r, окружённом §9водой со всех 4 сторон§r. Затем разбирайте на §eпеллеты§r и в §aSILEX (ИК-лазер)§r!");
        add("cannery.rbmk.adv.2.checklist", "§eЧЕК-ЛИСТ ПЕРЕД ПУСКОМ:§r\n1. §aКрышки§r на всех колоннах.\n2. §9Вода§r зациклена через §bГрадирню§r.\n3. §dСжатие пара§r совпадает с 1-й турбиной.\n4. Регуляторы в §c0%%§r при загрузке.\n5. Источник §aRa-226-Be§r готов для старта.\n6. §eКонсоль (АЗ-5)§r и §aПоглотитель радиации§r на месте.");
        add("cannery.pa.note.crash_max", "ПРЕВЫШЕН МАКСИМУМ -> МГНОВЕННЫЙ КРАШ!");
        add("cannery.pa.note.crash_defocus", "РАСФОКУС 1 000 -> ПУЧОК ПОТЕРЯН!");

        add("cannery.pa.tip.last_momentum_300", "Последний импульс: 300 (Работает)");
        add("cannery.pa.tip.player_s", "Игрок: ЮГ -> Выход: СЕВЕР");
        add("cannery.pa.tip.player_e", "Игрок: ВОСТОК -> Выход: СЕВЕР");
        add("cannery.pa.tip.dipole_400", ">= 400 -> Выход: ЮГ (Детектор)");
        add("cannery.pa.tip.cascade_1500", ">= 1 500 + Редстоун -> Кольцо 2 (NbTi)!");

        add("gui.hbm_m.radio_autocal.docs", String.join("\n", new String[] {
                "# AUTOCAL — Автоматический калькулятор",
                "",
                "## Об этом документе",
                "Эта документация составлена так, чтобы быть понятной даже людям без опыта программирования. Она охватывает как сам блок AUTOCAL, так и язык сценариев MS-ES1, на котором он программируется.",
                "",
                "Внимательно прочтите этот документ, так как все описанные концепции необходимы для работы с блоком AUTOCAL.",
                "",
                "## О блоке AUTOCAL",
                "Автоматический калькулятор AUTOCAL — это простое устройство, которое построчно читает скрипт и выполняет соответствующие действия. Его можно запрограммировать на определённое поведение, математические вычисления и обработку сигналов. С внешним миром он взаимодействует исключительно с помощью сигналов Redstone-over-Radio (RoR): по RoR он получает значения для обработки и отправляет ответные сигналы для отображения или управления другими RoR-приёмниками.",
                "",
                "Первая кнопка — переключатель питания (вкл/выкл). Включение AUTOCAL запускает скрипт с первой строки. Если скрипт завершается, возникает ошибка (при выключенном параметре «игнорировать ошибки»), выполняется команда `shutdown` или программа не загружена, устройство автоматически выключается.",
                "",
                "Вторая кнопка — параметр «игнорировать ошибки». Красный крест означает, что параметр выключен: при возникновении ошибки в программе (неизвестная команда, отсутствующие или неверные параметры и всё, что скрипт не может обработать) устройство выключится. Если параметр включён, ошибочная инструкция просто пропускается. Это может привести к неопределённому или неожиданному поведению, однако в некоторых случаях это не критично. Рекомендуется держать этот параметр выключенным, так как это упрощает поиск очевидных ошибок в скрипте.",
                "",
                "Третья кнопка — параметр «автоматическая перезагрузка». Если устройство выключается по любой причине, оно автоматически попытается запуститься снова. Это позволяет организовать простой «цикл», в котором один и тот же скрипт повторяется каждый раз после завершения за счёт перезагрузки AUTOCAL в конце. Учтите, что при перезагрузке удаляются все сохранённые переменные (подробнее о переменных ниже).",
                "",
                "Четвёртая кнопка отвечает за загрузку скрипта в устройство. Скрипт должен находиться в папке установки Minecraft, в подпапке `hbmComputerUpload`, под именем `script.txt`. Нажатие этой кнопки отправляет содержимое файла скрипта в блок AUTOCAL.",
                "",
                "Пятая кнопка открывает файл скрипта. Если файл скрипта ещё не существует, будут созданы папка и пустой файл.",
                "",
                "Шестая кнопка предназначена для скачивания файла скрипта. Существующий файл `script.txt` удаляется и заменяется скриптом, загруженным в AUTOCAL. (В текущей версии не поддерживается.)",
                "",
                "Простой порядок программирования AUTOCAL: нажмите кнопку №5, чтобы открыть файл, напишите программу, используйте кнопку №4 для прошивки программы в AUTOCAL, а затем включите устройство первой кнопкой.",
                "",
                "## О языке MS-ES1",
                "Скрипты для блоков AUTOCAL пишутся на языке *Machine Script - Equestrian Standard, Version 1*, или MS-ES1. MS-ES1 поддерживает именованные переменные, сравнение значений, (условные) переходы, вычисление математических выражений и чтение/запись сигналов RoR. Скорость обработки строк определяется *тактовой частотой* (clock speed), которую можно задать в скрипте. Это значение указывает количество строк, обрабатываемых за один игровой тик: частота по умолчанию, равная 1, означает обработку 20 строк в секунду (в одной секунде 20 тиков). Максимальная тактовая частота определяется значением серверного конфига `AUTOCAL_MAX_CLOCK` (по умолчанию 20, то есть 400 строк в секунду).",
                "",
                "Пример: `/ntmserver set AUTOCAL_MAX_CLOCK 10` -> устанавливает максимальную тактовую частоту равной 10.",
                "",
                "## О версии MS-ES v1.1",
                "MS-ES v1.1 (или MS-ES1 FEID, «First Extended Instruction Set») — вторая версия интерпретатора скриптов AUTOCAL. В ней добавлены полезные функции, такие как разделение строк, получение подстрок, буфер на основе стека и чтение мирового времени. Например, стек позволяет организовать стек вызовов: теперь можно делать вложенные переходы в подпрограммы без необходимости сохранять точки возврата в отдельные переменные. Операции разделения строк и получения подстрок позволяют разбирать объединённые строки и, например, извлекать отдельные координаты из одной строки. Одна отправка по RoR теперь может передавать сериализованные данные (несколько значений в одной строке), которые затем можно разобрать обратно.",
                "",
                "Программы, написанные на MS-ES1, в основном совместимы с интерпретатором MS-ES1.1, однако в MS-ES1.1 введено ограничение на длину значений в буфере — 256 символов.",
                "",
                "## О буфере",
                "Буфер — это единичная «ячейка» информации, с которой работают многие команды. Одни команды записывают результат в буфер, другие изменяют его содержимое, а третьи используют его в качестве входных данных. Содержимое буфера можно сохранить в именованную переменную, а сохранённую переменную при необходимости снова загрузить в буфер. Буфер сохраняется, пока AUTOCAL работает; при перезагрузке или выключении его содержимое теряется.",
                "",
                "## О стеке (v1.1)",
                "Стек работает похоже на буфер: у каждого блока AUTOCAL есть один стек, способный хранить произвольный текст. Разница в том, что буфер хранит только одно значение, а стек может хранить список до 256 значений. Значения в стеке подчиняются принципу LIFO («последним пришёл — первым ушёл»), то есть первыми читаются самые недавно добавленные значения. Стек поддерживает команды `push` (добавление элемента), `pop` (чтение и удаление элемента) и `peek` (чтение без удаления).",
                "",
                "## О переменных",
                "MS-ES1 позволяет сохранять именованные переменные для дальнейшего использования. Ограничения на количество переменных нет. Все переменные хранятся в виде текста («строк»), однако в зависимости от команды и контекста этот текст может интерпретироваться как число (целое или дробное). Переменные, как и буфер, хранятся только пока программа работает; при выключении AUTOCAL все сохранённые переменные теряются.",
                "",
                "## О подстановке переменных",
                "Многие команды поддерживают *подстановку переменных* — специальный формат, позволяющий вставить содержимое одной или нескольких переменных прямо в параметр. Формат подстановки: `$имя переменной$` — этот фрагмент заменяется значением переменной с указанным именем.",
                "",
                "Пример: `eval $val1$ + $val2$` при `val1` = 4 и `val2` = 8 преобразуется в `eval 4 + 8`.",
                "",
                "Особый случай: к содержимому буфера также можно обратиться через подстановку `$buffer$`. Следовательно, переменную с именем \"buffer\" **нельзя** получить через подстановку переменных.",
                "",
                "## О Redstone-over-Radio (RoR)",
                "У RoR есть важное ограничение: в течение одного игрового тика нельзя отправить несколько независимых сигналов по одному и тому же каналу. Последующие сигналы на том же канале в том же тике перезаписывают предыдущий, за исключением числовых (целых) значений, которые складываются (например, отправка «5» и «7» в одном тике даст сигнал «12»). Поскольку тактовая частота AUTOCAL позволяет теоретически отправить несколько сигналов в один канал за один тик, может потребоваться *завершить* выполнение в текущем тике, даже если остались тактовые циклы. Для этого используется команда `endtick`.",
                "",
                "## Скрипт (Команды)",
                "",
                "### Комментарии",
                "Строки, начинающиеся с `# ` (решётка + пробел), являются комментариями и игнорируются. При встрече такой строки AUTOCAL пропускает её, не тратя тактовый цикл.",
                "",
                "Пример: `# Это комментарий` -> строка ничего не делает, но полезна для пояснений и заметок к другим командам.",
                "",
                "### nop",
                "`nop` (no operation — нет операции) — команда, которая тратит один тактовый цикл, но не производит никакого эффекта. Полезна только в особых случаях, когда важна точная синхронизация по тактам.",
                "",
                "### clockspeed",
                "`clockspeed <скорость>` задаёт тактовую частоту AUTOCAL (количество строк, выполняемых за один тик). Её можно менять в любой момент скрипта, но обычно удобнее задать её в самом начале.",
                "",
                "Пример: `clockspeed 5` -> устанавливает скорость AUTOCAL на 5 строк за тик (100 строк в секунду).",
                "",
                "### dest",
                "`dest <имя>` создаёт точку перехода (метку). С помощью команд перехода можно заставить AUTOCAL вернуться назад или перейти вперёд к этой точке. Если программа доходит до метки обычным последовательным чтением, а не прыжком, тактовый цикл не тратится (как и с комментариями). Имена меток должны быть уникальными: если задано несколько меток с одним именем, более поздняя перезапишет предыдущую.",
                "",
                "Пример: `dest start` -> создаёт точку перехода с именем \"start\"; любая команда перехода к \"start\" вернёт выполнение скрипта к этой строке.",
                "",
                "### jmp",
                "`jmp <метка>` безусловно переводит выполнение программы к метке с указанным именем. Поддерживает подстановку переменных!",
                "",
                "Пример: `jmp start` -> переходит к метке \"start\".",
                "Пример: `jmp $dest$` -> переходит к метке, имя которой хранится в переменной \"dest\".",
                "",
                "### jmpif",
                "`jmpif <метка>` переводит выполнение программы к метке с указанным именем, если содержимое буфера равно `true`. В противном случае программа просто переходит к следующей строке. Поддерживает подстановку переменных!",
                "",
                "Пример:",
                "`jmpif skip`",
                "`nop`",
                "`dest skip`",
                "`nop`",
                "",
                "-> Если в буфере `true`, программа перейдёт к метке \"skip\" и выполнит только второй `nop`. Иначе выполнятся оба `nop`.",
                "",
                "### jmpnot",
                "`jmpnot <метка>` переводит выполнение программы к метке с указанным именем, если содержимое буфера **не** равно `true`. По сути это инверсия `jmpif`, добавленная для удобства тех, кто привык к оператору `if` в традиционных языках. Поддерживает подстановку переменных!",
                "",
                "Пример:",
                "`jmpnot skip` <- if",
                "`nop`         <- then",
                "`jmp end`",
                "`dest skip`",
                "`nop`         <- else",
                "`dest end`    <- end",
                "",
                "-> Используя два перехода (условный и безусловный), можно эмулировать конструкцию `if/else`. Если в буфере `true`, выполнится первый `nop`. Иначе выполнится второй `nop`. Второй переход (`jmp end`) позволяет пропустить ветку \"else\" после выполнения ветки \"then\".",
                "",
                "### endtick",
                "`endtick` приостанавливает выполнение скрипта до следующего игрового тика. Это важно при последовательной отправке нескольких сигналов RoR в один и тот же канал, так как за один тик канал может удерживать только один сигнал.",
                "",
                "### shutdown",
                "`shutdown` выключает блок AUTOCAL. Если включена автоматическая перезагрузка, это фактически перезапускает скрипт с нуля, очищая все сохранённые переменные и буфер. В противном случае AUTOCAL останется выключенным до ручного запуска.",
                "",
                "### load",
                "`load <имя>` берёт значение переменной с указанным именем и копирует его в буфер. Многие команды работают напрямую с буфером, поэтому помимо подстановки переменных это единственный способ получить доступ к значению переменной.",
                "",
                "Пример: `load val` -> если переменная \"val\" содержит `5`, значение буфера будет перезаписано числом `5`.",
                "",
                "### save",
                "`save <имя>` берёт значение из буфера и сохраняет его в переменную с указанным именем. Это единственный способ изменять переменные и сохранять значения на будущее вне буфера.",
                "",
                "Пример: `save val` -> если в буфере находится `12`, будет создана (или обновлена) переменная \"val\" со значением `12`.",
                "",
                "### buffer",
                "`buffer <значение>` записывает указанное значение напрямую в буфер. Это позволяет передавать значения из кода командам, работающим с буфером.",
                "",
                "Пример:",
                "`buffer Horseshoe`",
                "`save item`",
                "",
                "-> Запишет в буфер значение `Horseshoe`, а затем сохранит его в переменную \"item\".",
                "",
                "### push (v1.1)",
                "`push [значение]` добавляет указанное значение в стек. Если значение не указано, в стек записывается текущее содержимое буфера. Учтите, что стек вмещает не более 256 значений! Поддерживает подстановку переменных!",
                "",
                "### pop (v1.1)",
                "`pop` извлекает (читает и удаляет) последнее добавленное значение из стека и записывает его в буфер.",
                "",
                "### peek (v1.1)",
                "`peek` записывает последнее добавленное значение из стека в буфер, но не удаляет его из стека, в отличие от `pop`.",
                "",
                "### eval",
                "`eval [выражение]` вычисляет указанное математическое выражение. Проще говоря, всё, что понимает встроенный калькулятор NTM (открывается по умолчанию клавишей N), понимает и эта команда. Выражение указывать необязательно: если оно не задано, команда попытается вычислить текущее содержимое буфера. `eval` выдаёт **дробные** числа, а не **целые**, поэтому для отправки по RoR результат нужно округлять! Результат вычисления сохраняется в буфер. Поддерживает подстановку переменных!",
                "",
                "Пример: `eval 4 + 5` -> вычисляет \"4+5\" и сохраняет `9` в буфер.",
                "Пример: `eval $val$ / 2` -> берёт значение \"val\", делит на 2 и сохраняет результат в буфер.",
                "",
                "Пример:",
                "`load calc`",
                "`eval`",
                "",
                "-> Запишет значение \"calc\" в буфер, а затем вычислит его как математическое выражение. Если \"calc\" равно `5+2`, то `eval` запишет в буфер `7`.",
                "",
                "### evalr",
                "`evalr [выражение]` работает аналогично `eval`, но округляет результат до ближайшего целого числа. Целые числа важны для RoR, так как стрелочные индикаторы, цифровые дисплеи и логические приёмники работают только с целыми числами, а не с дробями.",
                "",
                "### rounddown / floor",
                "`rounddown` или `floor` пытается интерпретировать содержимое буфера как десятичное число, округляет его **вниз** до ближайшего меньшего целого и записывает результат обратно в буфер.",
                "",
                "Пример: `rounddown` -> если в буфере `4.2`, новое значение буфера станет `4`.",
                "Пример: `rounddown` -> если в буфере `4.6`, новое значение буфера станет `4`.",
                "",
                "### roundup / ceil",
                "`roundup` или `ceil` пытается интерпретировать содержимое буфера как десятичное число, округляет его **вверх** до ближайшего большего целого и записывает результат обратно в буфер.",
                "",
                "Пример: `roundup` -> если в буфере `4.2`, новое значение буфера станет `5`.",
                "Пример: `roundup` -> если в буфере `4.6`, новое значение буфера станет `5`.",
                "",
                "### round / nearest",
                "`round` или `nearest` пытается интерпретировать содержимое буфера как десятичное число, округляет его до **ближайшего** целого и записывает результат обратно в буфер.",
                "",
                "Пример: `round` -> если в буфере `4.2`, новое значение буфера станет `4`.",
                "Пример: `round` -> если в буфере `4.6`, новое значение буфера станет `5`.",
                "",
                "### concat",
                "`concat <текст>` работает похоже на `buffer <текст>`, но поддерживает подстановку переменных. Это позволяет объединять текст из нескольких переменных.",
                "",
                "Пример: `concat $first$ and $second$` -> если переменная \"first\" равна `Cats`, а \"second\" равна `dogs`, в буфер будет записано `Cats and dogs`.",
                "",
                "### eq",
                "`eq <значение>` (equals) — сравнивает содержимое буфера с указанным значением. Буфер станет `true`, если значения равны, и `false` в противном случае. Поддерживает подстановку переменных!",
                "",
                "Пример: `eq Brick` -> если в буфере `Brick`, в него запишется `true`, иначе `false`.",
                "Пример: `eq $comp$` -> если значение буфера равно значению переменной \"comp\", в буфер запишется `true`, иначе `false`.",
                "",
                "### gtb",
                "`gtb <значение>` (greater than buffer) — сравнивает буфер с указанным числом. В буфер запишется `true`, если переданное число **больше** значения в буфере, и `false` иначе. Поддерживает подстановку переменных!",
                "",
                "Пример: `gtb 4` -> если в буфере `3` или меньше, в буфер запишется `true`, иначе `false`.",
                "Пример: `gtb $comp$` -> если буфер меньше значения \"comp\", в буфер запишется `true`, иначе `false`.",
                "",
                "### ltb",
                "`ltb <значение>` (less than buffer) — сравнивает буфер с указанным числом. В буфер запишется `true`, если переданное число **меньше** значения в буфере, и `false` иначе. Поддерживает подстановку переменных!",
                "",
                "Пример: `ltb 4` -> если в буфере `5` или больше, в буфер запишется `true`, иначе `false`.",
                "Пример: `ltb $comp$` -> если буфер больше значения \"comp\", в буфер запишется `true`, иначе `false`.",
                "",
                "### geb",
                "`geb <значение>` (greater than or equal buffer) — переданное значение больше или равно значению в буфере.",
                "",
                "### leb",
                "`leb <значение>` (less than or equal buffer) — переданное значение меньше или равно значению в буфере.",
                "",
                "### splitter (v1.1)",
                "`splitter <значение>` задаёт символ (или текст) разделителя, который используется в операциях разделения строк. Этот параметр хранится отдельно на каждый блок AUTOCAL, подобно `clockspeed`. По умолчанию разделитель равен `;`. Поддерживает подстановку переменных!",
                "",
                "### split (v1.1)",
                "`split <индекс>` разделяет содержимое буфера по разделителю, берёт фрагмент с нужным индексом (нумерация с 1) и записывает его в буфер.",
                "",
                "Пример:",
                "`buffer cats;and;dogs`",
                "`split 3`",
                "",
                "-> Запишет в буфер третий фрагмент, то есть `dogs`.",
                "",
                "### splitcount (v1.1)",
                "`splitcount` разделяет содержимое буфера, подсчитывает количество получившихся фрагментов и записывает это число в буфер.",
                "",
                "Пример:",
                "`buffer cats;and;dogs;and;birds`",
                "`splitcount`",
                "",
                "-> Запишет в буфер количество фрагментов, то есть `5`.",
                "",
                "### length (v1.1)",
                "`length` подсчитывает количество символов в тексте, хранящемся в буфере, и записывает это число в буфер.",
                "",
                "Пример:",
                "`buffer cats and dogs`",
                "`length`",
                "",
                "-> Запишет в буфер количество символов в строке `cats and dogs`, то есть `13`.",
                "",
                "### first (v1.1)",
                "`first <количество>` берёт первые X символов из буфера и записывает их обратно в буфер. Это операция взятия подстроки, всегда начинающаяся с первого символа.",
                "",
                "Пример:",
                "`buffer cats and dogs`",
                "`first 4`",
                "",
                "-> Запишет в буфер первые четыре символа буфера — `cats`.",
                "",
                "### last (v1.1)",
                "`last <количество>` берёт последние X символов из буфера и записывает их обратно в буфер. Это операция взятия подстроки, всегда заканчивающаяся последним символом.",
                "",
                "Пример:",
                "`buffer cats and dogs`",
                "`last 4`",
                "",
                "-> Запишет в буфер последние четыре символа буфера — `dogs`.",
                "",
                "### send",
                "`send <канал>` отправляет сигнал Redstone-over-Radio в указанный канал; значением сигнала будет текущее содержимое буфера. Для повторной отправки в тот же канал необходимо дождаться следующего игрового тика, поэтому после отправки рекомендуется использовать `endtick`. Поддерживает подстановку переменных!",
                "",
                "Пример:",
                "`buffer Hello!`",
                "`send transmission`",
                "",
                "-> Отправит RoR-сигнал `Hello!` на канал \"transmission\".",
                "",
                "Пример:",
                "`buffer SOS`",
                "`send $target$`",
                "",
                "-> Отправит RoR-сигнал \"SOS\" на канал, имя которого сохранено в переменной \"target\".",
                "",
                "### listen",
                "`listen <канал>` прослушивает указанный канал RoR и записывает сигнал в буфер. Обнаруживает все сигналы, даже устаревшие, а не только отправленные в прошлом тике, поэтому получение сигнала не всегда означает новые данные. Поддерживает подстановку переменных!",
                "",
                "Пример:",
                "`listen input`",
                "`eval $buffer$ * 100`",
                "`send output`",
                "",
                "-> Получит сигнал из канала RoR \"input\", умножит его на 100 и отправит результат в канал \"output\".",
                "",
                "### poll (v1.1)",
                "`poll <канал>` прослушивает указанный канал RoR и записывает сигнал в буфер. В отличие от `listen`, обнаруживает только сигналы, отправленные за последний тик. Поддерживает подстановку переменных!",
                "",
                "### worldtime (v1.1)",
                "`worldtime` сохраняет в буфер количество тиков, прошедших с момента создания мира. Если сохранить результат в переменную и сравнивать его позже, можно делать точные таймеры, не зависящие от `clockspeed`.",
                "",
                "## Продвинутое использование",
                "",
                "### Условные переходы",
                "Базовые условия `if/else` — основа большинства программ. Чтобы изменять поведение в зависимости от разных значений, нужно выполнить сравнение, а затем условный переход.",
                "",
                "В этом примере число \"val\" обрабатывается в зависимости от величины: значения 4 и меньше умножаются на 2, а остальные делятся на 2:",
                "",
                "`buffer 4`       <- помещаем `4` в буфер для сравнения",
                "`gtb $val$`      <- \"val\" больше значения в буфере?",
                "`jmpnot else`    <- если нет, переходим к \"else\"",
                "`eval $val$ / 2` <- если да, делим на 2",
                "`save val`       <- ...и сохраняем в \"val\"",
                "`jmp end`        <- переходим к \"end\", чтобы пропустить блок \"else\"",
                "`dest else`      <- else...",
                "`eval $val$ * 2` <- умножаем на 2",
                "`save val`       <- ...и сохраняем в \"val\"",
                "`dest end`       <- независимо от выбранной ветки мы всегда попадём сюда",
                "",
                "### Методы (функции)",
                "Тем, кто знаком с языками высокого уровня, уже знакома эта концепция — переиспользуемые фрагменты кода с набором параметров и необязательным возвращаемым значением. Для этого используются несколько переменных и переходов, чтобы такой код можно было вызывать из любого места:",
                "",
                "В этом примере реализована простая функция линейной интерполяции (lerp).",
                "",
                "`dest lerp`",
                "`eval $a$ + ($b$ - $a$) * $i$`",
                "`save result`",
                "`jmp $return$`",
                "",
                "Эта функция требует переменные \"a\", \"b\" и \"i\" в качестве параметров и сохраняет результат в переменную \"result\". Вызвать её можно так:",
                "",
                "`buffer 4`          <- сначала задаём параметры для функции",
                "`save a`",
                "`buffer 7`",
                "`save b`",
                "`buffer 0.6`",
                "`save i`",
                "`buffer returnhere` <- затем задаём имя точки возврата",
                "`save return`",
                "`jmp lerp`          <- вызываем функцию",
                "`dest returnhere`   <- после завершения функции выполнение вернётся сюда",
                "",
                "В итоге переменная \"result\" будет содержать нужное значение."
        }));
        add("gui.hbm_m.reactor_research.flux", "Поток");
        add("gui.hbm_m.reactor_research.heat", "Нагрев");
        add("gui.hbm_m.reactor_research.control", "Стержни");
        add("gui.hbm_m.reactor_research.info.submerged.0", "Для охлаждения реактор должен");
        add("gui.hbm_m.reactor_research.info.submerged.1", "быть окружён водой по бокам.");
        add("gui.hbm_m.reactor_research.info.submerged.2", "Нейтронный поток передаётся");
        add("gui.hbm_m.reactor_research.info.submerged.3", "соседним реакторам-размножителям.");
        add("gui.hbm_m.reactor_research.info.fuel.0", "В реакторе используется пластинчатое топливо.");
        add("gui.hbm_m.reactor_research.info.fuel.1", "Для запуска реакции нужен источник нейтронов.");

        add("cannery.conveyor", "Конвейеры и логистика");
        add("cannery.conveyor.0.tiers", "4 типа лент: обычная (1 полоса), двойная (2), тройная (3) и скоростная Express (в 3 раза быстрее и дальше сбрасывает предметы).");
        add("cannery.conveyor.1.wand_route", "Клик Отвёрткой поворачивает и изгибает ленту на 90°, а Жезл конвейеров автоматически прокладывает весь маршрут.");
        add("cannery.conveyor.1.wand_upgrade", "Используйте улучшенный Жезл (Express / Double / Triple) для автопрокладки скоростных или многополосных линий.");
        add("cannery.conveyor.2.vertical", "Вертикальная логистика: цепной подъёмник (Lift) поднимает грузы наверх, а жёлоб (Chute) сбрасывает их на нижнюю ленту.");
        add("cannery.conveyor.3.io_splitter", "Выбрасыватель (красная стрелка) забирает предметы из ящиков и машин, Загрузчик (зелёная) — кладёт внутрь. Разделитель поровну делит поток на 2 ветки.");
        add("cannery.conveyor.4.boxer", "Чтобы одиночные предметы не забивали завод, Упаковщик (Boxer) собирает стаки в одну коробку, а Распаковщик (Unboxer) раскрывает её на месте.");
        add("cannery.conveyor.5.sorter", "Сортировщик распределяет предметы по цветным граням (белый список и OreDict), позволяя вести одну общую шину на весь цех.");
        add("cannery.conveyor.sorter_gui.title", "Фильтры граней");

        add("cannery.conveyor_press", "Конвейерный пресс");
        add("cannery.conveyor_press.0", "Конвейерный пресс — это автоматический пресс высотой 3 блока, который встраивается прямо в линию конвейера.");
        add("cannery.conveyor_press.1", "Его средняя часть работает как активная конвейерная лента — предметы проходят насквозь без воронок и загрузчиков.");
        add("cannery.conveyor_press.2", "Нажмите ПКМ любым штампом по прессу, чтобы установить его. Подайте энергию HE к основанию (с любой стороны, кроме низа).");
        add("cannery.conveyor_press.3", "Нажмите ПКМ Отвёрткой, чтобы извлечь установленный штамп.");
        add("cannery.conveyor_press.4", "Одиночные предметы, проходящие через пресс, автоматически штампуются на лету!");
    }
    /** Тексты WIAJ-демок нефтянки (новые, аналога в 1.7.10 нет - в оригинале нефтяных банок не было). */
    private void addCanneryOilTranslations() {
        add("cannery.oil_extraction", "Нефть: поиск и добыча");
        add("cannery.oil_refinery_t1", "НПЗ (Тир 1): основы");
        add("cannery.oil_cracking_t2", "НПЗ (Тир 2): крекинг и кокс");
        add("cannery.oil_endgame_t3", "НПЗ (Тир 3): реформат");
        add("cannery.oil.card.derrick", "Нефтяная вышка (Тир 1)");
        add("cannery.oil.card.derrick.0", "2 000 HE/s");
        add("cannery.oil.card.derrick.1", "Каждые 2.5с: 500 mB нефти");
        add("cannery.oil.card.derrick.2", "+ 100-500 mB газа");
        add("cannery.oil.card.pumpjack", "Станок-качалка (Тир 2)");
        add("cannery.oil.card.pumpjack.0", "4 000 HE/s (x2)");
        add("cannery.oil.card.pumpjack.1", "Скорость x2 | Нефть +50%");
        add("cannery.oil.card.pumpjack.2", "Газ -50% | жила служит дольше");
        add("cannery.oil.card.fracking", "БГП (Тир 3)");
        add("cannery.oil.card.fracking.0", "100 000 HE/s + 10 mB раствора ГРП");
        add("cannery.oil.card.fracking.1", "Обычная жила: 1 000 mB/с");
        add("cannery.oil.card.fracking.2", "Бедроковая нефть: 100 mB/с (БЕСКОНЕЧНО)");
        add("cannery.oil.card.t1_fractions", "Выходы НПЗ");
        add("cannery.oil.card.t1_fractions.0", "Лёгкая нефть (Деш)");
        add("cannery.oil.card.t1_fractions.1", "Попутный газ (Полимеры)");
        add("cannery.oil.card.t1_fractions.2", "Нафта и тяжёлая нефть (топливо)");
        add("cannery.oil.card.t1_fractions.3", "+ Сера (предмет)");
        add("cannery.oil.card.t1_main", "Главное на Тире 1");
        add("cannery.oil.card.t1_main.0", "Лёгкая + смесь деша + Hg = ДЕШ");
        add("cannery.oil.card.t1_main.1", "  (Hg: киноварь / редстоун в центрифуге)");
        add("cannery.oil.card.t1_main.2", "Попутный газ + уголь + флюорит = ПОЛИМЕРЫ");
        add("cannery.oil.card.t2_crack", "Крекинг + пар");
        add("cannery.oil.card.t2_crack.0", "Нефть + 200 mB пара -> крекинг-нефть + газ");
        add("cannery.oil.card.t2_crack.1", "Выход: 2 mB отработанного пара");
        add("cannery.oil.card.t2_crack.2", "Ароматика + попутный газ -> БАКЕЛИТ");
        add("cannery.oil.card.t2_crack.3", "Непредельные + сера -> РЕЗИНА");
        add("cannery.oil.card.t2_priority", "Приоритет потока на развилке");
        add("cannery.oil.card.t2_priority.0", "ЗЕЛЁНЫЙ: цистерна на крафт Деша — ВЫСОКИЙ");
        add("cannery.oil.card.t2_priority.1", "ЖЁЛТЫЙ: колонна на топливо — НИЗКИЙ");
        add("cannery.oil.card.t2_priority.2", "Сначала наполняется цистерна, излишки — на топливо");
        add("cannery.oil.card.t2_coker", "Коксовая установка");
        add("cannery.oil.card.t2_coker.0", "Тяж. нефть / мазут -> коксовая нефть");
        add("cannery.oil.card.t2_coker.1", "-> колонна -> крекированная нефть -> 2-й НПЗ");
        add("cannery.oil.card.t2_coker.2", "Древесное масло -> древесный уголь + коксовый газ");
        add("cannery.oil.card.t3_vac", "Вакуумные фракции");
        add("cannery.oil.card.t3_vac.0", "Вак. лёгкая -> колонна -> керосин + реформ-газ");
        add("cannery.oil.card.t3_vac.1", "Вак. тяжёлая -> кокс -> реформ-топливо (быстро!)");
        add("cannery.oil.card.t3_vac.2", "Альт.: колонна -> крекинг -> реформ-газ");
        add("cannery.oil.ext.0.find", "Мёртвая земля с дыркой 1x1 — карман нефти (в пустынях в 3 раза чаще!). Без дырки — бедроковая нефть. Ищите Детектором нефти (радиус 10 бл.) или Геосканером.");
        add("cannery.oil.ext.0.no_pickaxe", "НЕ ломайте нефтяную породу киркой — выпадет только смола! Для жидкой нефти нужна вышка сверху.");
        add("cannery.oil.ext.1.derrick", "Ставьте вышку над залежью и подайте 2 000 HE/s. Она сама опустит трубу и начнёт качать сырую нефть и природный газ.");
        add("cannery.oil.ext.2.pumpjack", "С первым дешем меняйте вышку на станок-качалку: 4 000 HE/s, скорость x2, +50% нефти, -50% газа и вдвое меньше истощение!");
        add("cannery.oil.ext.3.fracking", "БГП (100 000 HE/s + 10 mB раствора ГРП) бесконечно качает бедроковую нефть! Разъедает грунт на 3-4 блока вниз, туннели глубже целы.");
        add("cannery.oil.t1.0.core", "Тир 1: топка греет бойлер (сырая -> горячая нефть), далее запитанный НПЗ даёт 4 фракции (лёгкая, попутный газ, нафта, тяжёлая) + серу.");
        add("cannery.oil.t1.1.desh_polymer", "Химзаводы: лёгкая + смесь деша + ртуть = ДЕШ. Попутный газ + уголь + флюорит = ПОЛИМЕРЫ.");
        add("cannery.oil.t1.2.self_heat", "Ректификатор (без энергии/тепла) делит нафту -> дизель + мазут. Мазут в жидкостный нагреватель под Бойлером даст самообогрев!");
        add("cannery.oil.t1.3.flare_drain", "Природный газ сжигайте в газовом факеле. Сливная труба — крайний случай, загрязнение вызывает набеги кусак!");
        add("cannery.oil.t2.0.boiler", "Тир 2: замените обычный бойлер на промышленный (не взрывается!) и уберите факел — перерабатывается всё!");
        add("cannery.oil.t2.0.towers", "Стакайте секции ректификационной колонны друг на друга: чем выше колонна, тем быстрее переработка.");
        add("cannery.oil.t2.1.cracking", "Башня крекинга (+200 mB пара, отводит отработанный пар) даёт крекинг-нефть и попутный газ для бакелита и резины.");
        add("cannery.oil.t2.2.priority", "Буферизуйте лёгкую нефть в цистерне для деша, чтобы топливные колонны не оставляли крафт без сырья.");
        add("cannery.oil.t2.3.coker", "Коксер (нужен нагрев снизу!): тяжёлая -> нефтяной кокс + масло коксера -> ректификатор -> крекинг-нефть -> бойлер -> 2-й НПЗ.");
        add("cannery.oil.t3.0.sour_trap", "Вакуумный НПЗ (200k HE/s, 2 компрессора) даёт вак. тяж./лёгкую нефть, реформат и кислый газ (для TATB/серы/H2SO4).");
        add("cannery.oil.t3.0.hydro_ok", "Гидроочиститель (400k HE/s, катализатор + водород 1 PU) очищает нефть, чтобы Вакуумный НПЗ давал газ реформинга вместо кислого!");
        add("cannery.oil.t3.1.vac_fractions", "Вак. лёгкая -> ректификатор (керосин + реформ-газ). Вак. тяжёлая -> коксер с нагревом (кокс + реформат).");
        add("cannery.oil.t3.2.reformer", "Каталитический риформер (400k HE/s, катализатор, 1 входной бак): ставьте 2 подряд (мазут -> нафта -> реформат + H2)!");
        add("cannery.oil.t3.2.summary.0", "Тир 1 (бойлер + НПЗ): лёгкая нефть -> ДЕШ, газ -> ПОЛИМЕРЫ, мазут -> обогрев бойлера.");
        add("cannery.oil.t3.2.summary.1", "Тир 2 (крекинг + кокс): промышленный бойлер, битум -> БАКЕЛИТ, прир. газ -> РЕЗИНА.");
        add("cannery.oil.t3.2.summary.2", "Приоритеты: цистерна + клапаны, чтобы топливо не съедало сырьё для крафта.");
        add("cannery.oil.t3.2.summary.3", "Тир 3 (реформат): гидроочиститель + 2 компрессора -> вакуумный НПЗ, ИЛИ реформер.");
        addWorldImportTranslations();
    }

    private void addWorldImportTranslations() {
        add("gui.hbm_m.world_import.title", "Конвертация мира для NTM Modernized");
        add("gui.hbm_m.world_import.desc", "В мире «%s» обнаружены данные стороннего порта NTM. Для загрузки их нужно преобразовать. Некоторые блоки и предметы могут исчезнуть. Сначала сделайте бэкап. Чтобы вернуть исходный мир, откройте ZIP в backups, переименуйте копию папки мира и поместите её в saves.");
        add("gui.hbm_m.world_import.desc_resume", "Конвертация мира «%s» прервана. Нажмите «Продолжить», чтобы возобновить её с последнего обработанного файла.");
        add("gui.hbm_m.world_import.version_mismatch", "Несовпадение версии Minecraft: мир %s, запущено %s. Сначала сконвертируйте мир на той же версии Minecraft.");
        add("gui.hbm_m.world_import.button_backup", "Сделать бэкап");
        add("gui.hbm_m.world_import.button_backup_working", "Создание бэкапа...");
        add("gui.hbm_m.world_import.button_backup_done", "Бэкап создан ✓ (%s МБ)");
        add("gui.hbm_m.world_import.button_convert", "Сконвертировать");
        add("gui.hbm_m.world_import.button_resume", "Продолжить");
        add("gui.hbm_m.world_import.backup_error", "Ошибка бэкапа: %s");
        add("gui.hbm_m.world_import.no_backup_title", "Продолжить без бэкапа?");
        add("gui.hbm_m.world_import.no_backup_desc", "Вы ещё не создали резервную копию. Продолжить конвертацию без бэкапа?");
        add("gui.hbm_m.world_import.progress_title", "Конвертация мира...");
        add("gui.hbm_m.world_import.phase", "Этап: %s");
        add("gui.hbm_m.world_import.stats", "Регионов: %s/%s | Чанков: %s | Машин: %s | В остатках: %s");
        add("commands.hbm_m.import.status", "Статус конвертации мира: %s (в остатках: %s)");
        add("commands.hbm_m.import.leftovers_empty", "Файл остатков пуст.");
        add("commands.hbm_m.import.leftovers_summary", "Остатки по категориям: %s");
        add("commands.hbm_m.import.leftovers_claimed", "Выдано %s стак(ов) из остатков (осталось записей: %s).");
        add("commands.hbm_m.import.not_a_container", "Целевой блок не является контейнером.");
        add("commands.hbm_m.import.live_done", "Конвертация мира завершена: пересобрано мультиблоков: %s (заблокировано ячеек: %s), спутников перенесено: %s.");
    }
}
//?}
