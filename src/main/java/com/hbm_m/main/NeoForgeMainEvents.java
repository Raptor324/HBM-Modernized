//? if neoforge {
/*package com.hbm_m.main;

import com.hbm_m.lib.RefStrings;
import com.hbm_m.network.PermaSyncMemePacket;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

// NeoForge-Gegenstuecke zu ForgeMainEvents (MissingMappingsEvent -> Registry-Alias) und PermaSyncMemeEvents.
// Registrierung in NeoForgeEntrypoint. Chunk-Strahlung haengt auf NeoForge als Attachment (ModAttachments).
public final class NeoForgeMainEvents {

    public static void onMobEffectApplicable(net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable event) {
        if (event.getEffectInstance().getEffect().value().getCategory() == net.minecraft.world.effect.MobEffectCategory.HARMFUL
                && com.hbm_m.compat.sbw.SbwCompat.isRidingBrdm(event.getEntity())
                && !com.hbm_m.compat.sbw.SbwCompat.isApplyingDiseaseEffect(event.getEntity())) {
            event.setResult(net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }

    public static void onLivingIncomingDamage(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        if (event.isCanceled()
                && com.hbm_m.compat.sbw.SbwCompat.isVehicle(event.getEntity().getVehicle())
                && com.hbm_m.compat.sbw.SbwCompat.shouldBypassVehicleDamage(event.getSource())) {
            event.setCanceled(false);
        }
    }

    public static void onEntityInteract(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract event) {
        if (!event.getEntity().isShiftKeyDown()
                && event.getEntity().getMainHandItem().getItem() instanceof com.hbm_m.item.weapon.sedna.ItemGunBaseNT
                && com.hbm_m.compat.sbw.SbwCompat.isVehicle(event.getTarget())) {
            event.setCanceled(true);
            event.setCancellationResult(net.minecraft.world.InteractionResult.PASS);
        }
    }

    public static void onEntityInteractSpecific(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific event) {
        if (!event.getEntity().isShiftKeyDown()
                && event.getEntity().getMainHandItem().getItem() instanceof com.hbm_m.item.weapon.sedna.ItemGunBaseNT
                && com.hbm_m.compat.sbw.SbwCompat.isVehicle(event.getTarget())) {
            event.setCanceled(true);
            event.setCancellationResult(net.minecraft.world.InteractionResult.PASS);
        }
    }

    private NeoForgeMainEvents() {}

    // Mod-Bus: alte Port-IDs als Alias auf die neuen IDs (Forge: MissingMappingsEvent.remap).
    public static void onRegister(RegisterEvent event) {
        // 26.x: RBMK-Gamerules muessen hier rein (Registry ist im Mod-Konstruktor schon eingefroren); davor No-op.
        com.hbm_m.handler.rbmk.RBMKGameRules.onRegisterEvent(event.getRegistryKey());
        if (event.getRegistryKey().equals(Registries.BLOCK)) {
            var reg = event.getRegistry(Registries.BLOCK);
            LegacyIds.MAP.forEach((from, to) -> reg.addAlias(
                    ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, from), ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, to)));
        } else if (event.getRegistryKey().equals(Registries.ITEM)) {
            var reg = event.getRegistry(Registries.ITEM);
            LegacyIds.MAP.forEach((from, to) -> reg.addAlias(
                    ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, from), ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, to)));
        }
        // Safe 1:1 aliases for external hbm:* worlds (never active if hbm mod is loaded; excludes multiplexed items).
        if (!com.hbm_m.worldimport.engine.ImportIoCompat.isModLoaded("hbm")) {
            com.hbm_m.worldimport.table.ImportTables tables = com.hbm_m.worldimport.table.ImportTables.get();
            if (event.getRegistryKey().equals(Registries.BLOCK)) {
                var reg = event.getRegistry(Registries.BLOCK);
                tables.safeBlockAliases().forEach((from, to) -> {
                    ResourceLocation srcRl = ResourceLocation.tryParse(from);
                    ResourceLocation dstRl = ResourceLocation.tryParse(to);
                    if (srcRl != null && dstRl != null && reg.containsKey(dstRl)) {
                        reg.addAlias(srcRl, dstRl);
                    }
                });
            } else if (event.getRegistryKey().equals(Registries.ITEM)) {
                var reg = event.getRegistry(Registries.ITEM);
                tables.safeItemAliases().forEach((from, to) -> {
                    ResourceLocation srcRl = ResourceLocation.tryParse(from);
                    ResourceLocation dstRl = ResourceLocation.tryParse(to);
                    if (srcRl != null && dstRl != null && reg.containsKey(dstRl)) {
                        reg.addAlias(srcRl, dstRl);
                    }
                });
            }
        }
    }

    // Spiel-Bus: Original ModEventHandler.onPlayerTick (START, Server), Abschnitt "SHITTY MEMES".
    public static void onPlayerTick(PlayerTickEvent.Pre event) {
        if (event.getEntity().level().isClientSide) return;
        if (event.getEntity() instanceof ServerPlayer player) PermaSyncMemePacket.sendTo(player);
    }
}
*///?}
