package com.hbm_m.item.weapon.sedna;

import com.hbm_m.platform.StackNbt;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Function;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.api.weapon.ExternalGunCommonBridge;
import com.hbm_m.config.ModClothConfig;
import com.hbm_m.handler.EnumKeybind;
import com.hbm_m.interfaces.IKeybindReceiver;
import com.hbm_m.inventory.ComparableStack;
import com.hbm_m.item.weapon.sedna.factory.GunFactory.EnumAmmo;
import com.hbm_m.item.weapon.sedna.factory.GunStateDecider;
import com.hbm_m.item.weapon.sedna.factory.XFactory556mm;
import com.hbm_m.item.weapon.sedna.mags.IMagazine;
import com.hbm_m.item.weapon.sedna.mags.MagazineInfinite;
import com.hbm_m.item.weapon.sedna.mods.XWeaponModManager;
import com.hbm_m.network.HbmAnimationPacket;
import com.hbm_m.network.ModPacketHandler;
import com.hbm_m.powerarmor.ArmorTrenchmaster;
import com.hbm_m.powerarmor.resist.IProtectiveItem;
import com.hbm_m.render.anim.AnimationEnums.GunAnimation;
import com.hbm_m.util.BobMathUtil;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;

/**
 * 1:1 {@code ItemGunBaseNT}: Grundklasse aller SEDNA-Waffen. Der gesamte Waffenzustand (Zustandsautomat, Timer,
 * Abnutzung, Tasten, Animationen, Magazine) steht im Item-NBT; Logik und Aussehen kommen aus den {@link GunConfig}s.
 * Tasten (Primaer/Sekundaer/Tertiaer/Nachladen) kommen ueber das HBM-Tastensystem ({@code KeybindPacket}), die
 * Animationen ueber {@link HbmAnimationPacket}. Clientseitiges (Zielen, Rauch, HUD, Rueckstoss) liegt in
 * {@code com.hbm_m.client.weapon}.
 */
public class ItemGunBaseNT extends Item implements IKeybindReceiver, IProtectiveItem {

    @Override
    public float[] getCurrentDTDR(ItemStack stack, LivingEntity entity, net.minecraft.world.damagesource.DamageSource damage, float amount, float pierceDT, float pierce) {
        float dt = 0F;
        float dr = 0F;
        for (int i = 0; i < configs_DNA.length; i++) {
            GunConfig cfg = getConfig(stack, i);
            IProtectiveItem[] handlers = cfg.getResistanceHandlers(stack);
            if (handlers != null) {
                for (IProtectiveItem handler : handlers) {
                    float[] vals = handler.getCurrentDTDR(stack, entity, damage, amount, pierceDT, pierce);
                    dt += vals[0];
                    dr += vals[1];
                }
            } else {
                dt += cfg.getDamageThreshold();
            }
        }
        return new float[] { dt, dr };
    }

    /** Timestamp for rendering smoke nodes and muzzle flashes */
    public long[] lastShot;
    /** [0;1] randomized every shot for various rendering applications */
    public double shotRand = 0D;

    public static List<Item> secrets = new ArrayList<>();
    public List<ComparableStack> recognizedMods = new ArrayList<>();

    // Lazy: Waffen werden waehrend der Item-Registrierung gebaut, ItemStacks darf man in 26.x aber erst
    // danach erzeugen ("Components not bound yet"). Darum nur Typ/Menge merken, Stack beim ersten Zugriff.
    private EnumAmmo defaultAmmoType;
    private int defaultAmmoAmount;
    private ItemStack defaultAmmo;
    public boolean isDefaultExpensive = false;

    public ItemStack getDefaultAmmo() {
        if (defaultAmmo == null) {
            defaultAmmo = defaultAmmoType == null ? ItemStack.EMPTY : new ItemStack(WeaponItems.ammo(defaultAmmoType), defaultAmmoAmount);
        }
        return defaultAmmo;
    }

    public static final DecimalFormatSymbols SYMBOLS_US = new DecimalFormatSymbols(Locale.US);
    public static final DecimalFormat FORMAT_DMG = new DecimalFormat("#.##", SYMBOLS_US);

    public static float recoilVertical = 0;
    public static float recoilHorizontal = 0;
    public static float recoilDecay = 0.75F;
    public static float recoilRebound = 0.25F;
    public static float offsetVertical = 0;
    public static float offsetHorizontal = 0;

