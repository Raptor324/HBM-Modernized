package com.hbm_m.client.model.variant;

import net.minecraftforge.client.model.data.ModelProperty;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Client-only holder for ModelProperty constants used by door rendering.
 * Kept separate from DoorBlockEntity so the server never loads ModelProperty
 * or other client classes, avoiding NoSuchFieldError on dedicated server.
 */
@OnlyIn(Dist.CLIENT)
public final class DoorModelProperties {

    private DoorModelProperties() {}

    /** Model selection variant transmitted via {@code ModelData}. */
    public static final ModelProperty<DoorModelSelection> MODEL_SELECTION_PROPERTY = new ModelProperty<>();

    /** Door motion state transmitted via {@code ModelData}. */
    public static final ModelProperty<Boolean> DOOR_MOVING_PROPERTY = new ModelProperty<>();

    /** Door open/closed state transmitted via {@code ModelData}. */
    public static final ModelProperty<Boolean> OPEN_PROPERTY = new ModelProperty<>();

    /** {@code true} when the door is open/closed while the BER still renders leaves during overlap. */
    public static final ModelProperty<Boolean> OVERLAP_PROPERTY = new ModelProperty<>();
}