// SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
// SPDX-FileCopyrightText: Contributors to Hbm's Nuclear Tech Mod
// SPDX-License-Identifier: LGPL-3.0-only
//
// Ported from NTM Next (RadiationSystemNT: RAD_RESISTANT_STATES, markRadResistant,
// resistantStateVersion), commit 3f9a261a.
//
// Port deviation: in the original, shielding blocks are registered in ModBlocks via
// afterRegistration(markRadResistant). In the port, the list comes from
// data/<ns>/ntm_radiation/resistant/*.json (NtmRadiationDataLoader), keeping block registration
// untouched and allowing datapacks to extend it.

package com.hbm_m.radiation.ntmnext;

import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.function.Predicate;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Shielding ("rad-resistant") BlockStates. They partition a section into separate air pockets;
 * radiation only diffuses across shared pocket faces.
 *
 * <p>Extension point (Stage 2): instead of binary "sealed/open", half-value layers
 * per material and radiation type can later be stored here.
 */
public final class RadiationShielding {

    static final ReferenceOpenHashSet<BlockState> RAD_RESISTANT_STATES =
            new ReferenceOpenHashSet<>(64);

    static volatile int resistantStateVersion;

    private RadiationShielding() {}

    public static void markRadResistant(Block block) {
        boolean changed = false;
        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            changed |= RAD_RESISTANT_STATES.add(state);
        }
        if (changed) resistantStateVersion++;
    }

    public static void markRadResistant(Block block, Predicate<BlockState> filter) {
        boolean changed = false;
        for (BlockState s : block.getStateDefinition().getPossibleStates()) {
            if (filter.test(s)) changed |= RAD_RESISTANT_STATES.add(s);
        }
        if (changed) resistantStateVersion++;
    }

    public static boolean isResistant(BlockState state) {
        return RAD_RESISTANT_STATES.contains(state);
    }

    static void clear() {
        RAD_RESISTANT_STATES.clear();
        resistantStateVersion++;
    }
}
