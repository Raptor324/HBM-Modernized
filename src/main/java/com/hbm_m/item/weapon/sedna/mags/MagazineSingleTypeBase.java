package com.hbm_m.item.weapon.sedna.mags;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.inventory.HeldItemInventory;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.weapon.sedna.BulletConfig;
import com.hbm_m.item.weapon.sedna.ItemGunBaseNT;
import com.hbm_m.particle.SpentCasing;
import com.hbm_m.util.BobMathUtil;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** 1:1: Base class for typical magazines, i.e. ones that hold bullets, shells, grenades, etc, any ammo item. Stores a single type of BulletConfigs */
public abstract class MagazineSingleTypeBase implements IMagazine<BulletConfig> {

    public static final String KEY_MAG_COUNT = "magcount";
    public static final String KEY_MAG_TYPE = "magtype";
    public static final String KEY_MAG_PREV = "magprev";
    public static final String KEY_MAG_AFTER = "magafter";
    /** Loaded rounds that did not cost any ammo (creative, infinite ammo bag) and therefore must not be unloaded into real ammo */
    public static final String KEY_MAG_FREE = "magfree";

    public List<BulletConfig> acceptedBullets = new ArrayList<>();

    /** A number so the gun tell multiple mags apart */
    public int index;
    /** How much ammo this mag can hold */
    public int capacity;

    public MagazineSingleTypeBase(int index, int capacity) {
        this.index = index;
        this.capacity = capacity;
    }

    public MagazineSingleTypeBase addConfigs(BulletConfig... cfgs) { for (BulletConfig cfg : cfgs) acceptedBullets.add(cfg); return this; }

    @Override
    public BulletConfig getType(ItemStack stack, @Nullable Container inventory) {
        int type = getMagType(stack, index);
        if (type >= 0 && type < BulletConfig.configs.size()) {
            BulletConfig cfg = BulletConfig.configs.get(type);
            if (acceptedBullets.contains(cfg)) return cfg;
            return acceptedBullets.get(0);
        }
        return null;
    }

    @Override
    public void setType(ItemStack stack, BulletConfig type) {
        int i = BulletConfig.configs.indexOf(type);
        if (i >= 0) setMagType(stack, index, i);
    }

    @Override
    public ItemStack getIconForHUD(ItemStack stack, Player player) {
        BulletConfig config = this.getType(stack, player.getInventory());
        if (config != null) return config.ammo.toStack();
        return ItemStack.EMPTY;
    }

    @Override
    public String reportAmmoStateForHUD(ItemStack stack, Player player) {
        return getAmount(stack, player.getInventory()) + " / " + getCapacity(stack);
    }

    @Override
    public SpentCasing getCasing(ItemStack stack, @Nullable Container inventory) {
        return this.getType(stack, inventory).casing;
    }

    @Override
    public void useUpAmmo(ItemStack stack, @Nullable Container inventory, int amount) {
        // capacity 1 still empties, those launchers rely on the reload cycle (grappling hook, Fat Man)
        if (IMagazine.isCreative(inventory) && getCapacity(stack) != 1) return;
        if (!IMagazine.shouldUseUpTrenchie(inventory) && getCapacity(stack) != 1) return;
        this.setAmount(stack, this.getAmount(stack, inventory) - amount);
        IMagazine.handleAmmoBag(inventory, this.getType(stack, inventory), amount);
    }

    /** Returns true if the player has the same ammo if partially loaded, or any valid ammo if not */
    @Override
    public boolean canReload(ItemStack stack, @Nullable Container inventory) {
        if (this.getAmount(stack, inventory) >= this.getCapacity(stack)) return false;
        if (inventory == null || IMagazine.isCreative(inventory)) return true;
        BulletConfig nextConfig = getFirstConfig(stack, inventory);
        return nextConfig != null;
    }

    /** Original {@code ModItems.ammo_bag / ammo_bag_infinite} + {@code InventoryAmmoBag} (8 Plaetze im Gegenstands-NBT). */
    public static boolean isAmmoBag(ItemStack slot) {
        return slot.is(ModItems.AMMO_BAG.get()) || slot.is(ModItems.AMMO_BAG_INFINITE.get());
    }

