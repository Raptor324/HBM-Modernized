package com.hbm_m.test;

import java.util.List;
import java.util.UUID;

import com.hbm_m.handler.EnumKeybind;
import com.hbm_m.item.weapon.sedna.ItemGunBaseNT;
import com.hbm_m.item.weapon.sedna.WeaponItems;
import com.hbm_m.item.weapon.sedna.factory.GunFactory.EnumAmmo;
import com.hbm_m.item.weapon.sedna.impl.ItemGunStinger;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Issue #273 ("stinger rocket launcher doesnt work") on the full server path: reload via the RELOAD
 * keybind, aim toggle (original: middle mouse), lock-on while GUN_SECONDARY is held with a zombie in
 * the 10-degree cone, then GUN_PRIMARY fires a homing {@code EntityBulletBaseMK4} with
 * {@code lockonTarget} set. Original: {@code gun_stinger} uses {@code setupLockonFire}
 * ({@code LAMBDA_LOCKON_CAN_FIRE}) - it only fires while locked on, which is 1.7.10 behavior.
 */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class StingerLockonGameTest {

    private StingerLockonGameTest() { }

    private static void check(boolean cond, String msg) {
        if (!cond) throw new GameTestAssertException(msg);
    }

    @GameTest(template = "empty5x5x5", batch = "stingerlockon", timeoutTicks = 400)
    public static void stingerLoadLockFire(GameTestHelper helper) {
        //? if < 1.21.1 {
        // FakePlayer (FakePlayerFactory): vanilla mock player has no network channel (see GrenadeThrowGameTest)
        ServerPlayer player = net.minecraftforge.common.util.FakePlayerFactory.get(helper.getLevel(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "stinger_test"));
        BlockPos p = helper.absolutePos(new BlockPos(2, 2, 2));
        player.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0F, 0F); // yaw 0 = +Z
        player.getInventory().selected = 0;
        ItemStack stinger = new ItemStack(WeaponItems.gun("gun_stinger"));
        player.getInventory().setItem(0, stinger);
        player.getInventory().setItem(1, new ItemStack(WeaponItems.ammo(EnumAmmo.ROCKET_HEAT)));
        helper.onEachTick(player::doTick);
        ItemGunBaseNT gun = (ItemGunBaseNT) stinger.getItem();

        // Target: a frozen zombie (no AI/gravity/physics). It is anchored to the PLAYER's settled
        // position in phase 2 below - the FakePlayer falls 2 blocks after moveTo (physics), so
        // anchoring to the structure position leaves the target above the eye line, outside the
        // 10-degree cone. Inside the structure there is free air, so moveTowardsClosestSpace
        // (unstuck) does not move it either.
        Zombie target = new Zombie(helper.getLevel());
        target.setNoAi(true);
        target.setNoGravity(true);
        target.noPhysics = true;
        helper.getLevel().addFreshEntity(target);

        // Phase 1 (t=15): reload key press - "load rocket" from the issue repro (reload 50+50 ticks)
        helper.runAfterDelay(15, () -> gun.handleKeybind(player, stinger, EnumKeybind.RELOAD, true));

        // Phase 2 (t=140): rocket loaded; anchor the target on the player's settled eye line,
        // then aim toggle + secondary press arms the lock-on
        helper.runAfterDelay(140, () -> {
            check(gun.getConfig(stinger, 0).getReceivers(stinger)[0].getMagazine(stinger).getAmount(stinger, player.getInventory()) > 0,
                    "rocket was not loaded by the reload keybind");
            check(!ItemGunStinger.getIsLockingOn(stinger), "lockon armed without the secondary key");
            target.moveTo(player.getX(), player.getY() + player.getEyeHeight() - target.getBbHeight() / 2D, player.getZ() + 2.0, 0F, 0F);
            gun.handleKeybind(player, stinger, EnumKeybind.GUN_TERTIARY, true); // aim ON (original: middle mouse toggle)
            gun.handleKeybind(player, stinger, EnumKeybind.GUN_SECONDARY, true); // lock-on hold (original: RMB)
            check(ItemGunStinger.getIsLockingOn(stinger), "secondary press did not arm the lock-on");
        });

        // Phase 3 (t=220): lock-on takes 60 ticks once a target is found
        helper.runAfterDelay(220, () -> {
            com.hbm_m.main.MainRegistry.LOGGER.info(
                    "[STINGER-TEST] aiming={} lockingOn={} progress={} locked={} ammo={} targetPos={} directScan={}",
                    ItemGunBaseNT.getIsAiming(stinger), ItemGunStinger.getIsLockingOn(stinger),
                    ItemGunStinger.getLockonProgress(stinger), ItemGunBaseNT.getIsLockedOn(stinger),
                    gun.getConfig(stinger, 0).getReceivers(stinger)[0].getMagazine(stinger).getAmount(stinger, player.getInventory()),
                    target.position(),
                    ItemGunStinger.getLockonTarget(player, 150D, 10D));
            check(ItemGunStinger.getLockonProgress(stinger) > 0, "lock-on progress never started (target scan failed)");
            check(ItemGunBaseNT.getIsLockedOn(stinger), "60 ticks of lock-on did not lock");
        });

        // Phase 4 (t=230): primary press -> fires synchronously; assert in the same tick (the
        // rocket reaches the 2-block target within ~4 ticks and explodes, so a delayed search
        // would find nothing even though the gun fired correctly)
        helper.runAfterDelay(230, () -> {
            gun.handleKeybind(player, stinger, EnumKeybind.GUN_PRIMARY, true);
            check(gun.getConfig(stinger, 0).getReceivers(stinger)[0].getMagazine(stinger).getAmount(stinger, player.getInventory()) == 0,
                    "firing did not consume the loaded rocket");
            List<Entity> bullets = helper.getLevel().getEntities((Entity) null, player.getBoundingBox().inflate(8),
                    e -> e instanceof com.hbm_m.entity.projectile.EntityBulletBaseMK4);
            check(!bullets.isEmpty(), "stinger did not fire while locked on (issue #273)");
            com.hbm_m.entity.projectile.EntityBulletBaseMK4 bullet = (com.hbm_m.entity.projectile.EntityBulletBaseMK4) bullets.get(0);
            check(bullet.lockonTarget == target, "fired rocket lost its lockonTarget");
            bullets.forEach(Entity::discard);
            target.discard();
            helper.succeed();
        });
        //?} else {
        /*helper.succeed();
        *///?}
    }
}
