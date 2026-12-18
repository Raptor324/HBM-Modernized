package com.hbm_m.blockentity.machines;

import com.hbm_m.platform.PlatformHooks;


import java.util.Map;
import java.util.Optional;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.menu.MachineShredderMenu;
import com.hbm_m.item.ModItems;
import com.hbm_m.inventory.material.MaterialShapes;
import com.hbm_m.inventory.material.Mats;
import com.hbm_m.item.industrial.ItemBlades;
import com.hbm_m.item.material.ItemScraps;
import com.hbm_m.item.material.MaterialShape;
import com.hbm_m.item.material.ModMaterialItems;
import com.hbm_m.item.material.ModMaterials;
import com.hbm_m.recipe.ShredderRecipe;
import com.hbm_m.platform.recipe.RecipeHooks;
import com.hbm_m.platform.recipe.RecipeInputWrapper;
import com.hbm_m.sound.ClientSoundBootstrap;

import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import com.hbm_m.platform.StackNbt;

public class MachineShredderBlockEntity extends BaseMachineBlockEntity {

    private static final String SHREDDER_SOUND_INSTANCE = "com.hbm_m.sound.ShredderSoundInstance";

    private static final int BATTERY_SLOT = 29;
    private static final int TOTAL_SLOTS = 30;

    private static final int INPUT_START = 0;
    private static final int INPUT_END = 8;
    private static final int OUTPUT_START = 9;
    private static final int OUTPUT_END = 26;
    private static final int BLADE_LEFT = 27;
    private static final int BLADE_RIGHT = 28;

    public static final long MAX_POWER = 10_000L;
    private static final long MAX_RECEIVE = MAX_POWER; // Original IEnergyReceiverMK2: Ladetempo = Speichergroesse
    public static final int PROCESSING_SPEED = 60;
    private static final long ENERGY_PER_TICK = 5L; 

    private int progress = 0;
    /** Original {@code soundCycle}: alle 50 Arbeitsticks ein Lorengeraeusch (Tonhoehe 0.75). */
    private int soundCycle = 0;
    private boolean isActive = false;
    private boolean clientIsActive = false;

    /** Кэш скана рецептов измельчения: сигнатура = фингерпринт входного стака (включая damage). */
    private final com.hbm_m.recipe.index.CachedRecipeResolver<ShredderRecipe> recipeResolver =
            new com.hbm_m.recipe.index.CachedRecipeResolver<>();
    private int syncCounter = 0;
    private static final int SYNC_INTERVAL = 20;

    private final ContainerData containerData = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> progress;
                case 1 -> PROCESSING_SPEED;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            // read-only
        }

        @Override
        public int getCount() {
            return 2;
        }
    };

    public MachineShredderBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SHREDDER.get(), pos, state, TOTAL_SLOTS, MAX_POWER, MAX_RECEIVE);
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.hbm_m.shredder");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (slot >= INPUT_START && slot <= INPUT_END) {
            return !(stack.getItem() instanceof ItemBlades);
        }
        if (slot >= OUTPUT_START && slot <= OUTPUT_END) {
            return false;
        }
        if (slot == BLADE_LEFT || slot == BLADE_RIGHT) {
            return stack.getItem() instanceof ItemBlades;
        }
        if (slot == BATTERY_SLOT) {
            return isEnergyProviderItem(stack);
        }
        return false;
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new MachineShredderMenu(containerId, playerInventory, this, containerData);
    }

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putInt("progress", progress);
        tag.putBoolean("active", isActive);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        progress = tag.getInt("progress");
        if (tag.contains("active")) {
            isActive = tag.getBoolean("active");
            clientIsActive = isActive;
        } else {
            isActive = false;
            clientIsActive = false;
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && level.isClientSide) {
            ClientSoundBootstrap.stopSound(level, worldPosition);
        }
    }

    public void drops() {
        SimpleContainer container = new SimpleContainer(inventory.getSlots());
        for (int i = 0; i < inventory.getSlots(); i++) {
            container.setItem(i, inventory.getStackInSlot(i));
        }
        Containers.dropContents(this.level, this.worldPosition, container);
    }

    // ==================== TICK LOGIC ====================

    public static void tick(Level level, BlockPos pos, BlockState state, MachineShredderBlockEntity blockEntity) {
        if (level.isClientSide()) {
            blockEntity.clientTick();
        } else {
            blockEntity.serverTick(level, pos);
        }
    }
