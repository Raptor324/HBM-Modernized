package com.hbm_m.client.model.variant;

import com.hbm_m.lib.RefStrings;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;

import java.util.Objects;

/**
 * Door model variant selection: model type + skin.
 * Serialized to NBT and synchronized between server and client.
 * 
 * @author HBM-M Team
 */
public class DoorModelSelection {
    
    private final DoorModelType modelType;
    private final DoorSkin skin;
    
    /**
     * Default selection: LEGACY model with default skin.
     */
    public static final DoorModelSelection DEFAULT = new DoorModelSelection(DoorModelType.LEGACY, DoorSkin.DEFAULT);
    
    public DoorModelSelection(DoorModelType modelType, DoorSkin skin) {
        this.modelType = Objects.requireNonNull(modelType, "modelType cannot be null");
        this.skin = Objects.requireNonNull(skin, "skin cannot be null");
    }
    
    // ==================== Factory Methods ====================
    
    /**
     * Creates a LEGACY model selection.
     */
    public static DoorModelSelection legacy() {
        return new DoorModelSelection(DoorModelType.LEGACY, DoorSkin.DEFAULT);
    }
    
    /**
     * Creates a MODERN model selection with the default skin.
     */
    public static DoorModelSelection modern() {
        return new DoorModelSelection(DoorModelType.MODERN, DoorSkin.DEFAULT);
    }
    
    /**
     * Creates a MODERN model selection with the given skin.
     */
    public static DoorModelSelection modern(DoorSkin skin) {
        return new DoorModelSelection(DoorModelType.MODERN, skin);
    }
    
    /**
     * Creates a MODERN model selection by skin ID.
     */
    public static DoorModelSelection modern(String skinId) {
        return new DoorModelSelection(DoorModelType.MODERN, DoorSkin.of(skinId));
    }
    
    // ==================== Getters ====================
    
    public DoorModelType getModelType() {
        return modelType;
    }
    
    public DoorSkin getSkin() {
        return skin;
    }
    
    public boolean isLegacy() {
        return modelType.isLegacy();
    }
    
    public boolean isModern() {
        return modelType.isModern();
    }
    
    // ==================== NBT ====================
    
    /**
     * Saves this selection into {@code tag}.
     */
    public CompoundTag save(CompoundTag tag) {
        tag.putString("modelType", modelType.getId());
        tag.putString("skin", skin.getId());
        return tag;
    }
    
    /**
     * Serializes this selection into a new {@link CompoundTag}.
     */
    public CompoundTag save() {
        return save(new CompoundTag());
    }
    
    /**
     * Loads a selection from NBT without registry resolution.
     */
    public static DoorModelSelection load(CompoundTag tag) {
        if (!tag.contains("modelType")) {
            return DEFAULT;
        }
        
        DoorModelType type = DoorModelType.fromId(tag.getString("modelType"));
        String skinId = tag.getString("skin");
        
        // Load skin by ID (full skin metadata resolved later via registry)
        DoorSkin skin = skinId.isEmpty() || "default".equals(skinId) 
            ? DoorSkin.DEFAULT 
            : DoorSkin.of(skinId);
        
        return new DoorModelSelection(type, skin);
    }
    
    /**
     * Loads a selection from NBT and resolves the skin via {@code registry}.
     */
    public static DoorModelSelection load(CompoundTag tag, DoorModelRegistry registry, String doorId) {
        if (!tag.contains("modelType")) {
            return DEFAULT;
        }
        
        DoorModelType type = DoorModelType.fromId(tag.getString("modelType"));
        String skinId = tag.getString("skin");
        
        // Resolve full skin from registry
        DoorSkin skin = registry.getSkin(doorId, skinId);
        
        return new DoorModelSelection(type, skin);
    }
    
    // ==================== equals/hashCode/toString ====================
    
    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof DoorModelSelection other)) return false;
        return modelType == other.modelType && skin.equals(other.skin);
    }
    
    @Override
    public int hashCode() {
        return Objects.hash(modelType, skin);
    }
    
    @Override
    public String toString() {
        return "DoorModelSelection{" + modelType.getId() + ", skin=" + skin.getId() + "}";
    }
    
    /**
     * Returns the localized display name for this selection:
     * LEGACY: {@code door.model_type.<modid>.legacy};
     * MODERN: {@code door.skin.<modid>.<doorId>.<skinId>}.
     */
    public Component getDisplayName(String doorId) {
        if (modelType.isLegacy()) {
            return Component.translatable("door.model_type." + RefStrings.MODID + ".legacy");
        }
        return skin.getDisplayName(doorId);
    }
}
