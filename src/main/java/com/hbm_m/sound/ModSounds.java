package com.hbm_m.sound;

import com.hbm_m.lib.RefStrings;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import dev.architectury.registry.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import dev.architectury.registry.registries.RegistrySupplier;

public class ModSounds {
    // Создаем регистр для звуков
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS = 
            DeferredRegister.create(RefStrings.MODID, Registries.SOUND_EVENT);
    
    // Регистрируем звуки счетчика Гейгера
    public static final RegistrySupplier<SoundEvent> ELECTRIC_HUM = registerSoundEvents("block.electric_hum");
    public static final RegistrySupplier<SoundEvent> BRDM_ROOF_RAIN = registerSoundEvents("vehicle.brdm_roof_rain");
    public static final RegistrySupplier<SoundEvent> BRDM_SKID = registerSoundEvents("vehicle.brdm_skid");
    public static final RegistrySupplier<SoundEvent> BRDM_CHAINS = registerSoundEvents("vehicle.brdm_chains");
    public static final RegistrySupplier<SoundEvent> GEIGER_1 = registerSoundEvents("item.geiger1");
    public static final RegistrySupplier<SoundEvent> GEIGER_2 = registerSoundEvents("item.geiger2");
    public static final RegistrySupplier<SoundEvent> GEIGER_3 = registerSoundEvents("item.geiger3");
    public static final RegistrySupplier<SoundEvent> GEIGER_4 = registerSoundEvents("item.geiger4");
    public static final RegistrySupplier<SoundEvent> GEIGER_5 = registerSoundEvents("item.geiger5");
    public static final RegistrySupplier<SoundEvent> GEIGER_6 = registerSoundEvents("item.geiger6");

    public static final RegistrySupplier<SoundEvent> MISSILE_ASSEMBLY = registerSoundEvents("block.missile_assembly");
    public static final RegistrySupplier<SoundEvent> MISSILE_ASSEMBLY2 = registerSoundEvents("block.missile_assembly2");

    public static final RegistrySupplier<SoundEvent> SOYUZ_ALARM = registerSoundEvents("soyuz.alarm");
    public static final RegistrySupplier<SoundEvent> SOYUZ_READY = registerSoundEvents("soyuz.ready");
    public static final RegistrySupplier<SoundEvent> SOYUZ_TAKEOFF = registerSoundEvents("soyuz.takeoff");
    public static final RegistrySupplier<SoundEvent> SOYUZ_CHIME = registerSoundEvents("soyuz.chime");

    /** Оригинал hbm:weapon.flamethrowerShoot — факел газовой факела (1:1, файл переименован в lowercase). */
    public static final RegistrySupplier<SoundEvent> WEAPON_FLAMETHROWER_SHOOT = registerSoundEvents("weapon.flamethrower_shoot");

    public static final RegistrySupplier<SoundEvent> BOMBDET3 = registerSoundEvents("bombdet3");
    public static final RegistrySupplier<SoundEvent> BOMBDET2 = registerSoundEvents("bombdet2");
    public static final RegistrySupplier<SoundEvent> BOMBDET1 = registerSoundEvents("bombdet1");
    public static final RegistrySupplier<SoundEvent> BOMBWHISTLE = registerSoundEvents("bombwhistle");
    public static final RegistrySupplier<SoundEvent> BOMBER2 = registerSoundEvents("bomber2");
    public static final RegistrySupplier<SoundEvent> BOMBER1 = registerSoundEvents("bomber1");
    public static final RegistrySupplier<SoundEvent> CLICK = registerSoundEvents("click");

