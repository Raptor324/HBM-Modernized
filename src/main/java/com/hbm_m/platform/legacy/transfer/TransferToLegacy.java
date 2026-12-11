package com.hbm_m.platform.legacy.transfer;

import com.hbm_m.platform.legacy.energy.IEnergyStorage;
import com.hbm_m.platform.legacy.fluids.capability.IFluidHandler;
import com.hbm_m.platform.legacy.fluids.capability.IFluidHandlerItem;
import com.hbm_m.platform.legacy.items.IItemHandler;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/** [26.x] Zeigt Transfer-API-Handler (Truhen, Eimer, fremde Mods) der Mod als die alten Handler. */
public final class TransferToLegacy {

	private TransferToLegacy() {}

	public static IItemHandler items(ResourceHandler<ItemResource> handler) {
		return handler == null ? null : new Items(handler);
	}

	public static IFluidHandler fluids(ResourceHandler<FluidResource> handler) {
		return handler == null ? null : new Fluids(handler);
	}

	public static IEnergyStorage energy(EnergyHandler handler) {
		return handler == null ? null : new Energy(handler);
	}

	/** Arbeitet auf einer Kopie; das Ergebnis steht wie früher in {@link IFluidHandlerItem#getContainer()}. */
	public static IFluidHandlerItem fluidItem(ItemStack stack) {
		if (stack.isEmpty()) return null;
		ItemAccess access = ItemAccess.forHandlerIndex(
				new ItemStacksResourceHandler(NonNullList.of(ItemStack.EMPTY, stack.copy())), 0);
		ResourceHandler<FluidResource> handler = access.getCapability(Capabilities.Fluid.ITEM);
		return handler == null ? null : new FluidItem(handler, access);
	}

	@SuppressWarnings("deprecation")
	private static Transaction open() {
		return Transaction.open(Transaction.getCurrentOpenedTransaction());
	}

	private static final class Items implements IItemHandler {

		private final ResourceHandler<ItemResource> handler;

		private Items(ResourceHandler<ItemResource> handler) {
			this.handler = handler;
		}

		@Override
		public int getSlots() {
			return handler.size();
		}

		@Override
		public ItemStack getStackInSlot(int slot) {
			ItemResource resource = handler.getResource(slot);
			return resource.isEmpty() ? ItemStack.EMPTY : resource.toStack(handler.getAmountAsInt(slot));
		}

		@Override
		public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
			if (stack.isEmpty()) return ItemStack.EMPTY;
			try (Transaction transaction = open()) {
				int inserted = handler.insert(slot, ItemResource.of(stack), stack.getCount(), transaction);
				if (!simulate) transaction.commit();
				return stack.copyWithCount(stack.getCount() - inserted);
			}
		}

		@Override
		public ItemStack extractItem(int slot, int amount, boolean simulate) {
			ItemResource resource = handler.getResource(slot);
			if (resource.isEmpty() || amount <= 0) return ItemStack.EMPTY;
			try (Transaction transaction = open()) {
				int taken = handler.extract(slot, resource, Math.min(amount, resource.getMaxStackSize()), transaction);
				if (!simulate) transaction.commit();
				return taken <= 0 ? ItemStack.EMPTY : resource.toStack(taken);
			}
		}

		@Override
		public int getSlotLimit(int slot) {
			return handler.getCapacityAsInt(slot, handler.getResource(slot));
		}

		@Override
		public boolean isItemValid(int slot, ItemStack stack) {
			return !stack.isEmpty() && handler.isValid(slot, ItemResource.of(stack));
		}
	}

	private static class Fluids implements IFluidHandler {

		private final ResourceHandler<FluidResource> handler;

		private Fluids(ResourceHandler<FluidResource> handler) {
			this.handler = handler;
		}

		@Override
		public int getTanks() {
			return handler.size();
		}

		@Override
		public FluidStack getFluidInTank(int tank) {
			FluidResource resource = handler.getResource(tank);
			return resource.isEmpty() ? FluidStack.EMPTY : resource.toStack(handler.getAmountAsInt(tank));
		}

		@Override
		public int getTankCapacity(int tank) {
			return handler.getCapacityAsInt(tank, handler.getResource(tank));
		}

		@Override
		public boolean isFluidValid(int tank, FluidStack stack) {
			return !stack.isEmpty() && handler.isValid(tank, FluidResource.of(stack));
		}

		@Override
		public int fill(FluidStack stack, FluidAction action) {
			if (stack.isEmpty()) return 0;
			try (Transaction transaction = open()) {
				int filled = handler.insert(FluidResource.of(stack), stack.getAmount(), transaction);
				if (action.execute()) transaction.commit();
				return filled;
			}
		}

		@Override
		public FluidStack drain(FluidStack stack, FluidAction action) {
			return stack.isEmpty() ? FluidStack.EMPTY : drain(FluidResource.of(stack), stack.getAmount(), action);
		}

		@Override
		public FluidStack drain(int maxDrain, FluidAction action) {
			for (int i = 0; maxDrain > 0 && i < handler.size(); i++) {
				FluidResource resource = handler.getResource(i);
				if (resource.isEmpty()) continue;
				FluidStack drained = drain(resource, maxDrain, action);
				if (!drained.isEmpty()) return drained;
			}
			return FluidStack.EMPTY;
		}

		private FluidStack drain(FluidResource resource, int amount, FluidAction action) {
			try (Transaction transaction = open()) {
				int drained = handler.extract(resource, amount, transaction);
				if (action.execute()) transaction.commit();
				return drained <= 0 ? FluidStack.EMPTY : resource.toStack(drained);
			}
		}
	}

	private static final class FluidItem extends Fluids implements IFluidHandlerItem {

		private final ItemAccess access;

		private FluidItem(ResourceHandler<FluidResource> handler, ItemAccess access) {
			super(handler);
			this.access = access;
		}

		@Override
		public ItemStack getContainer() {
			ItemResource resource = access.getResource();
			return resource.isEmpty() ? ItemStack.EMPTY : resource.toStack(access.getAmount());
		}
	}

	private static final class Energy implements IEnergyStorage {

		private final EnergyHandler handler;

		private Energy(EnergyHandler handler) {
			this.handler = handler;
		}

		@Override
		public int receiveEnergy(int toReceive, boolean simulate) {
			if (toReceive <= 0) return 0;
			try (Transaction transaction = open()) {
				int inserted = handler.insert(toReceive, transaction);
				if (!simulate) transaction.commit();
				return inserted;
			}
		}

		@Override
		public int extractEnergy(int toExtract, boolean simulate) {
			if (toExtract <= 0) return 0;
			try (Transaction transaction = open()) {
				int extracted = handler.extract(toExtract, transaction);
				if (!simulate) transaction.commit();
				return extracted;
			}
		}

		@Override
		public int getEnergyStored() {
			return handler.getAmountAsInt();
		}

		@Override
		public int getMaxEnergyStored() {
			return handler.getCapacityAsInt();
		}

		/** Die Transfer-API fragt die Richtung nicht ab; das Ergebnis der Übertragung entscheidet. */
		@Override
		public boolean canExtract() {
			return true;
		}

		@Override
		public boolean canReceive() {
			return true;
		}
	}
}
