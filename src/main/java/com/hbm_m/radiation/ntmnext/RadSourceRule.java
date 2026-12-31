// SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
// SPDX-License-Identifier: LGPL-3.0-only
//
// Ported from NTM Next (com.hbm.handler.radiation.RadSourceRule), commit 3f9a261a.
// Original: datapack registry "hbm:rad_source" with Codec. Port: data/<ns>/ntm_radiation/sources/
// *.json in the same format ("targets", optional "state", "rate" with "type" fixed|item_hazard),
// parsed by NtmRadiationDataLoader.

package com.hbm_m.radiation.ntmnext;

import com.hbm_m.hazard.HazardRegistry;
import com.hbm_m.hazard.HazardSystem;
import java.util.List;
import java.util.Optional;
import net.minecraft.advancements.critereon.StatePropertiesPredicate;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Rule "these blocks are constant radiation sources". */
public record RadSourceRule(
        List<Block> targets, Optional<StatePropertiesPredicate> state, Rate rate) {

    public boolean matches(BlockState candidate) {
        return state.map(p -> p.matches(candidate)).orElse(true);
    }

    /** Emission rate of a rule. */
    public sealed interface Rate permits Rate.Fixed, Rate.ItemHazard {

        String typeName();

        double emission(Block block);

        double saturation(Block block);

        /** Fixed rate from the JSON file. */
        record Fixed(double emission, double saturation) implements Rate {

            @Override
            public String typeName() {
                return "fixed";
            }

            @Override
            public double emission(Block block) {
                return emission;
            }

            @Override
            public double saturation(Block block) {
                return saturation;
            }
        }

        /** Rate from the block item's item hazard (RADIATION), as in the original. */
        record ItemHazard() implements Rate {

            @Override
            public String typeName() {
                return "item_hazard";
            }

            @Override
            public double emission(Block block) {
                return rawRads(block) * 0.1F / 20.0D;
            }

            @Override
            public double saturation(Block block) {
                return rawRads(block);
            }

            private static float rawRads(Block block) {
                // Original: HazardSystem.getRawRadsFromBlock(block)
                return HazardSystem.getHazardLevelFromStack(
                        new ItemStack(block.asItem()), HazardRegistry.RADIATION);
            }
        }
    }
}
