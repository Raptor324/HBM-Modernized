package com.hbm_m.interfaces;

import java.util.UUID;

import org.jetbrains.annotations.Nullable;

/** Machine that remembers who placed it. Set on placement. */
public interface IOwnedMachine {

    void setOwner(UUID owner);

    @Nullable
    UUID getOwner();
}
