package com.hbm_m.api.block;

import javax.annotation.Nullable;

import com.hbm_m.entity.item.EntityTNTPrimedBase;

import net.minecraft.world.level.Level;

/** 1:1 {@code api.hbm.block.IFuckingExplode}: what an ignited block does when the fuse expires. */
public interface IFuckingExplode {

    void explodeEntity(Level world, double x, double y, double z, @Nullable EntityTNTPrimedBase entity);
}
