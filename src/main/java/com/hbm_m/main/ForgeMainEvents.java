//? if forge {
package com.hbm_m.main;

import java.util.Map;

import com.hbm_m.capability.ChunkRadiationProvider;
import com.hbm_m.lib.RefStrings;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.MissingMappingsEvent;

public final class ForgeMainEvents {

    @SubscribeEvent
    public void onMobEffectApplicable(net.minecraftforge.event.entity.living.MobEffectEvent.Applicable event) {
        if (event.getEffectInstance().getEffect().getCategory() == net.minecraft.world.effect.MobEffectCategory.HARMFUL
                && com.hbm_m.compat.sbw.SbwCompat.isRidingBrdm(event.getEntity())
                && !com.hbm_m.compat.sbw.SbwCompat.isApplyingDiseaseEffect(event.getEntity())) {
            event.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
        }
    }

    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST, receiveCanceled = true)
    public void onLivingAttack(net.minecraftforge.event.entity.living.LivingAttackEvent event) {
        if (event.isCanceled()
                && com.hbm_m.compat.sbw.SbwCompat.isVehicle(event.getEntity().getVehicle())
                && com.hbm_m.compat.sbw.SbwCompat.shouldBypassVehicleDamage(event.getSource())) {
            event.setCanceled(false);
        }
    }

    @SubscribeEvent
    public void onEntityInteract(net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteract event) {
        if (!event.getEntity().isShiftKeyDown()
                && event.getEntity().getMainHandItem().getItem() instanceof com.hbm_m.item.weapon.sedna.ItemGunBaseNT
                && com.hbm_m.compat.sbw.SbwCompat.isVehicle(event.getTarget())) {
            event.setCanceled(true);
            event.setCancellationResult(net.minecraft.world.InteractionResult.PASS);
        }
    }

    @SubscribeEvent
    public void onEntityInteractSpecific(net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific event) {
        if (!event.getEntity().isShiftKeyDown()
                && event.getEntity().getMainHandItem().getItem() instanceof com.hbm_m.item.weapon.sedna.ItemGunBaseNT
                && com.hbm_m.compat.sbw.SbwCompat.isVehicle(event.getTarget())) {
            event.setCanceled(true);
            event.setCancellationResult(net.minecraft.world.InteractionResult.PASS);
        }
    }

    /** Umbenannte Port-IDs, siehe {@link LegacyIds}. */
    private static final Map<String, String> LEGACY_IDS = LegacyIds.MAP;

    @SubscribeEvent
    public void onAttachCapabilitiesChunk(AttachCapabilitiesEvent<LevelChunk> event) {
        final ResourceLocation key = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "chunk_radiation");

        if (!event.getCapabilities().containsKey(key)) {
            ChunkRadiationProvider provider = new ChunkRadiationProvider();
            event.addCapability(key, provider);
            event.addListener(provider.getCapability(ChunkRadiationProvider.CHUNK_RADIATION_CAPABILITY)::invalidate);
        }
    }

    @SubscribeEvent
    public void onMissingMappings(MissingMappingsEvent event) {
        for (MissingMappingsEvent.Mapping<Block> m : event.getMappings(ForgeRegistries.Keys.BLOCKS, RefStrings.MODID)) {
            String target = LEGACY_IDS.get(m.getKey().getPath());
            if (target != null) m.remap(BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, target)));
        }
        for (MissingMappingsEvent.Mapping<Item> m : event.getMappings(ForgeRegistries.Keys.ITEMS, RefStrings.MODID)) {
            String target = LEGACY_IDS.get(m.getKey().getPath());
            if (target != null) m.remap(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, target)));
        }
        // Safe 1:1 aliases for external hbm:* worlds (never active if hbm mod is loaded; excludes multiplexed items).
        if (!com.hbm_m.worldimport.engine.ImportIoCompat.isModLoaded("hbm")) {
            com.hbm_m.worldimport.table.ImportTables tables = com.hbm_m.worldimport.table.ImportTables.get();
            Map<String, String> blockAliases = tables.safeBlockAliases();
            for (MissingMappingsEvent.Mapping<Block> m : event.getMappings(ForgeRegistries.Keys.BLOCKS, "hbm")) {
                String to = blockAliases.get(m.getKey().toString());
                if (to != null) {
                    BuiltInRegistries.BLOCK.getOptional(ResourceLocation.tryParse(to)).ifPresent(m::remap);
                }
            }
            Map<String, String> itemAliases = tables.safeItemAliases();
            for (MissingMappingsEvent.Mapping<Item> m : event.getMappings(ForgeRegistries.Keys.ITEMS, "hbm")) {
                String to = itemAliases.get(m.getKey().toString());
                if (to != null) {
                    BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse(to)).ifPresent(m::remap);
                }
            }
        }
    }
}
//?}
