package com.hbm_m.handler;

import com.hbm_m.effect.ModEffects;
import com.hbm_m.handler.pollution.PollutionHandler;
import com.hbm_m.inventory.fluid.trait.PollutionType;
import com.hbm_m.config.ModClothConfig;
import com.hbm_m.damagesource.ModDamageSources;
import com.hbm_m.entity.ModEntities;
import com.hbm_m.entity.mob.EntityCreeperNuclear;
import com.hbm_m.extprop.HbmLivingProps;
import com.hbm_m.particle.helper.IParticleCreator;
import com.hbm_m.radiation.ChunkRadiationManager;
import com.hbm_m.sound.ModSounds;
import com.hbm_m.util.ContaminationUtil;
import com.hbm_m.util.ContaminationUtil.ContaminationType;
import com.hbm_m.util.ContaminationUtil.HazardType;
import com.hbm_m.world.biome.ModBiomes;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.MushroomCow;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;

/**
 * Эффекты сущностей от радиации (накопление из чанка, трансформации, смерть).
 * Порт {@link com.hbm.handler.EntityEffectHandler} (1.7.10), радиационная часть.
 */
public final class EntityEffectHandler {

    private EntityEffectHandler() {
    }

    public static void onUpdate(LivingEntity entity) {
        EntityEffectHandlerExtra.handleDashing(entity);
        EntityEffectHandlerExtra.handlePlinking(entity);

        if (entity.level().isClientSide()) {
            // Original: die Kraterbiome zeigen dem eigenen Spieler "townaura"-Staub.
            if (entity instanceof Player player) EntityEffectHandlerExtra.clientTick(player);
            if (entity instanceof Player player) EntityEffectHandlerExtra.handleFauxLadder(player);
            return;
        }

        if (entity.tickCount % 20 == 0) {
            HbmLivingProps.setRadBuf(entity, HbmLivingProps.getRadEnv(entity));
            HbmLivingProps.bufferGeigerAmbientRadiation(entity);
            HbmLivingProps.setRadEnv(entity, 0F);
        }

        // Schild-Regeneration, Zeitbombe, 528-Netherbrand und Sync (Original: Anfang von onUpdate).
        EntityEffectHandlerExtra.serverHead(entity);

        // Накачка от crater biome (1.7.10 EntityEffectHandler строки 114-124).
        // Биомы кратера эмиттят радиацию напрямую в игрока, минуя chunk ambient.
        handleCraterBiomeRadiation(entity);

        // NTM Space: getAtmosphereCached + handleOxy + handleCorrosion (Addon; ohne Space-Addon nichts)
        com.hbm_m.api.space.SpaceApi.livingTick(entity);

        // Чанковая доза для всех сущностей, включая игроков (1.7.10: handleRadiationFX → contaminate → radEnv).
        handleRadiationFromChunk(entity);

        EntityEffectHandlerExtra.handleContamination(entity);
        EntityEffectHandlerExtra.handleContagion(entity);
        handleAnthrax(entity);

        // Issue #248: Spieler laufen wie im Original durch dieselbe Tabelle (zufaellige, kurze Schuebe).
        // Vorher bekamen sie stattdessen in radiation.PlayerHandler jede Sekunde Effekte mit 5-11 s Dauer -
        // Uebelkeit, Hunger und Vergiftung liefen dadurch nie aus.
        handleRadiationEffect(entity);

        handleRadiationFX(entity);

        EntityEffectHandlerExtra.handleDigamma(entity);

        handleLungDisease(entity);
        EntityEffectHandlerExtra.handleOil(entity);

        handlePollution(entity);
        EntityEffectHandlerExtra.handleTemperature(entity);
    }

    /** Ensures the entity cannot regenerate (1:1 port of EntityEffectHandler.handleAnthrax). */
    private static void handleAnthrax(LivingEntity entity) {
        if (HbmLivingProps.hasAnthrax(entity) && entity.isAlive()) {
            float lastHealth = HbmLivingProps.getAnthraxLastHealth(entity);
            float health = entity.getHealth();

            if (lastHealth > health || lastHealth == 0) {
                HbmLivingProps.setAnthraxLastHealth(entity, health);
            }
            if (lastHealth < health) {
                entity.setHealth(lastHealth);
            }

            HbmLivingProps.decrementAnthrax(entity);
        }
    }

