package com.hbm_m.block.machines.icf;

import java.util.List;
import java.util.function.Supplier;

import com.hbm_m.item.ModItems;
import com.hbm_m.item.material.MaterialShape;
import com.hbm_m.item.material.ModMaterialItems;
import com.hbm_m.item.material.ModMaterials;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import org.jetbrains.annotations.Nullable;

/**
 * 1:1 port of the tool behavior from {@code BlockICFComponent} / {@code BlockToolConversion}
 * (1.7.10): the shell parts of the ICF reactor are finished <b>in place</b>.
 *
 * <p>The conversion table matches {@code BlockToolConversion.registerRecipes()} verbatim:</p>
 * <ul>
 *   <li>Blowtorch on the <b>vessel wall</b>, with a bismoid bronze cast plate in inventory,
 *       produces the welded wall.</li>
 *   <li>Riveting tool on the <b>component</b>, with a steel cast plate and four bolts, produces
 *       the riveted component.</li>
 * </ul>
 *
 * <p>This is not optional: the {@link ICFStructBlock assembly core} explicitly requires the
 * <b>finished</b> parts - the reactor will not assemble with raw walls.</p>
 *
 * <p><b>Note:</b> in the original these are five metadata values of one block, whereas here they
 * are five separate blocks - conversion therefore sets the successor block instead of the metadata
 * number. The ingredients are unchanged.</p>
 */
public class ICFComponentBlock extends Block implements com.hbm_m.api.block.IToolable {

    /** What is used to convert - {@code ToolType} in the original. */
    public enum Tool { TORCH, BOLT }

    @Nullable private final Tool tool;
    @Nullable private final Supplier<Block> result;

    /** A shell part with no further upgrade stage. */
    public ICFComponentBlock(Properties properties) {
        this(properties, null, null);
    }

    public ICFComponentBlock(Properties properties, @Nullable Tool tool, @Nullable Supplier<Block> result) {
        super(properties);
        this.tool = tool;
        this.result = result;
    }

    /** The material consumed by the conversion ({@code BlockToolConversion.registerRecipes}). */
    private List<CostEntry> cost() {
        if (tool == Tool.TORCH) {
            // ANY_BISMOIDBRONZE.plateCast() = bismoid bronze or arsenic bronze cast plate
            return List.of(new CostEntry(List.of(
                    ModMaterialItems.item(ModMaterials.BBRONZE, MaterialShape.PLATE_CAST),
                    ModMaterialItems.item(ModMaterials.ABRONZE, MaterialShape.PLATE_CAST)), 1));
        }
        return List.of(
                new CostEntry(List.of(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE_CAST)), 1),
                // Original: DURA.bolt() - Durasteel is called High-Speed Steel in this port.
                new CostEntry(List.of(ModItems.BOLT_DURA_STEEL.get()), 4));
    }

    private record CostEntry(List<Item> items, int count) {}

    /** 1:1 {@code BlockToolConversion.onScrew}: Werkzeug passt, Material vorhanden -> Nachfolgeblock. */
    @Override
    public boolean onScrew(Level level, Player player, BlockPos pos, net.minecraft.core.Direction side, float fX, float fY, float fZ,
                           InteractionHand hand, com.hbm_m.api.block.IToolable.ToolType toolType) {
        if (level.isClientSide()) return false;
        if (result == null || tool == null || !tool.name().equals(toolType.name())) return false;

        // Original: InventoryUtil.doesPlayerHaveAStacks(player, list, true) - check first, then take.
        List<CostEntry> cost = cost();
        for (CostEntry entry : cost) {
            if (countInInventory(player, entry.items()) < entry.count()) return false;
        }
        for (CostEntry entry : cost) consume(player, entry.items(), entry.count());

        level.setBlock(pos, result.get().defaultBlockState(), 3);
        return true;
    }

    private static int countInInventory(Player player, List<Item> items) {
        int count = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (items.contains(stack.getItem())) count += stack.getCount();
        }
        return count;
    }

    private static void consume(Player player, List<Item> items, int amount) {
        for (int i = 0; i < player.getInventory().getContainerSize() && amount > 0; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!items.contains(stack.getItem())) continue;

            int taken = Math.min(amount, stack.getCount());
            stack.shrink(taken);
            amount -= taken;
        }
    }

}
