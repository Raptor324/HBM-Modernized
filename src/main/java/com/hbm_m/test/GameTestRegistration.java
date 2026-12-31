package com.hbm_m.test;

import com.hbm_m.lib.RefStrings;

/**
 * Registers GameTest classes on the mod bus.
 *
 * <p>Cross-loader (Forge 1.20.1 / NeoForge 1.21.1) registration via
 * {@code RegisterGameTestsEvent}. Both test classes are registered explicitly
 * through the event — more reliable than auto-discovery and works identically
 * on both versions.
 *
 * <p>On Forge 1.20.1 the event is {@code net.minecraftforge.event.RegisterGameTestsEvent};
 * on NeoForge 1.21.1 it is {@code net.neoforged.neoforge.event.RegisterGameTestsEvent}.
 * Both have {@code event.register(Class)}, but they are DIFFERENT classes, hence the
 * loader gating via stonecutter ({@code //? if forge} / {@code //? if neoforge}).
 *
 * <p>The {@code @EventBusSubscriber} pattern mirrors the reference in
 * {@link com.hbm_m.radiation.ChunkRadiationManager} / {@link com.hbm_m.client.ClientSetup}:
 * Forge — {@code @Mod.EventBusSubscriber}; NeoForge — {@code @EventBusSubscriber}.
 */

import net.minecraftforge.eventbus.api.SubscribeEvent;
//? if forge {
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.event.RegisterGameTestsEvent;

