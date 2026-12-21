package com.hbm_m.main;

import com.hbm_m.network.ConfigSyncS2CPacket;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.weapon.sedna.ItemGunBaseNT;
import com.hbm_m.item.weapon.sedna.factory.GunFactory;
import com.hbm_m.item.weapon.sedna.impl.ItemGunCounter;
import dev.architectury.event.EventResult;
import dev.architectury.event.events.common.EntityEvent;
import dev.architectury.event.events.common.ExplosionEvent;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

import dev.architectury.event.events.common.PlayerEvent;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import com.hbm_m.platform.MobHooks;

public final class ModEventHandler {

	private ModEventHandler() {
	}

	public static void register() {
		ExplosionEvent.DETONATE.register((level, explosion, entities) -> {
			if (level.isClientSide) return;
			for (var entity : entities) {
				if (entity instanceof ItemEntity drop && drop.isAlive()
						&& drop.getItem().getItem() instanceof ItemGunBaseNT gun
						&& gun.quality == ItemGunBaseNT.WeaponQuality.LEGENDARY) {
					drop.discard();
					level.addFreshEntity(new ItemEntity(level, drop.getX(), drop.getY(), drop.getZ(),
							new ItemStack(ModItems.ITEM_SECRET_GLOB.get())));
				}
			}
		});
		PlayerEvent.PICKUP_ITEM_PRE.register(ModEventHandler::onItemEntityPickedUp);
		EntityEvent.LIVING_DEATH.register((target, source) -> {
			if (!target.level().isClientSide && source.getEntity() instanceof net.minecraft.world.entity.LivingEntity killer
					&& killer.getMainHandItem().getItem() instanceof ItemGunCounter counter) {
				counter.tickUp(killer.getMainHandItem());
			}
			return EventResult.pass();
		});
		PlayerEvent.PLAYER_JOIN.register(ModEventHandler::onPlayerJoin);
		// Debug-дамп серверной стороны конфига: dedicated — при старте сервера,
		// SP — при входе в мир (стартует интегрированный сервер).
		dev.architectury.event.events.common.LifecycleEvent.SERVER_STARTED.register(
				server -> com.hbm_m.config.ConfigDebugLogger.dumpSide(com.hbm_m.config.schema.ConfigSide.SERVER));
		// Серверная инвалидация кэша рецептов (reload/datapack sync/tags) — loader-gated glue.
		com.hbm_m.platform.RecipeCacheInvalidationHooks.register();
		// Original ModEventHandler.onPlayerTick (START): PermaSyncPacket, Abschnitt POLLUTION
		dev.architectury.event.events.common.TickEvent.PLAYER_PRE.register(player -> {
			if (player instanceof ServerPlayer sp) com.hbm_m.network.PollutionSyncPacket.sendTo(sp);
		});
	}

	private static EventResult onItemEntityPickedUp(Player player, ItemEntity entity, ItemStack stack) {
		if (player.level().isClientSide || !entity.isAlive() || !stack.is(ModItems.ITEM_SECRET_GLOB.get())) return EventResult.pass();
		var root = MobHooks.getPersistentData(player);
		var stats = root.getCompound(Player.PERSISTED_NBT_TAG);
		int before = stats.getInt("globsCollected");
		int total = before + stack.getCount();
		stats.putInt("globsCollected", total);
		root.put(Player.PERSISTED_NBT_TAG, stats);
		entity.discard();
		if (before < 10 && total >= 10) GunFactory.grantCorruptedItem(player);
		player.level().playSound(null, entity.getX(), entity.getY(), entity.getZ(),
				com.hbm_m.sound.ModSounds.PIN_UNLOCK.get(), net.minecraft.sounds.SoundSource.PLAYERS, 1F, 1F);
		return EventResult.interruptFalse();
	}

	private static void onPlayerJoin(Player player) {
		if (player.level().isClientSide()) {
			return;
		}
		// Синхронизация серверного конфига клиенту при входе.
		// MOTD теперь чисто клиентский (ClientMotdHandler, client.json -> enableMOTD).
		if (player instanceof ServerPlayer sp) {
			ConfigSyncS2CPacket.sendTo(sp);

			// Original ModEventHandler.onPlayerLogin: Enten-Hinweis (PlayerInformPacket, 30 000 ms)
			net.minecraft.nbt.CompoundTag perDat = com.hbm_m.platform.MobHooks.getPersistentData(sp).getCompound(Player.PERSISTED_NBT_TAG);
			if (com.hbm_m.config.MobConfig.enableDucks && !perDat.getBoolean("hasDucked"))
				com.hbm_m.network.InfoToastPacket.sendTo(sp, net.minecraft.network.chat.Component.literal("Press O to Duck!"), 600, com.hbm_m.network.InfoToastPacket.ID_DUCK, 0xFFFFFF);
		}
	}
}
