package com.hbm_m.armormod.item.jetpack;

import java.util.List;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.hbm_m.api.fluids.IFillableItem;
import com.hbm_m.armormod.item.JetpackBase;
import com.hbm_m.armormod.item.jetpack.JetpackPart.EnumJetpackPart;
import com.hbm_m.armormod.util.ArmorModificationHelper;
import com.hbm_m.extprop.HbmPlayerProps;
import com.hbm_m.handler.EnumKeybind;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.weapon.sedna.factory.XFactoryJetpack;
import com.hbm_m.platform.StackNbt;
import com.hbm_m.sound.HbmSoundsNT;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;

/** 1:1 port of {@code com.hbm.items.armor.jetpack.JetpackModular}. */
public class JetpackModular extends JetpackBase implements IFillableItem {

    public static final String KEY_FUEL = "fuel";
    public static final String KEY_MODE = "mode";
    public static final String KEY_COOLDOWN = "cooldown";
    public static final String KEY_SHOTSFIRED = "shotsfired";
    public static final String KEY_THROTTLE = "throttle";

    public JetpackModular(Properties properties) {
        super(properties);
    }

    @Override
    public String getModelTexture() {
        return "hbm_m:textures/models/jetpack/jetpack_base.png";
    }

    @Override
    public void modUpdate(LivingEntity entity, ItemStack armor) {
        if (!(entity instanceof Player player)) return;
        ItemStack jetpack = ArmorModificationHelper.pryMod(armor, ArmorModificationHelper.plate_only);
        if (jetpack == null || jetpack.isEmpty()) return;

        jetpackTick(entity.level(), player, jetpack);
        ArmorModificationHelper.updateModStack(armor, jetpack);
    }

