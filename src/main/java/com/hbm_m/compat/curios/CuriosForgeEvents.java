//? if forge {
package com.hbm_m.compat.curios;

import com.hbm_m.main.MainRegistry;
import com.hbm_m.item.gasmask.IGasMask;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import top.theillusivec4.curios.api.CuriosApi;

/**
 * [Forge 1.20.1] Навешивает ICurio-обёртку на наши противогазы,
 * чтобы их можно было носить в слоте лица Curios.
 *
 * ВАЖНО: БЕЗ @Mod.EventBusSubscriber — AutomaticEventSubscriber делает
 * Class.forName на construction мода, и класс грузится (вместе с ICurio)
 * даже без установленного Curios → NoClassDefFoundError. Регистрируем
 * вручную из {@link CuriosCompat#init()} только при наличии Curios.
 */
public final class CuriosForgeEvents {

    /** Вызывать только после проверки CuriosCompat.isLoaded(). */
    public static void init() {
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(CuriosForgeEvents.class);
    }


    private static final ResourceLocation KEY = ResourceLocation.fromNamespaceAndPath(MainRegistry.MOD_ID, "gas_mask_curio");

    @SubscribeEvent
    public static void onAttachCapabilities(AttachCapabilitiesEvent<ItemStack> event) {
        if (!CuriosCompat.isLoaded()) {
            return;
        }
        ItemStack stack = event.getObject();
        var item = stack.getItem();
        if (item != com.hbm_m.item.ModItems.GAS_MASK.get()
                && item != com.hbm_m.item.ModItems.GAS_MASK_M65.get()
                && item != com.hbm_m.item.ModItems.GAS_MASK_MONO.get()
                && item != com.hbm_m.item.ModItems.GAS_MASK_OLDE.get()
                && item != com.hbm_m.item.ModItems.ATTACHMENT_MASK.get()
                && item != com.hbm_m.item.ModItems.ATTACHMENT_MASK_MONO.get()) {
            return;
        }
        event.addCapability(KEY, CuriosApi.createCurioProvider(new GasMaskCurio(stack)));
    }

    private CuriosForgeEvents() {
    }
}
//?}
