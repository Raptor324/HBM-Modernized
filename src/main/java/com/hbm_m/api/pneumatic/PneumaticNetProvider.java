package com.hbm_m.api.pneumatic;

import com.hbm_m.api.network.INetworkProvider;

/**
 * 1:1 port of {@code PneumaticNetworkProvider} (1.7.10). There is only one kind of tube network,
 * so a single provider suffices - it also serves as the key in the node space.
 */
public class PneumaticNetProvider implements INetworkProvider<PneumaticNet> {

    public static final PneumaticNetProvider THE_PROVIDER = new PneumaticNetProvider();

    private PneumaticNetProvider() {}

    @Override
    public PneumaticNet createNetwork() {
        return new PneumaticNet();
    }
}
