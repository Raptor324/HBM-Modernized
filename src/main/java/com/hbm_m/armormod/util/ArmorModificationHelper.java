package com.hbm_m.armormod.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// Хелпер для управления модификациями брони: сохранение/загрузка из NBT,
// применение атрибутов, вычисление защиты от радиации и т.п.
import com.google.common.collect.Multimap;
import com.hbm_m.armormod.item.ItemArmorMod;
import com.hbm_m.armormod.item.ItemModBattery;
import com.hbm_m.armormod.item.ItemModCladding;
import com.hbm_m.hazard.HazardSystem;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.platform.PlatformHooks;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.Container;
import com.hbm_m.platform.StackNbt;
//? if >= 1.21.1 {
/*import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.item.component.ItemAttributeModifiers;
*///?}

public class ArmorModificationHelper {

    // Типы слотов модификаций (как в оригинальном ArmorModHandler)
    public static final int helmet_only = 0;
    public static final int plate_only = 1;
    public static final int legs_only = 2;
    public static final int boots_only = 3;
    public static final int servos = 4;
    public static final int cladding = 5;
    public static final int kevlar = 6;
    public static final int extra = 7;
    public static final int battery = 8;

    public static final int MOD_SLOTS = 9;

    /** Original {@code ArmorModHandler.UUIDs}, Index = armorType (0 Helm ... 3 Stiefel). */
    public static final UUID[] UUIDs = new UUID[] {
            UUID.fromString("8d6e5c77-133e-4056-9c80-a9e42a1a0b65"),
            UUID.fromString("b1b7ee0e-1d14-4400-8037-f7f2e02f21ca"),
            UUID.fromString("30b50d2a-4858-4e5b-88d4-3e3612224238"),
            UUID.fromString("426ee0d0-7587-4697-aaef-4772ab202e78")
    };

    /** Original {@code ArmorModHandler.fixedUUIDs}. */
    public static final UUID[] fixedUUIDs = new UUID[] {
            UUID.fromString("e572caf4-3e65-4152-bc79-c4d4048cbd29"),
            UUID.fromString("bed30902-8a6a-4769-9f65-2a9b67469fff"),
            UUID.fromString("baebf7b3-1eda-4a14-b233-068e2493e9a2"),
            UUID.fromString("28016c1b-d992-4324-9409-a9f9f0ffb85c")
    };

    public static final String MOD_COMPOUND_KEY = "hbm_armor_mods";
    public static final String MOD_SLOT_KEY_PREFIX = "mod_slot_";
    public static final String MODIFIER_MARKER_KEY = "hbm_mod_attribute";

    // Уникальные UUID для идентификации наших модификаторов (расширено)
    public static final Map<Integer, UUID> MODIFIER_UUIDS = Map.of(
            0, UUID.fromString("8d6e5c77-133e-4056-9c80-a9e42a1a0b65"), // helmet
            1, UUID.fromString("b1b7ee0e-1d14-4400-8037-f7f2e02f21ca"), // chest
            2, UUID.fromString("30b50d2a-4858-4e5b-88d4-3e3612224238"), // legs
            3, UUID.fromString("426ee0d0-7587-4697-aaef-4772ab202e78"),  // feet
            4, UUID.fromString("e572caf4-3e65-4152-bc79-c4d4048cbd29"),  // servos
            5, UUID.fromString("bed30902-8a6a-4769-9f65-2a9b67469fff"),  // cladding
            6, UUID.fromString("baebf7b3-1eda-4a14-b233-068e2493e9a2"),  // kevlar
            7, UUID.fromString("28016c1b-d992-4324-9409-a9f9f0ffb85c"),  // extra
            8, UUID.fromString("f1c2d3e4-a5b6-4c7d-8e9f-0a1b2c3d4e5f")   // battery
    );

