package com.hbm_m.worldimport.command;

import com.hbm_m.worldimport.engine.ImportState;
import com.hbm_m.worldimport.engine.LeftoversStore;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Registers {@code /hbm_m import status} and {@code /hbm_m import leftovers ...} commands. */
public final class WorldImportCommands {

    private WorldImportCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("hbm_m")
                .then(Commands.literal("import")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.literal("status").executes(ctx -> showStatus(ctx.getSource())))
                        .then(Commands.literal("leftovers")
                                .then(Commands.literal("summary").executes(ctx -> showSummary(ctx.getSource())))
                                .then(Commands.literal("claim").executes(ctx -> claimToPlayer(ctx.getSource())))
                                .then(Commands.literal("chest")
                                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                                .executes(ctx -> dumpToChest(ctx.getSource(), BlockPosArgument.getLoadedBlockPos(ctx, "pos"))))))));
    }

    private static int showStatus(CommandSourceStack src) {
        Path worldDir = src.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        try {
            ImportState state = ImportState.read(worldDir);
            LeftoversStore leftovers = new LeftoversStore(worldDir);
            String status = state == null ? "none" : state.status().serialized;
            src.sendSuccess(() -> Component.translatable("commands.hbm_m.import.status", status, leftovers.size()), false);
            return 1;
        } catch (IOException e) {
            src.sendFailure(Component.literal("Failed to read import status: " + e.getMessage()));
            return 0;
        }
    }

    private static int showSummary(CommandSourceStack src) {
        Path worldDir = src.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        try {
            LeftoversStore leftovers = new LeftoversStore(worldDir);
            Map<String, Integer> byKind = leftovers.summaryByKind();
            if (byKind.isEmpty()) {
                src.sendSuccess(() -> Component.translatable("commands.hbm_m.import.leftovers_empty"), false);
                return 1;
            }
            src.sendSuccess(() -> Component.translatable("commands.hbm_m.import.leftovers_summary", byKind.toString()), false);
            return byKind.size();
        } catch (IOException e) {
            src.sendFailure(Component.literal("Failed to read leftovers: " + e.getMessage()));
            return 0;
        }
    }

    private static int claimToPlayer(CommandSourceStack src) {
        ServerPlayer player;
        try {
            player = src.getPlayerOrException();
        } catch (Exception e) {
            src.sendFailure(Component.literal("This command must be run by a player."));
            return 0;
        }
        Path worldDir = src.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        try {
            LeftoversStore leftovers = new LeftoversStore(worldDir);
            List<CompoundTag> raw = leftovers.drainStacks(36);
            if (raw.isEmpty()) {
                src.sendSuccess(() -> Component.translatable("commands.hbm_m.import.leftovers_empty"), false);
                return 0;
            }
            int given = 0;
            List<CompoundTag> putBack = new ArrayList<>();
            for (CompoundTag tag : raw) {
                ItemStack stack = parseStack(src, tag);
                if (stack.isEmpty()) {
                    putBack.add(tag);
                    continue;
                }
                if (player.getInventory().add(stack)) {
                    given++;
                } else {
                    putBack.add(tag);
                }
            }
            if (!putBack.isEmpty()) leftovers.putBackStacks(putBack);
            leftovers.save();
            int finalGiven = given;
            int finalRest = leftovers.size();
            src.sendSuccess(() -> Component.translatable("commands.hbm_m.import.leftovers_claimed", finalGiven, finalRest), false);
            return given;
        } catch (IOException e) {
            src.sendFailure(Component.literal("Failed to claim leftovers: " + e.getMessage()));
            return 0;
        }
    }

    private static int dumpToChest(CommandSourceStack src, BlockPos pos) {
        BlockEntity be = src.getLevel().getBlockEntity(pos);
        if (!(be instanceof Container container)) {
            src.sendFailure(Component.translatable("commands.hbm_m.import.not_a_container"));
            return 0;
        }
        Path worldDir = src.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        try {
            LeftoversStore leftovers = new LeftoversStore(worldDir);
            List<CompoundTag> raw = leftovers.drainStacks(container.getContainerSize());
            if (raw.isEmpty()) {
                src.sendSuccess(() -> Component.translatable("commands.hbm_m.import.leftovers_empty"), false);
                return 0;
            }
            int moved = 0;
            List<CompoundTag> putBack = new ArrayList<>();
            for (CompoundTag tag : raw) {
                ItemStack stack = parseStack(src, tag);
                if (stack.isEmpty()) {
                    putBack.add(tag);
                    continue;
                }
                boolean placed = false;
                for (int slot = 0; slot < container.getContainerSize(); slot++) {
                    if (container.getItem(slot).isEmpty()) {
                        container.setItem(slot, stack);
                        moved++;
                        placed = true;
                        break;
                    }
                }
                if (!placed) putBack.add(tag);
            }
            container.setChanged();
            if (!putBack.isEmpty()) leftovers.putBackStacks(putBack);
            leftovers.save();
            int finalMoved = moved;
            int finalRest = leftovers.size();
            src.sendSuccess(() -> Component.translatable("commands.hbm_m.import.leftovers_claimed", finalMoved, finalRest), false);
            return moved;
        } catch (IOException e) {
            src.sendFailure(Component.literal("Failed to dump leftovers: " + e.getMessage()));
            return 0;
        }
    }

    private static ItemStack parseStack(CommandSourceStack src, CompoundTag tag) {
        return com.hbm_m.platform.StackNbt.parse(tag, src.registryAccess());
    }
}