    @Override
    public @NotNull InteractionResultHolder<ItemStack> use(@NotNull Level world, @NotNull Player player, @NotNull InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown()) {
            return super.use(world, player, hand);
        }
        if (!world.isClientSide) {
            boolean[] parts = getInstalledParts(stack);
            for (int i = 0; i < parts.length; i++) {
                if (!parts[i]) continue;
                EnumJetpackPart part = EnumJetpackPart.values()[i];
                ItemStack partItem = new ItemStack(ModItems.jetpackPart(part));
                if (!player.getInventory().add(partItem)) {
                    player.drop(partItem, false);
                }
                togglePart(stack, part, false);
            }
            player.inventoryMenu.broadcastChanges();
        }
        return InteractionResultHolder.sidedSuccess(stack, world.isClientSide);
    }

    @Override
    public void jetpackTick(Level world, Player player, ItemStack stack) {
        HbmPlayerProps props = HbmPlayerProps.getData(player);
        props.prevVelocity = player.getDeltaMovement().length();
        props.wasFlying = false;
        props.jetpackPowered = false;

        if ("HbMinecraft".equals(player.getScoreboardName())) {
            setFuel(stack, (int) (getMaxFuel(stack) * 0.95));
        }

        int cooldown = getCooldown(stack);
        if (cooldown > 1) setCooldown(stack, cooldown - 1);

        if (!world.isClientSide) {
            if (props.getKeyPressed(EnumKeybind.RELOAD) && player.onGround()) {
                onReload(player, stack);
            }
            if (props.getKeyPressed(EnumKeybind.THROTTLE_UP_JETPACK)) {
                setThrottle(stack, getThrottle(stack) + 1D / 60D);
            }
            if (props.getKeyPressed(EnumKeybind.THROTTLE_DOWN_JETPACK)) {
                setThrottle(stack, getThrottle(stack) - 1D / 60D);
            }
        }

        if (player.isPassenger()) return;

        JetpackMode mode = getMode(stack);
        props.lastJetpackMode = mode;
        props.prevWingExtension = props.wingExtension;
        double speed = 0.2D;

        if (props.enableBackpack && (mode == JetpackMode.GLIDE || mode == JetpackMode.POWERED_GLIDER)) {
            props.wingExtension = Math.min(1D, props.wingExtension + speed);
        } else {
            props.wingExtension = Math.max(0D, props.wingExtension - speed);
        }

        if (!props.enableBackpack) return;

        com.hbm_m.util.ArmorUtil.resetFlightTime(player);

        if (!world.isClientSide && props.getKeyPressed(EnumKeybind.GUN_JETPACK) && cooldown <= 1) {
            if (!player.onGround() && !player.getAbilities().flying) {
                onFireKeyHeld(player, stack);
            }
        }

        double throttle = getThrottle(stack);
        EnumJetpackPart tank = getInstalledTank(stack);
        EnumJetpackPart thruster = getInstalledThruster(stack);

        boolean hasFuel = hasFuel(stack);
        boolean useUpFuel = mode.flightModel.handleFlight(world, player, stack, hasFuel,
                props.isJetpackActive() && throttle > 0,
                thruster != null ? thruster.velocity * throttle : 0,
                tank != null ? tank.velocity : 0);

        if (mode == JetpackMode.GLIDE) useUpFuel = false;

        props.jetpackPowered = hasFuel && useUpFuel;

        if (useUpFuel && hasFuel && throttle > 0) {
            setFuel(stack, getFuel(stack) - getFuelConsumption(stack));
        }

        if (player.getDeltaMovement().y > -0.2) player.fallDistance = 0F;
    }

    public static boolean[] getInstalledParts(ItemStack stack) {
        boolean[] parts = new boolean[EnumJetpackPart.values().length];
        CompoundTag tag = StackNbt.read(stack);
        if (tag != null) {
            for (int i = 0; i < parts.length; i++) {
                parts[i] = tag.getBoolean("p" + i);
            }
        }
        return parts;
    }

    public static boolean isPartInstalled(ItemStack stack, EnumJetpackPart part) {
        CompoundTag tag = StackNbt.read(stack);
        //? if < 26.1 {
        return tag != null && tag.getBoolean("p" + part.ordinal());
        //?} else {
        /*return tag != null && tag.getBooleanOr("p" + part.ordinal(), false);
        *///?}
    }

    public static void togglePart(ItemStack stack, EnumJetpackPart part, boolean enable) {
        StackNbt.orCreate(stack).putBoolean("p" + part.ordinal(), enable);
        JetpackMode currentMode = getMode(stack);
        if (!supportsMode(stack, currentMode)) setMode(stack, JetpackMode.TILT_CONTROLS);
    }

    @Nullable
    public static EnumJetpackPart getInstalledTank(ItemStack stack) {
        if (isPartInstalled(stack, EnumJetpackPart.TANK_JETFUEL)) return EnumJetpackPart.TANK_JETFUEL;
        if (isPartInstalled(stack, EnumJetpackPart.TANK_KEROSENE)) return EnumJetpackPart.TANK_KEROSENE;
        if (isPartInstalled(stack, EnumJetpackPart.TANK_COALGAS)) return EnumJetpackPart.TANK_COALGAS;
        return null;
    }

    @Nullable
    public static EnumJetpackPart getInstalledFlightModel(ItemStack stack) {
        if (isPartInstalled(stack, EnumJetpackPart.STABILIZER)) return EnumJetpackPart.STABILIZER;
        if (isPartInstalled(stack, EnumJetpackPart.WINGS)) return EnumJetpackPart.WINGS;
        if (isPartInstalled(stack, EnumJetpackPart.WINGS_LMG)) return EnumJetpackPart.WINGS_LMG;
        if (isPartInstalled(stack, EnumJetpackPart.WINGS_HMG)) return EnumJetpackPart.WINGS_HMG;
        if (isPartInstalled(stack, EnumJetpackPart.WINGS_LASER)) return EnumJetpackPart.WINGS_LASER;
        if (isPartInstalled(stack, EnumJetpackPart.WINGS_ROCKET)) return EnumJetpackPart.WINGS_ROCKET;
        if (isPartInstalled(stack, EnumJetpackPart.WINGS_BOMB)) return EnumJetpackPart.WINGS_BOMB;
        return null;
    }

    @Nullable
    public static EnumJetpackPart getInstalledThruster(ItemStack stack) {
        if (isPartInstalled(stack, EnumJetpackPart.THRUSTER_LARGE)) return EnumJetpackPart.THRUSTER_LARGE;
        if (isPartInstalled(stack, EnumJetpackPart.THRUSTERS)) return EnumJetpackPart.THRUSTERS;
        return null;
    }

    /** Fuel in µB */
    public static int getFuelConsumption(ItemStack stack) {
        EnumJetpackPart thruster = getInstalledThruster(stack);
        if (thruster == null) return 0;
        return (int) Math.ceil(1_000 * thruster.fuelUsageMult * getThrottle(stack));
    }

    public static boolean hasFuel(ItemStack stack) {
        return getFuel(stack) >= getFuelConsumption(stack);
    }

    public static int getFuel(ItemStack stack) {
        CompoundTag tag = StackNbt.read(stack);
        return tag != null ? tag.getInt(KEY_FUEL) : 0;
    }

    public static void setFuel(ItemStack stack, int fuel) {
        StackNbt.orCreate(stack).putInt(KEY_FUEL, Math.max(0, fuel));
    }

    public static int getMaxFuel(ItemStack stack) {
        EnumJetpackPart tank = getInstalledTank(stack);
        if (tank == null) return 0;
        return tank.tankSize + (isPartInstalled(stack, EnumJetpackPart.EXTENSION_TANKS) ? EnumJetpackPart.EXTENSION_TANKS.tankSize : 0);
    }

    @Override
    public boolean acceptsFluid(Fluid type, ItemStack stack) {
        EnumJetpackPart tank = getInstalledTank(stack);
        return tank != null && tank.tankType != null && tank.tankType.get() == type;
    }

    @Override
    public int tryFill(Fluid type, int mb, ItemStack stack) {
        if (!acceptsFluid(type, stack)) return mb;
        int fillMB = (int) Math.ceil(getFuel(stack) / 1000D);
        int req = (getMaxFuel(stack) / 1000) - fillMB;
        int toFill = Math.min(mb, req);
        setFuel(stack, getFuel(stack) + toFill * 1000);
        return mb - toFill;
    }

    @Override public boolean providesFluid(Fluid type, ItemStack stack) { return false; }
    @Override public int tryEmpty(Fluid type, int amount, ItemStack stack) { return 0; }
    @Override public @Nullable Fluid getFirstFluidType(ItemStack stack) { return null; }
    @Override public int getFill(ItemStack stack) { return 0; }

    @Override
    public void appendHbmTooltip(ItemStack stack, @Nullable Level level, List<Component> list, TooltipFlag flag) {
        EnumJetpackPart tank = getInstalledTank(stack);
        if (tank != null && tank.tankType != null) {
            var key = net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(tank.tankType.get());
            list.add(Component.translatable("fluid." + key.getNamespace() + "." + key.getPath())
                    .append(": " + (int) Math.floor(getFuel(stack) / 1000D) + "mB / " + getMaxFuel(stack) / 1000 + "mB")
                    .withStyle(ChatFormatting.AQUA));
        }
        boolean[] parts = getInstalledParts(stack);
        for (int i = 0; i < parts.length; i++) {
            if (!parts[i]) continue;
            EnumJetpackPart part = EnumJetpackPart.values()[i];
            ItemStack partItem = new ItemStack(ModItems.jetpackPart(part));
            list.add(Component.literal("- ").append(partItem.getHoverName()).withStyle(ChatFormatting.RED));
        }
        list.add(Component.translatable(getDescriptionId() + ".desc").withStyle(ChatFormatting.YELLOW));
        super.appendHbmTooltip(stack, level, list, flag);
    }

    @Override
    public void addDesc(List<Component> list, ItemStack stack, ItemStack armor) {
        EnumJetpackPart tank = getInstalledTank(stack);
        if (tank != null && tank.tankType != null) {
            var key = net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(tank.tankType.get());
            list.add(stack.getHoverName().copy()
                    .append(" (" + (int) Math.floor(getFuel(stack) / 1000D) + "mB / " + getMaxFuel(stack) / 1000 + "mB ")
                    .append(Component.translatable("fluid." + key.getNamespace() + "." + key.getPath()))
                    .append(")").withStyle(ChatFormatting.RED));
        } else {
            list.add(stack.getHoverName().copy().withStyle(ChatFormatting.RED));
        }
    }

    public enum JetpackMode {
        TILT_CONTROLS(JetpackFlightModelTilt.INSTANCE),
        TILT_HOVER(JetpackFlightModelTiltHover.INSTANCE),
        STABILIZER_HOVER(JetpackFlightModelStabilizerHover.INSTANCE),
        STABILIZER(JetpackFlightModelStabilizer.INSTANCE),
        POWERED_GLIDER(JetpackFlightModelWinged.INSTANCE),
        GLIDE(JetpackFlightModelGlide.INSTANCE);

        public final JetpackFlightModelBase flightModel;

        JetpackMode(JetpackFlightModelBase flightModel) {
            this.flightModel = flightModel;
        }
    }

    public static boolean supportsMode(ItemStack jetpack, JetpackMode mode) {
        boolean hasThrust = getInstalledThruster(jetpack) != null && getInstalledTank(jetpack) != null;
        EnumJetpackPart flightModel = getInstalledFlightModel(jetpack);
        if (mode == JetpackMode.STABILIZER_HOVER) return hasThrust && flightModel == EnumJetpackPart.STABILIZER;
        if (mode == JetpackMode.STABILIZER) return hasThrust && flightModel == EnumJetpackPart.STABILIZER;
        if (mode == JetpackMode.POWERED_GLIDER) return hasThrust && flightModel != null && flightModel.isWings();
        if (mode == JetpackMode.GLIDE) return flightModel != null && flightModel.isWings();
        return hasThrust;
    }

    public static JetpackMode getMode(ItemStack stack) {
        CompoundTag tag = StackNbt.read(stack);
        if (tag == null) return JetpackMode.TILT_CONTROLS;
        int idx = tag.getInt(KEY_MODE);
        JetpackMode[] vals = JetpackMode.values();
        return vals[Math.floorMod(idx, vals.length)];
    }

    public static void setMode(ItemStack stack, JetpackMode mode) {
        StackNbt.orCreate(stack).putInt(KEY_MODE, mode.ordinal());
    }

    public static int getCooldown(ItemStack stack) {
        CompoundTag tag = StackNbt.read(stack);
        return tag != null ? tag.getInt(KEY_COOLDOWN) : 0;
    }

    public static void setCooldown(ItemStack stack, int cooldown) {
        StackNbt.orCreate(stack).putInt(KEY_COOLDOWN, cooldown);
    }

    public static int getShotsFired(ItemStack stack) {
        CompoundTag tag = StackNbt.read(stack);
        return tag != null ? tag.getInt(KEY_SHOTSFIRED) : 0;
    }

    public static void setShotsFired(ItemStack stack, int shots) {
        StackNbt.orCreate(stack).putInt(KEY_SHOTSFIRED, shots);
    }

    public static double getThrottle(ItemStack stack) {
        CompoundTag tag = StackNbt.read(stack);
        if (tag == null) return 1D;
        return 1D - tag.getDouble(KEY_THROTTLE);
    }

    public static void setThrottle(ItemStack stack, double throttle) {
        throttle = Mth.clamp(throttle, 0D, 1D);
        StackNbt.orCreate(stack).putDouble(KEY_THROTTLE, 1D - throttle);
    }

    public static void cycleMode(ServerPlayer player, ItemStack stack) {
        int modeIndex = getMode(stack).ordinal();
        JetpackMode[] vals = JetpackMode.values();
        for (int i = 0; i < vals.length; i++) {
            modeIndex = (modeIndex + 1) % vals.length;
            JetpackMode nextMode = vals[modeIndex];
            if (supportsMode(stack, nextMode)) {
                setMode(stack, nextMode);
                ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
                if (!chest.isEmpty() && !(chest.getItem() instanceof JetpackModular)) {
                    ArmorModificationHelper.updateModStack(chest, stack);
                }
                return;
            }
        }
    }

    public static void onCycleKeybind(ServerPlayer player) {
        ItemStack jetpack = JetpackPart.getWornJetpack(player);
        if (jetpack.isEmpty()) return;
        cycleMode(player, jetpack);
    }

    public static void onFireKeyHeld(Player player, ItemStack jetpack) {
        JetpackMode mode = getMode(jetpack);
        if (mode != JetpackMode.GLIDE && mode != JetpackMode.POWERED_GLIDER) return;

        EnumJetpackPart wings = getInstalledFlightModel(jetpack);
        if (wings == EnumJetpackPart.WINGS_LMG) JetpackGuns.fireLMG(player, jetpack);
        if (wings == EnumJetpackPart.WINGS_HMG) JetpackGuns.fireHMG(player, jetpack);
        if (wings == EnumJetpackPart.WINGS_LASER) JetpackGuns.fireLaser(player, jetpack);
        if (wings == EnumJetpackPart.WINGS_ROCKET) JetpackGuns.fireRocket(player, jetpack);
        if (wings == EnumJetpackPart.WINGS_BOMB) JetpackGuns.fireBomb(player, jetpack);
    }

    public static void onReload(Player player, ItemStack jetpack) {
        if (!player.onGround()) return;
        EnumJetpackPart wings = getInstalledFlightModel(jetpack);

        if (wings == EnumJetpackPart.WINGS_ROCKET && XFactoryJetpack.MAG_ROCKET.canReload(jetpack, player.getInventory())) {
            XFactoryJetpack.MAG_ROCKET.reloadAction(jetpack, player.getInventory());
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), HbmSoundsNT.get("hbm:weapon.reload.insertcanister"), SoundSource.PLAYERS, 1F, 1F);
        }
        if (wings == EnumJetpackPart.WINGS_BOMB && XFactoryJetpack.MAG_BOMB.canReload(jetpack, player.getInventory())) {
            XFactoryJetpack.MAG_BOMB.reloadAction(jetpack, player.getInventory());
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), HbmSoundsNT.get("hbm:weapon.reload.maginsert"), SoundSource.PLAYERS, 1F, 0.85F);
        }
    }
}
