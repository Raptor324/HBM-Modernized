package com.hbm_m.armormod.item.jetpack;

import com.hbm_m.entity.projectile.EntityBulletBaseMK4;
import com.hbm_m.entity.projectile.EntityBulletBeamBase;
import com.hbm_m.extprop.HbmPlayerProps;
import com.hbm_m.item.weapon.sedna.BulletConfig;
import com.hbm_m.item.weapon.sedna.factory.XFactoryJetpack;
import com.hbm_m.item.weapon.sedna.impl.ItemGunStinger;
import com.hbm_m.sound.HbmSoundsNT;
import com.hbm_m.sound.ModSounds;
import com.hbm_m.util.BobMathUtil;
import com.hbm_m.util.Vec3NT;

import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** 1:1 port of {@code com.hbm.items.armor.jetpack.JetpackGuns}. */
public final class JetpackGuns {

    private JetpackGuns() {}

    public static double getPitch(Player player, float partialTick) {
        Vec3NT heading = new Vec3NT(0, 1, 0).rotateAroundZDeg(-player.getXRot() - 90).rotateAroundYDeg(-player.getYRot() + 90);
        Vec3 v = player.getDeltaMovement();
        Vec3NT vel = new Vec3NT(v.x, v.y, v.z);
        double newVel = vel.lengthVector();

        double delta = BobMathUtil.getCrossAngle(heading, vel);
        double vMax = Math.max(0.01D, delta / 128D * 3D);

        double prevVel = HbmPlayerProps.getData(player).prevVelocity;
        double velocity = prevVel + (newVel - prevVel) * partialTick;
        double vf = Mth.clamp(velocity, 0.01D, vMax) / vMax;
        return (-player.getXRot() - 90D) * vf + 90D;
    }

