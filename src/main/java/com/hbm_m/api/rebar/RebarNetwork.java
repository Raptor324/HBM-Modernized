package com.hbm_m.api.rebar;

import com.hbm_m.api.network.NodeNet;
import com.hbm_m.block.generic.BlockRebar.RebarNode;

import net.minecraft.world.level.block.entity.BlockEntity;

/** 1:1 {@code com.hbm.uninos.networkproviders.RebarNetwork}: pure connection network; distribution is handled by the rebar itself. */
public class RebarNetwork extends NodeNet<BlockEntity, BlockEntity, RebarNode> {

    @Override
    public void update() { }
}