    /** Original: {@code hbm:weapon.reload.tubeFwoomp} - der Stoss des Druckluftrohrs. */
    public static final RegistrySupplier<SoundEvent> TUBE_FWOOMP = registerSoundEvents("weapon.reload.tube_fwoomp");
    /** Original: {@code hbm:weapon.sparkShoot} - der Aufprall am Kraftfeld, drei Aufnahmen. */
    public static final RegistrySupplier<SoundEvent> SPARK_SHOOT = registerSoundEvents("weapon.spark_shoot");
    public static final RegistrySupplier<SoundEvent> CRATE_OPEN = registerSoundEvents("crateopen");
    public static final RegistrySupplier<SoundEvent> CRATE_CLOSE = registerSoundEvents("crateclose");
    public static final RegistrySupplier<SoundEvent> EXPLOSION_LARGE_NEAR = registerSoundEvents("explosionlargenear");
    public static final RegistrySupplier<SoundEvent> EXPLOSION_LARGE_FAR = registerSoundEvents("explosionlargefar");
    public static final RegistrySupplier<SoundEvent> EXPLOSION_TINY = registerSoundEvents("explosiontiny");
    public static final RegistrySupplier<SoundEvent> OLD_EXPLOSION = registerSoundEvents("oldexplosion");
    public static final RegistrySupplier<SoundEvent> EXPLOSION_SMALL_NEAR1 = registerSoundEvents("explosionsmallnear1");
    public static final RegistrySupplier<SoundEvent> EXPLOSION_SMALL_NEAR2 = registerSoundEvents("explosionsmallnear2");
    public static final RegistrySupplier<SoundEvent> EXPLOSION_SMALL_NEAR3 = registerSoundEvents("explosionsmallnear3");
    public static final RegistrySupplier<SoundEvent> EXPLOSION_SMALL_FAR1 = registerSoundEvents("explosionsmallfar1");
    public static final RegistrySupplier<SoundEvent> EXPLOSION_SMALL_FAR2 = registerSoundEvents("explosionsmallfar2");
    public static final RegistrySupplier<SoundEvent> MUKE_EXPLOSION = registerSoundEvents("mukeexplosion");
    /** Joke: bass-boosted X-Files theme of the freaky alien custom nuke (no 1.7.10 analog). */
    public static final RegistrySupplier<SoundEvent> BOMB_FREAKY_ALIEN = registerSoundEvents("bomb.freaky_alien");
    public static final RegistrySupplier<SoundEvent> NUCLEAR_EXPLOSION = registerSoundEvents("nuclear_explosion");
    public static final RegistrySupplier<SoundEvent> MISSILE_TAKEOFF = registerSoundEvents("missile_takeoff");
    // Звук пролета ракеты — управляется клиентским движком MissileSoundEngine
    // (Допплер-питч, запаздывающая позиция, плавные fade) через MissileFlybySoundInstance.
    public static final RegistrySupplier<SoundEvent> MISSILE_FLYBY = registerSoundEvents("missile.flyby");
    public static final RegistrySupplier<SoundEvent> GRENADE_TRIGGER = registerSoundEvents("grenadetrigger");

    public static final RegistrySupplier<SoundEvent> RADAWAY_USE = registerSoundEvents("radaway_use");
    public static final RegistrySupplier<SoundEvent> PLAYER_VOMIT = registerSoundEvents("player.vomit");
    public static final RegistrySupplier<SoundEvent> PLAYER_COUGH = registerSoundEvents("player.cough");
    public static final RegistrySupplier<SoundEvent> FILTER_SCREW = registerSoundEvents("tool.gasmaskscrew");
    public static final RegistrySupplier<SoundEvent> CRATEBREAK5 = registerSoundEvents("block.cratebreak5");
    public static final RegistrySupplier<SoundEvent> DEBRIS = registerSoundEvents("block.debris");
    public static final RegistrySupplier<SoundEvent> CRATEBREAK4 = registerSoundEvents("block.cratebreak4");
    public static final RegistrySupplier<SoundEvent> CRATEBREAK3 = registerSoundEvents("block.cratebreak3");
    public static final RegistrySupplier<SoundEvent> CRATEBREAK2 = registerSoundEvents("block.cratebreak2");
    public static final RegistrySupplier<SoundEvent> CRATEBREAK1 = registerSoundEvents("block.cratebreak1");
    public static final RegistrySupplier<SoundEvent> TOOL_TECH_BLEEP = registerSoundEvents("techbleep");
    public static final RegistrySupplier<SoundEvent> TOOL_TECH_BOOP = registerSoundEvents("techboop");

    // Звуки силовой брони
    public static final RegistrySupplier<SoundEvent> STEP_POWERED = registerSoundEvents("step.powered");
    public static final RegistrySupplier<SoundEvent> STEP_METAL = registerSoundEvents("step.metal");
    public static final RegistrySupplier<SoundEvent> STEP_IRON_JUMP = registerSoundEvents("step.iron_jump");
    public static final RegistrySupplier<SoundEvent> STEP_IRON_LAND = registerSoundEvents("step.iron_land");
    public static final RegistrySupplier<SoundEvent> NULL_SOUND = registerSoundEvents("item.null_sound");
    public static final RegistrySupplier<SoundEvent> MACE_SMASH_AIR = registerSoundEvents("mace.smash_air");
    public static final RegistrySupplier<SoundEvent> MACE_SMASH_GROUND = registerSoundEvents("mace.smash_ground");
    public static final RegistrySupplier<SoundEvent> MACE_SMASH_GROUND_HEAVY = registerSoundEvents("mace.smash_ground_heavy");