    /**
     * 1:1-Port von {@code EntityEffectHandler.handlePollution} (1.7.10): Gift und Schwermetall
     * aus der Verschmutzungszelle auf Kopfhoehe wirken alle drei Sekunden auf die Kreatur.
     */
    private static void handlePollution(LivingEntity entity) {
        if (!ModClothConfig.get().enablePollution) return;
        if (entity.tickCount % 60 != 0) return;

        int x = (int) Math.floor(entity.getX());
        int y = (int) Math.floor(entity.getY() + entity.getEyeHeight());
        int z = (int) Math.floor(entity.getZ());

        if (ModClothConfig.get().enablePoison
                && !ArmorRegistry.hasProtection(entity, 3, HazardClass.GAS_BLISTERING)) {

            float poison = PollutionHandler.getPollution(entity.level(), x, y, z, PollutionType.POISON);

            if (poison > 10) {
                if (poison < 25) {
                    com.hbm_m.compat.sbw.SbwCompat.applyDiseaseEffect(entity, new MobEffectInstance(MobEffects.POISON, 100, 0));
                } else if (poison < 50) {
                    com.hbm_m.compat.sbw.SbwCompat.applyDiseaseEffect(entity, new MobEffectInstance(MobEffects.POISON, 100, 1));
                } else {
                    com.hbm_m.compat.sbw.SbwCompat.applyDiseaseEffect(entity, new MobEffectInstance(MobEffects.WITHER, 100, 2));
                }
            }
        }

        if (ModClothConfig.get().enableLeadPoisoning
                && !ArmorRegistry.hasProtection(entity, 3, HazardClass.PARTICLE_FINE)) {

            float metal = PollutionHandler.getPollution(entity.level(), x, y, z, PollutionType.HEAVYMETAL);

            // Original: die beiden oberen Stufen setzen beide Staerke 2 - so uebernommen.
            if (metal > 25) {
                com.hbm_m.platform.EffectHooks.addEffect(entity, ModEffects.LEAD, 100, metal < 50 ? 0 : 2);
            }
        }
    }

