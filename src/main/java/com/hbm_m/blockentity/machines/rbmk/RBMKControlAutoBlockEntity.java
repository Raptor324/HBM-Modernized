package com.hbm_m.blockentity.machines.rbmk;

import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.menu.RBMKControlAutoMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.util.Mth;

/**
 * 1:1 port of TileEntityRBMKControlAuto.
 * Automatically adjusts targetLevel based on column heat using LINEAR / QUAD_UP / QUAD_DOWN functions.
 */
public class RBMKControlAutoBlockEntity extends RBMKControlBlockEntity implements com.hbm_m.interfaces.ICopiable {

    public boolean moderated  = false;

    /** Set from the block variant; see {@link com.hbm_m.block.machines.rbmk.RBMKControlAutoBlock}. */
    public String texturePrefix = null;

    public RBMKFunction function  = RBMKFunction.LINEAR;
    // 1:1 with CE's TileEntityRBMKControlAuto: all four fields are plain uninitialised doubles,
    // i.e. 0. A freshly placed auto rod therefore stays fully inserted until the player actually
    // configures it. The port shipped invented defaults (0/100/100/1200) which inverted the
    // safety behaviour: past heatUpper the rod drove to levelUpper = 100%, so an overheating
    // channel pulled its own automatic rod fully OUT instead of slamming it in.
    public double levelLower = 0.0;    // percent 0-100
    public double levelUpper = 0.0;    // percent 0-100
    public double heatLower  = 0.0;
    public double heatUpper  = 0.0;

    public RBMKControlAutoBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RBMK_CONTROL_AUTO_BE.get(), pos, state);
    }

    @Override public boolean isModerated()             { return moderated; }
    @Override public String  getRenderTexturePrefix() {
        return texturePrefix != null ? texturePrefix : "rbmk_control_auto";
    }

    /** Lets the console mini-map tell auto rods apart from manual ones (purple dot vs yellow),
     *  matching the original's separate CONTROL/CONTROL_AUTO console column types. */
    @Override
    public net.minecraft.nbt.CompoundTag getNBTForConsole() {
        net.minecraft.nbt.CompoundTag d = super.getNBTForConsole();
        d.putBoolean("auto", true);
        return d;
    }

    @Override public Component getDisplayName() { return Component.translatable("block.hbm_m.rbmk_control_auto"); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) { return new RBMKControlAutoMenu(id, inv, this); }

    public static void tick(Level level, BlockPos pos, BlockState state, RBMKControlAutoBlockEntity be) {
        if (be.isFrozen(level)) return; // Reaktor teilweise in nicht tickenden Chunks: ganz einfrieren
        baseTick(level, pos, state, be);
        if (!level.isClientSide) {
            be.updatePower(level);
            be.lastLevel = be.level;
            be.computeTarget();
            be.moveLevelToTarget(level);
        }
    }

    private void computeTarget() {
        double fauxLevel;
        double lo = Math.min(heatLower, heatUpper);
        double hi = Math.max(heatLower, heatUpper);

        if (heat < lo) {
            fauxLevel = levelLower;
        } else if (heat > hi) {
            fauxLevel = levelUpper;
        } else {
            // 1:1 with TileEntityRBMKControlAuto.updateEntity: NO zero-range guard. With
            // heatUpper == heatLower inside the band the original divides by zero - the target
            // becomes +/-Infinity (Mth.clamp sends it to 1.0/0.0) or NaN when heat == heatLower
            // (clamp passes NaN through and the rod freezes at its last level). The port's
            // "range == 0 -> levelLower" special case was a defensive port-side invention and
            // is deliberately removed here to match the original.
            double range = heatUpper - heatLower;
            fauxLevel = switch (function) {
                case LINEAR ->
                    (heat - heatLower) * ((levelUpper - levelLower) / range) + levelLower;
                case QUAD_UP ->
                    Math.pow((heat - heatLower) / range, 2) * (levelUpper - levelLower) + levelLower;
                case QUAD_DOWN ->
                    Math.pow((heat - heatUpper) / (heatLower - heatUpper), 2) * (levelLower - levelUpper) + levelUpper;
            };
        }

        // Original uses percentage (0-100) / 100 = 0-1
        this.targetLevel = Mth.clamp(fauxLevel * 0.01, 0.0, 1.0);
    }

    // ─── NBT ─────────────────────────────────────────────────────────────────

    
    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putInt("function",    function.ordinal());
        tag.putDouble("levelLower", levelLower);
        tag.putDouble("levelUpper", levelUpper);
        tag.putDouble("heatLower",  heatLower);
        tag.putDouble("heatUpper",  heatUpper);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        if (tag.contains("function"))
            function = RBMKFunction.values()[Mth.clamp(tag.getInt("function"), 0, RBMKFunction.values().length - 1)];
        levelLower = tag.getDouble("levelLower");
        levelUpper = tag.getDouble("levelUpper");
        heatLower  = tag.getDouble("heatLower");
        heatUpper  = tag.getDouble("heatUpper");
    }

    public enum RBMKFunction { LINEAR, QUAD_UP, QUAD_DOWN }

    /* ── Устройство настройки: пороги и функция (оригинал) ──────────────── */

    @Override
    public CompoundTag getSettings(Level level, BlockPos pos) {
        CompoundTag data = new CompoundTag();
        data.putDouble("levelLower", levelLower);
        data.putDouble("levelUpper", levelUpper);
        data.putDouble("heatLower",  heatLower);
        data.putDouble("heatUpper",  heatUpper);
        data.putInt("function",      function.ordinal());
        return data;
    }

    @Override
    public void pasteSettings(CompoundTag nbt, int index, Level level, net.minecraft.world.entity.player.Player player, BlockPos pos) {
        if (nbt.contains("levelLower")) levelLower = nbt.getDouble("levelLower");
        if (nbt.contains("levelUpper")) levelUpper = nbt.getDouble("levelUpper");
        if (nbt.contains("heatLower"))  heatLower  = nbt.getDouble("heatLower");
        if (nbt.contains("heatUpper"))  heatUpper  = nbt.getDouble("heatUpper");
        if (nbt.contains("function"))   function = RBMKFunction.values()[Mth.clamp(nbt.getInt("function"), 0, RBMKFunction.values().length - 1)];
        setChanged();
    }
}
