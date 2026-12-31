// SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
// SPDX-License-Identifier: LGPL-3.0-only

package com.hbm_m.client.loader;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.hbm_m.client.model.BatteryPackBakedModel;
import com.hbm_m.lib.RefStrings;

import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
/**
 * Model loader for large battery-pack item models (backport of legacy {@code "hbm:obj"}
 * {@code battery_pack_*.json} definitions). Bakes a single OBJ part ({@code Battery} or
 * {@code Capacitor}) from the battery socket model with a per-tier texture override applied at bake time.
 *
 * <pre>
 * { "loader": "hbm_m:battery_pack_loader",
 *   "model": "hbm_m:models/block/machines/machine_battery_socket.obj",
 *   "part": "Battery",                                  // or "Capacitor"
 *   "texture": "hbm_m:block/machine/battery_redstone",  // block-atlas sprite
 *   "flip_v": true }
 * </pre>
 */
@OnlyIn(Dist.CLIENT)
public class BatteryPackModelLoader extends AbstractObjPartModelLoader<BatteryPackBakedModel> {

    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "battery_pack");

    @Override
    public ObjPartGeometry<BatteryPackBakedModel> read(JsonObject jsonObject, JsonDeserializationContext deserializationContext) {
        String modelStr = GsonHelper.getAsString(jsonObject, "model");
        ResourceLocation model = ResourceLocation.tryParse(modelStr);
        String part = GsonHelper.getAsString(jsonObject, "part", "Battery");
        String texture = GsonHelper.getAsString(jsonObject, "texture");
        boolean flipV = GsonHelper.getAsBoolean(jsonObject, "flip_v", true);
        // Map mode: partName -> {same OBJ group, tier texture override}.
        return new ObjPartGeometry<>(model, Set.of(), flipV, this,
                Map.of(part, new PartSpec(null, ResourceLocation.tryParse(texture))));
    }

    @Override
    protected Set<String> getPartNames(JsonObject jsonObject) {
        return Set.of(GsonHelper.getAsString(jsonObject, "part", "Battery"));
    }

    @Override
    protected BatteryPackBakedModel createBakedModel(HashMap<String, BakedModel> bakedParts,
                                                     ItemTransforms transforms,
                                                     ResourceLocation modelLocation) {
        return new BatteryPackBakedModel(bakedParts, transforms);
    }
}
