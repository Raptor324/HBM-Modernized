package com.hbm_m.block.generic;

import com.hbm_m.item.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1:1 {@link com.hbm.blocks.generic.BlockAshes} ({@code ash_digamma}): falling block; on the client, every
 * 25th render tick increments the ash counter {@link #ashes} (capped by protection: ash goggles 25%, sand/light protection
 * 75%, otherwise 95% of 256), which decays by 2 per client tick. The screen ash overlay that would display it is
 * disabled in the original (commented-out event handler) - therefore omitted here as well.
 */
public class BlockAshes extends FallingBlock {

    public static int ashes = 0;

    public BlockAshes(Properties properties) {
        super(properties);
    }

    @Override
    public void animateTick(BlockState state, Level world, BlockPos pos, RandomSource rand) {
        super.animateTick(state, world, pos, rand);

        if (rand.nextInt(25) == 0) {
            Player me = com.hbm_m.client.ClientAccess.player();
            if (me == null) return;
            if (me.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.ASHGLASSES.get())) {
                if (ashes < 256 * 0.25) {
                    ashes++;
                }
            } else if (com.hbm_m.handler.ArmorRegistry.hasProtection(me, 3, com.hbm_m.handler.HazardClass.SAND)
                    || com.hbm_m.handler.ArmorRegistry.hasProtection(me, 3, com.hbm_m.handler.HazardClass.LIGHT)) {
                if (ashes < 256 * 0.75) {
                    ashes++;
                }
            } else {
                if (ashes < 256 * 0.95) {
                    ashes++;
                }
            }
        }
    }

    /** ModEventHandlerClient.onClientTick (START): clamp and decay. */
    public static void clientTick() {
        if (ashes > 256) ashes = 256;
        if (ashes > 0) ashes -= 2;
        if (ashes < 0) ashes = 0;
    }
    //? if >= 1.21.1 {
    /*public static final com.mojang.serialization.MapCodec<BlockAshes> CODEC = simpleCodec(BlockAshes::new);
    @Override protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.FallingBlock> codec() { return CODEC; }
    *///?}
}
