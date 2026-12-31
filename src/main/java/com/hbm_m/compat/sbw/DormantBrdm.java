package com.hbm_m.compat.sbw;

//? if <26.1 {
import com.hbm_m.entity.ModEntities;
import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;

/** Keep the same save ID without linking VehicleEntity or interpreting SBW's vehicle data. */
final class DormantBrdm extends Entity {
    static RegistrySupplier<EntityType<DormantBrdm>> TYPE;
    private CompoundTag saved = new CompoundTag();

    static void register() {
        TYPE = ModEntities.ENTITY_TYPES.register(SbwCompat.BRDM_ID,
                () -> EntityType.Builder.<DormantBrdm>of(DormantBrdm::new, MobCategory.MISC)
                        .sized(0, 0).noSummon().build(SbwCompat.BRDM_ID));
    }

    private DormantBrdm(EntityType<?> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    //? if forge {
    @Override protected void defineSynchedData() {}
    //?} else {
    /*@Override protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {}
    *///?}

    @Override public void tick() {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        saved = tag.copy();
        // Vanilla loads and saves the passenger tree separately.
        saved.remove("Passengers");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        // Keep current vanilla state (especially UUID and position) if the entity was moved.
        for (String key : saved.getAllKeys()) {
            if (!tag.contains(key)) tag.put(key, saved.get(key).copy());
        }
    }
}
//?}
