package com.hbm_m.blockentity.machines;

import com.hbm_m.platform.PlatformHooks;
import com.hbm_m.platform.FluidHooks;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.hbm_m.api.fluids.VanillaFluidEquivalence;
import com.hbm_m.sound.ClientSoundBootstrap;
import com.hbm_m.block.machines.MachineCrystallizerBlock;
import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.interfaces.IItemFluidIdentifier;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.inventory.fluid.tank.FluidTank;
import com.hbm_m.inventory.menu.MachineCrystallizerMenu;
import com.hbm_m.item.fekal_electric.ItemCreativeBattery;
import com.hbm_m.item.liquids.FluidIdentifierItem;
import com.hbm_m.platform.recipe.RecipeHooks;
import com.hbm_m.recipe.CrystallizerRecipe;
import com.hbm_m.recipe.index.CachedRecipeResolver;

import dev.architectury.fluid.FluidStack;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import com.hbm_m.platform.StackNbt;
import com.hbm_m.platform.ModItemStackHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;



public class MachineCrystallizerBlockEntity extends BaseMachineBlockEntity
        implements com.hbm_m.api.fluids.IFluidStandardReceiverMK2,
        com.hbm_m.interfaces.IUpgradeInfoProvider,
        com.hbm_m.interfaces.IFluidCopiable {

    /** Original {@code setInventorySlotContents}: inserting an upgrade plays the socket sound. */
    @Override
    protected com.hbm_m.platform.ModItemStackHandler createInventoryHandler(int size) {
        return new com.hbm_m.platform.ModItemStackHandler(size) {
            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
                if (isCriticalSlot(slot)) sendUpdateToClient();
                net.minecraft.world.item.ItemStack stack = getStackInSlot(slot);
                if (level != null && !level.isClientSide && slot >= 5 && slot <= 6
                        && stack.getItem() instanceof com.hbm_m.item.industrial.ItemMachineUpgrade) {
                    level.playSound(null, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5,
                            com.hbm_m.sound.HbmSoundsNT.get("hbm:item.upgradePlug"), net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
                }
            }

            @Override
            public boolean isItemValid(int slot, @org.jetbrains.annotations.NotNull net.minecraft.world.item.ItemStack stack) {
                return isItemValidForSlot(slot, stack);
            }
        };
    }


    private static final String CRYSTALLIZER_SOUND_INSTANCE = "com.hbm_m.sound.CrystallizerSoundInstance";

    private static final int SLOT_INPUT = 0;
    private static final int SLOT_BATTERY = 1;
    private static final int SLOT_OUTPUT = 2;
    private static final int SLOT_FLUID_INPUT = 3;
    private static final int SLOT_FLUID_OUTPUT = 4;
    private static final int SLOT_UPGRADE_1 = 5;
    private static final int SLOT_UPGRADE_2 = 6;
    private static final int SLOT_FLUID_ID = 7;

    private static final int SLOT_COUNT = 8;
    private static final long MAX_POWER = 1_000_000;
    /** Original nimmt bis maxPower beliebig schnell an. */
    private static final long MAX_RECEIVE = MAX_POWER;
    private static final int TANK_CAPACITY = 8_000;
    private static final int DEFAULT_DURATION = 600;
    /** Original: {@code demand = 1000}. */
    private static final int BASE_POWER_PER_TICK = 1_000;

    /** Original getValidUpgrades: speed, effectiveness, overdrive up to 3 each. */
    private static final java.util.Map<com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType, Integer> VALID_UPGRADES = java.util.Map.of(
            com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.SPEED, 3,
            com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.EFFECT, 3,
            com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.OVERDRIVE, 3);
    private final com.hbm_m.inventory.UpgradeManager upgradeManager = new com.hbm_m.inventory.UpgradeManager();

    private final FluidTank tank = new FluidTank(ModFluids.PEROXIDE.getSource(), TANK_CAPACITY) {
        @Override
        public void onContentsChanged() {
            setChanged();
            if (level != null && !level.isClientSide) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
            }
        }
    };

    /** Фингерпринт HBM-бака: тип жидкости + заполнение (как в MachineSteamTurbineBlockEntity). */
    private static long tankFingerprint(FluidTank tank) {
        return (tank.getTankType() == null ? 0L : tank.getTankType().hashCode()) * 31L + tank.getFill();
    }

    private int progress = 0;
    private int duration = DEFAULT_DURATION;
    private boolean isOn = false;
    private float syncedCycleCount = 1.0F;

    /** Кэш скана рецептов: подпись = фингерпринт входного стека + жидкости бака (CachedRecipeResolver CONTRACT 2). */
    private final CachedRecipeResolver<CrystallizerRecipe> recipeResolver = new CachedRecipeResolver<>();

    // Client-side visual state for the rotating center part.
    public float angle = 0.0F;
    public float prevAngle = 0.0F;

    protected final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> progress;
                case 1 -> getDuration();
                case 2 -> (int) (getEnergyStored() & 0xFFFFFFFFL);          // energy low 32 bits
                case 3 -> (int) ((getEnergyStored() >>> 32) & 0xFFFFFFFFL); // energy high 32 bits
                case 4 -> (int) (getMaxEnergyStored() & 0xFFFFFFFFL);          // maxEnergy low 32 bits
                case 5 -> (int) ((getMaxEnergyStored() >>> 32) & 0xFFFFFFFFL); // maxEnergy high 32 bits
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {}

        @Override
        public int getCount() {
            return 6;
        }
    };

    public MachineCrystallizerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CRYSTALLIZER.get(), pos, state, SLOT_COUNT, MAX_POWER, MAX_RECEIVE);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, MachineCrystallizerBlockEntity entity) {
        if (level.isClientSide) {
            entity.clientTick(level, pos);
            return;
        }

        entity.ensureNetworkInitialized();
        entity.chargeFromBattery();
        entity.applyFluidIdentifier();
        entity.transferFluidsFromItems();

        ItemStack inputStack = entity.inventory.getStackInSlot(SLOT_INPUT);
        Fluid tankType = entity.tank.getTankType();
        FluidStack tankFluid = (tankType == null || tankType == Fluids.EMPTY || tankType == ModFluids.NONE.getSource())
                ? FluidStack.empty()
                : FluidStack.create(tankType, Math.max(1, entity.tank.getFluidAmountMb()));
        // Рецепты теперь data-driven (JSON) — поиск через RecipeManager (кросс-версионный RecipeHooks),
        // кэшированный на тик+подпись через CachedRecipeResolver.
        CrystallizerRecipe recipe = entity.recipeResolver.resolve(level, CrystallizerRecipe.Type.INSTANCE,
                CachedRecipeResolver.sign(0L,
                        StackNbt.fingerprint(inputStack),
                        FluidHooks.fingerprint(tankFluid)),
                (lvl, all) -> all.stream()
                        .filter(r -> r.matchesInput(inputStack) && r.matchesAcid(tankFluid))
                        .findFirst()
                        .orElse(null));

        boolean wasOn = entity.isOn;
        entity.isOn = false;

        entity.upgradeManager.checkSlots(entity.inventory, SLOT_UPGRADE_1, SLOT_UPGRADE_2, VALID_UPGRADES);
        entity.duration = entity.calcDuration(recipe);
        entity.syncedCycleCount = entity.getCycleCount();

        // 1:1 Original: up to getCycleCount() cycles per tick (Overdrive)
        for (int i = 0; i < entity.getCycleCount(); i++) {

            if (recipe != null && entity.canProcess(recipe)) {
                entity.progress++;
                entity.setEnergyStored(entity.getEnergyStored() - entity.getPowerRequired());
                entity.isOn = true;

                if (entity.progress > entity.duration) {
                    entity.progress = 0;
                    entity.processItem(recipe);
                    // after consumption, the recipe may no longer be valid
                    ItemStack in = entity.inventory.getStackInSlot(SLOT_INPUT);
                    if (in.isEmpty() || in.getCount() < recipe.getInputCount()) recipe = null;
                }
                // Анти-sync-spam: пакет только при изменении отрисовываемого состояния (P6).
                // Танк в ло: заливка бочки через FluidLoaderRegistry идёт через setFill
                // (молчаливый backend.setFluid) — без фингерпринта гейдж в GUI не обновился бы,
                // пока машина не включится (isOn → синк каждый тик).
                entity.syncIfStateChanged(entity.getEnergyStored() ^ tankFingerprint(entity.tank),
                        (long) entity.progress | ((long) entity.duration << 32));
            } else {
                entity.progress = 0;
            }
        }
        if (entity.isOn) entity.sendUpdateToClient();

        if (wasOn != entity.isOn) {
            entity.sendUpdateToClient();
        }
    }

    /**
     * Client-side visuals: rotate the center part while the machine works and spawn
     * small old-style white steam particles from the roof.
     */
    private void clientTick(Level level, BlockPos pos) {
        ClientSoundBootstrap.updateSound(this, isOn, () -> newCrystallizerSoundInstance());

        prevAngle = angle;

        if (isOn) {
            angle += 5.0F * syncedCycleCount;
            if (angle >= 360.0F) {
                angle -= 360.0F;
                prevAngle -= 360.0F;
            }

            // Original: rand.nextInt(20) == 0 && distance(x+0.5, y+6, z+0.5) < 50 -> "cloud" at (x+rand, y+6.5, z+rand), (0, 0.1, 0)
            if (level.random.nextInt(20) == 0
                    && level.getNearestPlayer(pos.getX() + 0.5D, pos.getY() + 6.0D, pos.getZ() + 0.5D, 50.0D, false) != null) {
                double x = pos.getX() + level.random.nextDouble();
                double y = pos.getY() + 6.5D;
                double z = pos.getZ() + level.random.nextDouble();
                level.addParticle(ParticleTypes.CLOUD, x, y, z, 0.0D, 0.1D, 0.0D);
            }
        }
    }

    private Object newCrystallizerSoundInstance() {
        try {
            return Class.forName(CRYSTALLIZER_SOUND_INSTANCE)
                    .getConstructor(BlockPos.class)
                    .newInstance(this.getBlockPos());
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private boolean canProcess(CrystallizerRecipe recipe) {
        ItemStack inputStack = inventory.getStackInSlot(SLOT_INPUT);

        if (inputStack.getCount() < recipe.getInputCount()) return false;

        if (getEnergyStored() < getPowerRequired()) return false;

        if (recipe.getAcid() != null && tank.getFluidAmountMb() < recipe.getAcidAmount()) {
            return false;
        }

        ItemStack outSlot = inventory.getStackInSlot(SLOT_OUTPUT);
        ItemStack out = recipe.getOutput();
        if (!outSlot.isEmpty()) {
            if (!StackNbt.sameItemSameTags(outSlot, out)) return false;
            if (outSlot.getCount() + out.getCount() > outSlot.getMaxStackSize()) return false;
        }

        return true;
    }

    private void processItem(CrystallizerRecipe recipe) {
        ItemStack out = recipe.getOutput().copy();
        ItemStack outSlot = inventory.getStackInSlot(SLOT_OUTPUT);
        if (outSlot.isEmpty()) {
            inventory.setStackInSlot(SLOT_OUTPUT, out);
        } else {
            outSlot.grow(out.getCount());
        }

        if (recipe.getAcid() != null && recipe.getAcidAmount() > 0) {
            tank.drainMb(recipe.getAcidAmount());
        }

        // Original getFreeChance: only with effectiveness upgrade, min(level * productivity, 0.99)
        float freeChance = getFreeChance(recipe);
        if (freeChance == 0f || freeChance < level.random.nextFloat()) {
            inventory.getStackInSlot(SLOT_INPUT).shrink(recipe.getInputCount());
        }

        setChanged();
    }

    private void applyFluidIdentifier() {
        ItemStack idStack = inventory.getStackInSlot(SLOT_FLUID_ID);
        if (idStack.isEmpty()) return;

        Fluid resolved = resolveIdentifierFluid(idStack);
        if (resolved == null) return;

        Fluid currentType = tank.getTankType();

        if (VanillaFluidEquivalence.sameSubstance(resolved, currentType)) {
            return;
        }

        tank.assignTypeAndZeroFluid(resolved);
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Nullable
    private Fluid resolveIdentifierFluid(ItemStack stack) {
        if (stack.getItem() instanceof FluidIdentifierItem) {
            return FluidIdentifierItem.resolvePrimaryForTank(stack);
        }
        if (stack.getItem() instanceof IItemFluidIdentifier idItem) {
            Fluid f = idItem.getType(level, worldPosition, stack);
            if (f == null || f == Fluids.EMPTY) return null;
            return f;
        }
        return null;
    }

    private void transferFluidsFromItems() {
        ItemStack fillStack = inventory.getStackInSlot(SLOT_FLUID_INPUT);
        if (fillStack.isEmpty()) return;

        // Original TileEntityMachineCrystallizer: tank.loadTank(3, 4, slots) - via the loader chain, thus including
        // HBM containers from FluidContainerRegistry (canisters, tanks, barrels...) without a platform capability;
        // capability containers (buckets, other mods) are handled there via FluidLoaderStandard.
        ItemStack[] slots = new ItemStack[inventory.getSlots()];
        for (int i = 0; i < slots.length; i++) slots[i] = inventory.getStackInSlot(i);
        if (tank.loadTank(SLOT_FLUID_INPUT, SLOT_FLUID_OUTPUT, slots)) {
            inventory.setStackInSlot(SLOT_FLUID_INPUT, slots[SLOT_FLUID_INPUT]);
            inventory.setStackInSlot(SLOT_FLUID_OUTPUT, slots[SLOT_FLUID_OUTPUT]);
            setChanged();
        }
    }

    private void chargeFromBattery() {
        ItemStack stack = inventory.getStackInSlot(SLOT_BATTERY);
        if (!stack.isEmpty() && stack.getItem() instanceof ItemCreativeBattery) {
            setEnergyStored(getMaxEnergyStored());
            return;
        }
        chargeFromBatterySlot(SLOT_BATTERY);
    }

    /** Original {@code getDuration}: base duration (600 without recipe), speed upgrades reduce by 25% each down to 25%. */
    private int calcDuration(@Nullable CrystallizerRecipe recipe) {
        int base = recipe != null ? recipe.getDuration() : DEFAULT_DURATION;
        int speed = upgradeManager.getLevel(com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.SPEED);
        if (speed > 0) {
            return (short) Math.ceil((base * Math.max(1F - 0.25F * speed, 0.25F)));
        }
        return (short) base;
    }

    public float getFreeChance(CrystallizerRecipe recipe) {
        int efficiency = upgradeManager.getLevel(com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.EFFECT);
        if (efficiency > 0) {
            return Math.min(efficiency * recipe.getProductivity(), 0.99F);
        }
        return 0;
    }

    /** Original {@code getCycleCount}: 1 + 2 per overdrive level, at most 7. */
    public float getCycleCount() {
        int speed = upgradeManager.getLevel(com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.OVERDRIVE);
        return Math.min(1 + speed * 2, 7);
    }

    private FluidStack getTankFluidStack() {
        var fluid = tank.getStoredFluid();
        int amount = tank.getFluidAmountMb();
        if (fluid == null || fluid == Fluids.EMPTY || amount <= 0) {
            return FluidStack.empty();
        }
        return FluidStack.create(fluid, amount);
    }

    /** Original: {@code demand + speed * demand + effect * demand * 2}. */
    public int getPowerRequired() {
        int speed = upgradeManager.getLevel(com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.SPEED);
        int effect = upgradeManager.getLevel(com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.EFFECT);
        return BASE_POWER_PER_TICK + speed * BASE_POWER_PER_TICK + effect * BASE_POWER_PER_TICK * 2;
    }

    public int getDuration() {
        return duration;
    }

    public boolean isOn() {
        return isOn;
    }

    public long getPowerScaled(int scale) {
        long max = getMaxEnergyStored();
        return max <= 0 ? 0 : (getEnergyStored() * scale) / max;
    }

    public int getProgressScaled(int scale) {
        int dur = getDuration();
        return dur <= 0 ? 0 : (progress * scale) / dur;
    }

    public FluidTank getTank() {
        return tank;
    }

    public ContainerData getContainerData() {
        return data;
    }

    private final FluidTank[] receivingTanksArr = new FluidTank[] { tank };

    @Override
    public FluidTank[] getReceivingTanks() {
        return receivingTanksArr;
    }

    @Override
    public FluidTank[] getAllTanks() {
        return receivingTanksArr;
    }

    @Override
    public FluidTank getTankToPaste() {
        return tank;
    }

    @Override
    public boolean canProvideInfo(com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType type, int level, boolean extendedInfo) {
        return type == com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.SPEED
                || type == com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.EFFECT
                || type == com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.OVERDRIVE;
    }

    @Override
    public void provideInfo(com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType type, int level,
                            java.util.List<Component> info, boolean extendedInfo) {
        info.add(com.hbm_m.interfaces.IUpgradeInfoProvider.getStandardLabel(com.hbm_m.block.ModBlocks.CRYSTALLIZER.get()));
        if (type == com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.SPEED) {
            info.add(Component.translatable(KEY_DELAY, "-" + (level * 25) + "%").withStyle(net.minecraft.ChatFormatting.GREEN));
            info.add(Component.translatable(KEY_CONSUMPTION, "+" + (level * 100) + "%").withStyle(net.minecraft.ChatFormatting.RED));
        }
        if (type == com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.EFFECT) {
            info.add(Component.translatable(KEY_EFFICIENCY, "x" + level).withStyle(net.minecraft.ChatFormatting.GREEN));
            info.add(Component.translatable(KEY_CONSUMPTION, "+" + (level * 200) + "%").withStyle(net.minecraft.ChatFormatting.RED));
        }
        if (type == com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType.OVERDRIVE) {
            boolean blink = (System.currentTimeMillis() / 500L) % 2L == 0L;
            info.add(Component.literal("YES").withStyle(blink ? net.minecraft.ChatFormatting.RED : net.minecraft.ChatFormatting.DARK_GRAY));
        }
    }

    @Override
    public java.util.Map<com.hbm_m.item.industrial.ItemMachineUpgrade.UpgradeType, Integer> getValidUpgrades() {
        return VALID_UPGRADES;
    }

    @Override
    public boolean isLoaded() {
        return level != null && !isRemoved() && level.isLoaded(worldPosition);
    }
   
    /**
     * The controller BlockEntity is only one block, but the animated spinner/fluid BER is
     * rendered across the whole 3x3x6 multiblock. Without the expanded render bounds,
     * Minecraft frustum-culls the BER when the controller block itself leaves the camera
     * frustum, which makes the spinner and fluid disappear at steep viewing angles.
     */
    @Override
    public AABB getRenderBoundingBox() {
        BlockState state = getBlockState();
        if (state.getBlock() instanceof MachineCrystallizerBlock block
                && state.hasProperty(HorizontalDirectionalBlock.FACING)) {
            return block.getStructureHelper().getRenderBoundingBox(
                    worldPosition,
                    state.getValue(HorizontalDirectionalBlock.FACING),
                    1.25D
            );
        }
        return super.getRenderBoundingBox().inflate(3.0D, 6.0D, 3.0D);
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.hbm_m.crystallizer");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (slot == SLOT_INPUT) {
            if (level == null) return false;
            Fluid tankType = tank.getTankType();
            FluidStack tankFluid = (tankType == null || tankType == Fluids.EMPTY || tankType == ModFluids.NONE.getSource())
                    ? FluidStack.empty()
                    : FluidStack.create(tankType, 1);
            for (CrystallizerRecipe r : RecipeHooks.getAllRecipes(level, CrystallizerRecipe.Type.INSTANCE)) {
                if (r.matchesInput(stack) && r.matchesAcid(tankFluid)) {
                    return true;
                }
            }
            return false;
        }
        if (slot == SLOT_BATTERY) {
            if (stack.getItem() instanceof ItemCreativeBattery) return true;
            return isEnergyProviderItem(stack);
        }
        if (slot == SLOT_OUTPUT || slot == SLOT_FLUID_OUTPUT) {
            return false;
        }
        if (slot == SLOT_FLUID_INPUT) {
            return com.hbm_m.api.fluids.FluidItemAccess.isFluidContainer(stack);
        }
        if (slot == SLOT_FLUID_ID) {
            return stack.getItem() instanceof IItemFluidIdentifier;
        }
        return true;
    }

    public boolean stillValid(Player player) {
        return !this.isRemoved() && player.distanceToSqr(this.getBlockPos().getCenter()) <= 64.0D;
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new MachineCrystallizerMenu(containerId, playerInventory, this, data);
    }

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.put("tank", tank.writeNBT(new CompoundTag()));
        tag.putInt("progress", progress);
        tag.putInt("duration", duration);
        tag.putBoolean("isOn", isOn);
        tag.putFloat("cycleCount", syncedCycleCount);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        if (tag.contains("tank")) {
            tank.readNBT(tag.getCompound("tank"));
        }
        progress = tag.getInt("progress");
        duration = tag.contains("duration") ? tag.getInt("duration") : DEFAULT_DURATION;
        isOn = tag.getBoolean("isOn");
        syncedCycleCount = tag.contains("cycleCount") ? Math.max(1.0F, tag.getFloat("cycleCount")) : 1.0F;
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && level.isClientSide) {
            ClientSoundBootstrap.updateSound(this, false, null);
        }
    }

    @Override
    protected BlockPos[] getExtraEnergyPorts() {
        if (level == null || level.isClientSide) return new BlockPos[0];
        if (!(getBlockState().getBlock() instanceof MachineCrystallizerBlock block)) return new BlockPos[0];

        var helper = block.getStructureHelper();
        Direction facing = getBlockState().getValue(HorizontalDirectionalBlock.FACING);

        java.util.List<BlockPos> ports = new java.util.ArrayList<>();
        for (BlockPos localPos : helper.getStructureMap().keySet()) {
            if (helper.resolvePartRole(localPos, block).canReceiveEnergy()) {
                ports.add(helper.getRotatedPos(worldPosition, localPos, facing));
            }
        }
        return ports.toArray(new BlockPos[0]);
    }

    @Override
    public void pasteSettings(CompoundTag nbt, int index, Level level, Player player, BlockPos pos) {
        com.hbm_m.interfaces.IFluidCopiable.super.pasteSettings(nbt, index, level, player, pos);
        setChanged();
        sendUpdateToClient();
    }

    @Override
    protected void setupFluidCapability() {
        setFluidHandler(tank);
    }

    /** Original {@code ISidedInventory}: slots {0, 2}; only input goes in, only output comes out. */
    @Override
    protected com.hbm_m.blockentity.SidedItemAccess.Rules createSidedItemRules() {
        return new com.hbm_m.blockentity.SidedItemAccess.Rules() {
            @Override public int[] accessibleSlots(net.minecraft.core.Direction side) { return new int[] { 0, 2 }; }
            @Override public boolean canInsert(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return slot == 0 && isItemValidForSlot(slot, stack); }
            @Override public boolean canExtract(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return slot == 2; }
        };
    }
}