    /**
     * Проверяет, можно ли применить модификацию к данной броне
     * @param armor Броня для проверки
     * @param mod Модификация для проверки
     * @return true если модификацию можно применить
     */
    public static boolean isApplicable(ItemStack armor, ItemStack mod) {
        if (armor.isEmpty() || mod.isEmpty()) {
            return false;
        }

        if (!(armor.getItem() instanceof ArmorItem)) {
            return false;
        }

        if (!(mod.getItem() instanceof ItemArmorMod modItem)) {
            return false;
        }

        // Original ArmorModHandler.isApplicable: armorType gegen die vier Flags der Mod.
        int type = ItemArmorMod.armorType(armor);
        return (type == 0 && modItem.helmet) || (type == 1 && modItem.chestplate) || (type == 2 && modItem.leggings) || (type == 3 && modItem.boots);
    }

    /**
     * Применяет модификацию к броне
     * @param armor Броня для модификации
     * @param mod Модификация для применения
     */
    public static void applyMod(ItemStack armor, ItemStack mod) {
        if (!isApplicable(armor, mod)) {
            return;
        }

        if (!(mod.getItem() instanceof ItemArmorMod modItem)) {
            return;
        }

        CompoundTag modsTag = StackNbt.getCompound(armor, MOD_COMPOUND_KEY);

        // Сохраняем ItemStack модификации в NBT
        CompoundTag modTag = StackNbt.save(mod, new CompoundTag(), PlatformHooks.bestEffortProvider());

        int slot = modItem.type;
        modsTag.put(MOD_SLOT_KEY_PREFIX + slot, modTag);
        StackNbt.put(armor, MOD_COMPOUND_KEY, modsTag);
        rebuildAttributeModifiers(armor);
        onPoweredArmorModsChanged(armor);
    }

    /** Lightweight NBT-only update for an already-installed mod (e.g. jetpack fuel tick) without rebuilding attributes/caps. */
    public static void updateModStack(ItemStack armor, ItemStack mod) {
        if (armor.isEmpty() || mod.isEmpty() || !(mod.getItem() instanceof ItemArmorMod modItem)) {
            return;
        }
        CompoundTag modsTag = StackNbt.getCompound(armor, MOD_COMPOUND_KEY);
        CompoundTag modTag = StackNbt.save(mod, new CompoundTag(), PlatformHooks.bestEffortProvider());
        modsTag.put(MOD_SLOT_KEY_PREFIX + modItem.type, modTag);
        StackNbt.put(armor, MOD_COMPOUND_KEY, modsTag);
    }

    /**
     * Удаляет модификацию из указанного слота
     * @param armor Броня
     * @param slot Слот для очистки
     */
    public static void removeMod(ItemStack armor, int slot) {
        if (armor.isEmpty()) {
            return;
        }

        CompoundTag armorTag = StackNbt.copy(armor);
        if (armorTag == null || !armorTag.contains(MOD_COMPOUND_KEY)) {
            return;
        }

        CompoundTag modsTag = armorTag.getCompound(MOD_COMPOUND_KEY);
        modsTag.remove(MOD_SLOT_KEY_PREFIX + slot);

        // On 1.21.1 getItemTag returns a COPY (data.copyTag()), so the edit has to be written back
        // through PlatformHooks the way applyMod does. Without the write, removing a mod was a
        // silent no-op: the player got both the mod item and the armour with the mod still on it.
        if (modsTag.isEmpty()) {
            StackNbt.removeKey(armor, MOD_COMPOUND_KEY);
        } else {
            StackNbt.put(armor, MOD_COMPOUND_KEY, modsTag);
        }
        rebuildAttributeModifiers(armor);
        onPoweredArmorModsChanged(armor);
    }

    /**
     * Проверяет, есть ли модификации у брони
     * @param armor Броня для проверки
     * @return true если есть модификации
     */
    public static boolean hasMods(ItemStack armor) {
        if (armor.isEmpty()) {
            return false;
        }

        CompoundTag armorTag = StackNbt.read(armor);
        return armorTag != null && armorTag.contains(MOD_COMPOUND_KEY, Tag.TAG_COMPOUND);
    }

