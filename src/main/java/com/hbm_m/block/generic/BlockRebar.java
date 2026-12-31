package com.hbm_m.block.generic;

import javax.annotation.Nullable;

import com.hbm_m.api.network.GenNode;
import com.hbm_m.api.network.INetworkProvider;
import com.hbm_m.api.network.NodeDirPos;
import com.hbm_m.api.rebar.RebarNetwork;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.RebarBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1:1 {@code com.hbm.blocks.generic.BlockRebar} ({@code rebar}): rebar cage filled with liquid concrete
 * via pipes. Rebar blocks form their own network ({@link RebarNetwork}); concrete always fills
 * the lowest layer first, and at 1000 the block turns into the concrete variant chosen on placement (otherwise
 * {@code concrete_rebar}). The bar geometry is provided as a block model ({@code rebar} or {@code rebar_simple}
 * for {@code ClientConfig.RENDER_REBAR_SIMPLE}); the concrete level is rendered by {@code RebarRenderer}.
 */
public class BlockRebar extends BaseEntityBlock {

    public BlockRebar(Properties properties) {
        super(properties);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RebarBlockEntity(pos, state);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.REBAR_BE.get(), RebarBlockEntity::tick);
    }

    @Override
    public void neighborChanged(BlockState state, Level world, BlockPos pos, Block block, BlockPos fromPos, boolean moving) {
        super.neighborChanged(state, world, pos, block, fromPos, moving);
        BlockEntity tile = world.getBlockEntity(pos);
        if (!(tile instanceof RebarBlockEntity rebar)) return;

        rebar.hasConnection = false;

        for (Direction dir : Direction.values()) {
            BlockEntity neighbor = world.getBlockEntity(pos.relative(dir));
            if (neighbor instanceof com.hbm_m.blockentity.machines.FluidDuctBlockEntity) {
                rebar.hasConnection = true;
                return;
            }
        }
    }

    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<BlockRebar> CODEC = simpleCodec(BlockRebar::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }
    *///?}

    public static class RebarNode extends GenNode<RebarNetwork> {

        public RebarNode(INetworkProvider<RebarNetwork> provider, BlockPos... positions) {
            super(provider, positions);
        }

        @Override
        public RebarNode setConnections(NodeDirPos... connections) {
            super.setConnections(connections);
            return this;
        }
    }
}
