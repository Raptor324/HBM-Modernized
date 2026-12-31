package com.hbm_m.powerarmor;

import java.util.List;

import com.hbm_m.main.MainRegistry;
import com.hbm_m.network.ModPacketHandler;
import com.hbm_m.network.packets.PowerArmorDashPacket;
import com.hbm_m.sound.ModSounds;

import dev.architectury.event.events.common.TickEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import com.hbm_m.platform.MobHooks;

import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
//? if forge {
import com.hbm_m.powerarmor.resist.DamageResistanceHandler;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.fml.common.Mod;
//?}

/**
 * Combined handler for Power Armor events.
 * Includes: Damage (DT/DR), Movement (Step/Dash), and Hard Landing logic.
 * 
 * УНИФИЦИРОВАННАЯ СИСТЕМА РЕЗИСТОВ (паритет с 1.7.10):
 * - Централизованная система DT+DR через DamageResistanceHandler (до ванильной брони)
 * - Плоская ванильная формула брони 1.7.10 amount * (25 - armor) / 25 через DamageResistanceHandler.apply1710ArmorParity (без миксинов)
 * - Все расчеты соответствуют поведению оригинального HBM-NTM 1.7.10
 */
//? if forge {
@Mod.EventBusSubscriber(modid = MainRegistry.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)//?}
//? if neoforge {
/*@net.neoforged.fml.common.EventBusSubscriber(modid = MainRegistry.MOD_ID)
*///?}
public final class PowerArmorHandlers {

    private static final String TAG_DASH_COOLDOWN = "hbm_power_armor_dash_cooldown";
    private static final int DASH_COOLDOWN_TICKS = 20; // 1 секунда
    private static final long DASH_ENERGY_COST = 5000; // 5к энергии за деш

    private PowerArmorHandlers() {}

    /**
     * Регистрация общих (multiloader) обработчиков.
     * Forge-only события остаются в forge-ветке (через EventBusSubscriber).
     */
    public static void register() {
        // Аналог TickEvent.PlayerTickEvent(START): кулдаун дэша и step height в начале тика.
        TickEvent.PLAYER_PRE.register(PowerArmorHandlers::onPlayerTickPre);
        // Hard landing: трекинг fallDistance после travel(), когда значение актуально.
        TickEvent.PLAYER_POST.register(PowerArmorHandlers::onPlayerTickPost);
    }

    // ========== DAMAGE HANDLING ==========
    
    /**
     * HIGHEST priority - перехватываем урон ДО ванильной обработки
     * и рассчитываем урон через DamageResistanceHandler
     */
    //? if forge {
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingAttack(LivingAttackEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (player.level().isClientSide) return;
        if (player.getAbilities().instabuild || player.isSpectator()) return;
        
        // ========== ARROW DEFLECTION CHECK ==========
        if (DamageResistanceHandler.shouldDeflectProjectile(player, event.getSource())) {
            event.setCanceled(true);
            Entity projectile = event.getSource().getDirectEntity();
            if (projectile instanceof Projectile proj) {
                Vec3 velocity = proj.getDeltaMovement();
                proj.setDeltaMovement(velocity.scale(-0.5));
                proj.hurtMarked = true;
            }
            return;
        }
        
        // ========== NORMAL DAMAGE HANDLING ==========
        // DT/DR is already applied uniformly by HbmForgeEvents.onEntityDamagedResistance (DamageResistanceHandler)
    }
    //?}

    // ========== MOVEMENT HANDLING ==========

