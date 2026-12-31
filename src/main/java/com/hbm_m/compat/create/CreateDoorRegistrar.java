package com.hbm_m.compat.create;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.UniversalMachinePartBlock;
import com.hbm_m.block.decorations.DoorBlock;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.main.MainRegistry;
import com.simibubi.create.api.behaviour.interaction.MovingInteractionBehaviour;
import com.simibubi.create.api.behaviour.movement.MovementBehaviour;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

//? if forge {
import net.minecraftforge.registries.ForgeRegistries;
//?} elif neoforge {
/*import net.minecraft.core.registries.BuiltInRegistries;
*///?}

/**
 * Регистрирует Create {@link MovementBehaviour} + {@link MovingInteractionBehaviour}
 * для каждого HBM {@link DoorBlock}. Запускается на FMLCommonSetup (после регистрации
 * блоков) только когда Create загружен.
 *
 * <p>Регистры Create — публичные статические {@code SimpleRegistry<Block, ...>},
 * вызов {@code register(Block, ...)} публичный, без event/IMP. Повторная регистрация
 * бросает IllegalArgumentException, поэтому регистрируем строго один раз.
 */
public final class CreateDoorRegistrar {

    private CreateDoorRegistrar() {}

    public static void register() {
        int count = 0;
        //? if forge {
        for (Block block : ForgeRegistries.BLOCKS.getValues()) {
            ResourceLocation key = ForgeRegistries.BLOCKS.getKey(block);
        //?} elif neoforge {
        /*for (Block block : BuiltInRegistries.BLOCK) {
            ResourceLocation key = BuiltInRegistries.BLOCK.getKey(block);
        *///?}
            if (key == null || !RefStrings.MODID.equals(key.getNamespace())) continue;
            if (!(block instanceof DoorBlock door)) continue;

            try {
                MovementBehaviour.REGISTRY.register(door, new HbmDoorMovementBehaviour(door.getDoorDeclId()));
                MovingInteractionBehaviour.REGISTRY.register(door, new HbmDoorInteractionBehaviour());
                count++;
            } catch (IllegalArgumentException duplicate) {
                // Уже зарегистрировано (напр. двойной проход) — пропускаем.
            } catch (Throwable t) {
                MainRegistry.LOGGER.warn("[HBM/Create] Failed to register door-behaviour for {}: {}", key, t.toString());
            }
        }
        if (count > 0) {
            MainRegistry.LOGGER.info("[HBM/Create] Registered door behaviours for {} doors.", count);
        }

        // Interaction для блоков-частей двери (UniversalMachinePartBlock), чтобы ПКМ по
        // части на поезде тогглил дверь-владельца (как UniversalMachinePartBlock.use на земле).
        // Не-дверные parts поведение no-op'ает (возвращает false).
        for (var supplier : java.util.List.of(ModBlocks.UNIVERSAL_MACHINE_PART, ModBlocks.DOOR_PART_5,
                ModBlocks.DOOR_PART_10, ModBlocks.DOOR_PART_20)) {
            if (!(supplier.get() instanceof UniversalMachinePartBlock ump)) continue;
            try {
                MovingInteractionBehaviour.REGISTRY.register(ump, new HbmDoorPartInteractionBehaviour());
            } catch (IllegalArgumentException duplicate) {
                // уже зарегистрировано
            } catch (Throwable t) {
                MainRegistry.LOGGER.warn("[HBM/Create] Failed to register part-interaction: {}", t.toString());
            }
        }
    }
}
