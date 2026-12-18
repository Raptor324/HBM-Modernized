package com.hbm_m.platform.legacy;

import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * [26.x] Sammelstelle für kleine API-Lücken ohne direktes Gegenstück (Regel {@code mc26_compat}). Jede Methode nennt,
 * was sie ersetzt; Platzhalter ohne Wirkung sind als solche markiert.
 */
public final class Compat26 {

	private Compat26() {
	}

	/** {@code Level#getMoonPhase()}: Mondphase 0..7 aus dem Umgebungsattribut. */
	public static int moonPhase(Level level) {
		return level.environmentAttributes().getValue(EnvironmentAttributes.MOON_PHASE, net.minecraft.core.BlockPos.ZERO).index();
	}

	/** {@code DimensionType#natural()}: Näherung „Oberwelt-artig“ (Himmelslicht, keine Decke). */
	public static boolean naturalDimension(Level level) {
		return level.dimensionType().hasSkyLight() && !level.dimensionType().hasCeiling();
	}

	/** {@code DimensionType#ultraWarm()}: Wasser verdampft (Nether). */
	public static boolean ultraWarm(Level level) {
		return level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, net.minecraft.core.BlockPos.ZERO);
	}

	/** {@code AbstractFurnaceBlockEntity.getFuel().getOrDefault(item, 0)}: Brennzeit über die COOKING_FUEL-Komponente. */
	public static int fuelTime(Item item) {
		return com.hbm_m.platform.ItemHooks.getFuelBurnTime(new ItemStack(item));
	}

	/** {@code AbstractFurnaceBlockEntity.isFuel(stack)}. */
	public static boolean isFuel(ItemStack stack) {
		return com.hbm_m.platform.ItemHooks.getFuelBurnTime(stack) > 0;
	}

	/** {@code FogRenderer.setupNoFog()}: Nebel kommt in 26.x aus dem Render-State. Platzhalter ohne Wirkung. */
	public static void setupNoFog() {
	}

	/** {@code MobEffectInstance#getCures().clear()}: Heilmittel gibt es in 26.x nicht mehr. Platzhalter ohne Wirkung. */
	public static void clearCures(net.minecraft.world.effect.MobEffectInstance effect) {
	}

	/** {@code entity.swinging = false}: das Feld ist in 26.x nicht mehr zugänglich. Platzhalter ohne Wirkung. */
	public static void stopSwinging(LivingEntity entity) {
	}

	/** {@code Minecraft.useShaderTransparency()} (Fabulous-Grafik) gibt es in 26.x nicht mehr. */
	public static boolean useShaderTransparency() {
		return false;
	}

	/** {@code LivingEntity#invulnerableDuration} (Standard 20 Ticks). */
	public static int invulnerableDuration(LivingEntity entity) {
		return 20;
	}

	/** {@code Player#bob/oBob} (Kamerawippen beim Gehen) gibt es in 26.x am Spieler nicht mehr. */
	public static float bob(Player player) {
		return 0.0F;
	}

	/** Lesesicht auf {@code BLOCK_ENTITY_DATA} wie das alte {@code CustomData} ({@code copyTag()}). */
	public record BeData(net.minecraft.nbt.CompoundTag tag) {
		public net.minecraft.nbt.CompoundTag copyTag() {
			return tag.copy();
		}
	}

	/** {@code stack.get(BLOCK_ENTITY_DATA)} als {@code CustomData} (1.21.1); in 26.x {@code TypedEntityData}. */
	public static BeData beData(ItemStack stack) {
		net.minecraft.world.item.component.TypedEntityData<net.minecraft.world.level.block.entity.BlockEntityType<?>> typed =
				stack.get(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA);
		return typed == null ? null : new BeData(typed.getUnsafe());
	}

	/** {@code stack.set(BLOCK_ENTITY_DATA, CustomData.of(tag))}: Typ aus vorhandener Komponente, "id" oder dem Block. */
	public static void setBlockEntityData(ItemStack stack, net.minecraft.nbt.CompoundTag tag) {
		net.minecraft.world.level.block.entity.BlockEntityType<?> type = blockEntityType(stack, tag);
		if (type == null) return;
		net.minecraft.nbt.CompoundTag copy = tag.copy();
		copy.remove("id");
		stack.set(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA, net.minecraft.world.item.component.TypedEntityData.of(type, copy));
	}

	private static net.minecraft.world.level.block.entity.BlockEntityType<?> blockEntityType(ItemStack stack, net.minecraft.nbt.CompoundTag tag) {
		var typed = stack.get(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA);
		if (typed != null) return typed.type();
		net.minecraft.resources.Identifier id = net.minecraft.resources.Identifier.tryParse(tag.getStringOr("id", ""));
		if (id != null && net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.containsKey(id)) {
			return net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getValue(id);
		}
		if (stack.getItem() instanceof net.minecraft.world.item.BlockItem blockItem
				&& blockItem.getBlock() instanceof net.minecraft.world.level.block.EntityBlock entityBlock) {
			var be = entityBlock.newBlockEntity(net.minecraft.core.BlockPos.ZERO, blockItem.getBlock().defaultBlockState());
			if (be != null) return be.getType();
		}
		return null;
	}

	/** {@code ContainerHelper.loadAllItems(tag, items, registries)} (1.21.1): Liste "Items" mit "Slot". */
	public static void loadAllItems(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.NonNullList<ItemStack> items,
			net.minecraft.core.HolderLookup.Provider registries) {
		net.minecraft.nbt.ListTag list = tag.getListOrEmpty("Items");
		for (int i = 0; i < list.size(); i++) {
			net.minecraft.nbt.CompoundTag entry = list.getCompoundOrEmpty(i);
			int slot = entry.getByteOr("Slot", (byte) 0) & 255;
			if (slot < items.size()) items.set(slot, com.hbm_m.platform.StackNbt.parse(entry, registries));
		}
	}

	/** {@code ContainerHelper.saveAllItems(tag, items, registries)} (1.21.1). */
	public static net.minecraft.nbt.CompoundTag saveAllItems(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.NonNullList<ItemStack> items,
			net.minecraft.core.HolderLookup.Provider registries) {
		net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
		for (int i = 0; i < items.size(); i++) {
			ItemStack stack = items.get(i);
			if (stack.isEmpty()) continue;
			net.minecraft.nbt.CompoundTag entry = new net.minecraft.nbt.CompoundTag();
			entry.putByte("Slot", (byte) i);
			list.add(com.hbm_m.platform.StackNbt.save(stack, entry, registries));
		}
		if (!list.isEmpty()) tag.put("Items", list);
		return tag;
	}

	/** {@code StateHolder#getValues()} als Map (26.x liefert einen Stream bzw. keine Map mehr). */
	public static java.util.Map<net.minecraft.world.level.block.state.properties.Property<?>, Comparable<?>> valuesMap(
			net.minecraft.world.level.block.state.StateHolder<?, ?> state) {
		java.util.Map<net.minecraft.world.level.block.state.properties.Property<?>, Comparable<?>> map = new java.util.LinkedHashMap<>();
		for (net.minecraft.world.level.block.state.properties.Property<?> property : state.getProperties()) {
			map.put(property, state.getValue(property));
		}
		return map;
	}

	/** {@code buf.readCollection(ArrayList::new, b -> b.readBlockPos())}. */
	public static java.util.List<net.minecraft.core.BlockPos> readBlockPosList(net.minecraft.network.FriendlyByteBuf buf) {
		int size = buf.readVarInt();
		java.util.List<net.minecraft.core.BlockPos> list = new java.util.ArrayList<>(size);
		for (int i = 0; i < size; i++) list.add(buf.readBlockPos());
		return list;
	}

	/** {@code buf.writeCollection(list, (b, pos) -> b.writeBlockPos(pos))}. */
	public static void writeBlockPosList(net.minecraft.network.FriendlyByteBuf buf, java.util.Collection<net.minecraft.core.BlockPos> list) {
		buf.writeVarInt(list.size());
		for (net.minecraft.core.BlockPos pos : list) buf.writeBlockPos(pos);
	}

	/** {@code options.hideGui} (F1): in 26.x {@code Minecraft.gui.hud.isHidden()}. */
	public static boolean hideGui(net.minecraft.client.Options options) {
		net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
		return mc != null && mc.gui != null && mc.gui.hud != null && mc.gui.hud.isHidden();
	}

	/**
	 * {@code RenderLivingEvent#getEntity()}: 26.x liefert nur den Render-State; die Entity hängt
	 * {@code client.RenderedEntity26} als Render-Daten an (nur clientseitig aufrufen).
	 */
	public static LivingEntity renderedEntity(Object renderLivingEvent) {
		return com.hbm_m.platform.legacy.client.RenderedEntity26.of(renderLivingEvent);
	}

	/** {@code new BlendMode(...)}: Mojangs GL-Blendzustand gibt es in 26.x nicht mehr. Platzhalter. */
	public static Object blendMode(int... args) {
		return null;
	}

	/** Integration ohne 26.x-Fassung (Create, Curios …): Aufruf entfällt. */
	public static void unavailable(String integration) {
	}

	/** Integration ohne 26.x-Fassung: leerer Stack. */
	public static ItemStack unavailableStack(String integration) {
		return ItemStack.EMPTY;
	}

	/** {@code DhRenderBridge.isIrisLodOverrideActive()}: ohne Distant Horizons in 26.x immer {@code false}. */
	public static boolean dhLodOverrideActive() {
		return false;
	}
}
