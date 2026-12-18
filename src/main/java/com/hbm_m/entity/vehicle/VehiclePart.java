package com.hbm_m.entity.vehicle;

import org.jetbrains.annotations.NotNull;

import net.minecraft.nbt.CompoundTag;
//? if >= 1.21.1 {
/*import net.minecraft.network.syncher.SynchedEntityData;
*///?}
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;

/** Stueck vom Rumpf eines {@link VehicleEntity}: Klicks, Schaden und Kollision gehen an das Fahrzeug. */
//? if forge {
public class VehiclePart extends net.minecraftforge.entity.PartEntity<VehicleEntity> {
//?} else {
/*public class VehiclePart extends net.neoforged.neoforge.entity.PartEntity<VehicleEntity> {
*///?}

    private final EntityDimensions size;

    public VehiclePart(VehicleEntity parent, float width, float height) {
        super(parent);
        this.size = EntityDimensions.scalable(width, height);
        refreshDimensions();
    }

    //? if < 1.21.1 {
    @Override
    protected void defineSynchedData() {
    }
    //?} else {
    /*@Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }
    *///?}

    @Override
    protected void readAdditionalSaveData(@NotNull CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(@NotNull CompoundTag tag) {
    }

    // [26.x] Entity verlangt statt der CompoundTag-Methoden diese beiden.
    //? if >=26.1 {
    /*@Override
    protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
    }

    @Override
    protected void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
    }
    *///?}

    @Override
    public EntityDimensions getDimensions(@NotNull Pose pose) {
        return this.size;
    }

    @Override public boolean isPickable() { return !getParent().isRemoved(); }
    @Override public boolean canBeCollidedWith() { return !getParent().isRemoved(); }
    @Override public boolean isPushable() { return false; }
    @Override public boolean shouldBeSaved() { return false; }

    @Override
    public boolean is(@NotNull Entity entity) {
        return this == entity || getParent() == entity;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        //? if < 26.1 {
        return getParent().interact(player, hand);
        //?} else {
        /*return getParent().interact(player, hand, player.position());
        *///?}
    }

    @Override
    public boolean hurt(@NotNull DamageSource source, float amount) {
        return getParent().hurt(source, amount);
    }
}
