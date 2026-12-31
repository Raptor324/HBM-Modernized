package com.hbm_m.blockentity;

/**
 * Original: the {@code muffled} field from {@code TileEntityLoadedBase}, set by {@code ItemMuffler}.
 * In the port, block entities have different base classes, hence as an interface.
 */
public interface IMuffleable {

    boolean isMuffled();

    void setMuffled(boolean muffled);
}
