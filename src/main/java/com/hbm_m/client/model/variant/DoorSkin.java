package com.hbm_m.client.model.variant;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.hbm_m.lib.RefStrings;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Texture/model skin definition for MODERN doors.
 * Display name is resolved via translation key {@code door.skin.<modid>.<doorId>.<skinId>}.
 * 
 * @author HBM-M Team
 */
public class DoorSkin {
    
    public static final DoorSkin DEFAULT = new DoorSkin("default", null, null, Collections.emptyMap());
    
    private final String id;
    private final ResourceLocation texturePath; // Base fallback texture (for backwards compatibility)
    private final ResourceLocation modelPath;
    private final Map<String, ResourceLocation> textureMap; // Per-material texture map for composite models
    
    public DoorSkin(String id, ResourceLocation texturePath, ResourceLocation modelPath, Map<String, ResourceLocation> textureMap) {
        this.id = id;
        this.texturePath = texturePath;
        this.modelPath = modelPath;
        this.textureMap = textureMap != null ? textureMap : Collections.emptyMap();
    }
    
    public String getId() {
        return id;
    }
    
    public Component getDisplayName(String doorId) {
        String key = "door.skin." + RefStrings.MODID + "." + doorId + "." + id;
        return Component.translatable(key);
    }
    
    public ResourceLocation getTexturePath() {
        return texturePath;
    }
    
    /**
     * Returns the texture for a specific `.mtl` material name, falling back to
     * {@link #texturePath} if not mapped.
     *
     * @param materialName material name (such as {@code "label"} or {@code "default"})
     * @return mapped texture location or base {@link #texturePath}
     */
    public ResourceLocation getTextureForPart(String materialName) {
        if (textureMap.containsKey(materialName)) {
            return textureMap.get(materialName);
        }
        // Fallback to base texture when no per-material override exists
        return texturePath;
    }
    
    public boolean isDefault() {
        return "default".equals(id);
    }
    
    public ResourceLocation getModelPath() {
        return modelPath;
    }

    public static DoorSkin fromJson(JsonObject json) {
        String id = json.get("id").getAsString();
        
        ResourceLocation texturePath = null;
        if (json.has("texture")) {
            texturePath = ResourceLocation.tryParse(json.get("texture").getAsString());
        }
        
        ResourceLocation modelPath = null;
        if (json.has("model")) {
            modelPath = ResourceLocation.tryParse(json.get("model").getAsString());
        }

        // Parse per-material texture map
        Map<String, ResourceLocation> textureMap = new HashMap<>();
        if (json.has("textures")) {
            JsonObject texturesObj = json.getAsJsonObject("textures");
            for (Map.Entry<String, JsonElement> entry : texturesObj.entrySet()) {
                textureMap.put(entry.getKey(), ResourceLocation.tryParse(entry.getValue().getAsString()));
            }
        }
        
        return new DoorSkin(id, texturePath, modelPath, textureMap);
    }
    
    public static DoorSkin of(String id) {
        return new DoorSkin(id, null, null, Collections.emptyMap());
    }
    
    public static DoorSkin of(String id, String texturePath) {
        return new DoorSkin(id, texturePath != null ? ResourceLocation.tryParse(texturePath) : null, null, Collections.emptyMap());
    }
    
    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof DoorSkin other)) return false;
        return id.equals(other.id);
    }
    
    @Override
    public int hashCode() {
        return id.hashCode();
    }
    
    @Override
    public String toString() {
        return "DoorSkin{" + id + "}";
    }
}
