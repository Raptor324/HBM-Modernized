package com.hbm_m.config.schema;

import com.hbm_m.config.GeneralConfig;
import com.hbm_m.config.ModClothConfig;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Реестр всех конфигурационных полей мода (единый источник правды).
 *
 * <p>Заменяет аннотации Cloth Config ({@code @Category/@Gui/@BoundedDiscrete})
 * и является основой для:
 * <ul>
 *   <li>сериализации (client.json / server.json),</li>
 *   <li>сетевой синхронизации (какие поля шлются S2C и принимаются C2S),</li>
 *   <li>построения GUI (какие виджеты, границы, категории, вкладки),</li>
 *   <li>пометок requiresRestart.</li>
 *   <li>Всегда следить, чтобы имя поля в POJO-классе буква в букву совпадало со строковым ключом при регистрации в ConfigSchema!</li>
 * </ul>
 *
 * <p>Порядок регистрации определяет порядок полей внутри категории; порядок вкладок — {@link #CATEGORY_ORDER}.
 */
public final class ConfigSchema {

    private static final LinkedHashMap<String, ConfigField> FIELDS = new LinkedHashMap<>();
    /** Standardwerte statisch gebundener Felder, festgehalten bei der Registrierung (vor jedem Laden). Muss vor dem static-Block stehen. */
    private static final Map<String, String> STATIC_DEFAULTS = new LinkedHashMap<>();
    private static volatile ModClothConfig defaults;

    /**
     * Порядок вкладок в GUI (общий для обеих сторон; категорий другой стороны в нём просто нет).
     * Порядок регистрации на вкладки больше не влияет — вкладку можно переносить одним перемещением строки здесь.
     */
    private static final List<String> CATEGORY_ORDER = List.of(
            "general", "rendering", "hud", "debug",
            "radiation", "world", "ores", "structures", "mobs", "machines", "rbmk", "weapons", "nukes", "modes",
            "compat");

    static {
        register();
    }

    private ConfigSchema() {}

    // ================================================================
    // Регистрация всех полей ModClothConfig
    // ================================================================

    private static void register() {
        // ════════════════════════════════════════════════════════════════
        // SERVER: общие правила сервера (включая ServerConfig оригинала и compat-мосты)
        // ════════════════════════════════════════════════════════════════
        reg(ConfigField.bool("enableMachineGravity", ConfigSide.SERVER, ApplyMode.LIVE, "general").withComment("Requires large large machines to have a proper foundation, or else they tilt and break. Independent of 528 mode."));
        reg(ConfigField.bool("enableExtendedLogging", ConfigSide.SERVER, ApplyMode.LIVE, "general").withComment("Logs uses of the detonator, nuclear explosions, missile launches, grenades, etc."));
        reg(ConfigField.integer("energyRatioHe", ConfigSide.SERVER, ApplyMode.LIVE, "general", 1, 1_000_000).withComment("HE units per one FE (HE:FE ratio numerator)"));
        reg(ConfigField.integer("energyRatioFe", ConfigSide.SERVER, ApplyMode.LIVE, "general", 1, 1_000_000).withComment("FE units per one HE (HE:FE ratio denominator)"));
        reg(ConfigField.floatNum("mineApDamage", ConfigSide.SERVER, ApplyMode.LIVE, "general", 0F, 100000F).withComment("[Original: MINE_AP_DAMAGE]"));
        reg(ConfigField.floatNum("mineHeDamage", ConfigSide.SERVER, ApplyMode.LIVE, "general", 0F, 100000F).withComment("[Original: MINE_HE_DAMAGE]"));
        reg(ConfigField.floatNum("mineShrapDamage", ConfigSide.SERVER, ApplyMode.LIVE, "general", 0F, 100000F).withComment("[Original: MINE_SHRAP_DAMAGE]"));
        reg(ConfigField.floatNum("mineNukeDamage", ConfigSide.SERVER, ApplyMode.LIVE, "general", 0F, 100000F).withComment("[Original: MINE_NUKE_DAMAGE]"));
        reg(ConfigField.floatNum("mineNavalDamage", ConfigSide.SERVER, ApplyMode.LIVE, "general", 0F, 100000F).withComment("[Original: MINE_NAVAL_DAMAGE]"));
        reg(ConfigField.bool("crateOpenHeld", ConfigSide.SERVER, ApplyMode.LIVE, "general").withComment("[Original: CRATE_OPEN_HELD]"));
        reg(ConfigField.bool("crateKeepContents", ConfigSide.SERVER, ApplyMode.LIVE, "general").withComment("[Original: CRATE_KEEP_CONTENTS]"));
        reg(ConfigField.integer("itemHazardDropTickrate", ConfigSide.SERVER, ApplyMode.LIVE, "general", 1, Integer.MAX_VALUE).withComment("[Original: ITEM_HAZARD_DROP_TICKRATE]"));
        reg(ConfigField.bool("enableMKU", ConfigSide.SERVER, ApplyMode.LIVE, "general").withComment("[Original: ENABLE_MKU]"));
        reg(ConfigField.integer("autocalMaxClock", ConfigSide.SERVER, ApplyMode.LIVE, "general", 1, Integer.MAX_VALUE).withComment("[Original: AUTOCAL_MAX_CLOCK]"));
        reg(ConfigField.integer("potionSickness", ConfigSide.SERVER, ApplyMode.LIVE, "general", 0, 2).withComment("0 = OFF, 1 = NORMAL, 2 = TERRARIA (duration x12) [Original: 8.S0_potionSickness]"));
        reg(ConfigField.integer("polaroidOverride", ConfigSide.SERVER, ApplyMode.LIVE, "general", 0, 18).withComment("1-18 forces the polaroid number, 0 = random [Original: generalOverride]"));
        reg(ConfigField.bool("taczBridge", ConfigSide.SERVER, ApplyMode.LIVE, "general")
                .visibleWhen(com.hbm_m.compat.tacz.TaczBridgeCompat::isLoaded)
                .withComment("Runtime master switch for the hbm_tacz addon (TACZ weapon bridge). "
                        + "Off = vanilla SEDNA rendering/physics; TACZ modules on weapons are stashed and restored on re-enable. "
                        + "Only shown in the GUI when hbm_tacz is in the modlist."));

        // ════════════════════════════════════════════════════════════════
        // CLIENT: клиентские общие
        // ════════════════════════════════════════════════════════════════
        reg(ConfigField.bool("renderRebarSimple", ConfigSide.CLIENT, ApplyMode.LIVE, "general").withComment("Renders rebar with only three bars (needs a resource reload)"));
        reg(ConfigField.bool("renderReeds", ConfigSide.CLIENT, ApplyMode.LIVE, "general").withComment("Renders reeds all the way down to the ground (needs a chunk reload)"));
        reg(ConfigField.bool("gunAnimsLegacy", ConfigSide.CLIENT, ApplyMode.LIVE, "general").withComment("Uses the legacy gun animations"));
        reg(ConfigField.bool("gunModelFov", ConfigSide.CLIENT, ApplyMode.LIVE, "general").withComment("Gun models use the FOV setting instead of a fixed 70"));
        reg(ConfigField.bool("gunVisualRecoil", ConfigSide.CLIENT, ApplyMode.LIVE, "general").withComment("Guns shake the camera when fired"));
        reg(ConfigField.bool("gunCrazyRecoil", ConfigSide.CLIENT, ApplyMode.LIVE, "general").withComment("Crazy recoil: multiplies the recoil of every gun by 10"));
        reg(ConfigField.floatNum("gunAnimationSpeed", ConfigSide.CLIENT, ApplyMode.LIVE, "general", 0.01F, 10F).withComment("Multiplier for gun animation speed"));
        reg(ConfigField.integer("renderRebarLimit", ConfigSide.CLIENT, ApplyMode.LIVE, "general", 0, 100000).withComment("How many rebar blocks may render their concrete fill per frame"));
        reg(ConfigField.bool("enableMOTD", ConfigSide.CLIENT, ApplyMode.LIVE, "general"));
        reg(ConfigField.bool("enableTips", ConfigSide.CLIENT, ApplyMode.LIVE, "general").withComment("Tip of the day on the world loading screen (fetched from the mod's GitHub)"));

        // ════════════════════════════════════════════════════════════════
        // SERVER: радиация: чанк-поле, игрок, эффекты мира, опасности, загрязнение
        // ════════════════════════════════════════════════════════════════
        reg(ConfigField.bool("enableRadiation", ConfigSide.SERVER, ApplyMode.LIVE, "radiation").withComment("Enables / disables global radiation system"));
        reg(ConfigField.bool("enableChunkRads", ConfigSide.SERVER, ApplyMode.LIVE, "radiation"));
        // Wird nur beim Serverstart gelesen (RadiationSystemSelector) -> Welt neu laden.
        reg(ConfigField.enumField("radiationSystem", ConfigSide.SERVER, ApplyMode.REQUIRES_RESTART, "radiation"));
        reg(ConfigField.bool("enableRadFogEffect", ConfigSide.SERVER, ApplyMode.LIVE, "radiation"));
        reg(ConfigField.bool("worldRadEffects", ConfigSide.SERVER, ApplyMode.LIVE, "radiation"));
        // Legacy RadiationConfig/MobConfig поля: читались кодом, но не были
        // зарегистрированы — никогда не попадали в JSON (навсегда дефолт,
        // тот же класс бага, что RBMK-диалсы).
        reg(ConfigField.bool("enablePollution", ConfigSide.SERVER, ApplyMode.LIVE, "radiation").withComment("Enables/disables the pollution grid"));
        reg(ConfigField.floatNum("pollutionMult", ConfigSide.SERVER, ApplyMode.LIVE, "radiation", 0F, 10_000F));
        reg(ConfigField.floatNum("buffMobThreshold", ConfigSide.SERVER, ApplyMode.LIVE, "radiation", 0F, 10_000F));
        reg(ConfigField.bool("enablePoison", ConfigSide.SERVER, ApplyMode.LIVE, "radiation"));
        reg(ConfigField.bool("enableLeadPoisoning", ConfigSide.SERVER, ApplyMode.LIVE, "radiation"));
        reg(ConfigField.bool("enableLeadFromBlocks", ConfigSide.SERVER, ApplyMode.LIVE, "radiation"));
        reg(ConfigField.bool("enableCraterBiomes", ConfigSide.SERVER, ApplyMode.LIVE, "radiation").withComment("Enables the biome change caused by nuclear explosions"));
        reg(ConfigField.floatNum("craterBiomeInnerRad", ConfigSide.SERVER, ApplyMode.LIVE, "radiation", 0F, 10_000F));
        reg(ConfigField.floatNum("craterBiomeRad", ConfigSide.SERVER, ApplyMode.LIVE, "radiation", 0F, 10_000F));
        reg(ConfigField.floatNum("craterBiomeOuterRad", ConfigSide.SERVER, ApplyMode.LIVE, "radiation", 0F, 10_000F));
        reg(ConfigField.floatNum("craterBiomeWaterMult", ConfigSide.SERVER, ApplyMode.LIVE, "radiation", 0F, 100F));
        reg(ConfigField.floatNum("maxPlayerRad", ConfigSide.SERVER, ApplyMode.LIVE, "radiation", 1F, 100_000F));
        reg(ConfigField.floatNum("radDecay", ConfigSide.SERVER, ApplyMode.LIVE, "radiation", 0F, 1_000F));
        // maxRad захватывается в static final (см. ChunkRadiationHandlerSimple / ChunkRadiation) → REQUIRES_RESTART
        reg(ConfigField.floatNum("maxRad", ConfigSide.SERVER, ApplyMode.REQUIRES_RESTART, "radiation", 1F, 10_000_000F));
        reg(ConfigField.floatNum("radRandomizationFactor", ConfigSide.SERVER, ApplyMode.LIVE, "radiation", 0F, 1F));
        reg(ConfigField.floatNum("netherAmbientRad", ConfigSide.SERVER, ApplyMode.LIVE, "radiation", 0F, 1_000F));
        reg(ConfigField.floatNum("basaltDeltasRadMult", ConfigSide.SERVER, ApplyMode.LIVE, "radiation", 0F, 1_000F));

        // ════════════════════════════════════════════════════════════════
        // SERVER: мир: метеоры, катаклизм, вирусы, капсула, минные поля
        // ════════════════════════════════════════════════════════════════
        reg(ConfigField.bool("enableCataclysm", ConfigSide.SERVER, ApplyMode.LIVE, "world").withComment("Causes satellites to fall whenever a mob dies"));
        reg(ConfigField.bool("enableVirus", ConfigSide.SERVER, ApplyMode.LIVE, "world").withComment("Allows virus blocks to spread"));
        reg(ConfigField.integer("capsuleStructure", ConfigSide.SERVER, ApplyMode.LIVE, "world", 0, Integer.MAX_VALUE).withComment("Spawn landing capsule on every nTH chunk"));
        reg(ConfigField.bool("enableMeteorStrikes", ConfigSide.SERVER, ApplyMode.LIVE, "world").withComment("Toggles the spawning of meteors"));
        reg(ConfigField.bool("enableMycelium", ConfigSide.SERVER, ApplyMode.LIVE, "world").withComment("Allows glowing mycelium to spread"));
        reg(ConfigField.bool("cleanupDeadDirt", ConfigSide.SERVER, ApplyMode.LIVE, "world").withComment("Whether dead grass and mycelium should decay into dirt"));
        reg(ConfigField.bool("enableMeteorShowers", ConfigSide.SERVER, ApplyMode.LIVE, "world").withComment("Toggles meteor showers, which start with a 1% chance for every spawned meteor"));
        reg(ConfigField.bool("enableMeteorTails", ConfigSide.SERVER, ApplyMode.LIVE, "world").withComment("Toggles the particle effect created by falling meteors"));
        reg(ConfigField.bool("enableSpecialMeteors", ConfigSide.SERVER, ApplyMode.LIVE, "world").withComment("Toggles rare, special meteor types with different impact effects"));
        reg(ConfigField.integer("meteorStrikeChance", ConfigSide.SERVER, ApplyMode.LIVE, "world", 1, Integer.MAX_VALUE).withComment("The probability of a meteor spawning (an average of once every nTH ticks)"));
        reg(ConfigField.integer("meteorShowerChance", ConfigSide.SERVER, ApplyMode.LIVE, "world", 1, Integer.MAX_VALUE).withComment("The probability of a meteor spawning during meteor shower (an average of once every nTH ticks)"));
        reg(ConfigField.integer("meteorShowerDuration", ConfigSide.SERVER, ApplyMode.LIVE, "world", 0, Integer.MAX_VALUE).withComment("Max duration of meteor shower in ticks"));
        reg(ConfigField.bool("taintTrails", ConfigSide.SERVER, ApplyMode.LIVE, "world"));

        // ════════════════════════════════════════════════════════════════
        // SERVER: мобы: маскмен, элементали, рейды FBI, глифиды
        // ════════════════════════════════════════════════════════════════
        reg(ConfigField.bool("enableMaskman", ConfigSide.SERVER, ApplyMode.LIVE, "mobs").withComment("Whether mask man should spawn"));
        reg(ConfigField.integer("maskmanDelay", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 1, Integer.MAX_VALUE).withComment("How many world seconds need to pass for mask man to spawn, if the requirements are met"));
        reg(ConfigField.integer("maskmanMinRad", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 0, Integer.MAX_VALUE).withComment("The amount of radiation needed for mask man to spawn"));
        reg(ConfigField.bool("maskmanUnderground", ConfigSide.SERVER, ApplyMode.LIVE, "mobs").withComment("Whether players need to be underground for mask man to spawn"));
        reg(ConfigField.bool("enableElementals", ConfigSide.SERVER, ApplyMode.LIVE, "mobs").withComment("Whether there should be radiation elementals"));
        reg(ConfigField.integer("elementalDelay", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 1, Integer.MAX_VALUE).withComment("How many world ticks need to pass for a check to be performed"));
        reg(ConfigField.integer("elementalChance", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 1, Integer.MAX_VALUE).withComment("1:x chance to spawn elementals, must be at least 1"));
        reg(ConfigField.integer("elementalAmount", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 0, 1000).withComment("How many elementals are spawned each raid"));
        reg(ConfigField.bool("enableRaids", ConfigSide.SERVER, ApplyMode.LIVE, "mobs").withComment("Whether there should be FBI raids"));
        reg(ConfigField.integer("raidDelay", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 1, Integer.MAX_VALUE).withComment("How many world ticks need to pass for a check to be performed"));
        reg(ConfigField.integer("raidChance", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 1, Integer.MAX_VALUE).withComment("1:x chance to spawn a raid, must be at least 1"));
        reg(ConfigField.integer("raidAmount", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 0, 1000).withComment("How many FBI agents are spawned each raid"));
        reg(ConfigField.integer("raidAttackDelay", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 1, Integer.MAX_VALUE).withComment("Time between individual attempts to break machines"));
        reg(ConfigField.integer("raidAttackReach", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 0, 100).withComment("How far away machines can be broken"));
        reg(ConfigField.integer("raidAttackDistance", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 0, 1000).withComment("How far away agents will spawn from the targeted player"));
        reg(ConfigField.integer("raidDrones", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 0, 1000).withComment("How many quadcopter drones are spawned each raid"));
        reg(ConfigField.bool("enableHives", ConfigSide.SERVER, ApplyMode.LIVE, "mobs").withComment("Whether glyphid hives should spawn"));
        reg(ConfigField.integer("hiveSpawn", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 1, Integer.MAX_VALUE).withComment("The average amount of chunks per hive"));
        reg(ConfigField.bool("enableBomberShortMode", ConfigSide.SERVER, ApplyMode.LIVE, "mobs").withComment("Has bomber planes spawn in closer to the target for use with smaller render distances"));
        reg(ConfigField.floatNum("scoutThreshold", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 0F, 100000F).withComment("Minimum amount of soot for scouts to spawn"));
        reg(ConfigField.floatNum("spawnMax", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 0F, 100000F).withComment("Maximum amount of glyphids being able to exist at once through natural spawning"));
        reg(ConfigField.floatNum("targetingThreshold", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 0F, 100000F).withComment("Minimum amount of soot required for glyphids' extended targeting range to activate"));
        reg(ConfigField.integer("scoutSwarmSpawnChance", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 1, Integer.MAX_VALUE).withComment("How likely are scouts to spawn in swarms, 1 in x chance format"));
        reg(ConfigField.integer("largeHiveChance", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 1, Integer.MAX_VALUE).withComment("The chance for a large hive to spawn, formula: 1/x"));
        reg(ConfigField.bool("waypointDebug", ConfigSide.SERVER, ApplyMode.LIVE, "mobs").withComment("Allows glyphid waypoints to be seen, mainly used for debugging, also useful as an aid against them"));
        reg(ConfigField.integer("baseSwarmSize", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 0, 1000).withComment("The basic, soot-less swarm size"));
        reg(ConfigField.floatNum("swarmScalingMult", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 0F, 1000F).withComment("By how much should swarm size scale by per soot amount determined below"));
        reg(ConfigField.integer("sootStep", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 1, Integer.MAX_VALUE).withComment("The soot amount the above multiplier applies to the swarm size"));
        reg(ConfigField.integer("swarmCooldown", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 1, Integer.MAX_VALUE).withComment("How often do glyphid swarms spawn, in seconds"));
        reg(ConfigField.bool("rampantMode", ConfigSide.SERVER, ApplyMode.LIVE, "mobs").withComment("The main rampant mode toggle, enables all other features associated with it"));
        reg(ConfigField.bool("rampantNaturalScoutSpawn", ConfigSide.SERVER, ApplyMode.LIVE, "mobs").withComment("Whether scouts should spawn natually in highly polluted chunks"));
        reg(ConfigField.floatNum("rampantScoutSpawnThresh", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 0F, 100000F).withComment("How much soot is needed for scouts to naturally spawn"));
        reg(ConfigField.integer("rampantScoutSpawnChance", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 1, Integer.MAX_VALUE).withComment("How often scouts naturally spawn per mob population, 1/x format, the bigger the number, the more uncommon the scouts"));
        reg(ConfigField.bool("rampantExtendedTargetting", ConfigSide.SERVER, ApplyMode.LIVE, "mobs").withComment("Whether Glyphids should have the extended targetting always enabled"));
        reg(ConfigField.bool("rampantDig", ConfigSide.SERVER, ApplyMode.LIVE, "mobs").withComment("Whether Glyphids should be able to dig to waypoints"));
        reg(ConfigField.bool("rampantGlyphidGuidance", ConfigSide.SERVER, ApplyMode.LIVE, "mobs").withComment("Whether Glyphids should always expand toward a player's spawnpoint"));
        reg(ConfigField.floatNum("rampantSmokeStackOverride", ConfigSide.SERVER, ApplyMode.LIVE, "mobs", 0F, 10F).withComment("How much should the smokestack multiply soot by when on rampant mode"));
        reg(ConfigField.bool("enableMobWeapons", ConfigSide.SERVER, ApplyMode.LIVE, "mobs").withComment("Whether skeletons should have bows replaced with guns when spawning at higher soot levels"));
        reg(ConfigField.builder("mobWeaponSootReduction", ConfigField.FieldType.DOUBLE).side(ConfigSide.SERVER).applyMode(ApplyMode.LIVE).category("mobs").range(-100000D, 100000D).build().withComment("Reduces the amount of soot needed for skeleton guns to appear"));

        // ════════════════════════════════════════════════════════════════
        // SERVER: машины
        // ════════════════════════════════════════════════════════════════
        reg(ConfigField.longNested("frackingTower.maxPower", ConfigSide.SERVER, ApplyMode.REQUIRES_RESTART, "machines", "frackingTower", 0L, 100_000_000_000L));
        reg(ConfigField.longNested("frackingTower.consumption", ConfigSide.SERVER, ApplyMode.REQUIRES_RESTART, "machines", "frackingTower", 0L, 100_000_000L));
        reg(ConfigField.intNested("frackingTower.solutionRequired", ConfigSide.SERVER, ApplyMode.REQUIRES_RESTART, "machines", "frackingTower", 1, 10_000));
        reg(ConfigField.intNested("frackingTower.delay", ConfigSide.SERVER, ApplyMode.REQUIRES_RESTART, "machines", "frackingTower", 1, 1_200));
        reg(ConfigField.intNested("frackingTower.oilPerDeposit", ConfigSide.SERVER, ApplyMode.REQUIRES_RESTART, "machines", "frackingTower", 1, 64_000));
        reg(ConfigField.intNested("frackingTower.gasPerDepositMin", ConfigSide.SERVER, ApplyMode.REQUIRES_RESTART, "machines", "frackingTower", 1, 64_000));
        reg(ConfigField.intNested("frackingTower.gasPerDepositMax", ConfigSide.SERVER, ApplyMode.REQUIRES_RESTART, "machines", "frackingTower", 1, 64_000));
        reg(ConfigField.doubleNested("frackingTower.drainChance", ConfigSide.SERVER, ApplyMode.REQUIRES_RESTART, "machines", "frackingTower", 0D, 1D));
        reg(ConfigField.intNested("frackingTower.oilPerBedrockDeposit", ConfigSide.SERVER, ApplyMode.REQUIRES_RESTART, "machines", "frackingTower", 1, 64_000));
        reg(ConfigField.intNested("frackingTower.gasPerBedrockDepositMin", ConfigSide.SERVER, ApplyMode.REQUIRES_RESTART, "machines", "frackingTower", 1, 64_000));
        reg(ConfigField.intNested("frackingTower.gasPerBedrockDepositMax", ConfigSide.SERVER, ApplyMode.REQUIRES_RESTART, "machines", "frackingTower", 1, 64_000));
        reg(ConfigField.intNested("frackingTower.destructionRange", ConfigSide.SERVER, ApplyMode.REQUIRES_RESTART, "machines", "frackingTower", 1, 256));

        // ════════════════════════════════════════════════════════════════
        // SERVER: RBMK
        // ════════════════════════════════════════════════════════════════
        // These were missing from the schema entirely. HbmConfigStore writes and reads the JSON
        // through ConfigSchema.snapshotForJson / applyAll, so an unregistered field never reaches
        // the file at all: the fifteen RBMK dials were permanently pinned to their defaults and the
        // reactor could not be tuned. Bounds follow RBMKDials, which clamps the same ranges.
        reg(ConfigField.doubleNested("rbmkDials.passiveCooling", ConfigSide.SERVER, ApplyMode.LIVE, "rbmk", "rbmkDials", 0D, 1_000D));
        reg(ConfigField.doubleNested("rbmkDials.passiveCoolingInner", ConfigSide.SERVER, ApplyMode.LIVE, "rbmk", "rbmkDials", 0D, 1_000D));
        reg(ConfigField.doubleNested("rbmkDials.columnHeatFlow", ConfigSide.SERVER, ApplyMode.LIVE, "rbmk", "rbmkDials", 0D, 1D));
        reg(ConfigField.doubleNested("rbmkDials.fuelDiffusionMod", ConfigSide.SERVER, ApplyMode.LIVE, "rbmk", "rbmkDials", 0D, 100D));
        reg(ConfigField.doubleNested("rbmkDials.heatProvision", ConfigSide.SERVER, ApplyMode.LIVE, "rbmk", "rbmkDials", 0D, 100D));
        reg(ConfigField.doubleNested("rbmkDials.boilerHeatConsumption", ConfigSide.SERVER, ApplyMode.LIVE, "rbmk", "rbmkDials", 0D, 100D));
        reg(ConfigField.doubleNested("rbmkDials.controlSpeedMod", ConfigSide.SERVER, ApplyMode.LIVE, "rbmk", "rbmkDials", 0D, 100D));
        reg(ConfigField.doubleNested("rbmkDials.reactivityMod", ConfigSide.SERVER, ApplyMode.LIVE, "rbmk", "rbmkDials", 0D, 100D));
        reg(ConfigField.doubleNested("rbmkDials.outgasserMod", ConfigSide.SERVER, ApplyMode.LIVE, "rbmk", "rbmkDials", 0D, 100D));
        reg(ConfigField.doubleNested("rbmkDials.surgeMod", ConfigSide.SERVER, ApplyMode.LIVE, "rbmk", "rbmkDials", 0D, 100D));
        reg(ConfigField.doubleNested("rbmkDials.reasimBoilerSpeed", ConfigSide.SERVER, ApplyMode.LIVE, "rbmk", "rbmkDials", 0D, 1D));
        reg(ConfigField.doubleNested("rbmkDials.moderatorEfficiency", ConfigSide.SERVER, ApplyMode.LIVE, "rbmk", "rbmkDials", 0D, 1D));
        reg(ConfigField.doubleNested("rbmkDials.absorberEfficiency", ConfigSide.SERVER, ApplyMode.LIVE, "rbmk", "rbmkDials", 0D, 1D));
        reg(ConfigField.doubleNested("rbmkDials.reflectorEfficiency", ConfigSide.SERVER, ApplyMode.LIVE, "rbmk", "rbmkDials", 0D, 1D));
        reg(ConfigField.doubleNested("rbmkDials.absorberHeatConversion", ConfigSide.SERVER, ApplyMode.LIVE, "rbmk", "rbmkDials", 0D, 1D));

        // ════════════════════════════════════════════════════════════════
        // SERVER: оружие и инструменты
        // ════════════════════════════════════════════════════════════════
        reg(ConfigField.bool("enableGuns", ConfigSide.SERVER, ApplyMode.LIVE, "weapons").withComment("Prevents new system guns to be fired"));
        reg(ConfigField.bool("dropSingularity", ConfigSide.SERVER, ApplyMode.LIVE, "weapons"));
        reg(ConfigField.bool("dropCell", ConfigSide.SERVER, ApplyMode.LIVE, "weapons"));
        // ToolConfig (11.xx), Lesestellen IToolAreaAbility / IToolHarvestAbility
        reg(ConfigField.integer("toolRecursionDepth", ConfigSide.SERVER, ApplyMode.LIVE, "weapons", 0, Integer.MAX_VALUE).withComment("Limits veinminer's recursive function. Usually not an issue, unless you're using bukkit which is especially sensitive for some reason. [Original: 11.00_recursionDepth]"));
        reg(ConfigField.bool("toolRecursiveStone", ConfigSide.SERVER, ApplyMode.LIVE, "weapons").withComment("Determines whether veinminer can break stone [Original: 11.01_recursionStone]"));
        reg(ConfigField.bool("toolRecursiveNetherrack", ConfigSide.SERVER, ApplyMode.LIVE, "weapons").withComment("Determines whether veinminer can break netherrack [Original: 11.02_recursionNetherrack]"));
        reg(ConfigField.bool("toolAbilityHammer", ConfigSide.SERVER, ApplyMode.LIVE, "weapons").withComment("Allows AoE ability [Original: 11.03_hammerAbility]"));
        reg(ConfigField.bool("toolAbilityVein", ConfigSide.SERVER, ApplyMode.LIVE, "weapons").withComment("Allows veinminer ability [Original: 11.04_abilityVein]"));
        reg(ConfigField.bool("toolAbilityLuck", ConfigSide.SERVER, ApplyMode.LIVE, "weapons").withComment("Allow luck (fortune) ability [Original: 11.05_abilityLuck]"));
        reg(ConfigField.bool("toolAbilitySilk", ConfigSide.SERVER, ApplyMode.LIVE, "weapons").withComment("Allow silk touch ability [Original: 11.06_abilitySilk]"));
        reg(ConfigField.bool("toolAbilityFurnace", ConfigSide.SERVER, ApplyMode.LIVE, "weapons").withComment("Allow auto-smelter ability [Original: 11.07_abilityFurnace]"));
        reg(ConfigField.bool("toolAbilityShredder", ConfigSide.SERVER, ApplyMode.LIVE, "weapons").withComment("Allow auto-shredder ability [Original: 11.08_abilityShredder]"));
        reg(ConfigField.bool("toolAbilityCentrifuge", ConfigSide.SERVER, ApplyMode.LIVE, "weapons").withComment("Allow auto-centrifuge ability [Original: 11.09_abilityCentrifuge]"));
        reg(ConfigField.bool("toolAbilityCrystallizer", ConfigSide.SERVER, ApplyMode.LIVE, "weapons").withComment("Allow auto-crystallizer ability [Original: 11.10_abilityCrystallizer]"));
        reg(ConfigField.bool("toolAbilityMercury", ConfigSide.SERVER, ApplyMode.LIVE, "weapons").withComment("Allow mercury touch ability (digging redstone gives mercury) [Original: 11.11_abilityMercury]"));
        reg(ConfigField.bool("toolAbilityExplosion", ConfigSide.SERVER, ApplyMode.LIVE, "weapons").withComment("Allow explosion ability [Original: 11.12_abilityExplosion]"));
        reg(ConfigField.bool("dropCrys", ConfigSide.SERVER, ApplyMode.LIVE, "weapons").withComment("Whether xen crystals should move blocks when dropped [Original: 10.04_dropCrys]"));
        reg(ConfigField.bool("dropDead", ConfigSide.SERVER, ApplyMode.LIVE, "weapons").withComment("Whether dead man's explosives should explode when dropped [Original: 10.05_dropDead]"));

        // ════════════════════════════════════════════════════════════════
        // SERVER: ядерные заряды, движок взрывов, трассировка ракет
        // ════════════════════════════════════════════════════════════════
        reg(ConfigField.bool("disableNukeGriefing", ConfigSide.SERVER, ApplyMode.LIVE, "nukes")
                .withComment("Disables terrain destruction and modification from nuclear explosions (no craters, fallout, fire, or crater biomes). Entity damage, radiation, sounds, and visuals still occur."));
        reg(ConfigField.integer("gadgetRadius", ConfigSide.SERVER, ApplyMode.LIVE, "nukes", 10, 1500));
        reg(ConfigField.integer("boyRadius", ConfigSide.SERVER, ApplyMode.LIVE, "nukes", 10, 1500));
        reg(ConfigField.integer("manRadius", ConfigSide.SERVER, ApplyMode.LIVE, "nukes", 10, 1500));
        reg(ConfigField.integer("mikeRadius", ConfigSide.SERVER, ApplyMode.LIVE, "nukes", 10, 1500));
        reg(ConfigField.integer("tsarRadius", ConfigSide.SERVER, ApplyMode.LIVE, "nukes", 10, 1500));
        reg(ConfigField.integer("prototypeRadius", ConfigSide.SERVER, ApplyMode.LIVE, "nukes", 10, 1500));
        reg(ConfigField.integer("fleijaRadius", ConfigSide.SERVER, ApplyMode.LIVE, "nukes", 10, 1500));
        reg(ConfigField.integer("soliniumRadius", ConfigSide.SERVER, ApplyMode.LIVE, "nukes", 10, 1500));
        reg(ConfigField.integer("n2Radius", ConfigSide.SERVER, ApplyMode.LIVE, "nukes", 10, 1500));
        reg(ConfigField.integer("missileRadius", ConfigSide.SERVER, ApplyMode.LIVE, "nukes", 10, 1500));
        reg(ConfigField.integer("fatmanRadius", ConfigSide.SERVER, ApplyMode.LIVE, "nukes", 10, 1500));
        reg(ConfigField.integer("aSchrabRadius", ConfigSide.SERVER, ApplyMode.LIVE, "nukes", 10, 1500));
        reg(ConfigField.integer("mk5TickTimeMs", ConfigSide.SERVER, ApplyMode.LIVE, "nukes", 0, 1000));
        reg(ConfigField.integer("blastSpeed", ConfigSide.SERVER, ApplyMode.LIVE, "nukes", 1, 8192));
        reg(ConfigField.integer("falloutRangePercent", ConfigSide.SERVER, ApplyMode.LIVE, "nukes", 0, 500));
        reg(ConfigField.integer("falloutDelay", ConfigSide.SERVER, ApplyMode.LIVE, "nukes", 0, 100));
        reg(ConfigField.bool("enableChunkLoading", ConfigSide.SERVER, ApplyMode.LIVE, "nukes"));
        // resetOnUpgrade: принудительный переход всех пользователей на Threaded DDA
        // (дефолт 1); кастомные 0/2 сбрасываются один раз при смене версии мода.
        reg(ConfigField.integer("explosionAlgorithm", ConfigSide.SERVER, ApplyMode.LIVE, "nukes", 0, 2)
                .withComment("Crater generator: 0 = Legacy (loaded chunks only), 1 = Threaded DDA, 2 = Threaded DDA + damage accumulation")
                .resetOnUpgrade());
        reg(ConfigField.integer("limitExplosionLifespan", ConfigSide.SERVER, ApplyMode.LIVE, "nukes", 0, 3600));
        reg(ConfigField.integer("blastChunksInFlight", ConfigSide.SERVER, ApplyMode.LIVE, "nukes", 0, 65536));
        reg(ConfigField.integer("bombMaxThreads", ConfigSide.SERVER, ApplyMode.LIVE, "nukes", -16, 256));
        // Retain the JSON key while MK5 deliberately restarts after loading.
        reg(ConfigField.bool("enableNukeNBTSaving", ConfigSide.SERVER, ApplyMode.LIVE, "nukes").visibleWhen(() -> false));
        reg(ConfigField.bool("enableMissileNetworkTrack", ConfigSide.SERVER, ApplyMode.LIVE, "nukes"));
        reg(ConfigField.integer("missileTrackMaxRangeBlocks", ConfigSide.SERVER, ApplyMode.LIVE, "nukes", 0, 500_000));
        reg(ConfigField.integer("missileTrackInterval", ConfigSide.SERVER, ApplyMode.LIVE, "nukes", 1, 20));

        // ════════════════════════════════════════════════════════════════
        // SERVER: режимы 528 / LBSM / expensive
        // ════════════════════════════════════════════════════════════════
        reg(ConfigField.bool("enable528ColtanDeposit", ConfigSide.SERVER, ApplyMode.LIVE, "modes").withComment("Enables the coltan deposit. A large amount of coltan will spawn around a single random location in the world."));
        reg(ConfigField.bool("enable528MachineGravity", ConfigSide.SERVER, ApplyMode.LIVE, "modes").withComment("Requires most large machines to have a proper foundation, or else they tilt and break."));
        reg(ConfigField.bool("enable528ColtanSpawn", ConfigSide.SERVER, ApplyMode.LIVE, "modes").withComment("Enables coltan ore as a random spawn in the world. Unlike the deposit option, coltan will not just spawn in one central location."));
        reg(ConfigField.integer("coltanRate", ConfigSide.SERVER, ApplyMode.LIVE, "modes", 0, Integer.MAX_VALUE).withComment("Determines how many coltan ore veins are to be expected in a chunk. These values do not affect the frequency in deposits, and only apply if random coltan spawning is enabled."));
        // NEXT ContentConfig mode_528.enabled (ConfigSchema.ENABLE_528) → BalanceConfig.enable528;
        // зеркалируется в GeneralConfig.enable528 (см. applyAll → GeneralConfig.syncFrom).
        reg(ConfigField.bool("enable528", ConfigSide.SERVER, ApplyMode.LIVE, "modes").withComment("The central toggle for 528 mode, required TRUE for most subsequent toggles to work."));
        // GeneralConfig / WeaponConfig
        reg(ConfigField.bool("enable528NetherBurn", ConfigSide.SERVER, ApplyMode.LIVE, "modes").withComment("Whether players burn in the nether [Original: X528_enable528NetherBurn]"));
        reg(ConfigField.bool("enable528ExplosiveEnergistics", ConfigSide.SERVER, ApplyMode.LIVE, "modes").withComment("Whether right-clicking AE2 blocks causes an explosion [Original: X528_enable528ExplosiveEnergistics]"));

        // ════════════════════════════════════════════════════════════════
        // CLIENT: рендеринг
        // ════════════════════════════════════════════════════════════════
        reg(ConfigField.integer("modelUpdateDistance", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering", 0, 20));
        reg(ConfigField.integer("modelStaticRenderDistance", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering", 1, 20));
        reg(ConfigField.enumField("occlusionCullingMode", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering"));
        // Инстансинг/MDI/GPU-bone skinning всегда включены; forceVanillaImmediatePath — резервный
        // ручной перевод всех OBJ-станков на ванильный immediate-путь (putBulkData).
        reg(ConfigField.bool("forceVanillaImmediatePath", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering"));
        reg(ConfigField.bool("mdiCleanFrameReuse", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering"));
        reg(ConfigField.bool("nucleusRenderDirtySkip", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering"));
        // Размер буферов инстансинга фиксируется при создании рендерера → reload ресурсов
        reg(ConfigField.integer("maxInstancedInstancesPerPart", ConfigSide.CLIENT, ApplyMode.REQUIRES_RESOURCE_RELOAD, "rendering", 256, 16384));
        // Пайплайн Nucleus: бывшие JVM-флаги -Dhbm.* как пользовательские тумблеры
        // (конфиг — первоисточник; флаг остаётся аварийным оверрайдом).
        reg(ConfigField.bool("nucleusAnimCache", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering"));
        reg(ConfigField.bool("nucleusParametricAnim", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering"));
        reg(ConfigField.bool("nucleusDitherFade", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering"));
        reg(ConfigField.bool("nucleusShadowInstancing", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering"));
        reg(ConfigField.bool("nucleusDoorSkinSharing", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering"));
        // Скрытие частей дверей при открывании (be-aware doesRender: BlastDoorDecl/MachineDoorRenderer.applyDoorPartTransform).
        reg(ConfigField.bool("doorPartCulling", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering"));
        reg(ConfigField.bool("nucleusDispatcherBypass", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering"));
        reg(ConfigField.bool("nucleusGpuBake", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering"));
        reg(ConfigField.bool("nucleusBakeHiZ", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering"));
        reg(ConfigField.bool("nucleusGpuScatter", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering"));
        reg(ConfigField.integer("nucleusGpuCullMinInstances", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering", 0, 1_000_000));
        reg(ConfigField.integer("nucleusGpuScatterMinSpans", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering", 2, 512));
        // 0 отключает bake-кэш; эффективный бюджет клэмпится в 16..1024 МБ (NucleusGpuBaker)
        reg(ConfigField.integer("nucleusBakeCacheMB", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering", 0, 1024));
        reg(ConfigField.integer("vatsRenderDistanceChunks", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering", 1, 32));
        // внутри вкладки «rendering». parentObject = публичное поле ModClothConfig
        // graphicEffects (ConfigField.resolveTarget резолвит его рефлексией),
        // fieldName = хвост ключа после точки. Ключи в JSON - плоские
        // «graphicEffects.<поле>» (миграция старых верхнеуровневых - HbmConfigStore).
        reg(ConfigField.builder("graphicEffects.thermalRenderMode", ConfigField.FieldType.ENUM).client().live()
                .category("rendering").parent("graphicEffects").build());
        reg(ConfigField.builder("graphicEffects.headlampQuality", ConfigField.FieldType.ENUM).client().live()
                .category("rendering").parent("graphicEffects").build());
        reg(ConfigField.boolNested("graphicEffects.disableNukeEffects", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering", "graphicEffects")
                .withComment("Disables all nuclear explosion visual effects (screen-space light, sky halo, cinematics, post-blast dust, HUD flash and shake). Does not hide the mushroom cloud itself."));
        reg(ConfigField.boolNested("graphicEffects.screenSpaceLightFill", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering", "graphicEffects"));
        reg(ConfigField.floatNested("graphicEffects.nukeLightIntensity", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering", "graphicEffects", 0F, 50F));
        reg(ConfigField.floatNested("graphicEffects.nukeLightRadiusScale", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering", "graphicEffects", 0.1F, 8F));
        reg(ConfigField.floatNested("graphicEffects.nukeCinematics", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering", "graphicEffects", 0F, 2F));
        reg(ConfigField.floatNested("graphicEffects.nukeHaloStrength", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering", "graphicEffects", 0F, 3F));
        reg(ConfigField.boolNested("graphicEffects.nukePostBlastDust", ConfigSide.CLIENT, ApplyMode.LIVE, "rendering", "graphicEffects"));
        reg(ConfigField.builder("cinematicLighting.enabled", ConfigField.FieldType.BOOLEAN).client().live()
                .category("rendering").parent("cinematicLighting").build());
        reg(ConfigField.builder("cinematicLighting.replayOnly", ConfigField.FieldType.BOOLEAN).client().live()
                .category("rendering").parent("cinematicLighting").build());
        reg(ConfigField.builder("cinematicLighting.cameraRelative", ConfigField.FieldType.BOOLEAN).client().live()
                .category("rendering").parent("cinematicLighting").build());
        reg(ConfigField.builder("cinematicLighting.ambientIntensity", ConfigField.FieldType.FLOAT).client().live()
                .category("rendering").parent("cinematicLighting").range(0F, 3F).build());
        reg(ConfigField.builder("cinematicLighting.keyLightIntensity", ConfigField.FieldType.FLOAT).client().live()
                .category("rendering").parent("cinematicLighting").range(0F, 3F).build());
        reg(ConfigField.builder("cinematicLighting.keyLightColor", ConfigField.FieldType.RGB).client().live()
                .category("rendering").parent("cinematicLighting").range(0, 0xFFFFFF).build());
        reg(ConfigField.builder("cinematicLighting.keyLightYaw", ConfigField.FieldType.FLOAT).client().live()
                .category("rendering").parent("cinematicLighting").range(-180F, 180F).build());
        reg(ConfigField.builder("cinematicLighting.keyLightPitch", ConfigField.FieldType.FLOAT).client().live()
                .category("rendering").parent("cinematicLighting").range(-90F, 90F).build());
        reg(ConfigField.builder("cinematicLighting.fillLightIntensity", ConfigField.FieldType.FLOAT).client().live()
                .category("rendering").parent("cinematicLighting").range(0F, 3F).build());
        reg(ConfigField.builder("cinematicLighting.fillLightColor", ConfigField.FieldType.RGB).client().live()
                .category("rendering").parent("cinematicLighting").range(0, 0xFFFFFF).build());
        reg(ConfigField.builder("cinematicLighting.rimLightIntensity", ConfigField.FieldType.FLOAT).client().live()
                .category("rendering").parent("cinematicLighting").range(0F, 3F).build());
        reg(ConfigField.builder("cinematicLighting.rimLightColor", ConfigField.FieldType.RGB).client().live()
                .category("rendering").parent("cinematicLighting").range(0, 0xFFFFFF).build());
        reg(ConfigField.builder("cinematicLighting.rimLightPower", ConfigField.FieldType.FLOAT).client().live()
                .category("rendering").parent("cinematicLighting").range(0.5F, 16F).build());
        reg(ConfigField.builder("cinematicLighting.rimLightYaw", ConfigField.FieldType.FLOAT).client().live()
                .category("rendering").parent("cinematicLighting").range(-180F, 180F).build());
        reg(ConfigField.builder("cinematicLighting.rimLightPitch", ConfigField.FieldType.FLOAT).client().live()
                .category("rendering").parent("cinematicLighting").range(-90F, 90F).build());
        reg(ConfigField.builder("cinematicLighting.followExplosion", ConfigField.FieldType.BOOLEAN).client().live()
                .category("rendering").parent("cinematicLighting").build());
        reg(ConfigField.builder("cinematicLighting.specularIntensity", ConfigField.FieldType.FLOAT).client().live()
                .category("rendering").parent("cinematicLighting").range(0F, 3F).build());
        reg(ConfigField.builder("cinematicLighting.specularPower", ConfigField.FieldType.FLOAT).client().live()
                .category("rendering").parent("cinematicLighting").range(1F, 128F).build());
        reg(ConfigField.bool("enableDhRenderBridge", ConfigSide.CLIENT, ApplyMode.REQUIRES_RESTART, "rendering"));

        // ════════════════════════════════════════════════════════════════
        // CLIENT: HUD и оверлеи
        // ════════════════════════════════════════════════════════════════
        reg(ConfigField.boolNested("radiationPixelEffect.enableRadiationPixelEffect", ConfigSide.CLIENT, ApplyMode.LIVE, "hud", "radiationPixelEffect"));
        reg(ConfigField.floatNested("radiationPixelEffect.radiationPixelEffectThreshold", ConfigSide.CLIENT, ApplyMode.LIVE, "hud", "radiationPixelEffect", 0F, 1F));
        reg(ConfigField.floatNested("radiationPixelEffect.radiationPixelMaxIntensityRad", ConfigSide.CLIENT, ApplyMode.LIVE, "hud", "radiationPixelEffect", 0F, 100_000F));
        reg(ConfigField.intNested("radiationPixelEffect.radiationPixelEffectMaxDots", ConfigSide.CLIENT, ApplyMode.LIVE, "hud", "radiationPixelEffect", 1, 500));
        reg(ConfigField.floatNested("radiationPixelEffect.radiationPixelEffectGreenChance", ConfigSide.CLIENT, ApplyMode.LIVE, "hud", "radiationPixelEffect", 0F, 1F));
        reg(ConfigField.intNested("radiationPixelEffect.radiationPixelMinLifetime", ConfigSide.CLIENT, ApplyMode.LIVE, "hud", "radiationPixelEffect", 1, 200));
        reg(ConfigField.intNested("radiationPixelEffect.radiationPixelMaxLifetime", ConfigSide.CLIENT, ApplyMode.LIVE, "hud", "radiationPixelEffect", 1, 1000));
        reg(ConfigField.boolNested("obstructionHighlight.enableObstructionHighlight", ConfigSide.CLIENT, ApplyMode.LIVE, "hud", "obstructionHighlight"));
        reg(ConfigField.intNested("obstructionHighlight.obstructionHighlightAlpha", ConfigSide.CLIENT, ApplyMode.LIVE, "hud", "obstructionHighlight", 0, 100));
        reg(ConfigField.intNested("obstructionHighlight.obstructionHighlightDuration", ConfigSide.CLIENT, ApplyMode.LIVE, "hud", "obstructionHighlight", 1, 10));
        reg(ConfigField.integer("infoToastOffsetX", ConfigSide.CLIENT, ApplyMode.LIVE, "hud", 0, 500));
        reg(ConfigField.integer("infoToastOffsetY", ConfigSide.CLIENT, ApplyMode.LIVE, "hud", 0, 500));
        reg(ConfigField.integer("toolHudIndicatorX", ConfigSide.CLIENT, ApplyMode.LIVE, "hud", -10000, 10000).withComment("Horizontal offset of the tool ability HUD indicator [Original: TOOL_HUD_INDICATOR_X]"));
        reg(ConfigField.integer("toolHudIndicatorY", ConfigSide.CLIENT, ApplyMode.LIVE, "hud", -10000, 10000).withComment("Vertical offset of the tool ability HUD indicator [Original: TOOL_HUD_INDICATOR_Y]"));

        // ── DEBUG ──────────────────────────────────────────────────
        reg(ConfigField.bool("enableDebugLogging", ConfigSide.SERVER, ApplyMode.LIVE, "debug").withComment(
                "Master switch for all diagnostic logging: radiation/spawn logs, door clip dump, Nucleus animation"
                + " cache stats, worldgen structure logs (original enableDebugMode) and the config dump on world join."
                + " Very noisy - keep off in normal play."));
        reg(ConfigField.bool("structureDebug", ConfigSide.SERVER, ApplyMode.LIVE, "debug").withComment(
                "Structure wand debug: special structure blocks are not replaced after generation [Original: STRUCTURE_DEBUG]"));
        reg(ConfigField.builder("radiationDebug.mode", ConfigField.FieldType.ENUM).server().live()
                .category("debug").parent("radiationDebug").build().withComment(
                "Chunk radiation debug overlay (F3). Server-side: the server only sends the debug data when not OFF."
                + " [Values: OFF, CREATIVE, ALWAYS]"));
        reg(ConfigField.floatNested("radiationDebug.textSize", ConfigSide.SERVER, ApplyMode.LIVE, "debug", "radiationDebug", 0.05F, 5F)
                .withComment("Text scale of the chunk radiation debug overlay"));
        reg(ConfigField.intNested("radiationDebug.distance", ConfigSide.SERVER, ApplyMode.LIVE, "debug", "radiationDebug", 1, 20)
                .withComment("How many chunks around the player the debug overlay shows"));
        reg(ConfigField.enumField("mdiDebugLogLevel", ConfigSide.CLIENT, ApplyMode.LIVE, "debug").withComment(
                "Nucleus MDI diagnostics log level. [Values: OFF, DISPATCH, VERBOSE]"));
        reg(ConfigField.bool("nucleusDebugCullRender", ConfigSide.CLIENT, ApplyMode.LIVE, "debug").withComment(
                "Debug render of the compute culler: culled instances are not cut but painted bright green on top of the world."
                + " Emergency flag: -Dhbm.debugCullRender=true"));
        reg(ConfigField.builder("glDebugOutput", ConfigField.FieldType.BOOLEAN)
                .client().requiresRestart().category("debug").resetOnUpgrade().build().withComment(
                "GL debug callback (KHR_debug): HIGH/MEDIUM driver messages go to the log. Takes effect after a restart."
                + " Emergency flag: -Dhbm.glDebug=0 or env HBM_GL_DEBUG=0"));
        reg(ConfigField.bool("enableDevCreativeTab", ConfigSide.CLIENT, ApplyMode.REQUIRES_RESTART, "debug").withComment(
                "Show the 'Dev Items' creative tab (all mod items grouped by type). Disabled by default in production. Requires restart."));
        RestportConfigFields.addTo(ConfigSchema::reg);
        registerDependencies();
    }

    /**
     * Declarative parent/child dependencies for the config GUI (evaluated transitively against live
     * pending values). Fields registered in both {@link #register()} and {@link RestportConfigFields}
     * are wired here so regenerating restport fields never drops dependencies.
     */
    private static void registerDependencies() {
        // Graphic effects & nuclear HUD feedback
        dep("graphicEffects.screenSpaceLightFill").requiresFalse("graphicEffects.disableNukeEffects");
        dep("graphicEffects.nukeLightIntensity")
                .requiresFalse("graphicEffects.disableNukeEffects")
                .requiresTrue("graphicEffects.screenSpaceLightFill");
        dep("graphicEffects.nukeLightRadiusScale").requiresFalse("graphicEffects.disableNukeEffects");
        dep("graphicEffects.nukeCinematics").requiresFalse("graphicEffects.disableNukeEffects");
        dep("graphicEffects.nukeHaloStrength")
                .requiresFalse("graphicEffects.disableNukeEffects")
                .requiresTrue("graphicEffects.screenSpaceLightFill");
        dep("graphicEffects.nukePostBlastDust")
                .requiresFalse("graphicEffects.disableNukeEffects")
                .requiresPositive("graphicEffects.nukeCinematics");
        dep("nukeHudFlash").requiresFalse("graphicEffects.disableNukeEffects");
        dep("nukeHudShake").requiresFalse("graphicEffects.disableNukeEffects");
        for (ConfigField field : all()) {
            if ("cinematicLighting".equals(field.getParentObject()) && !field.getKey().equals("cinematicLighting.enabled")) {
                dep(field.getKey()).requiresTrue("cinematicLighting.enabled");
            }
        }

        // Nucleus / instanced rendering pipeline
        for (String k : new String[] {
                "occlusionCullingMode", "mdiCleanFrameReuse", "nucleusRenderDirtySkip",
                "maxInstancedInstancesPerPart", "nucleusAnimCache", "nucleusParametricAnim",
                "nucleusDitherFade", "nucleusShadowInstancing", "nucleusDoorSkinSharing",
                "nucleusDispatcherBypass", "nucleusGpuBake", "nucleusGpuScatter"
        }) {
            dep(k).requiresFalse("forceVanillaImmediatePath");
        }
        dep("nucleusBakeHiZ").requiresTrue("nucleusGpuBake");
        dep("nucleusBakeCacheMB").requiresTrue("nucleusGpuBake");
        dep("nucleusGpuScatterMinSpans").requiresTrue("nucleusGpuScatter");
        dep("nucleusGpuCullMinInstances").requiresNotEquals("occlusionCullingMode", "OFF");

        // HUD overlays
        for (String k : new String[] {
                "radiationPixelEffect.radiationPixelEffectThreshold",
                "radiationPixelEffect.radiationPixelMaxIntensityRad",
                "radiationPixelEffect.radiationPixelEffectMaxDots",
                "radiationPixelEffect.radiationPixelEffectGreenChance",
                "radiationPixelEffect.radiationPixelMinLifetime",
                "radiationPixelEffect.radiationPixelMaxLifetime"
        }) {
            dep(k).requiresTrue("radiationPixelEffect.enableRadiationPixelEffect");
        }
        dep("obstructionHighlight.obstructionHighlightAlpha")
                .requiresTrue("obstructionHighlight.enableObstructionHighlight");
        dep("obstructionHighlight.obstructionHighlightDuration")
                .requiresTrue("obstructionHighlight.enableObstructionHighlight");

        // Radiation & pollution
        for (String k : new String[] {
                "enableChunkRads", "radiationSystem", "maxPlayerRad", "radDecay",
                "netherAmbientRad", "enableContamination"
        }) {
            dep(k).requiresTrue("enableRadiation");
        }
        dep("enableRadFogEffect").requiresTrue("enableRadiation").requiresTrue("enableChunkRads");
        dep("fogRad").requiresTrue("enableRadFogEffect");
        dep("fogCh").requiresTrue("enableRadFogEffect");
        dep("worldRadEffects").requiresTrue("enableRadiation").requiresTrue("enableChunkRads");
        dep("maxRad").requiresTrue("enableChunkRads");
        dep("radRandomizationFactor").requiresTrue("enableChunkRads");
        dep("basaltDeltasRadMult").requiresPositive("netherAmbientRad");
        for (String k : new String[] {
                "craterBiomeInnerRad", "craterBiomeRad", "craterBiomeOuterRad", "craterBiomeWaterMult"
        }) {
            dep(k).requiresTrue("enableRadiation").requiresTrue("enableCraterBiomes");
        }
        for (String k : new String[] {
                "pollutionMult", "buffMobThreshold", "enablePoison",
                "enableLeadPoisoning", "enableLeadFromBlocks", "enableSootFog"
        }) {
            dep(k).requiresTrue("enablePollution");
        }
        dep("sootFogThreshold").requiresTrue("enableSootFog");
        dep("sootFogDivisor").requiresTrue("enableSootFog");

        // World: meteors
        for (String k : new String[] {
                "enableMeteorShowers", "enableMeteorTails", "enableSpecialMeteors", "meteorStrikeChance"
        }) {
            dep(k).requiresTrue("enableMeteorStrikes");
        }
        dep("meteorShowerChance").requiresTrue("enableMeteorShowers");
        dep("meteorShowerDuration").requiresTrue("enableMeteorShowers");

        // Structures
        for (String k : new String[] {
                "structureMinChunks", "structureMaxChunks", "lootAmountFactor",
                "enableRuins", "enableOceanStructures"
        }) {
            dep(k).requiresNotEquals("enableStructures", "0");
        }
        for (String k : new String[] {
                "ruinsASpawnWeight", "ruinsBSpawnWeight", "ruinsCSpawnWeight", "ruinsDSpawnWeight",
                "ruinsESpawnWeight", "ruinsFSpawnWeight", "ruinsGSpawnWeight", "ruinsHSpawnWeight",
                "ruinsISpawnWeight", "ruinsJSpawnWeight"
        }) {
            dep(k).requiresTrue("enableRuins");
        }
        for (String k : new String[] {
                "lighthouseSpawnWeight", "oilRigSpawnWeight", "aircraftCarrierSpawnWeight"
        }) {
            dep(k).requiresTrue("enableOceanStructures");
        }

        // Mobs
        for (String k : new String[] { "maskmanDelay", "maskmanMinRad", "maskmanUnderground" }) {
            dep(k).requiresTrue("enableMaskman");
        }
        for (String k : new String[] { "elementalDelay", "elementalChance", "elementalAmount" }) {
            dep(k).requiresTrue("enableElementals");
        }
        for (String k : new String[] {
                "raidDelay", "raidChance", "raidAmount", "raidAttackDelay",
                "raidAttackReach", "raidAttackDistance", "raidDrones"
        }) {
            dep(k).requiresTrue("enableRaids");
        }
        for (String k : new String[] {
                "hiveSpawn", "spawnMax", "targetingThreshold", "largeHiveChance",
                "baseSwarmSize", "swarmScalingMult", "sootStep", "swarmCooldown"
        }) {
            dep(k).requiresTrue("enableHives");
        }
        dep("scoutThreshold").requiresTrue("enableHives").overriddenWhenTrue("rampantMode");
        dep("scoutSwarmSpawnChance").requiresTrue("enableHives").overriddenWhenTrue("rampantMode");
        for (String k : new String[] {
                "rampantNaturalScoutSpawn", "rampantExtendedTargetting",
                "rampantDig", "rampantGlyphidGuidance"
        }) {
            dep(k).overriddenWhenTrue("rampantMode");
        }
        dep("rampantSmokeStackOverride").requiresTrue("rampantMode");
        dep("mobWeaponSootReduction").requiresTrue("enableMobWeapons");

        // Weapons / tools
        for (String k : new String[] {
                "toolRecursionDepth", "toolRecursiveStone", "toolRecursiveNetherrack"
        }) {
            dep(k).requiresTrue("toolAbilityVein");
        }

        // Nukes: missile tracking
        dep("missileTrackMaxRangeBlocks").requiresTrue("enableMissileNetworkTrack");
        dep("missileTrackInterval").requiresTrue("enableMissileNetworkTrack");

        // Modes: 528 & LBSM
        for (String k : new String[] {
                "enable528MachineGravity", "enable528NetherBurn", "enable528ExplosiveEnergistics",
                "enable528ReasimBoilers", "enable528BosniaSimulator", "enable528PressurizedRecipes"
        }) {
            dep(k).requiresTrue("enable528");
        }
        dep("coltanRate").requiresTrue("enable528ColtanSpawn");
        dep("enableLBSM").overriddenWhenTrue("enable528");
        for (String k : new String[] {
                "enableLBSMShorterDecay", "enableLBSMSimpleArmorRecipes", "enableLBSMSimpleToolRecipes",
                "enableLBSMSimpleAlloy", "enableLBSMSimpleChemsitry", "enableLBSMSimpleCentrifuge",
                "enableLBSMUnlockAnvil", "enableLBSMSimpleCrafting", "enableLBSMSimpleMedicineRecipes",
                "enableLBSMSafeCrates", "schrabRate"
        }) {
            dep(k).requiresTrue("enableLBSM");
        }

        // Debug overlay
        dep("radiationDebug.textSize").requiresNotEquals("radiationDebug.mode", "OFF");
        dep("radiationDebug.distance").requiresNotEquals("radiationDebug.mode", "OFF");
    }

    private static ConfigField dep(String key) {
        return Objects.requireNonNull(FIELDS.get(key), "Missing config field for dependency: " + key);
    }

    private static void reg(ConfigField f) {
        Objects.requireNonNull(f, "ConfigField");
        ConfigField prev = FIELDS.put(f.getKey(), f);
        if (prev != null) {
            throw new IllegalStateException("Дубликат ключа конфига: " + f.getKey());
        }
        if (f.isStatic()) STATIC_DEFAULTS.put(f.getKey(), f.getAsString(null));
    }

    // ================================================================
    // Lookup / итерация
    // ================================================================

    /** Поле по ключу или null. */
    public static ConfigField get(String key) {
        return FIELDS.get(key);
    }

    /** Все поля в порядке регистрации. */
    public static Collection<ConfigField> all() {
        return Collections.unmodifiableCollection(FIELDS.values());
    }

    /** Все поля заданной стороны в порядке регистрации. */
    public static List<ConfigField> bySide(ConfigSide side) {
        List<ConfigField> out = new ArrayList<>();
        for (ConfigField f : FIELDS.values()) {
            if (f.getSide() == side) out.add(f);
        }
        return out;
    }

    /**
     * Категории заданной стороны в порядке регистрации (без дубликатов).
     * Категории, все поля которых сейчас невидимы (например, мост с чужим модом, которого нет
     * в сборке), не попадают в список — вкладка в GUI не создаётся.
     */
    public static List<String> categories(ConfigSide side) {
        Set<String> seen = new LinkedHashSet<>();
        for (ConfigField f : FIELDS.values()) {
            if (f.getSide() == side && f.isVisible()) seen.add(f.getCategory());
        }
        List<String> out = new ArrayList<>(seen);
        out.sort(java.util.Comparator.comparingInt(c -> {
            int i = CATEGORY_ORDER.indexOf(c);
            return i < 0 ? CATEGORY_ORDER.size() : i;
        })); // stable: unknown categories keep registration order after the known ones
        return out;
    }


    /** Поля категории заданной стороны в порядке регистрации (невидимые поля пропускаются). */
    public static List<ConfigField> byCategory(ConfigSide side, String category) {
        List<ConfigField> out = new ArrayList<>();
        for (ConfigField f : FIELDS.values()) {
            if (f.getSide() == side && f.getCategory().equals(category) && f.isVisible()) out.add(f);
        }
        return out;
    }

    // ================================================================
    // Снапшоты (для файла/сети)
    // ================================================================

    /** 
     * Снапшот всех значений стороны как key→String. 
     * Используется сетевыми пакетами и GUI. Не содержит описаний.
     */
    public static Map<String, String> snapshot(ModClothConfig cfg, ConfigSide side) {
        Map<String, String> out = new LinkedHashMap<>();
        for (ConfigField f : FIELDS.values()) {
            if (f.getSide() == side) out.put(f.getKey(), f.getAsString(cfg));
        }
        return out;
    }

    /** 
     * Снапшот как key→Object (для сериализации GSON в файл). 
     * Избавляет от кавычек для чисел/true/false и добавляет _desc_ ключи.
     */
    public static Map<String, Object> snapshotForJson(ModClothConfig cfg, ConfigSide side) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (ConfigField f : FIELDS.values()) {
            if (f.getSide() == side) {
                // Формируем строчку с описанием, дефолтным значением и границами
                StringBuilder desc = new StringBuilder();
                if (f.getComment() != null) desc.append(f.getComment()).append(" ");

                // Для enum перечисляем все допустимые значения (не только дефолт)
                if (f.getType() == ConfigField.FieldType.ENUM) {
                    List<String> values = f.getEnumValueNames();
                    if (!values.isEmpty()) {
                        desc.append("[Values: ").append(String.join(", ", values)).append("] ");
                    }
                }
                if (f.getMin() != null && f.getMax() != null) {
                    desc.append("[Range: ").append(f.getMin()).append(" ~ ").append(f.getMax()).append("] ");
                }
                desc.append("[Default: ").append(defaultAsString(f)).append("]");
                if (f.requiresRestart()) desc.append(" [REQUIRES RESTART]");
                if (f.isResetOnUpgrade()) desc.append(" [RESET ON UPGRADE]");

                // Записываем фейковый ключ-комментарий
                out.put("_desc_" + f.getKey(), desc.toString().trim());
                
                // Записываем само значение (без кавычек)
                out.put(f.getKey(), f.getForSerialization(cfg));
            }
        }
        return out;
    }

    /** Применяет пары key→value из карты. Неизвестные ключи игнорируются. */
    public static void applyAll(ModClothConfig cfg, ConfigSide side, Map<String, String> values) {
        for (Map.Entry<String, String> e : values.entrySet()) {
            ConfigField f = FIELDS.get(e.getKey());
            if (f == null || f.getSide() != side) continue;
            try {
                f.setFromString(cfg, e.getValue());
            } catch (IllegalArgumentException ex) {
                // Пропускаем некорректные значения (защита от повреждённого JSON/пакета)
            }
        }
        validate(cfg);
        // Статические фасады поверх POJO (NEXT: NeoForgeHbmConfig.set/reload →
        // NuclearTech.deriveConfigFacades → BalanceConfig.loadFrom).
        GeneralConfig.syncFrom(cfg);
    }

    /** Применяет одно значение по ключу (проверяет side). Возвращает true при успехе. */
    public static boolean applyField(ModClothConfig cfg, String key, String value) {
        ConfigField f = FIELDS.get(key);
        if (f == null) return false;
        try {
            f.setFromString(cfg, value);
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    // ================================================================
    // Миграция конфига (смена версии мода)
    // ================================================================

    /**
     * Сбрасывает поля стороны, помеченные {@code resetOnUpgrade}, к значениям по
     * умолчанию — только те, чьё пользовательское значение отличается от дефолта.
     * Вызывается из {@link com.hbm_m.config.HbmConfigStore} один раз на версию мода
     * (по штампу {@code _configVersion} в JSON-файле). Возвращает ключи фактически
     * сброшенных полей (для лога); поля, уже стоящие на дефолте, не трогает.
     */
    public static List<String> resetFlaggedToDefault(ModClothConfig cfg, ConfigSide side) {
        List<String> reset = new ArrayList<>();
        ModClothConfig def = defaults();
        for (ConfigField f : FIELDS.values()) {
            if (f.getSide() != side || !f.isResetOnUpgrade()) continue;
            if (!Objects.equals(f.getAsString(cfg), f.getAsString(def))) {
                f.set(cfg, f.get(def));
                reset.add(f.getKey());
            }
        }
        return reset;
    }

    // ================================================================
    // Валидация (перенос validatePostLoad)
    // ================================================================

    /**
     * Клэмпит все числовые поля по границам схемы. Заменяет
     * {@code validatePostLoad()} из AutoConfig. Вызывается после загрузки
     * и после применения пакетов.
     */
    public static void validate(ModClothConfig cfg) {
        for (ConfigField f : FIELDS.values()) {
            if (f.getMin() == null || f.getMax() == null) continue;
            try {
                Object v = f.get(cfg);
                if (v instanceof Number) {
                    // set() сам клэмпит по границам схемы
                    f.set(cfg, v);
                }
            } catch (IllegalStateException ignored) {
                // Поле недоступно — пропускаем
            }
        }
        // Restport: Nachbehandlung des Original-loadFromConfig (Strukturabstand min > max)
        com.hbm_m.config.StructureConfig.sanitize();
    }

    // ================================================================
    // Значения по умолчанию (для "Сбросить" и генерации файла)
    // ================================================================

    /** Ленивый экземпляр со значениями по умолчанию. */
    public static ModClothConfig defaults() {
        if (defaults == null) {
            synchronized (ConfigSchema.class) {
                if (defaults == null) defaults = new ModClothConfig();
            }
        }
        return defaults;
    }

    /** Строковое значение по умолчанию для поля. */
    public static String defaultAsString(ConfigField f) {
        if (f.isStatic()) return STATIC_DEFAULTS.get(f.getKey());
        return f.getAsString(defaults());
    }

    // ================================================================
    // Lang-ключи
    // ================================================================

    /** Ключ локализации названия поля: config.hbm_m.field.<key> */
    public static String labelKey(ConfigField f) {
        return "config.hbm_m.field." + f.getKey();
    }

    /** Ключ локализации тултипа поля: config.hbm_m.field.<key>.tooltip */
    public static String tooltipKey(ConfigField f) {
        return labelKey(f) + ".tooltip";
    }

    /** Ключ локализации категории: config.hbm_m.category.<category> */
    public static String categoryKey(String category) {
        return "config.hbm_m.category." + category;
    }
}
