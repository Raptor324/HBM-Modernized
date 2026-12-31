package com.hbm_m.blockentity.machines.albion;

import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.recipe.ParticleAcceleratorRecipe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

/**
 * 1:1 port of {@code TileEntityPADetector} (1.7.10): the end of the beamline.
 *
 * <p>This is where results are finalized. The detector accepts the particle and checks in order:
 * is the beam <b>completely</b> focused (defocus exactly zero), is power available, is it cold
 * enough? It then looks up the recipe for the two carried input items and compares the momentum.
 * If everything matches, the outputs go into the output slots and the run ends with
 * {@link PAState#SUCCESS}.</p>
 *
 * <p>A successful run broadcasts upward: to the
 * {@link com.hbm_m.satellite.DetectorEvents detector} as a medium burst and to the
 * {@link com.hbm_m.satellite.RayScanEvents ray scanner} as a particle source that continues glowing
 * for half a minute. Anyone operating an accelerator can be located this way.</p>
 *
 * <p><b>Deviations:</b> none - container slots 1/2 (empty particle capsules) and the
 * Omega-12 advancement for the digamma particle match the original.</p>
 */
public class PADetectorBlockEntity extends CooledMachineBlockEntity implements IParticleUser, com.hbm_m.api.redstoneoverradio.IRORValueProvider {

    public static final int SLOT_BATTERY = 0;
    /** Original: slots 1 and 2 hold the containers (e.g. empty particle capsules), 3 and 4 are the outputs. */
    public static final int SLOT_CONTAINER_A = 1;
    public static final int SLOT_CONTAINER_B = 2;
    public static final int SLOT_OUTPUT_A = 3;
    public static final int SLOT_OUTPUT_B = 4;
    public static final int INVENTORY_SIZE = 5;

    /** Original: {@code usage = 100_000}. */
    private static final long USAGE = 100_000L;
    private static final long MAX_POWER = 1_000_000L;


