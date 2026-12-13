package com.hbm_m.platform.legacy.transfer;

import com.hbm_m.platform.legacy.LegacyCaps;
import com.hbm_m.platform.legacy.energy.IEnergyStorage;
import com.hbm_m.platform.legacy.fluids.capability.IFluidHandler.FluidAction;
import com.hbm_m.platform.legacy.fluids.capability.IFluidHandlerItem;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/**
 * [26.x] Bietet eigene Items (Batterien, Fässer, Lötlampe, Pipette …) der Transfer-API an, damit fremde
 * Maschinen sie laden, füllen und leeren können.
 *
 * <p>Die alten Handler schreiben direkt in den Stack. Darum arbeitet jeder Aufruf auf einer Kopie
 * eines einzelnen Items und tauscht das Ergebnis über {@link ItemAccess#exchange} in derselben
 * Transaktion aus; ein Abbruch der Transaktion verwirft damit auch die Änderung am Item.
 */
public final class LegacyItemToTransfer {

	private LegacyItemToTransfer() {}

	public static ResourceHandler<FluidResource> fluids(ItemAccess access) {
		return new Fluids(access);
	}

	public static EnergyHandler energy(ItemAccess access) {
		return new Energy(access);
	}

	/** Schreibt das veränderte Einzel-Item zurück; leerer Container heißt: Item verbraucht. */
	private static boolean writeBack(ItemAccess access, ItemStack result, TransactionContext transaction) {
		ItemResource current = access.getResource();
		if (current.isEmpty() || access.getAmount() < 1) return false;
		if (result.isEmpty()) return access.extract(current, 1, transaction) == 1;
		return access.exchange(ItemResource.of(result), 1, transaction) == 1;
	}

	private static ItemStack single(ItemAccess access) {
		ItemResource resource = access.getResource();
		return resource.isEmpty() || access.getAmount() < 1 ? ItemStack.EMPTY : resource.toStack(1);
	}

	private static final class Fluids implements ResourceHandler<FluidResource> {

		private final ItemAccess access;

		private Fluids(ItemAccess access) {
			this.access = access;
		}

		private IFluidHandlerItem legacy() {
			ItemStack one = single(access);
			return one.isEmpty() ? null : LegacyCaps.FLUID_HANDLER_ITEM.getCapability(one, null);
		}

		@Override
		public int size() {
			IFluidHandlerItem handler = legacy();
			return handler == null ? 0 : handler.getTanks();
		}

		@Override
		public FluidResource getResource(int index) {
			IFluidHandlerItem handler = legacy();
			return handler == null || index >= handler.getTanks() ? FluidResource.EMPTY : FluidResource.of(handler.getFluidInTank(index));
		}

		@Override
		public long getAmountAsLong(int index) {
			IFluidHandlerItem handler = legacy();
			return handler == null || index >= handler.getTanks() ? 0 : handler.getFluidInTank(index).getAmount();
		}

		@Override
		public long getCapacityAsLong(int index, FluidResource resource) {
			IFluidHandlerItem handler = legacy();
			return handler == null || index >= handler.getTanks() ? 0 : handler.getTankCapacity(index);
		}

		@Override
		public boolean isValid(int index, FluidResource resource) {
			IFluidHandlerItem handler = legacy();
			return handler != null && index < handler.getTanks() && !resource.isEmpty()
					&& handler.isFluidValid(index, resource.toStack(1));
		}

		@Override
		public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
			if (amount <= 0 || resource.isEmpty()) return 0;
			IFluidHandlerItem handler = legacy();
			if (handler == null) return 0;
			int filled = handler.fill(resource.toStack(amount), FluidAction.EXECUTE);
			if (filled <= 0) return 0;
			return writeBack(access, handler.getContainer(), transaction) ? filled : 0;
		}

		@Override
		public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
			if (amount <= 0 || resource.isEmpty()) return 0;
			IFluidHandlerItem handler = legacy();
			if (handler == null) return 0;
			FluidStack drained = handler.drain(resource.toStack(amount), FluidAction.EXECUTE);
			if (drained.isEmpty() || !resource.matches(drained)) return 0;
			return writeBack(access, handler.getContainer(), transaction) ? drained.getAmount() : 0;
		}
	}

	private static final class Energy implements EnergyHandler {

		private final ItemAccess access;

		private Energy(ItemAccess access) {
			this.access = access;
		}

		/** Liefert Kopie und Speicher zusammen, damit das Ergebnis zurückgeschrieben werden kann. */
		private record View(ItemStack stack, IEnergyStorage storage) {}

		private View legacy() {
			ItemStack one = single(access);
			if (one.isEmpty()) return null;
			IEnergyStorage storage = LegacyCaps.ENERGY_ITEM.getCapability(one, null);
			return storage == null ? null : new View(one, storage);
		}

		@Override
		public long getAmountAsLong() {
			View view = legacy();
			return view == null ? 0 : Math.max(0, view.storage().getEnergyStored());
		}

		@Override
		public long getCapacityAsLong() {
			View view = legacy();
			return view == null ? 0 : Math.max(0, view.storage().getMaxEnergyStored());
		}

		@Override
		public int insert(int amount, TransactionContext transaction) {
			if (amount <= 0) return 0;
			View view = legacy();
			if (view == null || !view.storage().canReceive()) return 0;
			int received = view.storage().receiveEnergy(amount, false);
			if (received <= 0) return 0;
			return writeBack(access, view.stack(), transaction) ? received : 0;
		}

		@Override
		public int extract(int amount, TransactionContext transaction) {
			if (amount <= 0) return 0;
			View view = legacy();
			if (view == null || !view.storage().canExtract()) return 0;
			int extracted = view.storage().extractEnergy(amount, false);
			if (extracted <= 0) return 0;
			return writeBack(access, view.stack(), transaction) ? extracted : 0;
		}
	}
}
