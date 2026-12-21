package com.hbm_m.client.model.variant;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hbm_m.main.MainRegistry;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
/**
 * Client-side registry of door models and skins.
 * Loads per-door configuration from JSON files on resource reload.
 * 
 * @author HBM-M Team
 */
@OnlyIn(Dist.CLIENT)
public class DoorModelRegistry implements ResourceManagerReloadListener {
    
    private static final DoorModelRegistry INSTANCE = new DoorModelRegistry();
    
    // Config files live next to the door models, e.g. models/block/doors/large_vehicle_door_config.json
    private static final String CONFIG_PATH = "models/block/doors/";
    private static final String CONFIG_SUFFIX = "_config.json";
    
    // Registered door configurations: doorId -> DoorConfig
    private final Map<String, DoorConfig> doorConfigs = new LinkedHashMap<>();
    
    // Programmatic default selections: doorId -> DoorModelSelection
    private final Map<String, DoorModelSelection> defaultSelections = new LinkedHashMap<>();
    
    private boolean initialized = false;
    
    private DoorModelRegistry() {}
    
    public static DoorModelRegistry getInstance() {
        return INSTANCE;
    }
    
    // ==================== Registration ====================
    
    /**
     * Registers a door configuration.
     */
    public void register(String doorId, DoorConfig config) {
        doorConfigs.put(doorId, config);
        MainRegistry.LOGGER.info("Registered door config: {} with {} skins", 
            doorId, config.getSkins().size());
    }
    
    /**
     * Sets the default model selection for a door.
     */
    public void setDefaultSelection(String doorId, DoorModelSelection selection) {
        defaultSelections.put(doorId, selection);
    }
    
    /**
     * Registers a door with a minimal configuration.
     */
    public void registerSimple(String doorId, 
                               ResourceLocation legacyModel,
                               ResourceLocation modernModel,
                               List<DoorSkin> modernSkins) {
        DoorConfig config = new DoorConfig(doorId, legacyModel, modernModel, modernSkins);
        register(doorId, config);
    }
    
    // ==================== Lookup ====================
    
    /**
     * Returns {@code true} if {@code doorId} is registered.
     */
    public boolean isRegistered(String doorId) {
        return doorConfigs.containsKey(doorId);
    }
    
    /**
     * Returns the configuration for {@code doorId}, or {@code null} if absent.
     */
    public DoorConfig getConfig(String doorId) {
        return doorConfigs.get(doorId);
    }
    
    /**
     * Returns the model path for the given door type.
     */
    public ResourceLocation getModelPath(String doorId, DoorModelType type) {
        DoorConfig config = doorConfigs.get(doorId);
        if (config == null) return null;
        
        return type.isLegacy() ? config.getLegacyModel() : config.getModernModel();
    }
    
    /**
     * Returns the model path for a door selection (MODERN skins may override the model path).
     * Skins deserialized from NBT ({@link DoorSkin#of}) have {@code modelPath == null} and are
     * resolved via the registry by {@code skinId}.
     */
    public ResourceLocation getModelPath(String doorId, DoorModelSelection selection) {
        DoorConfig config = doorConfigs.get(doorId);
        if (config == null) return null;
        
        if (selection.getModelType().isLegacy()) {
            return config.getLegacyModel();
        }
        // MODERN: check skin-specific modelPath (may be null when loaded from NBT)
        ResourceLocation skinModel = selection.getSkin().getModelPath();
        if (skinModel != null) {
            return skinModel;
        }
        // Skin loaded from NBT without modelPath: resolve via registry by skinId
        if (!selection.getSkin().isDefault()) {
            DoorSkin resolvedSkin = config.getSkinById(selection.getSkin().getId());
            if (resolvedSkin != null && resolvedSkin.getModelPath() != null) {
                return resolvedSkin.getModelPath();
            }
        }
        return config.getModernModel();
    }
    