@OnlyIn(Dist.CLIENT)

    private void clientTick() {
        // Original: kein Dauerklang, das Geraeusch kommt serverseitig (siehe serverTick)
    }

    private Object newShredderSoundInstance() {
        try {
            return Class.forName(SHREDDER_SOUND_INSTANCE).getConstructor(BlockPos.class).newInstance(this.getBlockPos());
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }
    
    public boolean getIsActive() {
        if (level != null && level.isClientSide) {
            return clientIsActive;
        }
        return isActive;
    }    

    private void serverTick(Level level, BlockPos pos) {
        ensureNetworkInitialized();

        boolean dirty = false;

        chargeFromBattery();

        if (level.getGameTime() % 10L == 0L) {
            updateEnergyDelta(this.getEnergyStored());
        }

        boolean canProcess = canProcess();
        boolean wasActive = isActive;

        if (progress == 0) soundCycle = 0;

        boolean canWork = false;
        if (canProcess) {
            long currentEnergy = this.getEnergyStored();
            if (currentEnergy >= ENERGY_PER_TICK) {
                this.setEnergyStored(currentEnergy - ENERGY_PER_TICK);
                canWork = true;
                dirty = true;
            }
        }

        if (canWork) {
            progress++;
            if (progress >= PROCESSING_SPEED) {
                // Joke: the freaky alien block chews through the blades (no 1.7.10 analog)
                boolean freakyInput = false;
                for (int i = INPUT_START; i <= INPUT_END; i++) {
                    if (!inventory.getStackInSlot(i).isEmpty()
                            && inventory.getStackInSlot(i).is(com.hbm_m.block.ModBlocks.FREAKY_ALIEN_BLOCK.get().asItem())) {
                        freakyInput = true;
                        break;
                    }
                }
                int bladeWear = freakyInput ? 50 : 1;
                for (int i = BLADE_LEFT; i <= BLADE_RIGHT; i++) {
                    ItemStack blade = inventory.getStackInSlot(i);
                    if (!blade.isEmpty() && blade.getItem() instanceof ItemBlades bladeItem) {
                        int maxDamage = bladeItem.getMaxDamage(blade);
                        if (maxDamage > 0) {
                            int oldDamage = blade.getDamageValue();
                            int newDamage = Math.min(maxDamage, oldDamage + bladeWear);
                            if (newDamage != oldDamage) {
                                blade.setDamageValue(newDamage);
                                if (oldDamage < maxDamage && newDamage >= maxDamage) {
                                    level.playSound(null, pos, SoundEvents.ITEM_BREAK, SoundSource.BLOCKS, 1.0F, 0.8F);
                                }
                                dirty = true;
                            }
                        }
                    }
                }
                progress = 0;
                processItem();
                dirty = true;
            } else {
                dirty = true;
            }
            // Original: NTMSounds.VANILLA_MINECART, Lautstaerke 1, Tonhoehe 0.75, alle 50 Ticks
            if (soundCycle == 0) {
                level.playSound(null, pos, SoundEvents.MINECART_RIDING, SoundSource.BLOCKS, 1.0F, 0.75F);
            }
            soundCycle++;
            if (soundCycle >= 50) soundCycle = 0;
        } else {
            if (progress > 0) {
                progress = 0;
                dirty = true;
            }
        }

        isActive = canWork;
        if (wasActive != isActive) {
            dirty = true;
        }
        
        if (isActive || wasActive) {
            dirty = true;
        }

        syncCounter++;
        if (syncCounter >= SYNC_INTERVAL) {
            syncCounter = 0;
            dirty = true;
        }

        if (dirty) {
            long lo = this.getEnergyStored();
            long hi = progress * 31L + (isActive ? 1L : 0L);
            hi = hi * 31L + StackNbt.fingerprint(inventory.getStackInSlot(BLADE_LEFT));
            hi = hi * 31L + StackNbt.fingerprint(inventory.getStackInSlot(BLADE_RIGHT));
            syncIfStateChanged(lo, hi);
        }
    }

    // ==================== ENERGY ====================

    private void chargeFromBattery() {
        chargeFromBatterySlot(BATTERY_SLOT);
    }

    public boolean hasPower() {
        return this.getEnergyStored() > 0;
    }

    public long getPower() {
        return this.getEnergyStored();
    }

    public long getMaxPower() {
        return this.getMaxEnergyStored();
    }

    public long getPowerScaled(long i) {
        return (this.getEnergyStored() * i) / MAX_POWER;
    }

    // ==================== PROCESSING ====================

    public boolean canProcess() {
        int gearLeft = getGearLeft();
        int gearRight = getGearRight();
        
        if (gearLeft == 0 || gearLeft == 3 || gearRight == 0 || gearRight == 3) {
            return false;
        }

        for (int i = INPUT_START; i <= INPUT_END; i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (!stack.isEmpty() && stack.getCount() > 0 && hasSpace(stack)) {
                return true;
            }
        }

        return false;
    }

    private void processItem() {
        for (int inpSlot = INPUT_START; inpSlot <= INPUT_END; inpSlot++) {
            ItemStack inputStack = inventory.getStackInSlot(inpSlot);
            if (!inputStack.isEmpty() && hasSpace(inputStack)) {
                ItemStack result = getRecipeResult(inputStack);
                if (result == null || result.isEmpty()) {
                    continue;
                }

                boolean flag = false;

                for (int outSlot = OUTPUT_START; outSlot <= OUTPUT_END; outSlot++) {
                    ItemStack outputStack = inventory.getStackInSlot(outSlot);
                    if (!outputStack.isEmpty() && 
                        StackNbt.sameItemSameTags(outputStack, result) &&
                        outputStack.getCount() + result.getCount() <= outputStack.getMaxStackSize()) {
                        
                        outputStack.grow(result.getCount());
                        inputStack.shrink(1);
                        flag = true;
                        break;
                    }
                }

                if (!flag) {
                    for (int outSlot = OUTPUT_START; outSlot <= OUTPUT_END; outSlot++) {
                        ItemStack outputStack = inventory.getStackInSlot(outSlot);
                        if (outputStack.isEmpty()) {
                            inventory.setStackInSlot(outSlot, result.copy());
                            inputStack.shrink(1);
                            break;
                        }
                    }
                }
            }
        }
    }

    private boolean hasSpace(ItemStack stack) {
        ItemStack result = getRecipeResult(stack);
        if (result == null || result.isEmpty()) {
            return false;
        }

        for (int i = OUTPUT_START; i <= OUTPUT_END; i++) {
            ItemStack slotStack = inventory.getStackInSlot(i);
            if (slotStack.isEmpty()) {
                return true;
            }
            if (StackNbt.sameItemSameTags(slotStack, result) &&
                slotStack.getCount() + result.getCount() <= result.getMaxStackSize()) {
                return true;
            }
        }

        return false;
    }

    private ItemStack getRecipeResult(ItemStack input) {
        // Пустая ветка ДО резолвера: пустая сигнатура = 0 и не должна отравлять кэш.
        if (input.isEmpty() || level == null) {
            return new ItemStack(ModMaterialItems.item(ModMaterials.SCRAP, MaterialShape.SCRAP), 1);
        }

        // Чистый матч рецепта по фингерпринту входа (CONTRACT 1): проверка места под выход
        // (hasSpace) остаётся ВНЕ резолвера и переоценивается каждый тик — закэшированный
        // рецепт никогда не блокирует измельчитель после освобождения выходов.
        ShredderRecipe recipe = recipeResolver.resolve(level, ShredderRecipe.Type.INSTANCE,
                StackNbt.fingerprint(input), (lvl, all) -> {
                    SimpleContainer container = new SimpleContainer(1);
                    container.setItem(0, input);
                    RecipeInputWrapper wrapper = new RecipeInputWrapper(container);
                    for (ShredderRecipe r : all) {
                        if (r.matchesRecipe(wrapper, lvl)) return r;
                    }
                    return null;
                });

        if (recipe != null) {
            ItemStack result = recipe.getResultItem(level.registryAccess()).copy();
            // Abgenutzte Werkzeuge/Ruestung geben nur den Rest ihres Materials zurueck.
            if (input.isDamageableItem() && input.getDamageValue() > 0) {
                int max = input.getMaxDamage();
                result.setCount(result.getCount() * Math.max(0, max - input.getDamageValue()) / max);
            }
            if (!result.isEmpty()) return result;
            return new ItemStack(ModMaterialItems.item(ModMaterials.SCRAP, MaterialShape.SCRAP), 1);
        }

        ItemStack scrapDust = dustFromScraps(input);
        if (!scrapDust.isEmpty()) return scrapDust;

        if (isDustLike(input)) {
            ItemStack copy = input.copy();
            copy.setCount(1);
            return copy;
        }

        return new ItemStack(ModMaterialItems.item(ModMaterials.SCRAP, MaterialShape.SCRAP), 1);
    }


    // ==================== BLADES ====================

    public int getGearLeft() {
        ItemStack blade = inventory.getStackInSlot(BLADE_LEFT);
        if (blade.isEmpty() || !(blade.getItem() instanceof ItemBlades)) {
            return 0;
        }

        ItemBlades bladeItem = (ItemBlades) blade.getItem();
        int maxDamage = bladeItem.getMaxDamage(blade);
        
        if (maxDamage == 0) {
            return 1; 
        }

        int currentDamage = blade.getDamageValue();
        if (currentDamage < maxDamage / 2) {
            return 1; 
        } else if (currentDamage < maxDamage) {
            return 2;
        } else {
            return 3;
        }
    }

    public int getGearRight() {
        ItemStack blade = inventory.getStackInSlot(BLADE_RIGHT);
        if (blade.isEmpty() || !(blade.getItem() instanceof ItemBlades)) {
            return 0;
        }

        ItemBlades bladeItem = (ItemBlades) blade.getItem();
        int maxDamage = bladeItem.getMaxDamage(blade);
        
        if (maxDamage == 0) {
            return 1;
        }

        int currentDamage = blade.getDamageValue();
        if (currentDamage < maxDamage / 2) {
            return 1;
        } else if (currentDamage < maxDamage) {
            return 2;
        } else {
            return 3;
        }
    }

    // ==================== UTILITY ====================

    public int getDiFurnaceProgressScaled(int i) {
        return (progress * i) / PROCESSING_SPEED;
    }

    public boolean isProcessing() {
        return this.progress > 0;
    }

    public int getProgress() {
        return progress;
    }

    public int getMaxProgress() {
        return PROCESSING_SPEED;
    }


    /** Tiegelschrott traegt seine Menge im NBT: ganze Barren -> Staub, sonst ganze Nuggets -> kleiner Staub. */
    private static ItemStack dustFromScraps(ItemStack input) {
        Mats.MaterialStack mats = ItemScraps.getMats(input);
        if (mats == null) return ItemStack.EMPTY;
        int dusts = mats.amount / MaterialShapes.DUST.q(1);
        Item item = Mats.getItemForShape(mats.material, dusts > 0 ? MaterialShapes.DUST : MaterialShapes.DUSTTINY);
        int count = dusts > 0 ? dusts : mats.amount / MaterialShapes.DUSTTINY.q(1);
        if (item == null || count <= 0) return ItemStack.EMPTY;
        ItemStack out = new ItemStack(item);
        out.setCount(Math.min(count, out.getMaxStackSize()));
        return out;
    }

    private boolean isDustLike(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        if (item == ModItems.DUST.get() || item == ModItems.DUST_TINY.get()) {
            return true;
        }
        // Порошки материалов: обычные и мелкие (реестр материалов).
        for (Map.Entry<ModMaterials, RegistrySupplier<Item>> powder : ModMaterialItems.allOf(MaterialShape.POWDER)) {
            if (powder.getValue().get() == item) {
                return true;
            }
        }
        for (Map.Entry<ModMaterials, RegistrySupplier<Item>> powder : ModMaterialItems.allOf(MaterialShape.POWDER_TINY)) {
            if (powder.getValue().get() == item) {
                return true;
            }
        }
        return false;
    }

    public ContainerData getContainerData() {
        return containerData;
    }

    //? if forge {
    /** Original {@code ISidedInventory}: alle Slots; Eingaenge gleichmaessig befuellt, Ausgaenge und stumpfe Klingen heraus. */
    private final com.hbm_m.blockentity.SidedItemAccess sidedItems = new com.hbm_m.blockentity.SidedItemAccess(() -> inventory,
            new com.hbm_m.blockentity.SidedItemAccess.Rules() {
                @Override public int[] accessibleSlots(net.minecraft.core.Direction side) { return com.hbm_m.blockentity.SidedItemAccess.range(0, 29); }
                @Override public boolean canInsert(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { if ((slot >= 9 && slot != 27 && slot != 28) || !isItemValidForSlot(slot, stack)) return false;
                    if (inventory.getStackInSlot(slot).isEmpty()) return true;
                    int size = inventory.getStackInSlot(slot).getCount();
                    for (int k = 0; k < 9; k++) {
                        net.minecraft.world.item.ItemStack s = inventory.getStackInSlot(k);
                        if (s.isEmpty()) return false;
                        if (net.minecraft.world.item.ItemStack.isSameItem(s, stack) && s.getCount() < size) return false;
                    }
                    return true; }
                @Override public boolean canExtract(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { if (slot >= 9 && slot <= 26) return true; return (slot == 27 || slot == 28) && stack.getMaxDamage() > 0 && stack.getDamageValue() >= stack.getMaxDamage(); }
            });

    @Override
    public @org.jetbrains.annotations.NotNull <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(@org.jetbrains.annotations.NotNull net.minecraftforge.common.capabilities.Capability<T> cap, @org.jetbrains.annotations.Nullable net.minecraft.core.Direction side) {
        if (cap == net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER && side != null) return sidedItems.get(side).cast();
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        sidedItems.invalidate();
    }
    //?} elif neoforge {
    /*/^* Original {@code ISidedInventory}: alle Slots; Eingaenge gleichmaessig befuellt, Ausgaenge und stumpfe Klingen heraus. ^/
    private final com.hbm_m.blockentity.SidedItemAccess sidedItems = new com.hbm_m.blockentity.SidedItemAccess(() -> inventory,
            new com.hbm_m.blockentity.SidedItemAccess.Rules() {
                @Override public int[] accessibleSlots(net.minecraft.core.Direction side) { return com.hbm_m.blockentity.SidedItemAccess.range(0, 29); }
                @Override public boolean canInsert(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { if ((slot >= 9 && slot != 27 && slot != 28) || !isItemValidForSlot(slot, stack)) return false;
                    if (inventory.getStackInSlot(slot).isEmpty()) return true;
                    int size = inventory.getStackInSlot(slot).getCount();
                    for (int k = 0; k < 9; k++) {
                        net.minecraft.world.item.ItemStack s = inventory.getStackInSlot(k);
                        if (s.isEmpty()) return false;
                        if (net.minecraft.world.item.ItemStack.isSameItem(s, stack) && s.getCount() < size) return false;
                    }
                    return true; }
                @Override public boolean canExtract(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { if (slot >= 9 && slot <= 26) return true; return (slot == 27 || slot == 28) && stack.getMaxDamage() > 0 && stack.getDamageValue() >= stack.getMaxDamage(); }
            });

    @Override
    public <T> com.hbm_m.platform.LazyCap<T> getHbmCapability(com.hbm_m.platform.HbmCap<T> cap, @org.jetbrains.annotations.Nullable net.minecraft.core.Direction side) {
        if (cap == com.hbm_m.platform.HbmCap.ITEM_HANDLER && side != null) return sidedItems.get(side).cast();
        return super.getHbmCapability(cap, side);
    }

    @Override
    public void invalidateHbmCaps() {
        super.invalidateHbmCaps();
        sidedItems.invalidate();
    }
    *///?}
}
