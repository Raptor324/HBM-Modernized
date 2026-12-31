package com.hbm_m.blockentity.decorations;

import java.util.ArrayList;
import java.util.List;

import com.hbm_m.api.tile.IRepairable;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.entity.missile.EntityBobmazon;
import com.hbm_m.extprop.HbmPlayerProps;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.material.MaterialShape;
import com.hbm_m.item.material.ModMaterialItems;
import com.hbm_m.item.material.ModMaterials;
import com.hbm_m.item.special.ItemKitCustom;
import com.hbm_m.sound.HbmSoundsNT;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * 1:1 {@code TileEntityLanternBehemoth}: the signal lantern. When broken (world generation), it can be repaired
 * with a blowtorch; afterwards it blows a horn for 400 ticks and sends a Bobmazon supply rocket.
 * If destroyed, the reputation of all players within 50 blocks decreases.
 */
public class LanternBehemothBlockEntity extends com.hbm_m.blockentity.BaseHbmBlockEntity implements IRepairable {

    public boolean isBroken = false;
    public int comTimer = -1;
    public int reputation = 0;

    public LanternBehemothBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.LANTERN_BEHEMOTH_BE.get(), pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, LanternBehemothBlockEntity be) {
        if (!level.isClientSide) be.updateServer(level);
    }

    private void updateServer(Level world) {
        int xCoord = worldPosition.getX(), yCoord = worldPosition.getY(), zCoord = worldPosition.getZ();

        if (comTimer == 360) world.playSound(null, xCoord, yCoord, zCoord, HbmSoundsNT.get("hbm:block.hornNearSingle"), SoundSource.BLOCKS, 10F, 1F);
        if (comTimer == 280) world.playSound(null, xCoord, yCoord, zCoord, HbmSoundsNT.get("hbm:block.hornFarSingle"), SoundSource.BLOCKS, 10000F, 1F);
        if (comTimer == 220) world.playSound(null, xCoord, yCoord, zCoord, HbmSoundsNT.get("hbm:block.hornNearDual"), SoundSource.BLOCKS, 10F, 1F);
        if (comTimer == 100) world.playSound(null, xCoord, yCoord, zCoord, HbmSoundsNT.get("hbm:block.hornFarDual"), SoundSource.BLOCKS, 10000F, 1F);

        if (comTimer == 0) {
            boolean bonus = reputation >= 10;
            EntityBobmazon shuttle = new EntityBobmazon(world);
            shuttle.setPos(xCoord + 0.5 + world.random.nextGaussian() * 10, 300, zCoord + 0.5 + world.random.nextGaussian() * 10);
            ItemStack payload = ItemKitCustom.create("Supplies", null, 0xffffff, 0x008000,
                    new ItemStack(ModItems.INTEGRATED_CIRCUIT.get(), 4 + world.random.nextInt(4)),
                    new ItemStack(ModItems.ADVANCED_CIRCUIT.get(), 4 + world.random.nextInt(2)),
                    new ItemStack(ModItems.COIN_TOKEN.get(), Math.max(1, reputation)),
                    bonus ? new ItemStack(ModItems.GEM_ALEXANDRITE.get()) : new ItemStack(Items.DIAMOND, 6 + world.random.nextInt(6)),
                    new ItemStack(Blocks.POPPY));
            shuttle.payload = payload;

            world.addFreshEntity(shuttle);
        }

        if (comTimer >= 0) {
            comTimer--;
        }

        // networkPackNT(250): only the isBroken state is synchronized
    }

    @Override
    public void setChanged() {
        super.setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void writeNbtData(CompoundTag nbt, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(nbt, registries);
        nbt.putBoolean("isBroken", isBroken);
        nbt.putInt("comTimer", comTimer);
        nbt.putInt("reputation", reputation);
    }

    @Override
    protected void readNbtData(CompoundTag nbt, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(nbt, registries);
        isBroken = nbt.getBoolean("isBroken");
        comTimer = nbt.getInt("comTimer");
        reputation = nbt.getInt("reputation");
    }

    @Override
    public boolean isDamaged() {
        return isBroken;
    }

    private final List<RepairStack> repair = new ArrayList<>();

    @Override
    public List<RepairStack> getRepairMaterials() {

        if (!repair.isEmpty())
            return repair;

        repair.add(new RepairStack(Ingredient.of(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE)), 2));
        repair.add(new RepairStack(Ingredient.of(ModItems.INTEGRATED_CIRCUIT.get()), 1));
        return repair;
    }

    @Override
    public void repair() {
        repair(null);
    }

    @Override
    public void repair(@org.jetbrains.annotations.Nullable Player player) {
        this.isBroken = false;
        this.comTimer = 400;
        this.reputation = player != null ? HbmPlayerProps.get(player).reputation : 0;
        this.setChanged();
    }

    @Override
    public void tryExtinguish(Level world, BlockPos pos, EnumExtinguishType type) { }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), worldPosition.getX() + 1, worldPosition.getY() + 6, worldPosition.getZ() + 1);
    }
}