    public static void setupRecoil(float vertical, float horizontal, float decay, float rebound) {
        recoilVertical += vertical;
        recoilHorizontal += horizontal;
        recoilDecay = decay;
        recoilRebound = rebound;
    }

    public static void setupRecoil(float vertical, float horizontal) {
        setupRecoil(vertical, horizontal, 0.75F, 0.25F);
    }

    public static final String O_GUNCONFIG = "O_GUNCONFIG_";

    public static final String KEY_DRAWN = "drawn";
    public static final String KEY_AIMING = "aiming";
    public static final String KEY_MODE = "mode_";
    public static final String KEY_WEAR = "wear_";
    public static final String KEY_TIMER = "timer_";
    public static final String KEY_STATE = "state_";
    public static final String KEY_PRIMARY = "mouse1_";
    public static final String KEY_SECONDARY = "mouse2_";
    public static final String KEY_TERTIARY = "mouse3_";
    public static final String KEY_RELOAD = "reload_";
    public static final String KEY_LASTANIM = "lastanim_";
    public static final String KEY_ANIMTIMER = "animtimer_";
    public static final String KEY_LOCKONTARGET = "lockontarget";
    public static final String KEY_LOCKEDON = "lockedon";
    public static final String KEY_CANCELRELOAD = "cancel";
    public static final String KEY_EQUIPPED = "eqipped";

    public static float prevAimingProgress;
    public static float aimingProgress;

    /** NEVER ACCESS DIRECTLY - USE GETTER */
    protected GunConfig[] configs_DNA;

    public Function<ItemStack, String> LAMBDA_NAME_MUTATOR;
    public WeaponQuality quality;

    public GunConfig getConfig(ItemStack stack, int index) {
        GunConfig cfg = configs_DNA[index];
        if (stack == null || stack.isEmpty()) return cfg;
        return XWeaponModManager.eval(cfg, stack, O_GUNCONFIG + index, this, index);
    }

    public int getConfigCount() {
        return configs_DNA.length;
    }

    public ItemGunBaseNT(WeaponQuality quality, GunConfig... cfg) {
        this(new Item.Properties(), quality, cfg);
    }

    public ItemGunBaseNT(Item.Properties props, WeaponQuality quality, GunConfig... cfg) {
        super(props.stacksTo(1));
        this.configs_DNA = cfg;
        this.quality = quality;
        this.lastShot = new long[cfg.length];
        for (int i = 0; i < cfg.length; i++) cfg[i].index = i;
        if (quality == WeaponQuality.LEGENDARY || quality == WeaponQuality.SECRET || quality == WeaponQuality.CORRUPTED) secrets.add(this);
    }

    /** Original: A_SIDE, SPECIAL und UTILITY stehen im Waffen-Reiter. */
    public boolean isInCreativeTab() {
        return quality == WeaponQuality.A_SIDE || quality == WeaponQuality.SPECIAL || quality == WeaponQuality.UTILITY;
    }

    public enum WeaponQuality {
        A_SIDE,
        B_SIDE,
        LEGENDARY,
        SPECIAL,
        UTILITY,
        SECRET,
        CORRUPTED,
        DEBUG
    }

    public enum GunState {
        DRAWING,	//forced delay where nothing can be done
        IDLE,		//the gun is ready to fire or reload
        COOLDOWN,	//forced delay, but with option for refire
        RELOADING,	//forced delay after which a reload action happens, may be canceled (TBI)
        JAMMED,		//forced delay due to jamming
    }

    public ItemGunBaseNT setDefaultAmmo(EnumAmmo ammo, int amount) {
        this.defaultAmmoType = ammo;
        this.defaultAmmoAmount = amount;
        this.defaultAmmo = null;
        return this;
    }

    public ItemGunBaseNT setDefaultAmmoExpensive(EnumAmmo ammo, int amount) {
        this.isDefaultExpensive = true;
        return setDefaultAmmo(ammo, amount);
    }

    public ItemGunBaseNT setNameMutator(Function<ItemStack, String> lambda) {
        this.LAMBDA_NAME_MUTATOR = lambda;
        return this;
    }

    @Override
    public Component getName(ItemStack stack) {
        if (this.LAMBDA_NAME_MUTATOR != null) {
            String unloc = this.LAMBDA_NAME_MUTATOR.apply(stack);
            if (unloc != null) return Component.translatable(unloc.replace("item.", "item.hbm_m."));
        }
        return super.getName(stack);
    }