    public static final RegistrySupplier<SoundEvent> REPAIR_1 = registerSoundEvents("tool.repair1");
    public static final RegistrySupplier<SoundEvent> REPAIR_2 = registerSoundEvents("tool.repair2");
    public static final RegistrySupplier<SoundEvent> REPAIR_3 = registerSoundEvents("tool.repair3");
    public static final RegistrySupplier<SoundEvent> REPAIR_4 = registerSoundEvents("tool.repair4");
    public static final RegistrySupplier<SoundEvent> REPAIR_5 = registerSoundEvents("tool.repair5");
    public static final RegistrySupplier<SoundEvent> REPAIR_6 = registerSoundEvents("tool.repair6");
    public static final RegistrySupplier<SoundEvent> REPAIR_7 = registerSoundEvents("tool.repair7");

    public static final RegistrySupplier<SoundEvent> BOUNCE1 = registerSoundEvents("item.bounce1");
    public static final RegistrySupplier<SoundEvent> BOUNCE2 = registerSoundEvents("item.bounce2");
    public static final RegistrySupplier<SoundEvent> BOUNCE3 = registerSoundEvents("item.bounce3");

    public static final RegistrySupplier<SoundEvent> UPGRADE_PLUG = registerSoundEvents("tool.upgrade_plug");
    public static final RegistrySupplier<SoundEvent> EXTRACT_1 = registerSoundEvents("tool.extract1");
    public static final RegistrySupplier<SoundEvent> EXTRACT_2 = registerSoundEvents("tool.extract2");

    public static final RegistrySupplier<SoundEvent> ASSEMBLER_OPERATE = registerSoundEvents("block.assembler_operate");

    public static final RegistrySupplier<SoundEvent> ASSEMBLER_CUT = registerSoundEvents("block.assembler_cut");
    public static final RegistrySupplier<SoundEvent> ASSEMBLER_START = registerSoundEvents("block.assembler_start");
    public static final RegistrySupplier<SoundEvent> ASSEMBLER_STOP = registerSoundEvents("block.assembler_stop");
    public static final RegistrySupplier<SoundEvent> ASSEMBLER_STRIKE_1 = registerSoundEvents("block.assembler_strike1");
    public static final RegistrySupplier<SoundEvent> ASSEMBLER_STRIKE_2 = registerSoundEvents("block.assembler_strike2");
    public static final RegistrySupplier<SoundEvent> SONAR_PING = registerSoundEvents("block.sonar_ping");
    public static final RegistrySupplier<SoundEvent> MOTOR = registerSoundEvents("block.motor");
    public static final RegistrySupplier<SoundEvent> LARGE_TURBINE = registerSoundEvents("block.large_turbine");
    public static final RegistrySupplier<SoundEvent> CHUNGUS_TURBINE = registerSoundEvents("block.chungus_turbine");

    // Оригинал: hbm:block.turbofanOperate (цикл) и block.damage (набор dam1-4, перегрузка форсажа).
    public static final RegistrySupplier<SoundEvent> TURBOFAN_OPERATE = registerSoundEvents("block.turbofan_operate");
    public static final RegistrySupplier<SoundEvent> MASS_SCREAM = registerSoundEvents("entity.mass_scream");
    public static final RegistrySupplier<SoundEvent> JETPACK_GUN_LMG = registerSoundEvents("weapon.fire.jetpack_lmg");
    public static final RegistrySupplier<SoundEvent> JETPACK_GUN_HMG = registerSoundEvents("weapon.fire.jetpack_hmg");
    public static final RegistrySupplier<SoundEvent> MACHINE_DAMAGE = registerSoundEvents("block.machine_damage");

    // Fusionsreaktor (Original: hbm:block.boilerGroan / block.fel / block.fusionReactorSpin)
    public static final RegistrySupplier<SoundEvent> BOILER_GROAN = registerSoundEvents("block.boiler_groan");
    public static final RegistrySupplier<SoundEvent> FEL_LOOP = registerSoundEvents("block.fel");
    public static final RegistrySupplier<SoundEvent> FUSION_REACTOR_LOOP = registerSoundEvents("block.fusion_reactor_spin");
    public static final RegistrySupplier<SoundEvent> BOLTGUN = registerSoundEvents("item.boltgun");