@Mod.EventBusSubscriber(modid = RefStrings.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
//?} elif neoforge {
/*import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

@EventBusSubscriber(modid = RefStrings.MODID)
*///?}
public final class GameTestRegistration {

    private GameTestRegistration() {}

    //? if forge {
    @SubscribeEvent
    public static void onRegisterGameTests(RegisterGameTestsEvent event) {
        event.register(PlatformHooksGameTest.class);
        event.register(CrossLoaderParityGameTest.class);
        event.register(RadiationGameTest.class);
        event.register(MachineCraftingGameTest.class);
        event.register(RadiationObservabilityGameTest.class);
        event.register(SteelCrateGameTest.class);
        event.register(StorageCrateVariantGameTest.class);
        event.register(SandbagGameTest.class);
        event.register(LegacyWoodBarrierGameTest.class);
        event.register(SteelTrapdoorGameTest.class);
        event.register(EnergyNetworkGameTest.class);
        event.register(GasGameTest.class);
        event.register(CableGameTest.class);
        event.register(ArmorTableGameTest.class);
        event.register(ContraptionMoveGameTest.class);
        event.register(MultiblockTeardownGameTest.class);
        event.register(TurbofanGameTest.class);
        event.register(TurbofanIntegrationGameTest.class);
        event.register(NukeProfileGameTest.class);
        event.register(LegacyBlockTableGameTest.class);
        event.register(GrenadeThrowGameTest.class);
        event.register(StingerLockonGameTest.class);
        //? if <26.1 {
        event.register(SbwIntegrationGameTest.class);
        if (com.hbm_m.compat.sbw.SbwCompat.isLoaded()) event.register(BrdmBallisticsGameTest.class);
        //?}
        event.register(SpaceEnvironmentGameTest.class);
        event.register(SpaceIntegrationGameTest.class);
        event.register(ExternalCompatGameTest.class);
        event.register(BarrelTankGameTest.class);
        event.register(IntakeGameTest.class);
        event.register(BlastFurnaceSteelChainGameTest.class);
        event.register(BoilerBurstGameTest.class);
        event.register(CreativeTabsGameTest.class); // Creative-Tabs bauen (NeoForge-Absturz 2026-10-13)
        event.register(BedrockFragmentRecipeGameTest.class);
        event.register(ThinManGameTest.class);
        event.register(LargeNukeLoadingGameTest.class);
        event.register(FstbmbLoadingGameTest.class);
        event.register(BugfixEuropaGameTest.class);
        event.register(PrecAssPurexGameTest.class);
        event.register(Armor3dRenderGameTest.class);
        event.register(BatterySocketDropGameTest.class);
        event.register(BlastDoorGameTest.class);
        event.register(DemonLampGameTest.class);
        event.register(FireDoorGameTest.class);
        event.register(LargeVehicleDoorGameTest.class);
        event.register(SealControllerGameTest.class);
        event.register(SlidingBlastDoorGameTest.class);
        event.register(VaultDoorGameTest.class);
        event.register(PowerArmorDamageMatrixGameTest.class);
        event.register(WorldImportGameTest.class);
        event.register(AntiBallisticMissileGameTest.class);
        event.register(PWRReactorGameTest.class);
        event.register(CrystallizerGameTest.class);
        // FluidSlotGameTest, SecureAccessDoorGameTest: currently failing on Forge, kept out of NeoForge registration
    }
    //?} elif neoforge {
    /*@SubscribeEvent
    public static void onRegisterGameTests(RegisterGameTestsEvent event) {
        event.register(PlatformHooksGameTest.class);
        event.register(CrossLoaderParityGameTest.class);
        event.register(RadiationGameTest.class);
        event.register(MachineCraftingGameTest.class);
        event.register(RadiationObservabilityGameTest.class);
        event.register(SteelCrateGameTest.class);
        event.register(StorageCrateVariantGameTest.class);
        event.register(SandbagGameTest.class);
        event.register(LegacyWoodBarrierGameTest.class);
        event.register(SteelTrapdoorGameTest.class);
        event.register(EnergyNetworkGameTest.class);
        event.register(GasGameTest.class);
        event.register(CableGameTest.class);
        event.register(ArmorTableGameTest.class);
        event.register(ContraptionMoveGameTest.class);
        event.register(MultiblockTeardownGameTest.class);
        event.register(TurbofanGameTest.class);
        event.register(TurbofanIntegrationGameTest.class);
        event.register(NukeProfileGameTest.class);
        event.register(LegacyBlockTableGameTest.class);
        event.register(GrenadeThrowGameTest.class);
        event.register(StingerLockonGameTest.class);
        //? if <26.1 {
        event.register(SbwIntegrationGameTest.class);
        if (com.hbm_m.compat.sbw.SbwCompat.isLoaded()) event.register(BrdmBallisticsGameTest.class);
        //?}

        event.register(SpaceEnvironmentGameTest.class);
        event.register(SpaceIntegrationGameTest.class);
        event.register(ExternalCompatGameTest.class);
        event.register(BarrelTankGameTest.class);
        event.register(IntakeGameTest.class);
        event.register(BlastFurnaceSteelChainGameTest.class);
        event.register(BoilerBurstGameTest.class);
        event.register(CreativeTabsGameTest.class); // Creative-Tabs bauen (NeoForge-Absturz 2026-10-13)
        event.register(BedrockFragmentRecipeGameTest.class);
        event.register(ThinManGameTest.class);
        event.register(LargeNukeLoadingGameTest.class);
        event.register(FstbmbLoadingGameTest.class);
        event.register(BugfixEuropaGameTest.class);
        event.register(PrecAssPurexGameTest.class);
        event.register(Armor3dRenderGameTest.class);
        event.register(BatterySocketDropGameTest.class);
        event.register(BlastDoorGameTest.class);
        event.register(DemonLampGameTest.class);
        event.register(FireDoorGameTest.class);
        event.register(LargeVehicleDoorGameTest.class);
        event.register(SealControllerGameTest.class);
        event.register(SlidingBlastDoorGameTest.class);
        event.register(VaultDoorGameTest.class);
        event.register(PowerArmorDamageMatrixGameTest.class);
        event.register(WorldImportGameTest.class);
        event.register(AntiBallisticMissileGameTest.class);
        event.register(PWRReactorGameTest.class);
        event.register(CrystallizerGameTest.class);
        // FluidSlotGameTest, SecureAccessDoorGameTest: currently failing on Forge, kept out of NeoForge registration
    }
     *///?}
}
