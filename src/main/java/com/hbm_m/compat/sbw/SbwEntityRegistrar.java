package com.hbm_m.compat.sbw;

import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.entity.ModEntities;

import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class SbwEntityRegistrar {

    public static RegistrySupplier<EntityType<Brdm2Entity>> BRDM2;

    private SbwEntityRegistrar() { }

    static boolean interceptDoorHit(net.minecraft.world.entity.projectile.Projectile projectile) {
        if (!(projectile instanceof com.atsuishio.superbwarfare.entity.projectile.SmallCannonShellEntity shell)
                || !shell.hasExplosionDestroy()
                || !com.atsuishio.superbwarfare.config.server.ExplosionConfig.EXPLOSION_DESTROY.get()
                || !com.atsuishio.superbwarfare.config.server.ExplosionConfig.EXTRA_EXPLOSION_EFFECT.get()) return false;
        // SBW calls afterHitBlock next. Keep its effects but prevent a second block damage pass.
        shell.setExplosionDestroy(false);
        return true;
    }

    public static void register() {
        BRDM2 = ModEntities.ENTITY_TYPES.register(SbwCompat.BRDM_ID,
                () -> EntityType.Builder.<Brdm2Entity>of(Brdm2Entity::new, MobCategory.MISC)
                        .sized(2.4F, 2.3F)
                        .clientTrackingRange(10)
                        .updateInterval(1)
                        .build(SbwCompat.BRDM_ID));
    }

    private static boolean containerRegistered = false;

    public static void registerContainer() {
        if (!containerRegistered && BRDM2 != null) {
            containerRegistered = true;
            net.minecraft.world.item.ItemStack crate =
                    com.atsuishio.superbwarfare.item.container.ContainerBlockItem.createInstance(BRDM2.get());
            com.atsuishio.superbwarfare.api.event.RegisterContainersEvent.CONTAINERS.add(crate);
        }
    }

    public static boolean isBrdm(@Nullable net.minecraft.world.entity.Entity entity) {
        return entity instanceof Brdm2Entity;
    }

    private static net.minecraft.world.phys.AABB getRefuelBox(net.minecraft.core.BlockPos pos,
                                                              net.minecraft.core.Direction facing) {
        double cx = pos.getX() + 0.5D + facing.getStepX() * 2.5D;
        double cz = pos.getZ() + 0.5D + facing.getStepZ() * 2.5D;
        return new net.minecraft.world.phys.AABB(
                cx - 3.0D, pos.getY() - 3.0D, cz - 3.0D,
                cx + 3.0D, pos.getY() + 3.0D, cz + 3.0D);
    }

    public static long getNearbyVehicleFuelDemand(net.minecraft.world.level.Level level,
                                                  net.minecraft.core.BlockPos pos,
                                                  net.minecraft.core.Direction facing,
                                                  net.minecraft.world.level.material.Fluid fluid) {
        long total = 0L;
        for (Brdm2Entity brdm : level.getEntitiesOfClass(Brdm2Entity.class, getRefuelBox(pos, facing))) {
            if (brdm.isWreck() || brdm.isAirdropping()) {
                continue;
            }
            int space = brdm.getFuelSpace(fluid, false);
            if (space > 0) {
                total += space;
            }
        }
        return total;
    }

    public static int tryRefuelNearbyVehicles(net.minecraft.world.level.Level level,
                                              net.minecraft.core.BlockPos pos,
                                              net.minecraft.core.Direction facing,
                                              net.minecraft.world.level.material.Fluid fluid,
                                              int amount) {
        if (amount <= 0) {
            return 0;
        }
        int remaining = amount;
        for (Brdm2Entity brdm : level.getEntitiesOfClass(Brdm2Entity.class, getRefuelBox(pos, facing))) {
            if (brdm.isWreck() || brdm.isAirdropping()) {
                continue;
            }
            int accepted = brdm.tryInsertFuel(fluid, remaining, false);
            if (accepted > 0) {
                remaining -= accepted;
                if (remaining <= 0) {
                    break;
                }
            }
        }
        return amount - remaining;
    }

    public static void spawnAirdroppedBrdm(ServerLevel level, double x, double y, double z,
                                            int skinOrdinal, @Nullable UUID callerUuid) {
        if (BRDM2 == null) {
            return;
        }
        Brdm2Entity entity = new Brdm2Entity(BRDM2.get(), level);
        entity.moveTo(x, y, z, level.random.nextFloat() * 360.0F, 0.0F);
        entity.setSkin(skinOrdinal);
        entity.setAirdropping(true);
        entity.setCallerUuid(callerUuid);
        float fuelFrac = 0.25F + level.random.nextFloat() * 0.75F;
        entity.setFuel(com.hbm_m.inventory.fluid.ModFluids.DIESEL.getSource(),
                Math.round(BrdmFuelRegistry.TANK_CAPACITY * fuelFrac));
        populateBrdmLoot(entity, level.random);
        level.addFreshEntity(entity);
    }

    public static void spawnParkedBrdm(ServerLevel level, double x, double y, double z,
                                       float yaw, int skinOrdinal) {
        if (BRDM2 == null) {
            return;
        }
        Brdm2Entity entity = new Brdm2Entity(BRDM2.get(), level);
        entity.moveTo(x, y, z, yaw, 0.0F);
        entity.setYHeadRot(yaw);
        entity.setSkin(skinOrdinal);
        entity.setAirdropping(false);
        if (level.random.nextBoolean()) {
            entity.setFuel(net.minecraft.world.level.material.Fluids.EMPTY, 0);
        } else {
            float fuelFrac = 0.10F + level.random.nextFloat() * 0.15F;
            entity.setFuel(com.hbm_m.inventory.fluid.ModFluids.DIESEL.getSource(),
                    Math.round(BrdmFuelRegistry.TANK_CAPACITY * fuelFrac));
        }
        populateBrdmLoot(entity, level.random);
        level.addFreshEntity(entity);
    }

    private static void populateBrdmLoot(Brdm2Entity entity, net.minecraft.util.RandomSource rand) {
        int size = entity.getContainerSize();
        if (size <= 0) {
            return;
        }
        java.util.List<net.minecraft.world.item.ItemStack> loot = new java.util.ArrayList<>();

        // Guaranteed vehicle ammo: slightly more PKT coax rounds than KPVT main caliber
        addIfNonEmpty(loot, sbwItem("small_shell_ap", 14 + rand.nextInt(7)));
        addIfNonEmpty(loot, sbwItem("rifle_ammo", 32 + rand.nextInt(17)));

        float roll = rand.nextFloat();
        if (roll < 0.22F) {
            // 1. CBRN Rad-Recon (0 firearms, NTM-heavy)
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.GEIGER_COUNTER.get(), 1));
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.DOSIMETER.get(), 1));
            loot.add(new net.minecraft.world.item.ItemStack(
                    (rand.nextBoolean() ? com.hbm_m.item.ModItems.GAS_MASK : com.hbm_m.item.ModItems.GAS_MASK_M65).get(), 1));
            if (rand.nextBoolean()) {
                loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.GAS_MASK_FILTER.get(), 1 + rand.nextInt(2)));
            } else {
                loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.GAS_MASK_FILTER_COMBO.get(), 1));
            }
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.PILL_IODINE.get(), 2 + rand.nextInt(2)));
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.RADAWAY.get(), 1 + rand.nextInt(2)));
            if (rand.nextFloat() < 0.50F) {
                loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.RADX.get(), 1));
            }
            loot.add(new net.minecraft.world.item.ItemStack(
                    (rand.nextBoolean() ? com.hbm_m.item.ModItems.CANNED_BEEF : com.hbm_m.item.ModItems.CANNED_STEW).get(), 1 + rand.nextInt(2)));
            if (rand.nextFloat() < 0.50F) {
                addIfNonEmpty(loot, sbwItem("m18_smoke_grenade", 1));
            }
        } else if (roll < 0.40F) {
            // 2. Yellow Hazmat / Liquidator Crew (0 firearms)
            java.util.List<net.minecraft.world.item.Item> hazmatParts = new java.util.ArrayList<>(java.util.List.of(
                    com.hbm_m.item.ModItems.HAZMAT_HELMET.get(),
                    com.hbm_m.item.ModItems.HAZMAT_PLATE.get(),
                    com.hbm_m.item.ModItems.HAZMAT_LEGS.get(),
                    com.hbm_m.item.ModItems.HAZMAT_BOOTS.get()
            ));
            java.util.Collections.shuffle(hazmatParts, new java.util.Random(rand.nextLong()));
            int pieces = rand.nextFloat() < 0.25F ? 4 : (2 + rand.nextInt(2));
            for (int i = 0; i < pieces; i++) {
                loot.add(new net.minecraft.world.item.ItemStack(hazmatParts.get(i), 1));
            }
            if (rand.nextBoolean()) {
                loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.GAS_MASK_FILTER_COMBO.get(), 1));
            } else {
                loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.GAS_MASK_FILTER.get(), 2));
            }
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.RADAWAY.get(), 1 + rand.nextInt(2)));
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.PILL_IODINE.get(), 1 + rand.nextInt(2)));
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.SYRINGE_ANTIDOTE.get(), 1 + rand.nextInt(2)));
            if (rand.nextFloat() < 0.60F) {
                loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.DOSIMETER.get(), 1));
            }
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.DEFINITELYFOOD.get(), 1 + rand.nextInt(2)));
        } else if (roll < 0.58F) {
            // 3. Field Rations & Maintenance Kit (0-1 sidearm)
            net.minecraft.world.item.Item[] rations = {
                    com.hbm_m.item.ModItems.CANNED_BEEF.get(),
                    com.hbm_m.item.ModItems.CANNED_STEW.get(),
                    com.hbm_m.item.ModItems.CANNED_TUNA.get(),
                    com.hbm_m.item.ModItems.CANNED_SPAM.get(),
                    com.hbm_m.item.ModItems.CANNED_TOMATO.get()
            };
            int rationStacks = 2 + rand.nextInt(2);
            for (int i = 0; i < rationStacks; i++) {
                loot.add(new net.minecraft.world.item.ItemStack(rations[rand.nextInt(rations.length)], 1 + rand.nextInt(2)));
            }
            if (rand.nextFloat() < 0.50F) {
                loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.CAN_KEY.get(), 1));
            }
            if (rand.nextFloat() < 0.50F) {
                loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.CANTEEN_VODKA.get(), 1));
            }
            loot.add(new net.minecraft.world.item.ItemStack(
                    (rand.nextBoolean() ? com.hbm_m.item.ModItems.CROWBAR : com.hbm_m.item.ModItems.SCREWDRIVER).get(), 1));
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.VACUUM_TUBE.get(), 1 + rand.nextInt(2)));
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.BOLT_STEEL.get(), 2 + rand.nextInt(3)));
            if (rand.nextFloat() < 0.50F) {
                net.minecraft.world.item.ItemStack dieselCan = new net.minecraft.world.item.ItemStack(
                        com.hbm_m.item.ModItems.CANISTER_FULL.get(), 1 + rand.nextInt(2));
                com.hbm_m.item.liquids.ItemFluidTank.setFluid(dieselCan,
                        com.hbm_m.inventory.fluid.ModFluids.DIESEL.getSource());
                loot.add(dieselCan);
            }
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.RADAWAY.get(), 1));
            if (rand.nextFloat() < 0.30F) {
                addIfNonEmpty(loot, sbwItem("mp_443", 1));
                addIfNonEmpty(loot, sbwItem("handgun_ammo", 8 + rand.nextInt(8)));
            }
        } else if (roll < 0.74F) {
            // 4. NBC Field Medic (0 firearms)
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.MED_BAG.get(), 1));
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.RADAWAY.get(), 2 + rand.nextInt(2)));
            if (rand.nextFloat() < 0.35F) {
                loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.RADAWAY_STRONG.get(), 1));
            }
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.RADX.get(), 1 + rand.nextInt(2)));
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.PILL_IODINE.get(), 2 + rand.nextInt(2)));
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.SYRINGE_ANTIDOTE.get(), 1 + rand.nextInt(2)));
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.SYRINGE_METAL_STIMPAK.get(), 1 + rand.nextInt(2)));
            loot.add(new net.minecraft.world.item.ItemStack(
                    (rand.nextBoolean() ? com.hbm_m.item.ModItems.GAS_MASK_FILTER_RAG : com.hbm_m.item.ModItems.GAS_MASK_FILTER).get(),
                    1 + rand.nextInt(2)));
            if (rand.nextFloat() < 0.60F) {
                addIfNonEmpty(loot, sbwItem("medical_kit", 1));
            }
        } else if (roll < 0.87F) {
            // 5. Soviet Motorized Recon (1 rifle)
            String[] rifles = {"mosin_nagant", "sks", "ak_47"};
            addIfNonEmpty(loot, sbwItem(rifles[rand.nextInt(rifles.length)], 1));
            addIfNonEmpty(loot, sbwItem("rifle_ammo", 12 + rand.nextInt(13)));
            if (rand.nextFloat() < 0.60F) {
                addIfNonEmpty(loot, sbwItem("rgo_grenade", 1 + rand.nextInt(2)));
            }
            if (rand.nextFloat() < 0.50F) {
                addIfNonEmpty(loot, sbwItem("armor_plate", 1));
            }
            if (rand.nextFloat() < 0.50F) {
                loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.GAS_MASK.get(), 1));
            }
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.GAS_MASK_FILTER.get(), 1));
            loot.add(new net.minecraft.world.item.ItemStack(
                    (rand.nextBoolean() ? com.hbm_m.item.ModItems.GEIGER_COUNTER : com.hbm_m.item.ModItems.DOSIMETER).get(), 1));
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.RADAWAY.get(), 1));
            loot.add(new net.minecraft.world.item.ItemStack(
                    (rand.nextBoolean() ? com.hbm_m.item.ModItems.CANNED_BEEF : com.hbm_m.item.ModItems.DEFINITELYFOOD).get(), 1 + rand.nextInt(2)));
            if (rand.nextFloat() < 0.40F) {
                loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.GUN_KIT_1.get(), 1));
            }
        } else if (roll < 0.96F) {
            // 6. Mechanized Assault (1-2 firearms)
            String[] weapons = {"ak_47", "ak_12", "rpk"};
            addIfNonEmpty(loot, sbwItem(weapons[rand.nextInt(weapons.length)], 1));
            addIfNonEmpty(loot, sbwItem("rifle_ammo_box", 1));
            if (rand.nextFloat() < 0.25F) {
                addIfNonEmpty(loot, sbwItem("mp_443", 1));
                addIfNonEmpty(loot, sbwItem("handgun_ammo", 8 + rand.nextInt(7)));
            }
            addIfNonEmpty(loot, sbwItem("m18_smoke_grenade", 1 + rand.nextInt(2)));
            if (rand.nextFloat() < 0.50F) {
                addIfNonEmpty(loot, sbwItem("repair_tool", 1));
            }
            addIfNonEmpty(loot, sbwItem("small_shell_he", 4 + rand.nextInt(4)));
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.RADAWAY.get(), 1 + rand.nextInt(2)));
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.SYRINGE_METAL_STIMPAK.get(), 1));
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.GAS_MASK_FILTER_COMBO.get(), 1));
            if (rand.nextFloat() < 0.50F) {
                loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.MED_BAG.get(), 1));
            }
        } else {
            // 7. Rare SpecOps / Liquidator (1-2 firearms)
            addIfNonEmpty(loot, sbwItem(rand.nextFloat() < 0.65F ? "svd" : "awm", 1));
            if (rand.nextFloat() < 0.40F) {
                addIfNonEmpty(loot, sbwItem("sniper_ammo_box", 1));
            } else {
                addIfNonEmpty(loot, sbwItem("sniper_ammo", 8 + rand.nextInt(7)));
            }
            if (rand.nextFloat() < 0.40F) {
                addIfNonEmpty(loot, sbwItem("mp_443", 1));
                addIfNonEmpty(loot, sbwItem("handgun_ammo", 10 + rand.nextInt(7)));
            }
            addIfNonEmpty(loot, sbwItem("armor_plate", 1 + rand.nextInt(2)));
            addIfNonEmpty(loot, sbwItem("medical_kit", 1));
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.RADAWAY_STRONG.get(), 1 + rand.nextInt(2)));
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.RADX.get(), 1));
            loot.add(new net.minecraft.world.item.ItemStack(
                    (rand.nextBoolean() ? com.hbm_m.item.ModItems.HAZMAT_HELMET : com.hbm_m.item.ModItems.GAS_MASK_M65).get(), 1));
            loot.add(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.GEIGER_COUNTER.get(), 1));
        }

        java.util.List<Integer> slots = new java.util.ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            slots.add(i);
        }
        java.util.Collections.shuffle(slots, new java.util.Random(rand.nextLong()));
        int idx = 0;
        for (net.minecraft.world.item.ItemStack stack : loot) {
            if (idx >= slots.size()) {
                break;
            }
            if (!stack.isEmpty()) {
                entity.setItem(slots.get(idx++), stack);
            }
        }
    }

    private static void addIfNonEmpty(java.util.List<net.minecraft.world.item.ItemStack> list,
                                      net.minecraft.world.item.ItemStack stack) {
        if (!stack.isEmpty()) {
            list.add(stack);
        }
    }

    private static net.minecraft.world.item.ItemStack sbwItem(String path, int count) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getOptional(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("superbwarfare", path))
                .map(item -> new net.minecraft.world.item.ItemStack(item, count))
                .orElse(net.minecraft.world.item.ItemStack.EMPTY);
    }

    public static void setBrdmTurretControlActive(net.minecraft.world.entity.Entity entity, boolean active) {
        if (entity instanceof Brdm2Entity brdm) {
            brdm.setTurretControlActive(active);
        }
    }
}