    /**
     * Множитель ёмкости от установленного мода батареи (1.0 = без мода).
     * Аналог {@code ItemModBattery.mod} в 1.7.10 {@code ArmorFSBPowered#getMaxCharge}.
     */
    public static double getBatteryCapacityMultiplier(ItemStack armorStack) {
        if (armorStack.isEmpty()) {
            return 1.0D;
        }
        ItemStack batteryMod = pryMod(armorStack, battery);
        if (batteryMod.isEmpty()) {
            return 1.0D;
        }
        if (batteryMod.getItem() instanceof ItemModBattery batteryItem) {
            return batteryItem.mod;
        }
        return 1.0D;
    }

    /** После смены мода батареи: обновить capability и обрезать charge (как при закрытии стола). */
    public static void onPoweredArmorModsChanged(ItemStack armorStack) {
        if (!(armorStack.getItem() instanceof com.hbm_m.powerarmor.ModArmorFSBPowered powered)) {
            return;
        }
        //? if forge {
        armorStack.invalidateCaps();
        //?} elif neoforge {
        /*// NeoForge fragt Item-Capabilities bei jedem Zugriff neu ab (ModCapabilities.registerEnergyItem) - nichts zu invalidieren.
        *///?}
        long newMaxCapacity = powered.getMaxCharge(armorStack);
        long currentCharge = powered.getCharge(armorStack);
        if (currentCharge > newMaxCapacity) {
            powered.setCharge(armorStack, newMaxCapacity);
        }
    }

    private static final String[] MOD_SLOT_KEYS = {
            MOD_SLOT_KEY_PREFIX + 0, MOD_SLOT_KEY_PREFIX + 1, MOD_SLOT_KEY_PREFIX + 2,
            MOD_SLOT_KEY_PREFIX + 3, MOD_SLOT_KEY_PREFIX + 4, MOD_SLOT_KEY_PREFIX + 5,
            MOD_SLOT_KEY_PREFIX + 6, MOD_SLOT_KEY_PREFIX + 7, MOD_SLOT_KEY_PREFIX + 8
    };

    private static final Map<String, net.minecraft.world.item.Item> MOD_ITEM_ID_CACHE =
            new java.util.concurrent.ConcurrentHashMap<>();

    private static net.minecraft.world.item.Item resolveCachedItem(String idStr) {
        net.minecraft.world.item.Item cached = MOD_ITEM_ID_CACHE.get(idStr);
        if (cached != null) {
            return cached;
        }
        ResourceLocation rl = ResourceLocation.tryParse(idStr);
        if (rl == null) {
            return net.minecraft.world.item.Items.AIR;
        }
        net.minecraft.world.item.Item resolved = BuiltInRegistries.ITEM.getOptional(rl)
                .orElse(net.minecraft.world.item.Items.AIR);
        // Only cache valid registered items so arbitrary/invalid NBT strings cannot grow the map unboundedly.
        if (resolved != net.minecraft.world.item.Items.AIR) {
            MOD_ITEM_ID_CACHE.put(idStr, resolved);
        }
        return resolved;
    }

    /** Fast guard to skip non-armor stacks and stacks without NBT/CUSTOM_DATA before allocating lambdas or reading tags. */
    public static boolean canHaveMods(ItemStack armor) {
        return !armor.isEmpty() && armor.getItem() instanceof ArmorItem && StackNbt.has(armor);
    }

