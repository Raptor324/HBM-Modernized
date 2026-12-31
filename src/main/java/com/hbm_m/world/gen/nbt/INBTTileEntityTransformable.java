package com.hbm_m.world.gen.nbt;

import net.minecraft.world.level.LevelAccessor;

/**
 * 1:1 {@code com.hbm.world.gen.nbt.INBTTileEntityTransformable}: block entities that adapt themselves when
 * placed from an .nbt structure (e.g., logic blocks arming themselves). Port: also during
 * world generation (WorldGenLevel), hence {@link LevelAccessor}.
 */
public interface INBTTileEntityTransformable {

    /** Called once the block entity has been placed in an NBT structure. */
    void transformTE(LevelAccessor world, int coordBaseMode);
}
