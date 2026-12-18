package com.hbm_m.platform.legacy.transfer;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentMap;

import com.google.common.collect.MapMaker;
import com.hbm_m.platform.legacy.energy.IEnergyStorage;
import com.hbm_m.platform.legacy.fluids.capability.IFluidHandler;
import com.hbm_m.platform.legacy.fluids.capability.IFluidHandler.FluidAction;
import com.hbm_m.platform.legacy.items.IItemHandler;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/**
 * [26.x] Zeigt die alten Handler der Mod nach außen als Transfer-API (Trichter, Rohre fremder Mods).
 *
 * <p>Die alten Handler kennen kein Zurückrollen. Innerhalb einer Transaktion wird deshalb nur simuliert und vorgemerkt,
 * ausgeführt wird beim Abschluss. Je altem Handler gibt es nur einen Adapter, damit sich zwei Abfragen derselben
 * Transaktion dieselben Vormerkungen teilen.
 */
public final class LegacyToTransfer {

	private static final ConcurrentMap<IItemHandler, Items> ITEMS = new MapMaker().weakKeys().weakValues().makeMap();
	private static final ConcurrentMap<IFluidHandler, Fluids> FLUIDS = new MapMaker().weakKeys().weakValues().makeMap();
	private static final ConcurrentMap<IEnergyStorage, Energy> ENERGY = new MapMaker().weakKeys().weakValues().makeMap();

	private LegacyToTransfer() {}

	public static ResourceHandler<ItemResource> items(IItemHandler handler) {
		return handler == null ? null : ITEMS.computeIfAbsent(handler, Items::new);
	}

	public static ResourceHandler<FluidResource> fluids(IFluidHandler handler) {
		return handler == null ? null : FLUIDS.computeIfAbsent(handler, Fluids::new);
	}

	public static EnergyHandler energy(IEnergyStorage storage) {
		return storage == null ? null : ENERGY.computeIfAbsent(storage, Energy::new);
	}

	/** Vormerkung: positive Menge = einlegen, negative = entnehmen. */
	private record Pending<R>(R resource, int amount) {}

	private static final class Items extends SnapshotJournal<Map<Integer, Pending<ItemResource>>> implements ResourceHandler<ItemResource> {

		private final IItemHandler handler;
		private Map<Integer, Pending<ItemResource>> pending = new HashMap<>();

		private Items(IItemHandler handler) {
			this.handler = handler;
		}

		@Override
		public int size() {
			return handler.getSlots();
		}

		@Override
		public ItemResource getResource(int index) {
			ItemStack stack = handler.getStackInSlot(index);
			Pending<ItemResource> p = pending.get(index);
			if (p == null) return ItemResource.of(stack);
			return stack.getCount() + p.amount <= 0 ? ItemResource.EMPTY : p.resource;
		}

		@Override
		public long getAmountAsLong(int index) {
			Pending<ItemResource> p = pending.get(index);
			return Math.max(0, handler.getStackInSlot(index).getCount() + (p == null ? 0 : p.amount));
		}

		@Override
		public long getCapacityAsLong(int index, ItemResource resource) {
			int limit = handler.getSlotLimit(index);
			return resource.isEmpty() ? limit : Math.min(limit, resource.getMaxStackSize());
		}

		@Override
		public boolean isValid(int index, ItemResource resource) {
			return handler.isItemValid(index, resource.toStack(1));
		}

		@Override
		public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
			if (amount <= 0 || resource.isEmpty()) return 0;
			Pending<ItemResource> p = pending.get(index);
			if (p != null && (p.amount < 0 || !p.resource.equals(resource))) return 0;
			int before = p == null ? 0 : p.amount;
			int total = before + amount;
			int accepted = total - handler.insertItem(index, resource.toStack(total), true).getCount() - before;
			if (accepted <= 0) return 0;
			updateSnapshots(transaction);
			pending.put(index, new Pending<>(resource, before + accepted));
			return accepted;
		}

