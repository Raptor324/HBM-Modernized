package com.hbm_m.api.fusion;

/**
 * 1:1 port of {@code com.hbm.tileentity.machine.fusion.IFusionPowerReceiver} (1.7.10).
 * Implemented by all devices connected to the fusion torus plasma network.
 */
public interface IFusionPowerReceiver {

    /**
     * true if this device draws the shared plasma output power of the torus,
     * false if it only uses the (unshared) neutron flux.
     */
    boolean receivesFusionPower();

    /**
     * @param fusionPower  output per port, already adjusted for the number of connected consumers
     *                     (i.e. when boilers share the power).
     * @param neutronPower fixed value from the recipe.
     */
    void receiveFusionPower(long fusionPower, double neutronPower, float r, float g, float b);
}
