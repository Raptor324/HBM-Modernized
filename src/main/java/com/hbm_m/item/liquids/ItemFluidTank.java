package com.hbm_m.item.liquids;

import com.hbm_m.api.fluids.HbmFluidRegistry;
import com.hbm_m.api.fluids.VanillaFluidEquivalence;
import com.hbm_m.inventory.FluidContainerRegistry;
import com.hbm_m.inventory.fluid.FluidType;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.platform.StackNbt;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
//? if forge {
import net.minecraft.core.Direction;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import org.jetbrains.annotations.NotNull;
//?}

/**
 * 1:1 port of {@code com.hbm.items.machine.ItemFluidTank} ({@code fluid_tank_full}, {@code fluid_tank_lead_full},
 * {@code fluid_barrel_full}, {@code fluid_pack_full}). The fluid type (metadata ID in 1.7.10) is stored in NBT
 * {@code "type"} as a registry name. Pass 1 (overlay) is tinted with the fluid color, and crafting returns the empty
 * container ({@code setContainerItem}).
 *
 * <p>Exposes a read/drain-only atomic {@link IFluidHandlerItem} capability so external mods (such as AE2 filter slots
 * and fluid terminals, Create, Mekanism, etc.) recognize the contained fluid via standard {@code FluidUtil} queries.
 * Forge binds it via {@code initCapabilities}; NeoForge registers it in {@code ModCapabilities.register} (and 26.x
 * bridges it to {@code Capabilities.Fluid.ITEM} via {@code TransferBridge}).
 */
public class ItemFluidTank extends Item {

    public static final String NBT_TYPE = "type";

    private final Supplier<Item> empty;

    public ItemFluidTank(Properties properties, Supplier<Item> empty) {
        super(properties);
        this.empty = empty;
    }

    public static ItemStack make(Item item, Fluid fluid, int count) {
        ItemStack stack = new ItemStack(item, count);
        setFluid(stack, fluid);
        return stack;
    }

    public static void setFluid(ItemStack stack, Fluid fluid) {
        StackNbt.orCreate(stack).putString(NBT_TYPE, BuiltInRegistries.FLUID.getKey(fluid).toString());
    }

    /** Equivalent to 1.7.10 {@code Fluids.fromID(meta)}; returns {@code NONE} if NBT is absent. */
    public static Fluid getFluid(ItemStack stack) {
        if (!StackNbt.has(stack) || !StackNbt.read(stack).contains(NBT_TYPE)) return ModFluids.NONE.getSource();
        ResourceLocation id = ResourceLocation.tryParse(StackNbt.read(stack).getString(NBT_TYPE));
        Fluid f = id == null ? Fluids.EMPTY : BuiltInRegistries.FLUID.get(id);
        return f == null || f == Fluids.EMPTY ? ModFluids.NONE.getSource() : f;
    }

    public static Component fluidName(Fluid fluid) {
        return FluidType.forFluid(fluid).getLocalizedName();
    }

    /** Equivalent to 1.7.10 {@code getSubItems}: all fluids in display order that this container accepts. */
    public List<ItemStack> getSubItems() {
        List<ItemStack> list = new ArrayList<>();
        for (ModFluids.FluidEntry entry : HbmFluidRegistry.getOrderedFluids()) {
            Fluid f = entry.getSource();
            if (f == ModFluids.NONE.getSource()) continue;
            if (accepts(f)) list.add(make(this, f, 1));
        }
        return list;
    }

    protected boolean accepts(Fluid f) {
        FluidType type = FluidType.forFluid(f);
        if (type.hasNoContainer()) return false;
        if (type.needsLeadContainer()) return this == com.hbm_m.item.ModItems.FLUID_TANK_LEAD_FULL.get();
        return true;
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable(getDescriptionId(stack), fluidName(getFluid(stack)));
    }

    /** Equivalent to 1.7.10 {@code getColorFromItemStack}: pass 0 is white, pass 1 uses the fluid color. */
    public int getColor(ItemStack stack, int pass) {
        if (pass == 0) return 0xFFFFFF;
        int j = HbmFluidRegistry.getTintColor(getFluid(stack));
        if (j < 0) j = 0xFFFFFF;
        return j;
    }

    @Nullable
    public Item getEmpty() {
        return empty == null ? null : empty.get();
    }

    @Override
    public boolean hasCraftingRemainingItem(ItemStack stack) {
        return getEmpty() != null;
    }