    /**
     * Болезнь лёгких (асбестоз + угольная болезнь). Порт {@code EntityEffectHandler.handleLungDisease}
     * (1.7.10 строки 489-563), без pollution/soot — система загрязнения в порт не перенесена.
     */
    private static void handleLungDisease(LivingEntity entity) {
        if (entity instanceof Player player && (player.isCreative() || player.isSpectator())) {
            HbmLivingProps.setAsbestos(entity, 0);
            HbmLivingProps.setBlackLung(entity, 0);
            return;
        }

        Level level = entity.level();
        int blackLung = HbmLivingProps.getBlackLung(entity);
        int asbestos = HbmLivingProps.getAsbestos(entity);
        // Kein Fruehausstieg bei Spielern: die koennen allein vom Russ in der Luft husten.
        if (blackLung <= 0 && asbestos <= 0 && !(entity instanceof Player)) {
            return;
        }

        // Естественное восстановление: угольная пыль выводится ниже половины максимума,
        // асбест не выводится никогда.
        if (blackLung > 0 && blackLung < HbmLivingProps.maxBlackLung / 2) {
            blackLung--;
            HbmLivingProps.setBlackLung(entity, blackLung);
        }

        float blackLungMax = HbmLivingProps.maxBlackLung;
        float asbestosMax = HbmLivingProps.maxAsbestos;

        // ВАЖНО: деление с плавающей точкой (в 1.7.10 — double blacklung/maxBlacklung).
        // Целочисленное деление зануляет тяжесть до самой смерти: кашель раз в 50 с,
        // слабость/тошнота не наступают никогда.
        float blFrac = Math.min(blackLung / (float) blackLungMax, 1F);
        float asbFrac = Math.min(asbestos / (float) asbestosMax, 1F);
        float total = 1F - (1F - blFrac) * (1F - asbFrac);

        // Симптомы: слабость и тошнота на поздних стадиях.
        if (total > 0.75F) {
            com.hbm_m.compat.sbw.SbwCompat.applyDiseaseEffect(entity, new MobEffectInstance(MobEffects.WEAKNESS, 100, 2));
        }
        if (total > 0.95F) {
            com.hbm_m.compat.sbw.SbwCompat.applyDiseaseEffect(entity, new MobEffectInstance(MobEffects.CONFUSION, 100, 0));
        }

        // Original: Russ aus der Verschmutzungszelle zaehlt beim Husten mit - aber nur bei Spielern
        // und nur ohne Grobstaubschutz.
        float soot = 0F;
        if (entity instanceof Player
                && !ArmorRegistry.hasProtection(entity, 3, HazardClass.PARTICLE_COARSE)) {
            soot = PollutionHandler.getPollution(level,
                    (int) Math.floor(entity.getX()),
                    (int) Math.floor(entity.getY() + entity.getEyeHeight()),
                    (int) Math.floor(entity.getZ()), PollutionType.SOOT);
        }

        // Кашель: от раза в 50 секунд до каждой секунды по мере тяжести; начинается на 25% накопления.
        boolean coughs = blFrac > 0.25F || asbFrac > 0.25F || soot > 30;

        // Original rechnet die Haeufigkeit ein zweites Mal aus, diesmal MIT dem Russ: wer in einer
        // verrauchten Fabrikhalle steht, hustet oefter, auch wenn seine Lunge noch sauber ist.
        // Fuer Schwaeche und Uebelkeit oben zaehlt dagegen nur die Krankheit selbst.
        float sootDelta = 1F - Math.min(soot / 100F, 1F);
        float coughTotal = 1F - (1F - blFrac) * (1F - asbFrac) * sootDelta;

        int freq = Math.max((int) (1000F - 950F * coughTotal), 20);
        if (coughs && level.getGameTime() % freq == entity.getId() % freq) {            boolean coughsCoal = blFrac > 0.5F;
            boolean coughsBlood = asbFrac > 0.75F || blFrac > 0.75F;

            level.playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                    ModSounds.PLAYER_COUGH.get(), SoundSource.PLAYERS, 1.0F, 1.0F);

            if (level instanceof ServerLevel serverLevel) {
                if (coughsBlood) {
                    sendVomitPacket(serverLevel, entity, "blood", 5);
                }
                if (coughsCoal) {
                    // Сильно задымлённые лёгкие — большое облако (50 против 10 частиц).
                    sendVomitPacket(serverLevel, entity, "smoke", blFrac > 0.8F ? 50 : 10);
                }
            }
        }
    }

    /**
     * 1:1 порт {@code EntityEffectHandler.onUpdate} строки 114-124 (1.7.10):
     * если сущность стоит в одном из трёх crater биомов, ей добавляется
     * {@code craterBiomeInnerRad=25F}/{@code craterBiomeRad=5F}/{@code craterBiomeOuterRad=0.5F}
     * RAD/сек (делим на 20 — это per-tick доза). В воде множитель {@code ×5} (waterMult).
     *
     * <p>Это единственный источник «радиации в кратере» в 1.7.10: chunk ambient radiation
     * после взрыва нулевой, но игрок в craterInnerBiome получает 25 RAD/сек напрямую.</p>
     */
    private static void handleCraterBiomeRadiation(LivingEntity entity) {
        if (!ModClothConfig.get().enableRadiation) {
            return;
        }
        if (!ModClothConfig.get().enableCraterBiomes) {
            return;
        }
        if (ContaminationUtil.isRadImmune(entity)) {
            return;
        }

        Level level = entity.level();
        var biomeKey = level.getBiome(entity.blockPosition()).unwrapKey().orElse(null);
        if (biomeKey == null) {
            return;
        }

        float radiation = 0F;
        if (biomeKey == ModBiomes.INNER_CRATER_KEY) {
            radiation = ModClothConfig.get().craterBiomeInnerRad;
        } else if (biomeKey == ModBiomes.CRATER_KEY) {
            radiation = ModClothConfig.get().craterBiomeRad;
        } else if (biomeKey == ModBiomes.OUTER_CRATER_KEY) {
            radiation = ModClothConfig.get().craterBiomeOuterRad;
        }

        if (radiation <= 0F) {
            return;
        }

        // entity.isWet() = под дождём или в воде. 1.7.10: "if(entity.isWet()) radiation *= waterMult;"
        // В 1.20.1 эквивалент — isInWaterRainOrBubble() (объединяет воду, дождь и пузыри).
        if (entity.isInWaterRainOrBubble()) {
            radiation *= ModClothConfig.get().craterBiomeWaterMult;
        }

        // CREATIVE = обходит защиту (как в 1.7.10 ContaminationType.CREATIVE).
        applyAmbientRadiation(entity, radiation);
    }

    /** Трансформации и летальные/статусные эффекты от накопленной дозы (как в 1.7.10). */
    private static void handleRadiationEffect(LivingEntity entity) {
        if (!entity.isAlive()) {
            return;
        }
        // Original: Kreativspieler sind ausgenommen
        if (entity instanceof Player p && (p.isCreative() || p.isSpectator())) {
            return;
        }

        Level level = entity.level();
        float eRad = HbmLivingProps.getRadiation(entity);

        if (entity.getClass() == Creeper.class && eRad >= 200F && entity.getHealth() > 0F) {
            if (level.random.nextInt(3) == 0) {
                EntityCreeperNuclear creep = ModEntities.ENTITY_MOB_NUCLEAR_CREEPER.get().create(level);
                if (creep != null) {
                    creep.moveTo(entity.getX(), entity.getY(), entity.getZ(), entity.getYRot(), entity.getXRot());
                    level.addFreshEntity(creep);
                    entity.discard();
                }
            } else {
                entity.hurt(ModDamageSources.radiation(level), 100F);
            }
            return;
        }

        // Original: eine Ente ab 200 RAD wird zu Quackos
        if (entity.getClass() == com.hbm_m.entity.mob.EntityDuck.class && eRad >= 200F) {
            com.hbm_m.entity.mob.EntityQuackos quacc = ModEntities.QUACKOS.get().create(level);
            if (quacc != null) {
                quacc.moveTo(entity.getX(), entity.getY(), entity.getZ(), entity.getYRot(), entity.getXRot());
                level.addFreshEntity(quacc);
                entity.discard();
            }
            return;
        }

        if (entity instanceof Cow && !(entity instanceof MushroomCow) && eRad >= 50F) {
            MushroomCow cow = net.minecraft.world.entity.EntityType.MOOSHROOM.create(level);
            if (cow != null) {
                cow.moveTo(entity.getX(), entity.getY(), entity.getZ(), entity.getYRot(), entity.getXRot());
                level.addFreshEntity(cow);
                entity.discard();
            }
            return;
        }

        if (entity instanceof Villager && eRad >= 500F) {
            Zombie zomb = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
            if (zomb != null) {
                zomb.moveTo(entity.getX(), entity.getY(), entity.getZ(), entity.getYRot(), entity.getXRot());
                level.addFreshEntity(zomb);
                entity.discard();
            }
            return;
        }

        if (eRad < 200F || ContaminationUtil.isRadImmune(entity)) {
            return;
        }
        if (eRad > 2500F) {
            HbmLivingProps.setRadiation(entity, 2500F);
            eRad = 2500F;
        }

        // Spieler: toedliche Dosis aus der Config (Standard 1000 wie im Original)
        float lethal = entity instanceof Player ? ModClothConfig.get().maxPlayerRad : 1000F;

        if (eRad >= lethal) {
            entity.hurt(ModDamageSources.radiation(level), 1000F);
            HbmLivingProps.setRadiation(entity, 0F);

            if (entity.getHealth() > 0F && !(entity instanceof Player)) {
                entity.setHealth(0F);
                entity.die(ModDamageSources.radiation(level));
            }
            if (entity instanceof Player p && p.getHealth() <= 0F) {
                com.hbm_m.advancement.ModAdvancements.grant(p, com.hbm_m.advancement.ModAdvancements.RAD_DEATH);
            }
        } else if (eRad >= 800F) {
            if (level.random.nextInt(300) == 0) {
                com.hbm_m.compat.sbw.SbwCompat.applyDiseaseEffect(entity, new MobEffectInstance(MobEffects.CONFUSION, 5 * 30, 0));
            }
            if (level.random.nextInt(300) == 0) {
                com.hbm_m.compat.sbw.SbwCompat.applyDiseaseEffect(entity, new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10 * 20, 2));
            }
            if (level.random.nextInt(300) == 0) {
                com.hbm_m.compat.sbw.SbwCompat.applyDiseaseEffect(entity, new MobEffectInstance(MobEffects.WEAKNESS, 10 * 20, 2));
            }
            if (level.random.nextInt(500) == 0) {
                com.hbm_m.compat.sbw.SbwCompat.applyDiseaseEffect(entity, new MobEffectInstance(MobEffects.POISON, 3 * 20, 2));
            }
            if (level.random.nextInt(700) == 0) {
                com.hbm_m.compat.sbw.SbwCompat.applyDiseaseEffect(entity, new MobEffectInstance(MobEffects.WITHER, 3 * 20, 1));
            }
        } else if (eRad >= 600F) {
            if (level.random.nextInt(300) == 0) {
                com.hbm_m.compat.sbw.SbwCompat.applyDiseaseEffect(entity, new MobEffectInstance(MobEffects.CONFUSION, 5 * 30, 0));
            }
            if (level.random.nextInt(300) == 0) {
                com.hbm_m.compat.sbw.SbwCompat.applyDiseaseEffect(entity, new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10 * 20, 2));
            }
            if (level.random.nextInt(300) == 0) {
                com.hbm_m.compat.sbw.SbwCompat.applyDiseaseEffect(entity, new MobEffectInstance(MobEffects.WEAKNESS, 10 * 20, 2));
            }
            if (level.random.nextInt(500) == 0) {
                com.hbm_m.compat.sbw.SbwCompat.applyDiseaseEffect(entity, new MobEffectInstance(MobEffects.POISON, 3 * 20, 1));
            }
        } else if (eRad >= 400F) {
            if (level.random.nextInt(300) == 0) {
                com.hbm_m.compat.sbw.SbwCompat.applyDiseaseEffect(entity, new MobEffectInstance(MobEffects.CONFUSION, 5 * 30, 0));
            }
            if (level.random.nextInt(500) == 0) {
                com.hbm_m.compat.sbw.SbwCompat.applyDiseaseEffect(entity, new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 5 * 20, 0));
            }
            if (level.random.nextInt(300) == 0) {
                com.hbm_m.compat.sbw.SbwCompat.applyDiseaseEffect(entity, new MobEffectInstance(MobEffects.WEAKNESS, 5 * 20, 1));
            }
        } else if (eRad >= 200F) {
            if (level.random.nextInt(300) == 0) {
                com.hbm_m.compat.sbw.SbwCompat.applyDiseaseEffect(entity, new MobEffectInstance(MobEffects.CONFUSION, 5 * 20, 0));
            }
            if (level.random.nextInt(500) == 0) {
                com.hbm_m.compat.sbw.SbwCompat.applyDiseaseEffect(entity, new MobEffectInstance(MobEffects.WEAKNESS, 5 * 20, 0));
            }

            if (entity instanceof Player p) {
                com.hbm_m.advancement.ModAdvancements.grant(p, com.hbm_m.advancement.ModAdvancements.RAD_POISON);
            }
        }
    }

    /**
     * Накопление радиации из фона чанка ({@link ChunkRadiationManager}) + адский фон.
     * Чанковая радиация гейтится enableChunkRads; адский фон (1.7.10 hellRad) работает
     * независимо от неё — только от enableRadiation, как в оригинале.
     */
    private static void handleRadiationFromChunk(LivingEntity entity) {
        if (!ModClothConfig.get().enableRadiation) {
            return;
        }
        if (ContaminationUtil.isRadImmune(entity)) {
            return;
        }

        Level level = entity.level();
        float rad = 0F;

        if (ModClothConfig.get().enableChunkRads) {
            rad = ChunkRadiationManager.getRadiation(
                    level,
                    entity.getBlockX(),
                    entity.getBlockY(),
                    entity.getBlockZ()
            );
        }

        // Адский фон (1.7.10 RadiationConfig.hellRad = 0.1 RAD/s): floor поверх чанковой радиации —
        // "if(world.provider.isHellWorld && RadiationConfig.hellRad > 0 && rad < hellRad) rad = hellRad".
        float hellRad = ModClothConfig.get().netherAmbientRad;
        if (hellRad > 0F && level.dimension() == Level.NETHER && rad < hellRad) {
            rad = hellRad;

            // Дополнение Modernized: Базальтовые дельты — повышенный фон (база × множитель).
            var biomeKey = level.getBiome(entity.blockPosition()).unwrapKey().orElse(null);
            if (biomeKey == net.minecraft.world.level.biome.Biomes.BASALT_DELTAS) {
                float basaltRad = hellRad * ModClothConfig.get().basaltDeltasRadMult;
                if (rad < basaltRad) {
                    rad = basaltRad;
                }
            }
        }

        // NTM Space: Sonnenstrahlung auf Himmelskoerpern/im Orbit (handleRadiationFX); ohne Space-Addon 0
        float spaceRad = com.hbm_m.api.space.SpaceApi.ambientRadiation(level, entity.blockPosition());
        if (spaceRad > rad) rad = spaceRad;

        // Диагностика цепочки чанк→сущность (гейтится enableDebugLogging, раз в 5 сек на сущность)
        if (ModClothConfig.get().enableDebugLogging && rad > 0F && entity.tickCount % 100 == 0) {
            com.hbm_m.main.MainRegistry.LOGGER.debug(
                    "[RadChain] {} at [{}, {}, {}] chunkRad={} → radEnv accumulation active",
                    entity.getName().getString(), entity.getBlockX(), entity.getBlockY(), entity.getBlockZ(), rad);
        }

        if (rad > 0F) {
            applyAmbientRadiation(entity, rad);
        }
    }

    private static final float BRDM_EXTERNAL_RAD_CUTOFF = 15F;

    private static void applyAmbientRadiation(LivingEntity entity, float radPerSecond) {
        float effectiveRad = radPerSecond;
        if (entity.isPassenger() && com.hbm_m.compat.sbw.SbwCompat.isRidingBrdm(entity)) {
            if (effectiveRad <= BRDM_EXTERNAL_RAD_CUTOFF) {
                return;
            }
            // BRDM-2 hull protection: full shielding up to 15 RAD/s, +2.0 absolute resistance (10^-2) above threshold.
            effectiveRad = (effectiveRad - BRDM_EXTERNAL_RAD_CUTOFF) * 0.01F;
        }
        float previousRadEnv = HbmLivingProps.getRadEnv(entity);
        ContaminationUtil.contaminate(entity, HazardType.RADIATION, ContaminationType.CREATIVE, effectiveRad / 20F);
        HbmLivingProps.recordGeigerAmbientRadiation(entity, HbmLivingProps.getRadEnv(entity) - previousRadEnv);
    }

    /**
     * Частицы рвоты и звук при накопленной дозе. Порт {@code EntityEffectHandler.handleRadiationFX} (1.7.10).
     */
    private static void handleRadiationFX(LivingEntity entity) {
        if (!ModClothConfig.get().enableRadiation) {
            return;
        }

        Level level = entity.level();
        if (level.isClientSide() || !(level instanceof ServerLevel serverLevel)) {
            return;
        }

        if (ContaminationUtil.isRadImmune(entity)) {
            return;
        }

        if (entity instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return;
        }

        float eRad = HbmLivingProps.getRadiation(entity);
        long worldTime = level.getGameTime();
        // Фиксированный offset на сущность (как new Random(entity.getEntityId()) в 1.7.10), не world random каждый тик
        RandomSource entityRand = RandomSource.create(entity.getId());
        int r600 = entityRand.nextInt(600);
        int r1200 = entityRand.nextInt(1200);

        if (eRad > 600F) {
            if ((worldTime + r600) % 600 < 20 && canVomit(entity)) {
                sendVomitPacket(serverLevel, entity, "blood", 25);

                if ((worldTime + r600) % 600 == 1) {
                    playVomitSound(level, entity);
                    com.hbm_m.compat.sbw.SbwCompat.applyDiseaseEffect(entity, new MobEffectInstance(MobEffects.HUNGER, 60, 19));
                }
            }
        } else if (eRad > 200F && (worldTime + r1200) % 1200 < 20 && canVomit(entity)) {
            sendVomitPacket(serverLevel, entity, "normal", 15);

            if ((worldTime + r1200) % 1200 == 1) {
                playVomitSound(level, entity);
                com.hbm_m.compat.sbw.SbwCompat.applyDiseaseEffect(entity, new MobEffectInstance(MobEffects.HUNGER, 60, 19));
            }
        }
    }

    private static void sendVomitPacket(ServerLevel level, LivingEntity entity, String mode, int count) {
        CompoundTag nbt = new CompoundTag();
        nbt.putString("type", "vomit");
        nbt.putString("mode", mode);
        nbt.putInt("count", count);
        nbt.putInt("entity", entity.getId());
        IParticleCreator.sendPacket(level, entity.getX(), entity.getY(), entity.getZ(), 25, nbt);
    }

    /** Fuer den Vomit-Klang der Ansteckung (MKU) aus {@link EntityEffectHandlerExtra}. */
    static void vomitSound(Level level, LivingEntity entity) {
        playVomitSound(level, entity);
    }

    private static void playVomitSound(Level level, LivingEntity entity) {
        level.playSound(
                null,
                entity.getX(),
                entity.getY(),
                entity.getZ(),
                ModSounds.PLAYER_VOMIT.get(),
                SoundSource.PLAYERS,
                1.0F,
                1.0F);
    }

    private static boolean canVomit(LivingEntity entity) {
        return !(entity instanceof WaterAnimal);
    }
}