    public static HeldItemInventory openAmmoBag(ItemStack bag) {
        return new HeldItemInventory(null, bag, 8, 64, (s, st) -> true, false, false);
    }

    public void standardReload(ItemStack stack, @Nullable Container inventory, int loadLimit) {

        if (inventory == null) {
            BulletConfig config = this.getType(stack, inventory);
            if (config == null) { config = this.acceptedBullets.get(0); this.setType(stack, config); } //fixing broken NBT
            this.setAmount(stack, this.capacity);
            return;
        }

        if (IMagazine.isCreative(inventory)) {
            loadCreative(stack, inventory, loadLimit);
            return;
        }

        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack slot = inventory.getItem(i);
            if (loadLimit <= 0) return;

            if (!slot.isEmpty()) {

                //mag is empty, assume next best type
                if (this.getAmount(stack, null) == 0) {

                    for (BulletConfig config : this.acceptedBullets) {
                        if (config.ammo.matchesRecipe(slot, true)) {
                            this.setType(stack, config);
                            int wantsToLoad = (int) Math.ceil((double) this.getCapacity(stack) / (double) config.ammoReloadCount);
                            int toLoad = BobMathUtil.min(wantsToLoad, slot.getCount(), loadLimit);
                            this.setAmount(stack, Math.min(toLoad * config.ammoReloadCount, this.capacity));
                            inventory.removeItem(i, toLoad);
                            loadLimit -= toLoad;
                            break;
                        }
                    }

                //mag has a type set, only load that
                } else {
                    BulletConfig config = this.getType(stack, null);
                    if (config == null) { config = this.acceptedBullets.get(0); this.setType(stack, config); } //fixing broken NBT

                    if (config.ammo.matchesRecipe(slot, true)) {
                        int alreadyLoaded = this.getAmount(stack, null);
                        int wantsToLoad = (int) Math.ceil((double) (this.getCapacity(stack) - alreadyLoaded) / (double) config.ammoReloadCount);
                        int toLoad = BobMathUtil.min(wantsToLoad, slot.getCount(), loadLimit);
                        this.setAmount(stack, Math.min((toLoad * config.ammoReloadCount) + alreadyLoaded, this.capacity));
                        inventory.removeItem(i, toLoad);
                        loadLimit -= toLoad;
                    }
                }

                boolean infBag = slot.is(ModItems.AMMO_BAG_INFINITE.get());
                if (isAmmoBag(slot)) {
                    HeldItemInventory bag = openAmmoBag(slot);

                    for (int j = 0; j < bag.getContainerSize(); j++) {
                        ItemStack bagslot = bag.getItem(j);

                        if (!bagslot.isEmpty()) {
                            //mag is empty, assume next best type
                            if (this.getAmount(stack, null) == 0) {

                                for (BulletConfig config : this.acceptedBullets) {
                                    if (config.ammo.matchesRecipe(bagslot, true)) {
                                        this.setType(stack, config);
                                        int wantsToLoad = (int) Math.ceil((double) this.getCapacity(stack) / (double) config.ammoReloadCount);
                                        int toLoad = BobMathUtil.min(wantsToLoad, infBag ? 9_999 : bagslot.getCount(), loadLimit);
                                        this.setAmount(stack, Math.min(toLoad * config.ammoReloadCount, this.capacity));
                                        if (!infBag) bag.removeItem(j, toLoad);
                                        else addFreeRounds(stack, this.getAmount(stack, null));
                                        loadLimit -= toLoad;
                                        break;
                                    }
                                }

                            //mag has a type set, only load that
                            } else {
                                BulletConfig config = this.getType(stack, null);
                                if (config == null) { config = this.acceptedBullets.get(0); this.setType(stack, config); } //fixing broken NBT

                                if (config.ammo.matchesRecipe(bagslot, true)) {
                                    int alreadyLoaded = this.getAmount(stack, bag);
                                    int wantsToLoad = (int) Math.ceil((double) (this.getCapacity(stack) - alreadyLoaded) / (double) config.ammoReloadCount);
                                    int toLoad = BobMathUtil.min(wantsToLoad, infBag ? 9_999 : bagslot.getCount(), loadLimit);
                                    this.setAmount(stack, Math.min((toLoad * config.ammoReloadCount) + alreadyLoaded, this.capacity));
                                    if (!infBag) bag.removeItem(j, toLoad);
                                    else addFreeRounds(stack, this.getAmount(stack, null) - alreadyLoaded);
                                    loadLimit -= toLoad;
                                }
                            }
                        }
                    }
                    bag.setChanged();
                }
            }
        }
    }

    /** Issue #242: what a creative player loads - the type already in the mag, else ammo from the inventory, else the last used type, else the gun's default */
    protected BulletConfig getCreativeConfig(ItemStack stack, Container inventory) {
        BulletConfig loaded = getLoadedConfig(stack);
        if (this.getAmount(stack, null) > 0) return loaded != null ? loaded : this.acceptedBullets.get(0);

        BulletConfig first = getFirstConfig(stack, inventory);
        if (first != null) return first;
        if (loaded != null) return loaded;

        if (stack.getItem() instanceof ItemGunBaseNT gun) {
            ItemStack def = gun.getDefaultAmmo();
            for (BulletConfig config : this.acceptedBullets) if (config.ammo.matchesRecipe(def, true)) return config;
        }
        return this.acceptedBullets.get(0);
    }

    protected void loadCreative(ItemStack stack, Container inventory, int loadLimit) {
        BulletConfig config = getCreativeConfig(stack, inventory);
        int before = this.getAmount(stack, null);
        this.setType(stack, config);
        this.setAmount(stack, (int) Math.min(before + (long) loadLimit * config.ammoReloadCount, this.getCapacity(stack)));
        addFreeRounds(stack, this.getAmount(stack, null) - before);
    }

    @Override
    public void primeCreative(ItemStack stack, Container inventory) {
        if (this.getAmount(stack, null) > 0 || this.getCapacity(stack) == 1) return;
        loadCreative(stack, inventory, this.getCapacity(stack));
    }

    /** The config saved in the NBT, null if this mag doesn't accept it (broken NBT, never loaded) */
    @Nullable
    private BulletConfig getLoadedConfig(ItemStack stack) {
        int type = getMagType(stack, index);
        if (type < 0 || type >= BulletConfig.configs.size()) return null;
        BulletConfig config = BulletConfig.configs.get(type);
        return acceptedBullets.contains(config) ? config : null;
    }

    protected int getFreeRounds(ItemStack stack) { return ItemGunBaseNT.getValueInt(stack, KEY_MAG_FREE + index); }
    protected void addFreeRounds(ItemStack stack, int amount) {
        if (amount > 0) ItemGunBaseNT.setValueInt(stack, KEY_MAG_FREE + index, getFreeRounds(stack) + amount);
    }

    /**
     * Issue #232. Only whole ammo items are returned; a started item (fuel canister, capacitor) remains in the mag,
     * rounds that were loaded for free are discarded.
     */
    @Override
    public boolean unload(ItemStack stack, Player player) {
        int amount = this.getAmount(stack, null);
        BulletConfig config = getLoadedConfig(stack);
        if (amount <= 0 || config == null) return false;

        int free = Math.min(amount, getFreeRounds(stack));
        int perItem = Math.max(config.ammoReloadCount, 1);
        int items = (amount - free) / perItem;
        int remaining = (amount - free) % perItem;
        if (items <= 0 && free <= 0) return false;

        ItemGunBaseNT.setValueInt(stack, KEY_MAG_FREE + index, 0);
        this.setAmount(stack, remaining);
        this.setAmountBeforeReload(stack, remaining);
        this.setAmountAfterReload(stack, remaining); // otherwise the next reload would eject casings for these rounds

        while (items > 0) {
            ItemStack ammo = new ItemStack(config.ammo.getItem());
            if (ammo.isEmpty()) break;
            int count = Math.min(items, ammo.getMaxStackSize());
            ammo.setCount(count);
            items -= count;
            player.getInventory().placeItemBackInInventory(ammo); // drops what doesn't fit
        }
        return true;
    }

    /** Returns the config of the first potential loadable round, either what's already chambered or the first valid one if empty */
    @Nullable
    public BulletConfig getFirstConfig(ItemStack stack, @Nullable Container inventory) {
        if (inventory == null) return null;

        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack slot = inventory.getItem(i);

            if (!slot.isEmpty()) {
                if (this.getAmount(stack, null) == 0) {
                    for (BulletConfig config : this.acceptedBullets) {
                        if (config.ammo.matchesRecipe(slot, true)) return config;
                    }
                } else {
                    BulletConfig config = this.getType(stack, null);
                    if (config == null) { config = this.acceptedBullets.get(0); this.setType(stack, config); }
                    if (config.ammo.matchesRecipe(slot, true)) return config;
                }

                if (isAmmoBag(slot)) {
                    HeldItemInventory bag = openAmmoBag(slot);

                    for (int j = 0; j < bag.getContainerSize(); j++) {
                        ItemStack bagslot = bag.getItem(j);

                        if (!bagslot.isEmpty()) {
                            if (this.getAmount(stack, null) == 0) {
                                for (BulletConfig config : this.acceptedBullets) {
                                    if (config.ammo.matchesRecipe(bagslot, true)) return config;
                                }
                            } else {
                                BulletConfig config = this.getType(stack, null);
                                if (config == null) { config = this.acceptedBullets.get(0); this.setType(stack, config); }
                                if (config.ammo.matchesRecipe(bagslot, true)) return config;
                            }
                        }
                    }
                }
            }
        }

        return null;
    }

    @Override public void initNewType(ItemStack stack, @Nullable Container inventory) {
        if (inventory == null) return;
        BulletConfig nextConfig = IMagazine.isCreative(inventory) ? getCreativeConfig(stack, inventory) : getFirstConfig(stack, inventory);
        if (nextConfig != null) {
            int i = BulletConfig.configs.indexOf(nextConfig);
            setMagType(stack, index, i);
        }
    }

    @Override public int getCapacity(ItemStack stack) { return capacity; }
    @Override public int getAmount(ItemStack stack, @Nullable Container inventory) { return getMagCount(stack, index); }
    @Override public void setAmount(ItemStack stack, int amount) {
        amount = Math.max(amount, 0);
        setMagCount(stack, index, amount);
        if (getFreeRounds(stack) > amount) ItemGunBaseNT.setValueInt(stack, KEY_MAG_FREE + index, amount);
    }

    @Override public void setAmountBeforeReload(ItemStack stack, int amount) { ItemGunBaseNT.setValueInt(stack, KEY_MAG_PREV + index, amount); }
    @Override public int getAmountBeforeReload(ItemStack stack) { return ItemGunBaseNT.getValueInt(stack, KEY_MAG_PREV + index); }
    @Override public void setAmountAfterReload(ItemStack stack, int amount) { ItemGunBaseNT.setValueInt(stack, KEY_MAG_AFTER + index, amount); }
    @Override public int getAmountAfterReload(ItemStack stack) { return ItemGunBaseNT.getValueInt(stack, KEY_MAG_AFTER + index); }

    // MAG TYPE //
    public static int getMagType(ItemStack stack, int index) { return ItemGunBaseNT.getValueInt(stack, KEY_MAG_TYPE + index); }
    public static void setMagType(ItemStack stack, int index, int value) { ItemGunBaseNT.setValueInt(stack, KEY_MAG_TYPE + index, value); }

    // MAG COUNT //
    public static int getMagCount(ItemStack stack, int index) { return ItemGunBaseNT.getValueInt(stack, KEY_MAG_COUNT + index); }
    public static void setMagCount(ItemStack stack, int index, int value) { ItemGunBaseNT.setValueInt(stack, KEY_MAG_COUNT + index, value); }
}