    @Override
    public ItemStack getCraftingRemainingItem(ItemStack stack) {
        Item e = getEmpty();
        return e == null ? ItemStack.EMPTY : new ItemStack(e);
    }

    /** Replacement for metadata-based fluid lookup from 1.7.10. */
    public static CompoundTag tagFor(Fluid fluid) {
        CompoundTag tag = new CompoundTag();
        tag.putString(NBT_TYPE, BuiltInRegistries.FLUID.getKey(fluid).toString());
        return tag;
    }

    // NeoForge counterpart: ModCapabilities.registerBatteryItemCaps (RegisterCapabilitiesEvent)
    //? if forge {
    @Override
    public ICapabilityProvider initCapabilities(ItemStack stack, @Nullable CompoundTag nbt) {
        return new FluidTankCapabilityProvider(stack);
    }
    //?}

    /**
     * Atomic (all-or-nothing) {@link IFluidHandlerItem} adapter for fixed-volume {@link ItemFluidTank} containers,
     * following vanilla {@code FluidBucketWrapper} semantics.
     */
    public static class FluidTankCapabilityHandler implements IFluidHandlerItem {
        private ItemStack container;

        public FluidTankCapabilityHandler(ItemStack container) {
            this.container = container;
        }

        private FluidStack resolveContainedFluid() {
            if (container.isEmpty() || !(container.getItem() instanceof ItemFluidTank)) {
                return FluidStack.EMPTY;
            }
            Fluid fluid = ItemFluidTank.getFluid(container);
            if (fluid == null || fluid == Fluids.EMPTY || fluid == ModFluids.NONE.getSource()) {
                return FluidStack.EMPTY;
            }
            int amount = FluidContainerRegistry.getFluidContent(container, fluid);
            if (amount <= 0) {
                return FluidStack.EMPTY;
            }
            Fluid exposed = VanillaFluidEquivalence.forVanillaContainerFill(fluid);
            return new FluidStack(exposed, amount);
        }

        @Override
        public ItemStack getContainer() {
            return container;
        }

        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return tank == 0 ? resolveContainedFluid() : FluidStack.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            if (tank != 0) return 0;
            FluidStack contained = resolveContainedFluid();
            return contained.isEmpty() ? 0 : contained.getAmount();
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return false;
        }

        @Override
        public int fill(FluidStack resource, IFluidHandler.FluidAction action) {
            return 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, IFluidHandler.FluidAction action) {
            if (container.getCount() != 1 || resource.isEmpty()) {
                return FluidStack.EMPTY;
            }
            FluidStack contained = resolveContainedFluid();
            if (contained.isEmpty()
                    || !VanillaFluidEquivalence.sameSubstance(contained.getFluid(), resource.getFluid())
                    || resource.getAmount() < contained.getAmount()) {
                return FluidStack.EMPTY;
            }
            return drainAll(contained, action);
        }

        @Override
        public FluidStack drain(int maxDrain, IFluidHandler.FluidAction action) {
            if (container.getCount() != 1 || maxDrain <= 0) {
                return FluidStack.EMPTY;
            }
            FluidStack contained = resolveContainedFluid();
            if (contained.isEmpty() || maxDrain < contained.getAmount()) {
                return FluidStack.EMPTY;
            }
            return drainAll(contained, action);
        }

        private FluidStack drainAll(FluidStack contained, IFluidHandler.FluidAction action) {
            if (action.execute()) {
                ItemStack emptyContainer = FluidContainerRegistry.getEmptyContainer(container);
                if (emptyContainer == null) {
                    Item fallbackEmpty = container.getItem() instanceof ItemFluidTank tank ? tank.getEmpty() : null;
                    emptyContainer = fallbackEmpty != null ? new ItemStack(fallbackEmpty) : ItemStack.EMPTY;
                }
                this.container = emptyContainer;
            }
            return contained;
        }
    }

    //? if forge {
    private static class FluidTankCapabilityProvider implements ICapabilityProvider {
        private final FluidTankCapabilityHandler handler;
        private final LazyOptional<IFluidHandlerItem> optional;

        FluidTankCapabilityProvider(ItemStack stack) {
            this.handler = new FluidTankCapabilityHandler(stack);
            this.optional = LazyOptional.of(() -> handler);
        }

        @NotNull
        @Override
        public <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
            return cap == ForgeCapabilities.FLUID_HANDLER_ITEM
                    ? optional.cast()
                    : LazyOptional.empty();
        }
    }
    //?}
}