    /**
     * Hot-path visitor over installed armor modifications (e.g., render layers).
     * Zero-copy on 1.20.1/1.21.1; on MC 26.3 {@code StackNbt.read} copies {@code CUSTOM_DATA} only when
     * {@link #canHaveMods(ItemStack)} holds. Peeks the {@code "id"} field before calling {@link StackNbt#parse}.
     */
    public static <R> void forEachInstalledMod(
            ItemStack armor,
            java.util.function.Function<net.minecraft.world.item.Item, R> rendererLookup,
            java.util.function.Predicate<R> needsStack,
            java.util.function.BiConsumer<R, ItemStack> consumer) {
        if (!canHaveMods(armor)) {
            return;
        }
        CompoundTag armorTag = StackNbt.read(armor);
        if (armorTag == null || !armorTag.contains(MOD_COMPOUND_KEY, Tag.TAG_COMPOUND)) {
            return;
        }
        CompoundTag modsTag = armorTag.getCompound(MOD_COMPOUND_KEY);
        for (int i = 0; i < MOD_SLOTS; i++) {
            String key = MOD_SLOT_KEYS[i];
            if (!modsTag.contains(key, Tag.TAG_COMPOUND)) {
                continue;
            }
            CompoundTag modTag = modsTag.getCompound(key);
            String idStr = modTag.getString("id");
            if (idStr.isEmpty()) {
                continue;
            }
            net.minecraft.world.item.Item item = resolveCachedItem(idStr);
            if (item == net.minecraft.world.item.Items.AIR) {
                continue;
            }
            R renderer = rendererLookup.apply(item);
            if (renderer == null) {
                continue;
            }
            ItemStack modStack = needsStack.test(renderer)
                    ? StackNbt.parse(modTag.copy(), PlatformHooks.bestEffortProvider())
                    : ItemStack.EMPTY;
            if (modStack == null) {
                modStack = ItemStack.EMPTY;
            }
            consumer.accept(renderer, modStack);
        }
    }

    /**
     * Получает все модификации из брони
     * @param armor Броня
     * @return Массив ItemStack модификаций
     */
    public static ItemStack[] pryMods(ItemStack armor) {
        // Пустые слоты всегда EMPTY, а не null: вызыватели не обязаны проверять на null.
        ItemStack[] slots = new ItemStack[MOD_SLOTS];
        for (int i = 0; i < MOD_SLOTS; i++) {
            slots[i] = ItemStack.EMPTY;
        }

        if (armor.isEmpty()) {
            return slots;
        }

        CompoundTag armorTag = StackNbt.read(armor);
        if (armorTag == null || !armorTag.contains(MOD_COMPOUND_KEY, Tag.TAG_COMPOUND)) {
            return slots;
        }

        CompoundTag modsTag = armorTag.getCompound(MOD_COMPOUND_KEY);

        for (int i = 0; i < MOD_SLOTS; i++) {
            String key = MOD_SLOT_KEYS[i];
            if (modsTag.contains(key, Tag.TAG_COMPOUND)) {
                // Copy sub-compound so 1.20.1 ItemStack.of(...) never aliases the parent armor's live NBT.
                ItemStack parsed = StackNbt.parse(modsTag.getCompound(key).copy(), PlatformHooks.bestEffortProvider());
                slots[i] = parsed == null ? ItemStack.EMPTY : parsed;
            } else {
                // Пустые слоты — EMPTY, а не null: вызыватели (GasMaskLayer и др.) не обязаны проверять на null.
                slots[i] = ItemStack.EMPTY;
            }
        }

        return slots;
    }

    /**
     * Получает модификацию из конкретного слота
     * @param armor Броня
     * @param slot Слот
     * @return ItemStack модификации или пустой стек
     */
    public static ItemStack pryMod(ItemStack armor, int slot) {
        if (armor.isEmpty()) {
            return ItemStack.EMPTY;
        }

        CompoundTag armorTag = StackNbt.read(armor);
        if (armorTag == null || !armorTag.contains(MOD_COMPOUND_KEY, Tag.TAG_COMPOUND)) {
            return ItemStack.EMPTY;
        }

        CompoundTag modsTag = armorTag.getCompound(MOD_COMPOUND_KEY);
        String key = slot >= 0 && slot < MOD_SLOT_KEYS.length ? MOD_SLOT_KEYS[slot] : MOD_SLOT_KEY_PREFIX + slot;

        if (modsTag.contains(key, Tag.TAG_COMPOUND)) {
            // Copy sub-compound so 1.20.1 ItemStack.of(...) never aliases the parent armor's live NBT.
            ItemStack parsed = StackNbt.parse(modsTag.getCompound(key).copy(), PlatformHooks.bestEffortProvider());
            return parsed == null ? ItemStack.EMPTY : parsed;
        }

        return ItemStack.EMPTY;
    }

