package com.hbm_m.api.fusion;

import com.hbm_m.api.network.GenNode;
import com.hbm_m.api.network.NodeNet;

import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 1:1 port of {@code com.hbm.uninos.networkproviders.KlystronNetwork} (1.7.10).
 * Pure transport network without its own tick logic - klystrons push their energy
 * directly into the torus registered as receiver.
 */
public class KlystronNetwork extends NodeNet<BlockEntity, BlockEntity, GenNode<KlystronNetwork>> {

    @Override
    public void update() { }
}