    // RBMK meltdown / boiler venting - the 1.7.10 originals are hbm:block.rbmk_explosion,
    // hbm:block.rbmk_az5_cover and hbm:block.steamEngineOperate.
    public static final RegistrySupplier<SoundEvent> RBMK_EXPLOSION = registerSoundEvents("block.rbmk_explosion");
    /** Original NTMSounds.REACTOR_GEIGER_LOOP ("block.reactorLoop"). */
    public static final RegistrySupplier<SoundEvent> REACTOR_LOOP = registerSoundEvents("block.reactorloop");
    public static final RegistrySupplier<SoundEvent> RBMK_AZ5_COVER = registerSoundEvents("block.rbmk_az5_cover");
    public static final RegistrySupplier<SoundEvent> STEAM_ENGINE_OPERATE = registerSoundEvents("block.steam_engine_operate");
    /** {@code hbm:weapon.dFlash}: the digamma spear discharging. */
    public static final RegistrySupplier<SoundEvent> D_FLASH = registerSoundEvents("weapon.d_flash");
    public static final RegistrySupplier<SoundEvent> METAL_BOX_OPEN = registerSoundEvents("block.metal_box_open");
    public static final RegistrySupplier<SoundEvent> METAL_BOX_CLOSE = registerSoundEvents("block.metal_box_close");
    public static final RegistrySupplier<SoundEvent> PRESS_OPERATE = registerSoundEvents("block.press_operate");
    public static final RegistrySupplier<SoundEvent> SHREDDER = registerSoundEvents("block.shredder");
    public static final RegistrySupplier<SoundEvent> CHEMICAL_PLANT = registerSoundEvents("block.chemical_plant");

    // Doors
    public static final RegistrySupplier<SoundEvent> GARAGE_MOVE = registerSoundEvents("block.garage_move");
    public static final RegistrySupplier<SoundEvent> GARAGE_STOP = registerSoundEvents("block.garage_stop");
    public static final RegistrySupplier<SoundEvent> ALARM_6 = registerSoundEvents("block.alarm_6");
    public static final RegistrySupplier<SoundEvent> DOOR_WGH_BIG_START = registerSoundEvents("block.door_wgh_big_start");
    public static final RegistrySupplier<SoundEvent> DOOR_WGH_BIG_STOP = registerSoundEvents("block.door_wgh_big_stop");
    public static final RegistrySupplier<SoundEvent> DOOR_MOVE_2 = registerSoundEvents("block.door_move_2");
    public static final RegistrySupplier<SoundEvent> DOOR_SHUT_1 = registerSoundEvents("block.door_shut_1");
    public static final RegistrySupplier<SoundEvent> DOOR_SLIDE_OPENED_1 = registerSoundEvents("block.door_slide_opened_1");
    public static final RegistrySupplier<SoundEvent> DOOR_SLIDE_OPENING_1 = registerSoundEvents("block.door_slide_opening_1");
    public static final RegistrySupplier<SoundEvent> LEVER_1 = registerSoundEvents("block.lever_1");
    public static final RegistrySupplier<SoundEvent> METAL_STOP_1 = registerSoundEvents("block.metal_stop_1");
    public static final RegistrySupplier<SoundEvent> SLIDING_DOOR_OPENED = registerSoundEvents("block.sliding_door_opened");
    public static final RegistrySupplier<SoundEvent> SLIDING_DOOR_OPENING = registerSoundEvents("block.sliding_door_opening");
    public static final RegistrySupplier<SoundEvent> SLIDING_DOOR_SHUT = registerSoundEvents("block.sliding_door_shut");
    public static final RegistrySupplier<SoundEvent> TRANSITION_SEAL_OPEN = registerSoundEvents("block.transition_seal_open");
    public static final RegistrySupplier<SoundEvent> WGH_START = registerSoundEvents("block.wgh_start");
    public static final RegistrySupplier<SoundEvent> WGH_STOP = registerSoundEvents("block.wgh_stop");
    // NEXT ModSounds.java:458-459 — машинные «клунки» реактора, общие с радио-боксами/вентилями
    public static final RegistrySupplier<SoundEvent> REACTOR_START = registerSoundEvents("reactor_start");
    public static final RegistrySupplier<SoundEvent> REACTOR_STOP = registerSoundEvents("reactor_stop");
    public static final RegistrySupplier<SoundEvent> VAULT_SCRAPE = registerSoundEvents("block.vault_scrape");
    public static final RegistrySupplier<SoundEvent> VAULT_THUD = registerSoundEvents("block.vault_thud");

