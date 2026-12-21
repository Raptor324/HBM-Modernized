package com.hbm_m.entity.projectile;

import com.hbm_m.entity.ModEntities;
import com.hbm_m.item.ModItems;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Gerade Munitions-Geschoss-Vorlage fuer die hitscan-artigen Turret-Typen (Sentry/Chekhov/Friendly/
 * Jeremy/Howard), Port des Original-Prinzips (eigene {@code EntityBulletBaseMK4}) stark vereinfacht:
 * kein Fall-off/Penetration, feste Geschwindigkeit, Schaden aus dem feuernden Turret uebernommen.
 * Nutzt {@link ThrowableItemProjectile}, damit ein simples Item-Icon automatisch ueber
 * {@code ThrownItemRenderer} gerendert wird - kein eigenes Rendersystem noetig.
 */
public class TurretBulletEntity extends ThrowableItemProjectile {

    private static final EntityDataAccessor<String> ICON_ITEM_ID =
            SynchedEntityData.defineId(TurretBulletEntity.class, EntityDataSerializers.STRING);

    private float damage = 4.0F;

    public TurretBulletEntity(EntityType<? extends ThrowableItemProjectile> type, Level level) {
        super(type, level);
    }

    public static TurretBulletEntity create(Level level, double x, double y, double z,
                                             double dx, double dy, double dz, float damage, Item iconItem) {
        TurretBulletEntity bullet = new TurretBulletEntity(ModEntities.TURRET_BULLET.get(), level);
        bullet.setPos(x, y, z);
        bullet.setDeltaMovement(dx, dy, dz);
        bullet.damage = damage;
        bullet.entityData.set(ICON_ITEM_ID, net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(iconItem).toString());
        // DATA_ITEM_STACK is filled from getDefaultItem() inside the super constructor, i.e. before
        // ICON_ITEM_ID exists - without this every bullet rendered as the default turret ammo.
        bullet.setItem(new net.minecraft.world.item.ItemStack(iconItem));
        bullet.setNoGravity(true);
        return bullet;
    }

    //? if < 1.21.1 {

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();

var defs = com.hbm_m.platform.EntityDataHooks.sink(this.entityData);
    //?} else {
    /*@Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);

var defs = com.hbm_m.platform.EntityDataHooks.sink(builder);
    *///?}

        defs.define(ICON_ITEM_ID, "");
    
    }

    @Override
    protected Item getDefaultItem() {
        // 1.21.1 calls this from defineSynchedData(Builder), i.e. from the super constructor
        // before entityData is assigned; the icon is set explicitly in create() anyway.
        if (this.entityData == null) return ModItems.TURRET_AMMO.get();
        String id = this.entityData.get(ICON_ITEM_ID);
        if (id.isEmpty()) return Items.SNOWBALL;
        Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                net.minecraft.resources.ResourceLocation.tryParse(id));
        return item == null ? Items.SNOWBALL : item;
    }

    @Override
    protected boolean canHitEntity(net.minecraft.world.entity.Entity target) {
        //? if <26.1 {
        if (com.hbm_m.compat.sbw.SbwCompat.isLoaded() && com.hbm_m.compat.sbw.SbwTrace.enclosed(target)) return false;
        //?}
        return super.canHitEntity(target);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (!this.level().isClientSide) {
            var target = result.getEntity();
            if (target instanceof LivingEntity living) {
                DamageSource source = this.getOwner() != null
                        ? this.level().damageSources().mobProjectile(this, this.getOwner() instanceof LivingEntity le ? le : null)
                        : this.level().damageSources().generic();
                living.hurt(source, damage);
            }
            this.discard();
        }
    }

    @Override
    protected void onHit(net.minecraft.world.phys.HitResult result) {
        super.onHit(result);
        if (!this.level().isClientSide && result.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
            this.discard();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.tickCount > 60) {
            this.discard();
        }
    }
}