    /**
     * Returns the skin list for {@code doorId}.
     */
    public List<DoorSkin> getSkins(String doorId) {
        DoorConfig config = doorConfigs.get(doorId);
        if (config == null) {
            return Collections.singletonList(DoorSkin.DEFAULT);
        }
        return config.getSkins();
    }
    
    /**
     * Returns the skin for {@code skinId}, or {@link DoorSkin#DEFAULT} if missing.
     */
    public DoorSkin getSkin(String doorId, String skinId) {
        if (skinId == null || skinId.isEmpty() || "default".equals(skinId)) {
            return DoorSkin.DEFAULT;
        }
        
        DoorConfig config = doorConfigs.get(doorId);
        if (config == null) {
            return DoorSkin.DEFAULT;
        }
        
        return config.getSkinById(skinId);
    }
    
    /**
     * Returns the default model selection for {@code doorId}.
     * Priority:
     * 1. {@code defaultSelections} (API overrides)
     * 2. JSON config {@code "default"} section
     * 3. {@link DoorModelSelection#DEFAULT} (LEGACY)
     */
    public DoorModelSelection getDefaultSelection(String doorId) {
        DoorModelSelection custom = defaultSelections.get(doorId);
        if (custom != null) {
            return custom;
        }
        
        DoorConfig config = doorConfigs.get(doorId);
        if (config != null && config.getDefaultSelection() != null) {
            return config.getDefaultSelection();
        }
        
        return DoorModelSelection.DEFAULT;
    }
    
    /**
     * Returns all registered door IDs.
     */
    public Set<String> getRegisteredDoorIds() {
        return Collections.unmodifiableSet(doorConfigs.keySet());
    }
    
    // ==================== Resource Reload ====================
    
    @Override
    public void onResourceManagerReload(ResourceManager resourceManager) {
        MainRegistry.LOGGER.info("Reloading door model configurations...");

        // Canonical door part bakes hold sprites from the previous atlas stitch.
        com.hbm_m.client.loader.DoorModelLoader.clearCanonicalCache();
        com.hbm_m.client.render.implementations.MachineDoorRenderer.clearPartSpriteCache();

        // Preserve programmatic default selections across reload
        Map<String, DoorModelSelection> savedDefaults = new LinkedHashMap<>(defaultSelections);
        
        doorConfigs.clear();
        
        // Load configurations from resource packs
        loadAllConfigs(resourceManager);
        
        // Restore programmatic default selections
        defaultSelections.putAll(savedDefaults);
        
        initialized = true;
        MainRegistry.LOGGER.info("Door model registry reloaded. {} door types registered", doorConfigs.size());
    }
    
    private void loadAllConfigs(ResourceManager resourceManager) {
        String[] knownDoorTypes = {
            "large_vehicle_door", "round_airlock_door", "fire_door",
            "sliding_blast_door", "sliding_seal_door", "secure_access_door",
            "qe_sliding_door", "qe_containment_door", "water_door", "silo_hatch", "silo_hatch_large",
            "vault_door", "cargo_door", "blast_door"
        };
        
        for (String namespace : resourceManager.getNamespaces()) {
            for (String doorType : knownDoorTypes) {
                // Config path next to the model: models/block/doors/<doorType>_config.json
                                ResourceLocation configPath = ResourceLocation.fromNamespaceAndPath(
                    namespace, 
                    CONFIG_PATH + doorType + CONFIG_SUFFIX
                );

                
                try {
                    Optional<Resource> resource = resourceManager.getResource(configPath);
                    if (resource.isPresent()) {
                        loadConfigFromResource(resource.get(), configPath);
                    }
                } catch (Exception ignored) {
                    // Config is optional; unregistered doors fall back to LEGACY.
                }
            }
        }
    }
    