    public static void loadModsIntoTable(ItemStack armorStack, Container tableInventory) {
        // Очищаем стол перед загрузкой
        for (int i = 0; i < tableInventory.getContainerSize(); i++) {
            tableInventory.setItem(i, ItemStack.EMPTY);
        }

        CompoundTag armorTagForMods = StackNbt.copy(armorStack);
        if (armorTagForMods == null || !armorTagForMods.contains(MOD_COMPOUND_KEY)) {
            return;
        }

        CompoundTag mods = armorTagForMods.getCompound(MOD_COMPOUND_KEY);
        for (int i = 0; i < MOD_SLOTS; i++) { // 9 слотов модов
            String key = MOD_SLOT_KEYS[i];
            if (mods.contains(key)) {
                ItemStack modStack = StackNbt.parse(mods.getCompound(key), PlatformHooks.bestEffortProvider());
                tableInventory.setItem(i, modStack);
            }
        }
    }


    public static void saveTableToArmor(ItemStack armorStack, Container tableInventory, Player player) {
        if (player != null && player.level().isClientSide) {
            return;
        }
        if (!(armorStack.getItem() instanceof ArmorItem armorItem)) {
            return;
        }

        // ШАГ 1: СОХРАНЕНИЕ КОНФИГУРАЦИИ МОДОВ В NBT (CUSTOM_DATA на 1.21.1).
        // Этот тег — источник правды о том, какие моды установлены (читается pryMod/loadMods).
        StackNbt.edit(armorStack, mainTag -> {
            CompoundTag modsCompound = new CompoundTag();
            for (int i = 0; i < 9; i++) {
                ItemStack modStack = tableInventory.getItem(i);
                if (modStack.isEmpty()) {
                    modStack = pryMod(armorStack, i);
                }
                if (!modStack.isEmpty()) {
                    modsCompound.put(MOD_SLOT_KEY_PREFIX + i, StackNbt.save(modStack, new CompoundTag(), player != null ? player.level().registryAccess() : PlatformHooks.bestEffortProvider()));
                }
            }
            if (modsCompound.isEmpty()) {
                mainTag.remove(MOD_COMPOUND_KEY);
            } else {
                mainTag.put(MOD_COMPOUND_KEY, modsCompound);
            }
        });

        // ШАГ 2: ПЕРЕСБОРКА АТРИБУТОВ по только что записанному NBT.
        rebuildAttributeModifiers(armorStack);

        // ШАГ 3: ОБРЕЗАНИЕ ЗАРЯДА / capability (силовая броня)
        onPoweredArmorModsChanged(armorStack);
    }