    private static void onPlayerTickPre(Player player) {
        if (player.level().isClientSide()) return;

        CompoundTag tag = MobHooks.getPersistentData(player);
        int cooldown = tag.getInt(TAG_DASH_COOLDOWN);
        if (cooldown > 0) {
            tag.putInt(TAG_DASH_COOLDOWN, cooldown - 1);
        }

        if (!ModArmorFSB.hasFSBArmor(player)) {
            if (tag.getBoolean("hbm_step_boosted")) {
                tag.putBoolean("hbm_step_boosted", false);
                //? if < 1.21.1 {
                if (player.maxUpStep() > 0.6F) {
                    player.setMaxUpStep(0.6F);
                }
                //?} else {
                /*var attr = player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT);
                if (attr != null && attr.getBaseValue() > 0.6) {
                    attr.setBaseValue(0.6);
                }
                *///?}
            }
            return;
        }

        var chestplate = player.getItemBySlot(EquipmentSlot.CHEST);
        if (!(chestplate.getItem() instanceof ModArmorFSB fsb)) return;

        float stepHeight = fsb.stepSize;
        if (chestplate.getItem() instanceof ModPowerArmorItem armorItem && armorItem.getSpecs().stepHeight > stepHeight) {
            stepHeight = armorItem.getSpecs().stepHeight;
        }
        if (stepHeight > 0) {
            tag.putBoolean("hbm_step_boosted", true);
            //? if < 1.21.1 {
            player.setMaxUpStep(Math.max(0.6F, stepHeight));
            //?} else {
            /*var attr = player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT);
            if (attr != null) {
                attr.setBaseValue(Math.max(0.6, stepHeight));
            }
            *///?}
        } else if (tag.getBoolean("hbm_step_boosted")) {
            tag.putBoolean("hbm_step_boosted", false);
            //? if < 1.21.1 {
            if (player.maxUpStep() > 0.6F) {
                player.setMaxUpStep(0.6F);
            }
            //?} else {
            /*var attr = player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT);
            if (attr != null && attr.getBaseValue() > 0.6) {
                attr.setBaseValue(0.6);
            }
            *///?}
        }
    }

    private static void onPlayerTickPost(Player player) {
        if (player.level().isClientSide()) return;

        if (player instanceof ServerPlayer sp) {
            handleHardLanding(sp);
        }
    }

    public static void performDash(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        if (!ModPowerArmorItem.hasFSBArmor(player)) return;
        
        ItemStack chestStack = player.getItemBySlot(EquipmentSlot.CHEST);
        if (!(chestStack.getItem() instanceof ModPowerArmorItem armorItem)) return;
        
        PowerArmorSpecs specs = armorItem.getSpecs();
        if (specs.dashCount <= 0) return;
        
        // Проверка кулдауна
        CompoundTag tag = MobHooks.getPersistentData(player);
        int cooldown = tag.getInt(TAG_DASH_COOLDOWN);
        if (cooldown > 0) return;
        
        // Проверка энергии
        long currentEnergy = ((ModArmorFSBPowered) armorItem).getCharge(chestStack);
        if (currentEnergy < DASH_ENERGY_COST) return;
        
        // Расход энергии
        ((ModArmorFSBPowered) armorItem).dischargeBattery(chestStack, DASH_ENERGY_COST);
        
        // Применение даша
        Vec3 lookDirection = player.getLookAngle();
        double dashSpeed = 1.5 + (specs.dashCount * 0.5);
        Vec3 dashVelocity = lookDirection.scale(dashSpeed);
        player.setDeltaMovement(dashVelocity.x, Math.max(dashVelocity.y, 0.2), dashVelocity.z);
        // Movement is client-authoritative: without hurtMarked the server never sends
        // ClientboundSetEntityMotionPacket to the owner and the impulse is overwritten.
        player.hurtMarked = true;

        // Установка кулдауна
        tag.putInt(TAG_DASH_COOLDOWN, DASH_COOLDOWN_TICKS);
        
        // Отправка визуального эффекта другим игрокам
        ModPacketHandler.sendToPlayersNear(serverPlayer.serverLevel(), serverPlayer.position(), 128.0D,
            ModPacketHandler.POWER_ARMOR_DASH,
            new PowerArmorDashPacket(player.getId(), dashVelocity));
        
        // Синхронизация энергии клиенту
        ((ModArmorFSBPowered) armorItem).syncEnergyToClient(player, chestStack, player.level(), EquipmentSlot.CHEST);
    }

