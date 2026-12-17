package com.hbm_m.blockentity.machines.rbmk;

import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.handler.rbmk.RBMKDials;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public class RBMKControlManualBlockEntity extends RBMKControlBlockEntity implements com.hbm_m.interfaces.ICopiable, com.hbm_m.api.redstoneoverradio.IRORInteractive {

    public boolean moderated = false;

    /** Set from the block variant; see {@link com.hbm_m.block.machines.rbmk.RBMKControlManualBlock}. */
    public String texturePrefix = null;

    /** Snapshot of {@link #level} taken when a withdrawal ({@code setTarget}) begins - drives the surge in {@link #getMult}. */
    private double startingLevel = 0.0;

    public RBMKControlManualBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RBMK_CONTROL_BE.get(), pos, state);
    }

    @Override
    public boolean isModerated() { return moderated; }

    /**
     * Moderated (graphite-tipped) control rods use their own dedicated body texture set
     * ({@code rbmk_control_mod_*}, already shipped as assets) rather than sharing the plain
     * {@code rbmk_control_*} set - confirmed against a second, independent modern port (the
     * 1.18.2 community remake dedicates a whole separate texture to its moderated-control
     * renderer). This BE class is shared by both the plain and moderated block variants
     * (distinguished only by the {@link #moderated} flag), so the plain
     * {@code getConsoleType()}-based prefix lookup could never tell them apart.
     */
    @Override
    public String getRenderTexturePrefix() {
        if (texturePrefix != null) return texturePrefix;
        return moderated ? "rbmk_control_mod" : super.getRenderTexturePrefix();
    }

    @Override
    public void setTarget(double target) {
        this.startingLevel = this.level;
        super.setTarget(target);
    }

    /**
     * 1:1 port of the original's "positive scram" simulation: while a graphite-tipped control
     * rod is actively being withdrawn, the tip briefly increases reactivity as it passes through
     * the channel before the boron absorber section catches up - the historical RBMK tip effect
     * behind the Chernobyl accident's initial power spike. Without this, withdrawing rods never
     * transiently spiked flux at all.
     */
    @Override
    public double getMult() {
        double surge = 0;
        if (targetLevel < startingLevel && Math.abs(level - targetLevel) > 0.01 && getLevel() != null) {
            surge = Math.sin(Math.pow(1 - level, 15) * Math.PI) * (startingLevel - targetLevel)
                    * RBMKDials.getSurgeMod(getLevel());
        }
        return level + surge;
    }

    /**
     * Texture for the animated rod-cap mesh only (see {@code RBMKColumnRenderer}) - colored
     * control rods use a dedicated single-sprite texture per {@link #color} group, matching the
     * original's per-color {@code rbmk_control_<color>.png} rod-cap textures. Unlike
     * {@link #getRenderTexturePrefix()} (which drives the static column body's side/top faces
     * and has no per-color side/top variants), this is looked up as one flat sprite.
     */
    public String getCapTexture() {
        return switch (color) {
            case 0 -> "rbmk_control_red";
            case 1 -> "rbmk_control_yellow";
            case 2 -> "rbmk_control_green";
            case 3 -> "rbmk_control_blue";
            case 4 -> "rbmk_control_purple";
            default -> "rbmk_control";
        };
    }

    // CE persists startingLevel (TileEntityRBMKControlManual.writeToNBT). Without it a reload
    // mid-withdrawal resets the surge reference point and the tip effect silently vanishes.
    // Persisted through writeNbtData/readNbtData, NOT saveAdditional/load:
    // BaseHbmBlockEntity builds the CLIENT update tag from writeNbtData alone, so a
    // subclass overriding saveAdditional saves to disk correctly yet sends the client
    // nothing - which is why these readouts stayed blank in world.
    @Override
    protected void writeNbtData(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putDouble("startingLevel", startingLevel);
        // 1:1 with TileEntityRBMKControlManual.writeToNBT ("mult"): the live multiplier (level +
        // positive-scram surge) feeds the DODD diagnostic overlay. The original only wrote it to
        // disk/diag NBT (auto rods, which inherit the base writeToNBT, never carry it) - the
        // `diag` flag is set only by getDiagData, so the per-tick sync tag stays lean as before.
        if (diag) {
            tag.putDouble("mult", getMult());
            // Same original writeToNBT wrote the rod color as an int ordinal, skipped when null;
            // the port stores -1 for "no color" and keeps the lean sync tag, so it lands in the
            // DODD dump only. (tile.rbmk.dodd.color localizes the line.)
            if (color >= 0) tag.putInt("color", color);
        }
    }

    @Override
    protected void readNbtData(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        if (tag.contains("startingLevel")) startingLevel = tag.getDouble("startingLevel");
    }

    public static void tick(Level level, BlockPos pos, BlockState state, RBMKControlManualBlockEntity be) {
        if (be.isFrozen(level)) return; // Reaktor teilweise in nicht tickenden Chunks: ganz einfrieren
        baseTick(level, pos, state, be);
        if (!level.isClientSide) {
            be.updatePower(level);
            be.lastLevel = be.level;
            be.moveLevelToTarget(level);
        }
    }

    /* ── Устройство настройки: цвет группы стержней (оригинал) ──────────── */

    @Override
    public net.minecraft.nbt.CompoundTag getSettings(Level level, BlockPos pos) {
        net.minecraft.nbt.CompoundTag data = new net.minecraft.nbt.CompoundTag();
        if (color >= 0) data.putInt("color", color);
        return data;
    }

    @Override
    public void pasteSettings(net.minecraft.nbt.CompoundTag nbt, int index, Level level, net.minecraft.world.entity.player.Player player, BlockPos pos) {
        if (nbt.contains("color")) {
            color = (short) net.minecraft.util.Mth.clamp(nbt.getInt("color"), 0, 4);
        } else {
            color = -1;
        }
        setChanged();
    }

    // ── Redstone-over-Radio (1:1 TileEntityRBMKControlManual) ──

    @Override
    public String[] getFunctionInfo() {
        return new String[] {
                PREFIX_VALUE + "extraction",
                PREFIX_FUNCTION + "setrods" + NAME_SEPARATOR + "percent",
                PREFIX_FUNCTION + "extendrods" + NAME_SEPARATOR + "percent"
        };
    }

    @Override
    public String runRORFunction(String name, String[] params) {
        if ((PREFIX_FUNCTION + "setrods").equals(name) && params.length > 0) {
            int percent = com.hbm_m.api.redstoneoverradio.IRORInteractive.parseInt(params[0], 0, 100);
            this.setTarget(percent / 100D);
            this.setChanged();
            return null;
        }
        if ((PREFIX_FUNCTION + "extendrods").equals(name) && params.length > 0) {
            int percent = com.hbm_m.api.redstoneoverradio.IRORInteractive.parseInt(params[0], -100, 100);
            this.setTarget(net.minecraft.util.Mth.clamp(this.targetLevel + percent / 100D, 0D, 1D));
            this.setChanged();
            return null;
        }
        return null;
    }
}