		@Override
		public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
			if (amount <= 0 || resource.isEmpty() || !resource.matches(handler.getStackInSlot(index))) return 0;
			Pending<ItemResource> p = pending.get(index);
			if (p != null && p.amount > 0) return 0;
			int before = p == null ? 0 : -p.amount;
			ItemStack simulated = handler.extractItem(index, before + amount, true);
			if (!resource.matches(simulated)) return 0;
			int taken = simulated.getCount() - before;
			if (taken <= 0) return 0;
			updateSnapshots(transaction);
			pending.put(index, new Pending<>(resource, -(before + taken)));
			return taken;
		}

		@Override
		protected Map<Integer, Pending<ItemResource>> createSnapshot() {
			return new HashMap<>(pending);
		}

		@Override
		protected void revertToSnapshot(Map<Integer, Pending<ItemResource>> snapshot) {
			pending = snapshot;
		}

		@Override
		protected void onRootCommit(Map<Integer, Pending<ItemResource>> original) {
			Map<Integer, Pending<ItemResource>> todo = pending;
			pending = new HashMap<>();
			todo.forEach((slot, p) -> {
				if (p.amount < 0) handler.extractItem(slot, -p.amount, false);
			});
			todo.forEach((slot, p) -> {
				if (p.amount > 0) handler.insertItem(slot, p.resource.toStack(p.amount), false);
			});
		}
	}

	private static final class Fluids extends SnapshotJournal<Map<FluidResource, Integer>> implements ResourceHandler<FluidResource> {

		private final IFluidHandler handler;
		/** Je Flüssigkeit, nicht je Tank: der alte Handler verteilt selbst. */
		private Map<FluidResource, Integer> pending = new HashMap<>();

		private Fluids(IFluidHandler handler) {
			this.handler = handler;
		}

		@Override
		public int size() {
			return handler.getTanks();
		}

		@Override
		public FluidResource getResource(int index) {
			return FluidResource.of(handler.getFluidInTank(index));
		}

		@Override
		public long getAmountAsLong(int index) {
			return handler.getFluidInTank(index).getAmount();
		}

		@Override
		public long getCapacityAsLong(int index, FluidResource resource) {
			return handler.getTankCapacity(index);
		}

		@Override
		public boolean isValid(int index, FluidResource resource) {
			return handler.isFluidValid(index, resource.toStack(1));
		}

		@Override
		public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
			if (amount <= 0 || resource.isEmpty() || !isValid(index, resource)) return 0;
			int before = pending.getOrDefault(resource, 0);
			if (before < 0) return 0;
			int accepted = handler.fill(resource.toStack(before + amount), FluidAction.SIMULATE) - before;
			if (accepted <= 0) return 0;
			updateSnapshots(transaction);
			pending.put(resource, before + accepted);
			return accepted;
		}

		@Override
		public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
			if (amount <= 0 || resource.isEmpty() || !resource.matches(handler.getFluidInTank(index))) return 0;
			int before = -pending.getOrDefault(resource, 0);
			if (before < 0) return 0;
			FluidStack simulated = handler.drain(resource.toStack(before + amount), FluidAction.SIMULATE);
			int taken = simulated.getAmount() - before;
			if (taken <= 0) return 0;
			updateSnapshots(transaction);
			pending.put(resource, -(before + taken));
			return taken;
		}

		@Override
		protected Map<FluidResource, Integer> createSnapshot() {
			return new HashMap<>(pending);
		}

		@Override
		protected void revertToSnapshot(Map<FluidResource, Integer> snapshot) {
			pending = snapshot;
		}

		@Override
		protected void onRootCommit(Map<FluidResource, Integer> original) {
			Map<FluidResource, Integer> todo = pending;
			pending = new HashMap<>();
			todo.forEach((fluid, amount) -> {
				if (amount < 0) handler.drain(fluid.toStack(-amount), FluidAction.EXECUTE);
			});
			todo.forEach((fluid, amount) -> {
				if (amount > 0) handler.fill(fluid.toStack(amount), FluidAction.EXECUTE);
			});
		}
	}

	private static final class Energy extends SnapshotJournal<Integer> implements EnergyHandler {

		private final IEnergyStorage storage;
		private int pending;

		private Energy(IEnergyStorage storage) {
			this.storage = storage;
		}

		@Override
		public long getAmountAsLong() {
			return Math.max(0L, (long) storage.getEnergyStored() + pending);
		}

		@Override
		public long getCapacityAsLong() {
			return storage.getMaxEnergyStored();
		}

		@Override
		public int insert(int amount, TransactionContext transaction) {
			if (amount <= 0 || pending < 0 || !storage.canReceive()) return 0;
			int accepted = storage.receiveEnergy((int) Math.min(Integer.MAX_VALUE, (long) pending + amount), true) - pending;
			if (accepted <= 0) return 0;
			updateSnapshots(transaction);
			pending += accepted;
			return accepted;
		}

		@Override
		public int extract(int amount, TransactionContext transaction) {
			if (amount <= 0 || pending > 0 || !storage.canExtract()) return 0;
			int taken = storage.extractEnergy((int) Math.min(Integer.MAX_VALUE, (long) amount - pending), true) + pending;
			if (taken <= 0) return 0;
			updateSnapshots(transaction);
			pending -= taken;
			return taken;
		}

		@Override
		protected Integer createSnapshot() {
			return pending;
		}

		@Override
		protected void revertToSnapshot(Integer snapshot) {
			pending = snapshot;
		}

		@Override
		protected void onRootCommit(Integer original) {
			int todo = pending;
			pending = 0;
			if (todo > 0) storage.receiveEnergy(todo, false);
			else if (todo < 0) storage.extractEnergy(-todo, false);
		}
	}
}