    /**
     * Rebuilds the armour's attribute modifiers from the mods stored in its NBT. Called on every
     * apply/remove so the effect is there no matter how the armour leaves the table (cursor pickup,
     * shift-click or closing the GUI) - before, only closing the GUI rebuilt them.
     */
    public static void rebuildAttributeModifiers(ItemStack armorStack) {
        if (!(armorStack.getItem() instanceof ArmorItem armorItem)) {
            return;
        }
        // 1.20.1: атрибуты живут в NBT-теге "AttributeModifiers" прямо на стаке.
        // 1.21.1: атрибуты живут в DataComponents.ATTRIBUTE_MODIFIERS (immutable record).
        //? if < 1.21.1 {
        StackNbt.edit(armorStack, mainTag -> {
            ListTag preservedModifiers = new ListTag();

            // 2a: Сохраняем немаркированные (ванильные) модификаторы.
            if (mainTag.contains("AttributeModifiers", Tag.TAG_LIST)) {
                ListTag currentModifiers = mainTag.getList("AttributeModifiers", Tag.TAG_COMPOUND);
                for (Tag tag : currentModifiers) {
                    if (tag instanceof CompoundTag compoundTag) {
                        if (!compoundTag.getBoolean(MODIFIER_MARKER_KEY)) {
                            preservedModifiers.add(tag.copy());
                        }
                    }
                }
            } else {
                // Нет тега — добавляем ванильные по умолчанию для этого слота.
                Multimap<Attribute, AttributeModifier> defaultModifiers = armorItem.getDefaultAttributeModifiers(armorItem.getEquipmentSlot());
                for (Map.Entry<Attribute, AttributeModifier> entry : defaultModifiers.entries()) {
                    CompoundTag modifierTag = entry.getValue().save();
                    var key = BuiltInRegistries.ATTRIBUTE.getKey(entry.getKey());
                    if (key == null) continue;
                    modifierTag.putString("AttributeName", key.toString());
                    modifierTag.putString("Slot", armorItem.getEquipmentSlot().getName());
                    preservedModifiers.add(modifierTag);
                }
            }

            // 2b: Добавляем атрибуты от наших модов с маркером.
            for (ItemStack modStack : pryMods(armorStack)) {
                if (modStack.getItem() instanceof ItemArmorMod mod) {
                    if (isApplicable(armorStack, modStack)) {
                        Multimap<Attribute, AttributeModifier> modModifiers = mod.getModifiers(armorStack);
                        if (modModifiers != null) {
                            for (Map.Entry<Attribute, AttributeModifier> entry : modModifiers.entries()) {
                                CompoundTag modifierTag = entry.getValue().save();
                                var key = BuiltInRegistries.ATTRIBUTE.getKey(entry.getKey());
                                if (key == null) continue;
                                modifierTag.putString("AttributeName", key.toString());
                                modifierTag.putString("Slot", armorItem.getEquipmentSlot().getName());
                                modifierTag.putBoolean(MODIFIER_MARKER_KEY, true);
                                preservedModifiers.add(modifierTag);
                            }
                        }
                    }
                }
            }

            mainTag.put("AttributeModifiers", preservedModifiers);
        });
        //?} else {
        /*// 1.21.1: атрибуты живут в DataComponents.ATTRIBUTE_MODIFIERS (immutable ItemAttributeModifiers).
        // Стратегия: начать с текущего компонента, удалить все ранее добавленные HBM-мод-модификаторы
        // (по id-префиксу "am_", который PlatformHooks.attributeModifier ставит на 1.21.1),
        // затем добавить свежие от установленных модов.
        ItemAttributeModifiers current = armorStack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        // A plain ArmorItem carries no ATTRIBUTE_MODIFIERS component - its armour and toughness come
        // from the item defaults, and vanilla only falls back to those while the component's list is
        // empty. Writing the component below therefore replaced the piece's own armour with just the
        // mod modifiers, so installing any mod dropped the armour to 0. The 1.20.1 branch above
        // re-adds the defaults in exactly this case; this one never did.
        ItemAttributeModifiers baseDefaults = armorItem.getDefaultAttributeModifiers(armorStack);
        if (current.modifiers().isEmpty()) {
            current = baseDefaults;
        }
        ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder();
        for (ItemAttributeModifiers.Entry entry : current.modifiers()) {
            if (!isHbmModAttribute(entry) || baseDefaults.modifiers().contains(entry)) {
                builder.add(entry.attribute(), entry.modifier(), entry.slot());
            }
        }
        EquipmentSlotGroup slotGroup = EquipmentSlotGroup.bySlot(armorItem.getEquipmentSlot());
        for (ItemStack modStack : pryMods(armorStack)) {
            if (modStack.getItem() instanceof ItemArmorMod mod) {
                if (isApplicable(armorStack, modStack)) {
                    Multimap<Holder<Attribute>, AttributeModifier> modModifiers = mod.getModifiers(armorStack);
                    if (modModifiers != null) {
                        for (Map.Entry<Holder<Attribute>, AttributeModifier> entry : modModifiers.entries()) {
                            builder.add(entry.getKey(), entry.getValue(), slotGroup);
                        }
                    }
                }
            }
        }
        armorStack.set(DataComponents.ATTRIBUTE_MODIFIERS, builder.build());
        *///?}
    }

