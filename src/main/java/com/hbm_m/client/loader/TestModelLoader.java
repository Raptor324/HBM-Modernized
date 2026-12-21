// package com.hbm_m.client.loader;

// import com.google.gson.JsonElement;
// import com.google.gson.JsonObject;
// import com.hbm_m.client.model.TestBakedModel;
// import net.minecraft.client.renderer.block.model.ItemTransforms;
// import net.minecraft.client.resources.model.BakedModel;
// import net.minecraft.resources.ResourceLocation;

// import java.util.HashMap;
// import java.util.Set;
// import java.util.stream.Collectors;

// /**
//  * Loader for the test OBJ model: no {@code o} objects, only {@code g default} groups.
//  * Single static {@code "default"} part rendered entirely via VBO (BER).
//  */
// public class TestModelLoader extends AbstractObjPartModelLoader<TestBakedModel> {

//     private static final Set<String> DEFAULT_PART_NAMES = Set.of(TestBakedModel.PART_DEFAULT);

//     @Override
//     protected Set<String> getPartNames(JsonObject jsonObject) {
//         if (jsonObject.has("parts")) {
//             return jsonObject.getAsJsonArray("parts")
//                 .asList()
//                 .stream()
//                 .map(JsonElement::getAsString)
//                 .collect(Collectors.toSet());
//         }
//         return DEFAULT_PART_NAMES;
//     }

//     @Override
//     protected TestBakedModel createBakedModel(HashMap<String, BakedModel> bakedParts,
//                                               ItemTransforms transforms,
//                                               ResourceLocation modelLocation) {
//         return new TestBakedModel(bakedParts, transforms, modelLocation);
//     }
// }
