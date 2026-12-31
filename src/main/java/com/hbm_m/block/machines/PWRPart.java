package com.hbm_m.block.machines;

/** Identifier of the PWR parts ({@link PWRPartBlock} and {@link PWRPartBlock.Pillar}). */
public interface PWRPart {

    enum Kind { FUEL, CONTROL, CHANNEL, HEATEX, HEATSINK, NEUTRON_SOURCE, CASING, REFLECTOR, PORT;

        /** Original: {@code isValidCasing}. */
        public boolean isCasing() { return this == CASING || this == REFLECTOR || this == PORT; }
    }

    Kind getKind();
}
