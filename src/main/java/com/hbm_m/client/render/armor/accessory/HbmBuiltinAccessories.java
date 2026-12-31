package com.hbm_m.client.render.armor.accessory;

import com.hbm_m.client.render.armor.ArmorAccessoryRegistry;
import com.hbm_m.client.render.armor.ArmorRenderSpec.Bone;
import com.hbm_m.client.render.armor.ModularJetpackRenderer;
import com.hbm_m.item.ModItems;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.util.ShadyUtil;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * Registers HBM-Modernized's built-in 3D armor accessories, installed chestplate mods,
 * player-specific back accessories, and developer/contributor cape provider.
 */
public final class HbmBuiltinAccessories {

    private HbmBuiltinAccessories() {}

    private static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath(MainRegistry.MOD_ID, path);
    }

    public static void register() {
        // Head accessories
        ArmorAccessoryRegistry.registerWorn(EquipmentSlot.HEAD, ModItems.GOGGLES.get(), CuboidAccessoryRenderer.GOGGLES);
        ArmorAccessoryRegistry.registerWorn(EquipmentSlot.HEAD, ModItems.ASHGLASSES.get(),
                new ObjAccessoryRenderer(Bone.HEAD, rl("models/armor/goggles.obj"), null, rl("textures/armor/goggles.png")));
        ArmorAccessoryRegistry.registerWorn(EquipmentSlot.HEAD, ModItems.HAT.get(),
                new ObjAccessoryRenderer(Bone.HEAD, rl("models/armor/hat.obj"), null, rl("textures/armor/hat.png")));
        ArmorAccessoryRegistry.registerWorn(EquipmentSlot.HEAD, ModItems.NO9.get(), No9HelmetRenderer.INSTANCE);

        // Worn cloaks (explicit texture ResourceLocations, matching ArmorModel)
        ArmorAccessoryRegistry.registerWorn(EquipmentSlot.CHEST, ModItems.CAPE_RADIATION.get(),
                new CloakAccessoryRenderer(rl("textures/models/capes/caperadiation.png")));
        ArmorAccessoryRegistry.registerWorn(EquipmentSlot.CHEST, ModItems.CAPE_GASMASK.get(),
                new CloakAccessoryRenderer(rl("textures/models/capes/capegasmask.png")));
        ArmorAccessoryRegistry.registerWorn(EquipmentSlot.CHEST, ModItems.CAPE_SCHRABIDIUM.get(),
                new CloakAccessoryRenderer(rl("textures/models/capes/capeschrabidium.png")));
        ArmorAccessoryRegistry.registerWorn(EquipmentSlot.CHEST, ModItems.CAPE_HIDDEN.get(),
                new CloakAccessoryRenderer(rl("textures/models/capes/capehidden.png")));

        // Jetpacks & wings (worn standalone on CHEST and installed as armor mods)
        WingsAccessoryRenderer wingsMurk = new WingsAccessoryRenderer(false, rl("textures/armor/wings_murk.png"));
        WingsAccessoryRenderer wingsLimp = new WingsAccessoryRenderer(true, rl("textures/armor/wings_murk.png"));

        ArmorAccessoryRegistry.registerWornAndMod(EquipmentSlot.CHEST, ModItems.JETPACK_MODULAR.get(), ModularJetpackRenderer.INSTANCE);
        ArmorAccessoryRegistry.registerWornAndMod(EquipmentSlot.CHEST, ModItems.WINGS_MURK.get(), wingsMurk);
        ArmorAccessoryRegistry.registerWornAndMod(EquipmentSlot.CHEST, ModItems.WINGS_LIMP.get(), wingsLimp);
        ArmorAccessoryRegistry.registerWornAndMod(EquipmentSlot.CHEST, ModItems.JETPACK_BOOST.get(),
                CuboidAccessoryRenderer.jetpack(rl("textures/models/jetpack.png")));
        ArmorAccessoryRegistry.registerWornAndMod(EquipmentSlot.CHEST, ModItems.JETPACK_BREAK.get(),
                CuboidAccessoryRenderer.jetpack(rl("textures/models/jetpackblue.png")));
        ArmorAccessoryRegistry.registerWornAndMod(EquipmentSlot.CHEST, ModItems.JETPACK_FLY.get(),
                CuboidAccessoryRenderer.jetpack(rl("textures/models/jetpackred.png")));
        ArmorAccessoryRegistry.registerWornAndMod(EquipmentSlot.CHEST, ModItems.JETPACK_VECTOR.get(),
                CuboidAccessoryRenderer.jetpack(rl("textures/models/jetpackgreen.png")));

        // Installed armor mods
        ArmorAccessoryRegistry.registerArmorMod(ModItems.BACK_TESLA.get(),
                new ObjAccessoryRenderer(Bone.BODY, rl("models/armor/mod_tesla.obj"), null, rl("textures/armor/mod_tesla.png")));

        // Player-specific back accessories (original ModEventHandlerClient.onRenderArmorEvent)
        ArmorAccessoryRegistry.registerPlayerSpecial(ShadyUtil.HB_MINECRAFT_UUID, "HbMinecraft",
                new WingsAccessoryRenderer(false, rl("textures/armor/wings_bob.png")));
        ArmorAccessoryRegistry.registerPlayerSpecial(ShadyUtil.THE_NCR_UUID, "the_NCR",
                new WingsAccessoryRenderer(false, rl("textures/armor/wings_black.png")));
        ArmorAccessoryRegistry.registerPlayerSpecial(ShadyUtil.BARNABY99_X_UUID, "pheo7",
                PheoAxePackRenderer.INSTANCE);
        ArmorAccessoryRegistry.registerPlayerSpecial(ShadyUtil.LE_PEEPER_SAUVAGE_UUID, "LePeeperSauvage",
                new ObjAccessoryRenderer(Bone.BODY, rl("models/armor/tail_peep.obj"), "FaggyAssFuckingTailThing", rl("textures/armor/tail_peep.png")));

        // Developer & contributor capes (original RenderAccessoryUtility.getCloakFromPlayer)
        ArmorAccessoryRegistry.registerPlayerCapeProvider(HbmPlayerCapes.INSTANCE);
    }
}
