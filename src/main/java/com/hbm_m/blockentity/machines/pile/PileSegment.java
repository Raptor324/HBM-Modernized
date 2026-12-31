package com.hbm_m.blockentity.machines.pile;

import java.util.ArrayList;
import java.util.List;

/**
 * 1:1 port of {@code TileEntityPileCore.PileSegment}: a vertical slice of the pile, viewed from
 * the front.
 *
 * <p>Splitting into slices keeps the simulation manageable: neutrons move freely within a slice
 * and are attenuated from slice to slice. By construction, all channels in a slice are necessarily
 * of the same type.</p>
 */
public class PileSegment {

    public final List<PileChannel> channels = new ArrayList<>();
    public final PileChannelType segType;

    public PileSegment(PileChannelType segType) {
        this.segType = segType;
    }

    public PileSegment addChan(PileChannel chan) {
        this.channels.add(chan);
        return this;
    }

    /**
     * Original: {@code getNeutronMult} - how much flux this slice lets through.
     *
     * <p>Only control slices attenuate at all. {@code size} is depth minus one because a
     * rod-gap-rod-gap pattern with an even subtraction covers exactly half; therefore, even with
     * rods fully inserted it bottoms out at 0.5 - a pile can never be completely choked off.</p>
     */
    public double getNeutronMult(PileCoreBlockEntity core) {
        if (segType != PileChannelType.CONTROL) return 1D;

        int size = core.getDepth() - 1;
        if (size < 3) return 0D; // piles that small do not exist

        double total = 0D;
        for (PileChannel chan : channels) total += chan.control;

        return Math.max(0D, Math.min(0.5D, total / size));
    }
}
