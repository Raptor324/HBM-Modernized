package com.hbm_m.api.fusion;

import com.hbm_m.api.network.GenNode;
import com.hbm_m.api.network.NodeNet;

import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 1:1 port of {@code com.hbm.uninos.networkproviders.PlasmaNetwork} (1.7.10).
 * Pure transport network without its own tick logic - the torus distributes power itself
 * via {@link IFusionPowerReceiver}.
 */
public class PlasmaNetwork extends NodeNet<BlockEntity, BlockEntity, GenNode<PlasmaNetwork>> {

    @Override
    public void update() { }
}