    // Замки-ключкарты (порт TileEntityLockableBase; оригинал block.lockOpen/block.lockHang/item.pinUnlock/item.pinBreak)
    public static final RegistrySupplier<SoundEvent> LOCK_OPEN = registerSoundEvents("block.lock_open");
    public static final RegistrySupplier<SoundEvent> LOCK_HANG = registerSoundEvents("block.lock_hang");
    public static final RegistrySupplier<SoundEvent> PIN_UNLOCK = registerSoundEvents("item.pin_unlock");
    public static final RegistrySupplier<SoundEvent> PIN_BREAK = registerSoundEvents("item.pin_break");

    public static final RegistrySupplier<SoundEvent> PIPE_PLACED = registerSoundEvents("block.pipe_placed");

    public static final RegistrySupplier<SoundEvent> SWITCH_ON = registerSoundEvents("block.switch.on");

    // Broadcaster ambient loop - the track (one of 3) is picked deterministically per
    // block position (original: new Random(xCoord+yCoord+zCoord)), see BroadcastSoundInstance.
    public static final RegistrySupplier<SoundEvent> BROADCAST1 = registerSoundEvents("block.broadcast1");
    public static final RegistrySupplier<SoundEvent> BROADCAST2 = registerSoundEvents("block.broadcast2");
    public static final RegistrySupplier<SoundEvent> BROADCAST3 = registerSoundEvents("block.broadcast3");

    // РЕГИСТРАЦИЯ АБСТРАКТНОГО СОБЫТИЯ 
    // Это тот самый звук, который мы будем вызывать в коде.
    // Minecraft сам выберет один из 7 реальных звуков случайным образом.
    public static final RegistrySupplier<SoundEvent> REPAIR_RANDOM = registerSoundEvents("tool.repair_random");
    public static final RegistrySupplier<SoundEvent> EXTRACT_RANDOM = registerSoundEvents("tool.extract_random");
    public static final RegistrySupplier<SoundEvent> ASSEMBLER_STRIKE_RANDOM = registerSoundEvents("block.assembler_strike_random");
    public static final RegistrySupplier<SoundEvent> BOUNCE_RANDOM = registerSoundEvents("item.bounce_random");
    
    // Thermal vision sounds
    public static final RegistrySupplier<SoundEvent> NVG_ON = registerSoundEvents("tool.nvg_on");
    public static final RegistrySupplier<SoundEvent> NVG_OFF = registerSoundEvents("tool.nvg_off");

    // Music discs
    public static final RegistrySupplier<SoundEvent> MUSIC_DISC_BUNKER = registerSoundEvents("music_disc.bunker");

    // Эффект скелетонизации (порт из HBM 1.7.10 — weapon.fire.disintegration)
    public static final RegistrySupplier<SoundEvent> DISINTEGRATION = registerSoundEvents("weapon.disintegration");
    public static final RegistrySupplier<SoundEvent> MUSIC_DISC_GLASS = registerSoundEvents("music_disc.glass");
    public static final RegistrySupplier<SoundEvent> MUSIC_DISC_CH = registerSoundEvents("music_disc.ch");

    // Siren cassette tracks
    public static final RegistrySupplier<SoundEvent> SIREN_AMS = registerSoundEvents("alarm.amssiren");
    public static final RegistrySupplier<SoundEvent> SIREN_BEEP = registerSoundEvents("alarm.beepsiren");
    public static final RegistrySupplier<SoundEvent> SIREN_CLASSIC = registerSoundEvents("alarm.classicsiren");
    public static final RegistrySupplier<SoundEvent> SIREN_NOSTROMO = registerSoundEvents("alarm.nostromosiren");
    public static final RegistrySupplier<SoundEvent> SIREN_REGULAR = registerSoundEvents("alarm.regularsiren");
    public static final RegistrySupplier<SoundEvent> SIREN_STRIDER = registerSoundEvents("alarm.stridersiren");
    public static final RegistrySupplier<SoundEvent> SIREN_SWEEP = registerSoundEvents("alarm.sweepsiren");

    public static final RegistrySupplier<SoundEvent> METAL_JOINT_BREAK = registerSoundEvents("block.metal_joint_break_03");
    
    // Вспомогательный метод для регистрации
    private static RegistrySupplier<SoundEvent> registerSoundEvents(String name) {
        // Создаем ResourceLocation, избегая устаревших методов
                ResourceLocation id = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, name);

        return SOUND_EVENTS.register(name, () -> SoundEvent.createVariableRangeEvent(id));
    }
    
    // Метод для регистрации в Forge EventBus
    public static void init() {
        HbmSoundsNT.init();
        SOUND_EVENTS.register();
    }
}
