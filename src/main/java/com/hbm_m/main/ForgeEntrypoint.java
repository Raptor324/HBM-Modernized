//? if forge {
package com.hbm_m.main;

import com.hbm_m.capability.ModCapabilities;
import com.hbm_m.event.CrateBreaker;
import com.hbm_m.handler.MobGearHandler;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.radiation.ChunkRadiationManager;
import com.hbm_m.radiation.PlayerHandler;
import com.hbm_m.worldgen.ModWorldGen;

import dev.architectury.platform.forge.EventBuses;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(RefStrings.MODID)
public final class ForgeEntrypoint {
    @SuppressWarnings("removal")
    public ForgeEntrypoint() {
        // FML mod bus + явная регистрация в Architectury: иначе DeferredRegister.register() без шины
        // не находит шину по mod id («Can't get event bus for mod … because it was not registered!»).
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        EventBuses.registerModEventBus(RefStrings.MODID, modBus);
        MainRegistry.init();
        modBus.addListener(com.hbm_m.platform.SbwVehiclePack::register);
        com.hbm_m.recipe.FluidContainerIngredient.register();
        // Rezeptbedingung hbm_m:config (LBSM/528/Expensive-Varianten des Originals)
        com.hbm_m.recipe.condition.ConfigRecipeCondition.register();
        ModWorldGen.register(modBus);
        ModFluids.register(modBus);
        modBus.addListener(ModCapabilities::register);
        modBus.addListener(CreativeModeTabEventHandler::onBuildCreativeModeTabContents);
        // Create compat: регистрация door-behaviours на FMLCommonSetup (guard по isLoaded внутри).
        // Method-ref грузит CreateCompat безопасно (без статических Create-refs); тело commonSetup
        // выполняется только когда Create загружен.
        modBus.addListener(com.hbm_m.compat.create.CreateCompat::commonSetup);

        MinecraftForge.EVENT_BUS.register(new ForgeMainEvents());
    }
}
//?}
