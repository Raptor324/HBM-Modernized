package com.hbm_m.test;

//? if <26.1 {
import com.hbm_m.compat.sbw.SbwCompat;
import com.hbm_m.platform.SbwSupport;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Runs with and without SBW. Do not reference the optional vehicle classes here. */
@PrefixGameTestTemplate(false)
public final class SbwIntegrationGameTest {
    @GameTest(templateNamespace = "sbw_trace", template = "empty15x7x15")
    public static void vehicleResourcesAndSave(GameTestHelper helper) {
        var level = helper.getLevel();
        var vehicle = ResourceLocation.fromNamespaceAndPath("hbm_m", "sbw/vehicles/brdm_2.json");
        boolean available = level.getServer().getResourceManager().getResource(vehicle).isPresent();
        helper.assertTrue(available == SbwCompat.isLoaded(), "BRDM data and integration disagree");
        com.hbm_m.main.MainRegistry.LOGGER.info("SBW integration test: {}, vehicle data={}", SbwSupport.current(), available);
        if (!available) {
            var input = new CompoundTag();
            input.putString("id", "hbm_m:brdm_2");
            var id = java.util.UUID.randomUUID();
            input.putUUID("UUID", id);
            input.putInt("BrdmFuelAmount", 1234);
            input.putInt("BrdmSkin", 2);
            var payload = new CompoundTag();
            payload.putString("Cargo", "test");
            input.put("VehicleData", payload);
            var pos = new net.minecraft.nbt.ListTag();
            for (double d : new double[]{12.25, 70, -9.5}) pos.add(net.minecraft.nbt.DoubleTag.valueOf(d));
            input.put("Pos", pos);
            var entity = EntityType.loadEntityRecursive(input, level, e -> e);
            helper.assertTrue(entity != null && !SbwCompat.isVehicle(entity), "Missing dormant vehicle");
            entity.tick();
            var output = new CompoundTag();
            helper.assertTrue(entity.save(output), "Dormant vehicle was not saved");
            for (String key : input.getAllKeys()) {
                helper.assertTrue(input.get(key).equals(output.get(key)), "Changed BRDM field: " + key);
            }
        }
        helper.succeed();
    }
}
//?}
