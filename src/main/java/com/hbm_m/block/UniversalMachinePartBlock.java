package com.hbm_m.block;

import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.block.decorations.DoorBlock;
import com.hbm_m.block.entity.doors.DoorBlockEntity;
import com.hbm_m.block.entity.doors.DoorDecl;
import com.hbm_m.block.entity.doors.DoorDeclRegistry;
import com.hbm_m.block.machines.TransitionSealBlock;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.CargoElevatorBlockEntity;
import com.hbm_m.blockentity.machines.LaunchPadBaseBlockEntity;
import com.hbm_m.blockentity.machines.MachineRadarBlockEntity;
import com.hbm_m.blockentity.machines.TransitionSealBlockEntity;
import com.hbm_m.blockentity.machines.UniversalMachinePartBlockEntity;
import com.hbm_m.interfaces.IDetonatable;
import com.hbm_m.interfaces.IMultiblockController;
import com.hbm_m.interfaces.IMultiblockPart;
import com.hbm_m.multiblock.PartRole;
import com.hbm_m.item.ModItems;
import com.hbm_m.multiblock.MultiblockStructureHelper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class UniversalMachinePartBlock extends BaseEntityBlock
        implements IDetonatable, com.hbm_m.interfaces.ILookOverlay, com.hbm_m.api.block.IToolable,
        com.hbm_m.api.bomb.IBomb, com.hbm_m.block.network.IConveyorBelt {

    /** Original {@code BlockDummyable}: Werkzeuge auf eine Dummy-Zelle wirken auf den Kern. */
    @Override
    public boolean onScrew(Level world, net.minecraft.world.entity.player.Player player, BlockPos pos, net.minecraft.core.Direction side, float fX, float fY, float fZ, net.minecraft.world.InteractionHand hand, ToolType tool) {
        BlockEntity be = world.getBlockEntity(pos);
        if (!(be instanceof IMultiblockPart part)) return false;
        BlockPos controllerPos = part.getControllerPos();
        if (controllerPos == null) return false;
        if (world.getBlockState(controllerPos).getBlock() instanceof com.hbm_m.api.block.IToolable toolable) {
            return toolable.onScrew(world, player, controllerPos, side, fX, fY, fZ, hand, tool);
        }
        return false;
    }

    // ==================== IConveyorBelt Forwarding ====================

    @Override
    public boolean canItemStay(Level level, BlockPos pos, net.minecraft.world.phys.Vec3 itemPos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof IMultiblockPart part && part.getControllerPos() != null) {
            BlockState ctrlState = level.getBlockState(part.getControllerPos());
            if (ctrlState.getBlock() instanceof com.hbm_m.block.network.IConveyorBelt belt) {
                return belt.canItemStay(level, pos, itemPos);
            }
        }
        return false;
    }

    @Override
    public net.minecraft.world.phys.Vec3 getTravelLocation(Level level, BlockPos pos, net.minecraft.world.phys.Vec3 itemPos, double speed) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof IMultiblockPart part && part.getControllerPos() != null) {
            BlockState ctrlState = level.getBlockState(part.getControllerPos());
            if (ctrlState.getBlock() instanceof com.hbm_m.block.network.IConveyorBelt belt) {
                return belt.getTravelLocation(level, pos, itemPos, speed);
            }
        }
        return itemPos;
    }

    @Override
    public net.minecraft.world.phys.Vec3 getClosestSnappingPosition(Level level, BlockPos pos, net.minecraft.world.phys.Vec3 itemPos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof IMultiblockPart part && part.getControllerPos() != null) {
            BlockState ctrlState = level.getBlockState(part.getControllerPos());
            if (ctrlState.getBlock() instanceof com.hbm_m.block.network.IConveyorBelt belt) {
                return belt.getClosestSnappingPosition(level, pos, itemPos);
            }
        }
        return new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, pos.getY() + 0.25, pos.getZ() + 0.5);
    }

    /**
     * Fadenkreuz-Anzeige: Der Spieler schaut fast immer auf eine Dummy-Zelle, nicht auf das Kern-
     * Blockmodell. Deshalb wird die Anzeige an den Controller weitergereicht, wenn der eine hat -
     * das Original macht dasselbe ueber {@code BlockDummyable.findCore}.
     */
    @Override
    public void printHook(net.minecraft.client.gui.GuiGraphics guiGraphics, Level level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof IMultiblockPart part)) return;
        BlockPos controllerPos = part.getControllerPos();
        if (controllerPos == null) return;
        if (level.getBlockState(controllerPos).getBlock() instanceof com.hbm_m.interfaces.ILookOverlay overlay) {
            overlay.printHook(guiGraphics, level, controllerPos);
        }
    }


    @Override
    public boolean onDetonate(Level level, BlockPos partPos, BlockState partState, Player player) {
        if (level.isClientSide) return false;
        BlockEntity be = level.getBlockEntity(partPos);
        if (!(be instanceof IMultiblockPart part)) return false;
        BlockPos controllerPos = part.getControllerPos();
        if (controllerPos == null) return false;
        BlockState controllerState = level.getBlockState(controllerPos);
        Block controllerBlock = controllerState.getBlock();
        if (controllerBlock instanceof IDetonatable detonatable) {
            return detonatable.onDetonate(level, controllerPos, controllerState, player);
        }
        // audit10: Original BlockDummyable - Zuender auf eine Dummy-Zelle zielen auf den Kern (IBomb.explode)
        if (controllerBlock instanceof com.hbm_m.api.bomb.IBomb bomb) {
            return bomb.explode(level, controllerPos).wasSuccessful();
        }
        return false;
    }

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty PASSABLE = BooleanProperty.create("passable");

    // Section palettes are read off-thread, without access to controller block entities.
    // Index zero preserves the default state for non-door parts and older chunks.
    private static final int[] DOOR_RESISTANCES = {0, 30, 60, 450, 600, 1200, 6000};
    private static final net.minecraft.world.level.block.state.properties.IntegerProperty DOOR_RESISTANCE =
            net.minecraft.world.level.block.state.properties.IntegerProperty.create("door_resistance", 0, DOOR_RESISTANCES.length - 1);

    // defaultDestroyTime() belongs to the registered Block singleton, not its state.
    public static BlockState doorPart(Block controller) {
        Block block = switch ((int) controller.defaultDestroyTime()) {
            case 5 -> ModBlocks.DOOR_PART_5.get();
            case 10 -> ModBlocks.DOOR_PART_10.get();
            case 20 -> ModBlocks.DOOR_PART_20.get();
            default -> ModBlocks.UNIVERSAL_MACHINE_PART.get();
        };
        return withDoorResistance(block.defaultBlockState(), controller);
    }

    public static BlockState withDoorResistance(BlockState part, Block controller) {
        if (!part.hasProperty(DOOR_RESISTANCE)) return part;
        if (controller instanceof DoorBlock || controller instanceof TransitionSealBlock) {
            float resistance = controller instanceof com.hbm_m.block.decorations.BlastDoorBlock
                    ? 6000F : controller.getExplosionResistance();
            for (int i = 1; i < DOOR_RESISTANCES.length; i++) {
                if (DOOR_RESISTANCES[i] == resistance) return part.setValue(DOOR_RESISTANCE, i);
            }
        }
        return part.setValue(DOOR_RESISTANCE, 0);
    }

    public static float snapshotResistance(BlockState state) {
        if (state.getBlock() instanceof UniversalMachinePartBlock) {
            int value = DOOR_RESISTANCES[state.getValue(DOOR_RESISTANCE)];
            if (value != 0) return value;
        }
        return state.getBlock().getExplosionResistance();
    }

    public UniversalMachinePartBlock(Properties pProperties) {
        super(pProperties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(PASSABLE, false).setValue(DOOR_RESISTANCE, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> pBuilder) {
        pBuilder.add(FACING, PASSABLE, DOOR_RESISTANCE);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pPos, BlockState pState) {
        return new UniversalMachinePartBlockEntity(pPos, pState);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide
                ? null
                : createTickerHelper(type, ModBlockEntities.UNIVERSAL_MACHINE_PART_BE.get(),
                        (lvl, pos, st, be) -> UniversalMachinePartBlockEntity.tick(lvl, pos, st, be));
    }

    @Override
    public RenderShape getRenderShape(BlockState pState) {
        return RenderShape.INVISIBLE;
    }

    private boolean isOrphaned(BlockGetter level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof IMultiblockPart part)) {
            return false;
        }
        BlockPos controllerPos = part.getControllerPos();
        if (controllerPos == null) {
            return true; 
        }
        BlockState controllerState = level.getBlockState(controllerPos);
        if (!(controllerState.getBlock() instanceof IMultiblockController)) {
            return true; 
        }
        return false;
    }

    @Override
    public VoxelShape getShape(BlockState pState, BlockGetter pLevel, BlockPos pPos, CollisionContext pContext) {
        // На контрапшене возвращаем смещенную общую форму двери для корректного взаимодействия лучей (raycasting).
        // Это необходимо для того, чтобы юзер мог кликнуть ПКМ по фантомной части.
        if (pLevel instanceof Level lvl && com.hbm_m.compat.ContraptionDoorState.isContraptionWorld(lvl)) {
            BlockPos controllerPos = com.hbm_m.compat.ContraptionDoorState.getControllerForPart(lvl, pPos);
            if (controllerPos != null) {
                VoxelShape masterShape = com.hbm_m.compat.ContraptionDoorState.getShape(lvl, controllerPos);
                if (masterShape != null) {
                    BlockPos vecToController = controllerPos.subtract(pPos);
                    return masterShape.move(vecToController.getX(), vecToController.getY(), vecToController.getZ());
                }
            }
            return Shapes.block(); // Fallback so it remains clickable
        }

        if (!(pLevel.getBlockEntity(pPos) instanceof IMultiblockPart part)) {
            return Shapes.block();
        }

        BlockPos controllerPos = part.getControllerPos();
        if (controllerPos == null) return Shapes.block();

        BlockState controllerState = pLevel.getBlockState(controllerPos);
        VoxelShape masterShape = resolveMasterShape(pLevel, controllerPos, controllerState, pContext);
        if (masterShape == null) {
            return Shapes.block();
        }

        // w16b: nur der Anteil dieser Zelle (siehe MultiblockStructureHelper.cellShape) - sonst verwirft der
        // Server Klicks, deren Treffpunkt in einer anderen Zelle liegt. Den Umriss der ganzen Maschine
        // zeichnet MultiblockOutlineForge.
        return MultiblockStructureHelper.cellShape(masterShape, pPos.subtract(controllerPos));
    }

    /**
     * w16b: Form der ganzen Maschine relativ zum Kern, wie sie die Dummy-Zellen verwenden
     * ({@code getCustomMasterVoxelShape} -> Tuer -> Teilekarte). {@code null}, wenn am Kern kein Controller steht.
     */
    @Nullable
    public static VoxelShape resolveMasterShape(BlockGetter level, BlockPos controllerPos, BlockState controllerState, CollisionContext ctx) {
        Block controllerBlock = controllerState.getBlock();
        if (!(controllerBlock instanceof IMultiblockController controller)) {
            return null;
        }
        VoxelShape customShape = controller.getCustomMasterVoxelShape(controllerState, level, controllerPos);
        if (customShape != null && !customShape.isEmpty()) {
            return customShape;
        }
        if (controllerBlock instanceof DoorBlock doorBlock) {
            DoorDecl decl = DoorDeclRegistry.getById(doorBlock.getDoorDeclId());
            if (decl != null && decl.isDynamicShape()) {
                return doorBlock.getShape(controllerState, level, controllerPos, ctx);
            }
            Direction doorFacing = controllerState.hasProperty(DoorBlock.FACING) ? controllerState.getValue(DoorBlock.FACING) : Direction.NORTH;
            MultiblockStructureHelper helper = controller.getStructureHelper();
            return helper != null ? helper.generateShapeFromParts(doorFacing) : Shapes.block();
        }
        MultiblockStructureHelper helper = controller.getStructureHelper();
        if (helper == null) {
            return null;
        }
        return helper.generateShapeFromParts(resolveFacing(controllerState));
    }

    @Override
    public VoxelShape getCollisionShape(BlockState pState, BlockGetter pLevel, BlockPos pPos, CollisionContext pContext) {
        // E7 (Fork, nur mit Space-Addon): Spieler im gerade gesetzten Multiblock gehen hindurch, bis sie ihn verlassen
        if (com.hbm_m.multiblock.ForkMultiblockPlacement.ignoresCollision(pLevel, pContext)) {
            return Shapes.empty();
        }
        if (pLevel instanceof Level lvl && com.hbm_m.compat.ContraptionDoorState.isContraptionWorld(lvl)) {
            return Shapes.empty(); // На контрапшене всю коллизию берет на себя контроллер
        }

        if (!(pLevel.getBlockEntity(pPos) instanceof IMultiblockPart part)) {
            return Shapes.block();
        }

        BlockPos controllerPos = part.getControllerPos();
        if (controllerPos == null) {
            return Shapes.block();
        }

        BlockState controllerState = pLevel.getBlockState(controllerPos);
        Block controllerBlock = controllerState.getBlock(); 

        if (!(controllerBlock instanceof IMultiblockController controller)) {
            return Shapes.block();
        }

        VoxelShape masterShape = controller.getCustomMasterVoxelShape(controllerState, pLevel, controllerPos);

        if (masterShape != null && !masterShape.isEmpty()) {
            BlockPos vecToController = controllerPos.subtract(pPos);
            return masterShape.move(vecToController.getX(), vecToController.getY(), vecToController.getZ());
        }

        if (controllerBlock instanceof TransitionSealBlock) {
            if (pLevel.getBlockEntity(controllerPos) instanceof TransitionSealBlockEntity sealBE && sealBE.animTicks > 0F) {
                return TransitionSealBlock.getCellCollisionShape(pLevel, controllerPos, controllerState, pPos, sealBE.getOpenProgress());
            }
            return Shapes.block();
        }

        if (controllerBlock instanceof DoorBlock) {
            // Пошаговая коллизия (порт 1.7.10): ваниль опрашивает коллизию ПОКЛЕТОЧНО,
            // поэтому фантом отдаёт форму СВОЕЙ клетки на текущий тик (контроллер —
            // свою, см. DoorBlock.getCollisionShape). Клетка вне диапазона ретракции
            // (рама) всегда solid, ретрактнувшаяся колонка створки — проходима.
            // shapes == null (нет символьной схемы) — легаси-путь ниже; ПУСТАЯ карта =
            // дверь полностью открыта, все клетки проходимы.
            if (pLevel.getBlockEntity(controllerPos) instanceof DoorBlockEntity doorBE) {
                Map<BlockPos, VoxelShape> shapes = doorBE.getProgressCollisionShapes();
                if (shapes != null) {
                    Direction facing = controllerState.getValue(DoorBlock.FACING);
                    BlockPos localOffset = MultiblockStructureHelper.rotateBack(pPos.subtract(controllerPos), facing);
                    VoxelShape cell = shapes.get(localOffset);
                    if (cell != null && !cell.isEmpty()) {
                        return MultiblockStructureHelper.rotateShape(cell, facing);
                    }
                    return Shapes.empty();
                }
            }
        }

        MultiblockStructureHelper helper = controller.getStructureHelper();
        if (helper == null) return Shapes.block();
        Direction facing = resolveFacing(controllerState);

        BlockPos worldOffset = pPos.subtract(controllerPos);
        BlockPos localOffset = MultiblockStructureHelper.rotateBack(worldOffset, facing);
        BlockPos gridPos = localOffset.offset(helper.getControllerOffset());

        return helper.getSpecificCollisionShape(gridPos, facing);
    }

    //? if < 1.21.1 {
    @Override
    public boolean isPathfindable(BlockState state, BlockGetter level, BlockPos pos, PathComputationType type) {
        return switch (type) {
            case LAND, AIR -> state.getValue(PASSABLE);
            default -> false;
        };
    }
    //?} else {
    /*@Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return switch (type) {
            case LAND, AIR -> state.getValue(PASSABLE);
            default -> false;
        };
    }
    *///?}

    @Override
    public void neighborChanged(BlockState pState, Level pLevel, BlockPos pPos, Block pBlock, BlockPos pFromPos, boolean pIsMoving) {
        super.neighborChanged(pState, pLevel, pPos, pBlock, pFromPos, pIsMoving);

        MultiblockStructureHelper.onNeighborChangedForPart(pLevel, pPos, pFromPos);

        if (pLevel.isClientSide()) {
            if (isOrphaned(pLevel, pPos)) {
                com.hbm_m.client.ClientRenderHandler.addOrphanedPhantomBlock(pPos);
            } else {
                com.hbm_m.client.ClientRenderHandler.removeOrphanedPhantomBlock(pPos);
            }
        }
        if (pLevel.getBlockEntity(pPos) instanceof IMultiblockPart part) {
            BlockPos controllerPos = part.getControllerPos();
            if (controllerPos != null) {
                BlockEntity be = pLevel.getBlockEntity(controllerPos);
                if (be instanceof DoorBlockEntity doorBE) {
                    doorBE.checkRedstonePower();
                } else if (be instanceof LaunchPadBaseBlockEntity launchPadBE) {
                    launchPadBE.checkRedstonePower();
                } else if (be instanceof TransitionSealBlockEntity sealBE) {
                    sealBE.invalidateRedstoneCache();
                }
            }
        }
    }

    @Override
    public boolean isLadder(BlockState pState, LevelReader pLevel, BlockPos pPos, LivingEntity pEntity) {
        if (pLevel.getBlockEntity(pPos) instanceof IMultiblockPart part) {
            if (part.getPartRole() == PartRole.LADDER) {
                java.util.Set<Direction> climbSides = part.getAllowedClimbSides();
                if (climbSides == null || climbSides.isEmpty()) return true;
                for (Direction d : climbSides) {
                    if (pEntity.getBoundingBox().intersects(new net.minecraft.world.phys.AABB(pPos).inflate(0.1D))) {
                        return true;
                    }
                }
                return true;
            }
        }
        return false;
    }

    //? if < 1.21.1 {
    @Override
    public VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        if (level instanceof Level lvl && com.hbm_m.compat.ContraptionDoorState.isContraptionWorld(lvl)) {
            return Shapes.empty();
        }
        
        if (level.getBlockEntity(pos) instanceof IMultiblockPart part) {
            BlockPos ctrlPos = part.getControllerPos();
            if (ctrlPos != null) {
                Block ctrlBlock = level.getBlockState(ctrlPos).getBlock();
                if (ctrlBlock instanceof DoorBlock || ctrlBlock instanceof TransitionSealBlock) {
                    return Shapes.empty();
                }
                // w16b (Wunsch N-Z): Teilform aus bounding-Liste -> Zelle verdeckt keine Nachbarflaechen
                if (ctrlBlock instanceof IMultiblockController mc) {
                    VoxelShape master = mc.getCustomMasterVoxelShape(level.getBlockState(ctrlPos), level, ctrlPos);
                    if (master != null && !master.isEmpty()) return Shapes.empty();
                }
            }
        }
        
        return isFullBlockInGrid(level, pos) ? Shapes.block() : Shapes.empty();
    }
    //?} else {
    /*@Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        if (level instanceof Level lvl && com.hbm_m.compat.ContraptionDoorState.isContraptionWorld(lvl)) {
            return Shapes.empty();
        }

        if (level.getBlockEntity(pos) instanceof IMultiblockPart part) {
            BlockPos ctrlPos = part.getControllerPos();
            if (ctrlPos != null) {
                Block ctrlBlock = level.getBlockState(ctrlPos).getBlock();
                if (ctrlBlock instanceof DoorBlock || ctrlBlock instanceof TransitionSealBlock) {
                    return Shapes.empty();
                }
                if (ctrlBlock instanceof IMultiblockController mc) {
                    VoxelShape master = mc.getCustomMasterVoxelShape(level.getBlockState(ctrlPos), level, ctrlPos);
                    if (master != null && !master.isEmpty()) return Shapes.empty();
                }
            }
        }

        return isFullBlockInGrid(level, pos) ? Shapes.block() : Shapes.empty();
    }
    *///?}

    /**
     * Поворотная ось контроллера для маппинга клетки в локальную сетку. Контроллеры без
     * facing (неремонтируемые мультиблоки вроде Orbus/бочек) не вращаются - для них
     * NORTH = тождественный поворот.
     */
    private static Direction resolveFacing(BlockState controllerState) {
        return controllerState.hasProperty(HorizontalDirectionalBlock.FACING)
                ? controllerState.getValue(HorizontalDirectionalBlock.FACING)
                : Direction.NORTH;
    }

    private boolean isFullBlockInGrid(BlockGetter level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof IMultiblockPart part) {
            BlockPos controllerPos = part.getControllerPos();
            if (controllerPos != null) {
                BlockState controllerState = level.getBlockState(controllerPos);
                if (controllerState.getBlock() instanceof IMultiblockController controller) {
                    MultiblockStructureHelper helper = controller.getStructureHelper();
                    if (helper == null) return true;
                    Direction facing = resolveFacing(controllerState);
                    
                    BlockPos worldOffset = pos.subtract(controllerPos);
                    BlockPos localOffset = MultiblockStructureHelper.rotateBack(worldOffset, facing);
                    BlockPos gridPos = localOffset.offset(helper.getControllerOffset());
                    
                    return helper.isFullBlock(gridPos, facing);
                }
            }
        }
        return true; 
    }

    //? if < 1.21.1 {
    @Override
    public InteractionResult use(BlockState pState, Level pLevel, BlockPos pPos, Player pPlayer, InteractionHand pHand, BlockHitResult pHit) {
        return hbmOnUse(pState, pLevel, pPos, pPlayer, pHand, pHit);
    }
    //?} else {
    /*@Override
    protected InteractionResult useWithoutItem(BlockState pState, Level pLevel, BlockPos pPos, Player pPlayer, BlockHitResult pHit) {
        return hbmOnUse(pState, pLevel, pPos, pPlayer, InteractionHand.MAIN_HAND, pHit);
    }
    *///?}

    private InteractionResult hbmOnUse(BlockState pState, Level pLevel, BlockPos pPos, Player pPlayer, InteractionHand pHand, BlockHitResult pHit) {
        // Паритет 1.7.10: shift-клик не переключает дверь; PASS отдаёт ход useOn предметов
        if (pPlayer.isShiftKeyDown() && !isDrivable(pLevel, pPos)) {
            return InteractionResult.PASS;
        }
        if (pLevel.getBlockEntity(pPos) instanceof IMultiblockPart part) {
            BlockPos controllerPos = part.getControllerPos();
            if (controllerPos == null) {
                if (!pLevel.isClientSide()) {
                    pLevel.setBlock(pPos, Blocks.AIR.defaultBlockState(), 3);
                }
                return InteractionResult.sidedSuccess(pLevel.isClientSide());
            }

            BlockState controllerState = pLevel.getBlockState(controllerPos);
            if (controllerState.getBlock() instanceof IMultiblockController) {
                BlockEntity ctrlBe = pLevel.getBlockEntity(controllerPos);
                // Отвёртка зарезервирована под GUI скинов, но на запертой двери клик уходит
                // в tryToggle → canAccess → tryPick (взлом), как в 1.7.10.
                // У blast door GUI скинов нет (NEXT parity) — отвёртка тогглит дверь:
                // не перехватываем клик, отдаём его в use ядра.
                if (ctrlBe instanceof DoorBlockEntity door && !(door instanceof com.hbm_m.block.entity.doors.BlastDoorBlockEntity)
                        && !door.isLocked() && hasScrewdriver(pPlayer)) {
                    return InteractionResult.sidedSuccess(pLevel.isClientSide());
                }
                //? if < 1.21.1 {
                return controllerState.use(pLevel, pPlayer, pHand, pHit.withPosition(controllerPos));
                //?} else {
                /*return controllerState.useWithoutItem(pLevel, pPlayer, pHit.withPosition(controllerPos));
                *///?}
            } else {
                if (!pLevel.isClientSide()) {
                    pLevel.setBlock(pPos, Blocks.AIR.defaultBlockState(), 3);
                }
                return InteractionResult.sidedSuccess(pLevel.isClientSide());
            }
        }
        return InteractionResult.PASS;
    }

    /** Beim Topol-M schaltet Schleichen und Rechtsklick auf Fahren um, der Kern selbst liegt unter dem Fahrzeug. */
    private static boolean isDrivable(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof IMultiblockPart part && part.getControllerPos() != null
                && level.getBlockState(part.getControllerPos()).getBlock() instanceof com.hbm_m.block.machines.TopolLaunchPadBlock;
    }

    private static boolean hasScrewdriver(net.minecraft.world.entity.player.Player player) {
        return player.getItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND).getItem() == ModItems.SCREWDRIVER.get()
                || player.getItemInHand(net.minecraft.world.InteractionHand.OFF_HAND).getItem() == ModItems.SCREWDRIVER.get()
                || player.getItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND).getItem() == ModItems.SCREWDRIVER_DESH.get()
                || player.getItemInHand(net.minecraft.world.InteractionHand.OFF_HAND).getItem() == ModItems.SCREWDRIVER_DESH.get();
    }

    @Override
    public void onRemove(BlockState pState, Level pLevel, BlockPos pPos, BlockState pNewState, boolean pIsMoving) {
        if (pNewState.getBlock() instanceof UniversalMachinePartBlock && !pState.is(pNewState.getBlock())) {
            super.onRemove(pState, pLevel, pPos, pNewState, pIsMoving);
            return;
        }
        if (!pState.is(pNewState.getBlock())) {
            com.hbm_m.multiblock.TeardownTrace.log("part onRemove: {} @ {} -> {} side={} moving={}",
                    pState.getBlock(), pPos.toShortString(), pNewState.getBlock(),
                    pLevel.isClientSide() ? "CLIENT" : "SERVER", pIsMoving);
            // Перенос блока движком сборки (Create/Sable): это НЕ разрушение.
            // Каскад destroyStructure + destroyBlock(controllerPos) здесь = дюп станка:
            // движок уже сохранил state+NBT и вернёт структуру на месте разборки.
            if (!pLevel.isClientSide() && com.hbm_m.multiblock.ContraptionAssemblyGuard.isMoving()) {
                com.hbm_m.main.MainRegistry.LOGGER.debug(
                    "[HBM] каскад разрушения части подавлен (окно сборки контрапшена), часть {}",
                    pPos.toShortString());
                super.onRemove(pState, pLevel, pPos, pNewState, pIsMoving);
                return;
            }
            if (pLevel.getBlockEntity(pPos) instanceof IMultiblockPart partBe) {
                BlockPos controllerPos = partBe.getControllerPos();
                com.hbm_m.multiblock.TeardownTrace.log("part onRemove: BE controllerPos={} localOffset={}",
                        controllerPos, partBe.getLocalOffsetFromController());

                // A part carried into a Sable sub-level (or back out of one) still names its
                // pre-move controller until relink runs, and that position is usually air there.
                // Breaking such a part used to do nothing at all - one casing broke and the rest of
                // the machine stayed as phantoms - so re-resolve the controller before giving up.
                // Not during a cascade: destroyStructure clears the controller first, so every
                // part would land here and pay a radius search for a controller that is gone.
                if (!pLevel.isClientSide()
                        && !MultiblockStructureHelper.isDestroying()
                        && !MultiblockStructureHelper.isRepairing()
                        && (controllerPos == null
                            || !(pLevel.getBlockState(controllerPos).getBlock() instanceof IMultiblockController))) {
                    MultiblockStructureHelper.relinkOrphanedPartDeterministic(pLevel, pPos, partBe,
                            !MultiblockStructureHelper.isOrphanCleanup(), pState);
                    controllerPos = partBe.getControllerPos();
                    com.hbm_m.multiblock.TeardownTrace.log("part onRemove: relink ran, controllerPos now={}", controllerPos);
                }

                if (controllerPos == null && partBe.getLocalOffsetFromController() != null) {
                    Direction facing = pState.hasProperty(HorizontalDirectionalBlock.FACING)
                            ? pState.getValue(HorizontalDirectionalBlock.FACING)
                            : Direction.NORTH;
                    controllerPos = pPos.subtract(MultiblockStructureHelper.rotate(partBe.getLocalOffsetFromController(), facing));
                    com.hbm_m.multiblock.TeardownTrace.log("part onRemove: controllerPos fell back from localOffset -> {}",
                            controllerPos.toShortString());
                }

                if (controllerPos != null) {
                    if (pLevel.isClientSide()) {
                        com.hbm_m.multiblock.TeardownTrace.trace("part onRemove: CLIENT channel B fire, part={} -> controller={}",
                                pPos.toShortString(), controllerPos.toShortString());
                        com.hbm_m.platform.CommonRenderHooks.onMultiblockPartRemoved(pLevel, pPos, controllerPos);
                    } else {
                        BlockState controllerState = pLevel.getBlockState(controllerPos);
                        if (controllerState.getBlock() instanceof IMultiblockController controller) {
                            if (!MultiblockStructureHelper.isDestroying() && !MultiblockStructureHelper.isRepairing() && controller.shouldDestroyOnPartRemoved()) {
                                if (controllerState.hasProperty(HorizontalDirectionalBlock.FACING)) {
                                    Direction facing = controllerState.getValue(HorizontalDirectionalBlock.FACING);
                                    controller.getStructureHelper().destroyStructure(pLevel, controllerPos, facing);
                                }
                                com.hbm_m.multiblock.TeardownTrace.log("server: destroyBlock(controller) at {}", controllerPos.toShortString());
                                pLevel.destroyBlock(controllerPos, true);
                            } else {
                                com.hbm_m.multiblock.TeardownTrace.log(
                                        "server: cascade SKIPPED destroying={} repairing={} shouldDestroyOnPartRemoved={}",
                                        MultiblockStructureHelper.isDestroying(), MultiblockStructureHelper.isRepairing(),
                                        controller.shouldDestroyOnPartRemoved());
                            }
                        } else {
                            com.hbm_m.multiblock.TeardownTrace.log("server: no live controller at {}, nothing to cascade",
                                    controllerPos.toShortString());
                        }
                    }
                } else {
                    com.hbm_m.multiblock.TeardownTrace.trace(
                            "part onRemove: controllerPos UNRESOLVED (BE field null AND localOffset null) - channels dead for this part, part={}",
                            pPos.toShortString());
                }
            } else {
                com.hbm_m.multiblock.TeardownTrace.trace("part onRemove: NO part BE at {} (BE already gone) - channels dead for this part",
                        pPos.toShortString());
            }
        }
        super.onRemove(pState, pLevel, pPos, pNewState, pIsMoving);
    }

    /**
     * Hands a blast on a casing to the machine that owns it.
     *
     * <p>Upstream a machine is a single block with dummy metas, so an explosion on any of its
     * cells runs the machine's own handler - a refinery catches fire and drops nothing
     * (MachineRefinery.onBlockExploded, dropFromExplosion = false). Here the casings are a
     * separate block, so a blast that happened to hit one instead of the core bypassed all of
     * that and the cascade dropped the machine as a normal item.
     */
    /** Бомба на части = бомба на контроллере (паритет старых Dummy-блоков, напр. blast door). */
    @Override
    public com.hbm_m.api.bomb.IBomb.BombReturnCode explode(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof IMultiblockPart part) {
            BlockPos controllerPos = part.getControllerPos();
            if (controllerPos != null && level.getBlockState(controllerPos).getBlock() instanceof com.hbm_m.api.bomb.IBomb bomb) {
                return bomb.explode(level, controllerPos);
            }
        }
        return com.hbm_m.api.bomb.IBomb.BombReturnCode.ERROR_INCOMPATIBLE;
    }

    @Override
    public void onBlockExploded(BlockState state, Level level, BlockPos pos,
                                net.minecraft.world.level.Explosion explosion) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof IMultiblockPart part) {
            BlockPos controllerPos = part.getControllerPos();
            if (controllerPos != null && !controllerPos.equals(pos)) {
                BlockState controllerState = level.getBlockState(controllerPos);
                if (controllerState.getBlock() instanceof IMultiblockController) {
                    // The controller takes itself down and cascades the rest of the structure,
                    // this casing included.
                    controllerState.getBlock().onBlockExploded(controllerState, level, controllerPos, explosion);
                    return;
                }
            }
        }
        super.onBlockExploded(state, level, pos, explosion);
    }

    /**
     * Harvesting any casing takes the machine down with it, exactly like the original's
     * BlockDummyable. Shared by both platform branches of playerWillDestroy.
     */
    private static void destroyControllerOnHarvest(Level level, BlockPos pos, Player player) {
        if (level.isClientSide() || !(level.getBlockEntity(pos) instanceof IMultiblockPart partBe)) return;
        BlockPos controllerPos = partBe.getControllerPos();

        // Mirror the same fallback chain used in onRemove so that stale / null controllerPos
        // (e.g. caused by the 1.20.1→1.21.1 NBT format mismatch) still find the real controller.
        if (!MultiblockStructureHelper.isDestroying()
                && !MultiblockStructureHelper.isRepairing()
                && (controllerPos == null
                    || !(level.getBlockState(controllerPos).getBlock() instanceof IMultiblockController))) {
            MultiblockStructureHelper.relinkOrphanedPartDeterministic(level, pos, partBe,
                    !MultiblockStructureHelper.isOrphanCleanup(), level.getBlockState(pos));
            controllerPos = partBe.getControllerPos();
        }

        // Secondary fallback: reconstruct position from the local offset stored in the BE.
        if (controllerPos == null && partBe.getLocalOffsetFromController() != null) {
            Direction facing = level.getBlockState(pos).hasProperty(HorizontalDirectionalBlock.FACING)
                    ? level.getBlockState(pos).getValue(HorizontalDirectionalBlock.FACING)
                    : Direction.NORTH;
            controllerPos = pos.subtract(MultiblockStructureHelper.rotate(partBe.getLocalOffsetFromController(), facing));
        }

        if (controllerPos == null) return;

        BlockState controllerState = level.getBlockState(controllerPos);
        // A controller that refuses to collapse on part removal (a destroyed ZIRNOX ruin) must
        // not be destroyed here either - onRemove honours the flag, this path ignored it.
        if (controllerState.getBlock() instanceof IMultiblockController controller
                && controller.shouldDestroyOnPartRemoved()) {
            if (player.getAbilities().instabuild) {
                BlockEntity cbe = level.getBlockEntity(controllerPos);
                if (cbe instanceof CargoElevatorBlockEntity elevator) {
                    elevator.dropped = true;
                }
                if (controllerState.getBlock() instanceof com.hbm_m.block.decorations.SoyuzLauncherBlock) {
                    com.hbm_m.block.decorations.SoyuzLauncherBlock.setSuppressCreativeDrops(true);
                }
            }
            // DummyBlockBlast.breakBlock always destroyed its target with drops enabled.
            level.destroyBlock(controllerPos, !player.getAbilities().instabuild
                    || controllerState.getBlock() instanceof com.hbm_m.block.decorations.BlastDoorBlock);
        }
    }

    //? if < 1.21.1 {
    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        destroyControllerOnHarvest(level, pos, player);
        super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        if (level.getBlockEntity(pos) instanceof IMultiblockPart part) {
            BlockPos controllerPos = part.getControllerPos();
            if (controllerPos != null) {
                BlockState controllerState = level.getBlockState(controllerPos);
                return controllerState.getBlock().getCloneItemStack(level, controllerPos, controllerState);
            }
        }
        return ItemStack.EMPTY;
    }
    //?} else {
    /*@Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        destroyControllerOnHarvest(level, pos, player);
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        if (level.getBlockEntity(pos) instanceof IMultiblockPart part) {
            BlockPos controllerPos = part.getControllerPos();
            if (controllerPos != null) {
                BlockState controllerState = level.getBlockState(controllerPos);
                return controllerState.getBlock().getCloneItemStack(level, controllerPos, controllerState);
            }
        }
        return ItemStack.EMPTY;
    }
    *///?}

    @Override
    public void onProjectileHit(Level level, BlockState state, net.minecraft.world.phys.BlockHitResult hit,
                                net.minecraft.world.entity.projectile.Projectile projectile) {
        if (!level.isClientSide && level.getBlockEntity(hit.getBlockPos()) instanceof IMultiblockPart part) {
            com.hbm_m.compat.sbw.SbwCompat.onDoorHit(level, part.getControllerPos(), projectile);
        }
    }

    @Override
    public float getDestroyProgress(BlockState pState, Player pPlayer, BlockGetter pLevel, BlockPos pPos) {
        if (isOrphaned(pLevel, pPos)) {
            return 1.0f;
        }
        if (pLevel.getBlockEntity(pPos) instanceof IMultiblockPart part) {
            BlockPos controllerPos = part.getControllerPos();
            if (controllerPos != null && !controllerPos.equals(pPos)) {
                BlockState controllerState = pLevel.getBlockState(controllerPos);
                if (controllerState.getBlock() instanceof IMultiblockController) {
                    return controllerState.getDestroyProgress(pPlayer, pLevel, controllerPos);
                }
            }
        }
        return super.getDestroyProgress(pState, pPlayer, pLevel, pPos);
    }

    @Override
    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
        if (level.getBlockEntity(pos) instanceof IMultiblockPart part) {
            BlockPos controllerPos = part.getControllerPos();
            if (controllerPos != null && !controllerPos.equals(pos)) {
                BlockState controllerState = level.getBlockState(controllerPos);
                if (controllerState.getBlock() instanceof IMultiblockController) {
                    if (controllerState.getBlock() instanceof com.hbm_m.block.decorations.BlastDoorBlock) return 6000F;
                    return controllerState.getBlock().getExplosionResistance(controllerState, level, controllerPos, explosion);
                }
            }
        }
        return super.getExplosionResistance(state, level, pos, explosion);
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter reader, BlockPos pos) {
        return true;
    }

    @Override
    public float getShadeBrightness(BlockState state, BlockGetter world, BlockPos pos) {
        return 1.0F;
    }

    @Override
    public int getLightBlock(BlockState state, BlockGetter world, BlockPos pos) {
        return 0;
    }

    public boolean addLandingEffects(BlockState state1, ServerLevel level, BlockPos pos, BlockState state2, LivingEntity entity, int numberOfParticles) {
        if (level.getBlockEntity(pos) instanceof IMultiblockPart part) {
            BlockPos controllerPos = part.getControllerPos();
            if (controllerPos != null) {
                BlockState controllerState = level.getBlockState(controllerPos);
                
                if (!controllerState.isAir()) {
                    level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, controllerState),
                            entity.getX(), entity.getY(), entity.getZ(),
                            numberOfParticles, 0.0D, 0.0D, 0.0D, 0.15D);
                    
                    return true; 
                }
            }
        }
        return false;
    }

    public boolean addRunningEffects(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (level.isClientSide && level.getBlockEntity(pos) instanceof IMultiblockPart part) {
            BlockPos controllerPos = part.getControllerPos();
            if (controllerPos != null) {
                BlockState controllerState = level.getBlockState(controllerPos);
                
                if (!controllerState.isAir()) {
                    if (level.random.nextFloat() < 0.1F) { 
                        double x = entity.getX() + (level.random.nextDouble() - 0.5D) * (double)entity.getBbWidth();
                        double y = entity.getY() + 0.1D;
                        double z = entity.getZ() + (level.random.nextDouble() - 0.5D) * (double)entity.getBbWidth();
                        
                        level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, controllerState), 
                            x, y, z, 
                            -entity.getDeltaMovement().x * 4.0D, 1.5D, -entity.getDeltaMovement().z * 4.0D);
                    }
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    public boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return resolveComparatorPower(level, pos);
    }

    /**
     * Компаратор у фантомной части мультиблока читает уровень ядра — как
     * 1.7.10 {@code MachineFluidTank.getComparatorInputOverride} через прокси.
     */
    private static int resolveComparatorPower(Level level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof IMultiblockPart part)) {
            return 0;
        }
        BlockPos controllerPos = part.getControllerPos();
        if (controllerPos == null) {
            return 0;
        }
        BlockEntity controller = level.getBlockEntity(controllerPos);
        if (controller instanceof com.hbm_m.blockentity.machines.MachineFluidTankBlockEntity tank) {
            return tank.getComparatorPower();
        }
        return 0;
    }

    @Override
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return resolveRadarRedPower(level, pos);
    }

    @Override
    public int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return getSignal(state, level, pos, side);
    }

    private static int resolveRadarRedPower(BlockGetter level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof IMultiblockPart part)) {
            return 0;
        }
        if (part.getPartRole() != PartRole.ENERGY_CONNECTOR) {
            return 0;
        }

        BlockPos controllerPos = part.getControllerPos();
        if (controllerPos == null) {
            return 0;
        }

        BlockEntity controller = level.getBlockEntity(controllerPos);
        if (controller instanceof MachineRadarBlockEntity radar) {
            return radar.getRedPower();
        }
        return 0;
    }

    //? if > 1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<UniversalMachinePartBlock> CODEC = simpleCodec(UniversalMachinePartBlock::new);
    @Override protected com.mojang.serialization.MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    *///?}
}
