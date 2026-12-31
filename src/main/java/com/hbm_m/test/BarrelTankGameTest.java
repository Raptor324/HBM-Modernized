package com.hbm_m.test;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.machines.FluidDuctBlockEntity;
import com.hbm_m.blockentity.machines.MachineFluidTankBlockEntity;
import com.hbm_m.inventory.FluidContainerRegistry;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.liquids.FluidIdentifierItem;
import com.hbm_m.item.liquids.ItemFluidTank;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import com.hbm_m.platform.BlockEntityItemData;

/**
 * Barrels and fluid tanks (user report 2026-10-13 "Barrels/Tanks funktionieren nicht mehr"):
 * identifier slot, container fill/drain, pipe transfer, platform fluid capability per mode,
 * breaking with contents stored in item and replacing, infinite barrel.
 */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class BarrelTankGameTest {

    private BarrelTankGameTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new GameTestAssertException(msg);
    }

    private static Fluid water() { return ModFluids.WATER.getSource(); }

    private static Player makePlayer(GameTestHelper helper) {
        //? if < 1.21.1 {
        return helper.makeMockPlayer();
        //?} else {
        /*return helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        *///?}
    }

    private static MachineFluidTankBlockEntity place(GameTestHelper helper, Block block, BlockPos rel) {
        BlockPos pos = helper.absolutePos(rel);
        helper.getLevel().setBlock(pos, block.defaultBlockState(), Block.UPDATE_ALL);
        var be = helper.getLevel().getBlockEntity(pos);
        check(be instanceof MachineFluidTankBlockEntity, block + " hat keine Tank-Blockentitaet: " + be);
        return (MachineFluidTankBlockEntity) be;
    }

    private static ItemStack identifier(Fluid f) {
        ItemStack id = new ItemStack(ModItems.FLUID_IDENTIFIER.get());
        FluidIdentifierItem.setType(id, f, true);
        return id;
    }

    /** Fluid identifier sets the type, full containers fill, empty containers drain. */
    @GameTest(template = "empty3x3x3", batch = "barrel_tank", timeoutTicks = 200)
    public static void barrelLoadsAndUnloadsItems(GameTestHelper helper) {
        MachineFluidTankBlockEntity be = place(helper, ModBlocks.BARREL_STEEL.get(), new BlockPos(1, 1, 1));
        be.getItemHandler().setStackInSlot(MachineFluidTankBlockEntity.SLOT_ID_IN, identifier(water()));
        ItemStack full = ItemFluidTank.make(ModItems.FLUID_TANK_FULL.get(), water(), 2);
        int per = FluidContainerRegistry.getFluidContent(full, water());
        check(per > 0, "fluid_tank_full (Wasser) nicht in der FluidContainerRegistry");
        be.getItemHandler().setStackInSlot(MachineFluidTankBlockEntity.SLOT_LOAD_IN, full);

        helper.startSequence()
                .thenWaitUntil(() -> {
                    check(be.getFluidTank().getTankType() == water(), "Typ nicht Wasser: " + be.getFluidTank().getTankType());
                    check(be.getFluidTank().getFill() == 2 * per, "Fuellstand " + be.getFluidTank().getFill() + " statt " + (2 * per));
                })
                .thenExecute(() -> be.getItemHandler().setStackInSlot(MachineFluidTankBlockEntity.SLOT_UNLOAD_IN, new ItemStack(ModItems.FLUID_TANK_EMPTY.get(), 1)))
                .thenWaitUntil(() -> {
                    check(be.getFluidTank().getFill() == per, "Entladen: Fuellstand " + be.getFluidTank().getFill());
                    ItemStack out = be.getItemHandler().getStackInSlot(MachineFluidTankBlockEntity.SLOT_UNLOAD_OUT);
                    check(FluidContainerRegistry.getFluidContent(out, water()) == per, "Entladen: kein voller Behaelter im Ausgang: " + out);
                })
                .thenSucceed();
    }

    /** Full fluid barrel (fluid_barrel_full) and infinite barrel fill the tank. */
    @GameTest(template = "empty3x3x3", batch = "barrel_tank", timeoutTicks = 200)
    public static void fluidBarrelAndInfiniteFillTank(GameTestHelper helper) {
        MachineFluidTankBlockEntity a = place(helper, ModBlocks.BARREL_TCALLOY.get(), new BlockPos(0, 1, 1));
        MachineFluidTankBlockEntity b = place(helper, ModBlocks.BARREL_PLASTIC.get(), new BlockPos(2, 1, 1));
        a.getItemHandler().setStackInSlot(MachineFluidTankBlockEntity.SLOT_ID_IN, identifier(water()));
        b.getItemHandler().setStackInSlot(MachineFluidTankBlockEntity.SLOT_ID_IN, identifier(water()));
        ItemStack barrel = ItemFluidTank.make(ModItems.FLUID_BARREL_FULL.get(), water(), 1);
        int content = FluidContainerRegistry.getFluidContent(barrel, water());
        check(content > 0, "fluid_barrel_full (Wasser) nicht in der FluidContainerRegistry");
        a.getItemHandler().setStackInSlot(MachineFluidTankBlockEntity.SLOT_LOAD_IN, barrel);
        b.getItemHandler().setStackInSlot(MachineFluidTankBlockEntity.SLOT_LOAD_IN, new ItemStack(ModItems.FLUID_BARREL_INFINITE.get()));

        helper.succeedWhen(() -> {
            check(a.getFluidTank().getFill() == content, "fluid_barrel_full: Fuellstand " + a.getFluidTank().getFill() + " statt " + content);
            check(b.getFluidTank().getFill() == b.getFluidTank().getMaxFill(), "Unendliches Fass: Fuellstand " + b.getFluidTank().getFill());
            check(!b.getItemHandler().getStackInSlot(MachineFluidTankBlockEntity.SLOT_LOAD_IN).isEmpty()
                    || !b.getItemHandler().getStackInSlot(MachineFluidTankBlockEntity.SLOT_LOAD_OUT).isEmpty(), "Unendliches Fass verbraucht");
        });
    }

    /** Pipe: barrel A (mode 2 = output only) -> pipe -> barrel B (mode 0 = input only). */
    @GameTest(template = "empty3x3x3", batch = "barrel_tank", timeoutTicks = 200)
    public static void pipeMovesFluidBetweenBarrels(GameTestHelper helper) {
        MachineFluidTankBlockEntity a = place(helper, ModBlocks.BARREL_IRON.get(), new BlockPos(0, 1, 1));
        MachineFluidTankBlockEntity b = place(helper, ModBlocks.BARREL_STEEL.get(), new BlockPos(2, 1, 1));
        a.getFluidTank().conform(water());
        a.getFluidTank().setFill(4000);
        a.handleModeButton();
        a.handleModeButton();
        check(a.getMode() == 2 && b.getMode() == 0, "Modi " + a.getMode() + "/" + b.getMode());
        b.getFluidTank().conform(water());

        BlockPos duct = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(duct, ModBlocks.FLUID_DUCT.get().defaultBlockState(), Block.UPDATE_ALL);
        check(helper.getLevel().getBlockEntity(duct) instanceof FluidDuctBlockEntity, "kein Rohr");
        ((FluidDuctBlockEntity) helper.getLevel().getBlockEntity(duct)).setFluidType(water());

        helper.succeedWhen(() -> {
            check(b.getFluidTank().getFill() == 4000 && a.getFluidTank().getFill() == 0,
                    "Rohr: A=" + a.getFluidTank().getFill() + " B=" + b.getFluidTank().getFill());
        });
    }

    /**
     * Platform fluid capability (external mods, buckets on block): mode 0 receives, mode 2 outputs, mode 3 locks
     * (original numbering like getReceivingTanks/getSendingTanks).
     */
    @GameTest(template = "empty3x3x3", batch = "barrel_tank", timeoutTicks = 100)
    public static void platformCapabilityFollowsMode(GameTestHelper helper) {
        MachineFluidTankBlockEntity be = place(helper, ModBlocks.BARREL_STEEL.get(), new BlockPos(1, 1, 1));
        be.getFluidTank().conform(water());
        Level level = helper.getLevel();
        BlockPos pos = be.getBlockPos();
        var h = com.hbm_m.api.fluids.FluidBlockAccess.getFluidHandler(level, pos, Direction.UP);
        check(h != null, "keine Fluid-Capability");
        var stack = new net.minecraftforge.fluids.FluidStack(water(), 1000);
        var exec = net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
        // Mode 0: input only
        check(h.fill(stack.copy(), exec) == 1000, "Modus 0 (annehmen) verweigert fill");
        check(h.drain(500, exec).isEmpty(), "Modus 0 gibt ab");
        be.handleModeButton(); // 1 Puffer
        check(h.fill(stack.copy(), exec) == 1000, "Modus 1 (Puffer) verweigert fill");
        check(h.drain(500, exec).getAmount() == 500, "Modus 1 (Puffer) verweigert drain");
        be.handleModeButton(); // 2 output only
        check(h.fill(stack.copy(), exec) == 0, "Modus 2 nimmt an");
        check(h.drain(500, exec).getAmount() == 500, "Modus 2 (abgeben) verweigert drain");
        be.handleModeButton(); // 3 aus
        check(h.fill(stack.copy(), exec) == 0 && h.drain(500, exec).isEmpty(), "Modus 3 nicht gesperrt");
        check(be.getFluidTank().getFill() == 1000, "Endstand " + be.getFluidTank().getFill());
        helper.succeed();
    }

    /** Breaking: contents + mode stored in item, replacing restores both. */
    @GameTest(template = "empty3x3x3", batch = "barrel_tank", timeoutTicks = 100)
    public static void breakKeepsContentsAndReplaceRestores(GameTestHelper helper) {
        MachineFluidTankBlockEntity be = place(helper, ModBlocks.BARREL_STEEL.get(), new BlockPos(0, 1, 0));
        be.getFluidTank().conform(water());
        be.getFluidTank().setFill(5000);
        be.handleModeButton();
        ServerLevel level = helper.getLevel();
        BlockPos pos = be.getBlockPos();
        BlockState state = level.getBlockState(pos);
        var drops = Block.getDrops(state, level, pos, be);
        ItemStack item = drops.stream().filter(s -> s.is(ModBlocks.BARREL_STEEL.get().asItem())).findFirst().orElse(ItemStack.EMPTY);
        check(!item.isEmpty(), "kein Fass-Drop: " + drops);
        check(hasContents(item), "Fass-Drop ohne Inhalt");
        level.removeBlockEntity(pos);
        level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);

        BlockPos target = helper.absolutePos(new BlockPos(2, 1, 2));
        Player player = makePlayer(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, item);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(target.below()).add(0, 0.5, 0), Direction.UP, target.below(), false);
        BlockPlaceContext ctx = new BlockPlaceContext(level, player, InteractionHand.MAIN_HAND, item, hit);
        target = ctx.getClickedPos();
        var result = ((BlockItem) item.getItem()).place(ctx);
        check(result.consumesAction(), "Wiedersetzen fehlgeschlagen: " + result);
        var placed = level.getBlockEntity(target);
        check(placed instanceof MachineFluidTankBlockEntity, "kein Fass gesetzt");
        MachineFluidTankBlockEntity p = (MachineFluidTankBlockEntity) placed;
        check(p.getFluidTank().getTankType() == water() && p.getFluidTank().getFill() == 5000,
                "Inhalt verloren: " + p.getFluidTank().getTankType() + " " + p.getFluidTank().getFill());
        check(p.getMode() == 1, "Modus verloren: " + p.getMode());
        helper.succeed();
    }

    /** Actual block breaking (destroyBlock with drop): the dropped item, otherwise empty. */
    private static ItemStack breakAndCollect(ServerLevel level, BlockPos pos, Block block) {
        var box = new net.minecraft.world.phys.AABB(pos).inflate(3);
        level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box).forEach(net.minecraft.world.entity.Entity::discard);
        level.destroyBlock(pos, true);
        ItemStack found = ItemStack.EMPTY;
        for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box)) {
            if (e.getItem().is(block.asItem())) found = e.getItem().copy();
            e.discard();
        }
        return found;
    }

    /** Barrels and tanks: when broken while filled they keep contents and mode; when empty they have no data (stackable). */
    @GameTest(template = "empty15x7x15", batch = "barrel_tank_drop", timeoutTicks = 100)
    public static void realBreakKeepsContents(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos rel = new BlockPos(7, 1, 7);
        BlockPos pos = helper.absolutePos(rel);
        java.util.List<String> bad = new java.util.ArrayList<>();
        for (Block block : new Block[] { ModBlocks.BARREL_PLASTIC.get(), ModBlocks.BARREL_IRON.get(), ModBlocks.BARREL_STEEL.get(),
                ModBlocks.BARREL_CORRODED.get(), ModBlocks.BARREL_TCALLOY.get(), ModBlocks.BARREL_ANTIMATTER.get(),
                ModBlocks.FLUID_TANK.get(), ModBlocks.BAT9000.get(), ModBlocks.MACHINE_BIGASSTANK.get(), ModBlocks.ORBUS.get() }) {
            place(helper, block, rel);
            ItemStack empty = breakAndCollect(level, pos, block);
            if (empty.isEmpty()) bad.add(block + ": leer kein Drop");
            else if (com.hbm_m.platform.StackNbt.copy(empty) != null && !com.hbm_m.platform.StackNbt.copy(empty).isEmpty()) bad.add(block + ": leer mit Daten");

            MachineFluidTankBlockEntity be = place(helper, block, rel);
            be.getFluidTank().conform(water());
            be.getFluidTank().setFill(5000);
            be.handleModeButton();
            ItemStack full = breakAndCollect(level, pos, block);
            if (!hasContents(full)) { bad.add(block + ": voll ohne Inhalt"); continue; }

            MachineFluidTankBlockEntity again = place(helper, block, rel);
            block.setPlacedBy(level, pos, level.getBlockState(pos), null, full);
            if (again.getFluidTank().getTankType() != water() || again.getFluidTank().getFill() != 5000 || again.getMode() != 1)
                bad.add(block + ": nach Setzen " + again.getFluidTank().getFill() + " mB, Modus " + again.getMode());
            breakAndCollect(level, pos, block);
        }
        check(bad.isEmpty(), bad.toString());
        helper.succeed();
    }

    /** Contents on the item: original key {@code persistent}. */
    private static boolean hasContents(ItemStack stack) {
        var tag = com.hbm_m.platform.StackNbt.copy(stack);
        return tag != null && tag.contains(com.hbm_m.blockentity.IPersistentNBT.NBT_PERSISTENT_KEY);
    }

    /** Large tank (core) loads containers the same way. */
    @GameTest(template = "empty3x3x3", batch = "barrel_tank", timeoutTicks = 200)
    public static void bigTankCoreLoadsItems(GameTestHelper helper) {
        MachineFluidTankBlockEntity be = place(helper, ModBlocks.FLUID_TANK.get(), new BlockPos(1, 1, 1));
        be.getItemHandler().setStackInSlot(MachineFluidTankBlockEntity.SLOT_ID_IN, identifier(water()));
        ItemStack full = ItemFluidTank.make(ModItems.FLUID_TANK_FULL.get(), water(), 1);
        int per = FluidContainerRegistry.getFluidContent(full, water());
        be.getItemHandler().setStackInSlot(MachineFluidTankBlockEntity.SLOT_LOAD_IN, full);
        helper.succeedWhen(() -> check(be.getFluidTank().getFill() == per, "Tank: Fuellstand " + be.getFluidTank().getFill()));
    }

    /**
     * GUI slots: HBM containers (without platform capability) must be insertable into barrel, tank, and BAT9000
     * menus - full into the fill slot, empty into the drain slot (user report "cannot insert").
     */
    @GameTest(template = "empty3x3x3", batch = "barrel_tank", timeoutTicks = 100)
    public static void menuSlotsAcceptHbmContainers(GameTestHelper helper) {
        Player player = makePlayer(helper);
        MachineFluidTankBlockEntity be = place(helper, ModBlocks.BARREL_STEEL.get(), new BlockPos(1, 1, 1));
        Fluid h2 = ModFluids.HYDROGEN.getSource();
        ItemStack[] full = {
                ItemFluidTank.make(ModItems.FLUID_BARREL_FULL.get(), h2, 1),
                ItemFluidTank.make(ModItems.FLUID_TANK_FULL.get(), water(), 1),
                ((ItemFluidTank) ModItems.CANISTER_FULL.get()).getSubItems().get(0),
                ((ItemFluidTank) ModItems.GAS_FULL.get()).getSubItems().get(0),
                new ItemStack(ModItems.FLUID_BARREL_INFINITE.get()),
        };
        ItemStack[] empty = { new ItemStack(ModItems.FLUID_BARREL_EMPTY.get()), new ItemStack(ModItems.FLUID_TANK_EMPTY.get()),
                new ItemStack(ModItems.CANISTER_EMPTY.get()), new ItemStack(ModItems.GAS_EMPTY.get()) };
        // Each barrel/tank via its own createMenu (just like opening the GUI). Previously missing here was
        // FluidTankMenu (plastic/tcalloy/corroded/antimatter/orbus/large tank), whose slots only checked the capability
        // (user report "cannot fill anything into barrels", reproduced in client test BarrelFillClientTestHook).
        java.util.List<net.minecraft.world.inventory.AbstractContainerMenu> menus = new java.util.ArrayList<>();
        menus.add(be.createMenu(0, player.getInventory(), player));
        Block[] blocks = { ModBlocks.BARREL_IRON.get(), ModBlocks.BARREL_PLASTIC.get(), ModBlocks.BARREL_TCALLOY.get(),
                // BARREL_CORRODED intentionally omitted: only leaks, accepts nothing (original: without TileEntity and GUI)
                ModBlocks.BARREL_ANTIMATTER.get(), ModBlocks.FLUID_TANK.get() };
        for (int i = 0; i < blocks.length; i++) {
            // Menus only hold the reference; later replacement by the large tank does not interfere with the slot check
            menus.add(place(helper, blocks[i], new BlockPos(i % 3, 2, i / 3 * 2)).createMenu(0, player.getInventory(), player));
        }
        for (var menu : menus) {
            var load = menu.slots.get(MachineFluidTankBlockEntity.SLOT_LOAD_IN);
            var unload = menu.slots.get(MachineFluidTankBlockEntity.SLOT_UNLOAD_IN);
            check(load.getContainerSlot() == MachineFluidTankBlockEntity.SLOT_LOAD_IN && unload.getContainerSlot() == MachineFluidTankBlockEntity.SLOT_UNLOAD_IN, "Slotreihenfolge " + menu);
            for (ItemStack s : full) check(load.mayPlace(s), menu.getClass().getSimpleName() + ": Lade-Slot verweigert " + s);
            for (ItemStack s : empty) check(unload.mayPlace(s), menu.getClass().getSimpleName() + ": Entlade-Slot verweigert " + s);
            check(!load.mayPlace(new ItemStack(net.minecraft.world.item.Items.DIRT)), "Erde im Lade-Slot");
            // Shift-click (hotbar 0 = menu slot 33): fluid identifier into slot 0, full container into the fill slot
            var inv = player.getInventory();
            var idSlot = menu.slots.get(MachineFluidTankBlockEntity.SLOT_ID_IN);
            inv.clearContent();
            idSlot.set(ItemStack.EMPTY);
            load.set(ItemStack.EMPTY);
            inv.setItem(0, identifier(water()));
            menu.quickMoveStack(player, 33);
            check(FluidIdentifierItem.resolvePrimaryForTank(idSlot.getItem()) == water(),
                    menu.getClass().getSimpleName() + ": Shift-Klick legt den Identifier nicht in Slot 0");
            inv.setItem(0, ItemFluidTank.make(ModItems.FLUID_TANK_FULL.get(), water(), 1));
            menu.quickMoveStack(player, 33);
            check(!load.getItem().isEmpty(), menu.getClass().getSimpleName() + ": Shift-Klick legt den vollen Tank nicht in den Ladeslot");
            idSlot.set(ItemStack.EMPTY);
            load.set(ItemStack.EMPTY);
        }
        helper.succeed();
    }

    /** Rocket launch pad case: hydrogen fluid barrel fills a hydrogen tank (rocket requirement 64,000 mB). */
    @GameTest(template = "empty3x3x3", batch = "barrel_tank", timeoutTicks = 100)
    public static void hydrogenFluidBarrelLoadsTank(GameTestHelper helper) {
        Fluid h2 = ModFluids.HYDROGEN.getSource();
        com.hbm_m.inventory.fluid.tank.FluidTank tank = new com.hbm_m.inventory.fluid.tank.FluidTank(h2, 64_000);
        ItemStack[] slots = { ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemFluidTank.make(ModItems.FLUID_BARREL_FULL.get(), h2, 2), ItemStack.EMPTY };
        check(FluidContainerRegistry.getFluidContent(slots[3], h2) == 16_000, "Wasserstoff-Fass nicht registriert");
        check(tank.loadTank(3, 4, slots), "loadTank Wasserstoff-Fass");
        check(tank.loadTank(3, 4, slots), "loadTank Wasserstoff-Fass 2");
        check(tank.getFill() == 32_000 && tank.getTankType() == h2, "Fuellstand " + tank.getFill());
        check(slots[4].is(ModItems.FLUID_BARREL_EMPTY.get()) && slots[4].getCount() == 2 && slots[3].isEmpty(), "leere Faesser " + slots[4]);
        // All fluids with barrel/tank: entry present
        int missing = 0;
        StringBuilder sb = new StringBuilder();
        for (ItemStack s : ((ItemFluidTank) ModItems.FLUID_BARREL_FULL.get()).getSubItems()) {
            Fluid f = ItemFluidTank.getFluid(s);
            if (FluidContainerRegistry.getFluidContent(s, f) != 16_000) { missing++; sb.append(' ').append(f); }
        }
        check(missing == 0, missing + " Fass-Fluessigkeiten ohne Registry-Eintrag:" + sb);
        helper.succeed();
    }
}