    // ========== HARD LANDING ==========
    
    private static final float MACE_MIN_FALL = 2.5F;
    private static final float MACE_HEAVY_FALL = 8.0F;
    private static final float HBM_AOE_MIN_FALL = 10.0F;
    private static final double HBM_RADIUS = 3.0D;
    private static final String TAG_WAS_IN_AIR = "hbm_was_in_air";
    private static final String TAG_MAX_FALL = "hbm_max_fall";
    private static final String TAG_SMASHING_SOFT = "hbm_smashing_soft";
    private static final String TAG_SMASH_FALLDIST = "hbm_smash_falldist";
    
    private static final TagKey<net.minecraft.world.level.block.Block> HBM_HARDLANDING_BREAKABLE =
                        TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(MainRegistry.MOD_ID, "hardlanding_breakable"));


    private static void handleHardLanding(ServerPlayer player) {
        if (player.isSpectator()) return;
        if (!ModArmorFSB.hasFSBArmor(player)) return;
        
        ItemStack chestStack = player.getItemBySlot(EquipmentSlot.CHEST);
        if (!(chestStack.getItem() instanceof ModArmorFSB fsb) || !fsb.hardLanding) return;
        
        CompoundTag tag = MobHooks.getPersistentData(player);
        boolean onGround = player.onGround();
        boolean wasInAir = tag.getBoolean(TAG_WAS_IN_AIR);
        boolean smashingSoft = tag.getBoolean(TAG_SMASHING_SOFT);
        
        // Любая растекающаяся жидкость отменяет эффект (в т.ч. модовая)
        if (player.isInWaterOrBubble() || player.isInLava() || !player.level().getFluidState(player.blockPosition()).isEmpty()) {
            tag.putBoolean(TAG_WAS_IN_AIR, false);
            tag.putFloat(TAG_MAX_FALL, 0.0F);
            tag.putBoolean(TAG_SMASHING_SOFT, false);
            tag.putFloat(TAG_SMASH_FALLDIST, 0.0F);
            return;
        }
        
        // Карабканье (лестница/лиана/и т.д.) сбрасывает высоту и отменяет эффект
        if (player.onClimbable()) {
            tag.putBoolean(TAG_WAS_IN_AIR, false);
            tag.putFloat(TAG_MAX_FALL, 0.0F);
            tag.putBoolean(TAG_SMASHING_SOFT, false);
            tag.putFloat(TAG_SMASH_FALLDIST, 0.0F);
            return;
        }
        
        ServerLevel level = player.serverLevel();
        
        // === РЕЖИМ "ПРОВАЛИВАНИЯ": каждый тик ломаем мягкие блоки под собой, пока не упрёмся в твёрдый ===
        if (smashingSoft) {
            boolean broke = breakSoftBlocksUnderPlayer(level, player);
            if (broke) return; // пока ломаем - ни звука, ни AOE
            
            // Если уже нечего ломать, но игрок ещё не стоит на земле - ждём следующего тика
            if (!player.onGround()) return;
            
            // Уперлись в твёрдый блок: финализируем звук/частицы/AOE один раз
            float fallDist = tag.getFloat(TAG_SMASH_FALLDIST);
            tag.putBoolean(TAG_SMASHING_SOFT, false);
            tag.putFloat(TAG_SMASH_FALLDIST, 0.0F);
            
            if (fallDist <= MACE_MIN_FALL) return;
            if (player.isFallFlying()) return;
            
            // Блок под игроком для частиц (должен быть твёрдым)
            BlockPos belowPos = player.blockPosition().below();
            BlockState belowState = level.getBlockState(belowPos);
            if (belowState.isAir() || !belowState.getFluidState().isEmpty()) return;

            var smashSound = fallDist >= HBM_AOE_MIN_FALL
                    ? com.hbm_m.sound.ModSounds.MACE_SMASH_GROUND_HEAVY.get()
                    : com.hbm_m.sound.ModSounds.MACE_SMASH_GROUND.get();
            level.playSound(null, player.getX(), player.getY(), player.getZ(), smashSound,
                    net.minecraft.sounds.SoundSource.PLAYERS, fallDist >= HBM_AOE_MIN_FALL ? 1.0F : 0.85F, 1.0F);
            
            Vec3 centerPos = belowPos.getCenter();
            int count = (int) Mth.clamp(50.0F * fallDist, 0.0F, 200.0F);
            for (int i = 0; i < 5; i++) {
                double offsetX = (level.random.nextDouble() - 0.5) * 2.5;
                double offsetY = level.random.nextDouble() * 0.5;
                double offsetZ = (level.random.nextDouble() - 0.5) * 2.5;
                level.sendParticles(
                        new BlockParticleOption(ParticleTypes.BLOCK, belowState),
                        centerPos.x + offsetX,
                        centerPos.y + offsetY + 0.5,
                        centerPos.z + offsetZ,
                        count / 5,
                        0.5F, 0.8F, 0.5F, 0.3F
                );
            }
            
            return;
        }
        
        // === Обычный трекинг падения ===
        if (!onGround) {
            float prevMax = tag.getFloat(TAG_MAX_FALL);
            float cur = (float) player.fallDistance;
            if (cur > prevMax) tag.putFloat(TAG_MAX_FALL, cur);
            tag.putBoolean(TAG_WAS_IN_AIR, true);
            return;
        }
        
        // На земле, но не падали => просто идём по листве/траве и т.п., ничего не ломаем
        if (!wasInAir) return;
        
        // Приземлились после падения
        float fallDist = tag.getFloat(TAG_MAX_FALL);
        tag.putBoolean(TAG_WAS_IN_AIR, false);
        tag.putFloat(TAG_MAX_FALL, 0.0F);

        if (fallDist <= MACE_MIN_FALL) return;
        if (player.isFallFlying()) return;

        // Старт "проваливания" только если именно упали НА мягкий блок (а не просто зашли на него пешком)
        BlockPos belowPos = player.blockPosition().below();
        BlockState belowState = level.getBlockState(belowPos);

        if (isSoftBreakableForHardLanding(level, belowPos, belowState)) {
            tag.putBoolean(TAG_SMASHING_SOFT, true);
            tag.putFloat(TAG_SMASH_FALLDIST, fallDist);
            // Сразу ломаем первый слой (звук/АОЕ не играем, пока не дойдём до твёрдого)
            breakSoftBlocksUnderPlayer(level, player);
            return;
        }

        // Обычная "жёсткая посадка" на твёрдый блок
        if (belowState.isAir() || !belowState.getFluidState().isEmpty()) return;

        var smashSound = fallDist >= HBM_AOE_MIN_FALL
                ? com.hbm_m.sound.ModSounds.MACE_SMASH_GROUND_HEAVY.get()
                : com.hbm_m.sound.ModSounds.MACE_SMASH_GROUND.get();
        level.playSound(null, player.getX(), player.getY(), player.getZ(), smashSound,
                net.minecraft.sounds.SoundSource.PLAYERS, fallDist >= HBM_AOE_MIN_FALL ? 1.0F : 0.85F, 1.0F);

        MobHooks.getPersistentData(player).putBoolean("hbm_hard_landing_occured", true);
        
        Vec3 centerPos = belowPos.getCenter();
        int count = (int) Mth.clamp(50.0F * fallDist, 0.0F, 200.0F);
        for (int i = 0; i < 5; i++) {
            double offsetX = (level.random.nextDouble() - 0.5) * 2.5;
            double offsetY = level.random.nextDouble() * 0.5;
            double offsetZ = (level.random.nextDouble() - 0.5) * 2.5;
            level.sendParticles(
                    new BlockParticleOption(ParticleTypes.BLOCK, belowState),
                    centerPos.x + offsetX,
                    centerPos.y + offsetY + 0.5,
                    centerPos.z + offsetZ,
                    count / 5,
                    0.5F, 0.8F, 0.5F, 0.3F
            );
        }
        
        if (fallDist < HBM_AOE_MIN_FALL) return;
        MobHooks.getPersistentData(player).putBoolean("hbm_hard_landing_occured", true);
    }

    // ============ NeoForge: the same three handlers ============
    // On 1.21.1 LivingAttackEvent became LivingIncomingDamageEvent and LivingHurtEvent became
    // LivingDamageEvent.Pre. Without this branch the whole DT/DR system, arrow deflection and fall
    // immunity were dead: register() only hooks the ticks, and the forge handlers do not compile.
    //? if neoforge {
    /*@net.minecraftforge.eventbus.api.SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.HIGHEST)
    public static void onIncomingDamage(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (player.level().isClientSide) return;
        if (player.getAbilities().instabuild || player.isSpectator()) return;

        if (com.hbm_m.powerarmor.resist.DamageResistanceHandler.shouldDeflectProjectile(player, event.getSource())) {
            event.setCanceled(true);
            Entity projectile = event.getSource().getDirectEntity();
            if (projectile instanceof net.minecraft.world.entity.projectile.Projectile proj) {
                proj.setDeltaMovement(proj.getDeltaMovement().scale(-0.5));
                proj.hurtMarked = true;
            }
        }
    }
    *///?}

    private static boolean isSoftBreakableForHardLanding(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.isAir()) return false;
        if (!state.getFluidState().isEmpty()) return false;
        
        // Базовые ванильные теги
        if (state.is(BlockTags.LEAVES)) return true;
        if (state.is(BlockTags.FLOWERS)) return true;
        if (state.is(BlockTags.SAPLINGS)) return true;
        if (state.is(BlockTags.REPLACEABLE)) return true;
        
        // Ваш datapack-тег (сюда добавляете cake, flower_pot, lily_pad, и т.д.)
        if (state.is(HBM_HARDLANDING_BREAKABLE)) return true;
        
        return false;
    }

    private static boolean breakSoftBlocksUnderPlayer(ServerLevel level, ServerPlayer player) {
        AABB bb = player.getBoundingBox();
        final double eps = 1.0E-6;
        int minX = Mth.floor(bb.minX + eps);
        int maxX = Mth.floor(bb.maxX - eps);
        int minZ = Mth.floor(bb.minZ + eps);
        int maxZ = Mth.floor(bb.maxZ - eps);
        
        // ВАЖНО: целимся в блок прямо под ногами, а не "minY-1"
        BlockPos baseBelow = player.blockPosition().below();
        int y0 = baseBelow.getY(); // блок под игроком (листва/трава/и т.п.)
        int y1 = y0 - 1; // ещё слой ниже (чтобы не застревал в густой растительности)
        
        boolean brokeAny = false;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                BlockPos p0 = new BlockPos(x, y0, z);
                BlockState s0 = level.getBlockState(p0);
                if (isSoftBreakableForHardLanding(level, p0, s0)) {
                    level.destroyBlock(p0, true);
                    brokeAny = true;
                }
                
                BlockPos p1 = new BlockPos(x, y1, z);
                BlockState s1 = level.getBlockState(p1);
                if (isSoftBreakableForHardLanding(level, p1, s1)) {
                    level.destroyBlock(p1, true);
                    brokeAny = true;
                }
            }
        }
        
        if (brokeAny) {
            Vec3 v = player.getDeltaMovement();
            player.setDeltaMovement(v.x, Math.min(v.y, -0.55D), v.z);
            player.hurtMarked = true;
        }
        
        return brokeAny;
    }
}