package com.hbm_m.api.block;

/** 1:1 {@code IPileNeutronReceiver}: Chicago Pile MK1 blocks that count neutrons. */
public interface IPileNeutronReceiver {

    void receiveNeutrons(int n);
}