    public int getConfigsCount() {
        return this.configs_DNA.length;
    }

    @Override
    //? if < 1.21.1 {
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> list, TooltipFlag flag) {
    //?} else {
    /*public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext hbmTooltipCtx, List<Component> list, TooltipFlag flag) {
    *///?}
        boolean isClient = dev.architectury.platform.Platform.getEnvironment() == dev.architectury.utils.Env.CLIENT;
        Player player = isClient ? com.hbm_m.client.weapon.GunClientHooks.clientPlayer() : null;
        int configs = this.configs_DNA.length;
        for (int i = 0; i < configs; i++) {
            GunConfig config = getConfig(stack, i);
            for (Receiver rec : config.getReceivers(stack)) {
                IMagazine<?> mag = rec.getMagazine(stack);
                if (!(mag instanceof MagazineInfinite) && player != null) {
                    list.add(Component.translatable("gui.weapon.ammo").append(": ").append(mag.getIconForHUD(stack, player).getHoverName()).append(" " + mag.reportAmmoStateForHUD(stack, player)));
                }
                float dmg = rec.getBaseDamage(stack);
                list.add(Component.translatable("gui.weapon.baseDamage").append(": " + FORMAT_DMG.format(dmg)));
                if (player != null && mag.getType(stack, player.getInventory()) instanceof BulletConfig bullet) {
                    int min = (int) (bullet.projectilesMin * rec.getSplitProjectiles(stack));
                    int max = (int) (bullet.projectilesMax * rec.getSplitProjectiles(stack));
                    list.add(Component.translatable("gui.weapon.damageWithAmmo").append(": " + FORMAT_DMG.format(dmg * bullet.damageMult) + (min > 1 ? (" x" + (min != max ? (min + "-" + max) : min)) : "")));
                }
            }

            float maxDura = config.getDurability(stack);
            if (maxDura > 0) {
                int dura = Mth.clamp((int) ((maxDura - getWear(stack, i)) * 100 / maxDura), 0, 100);
                list.add(Component.translatable("gui.weapon.condition").append(": " + dura + "%"));
            }

            for (ItemStack upgrade : XWeaponModManager.getUpgradeItems(stack, i)) {
                if (!upgrade.isEmpty()) list.add(upgrade.getHoverName().copy().withStyle(ChatFormatting.YELLOW));
            }
        }

        switch (this.quality) {
            case A_SIDE -> list.add(Component.translatable("gui.weapon.quality.aside").withStyle(ChatFormatting.YELLOW));
            case B_SIDE -> list.add(Component.translatable("gui.weapon.quality.bside").withStyle(ChatFormatting.GOLD));
            case LEGENDARY -> list.add(Component.translatable("gui.weapon.quality.legendary").withStyle(ChatFormatting.RED));
            case SPECIAL -> list.add(Component.translatable("gui.weapon.quality.special").withStyle(ChatFormatting.AQUA));
            case UTILITY -> list.add(Component.translatable("gui.weapon.quality.utility").withStyle(ChatFormatting.GREEN));
            case SECRET -> list.add(Component.translatable("gui.weapon.quality.secret").withStyle(BobMathUtil.getBlink() ? ChatFormatting.DARK_RED : ChatFormatting.RED));
            case CORRUPTED -> list.add(Component.translatable("gui.weapon.quality.corrupted").withStyle(BobMathUtil.getBlink() ? ChatFormatting.DARK_PURPLE : ChatFormatting.LIGHT_PURPLE));
            case DEBUG -> list.add(Component.translatable("gui.weapon.quality.debug").withStyle(BobMathUtil.getBlink() ? ChatFormatting.YELLOW : ChatFormatting.GOLD));
        }

        if (isClient && com.hbm_m.client.weapon.GunClientHooks.isWeaponTableOpen() && !this.recognizedMods.isEmpty()) {
            list.add(Component.translatable("gui.weapon.accepts").append(":").withStyle(ChatFormatting.RED));
            for (ComparableStack comp : this.recognizedMods) list.add(Component.literal("  ").append(comp.toStack().getHoverName()).withStyle(ChatFormatting.RED));
        }
    }

    @Override
    public boolean canHandleKeybind(Player player, ItemStack stack, EnumKeybind keybind) {
        if (player.isSpectator()) return false;
        return keybind == EnumKeybind.GUN_PRIMARY || keybind == EnumKeybind.GUN_SECONDARY || keybind == EnumKeybind.GUN_TERTIARY || keybind == EnumKeybind.RELOAD;
    }

    @Override
    public void handleKeybind(Player player, ItemStack stack, EnumKeybind keybind, boolean newState) {
        handleKeybind(player, player.getInventory(), stack, keybind, newState);
    }

    public void handleKeybind(LivingEntity entity, @Nullable Container inventory, ItemStack stack, EnumKeybind keybind, boolean newState) {
        if (!ModClothConfig.get().enableGuns) return;
        if (quality == WeaponQuality.CORRUPTED && getValueInt(stack, "corrupted") != 666) return;

        ExternalGunCommonBridge.get().onKeybind(this, entity, inventory, stack, keybind, newState);

        int configs = this.configs_DNA.length;

        for (int i = 0; i < configs; i++) {
            GunConfig config = getConfig(stack, i);
            LambdaContext ctx = new LambdaContext(config, entity, inventory, i);

            if (newState && !entity.level().isClientSide) {
                // Issue #242: Kreativspieler schiessen auch mit leerem Magazin
                if ((keybind == EnumKeybind.GUN_PRIMARY || keybind == EnumKeybind.GUN_SECONDARY) && IMagazine.isCreative(inventory) && getState(stack, i) == GunState.IDLE) {
                    for (Receiver rec : config.getReceivers(stack)) rec.getMagazine(stack).primeCreative(stack, inventory);
                }
                // Issue #232: Schleichen + Nachladen entlaedt die Waffe
                if (keybind == EnumKeybind.RELOAD && !getReloadKey(stack, i) && entity.isShiftKeyDown() && entity instanceof Player player && tryUnload(player, stack, config, i)) {
                    setReloadKey(stack, i, true);
                    continue;
                }
            }

            if (keybind == EnumKeybind.GUN_PRIMARY &&	newState && !getPrimary(stack, i)) {	if (config.getPressPrimary(stack) != null)		config.getPressPrimary(stack).accept(stack, ctx);		setPrimary(stack, i, newState);	continue; }
            if (keybind == EnumKeybind.GUN_PRIMARY &&	!newState && getPrimary(stack, i)) {	if (config.getReleasePrimary(stack) != null)		config.getReleasePrimary(stack).accept(stack, ctx);		setPrimary(stack, i, newState);	continue; }
            if (keybind == EnumKeybind.GUN_SECONDARY &&	newState && !getSecondary(stack, i)) {	if (config.getPressSecondary(stack) != null)		config.getPressSecondary(stack).accept(stack, ctx);		setSecondary(stack, i, newState);	continue; }
            if (keybind == EnumKeybind.GUN_SECONDARY &&	!newState && getSecondary(stack, i)) {	if (config.getReleaseSecondary(stack) != null)	config.getReleaseSecondary(stack).accept(stack, ctx);	setSecondary(stack, i, newState);	continue; }
            if (keybind == EnumKeybind.GUN_TERTIARY &&	newState && !getTertiary(stack, i)) {	if (config.getPressTertiary(stack) != null)		config.getPressTertiary(stack).accept(stack, ctx);		setTertiary(stack, i, newState);	continue; }
            if (keybind == EnumKeybind.GUN_TERTIARY &&	!newState && getTertiary(stack, i)) {	if (config.getReleaseTertiary(stack) != null)	config.getReleaseTertiary(stack).accept(stack, ctx);	setTertiary(stack, i, newState);	continue; }
            if (keybind == EnumKeybind.RELOAD &&		newState && !getReloadKey(stack, i)) {	if (config.getPressReload(stack) != null)		config.getPressReload(stack).accept(stack, ctx);		setReloadKey(stack, i, newState);	continue; }
            if (keybind == EnumKeybind.RELOAD &&		!newState && getReloadKey(stack, i)) {	if (config.getReleaseReload(stack) != null)		config.getReleaseReload(stack).accept(stack, ctx);		setReloadKey(stack, i, newState);	continue; }
        }
    }

    /** Gibt die geladene Munition aller Magazine dieser Konfiguration zurueck. Nur serverseitig und nur in Ruhe. */
    private static boolean tryUnload(Player player, ItemStack stack, GunConfig config, int index) {
        if (getState(stack, index) != GunState.IDLE) return false;
        boolean unloaded = false;
        for (Receiver rec : config.getReceivers(stack)) {
            IMagazine<?> mag = rec.getMagazine(stack);
            if (mag != null && mag.unload(stack, player)) unloaded = true;
        }
        if (unloaded) {
            setIsAiming(stack, false);
            setState(stack, index, GunState.DRAWING);
            setTimer(stack, index, 10);
            com.hbm_m.item.weapon.sedna.factory.Lego.playSound(player, "hbm:weapon.switchmode1", 1F, 1F);
        }
        return unloaded;
    }

    public void onEquip(Player player, ItemStack stack) {
        for (int i = 0; i < this.configs_DNA.length; i++) {
            if (getLastAnim(stack, i) == GunAnimation.EQUIP && getAnimTimer(stack, i) < 5) continue;
            playAnimation(player, stack, GunAnimation.EQUIP, i);
            setPrimary(stack, i, false);
            setSecondary(stack, i, false);
            setTertiary(stack, i, false);
            setReloadKey(stack, i, false);
        }
    }

    public static void playAnimation(@Nullable Player player, ItemStack stack, GunAnimation type, int index) {
        if (player instanceof ServerPlayer sp) {
            ModPacketHandler.sendToPlayer(sp, ModPacketHandler.HBM_ANIMATION, new HbmAnimationPacket(type.ordinal(), 0, index));
        }

        setLastAnim(stack, index, type);
        setAnimTimer(stack, index, 0);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level world, Entity entity, int slot, boolean isHeld) {

        if (!(entity instanceof LivingEntity living)) return;
        Player player = entity instanceof Player p ? p : null;
        if (player != null) isHeld = isHeld && player.getMainHandItem() == stack;
        int confNo = this.configs_DNA.length;
        GunConfig[] configs = new GunConfig[confNo];
        LambdaContext[] ctx = new LambdaContext[confNo];
        for (int i = 0; i < confNo; i++) {
            configs[i] = this.getConfig(stack, i);
            ctx[i] = new LambdaContext(configs[i], living, player != null ? player.getInventory() : null, i);
        }

        if (world.isClientSide) {
            if (isHeld && player != null && player == com.hbm_m.client.weapon.GunClientHooks.clientPlayer()) {

                /// AIMING ///
                prevAimingProgress = aimingProgress;
                boolean aiming = getIsAiming(stack);
                float aimSpeed = 0.25F;
                if (aiming && aimingProgress < 1F) aimingProgress += aimSpeed;
                if (!aiming && aimingProgress > 0F) aimingProgress -= aimSpeed;
                aimingProgress = Mth.clamp(aimingProgress, 0F, 1F);

                /// SMOKE NODES ///
                for (int i = 0; i < confNo; i++) if (configs[i].getSmokeHandler(stack) != null) {
                    configs[i].getSmokeHandler(stack).accept(stack, ctx[i]);
                }

                for (int i = 0; i < confNo; i++) {
                    BiConsumer<ItemStack, LambdaContext> orchestra = configs[i].getOrchestra(stack);
                    if (orchestra != null) orchestra.accept(stack, ctx[i]);
                }
            }
            return;
        }

        /// ON EQUIP ///
        if (player != null) {
            boolean wasHeld = getIsEquipped(stack);
            if (!wasHeld && isHeld) this.onEquip(player, stack);
        }

        setIsEquipped(stack, isHeld);

        /// RESET WHEN NOT EQUIPPED ///
        if (!isHeld) {
            for (int i = 0; i < confNo; i++) {
                GunState current = getState(stack, i);
                if (current != GunState.JAMMED) {
                    setState(stack, i, GunState.DRAWING);
                    setTimer(stack, i, configs[i].getDrawDuration(stack));
                }
                setLastAnim(stack, i, GunAnimation.CYCLE); //prevents new guns from initializing with DRAWING, 0
            }
            setIsAiming(stack, false);
            setReloadCancel(stack, false);
            ExternalGunCommonBridge.get().onPostInventoryTick(this, stack, world, entity, slot, false);
            return;
        }

        /// SPECTATOR: NO GUN USE ///
        // Zustandsautomat und Tastenstillstand einfrieren, damit kein Refire/Nachladen aus einem
        // vor dem Spectator-Wechsel gedrueckten Zustand heraus laufen kann.
        if (player != null && player.isSpectator()) {
            for (int i = 0; i < confNo; i++) {
                setPrimary(stack, i, false);
                setSecondary(stack, i, false);
                setTertiary(stack, i, false);
                setReloadKey(stack, i, false);
            }
            setIsAiming(stack, false);
            setReloadCancel(stack, false);
            return;
        }

        for (int i = 0; i < confNo; i++) for (int k = 0; k == 0 || (k < 2 && player != null && ArmorTrenchmaster.isTrenchMaster(player) && getState(stack, i) == GunState.RELOADING); k++) {
            BiConsumer<ItemStack, LambdaContext> orchestra = configs[i].getOrchestra(stack);
            if (orchestra != null) orchestra.accept(stack, ctx[i]);

            setAnimTimer(stack, i, getAnimTimer(stack, i) + 1);

            /// STTATE MACHINE ///
            int timer = getTimer(stack, i);
            if (timer > 0) setTimer(stack, i, timer - 1);
            if (timer <= 1) {
                BiConsumer<ItemStack, LambdaContext> decider = configs[i].getDecider(stack);
                if (decider == XFactory556mm.LAMBDA_STG77_DECIDER
                        && ExternalGunCommonBridge.get().shouldUseStandardAutoDecider(stack)) {
                    decider = GunStateDecider.LAMBDA_STANDARD_DECIDER;
                }
                decider.accept(stack, ctx[i]);
            }
        }

        ExternalGunCommonBridge.get().onPostInventoryTick(this, stack, world, entity, slot, true);
    }

    /** Waffen schwingen nicht und bauen keine Bloecke ab (Original: MouseEvent wird fuer Waffen abgefangen). */
    @Override
    public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        return false;
    }

    //? if forge {
    @Override
    public boolean onEntitySwing(ItemStack stack, LivingEntity entity) {
        return true;
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || oldStack.getItem() != newStack.getItem();
    }

    @Override
