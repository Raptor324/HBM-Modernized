package com.hbm_m.platform.legacy;

import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * [26.x] Collection point for small API gaps without a direct counterpart (rule {@code mc26_compat}). Each method states
 * what it replaces; no-op placeholders are marked as such.
 */
public final class Compat26 {

	private Compat26() {
	}

	/** {@code Level#getMoonPhase()}: moon phase 0..7 from the environment attribute. */
	public static int moonPhase(Level level) {
		return level.environmentAttributes().getValue(EnvironmentAttributes.MOON_PHASE, net.minecraft.core.BlockPos.ZERO).index();
	}

	/** {@code DimensionType#natural()}: "overworld-like" approximation (sky light, no ceiling). */
	public static boolean naturalDimension(Level level) {
		return level.dimensionType().hasSkyLight() && !level.dimensionType().hasCeiling();
	}

	/** {@code DimensionType#ultraWarm()}: Wasser verdampft (Nether). */
	public static boolean ultraWarm(Level level) {
		return level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, net.minecraft.core.BlockPos.ZERO);
	}

	/** {@code AbstractFurnaceBlockEntity.getFuel().getOrDefault(item, 0)}: burn time via the COOKING_FUEL component. */
	public static int fuelTime(Item item) {
		return com.hbm_m.platform.ItemHooks.getFuelBurnTime(new ItemStack(item));
	}

	/** {@code AbstractFurnaceBlockEntity.isFuel(stack)}. */
	public static boolean isFuel(ItemStack stack) {
		return com.hbm_m.platform.ItemHooks.getFuelBurnTime(stack) > 0;
	}

	/** {@code FogRenderer.setupNoFog()}: in 26.x, fog comes from the render state. No-op placeholder. */
	public static void setupNoFog() {
	}

	/** {@code MobEffectInstance#getCures().clear()}: cures no longer exist in 26.x. No-op placeholder. */
	public static void clearCures(net.minecraft.world.effect.MobEffectInstance effect) {
	}

	/** {@code entity.swinging = false}: the field is no longer accessible in 26.x. No-op placeholder. */
	public static void stopSwinging(LivingEntity entity) {
	}

	/** {@code Minecraft.useShaderTransparency()} (Fabulous graphics) no longer exists in 26.x. */
	public static boolean useShaderTransparency() {
		return false;
	}

	/** {@code LivingEntity#invulnerableDuration} (Standard 20 Ticks). */
	public static int invulnerableDuration(LivingEntity entity) {
		return 20;
	}

	/** {@code Player#bob/oBob} (camera bobbing while walking) no longer exists on Player in 26.x. */
	public static float bob(Player player) {
		return 0.0F;
	}

	/** Read-only view of {@code BLOCK_ENTITY_DATA} like the old {@code CustomData} ({@code copyTag()}). */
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

	/** {@code stack.set(BLOCK_ENTITY_DATA, CustomData.of(tag))}: type from existing component, "id", or the block. */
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
		net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.tryParse(tag.getString("id"));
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

	/** {@code ContainerHelper.loadAllItems(tag, items, registries)} (1.21.1): "Items" list with "Slot". */
	public static void loadAllItems(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.NonNullList<ItemStack> items,
			net.minecraft.core.HolderLookup.Provider registries) {
		net.minecraft.nbt.ListTag list = tag.getListOrEmpty("Items");
		for (int i = 0; i < list.size(); i++) {
			net.minecraft.nbt.CompoundTag entry = list.getCompound(i);
			int slot = entry.getByte("Slot") & 255;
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

	/** {@code StateHolder#getValues()} as a Map (26.x returns a Stream or no Map anymore). */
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

	/** {@code options.hideGui} (F1): in 26.x {@code Minecraft.options.hideGui}. */
	public static boolean hideGui(net.minecraft.client.Options options) {
		net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
		return mc != null && mc.gui != null && mc.gui.hud != null && mc.options.hideGui;
	}

	/**
	 * {@code RenderLivingEvent#getEntity()}: 26.x only provides the render state; {@code client.RenderedEntity26}
	 * attaches the entity as render data (call client-side only).
	 */
	public static LivingEntity renderedEntity(Object renderLivingEvent) {
		return com.hbm_m.platform.legacy.client.RenderedEntity26.of(renderLivingEvent);
	}

	/** {@code new BlendMode(...)}: Mojang's GL blend state no longer exists in 26.x. Placeholder. */
	public static Object blendMode(int... args) {
		return null;
	}

	/** Integration without a 26.x version (Create, Curios …): call omitted. */
	public static void unavailable(String integration) {
	}

	/** Integration without a 26.x version: empty stack. */
	public static ItemStack unavailableStack(String integration) {
		return ItemStack.EMPTY;
	}

	/** {@code DhRenderBridge.isIrisLodOverrideActive()}: without Distant Horizons in 26.x, always {@code false}. */
	public static boolean dhLodOverrideActive() {
		return false;
	}
}