    public static void fireLMG(Player player, ItemStack jetpack) {
        BulletConfig cfg = (BulletConfig) XFactoryJetpack.MAG_LMG.getType(jetpack, player.getInventory());
        int amount = XFactoryJetpack.MAG_LMG.getAmount(jetpack, player.getInventory());
        if (amount <= 0 || cfg == null) return;
        if (amount > 2) amount = 2;

        double pitch = getPitch(player, 1F);
        double playerYaw = -player.getYRot();

        Vec3NT vec = new Vec3NT(1.5, 0, 0);
        vec.rotateAroundYDeg(playerYaw);

        for (int i = -1; i <= (amount == 2 ? 1 : -1); i += 2) {
            EntityBulletBaseMK4 proj = new EntityBulletBaseMK4(player.level(), cfg, 5, 0.01F, (float) -Math.toRadians(playerYaw), (float) Math.toRadians(pitch));
            proj.moveTo(player.getX() + vec.xCoord * i, player.getY() + vec.yCoord * i + 0.75, player.getZ() + vec.zCoord * i, proj.getYRot(), proj.getXRot());
            player.level().addFreshEntity(proj);
        }

        XFactoryJetpack.MAG_LMG.useUpAmmo(jetpack, player.getInventory(), amount);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.JETPACK_GUN_LMG.get(), SoundSource.PLAYERS, 5F, 0.9F + player.getRandom().nextFloat() * 0.2F);
        JetpackModular.setCooldown(jetpack, 10);
    }

    public static void fireHMG(Player player, ItemStack jetpack) {
        BulletConfig cfg = (BulletConfig) XFactoryJetpack.MAG_HMG.getType(jetpack, player.getInventory());
        int amount = XFactoryJetpack.MAG_HMG.getAmount(jetpack, player.getInventory());
        if (amount <= 0 || cfg == null) return;

        double pitch = getPitch(player, 1F);
        double playerYaw = -player.getYRot();

        Vec3NT vec = new Vec3NT(1.5, 0, 0);
        vec.rotateAroundYDeg(playerYaw);

        int shotsFired = JetpackModular.getShotsFired(jetpack);
        int i = shotsFired % 2 == 0 ? 1 : -1;

        EntityBulletBaseMK4 proj = new EntityBulletBaseMK4(player.level(), cfg, 15, 0.005F, (float) -Math.toRadians(playerYaw), (float) Math.toRadians(pitch));
        proj.moveTo(player.getX() + vec.xCoord * i, player.getY() + vec.yCoord * i + 0.75, player.getZ() + vec.zCoord * i, proj.getYRot(), proj.getXRot());
        player.level().addFreshEntity(proj);

        XFactoryJetpack.MAG_HMG.useUpAmmo(jetpack, player.getInventory(), 1);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.JETPACK_GUN_HMG.get(), SoundSource.PLAYERS, 5F, 0.9F + player.getRandom().nextFloat() * 0.2F);
        JetpackModular.setCooldown(jetpack, 5);
        JetpackModular.setShotsFired(jetpack, shotsFired + 1);
    }

    public static void fireLaser(Player player, ItemStack jetpack) {
        BulletConfig cfg = (BulletConfig) XFactoryJetpack.MAG_LASER.getType(jetpack, player.getInventory());
        int amount = XFactoryJetpack.MAG_LASER.getAmount(jetpack, player.getInventory());
        if (amount <= 0 || cfg == null) return;

        double pitch = getPitch(player, 1F);
        double playerYaw = -player.getYRot();

        Vec3NT vec = new Vec3NT(1, 0, 0);
        vec.rotateAroundYDeg(playerYaw);
        double inaccuracy = 1.5D;

        for (int i = -1; i <= 1; i += 2) {
            float beamYaw = (float) -(playerYaw + player.getRandom().nextGaussian() * inaccuracy);
            float beamPitch = (float) -(pitch + player.getRandom().nextGaussian() * inaccuracy);
            EntityBulletBeamBase proj = new EntityBulletBeamBase(player, cfg, 25);
            proj.moveTo(player.getX() + vec.xCoord * i, player.getY() + vec.yCoord * i + 0.75, player.getZ() + vec.zCoord * i, beamYaw, beamPitch);
            double yr = Math.toRadians(beamYaw);
            double pr = Math.toRadians(beamPitch);
            proj.setRotationsFromVector(new Vec3NT(-Math.sin(yr) * Math.cos(pr), -Math.sin(pr), Math.cos(yr) * Math.cos(pr)));
            proj.performHitscanExternal(250);
            player.level().addFreshEntity(proj);
        }

        XFactoryJetpack.MAG_LASER.useUpAmmo(jetpack, player.getInventory(), 1);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), HbmSoundsNT.get("hbm:weapon.fire.laserpistol"), SoundSource.PLAYERS, 5F, 0.9F + player.getRandom().nextFloat() * 0.2F);
        JetpackModular.setCooldown(jetpack, 3);
    }

    public static void fireRocket(Player player, ItemStack jetpack) {
        BulletConfig cfg = (BulletConfig) XFactoryJetpack.MAG_ROCKET.getType(jetpack, player.getInventory());
        int amount = XFactoryJetpack.MAG_ROCKET.getAmount(jetpack, player.getInventory());
        if (amount <= 0 || cfg == null) return;

        double pitch = getPitch(player, 1F);
        double playerYaw = -player.getYRot();

        Vec3NT vec = new Vec3NT(1.5, 0, 0);
        vec.rotateAroundYDeg(playerYaw);

        int i = amount % 2 == 0 ? 1 : -1;

        int target = ItemGunStinger.getLockonTarget(player, 150D, 30D);
        EntityBulletBaseMK4 proj = new EntityBulletBaseMK4(player.level(), cfg, 30, 0F, (float) -Math.toRadians(playerYaw), (float) Math.toRadians(pitch));
        proj.moveTo(player.getX() + vec.xCoord * i, player.getY() + vec.yCoord * i + 0.75, player.getZ() + vec.zCoord * i, proj.getYRot(), proj.getXRot());
        proj.accel = 4;
        if (target != -1) proj.lockonTarget = player.level().getEntity(target);
        player.level().addFreshEntity(proj);

        XFactoryJetpack.MAG_ROCKET.useUpAmmo(jetpack, player.getInventory(), 1);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), HbmSoundsNT.get("hbm:weapon.rocketflame"), SoundSource.PLAYERS, 5F, 0.9F + player.getRandom().nextFloat() * 0.2F);
        JetpackModular.setCooldown(jetpack, 10);
    }

    public static void fireBomb(Player player, ItemStack jetpack) {
        BulletConfig cfg = (BulletConfig) XFactoryJetpack.MAG_BOMB.getType(jetpack, player.getInventory());
        int amount = XFactoryJetpack.MAG_BOMB.getAmount(jetpack, player.getInventory());
        if (amount <= 0 || cfg == null) return;

        double pitch = getPitch(player, 1F);
        double playerYaw = -player.getYRot();

        Vec3NT vec = new Vec3NT(1.5, 0, 0);
        vec.rotateAroundYDeg(playerYaw);

        int i = amount % 2 == 0 ? 1 : -1;
        double fow = 3D;
        double comp = 0.6D;
        Vec3 pm = player.getDeltaMovement();

        for (int j = 0; j < cfg.projectilesMin; j++) {
            EntityBulletBaseMK4 proj = new EntityBulletBaseMK4(player.level(), cfg, 250, 0, (float) -Math.toRadians(playerYaw), (float) Math.toRadians(pitch));
            double mx = pm.x * comp;
            double my = pm.y * comp - j * 0.075;
            double mz = pm.z * comp;
            proj.setDeltaMovement(mx, my, mz);
            proj.setPos(player.getX() + vec.xCoord * i + mx * fow, player.getY() + vec.yCoord * i + 0.75 + my * fow, player.getZ() + vec.zCoord * i + mz * fow);
            player.level().addFreshEntity(proj);
        }

        XFactoryJetpack.MAG_BOMB.useUpAmmo(jetpack, player.getInventory(), 1);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), HbmSoundsNT.get("hbm:entity.bombwhistle"), SoundSource.PLAYERS, 15F, 0.9F + player.getRandom().nextFloat() * 0.2F);
        JetpackModular.setCooldown(jetpack, 20);
    }
}