@SuppressWarnings("removal")
    public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new net.minecraftforge.client.extensions.common.IClientItemExtensions() {
            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                // Externe Renderer-Bridge (TACZ): dynamisch pro Abruf, damit eine spaete Registrierung greift
                return com.hbm_m.client.render.weapon.bridge.ExternalGunRenderBridge.get()
                        .resolveCustomRenderer(com.hbm_m.client.weapon.GunItemRenderer.INSTANCE);
            }

            /** Original ModEventHandlerRenderer: Waffen halten den Arm wie beim Bogen ({@code aimedBow}). */
            @Override
            public net.minecraft.client.model.HumanoidModel.ArmPose getArmPose(LivingEntity entity, net.minecraft.world.InteractionHand hand, ItemStack stack) {
                // Externe Bridge uebernimmt die 3rd-Person-Arme (TACZ playerAnimator) - nicht BOW_AND_ARROW dazwischenfunken
                if (com.hbm_m.client.render.weapon.bridge.ExternalGunRenderBridge.get().isHandled(stack)) {
                    return net.minecraft.client.model.HumanoidModel.ArmPose.EMPTY;
                }
                com.hbm_m.client.weapon.ItemRenderWeaponBase renderer = com.hbm_m.client.weapon.GunItemRenderer.get(stack);
                if (renderer != null && renderer.isAkimbo(entity)) {
                    return net.minecraft.client.model.HumanoidModel.ArmPose.ITEM;
                }
                if (hand == net.minecraft.world.InteractionHand.MAIN_HAND && !entity.getOffhandItem().isEmpty()) {
                    return net.minecraft.client.model.HumanoidModel.ArmPose.ITEM;
                }
                return net.minecraft.client.model.HumanoidModel.ArmPose.BOW_AND_ARROW;
            }
        });
    }
    //?} elif neoforge {
    /*@Override
    public boolean onEntitySwing(ItemStack stack, LivingEntity entity, net.minecraft.world.InteractionHand hand) {
        return true;
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || oldStack.getItem() != newStack.getItem();
    }

    @Override
@SuppressWarnings("removal")
    public void initializeClient(java.util.function.Consumer<net.neoforged.neoforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                // Externe Renderer-Bridge (TACZ): dynamisch pro Abruf, damit eine spaete Registrierung greift
                return com.hbm_m.client.render.weapon.bridge.ExternalGunRenderBridge.get()
                        .resolveCustomRenderer(com.hbm_m.client.weapon.GunItemRenderer.INSTANCE);
            }

            /^* Original ModEventHandlerRenderer: Waffen halten den Arm wie beim Bogen ({@code aimedBow}). ^/
            @Override
            public net.minecraft.client.model.HumanoidModel.ArmPose getArmPose(LivingEntity entity, net.minecraft.world.InteractionHand hand, ItemStack stack) {
                // Externe Bridge uebernimmt die 3rd-Person-Arme (TACZ playerAnimator) - nicht BOW_AND_ARROW dazwischenfunken
                if (com.hbm_m.client.render.weapon.bridge.ExternalGunRenderBridge.get().isHandled(stack)) {
                    return net.minecraft.client.model.HumanoidModel.ArmPose.EMPTY;
                }
                com.hbm_m.client.weapon.ItemRenderWeaponBase renderer = com.hbm_m.client.weapon.GunItemRenderer.get(stack);
                if (renderer != null && renderer.isAkimbo(entity)) {
                    return net.minecraft.client.model.HumanoidModel.ArmPose.ITEM;
                }
                if (hand == net.minecraft.world.InteractionHand.MAIN_HAND && !entity.getOffhandItem().isEmpty()) {
                    return net.minecraft.client.model.HumanoidModel.ArmPose.ITEM;
                }
                return net.minecraft.client.model.HumanoidModel.ArmPose.BOW_AND_ARROW;
            }
        });
    }
    *///?}

    // GUN DRAWN //
    public static boolean getIsDrawn(ItemStack stack) { return getValueBool(stack, KEY_DRAWN); }
    public static void setIsDrawn(ItemStack stack, boolean value) { setValueBool(stack, KEY_DRAWN, value); }
    // GUN STATE TIMER //
    public static int getTimer(ItemStack stack, int index) { return getValueInt(stack, KEY_TIMER + index); }
    public static void setTimer(ItemStack stack, int index, int value) { setValueInt(stack, KEY_TIMER + index, value); }
    // GUN STATE //
    public static GunState getState(ItemStack stack, int index) { int i = getValueByte(stack, KEY_STATE + index); return i >= 0 && i < GunState.values().length ? GunState.values()[i] : GunState.DRAWING; }
    public static void setState(ItemStack stack, int index, GunState value) { setValueByte(stack, KEY_STATE + index, (byte) value.ordinal()); }
    // GUN MODE //
    public static int getMode(ItemStack stack, int index) { return getValueInt(stack, KEY_MODE + index); }
    public static void setMode(ItemStack stack, int index, int value) { setValueInt(stack, KEY_MODE + index, value); }
    // GUN AIMING //
    public static boolean getIsAiming(ItemStack stack) { return getValueBool(stack, KEY_AIMING); }
    public static void setIsAiming(ItemStack stack, boolean value) { setValueBool(stack, KEY_AIMING, value); }
    // GUN WEAR //
    public static float getWear(ItemStack stack, int index) { return getValueFloat(stack, KEY_WEAR + index); }
    public static void setWear(ItemStack stack, int index, float value) { setValueFloat(stack, KEY_WEAR + index, value); }
    // LOCKON //
    public static int getLockonTarget(ItemStack stack) { return getValueInt(stack, KEY_LOCKONTARGET); }
    public static void setLockonTarget(ItemStack stack, int value) { setValueInt(stack, KEY_LOCKONTARGET, value); }
    public static boolean getIsLockedOn(ItemStack stack) { return getValueBool(stack, KEY_LOCKEDON); }
    public static void setIsLockedOn(ItemStack stack, boolean value) { setValueBool(stack, KEY_LOCKEDON, value); }
    // ANIM TRACKING //
    public static GunAnimation getLastAnim(ItemStack stack, int index) { int i = getValueInt(stack, KEY_LASTANIM + index); return i >= 0 && i < GunAnimation.values().length ? GunAnimation.values()[i] : GunAnimation.RELOAD; }
    public static void setLastAnim(ItemStack stack, int index, GunAnimation value) { setValueInt(stack, KEY_LASTANIM + index, value.ordinal()); }
    public static int getAnimTimer(ItemStack stack, int index) { return getValueInt(stack, KEY_ANIMTIMER + index); }
    public static void setAnimTimer(ItemStack stack, int index, int value) { setValueInt(stack, KEY_ANIMTIMER + index, value); }

    // BUTTON STATES //
    public static boolean getPrimary(ItemStack stack, int index) { return getValueBool(stack, KEY_PRIMARY + index); }
    public static void setPrimary(ItemStack stack, int index, boolean value) { setValueBool(stack, KEY_PRIMARY + index, value); }
    public static boolean getSecondary(ItemStack stack, int index) { return getValueBool(stack, KEY_SECONDARY + index); }
    public static void setSecondary(ItemStack stack, int index, boolean value) { setValueBool(stack, KEY_SECONDARY + index, value); }
    public static boolean getTertiary(ItemStack stack, int index) { return getValueBool(stack, KEY_TERTIARY + index); }
    public static void setTertiary(ItemStack stack, int index, boolean value) { setValueBool(stack, KEY_TERTIARY + index, value); }
    public static boolean getReloadKey(ItemStack stack, int index) { return getValueBool(stack, KEY_RELOAD + index); }
    public static void setReloadKey(ItemStack stack, int index, boolean value) { setValueBool(stack, KEY_RELOAD + index, value); }
    // RELOAD CANCEL //
    public static boolean getReloadCancel(ItemStack stack) { return getValueBool(stack, KEY_CANCELRELOAD); }
    public static void setReloadCancel(ItemStack stack, boolean value) { setValueBool(stack, KEY_CANCELRELOAD, value); }
    // EQUIPPED //
    public static boolean getIsEquipped(ItemStack stack) { return getValueBool(stack, KEY_EQUIPPED); }
    public static void setIsEquipped(ItemStack stack, boolean value) { setValueBool(stack, KEY_EQUIPPED, value); }

    /// UTIL ///
    public static int getValueInt(ItemStack stack, String name) { if (StackNbt.has(stack)) return StackNbt.read(stack).getInt(name); return 0; }
    public static void setValueInt(ItemStack stack, String name, int value) {
        net.minecraft.nbt.CompoundTag existing = StackNbt.read(stack);
        if (existing != null && existing.contains(name) && existing.getInt(name) == value) return;
        StackNbt.orCreate(stack).putInt(name, value);
    }

    public static float getValueFloat(ItemStack stack, String name) { if (StackNbt.has(stack)) return StackNbt.read(stack).getFloat(name); return 0; }
    public static void setValueFloat(ItemStack stack, String name, float value) {
        net.minecraft.nbt.CompoundTag existing = StackNbt.read(stack);
        if (existing != null && existing.contains(name) && existing.getFloat(name) == value) return;
        StackNbt.orCreate(stack).putFloat(name, value);
    }

    public static byte getValueByte(ItemStack stack, String name) { if (StackNbt.has(stack)) return StackNbt.read(stack).getByte(name); return 0; }
    public static void setValueByte(ItemStack stack, String name, byte value) {
        net.minecraft.nbt.CompoundTag existing = StackNbt.read(stack);
        if (existing != null && existing.contains(name) && existing.getByte(name) == value) return;
        StackNbt.orCreate(stack).putByte(name, value);
    }

    public static boolean getValueBool(ItemStack stack, String name) { if (StackNbt.has(stack)) return StackNbt.read(stack).getBoolean(name); return false; }
    public static void setValueBool(ItemStack stack, String name, boolean value) {
        net.minecraft.nbt.CompoundTag existing = StackNbt.read(stack);
        if (existing != null && existing.contains(name) && existing.getBoolean(name) == value) return;
        StackNbt.orCreate(stack).putBoolean(name, value);
    }

    /** Wrapper for extra context used in most Consumer lambdas which are part of the guncfg */
    public static class LambdaContext {
        public final GunConfig config;
        public final LivingEntity entity;
        @Nullable
        public final Container inventory;
        public final int configIndex;

        public LambdaContext(GunConfig config, LivingEntity player, @Nullable Container inventory, int configIndex) {
            this.config = config;
            this.entity = player;
            this.inventory = inventory;
            this.configIndex = configIndex;
        }

        @Nullable
        public Player getPlayer() {
            if (!(entity instanceof Player)) return null;
            return (Player) entity;
        }
    }

    public static class SmokeNode {

        public double forward = 0D;
        public double side = 0D;
        public double lift = 0D;
        public double alpha;
        public double width = 1D;

        public SmokeNode(double alpha) { this.alpha = alpha; }
    }
}
