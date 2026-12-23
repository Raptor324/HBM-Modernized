package com.hbm_m.platform.legacy.client.model;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;

import com.hbm_m.client.render.machine.MachineRenderRegistry;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.main.MainRegistry;

import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelDebugName;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.geometry.UnbakedGeometry;
import net.minecraft.client.resources.model.sprite.TextureSlots;
import net.minecraft.util.RandomSource;
import net.minecraft.util.context.ContextMap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.ExtendedUnbakedGeometry;

/**
 * [26.x] Geometrie von Maschinen und Türen, die in der Welt der Block-Entity-Renderer zeichnet.
 *
 * <p>Bis 1.21.x lieferten {@code DoorBakedModel} und {@code ConfiguredMultipartBakedModel} für gesetzte Blöcke keine
 * Quads ({@code shouldSkipWorldRendering}). Auf 26.x backt der Lader ganz normale Modelle; ohne diese Klasse steht
 * hinter jeder Tür und Maschine eine starre Kopie im Chunk-Mesh. Item-Modelle werden getrennt gebacken und bleiben.
 */
public record BerDrawnGeometry(UnbakedGeometry geometry, boolean door) implements ExtendedUnbakedGeometry {

    /** Beim laufenden Backen entstandene Geometrie (Identität) → Tür ja/nein; nach dem Backen geleert. */
    private static final Map<QuadCollection, Boolean> BAKED = Collections.synchronizedMap(new IdentityHashMap<>());

    /** Gleiche Loader wie in {@code ClientSetup#onModelRegister}: Türen und Maschinenteile. */
    static UnbakedGeometry wrap(String loader, UnbakedGeometry geometry) {
        boolean door = loader.endsWith(":door");
        return door || loader.endsWith(":machine_parts_loader") ? new BerDrawnGeometry(geometry, door) : geometry;
    }

    @Override
    public QuadCollection bake(TextureSlots slots, ModelBaker baker, ModelState state, ModelDebugName debugName,
                               ContextMap props) {
        QuadCollection quads = geometry.bake(slots, baker, state, debugName, props);
        if (quads != QuadCollection.EMPTY) BAKED.put(quads, door);
        return quads;
    }

    @EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
    public static final class Events {

        private Events() {}

        /** Zuletzt, damit ausgetauschte Blockmodelle schon in der Map stehen und unberührt bleiben. */
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
            int hidden = 0;
            Map<net.minecraft.world.level.block.Block, Boolean> managed = new IdentityHashMap<>();
            for (var entry : event.getBakingResult().blockStateModels().entrySet()) {
                BlockStateModel model = entry.getValue();
                if (!(model instanceof SingleVariant)) continue;
                var parts = new java.util.ArrayList<net.minecraft.client.renderer.block.dispatch.BlockStateModelPart>(1);
                model.collectParts(RandomSource.create(42L), parts);
                if (parts.size() != 1 || !(parts.get(0) instanceof SimpleModelWrapper wrapper)) continue;
                Boolean door = BAKED.get(wrapper.quads());
                if (door == null) continue;
                // Maschinen ohne eigenen Renderer zeichnet weiterhin das Chunk-Mesh.
                if (!door && !managed.computeIfAbsent(entry.getKey().getBlock(), MachineRenderRegistry::isManagedBlock)) continue;
                entry.setValue(new SingleVariant(new SimpleModelWrapper(QuadCollection.EMPTY,
                        wrapper.useAmbientOcclusion(), wrapper.particleMaterial())));
                hidden++;
            }
            BAKED.clear();
            MainRegistry.LOGGER.info("[26.x] {} Blockzustaende zeichnet nur der Block-Entity-Renderer", hidden);
        }
    }
}
