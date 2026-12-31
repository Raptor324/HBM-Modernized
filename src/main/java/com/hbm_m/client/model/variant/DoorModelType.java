package com.hbm_m.client.model.variant;

import java.util.Locale;

/**
 * Door model type: LEGACY (single fixed texture) or MODERN (supports skins).
 * 
 * @author HBM-M Team
 */
public enum DoorModelType {
    
    /**
     * Legacy door model with a single fixed texture.
     */
    LEGACY("legacy"),
    
    /**
     * Modern door model supporting selectable textures/skins.
     */
    MODERN("modern");
    
    private final String id;
    
    DoorModelType(String id) {
        this.id = id;
    }
    
    public String getId() {
        return id;
    }
    
    public boolean isLegacy() {
        return this == LEGACY;
    }
    
    public boolean isModern() {
        return this == MODERN;
    }
    
    public static DoorModelType fromId(String id) {
        if (id == null || id.isEmpty()) {
            return LEGACY;
        }
        try {
            return valueOf(id.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return LEGACY;
        }
    }
}
