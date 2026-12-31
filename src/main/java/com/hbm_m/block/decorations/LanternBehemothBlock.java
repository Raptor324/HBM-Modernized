package com.hbm_m.block.decorations;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.api.block.IToolable;
import com.hbm_m.api.tile.IRepairable;
import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.machines.DummyableMachineBlock;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.decorations.LanternBehemothBlockEntity;
import com.hbm_m.extprop.HbmPlayerProps;
import com.hbm_m.multiblock.DummyableStructureBuilder;
import com.hbm_m.multiblock.MultiblockStructureHelper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1:1 {@code BlockLanternBehemoth}: Dummyable {@code {4,0,0,0,0,0}}, offset 0, drops nothing. Repairing with
 * a blowtorch raises the player's reputation (up to 25); the look-at overlay shows the repair materials.
 */
public class LanternBehemothBlock extends DummyableMachineBlock implements IToolable, com.hbm_m.interfaces.ILookOverlay {

    public LanternBehemothBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MultiblockStructureHelper defineStructure() {
        return DummyableStructureBuilder.create()
                .box(4, 0, 0, 0, 0, 0)
                .placementOffset(0)
                .build(() -> ModBlocks.UNIVERSAL_MACHINE_PART.get().defaultBlockState());
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LanternBehemothBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.LANTERN_BEHEMOTH_BE.get(), LanternBehemothBlockEntity::tick);
    }

    @Override
    public boolean onScrew(Level world, Player player, BlockPos pos, Direction side, float fX, float fY, float fZ, InteractionHand hand, ToolType tool) {

        if (tool != ToolType.TORCH) return false;
        boolean didRepair = IRepairable.tryRepairMultiblock(world, pos, player);

        if (didRepair && !world.isClientSide) {
            HbmPlayerProps data = HbmPlayerProps.get(player);
            if (data.reputation < 25) {
                data.reputation++;
                data.save();
            }
        }

        return didRepair;
    }

    /** Original {@code TileEntityLanternBehemoth.invalidate}: breaking it costs all nearby players one reputation point (down to -25). */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock()) && !level.isClientSide()
                && !com.hbm_m.multiblock.ContraptionAssemblyGuard.isMoving()) {
            int xCoord = pos.getX(), yCoord = pos.getY(), zCoord = pos.getZ();
            java.util.List<Player> players = level.getEntitiesOfClass(Player.class,
                    new net.minecraft.world.phys.AABB(xCoord - 50, yCoord - 50, zCoord - 50, xCoord + 51, yCoord + 51, zCoord + 51));
            for (Player player : players) {
                HbmPlayerProps props = HbmPlayerProps.get(player);
                if (props.reputation > -25) {
                    props.reputation--;
                    props.save();
                }
            }
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    public void printHook(com.hbm_m.interfaces.LookOverlaySink g, Level world, BlockPos pos) {
        IRepairable.addGenericOverlay(g, world, pos, Component.translatable(getDescriptionId()));
    }

    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<LanternBehemothBlock> CODEC = simpleCodec(LanternBehemothBlock::new);
    @Override protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() { return CODEC; }
    *///?}
}