    //? if >= 1.21.1 {
    /*/// true если запись атрибута — наш HBM-mod модификатор (id имеет префикс "am_",
    /// который PlatformHooks.attributeModifier ставит при конструировании на 1.21.1).
    /// Используется для дедупликации при перезаписи таблицы модов.
    private static boolean isHbmModAttribute(ItemAttributeModifiers.Entry entry) {
        ResourceLocation id = entry.modifier().id();
        return id != null && id.getNamespace().equals(RefStrings.MODID) && id.getPath().startsWith("am_");
    }
    *///?}

    /** Записывает моды из стола в NBT брони (вызывать перед изъятием брони или закрытием GUI). */
    public static void flushTableToArmor(ItemStack armorStack, Container tableInventory, Player player) {
        if (!armorStack.isEmpty() && armorStack.getItem() instanceof ArmorItem) {
            saveTableToArmor(armorStack, tableInventory, player);
        }
    }
    /**
     * Читает NBT-тег брони и возвращает список установленных модов.
     * @param armorStack Стак брони для проверки.
     * @return Список ItemStack'ов модов или пустой список, если модов нет.
     */
    public static List<ItemStack> getModsFromArmor(ItemStack armorStack) {
        CompoundTag armorTagForList = StackNbt.copy(armorStack);
        if (armorTagForList == null || !armorTagForList.contains(MOD_COMPOUND_KEY, 10)) {
            return Collections.emptyList();
        }

        CompoundTag modsCompound = armorTagForList.getCompound(MOD_COMPOUND_KEY);
        if (modsCompound.isEmpty()) {
            return Collections.emptyList();
        }

        List<ItemStack> modsList = new ArrayList<>();
        for (int i = 0; i < 9; i++) { // Проверяем все 9 слотов
            String key = MOD_SLOT_KEY_PREFIX + i;
            if (modsCompound.contains(key)) {
                ItemStack modStack = StackNbt.parse(modsCompound.getCompound(key), PlatformHooks.bestEffortProvider());
                if (!modStack.isEmpty()) {
                    modsList.add(modStack);
                }
            }
        }
        return modsList;
    }

    // Вычисляет СУММАРНУЮ абсолютную защиту от радиации для стака брони со всеми модами.
    
    public static float getTotalAbsoluteRadProtection(ItemStack armorStack) {
        if (!(armorStack.getItem() instanceof ArmorItem)) {
            return 0.0f;
        }
        
        // 1. Получаем базовую защиту от самой брони
        float totalProtection = HazardSystem.getArmorProtection(armorStack);

        // 2. Добавляем защиту от каждого установленного мода
        List<ItemStack> mods = getModsFromArmor(armorStack);
        for (ItemStack modStack : mods) {
            if (modStack.getItem() instanceof ItemModCladding radMod) {
                totalProtection += (float) radMod.rad;
            }
        }
        
        return totalProtection;
    }

    // Конвертирует абсолютное значение защиты в процент.

    public static float convertAbsoluteToPercent(float absoluteValue) {
        if (absoluteValue <= 0) return 0.0f;
        // Наша формула: 1 - e^(-2.3 * x)
        return (float) (1.0 - Math.exp(-2.35 * absoluteValue));
    }
}