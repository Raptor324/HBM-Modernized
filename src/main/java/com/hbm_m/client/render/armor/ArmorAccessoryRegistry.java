package com.hbm_m.client.render.armor;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.client.render.armor.accessory.HbmBuiltinAccessories;
import com.hbm_m.platform.RenderHooks;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Thread-safe central registry mapping worn accessory items (per {@link EquipmentSlot}),
 * installed armor modifications, player-specific back accessories, and player cape providers
 * to their polymorphic renderers.
 *
 * <p>Concrete built-in renderers live in {@code com.hbm_m.client.render.armor.accessory}.
 * Calling {@link #invalidateCaches()} clears only derived model caches without
 * removing external addon registrations.
 */
public final class ArmorAccessoryRegistry {

    private static final Map<EquipmentSlot, Map<Item, ArmorAccessoryRenderer>> WORN_RENDERERS =
            new EnumMap<>(EquipmentSlot.class);
    private static final Map<Item, ArmorAccessoryRenderer> ARMOR_MOD_RENDERERS = new ConcurrentHashMap<>();
    private static final Map<UUID, PlayerAccessoryRenderer> PLAYER_SPECIAL_BY_UUID = new ConcurrentHashMap<>();
    private static final Map<String, PlayerAccessoryRenderer> PLAYER_SPECIAL_BY_NAME = new ConcurrentHashMap<>();
    private static final List<PlayerCapeProvider> PLAYER_CAPE_PROVIDERS = new CopyOnWriteArrayList<>();
    private static final List<Runnable> CACHE_INVALIDATORS = new CopyOnWriteArrayList<>();

    static {
        WORN_RENDERERS.put(EquipmentSlot.HEAD, new ConcurrentHashMap<>());
        WORN_RENDERERS.put(EquipmentSlot.CHEST, new ConcurrentHashMap<>());
        WORN_RENDERERS.put(EquipmentSlot.LEGS, new ConcurrentHashMap<>());
        WORN_RENDERERS.put(EquipmentSlot.FEET, new ConcurrentHashMap<>());
    }

    private static volatile boolean initialized = false;
    private static boolean initializing = false;

    private ArmorAccessoryRegistry() {}

    private static void ensureInitialized() {
        if (initialized) return;
        synchronized (ArmorAccessoryRegistry.class) {
            if (initialized || initializing) return;
            initializing = true;
            try {
                HbmBuiltinAccessories.register();
                initialized = true;
            } finally {
                initializing = false;
            }
        }
    }

    /** Clears derived baked {@code ModelPart} caches while preserving all registrations. */
    public static void invalidateCaches() {
        for (Runnable invalidator : CACHE_INVALIDATORS) {
            invalidator.run();
        }
    }

    public static void registerCacheInvalidator(Runnable invalidator) {
        CACHE_INVALIDATORS.add(Objects.requireNonNull(invalidator, "invalidator"));
    }

    public static void registerWorn(EquipmentSlot slot, Item item, ArmorAccessoryRenderer renderer) {
        Objects.requireNonNull(slot, "slot");
        Objects.requireNonNull(item, "item");
        Objects.requireNonNull(renderer, "renderer");
        Map<Item, ArmorAccessoryRenderer> map = WORN_RENDERERS.get(slot);
        if (map == null) {
            throw new IllegalArgumentException("Unsupported armor slot: " + slot);
        }
        ensureInitialized();
        map.put(item, renderer);
    }

    public static void registerArmorMod(Item item, ArmorAccessoryRenderer renderer) {
        Objects.requireNonNull(item, "item");
        Objects.requireNonNull(renderer, "renderer");
        ensureInitialized();
        ARMOR_MOD_RENDERERS.put(item, renderer);
    }

    public static void registerWornAndMod(EquipmentSlot slot, Item item, ArmorAccessoryRenderer renderer) {
        registerWorn(slot, item, renderer);
        registerArmorMod(item, renderer);
    }

    public static void registerPlayerSpecial(@Nullable UUID uuid, @Nullable String name,
                                             PlayerAccessoryRenderer renderer) {
        Objects.requireNonNull(renderer, "renderer");
        ensureInitialized();
        if (uuid != null) {
            PLAYER_SPECIAL_BY_UUID.put(uuid, renderer);
        }
        if (name != null && !name.isEmpty()) {
            PLAYER_SPECIAL_BY_NAME.put(name, renderer);
        }
    }

    public static void registerPlayerCapeProvider(PlayerCapeProvider provider) {
        Objects.requireNonNull(provider, "provider");
        ensureInitialized();
        PLAYER_CAPE_PROVIDERS.add(provider);
    }

    @Nullable
    public static ArmorAccessoryRenderer getWornRenderer(EquipmentSlot slot, ItemStack stack) {
        if (stack.isEmpty()) return null;
        return getWornRenderer(slot, stack.getItem());
    }

    @Nullable
    public static ArmorAccessoryRenderer getWornRenderer(EquipmentSlot slot, Item item) {
        Map<Item, ArmorAccessoryRenderer> map = WORN_RENDERERS.get(slot);
        if (map == null) return null;
        ensureInitialized();
        return map.get(item);
    }

    @Nullable
    public static ArmorAccessoryRenderer getArmorModRenderer(Item item) {
        ensureInitialized();
        return ARMOR_MOD_RENDERERS.get(item);
    }

    @Nullable
    public static PlayerAccessoryRenderer getPlayerSpecialRenderer(Player player) {
        ensureInitialized();
        PlayerAccessoryRenderer byUuid = PLAYER_SPECIAL_BY_UUID.get(player.getUUID());
        if (byUuid != null) {
            return byUuid;
        }
        String name = RenderHooks.getPlayerProfileName(player);
        return name != null ? PLAYER_SPECIAL_BY_NAME.get(name) : null;
    }

    @Nullable
    public static ResourceLocation getPlayerCape(Player player) {
        ensureInitialized();
        for (PlayerCapeProvider provider : PLAYER_CAPE_PROVIDERS) {
            ResourceLocation cape = provider.getCape(player);
            if (cape != null) {
                return cape;
            }
        }
        return null;
    }
}