    public PADetectorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PA_DETECTOR_BE.get(), pos, state, INVENTORY_SIZE, MAX_POWER, MAX_POWER);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, PADetectorBlockEntity be) {
        if (level.isClientSide()) return;

        be.ensureNetworkInitialized();
        be.chargeFromBatterySlot(SLOT_BATTERY);
        be.tickCooling(level, pos);

        be.syncIfChanged(0);
    }

    private Direction beamAxis() {
        return PAOrientation.beamAxis(getBlockState());
    }

    @Override
    public boolean canParticleEnter(Particle particle, Direction dir, int x, int y, int z) {
        // 1:1 port: {@code offset(detectorDir, -4)} - the detector is nine blocks long.
        BlockPos input = worldPosition.relative(beamAxis(), -4);
        return input.getX() == x && input.getY() == y && input.getZ() == z && beamAxis() == dir;
    }

    @Override
    public void onEnter(Particle particle, Direction dir) {
        // The run ends here in any case.
        particle.invalid = true;

        // Original: the beam must arrive completely focused.
        if (particle.defocus > 0)          { particle.crash(PAState.CRASH_DEFOCUS); return; }
        if (getEnergyStored() < USAGE)     { particle.crash(PAState.CRASH_NOPOWER); return; }
        if (!isCool())                     { particle.crash(PAState.CRASH_NOCOOL);  return; }

        setEnergyStored(getEnergyStored() - USAGE);

        ParticleAcceleratorRecipe recipe =
                ParticleAcceleratorRecipe.find(level, particle.input1, particle.input2);

        if (recipe == null) {
            particle.crash(PAState.CRASH_NORECIPE);
            return;
        }

        if (particle.momentum < recipe.getMomentum()) {
            particle.crash(PAState.CRASH_UNDERSPEED);
            return;
        }

        if (canAccept(recipe)) {
            ItemStack outA = recipe.getOutputA();
            ItemStack outB = recipe.hasOutputB() ? recipe.getOutputB() : ItemStack.EMPTY;
            if (!outA.isEmpty() && outA.hasCraftingRemainingItem()) getInventory().extractItem(SLOT_CONTAINER_A, 1, false);
            if (!outB.isEmpty() && outB.hasCraftingRemainingItem()) getInventory().extractItem(SLOT_CONTAINER_B, 1, false);

            insert(SLOT_OUTPUT_A, outA);
            if (recipe.hasOutputB()) insert(SLOT_OUTPUT_B, outB);
        }

        // Original: a digamma particle grants the Omega-12 advancement to all nearby players
        if ((recipe.getOutputA().is(com.hbm_m.item.ModItems.PARTICLE_DIGAMMA.get()))
                || (recipe.hasOutputB() && recipe.getOutputB().is(com.hbm_m.item.ModItems.PARTICLE_DIGAMMA.get()))) {
            if (getLevel() != null) {
                for (net.minecraft.world.entity.player.Player player : getLevel().getEntitiesOfClass(net.minecraft.world.entity.player.Player.class,
                        new net.minecraft.world.phys.AABB(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5,
                                worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5).inflate(100, 50, 100))) {
                    com.hbm_m.advancement.ModAdvancements.grant(player, com.hbm_m.advancement.ModAdvancements.OMEGA12);
                }
            }
        }

        if (getLevel() != null) {
            com.hbm_m.satellite.RayScanEvents.reportEvent(getLevel(), worldPosition, com.hbm_m.satellite.RayScanEvents.INFO_PARTICLE, 600);
            com.hbm_m.satellite.DetectorEvents.reportEvent(getLevel(), com.hbm_m.satellite.DetectorEvents.DURATION_MEDIUM,
                    com.hbm_m.satellite.DetectorEvents.BurstIntensity.MEDIUM, worldPosition.getX(), worldPosition.getZ());
        }

        particle.crash(PAState.SUCCESS);
    }

    /** Original: {@code canAccept} - both outputs must have space and their required container, if any. */
    private boolean canAccept(ParticleAcceleratorRecipe recipe) {
        return checkSlot(recipe.getOutputA(), SLOT_CONTAINER_A, SLOT_OUTPUT_A)
                && (!recipe.hasOutputB() || checkSlot(recipe.getOutputB(), SLOT_CONTAINER_B, SLOT_OUTPUT_B));
    }

    /** Original {@code checkSlot}: output matches and - if it requires a container - the matching one is ready. */
    private boolean checkSlot(ItemStack output, int containerSlot, int outputSlot) {
        if (output == null || output.isEmpty()) return true;

        ItemStack present = getInventory().getStackInSlot(outputSlot);
        if (!present.isEmpty()) {
            if (!com.hbm_m.platform.StackNbt.sameItemSameTags(present, output)
                    || present.getCount() + output.getCount() > output.getMaxStackSize()) return false;
        }

        if (output.hasCraftingRemainingItem()) {
            ItemStack container = output.getCraftingRemainingItem();
            ItemStack inSlot = getInventory().getStackInSlot(containerSlot);
            if (inSlot.isEmpty() || inSlot.getItem() != container.getItem()) return false;
        }

        return true;
    }

    private void insert(int slot, ItemStack output) {
        if (output == null || output.isEmpty()) return;

        ItemStack present = getInventory().getStackInSlot(slot);
        if (present.isEmpty()) {
            getInventory().setStackInSlot(slot, output.copy());
        } else {
            present.grow(output.getCount());
        }
    }

    @Override
    @Nullable
    public BlockPos getExitPos(Particle particle) {
        return null; // Original: the particle does not exit the detector.
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        return slot == SLOT_CONTAINER_A || slot == SLOT_CONTAINER_B || (slot == SLOT_BATTERY && isEnergyProviderItem(stack));
    }

    //? if forge {
    private final java.util.Map<Direction, net.minecraftforge.common.util.LazyOptional<net.minecraftforge.items.IItemHandler>> sided = new java.util.EnumMap<>(Direction.class);

    /** Original: access to 1-4, insertion only into container slots 1/2, extraction only from outputs 3/4. */
    @Override
    public @org.jetbrains.annotations.NotNull <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(@org.jetbrains.annotations.NotNull net.minecraftforge.common.capabilities.Capability<T> cap, @Nullable Direction side) {
        if (cap == net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER && side != null) {
            return sided.computeIfAbsent(side, d -> net.minecraftforge.common.util.LazyOptional.of(() -> new net.minecraftforge.items.IItemHandler() {
                @Override public int getSlots() { return 4; }
                @Override public @org.jetbrains.annotations.NotNull ItemStack getStackInSlot(int slot) { return getInventory().getStackInSlot(slot + 1); }
                @Override public @org.jetbrains.annotations.NotNull ItemStack insertItem(int slot, @org.jetbrains.annotations.NotNull ItemStack stack, boolean simulate) {
                    if (slot + 1 != SLOT_CONTAINER_A && slot + 1 != SLOT_CONTAINER_B) return stack;
                    return getInventory().insertItem(slot + 1, stack, simulate);
                }
                @Override public @org.jetbrains.annotations.NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
                    if (slot + 1 != SLOT_OUTPUT_A && slot + 1 != SLOT_OUTPUT_B) return ItemStack.EMPTY;
                    return getInventory().extractItem(slot + 1, amount, simulate);
                }
                @Override public int getSlotLimit(int slot) { return getInventory().getSlotLimit(slot + 1); }
                @Override public boolean isItemValid(int slot, @org.jetbrains.annotations.NotNull ItemStack stack) { return slot + 1 == SLOT_CONTAINER_A || slot + 1 == SLOT_CONTAINER_B; }
            })).cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        sided.values().forEach(net.minecraftforge.common.util.LazyOptional::invalidate);
        sided.clear();
    }
    //?} elif neoforge {
    /*private final java.util.Map<Direction, com.hbm_m.platform.LazyCap<net.minecraftforge.items.IItemHandler>> sided = new java.util.EnumMap<>(Direction.class);

    /^* Original: Zugriff auf 1-4, hinein nur in die Behaelterplaetze 1/2, heraus nur aus den Ausgaben 3/4. ^/
    @Override
    public <T> com.hbm_m.platform.LazyCap<T> getHbmCapability(com.hbm_m.platform.HbmCap<T> cap, @org.jetbrains.annotations.Nullable net.minecraft.core.Direction side) {
        if (cap == com.hbm_m.platform.HbmCap.ITEM_HANDLER && side != null) {
            return sided.computeIfAbsent(side, d -> com.hbm_m.platform.LazyCap.of(() -> new net.minecraftforge.items.IItemHandler() {
                @Override public int getSlots() { return 4; }
                @Override public @org.jetbrains.annotations.NotNull ItemStack getStackInSlot(int slot) { return getInventory().getStackInSlot(slot + 1); }
                @Override public @org.jetbrains.annotations.NotNull ItemStack insertItem(int slot, @org.jetbrains.annotations.NotNull ItemStack stack, boolean simulate) {
                    if (slot + 1 != SLOT_CONTAINER_A && slot + 1 != SLOT_CONTAINER_B) return stack;
                    return getInventory().insertItem(slot + 1, stack, simulate);
                }
                @Override public @org.jetbrains.annotations.NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
                    if (slot + 1 != SLOT_OUTPUT_A && slot + 1 != SLOT_OUTPUT_B) return ItemStack.EMPTY;
                    return getInventory().extractItem(slot + 1, amount, simulate);
                }
                @Override public int getSlotLimit(int slot) { return getInventory().getSlotLimit(slot + 1); }
                @Override public boolean isItemValid(int slot, @org.jetbrains.annotations.NotNull ItemStack stack) { return slot + 1 == SLOT_CONTAINER_A || slot + 1 == SLOT_CONTAINER_B; }
            })).cast();
        }
        return super.getHbmCapability(cap, side);
    }

    @Override
    public void invalidateHbmCaps() {
        super.invalidateHbmCaps();
        sided.values().forEach(com.hbm_m.platform.LazyCap::invalidate);
        sided.clear();
    }
    *///?}


    @Override
    public @Nullable Object getItemHandler(@Nullable Direction side) {
        if (side == null) return this.inventory;
        //? if forge {
        return getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER, side).resolve().orElse(null);
        //?} elif neoforge {
        /*return getHbmCapability(com.hbm_m.platform.HbmCap.ITEM_HANDLER, side).orElse(null);
        *///?} else {
        /*return this.inventory;
        *///?}
    }
    @Override
    protected Component getDefaultName() {
        return Component.translatable("block.hbm_m.pa_detector");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new com.hbm_m.inventory.menu.PADetectorMenu(id, inv, this);
    }

    /** Original {@code usage} - for the readiness indicator in the GUI. */
    public static long getUsage() { return USAGE; }

    // ── Redstone-over-Radio (1:1 TileEntityPADetector) ──

    @Override
    public String[] getFunctionInfo() {
        return new String[] {
            PREFIX_VALUE + "temperature",
            PREFIX_VALUE + "pfmcold",
            PREFIX_VALUE + "pfm"
        };
    }

    @Override
    public String provideRORValue(String name) {
        if ((PREFIX_VALUE + "temperature").equals(name)) return "" + (int) this.temperature;
        if ((PREFIX_VALUE + "pfmcold").equals(name))     return "" + coolantTanks[0].getFill();
        if ((PREFIX_VALUE + "pfm").equals(name))         return "" + coolantTanks[1].getFill();
        return null;
    }
}
