package com.hbm_m.api.foundry;

import com.hbm_m.api.network.NodeNet;

import net.minecraft.world.level.block.entity.BlockEntity;

/** 1:1 {@code FoundryNetwork}: pure connection network of casting channels; channels handle distribution themselves. */
public class FoundryNetwork extends NodeNet<BlockEntity, BlockEntity, FoundryNode> {

    @Override
    public void update() { }
}
