package com.hbm_m.platform.legacy.client.render;

import java.lang.reflect.Field;

import com.hbm_m.lib.RefStrings;
import com.hbm_m.main.MainRegistry;

import dev.architectury.core.fluid.ArchitecturyFlowingFluid;
import dev.architectury.core.fluid.ArchitecturyFluidAttributes;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterFluidModelsEvent;
import net.neoforged.neoforge.client.fluid.FluidTintSources;

/**
 * [26.x] Registers a {@link FluidModel} for all Architectury-based fluids (mod and addons via {@code HbmFluidApi}).
 * Architectury 22 no longer evaluates textures and color from its fluid attributes on NeoForge; without a model,
 * 26.x draws the missing texture. The attributes are private in {@link ArchitecturyFlowingFluid}, hence field access.
 */
@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
public final class LegacyFluidModels {

	private LegacyFluidModels() {}

	@SubscribeEvent
	public static void registerFluidModels(RegisterFluidModelsEvent event) {
		Field field;
		try {
			field = ArchitecturyFlowingFluid.class.getDeclaredField("attributes");
			field.setAccessible(true);
		} catch (ReflectiveOperationException | RuntimeException e) {
			MainRegistry.LOGGER.error("[HBM-M] Fluid-Attribute von Architectury nicht lesbar, Fluide ohne Modell", e);
			return;
		}
		for (Fluid fluid : BuiltInRegistries.FLUID) {
			// Source form only: register(..) binds both source and flowing forms together.
			if (!(fluid instanceof ArchitecturyFlowingFluid.Source source)) {
				continue;
			}
			try {
				ArchitecturyFluidAttributes attributes = (ArchitecturyFluidAttributes) field.get(source);
				ResourceLocation still = attributes.getSourceTexture();
				ResourceLocation flowing = attributes.getFlowingTexture();
				if (still == null || flowing == null) {
					continue;
				}
				int color = attributes.getColor() | 0xFF000000;
				event.register(new FluidModel.Unbaked(
						new net.minecraft.client.resources.model.sprite.Material(still),
						new net.minecraft.client.resources.model.sprite.Material(flowing),
						null, FluidTintSources.constant(color)), source.getSource(), source.getFlowing());
			} catch (ReflectiveOperationException | RuntimeException e) {
				MainRegistry.LOGGER.error("[HBM-M] Kein Modell für Fluid {}", BuiltInRegistries.FLUID.getKey(fluid), e);
			}
		}
	}
}