    private void loadConfigFromResource(Resource resource, ResourceLocation configPath) {
        try (BufferedReader reader = resource.openAsReader()) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            DoorConfig config = DoorConfig.fromJson(json);
            doorConfigs.put(config.getDoorId(), config);
            MainRegistry.LOGGER.debug("Loaded door config: {} from {}", config.getDoorId(), configPath);
        } catch (IOException e) {
            MainRegistry.LOGGER.error("Failed to load door config: {}", configPath, e);
        }
    }
    
    public boolean isInitialized() {
        return initialized;
    }
    
    public void clearCache() {
        // Hook for clearing caches if needed
    }
    
    // ==================== Door Configuration ====================
    
    /**
     * Configuration for a single door type.
     */
    public static class DoorConfig {
        private final String doorId;
        private final ResourceLocation legacyModel;
        private final ResourceLocation modernModel;
        private final List<DoorSkin> skins;
        private final Map<String, DoorSkin> skinMap;
        private DoorModelSelection defaultSelection;
        
        public DoorConfig(String doorId, 
                         ResourceLocation legacyModel, 
                         ResourceLocation modernModel,
                         List<DoorSkin> skins) {
            this.doorId = doorId;
            this.legacyModel = legacyModel;
            this.modernModel = modernModel;
            this.skins = new ArrayList<>(skins);
            
            // Fast lookup map by skin ID
            this.skinMap = new LinkedHashMap<>();
            for (DoorSkin skin : skins) {
                skinMap.put(skin.getId(), skin);
            }
            
            // Default to LEGACY
            this.defaultSelection = DoorModelSelection.DEFAULT;
        }
        
        public String getDoorId() { return doorId; }
        public ResourceLocation getLegacyModel() { return legacyModel; }
        public ResourceLocation getModernModel() { return modernModel; }
        public List<DoorSkin> getSkins() { return Collections.unmodifiableList(skins); }
        public DoorModelSelection getDefaultSelection() { return defaultSelection; }
        
        public void setDefaultSelection(DoorModelSelection selection) {
            this.defaultSelection = selection;
        }
        
        public DoorSkin getSkinById(String id) {
            return skinMap.getOrDefault(id, DoorSkin.DEFAULT);
        }
        
        /**
         * Parses a {@link DoorConfig} from JSON.
         */
        public static DoorConfig fromJson(JsonObject json) {
            String doorId = json.get("door_id").getAsString();
            
            // Models
            ResourceLocation legacyModel = null;
            if (json.has("legacy_model")) {
                legacyModel = ResourceLocation.tryParse(json.get("legacy_model").getAsString());
            }
            
            ResourceLocation modernModel = null;
            if (json.has("modern_model")) {
                JsonObject modern = json.getAsJsonObject("modern_model");
                if (modern.has("model")) {
                    modernModel = ResourceLocation.tryParse(modern.get("model").getAsString());
                }
            }
            
            // Skins
            List<DoorSkin> skins = new ArrayList<>();
            skins.add(DoorSkin.DEFAULT); // Default skin is always included
            
            if (json.has("modern_model")) {
                JsonObject modern = json.getAsJsonObject("modern_model");
                if (modern.has("skins")) {
                    JsonArray skinsArray = modern.getAsJsonArray("skins");
                    for (JsonElement elem : skinsArray) {
                        DoorSkin skin = DoorSkin.fromJson(elem.getAsJsonObject());
                        if (!skin.isDefault()) {
                            skins.add(skin);
                        }
                    }
                }
            }
            
            DoorConfig config = new DoorConfig(doorId, legacyModel, modernModel, skins);
            
            // Optional default selection from JSON
            if (json.has("default")) {
                JsonObject def = json.getAsJsonObject("default");
                DoorModelType type = DoorModelType.fromId(def.get("type").getAsString());
                String skinId = def.has("skin") ? def.get("skin").getAsString() : "default";
                DoorSkin skin = config.getSkinById(skinId);
                config.setDefaultSelection(new DoorModelSelection(type, skin));
            }
            
            return config;
        }
    }
}
