package com.hbm_m.blockentity.machines.rbmk;

import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.handler.rbmk.NeutronNodeWorld;
import com.hbm_m.handler.rbmk.RBMKDials;
import com.hbm_m.radiation.ChunkRadiationManager;
import com.hbm_m.handler.rbmk.RBMKNeutronHandler;
import com.hbm_m.handler.rbmk.RBMKNeutronHandler.RBMKNeutronNode;
import com.hbm_m.handler.rbmk.RBMKNeutronHandler.RBMKNeutronStream;
import com.hbm_m.handler.rbmk.RBMKNeutronHandler.RBMKType;
import com.hbm_m.inventory.menu.RBMKRodMenu;
import com.hbm_m.item.rbmk.RBMKRodItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class RBMKRodBlockEntity extends RBMKColumnBlockEntity
        implements IRBMKFluxReceiver, IRBMKLoadable, MenuProvider, com.hbm_m.api.redstoneoverradio.IRORValueProvider {

    public double fluxFastRatio    = 0;
    public double fluxQuantity     = 0;
    public double lastFluxQuantity = 0;
    public double lastFluxRatio    = 0;
    public boolean hasRod = false;
    public int rodColor   = 0x304825;
    public boolean moderated = false;
    public boolean explodeOnBroken = true;
    public ItemStack fuelSlot = ItemStack.EMPTY;

    public static final Direction[] FLUX_DIRS = {
        Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST
    };

    public RBMKRodBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RBMK_ROD_BE.get(), pos, state);
    }

    // â"€â"€â"€ Tick â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€

    public static void tick(Level level, BlockPos pos, BlockState state, RBMKRodBlockEntity be) {
        if (be.isFrozen(level)) return; // Reaktor teilweise in nicht tickenden Chunks: ganz einfrieren
        if (level.isClientSide) return;

        if (!be.fuelSlot.isEmpty() && be.fuelSlot.getItem() instanceof RBMKRodItem rod) {
            if (be.fluxQuantity > 0 && level.getGameTime() % 200 == 0) {
                com.hbm_m.satellite.RayScanEvents.reportEvent(level, pos, com.hbm_m.satellite.RayScanEvents.INFO_NUCLEAR, 300);
            }

            be.rodColor = rod.colorTint;

            double fluxRatioOut, fluxIn;
            if (rod.specialFluxCurve) {
                fluxRatioOut = rod.fluxRatioOut(be.fluxFastRatio, RBMKRodItem.getEnrichment(be.fuelSlot));
                fluxIn = rod.fluxFromRatio(be.fluxQuantity, be.fluxFastRatio);
            } else {
                fluxRatioOut = (rod.rType == IRBMKFluxReceiver.NType.SLOW) ? 0 : 1;
                fluxIn = be.fluxFromType(rod.nType);
            }

            double fluxOut = rod.burn(level, be.fuelSlot, fluxIn);
            rod.updateHeat(level, be.fuelSlot, 1.0);
            be.heat += rod.provideHeat(level, be.fuelSlot, be.heat, 1.0);

            // Order matters and is 1:1 with CE's TileEntityRBMKRod.update: an open channel leaks
            // *this* tick's flux before the column-to-column heat move runs, and the meltdown check
            // happens only after the heat move - a channel sitting next to cold neighbours can
            // therefore shed enough heat in the same tick to stay under its limit.
            if (!be.hasLid())
                ChunkRadiationManager.incrementRad(level, pos.getX(), pos.getY(), pos.getZ(),
                    (float)(be.fluxQuantity * 0.05f));

            baseTick(level, pos, state, be);

            if (be.heat > be.maxHeat()) {
                if (RBMKDials.getMeltdownsDisabled(level)) {
                    // Meltdowns off: the channel just vents fire out of the top of the column
                    // instead of taking the reactor with it.
                    if (level instanceof net.minecraft.server.level.ServerLevel server) {
                        server.sendParticles(com.hbm_m.particle.ModParticleTypes.RBMK_FLAME.get(),
                                pos.getX() + 0.5, pos.getY() + RBMKDials.getColumnHeight(level) + 0.5, pos.getZ() + 0.5,
                                0, 0.0, 0.2, 0.0, 1);
                    }
                } else {
                    be.meltdown(level);
                }
                be.lastFluxQuantity = be.lastFluxRatio = 0;
                be.fluxQuantity = 0;
                return;
            }
            be.heat = Math.min(be.heat, 10_000);

            be.lastFluxQuantity = be.fluxQuantity;
            be.lastFluxRatio    = be.fluxFastRatio;
            be.fluxQuantity = be.fluxFastRatio = 0;
            be.spreadFlux(level, fluxOut, fluxRatioOut);
            be.hasRod = true;
        } else {
            be.lastFluxQuantity = be.lastFluxRatio = 0;
            be.fluxQuantity = be.fluxFastRatio = 0;
            be.hasRod = false;
            baseTick(level, pos, state, be);
        }
    }

    /**
     * SLOW fuel burns slow neutrons at full efficiency and fast ones at half; FAST is the mirror
     * image at 100%/30%; ANY just takes the lot. CE keeps this as its own method
     * ({@code fluxFromType}) because the redstone-over-radio readouts query it too.
     */
    public double fluxFromType(IRBMKFluxReceiver.NType type) {
        double fastFlux = fluxQuantity * fluxFastRatio;
        double slowFlux = fluxQuantity * (1 - fluxFastRatio);
        return switch (type) {
            case SLOW -> slowFlux + fastFlux * 0.5;
            case FAST -> fastFlux + slowFlux * 0.3;
            case ANY  -> fluxQuantity;
        };
    }

    // â"€â"€â"€ Flux â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€

    @Override
    public void receiveFlux(RBMKNeutronStream stream) {
        double fastIn  = fluxQuantity * fluxFastRatio;
        double fastNew = stream.fluxQuantity * stream.fluxRatio;
        fluxQuantity  += stream.fluxQuantity;
        fluxFastRatio  = fluxQuantity > 0 ? (fastIn + fastNew) / fluxQuantity : 0;
    }

    /**
     * Normal channels emit along the four cardinal directions; ReaSim channels
     * ({@code TileEntityRBMKRodReaSim.spreadFlux}) instead fan out eight streams 45 degrees apart
     * at 75% flux each, with the whole fan jittered by a random multiple of 9 degrees so the
     * pattern is not axis-locked. That is the entire behavioural difference between the two rod
     * types, and without it a ReaSim channel is just an ordinary one.
     */
    private void spreadFlux(Level level, double flux, double ratio) {
        if (isReaSim() ? flux == 0 : flux <= 0) { NeutronNodeWorld.removeNode(level, getBlockPos()); return; }
        NeutronNodeWorld.StreamWorld sw = NeutronNodeWorld.getOrAddWorld(level);
        RBMKNeutronNode node = sw.getNode(getBlockPos());
        if (node == null) { node = RBMKNeutronHandler.makeNode(sw, this); sw.addNode(node); }

        if (isReaSim()) {
            double angle = level.random.nextInt(4) * 9.0D;
            for (int i = 0; i < 8; i++) {
                double rad = Math.toRadians(angle);
                // CE TileEntityRBMKRodReaSim builds the fan with Vec3NT.rotateAroundYDeg, which
                // maps (1,0,0) to (cos a, 0, -sin a) - the sine is negative, or the quantized
                // 8-ray residues mod 45 deg differ from the original's.
                sw.addStream(new RBMKNeutronStream(node,
                        new Vec3(Math.cos(rad), 0, -Math.sin(rad)), flux * 0.75, ratio));
                angle += 45.0D;
            }
            return;
        }

        for (Direction dir : FLUX_DIRS)
            sw.addStream(new RBMKNeutronStream(node, new Vec3(dir.getStepX(), 0, dir.getStepZ()), flux, ratio));
    }

    /** Set from the block variant, see {@link com.hbm_m.block.machines.rbmk.RBMKRodBlock}. */
    public boolean reaSim = false;

    public boolean isReaSim() { return reaSim; }

    private void meltdown(Level level) { RBMKColumnBlockEntity.meltdownReactor(level, this); }

    @Override
    public void onMelt(Level level, int reduce) {
        boolean hadFuel = !fuelSlot.isEmpty();
        boolean isDigammaFuel = hadFuel && fuelSlot.getItem() == com.hbm_m.item.ModItems.RBMK_FUEL_DRX.get();
        if (isDigammaFuel) RBMKColumnBlockEntity.digamma = true;
        fuelSlot = ItemStack.EMPTY;

        int h = RBMKDials.getColumnHeight(level);
        reduce = Math.max(1, Math.min(reduce, h));
        if (level.random.nextInt(3) == 0) reduce++;

        if (hadFuel) {
            // A fuelled channel fills the ENTIRE column with corium, top to bottom, with no
            // reduce cutoff - CE's TileEntityRBMKRod.onMelt only passes `reduce` to standardMelt
            // for unfuelled columns, and the fuel debris count stays 1+rand(h).
            BlockPos base = getBlockPos();
            for (int i = h; i >= 0; i--) {
                level.setBlock(base.above(i),
                        com.hbm_m.block.ModBlocks.RBMK_CORIUM.get().defaultBlockState(), 3);
            }
            int count = 1 + level.random.nextInt(h);
            for (int i = 0; i < count; i++) spawnDebris(level, "fuel");
        } else {
            standardMelt(level, reduce);
        }

        if (moderated) {
            int count = 2 + level.random.nextInt(2);
            for (int i = 0; i < count; i++) spawnDebris(level, "graphite");
        }
        spawnDebris(level, "element");
        if (getLidState() == 1) spawnDebris(level, "lid");
    }

    // ─── Temperature gates ─────────────────────────────────────────────────────

    /** True when the rod is cool enough for the autoloader to handle. */
    public boolean coldEnoughForAutoloader() {
        if (!fuelSlot.isEmpty() && fuelSlot.getItem() instanceof RBMKRodItem)
            return RBMKRodItem.getHullHeat(fuelSlot) <= 1_000;
        return true;
    }

    /** True when the rod is cool enough for manual (player/crane) handling. */
    public boolean coldEnoughForManual() {
        if (!fuelSlot.isEmpty() && fuelSlot.getItem() instanceof RBMKRodItem)
            return RBMKRodItem.getHullHeat(fuelSlot) <= 200;
        return true;
    }

    // ─── Console data ──────────────────────────────────────────────────────────

    @Override
    public CompoundTag getNBTForConsole() {
        CompoundTag data = new CompoundTag();
        if (!fuelSlot.isEmpty() && fuelSlot.getItem() instanceof RBMKRodItem rod) {
            data.putDouble("enrichment", RBMKRodItem.getEnrichment(fuelSlot));
            data.putDouble("xenon",      RBMKRodItem.getPoison(fuelSlot));
            data.putDouble("c_heat",     RBMKRodItem.getHullHeat(fuelSlot));
            data.putDouble("c_coreHeat", RBMKRodItem.getCoreHeat(fuelSlot));
            data.putDouble("c_maxHeat",  rod.meltingPoint);
        }
        return data;
    }

    // â"€â"€â"€ MenuProvider â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€

    @Override public Component getDisplayName() { return Component.translatable("block.hbm_m.rbmk_element"); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) { return new RBMKRodMenu(id, inv, this); }

    // â"€â"€â"€ IRBMKLoadable â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€

    @Override public boolean canLoad(ItemStack s)  { return !s.isEmpty() && s.getItem() instanceof RBMKRodItem && fuelSlot.isEmpty(); }
    @Override public void    load(ItemStack s)     { fuelSlot = s.copy(); setChanged(); }
    @Override public boolean canUnload()           { return !fuelSlot.isEmpty(); }
    @Override public ItemStack provideNext()       { return fuelSlot; }
    @Override public void    unload()              { fuelSlot = ItemStack.EMPTY; setChanged(); }

    @Override public RBMKType  getRBMKType()       { return RBMKType.ROD; }
    @Override public boolean   isModerated()       { return moderated; }
    @Override public double    maxHeat()           { return 1500; }
    // CE TileEntityRBMKRodReaSim.getCosoleType returns ColumnType.FUEL_SIM, giving ReaSim
    // channels their own 10px console icon (offset 90) and the shared FUEL stat lines.
    @Override public ColumnType getConsoleType()   { return isReaSim() ? ColumnType.FUEL_SIM : ColumnType.FUEL; }

    @Override
    public String getRenderTexturePrefix() {
        if (reaSim) return moderated ? "rbmk_element_reasim_mod" : "rbmk_element_reasim";
        return moderated ? "rbmk_element_mod" : "rbmk_element";
    }

    // ─── DODD diagnostic ────────────────────────────────────────────────────────

    /**
     * Port of the original TileEntityRBMKRod.getDiagData: on top of the base dump it adds the
     * f_yield / f_xenon / f_heat display strings - the exact values the original shipped to the
     * console renderer in serialize(). The client receives the whole fuelSlot through regular
     * sync, so the strings are computed right here. The raw fuelSlot itself is dropped from the
     * dump: in the original the fuel item ("items") was on the exclusion list and only these
     * three human-readable lines were shown.
     */
    @Override
    public void getDiagData(CompoundTag tag) {
        super.getDiagData(tag);
        tag.remove("fuelSlot");
        if (!fuelSlot.isEmpty() && fuelSlot.getItem() instanceof RBMKRodItem rod) {
            tag.putString("f_yield", RBMKRodItem.getYield(fuelSlot) + " / " + rod.yield
                    + " (" + (RBMKRodItem.getEnrichment(fuelSlot) * 100) + "%)");
            tag.putString("f_xenon", RBMKRodItem.getPoison(fuelSlot) + "%");
            tag.putString("f_heat", String.format(java.util.Locale.US, "%.6f", RBMKRodItem.getCoreHeat(fuelSlot))
                    + " / " + String.format(java.util.Locale.US, "%.6f", RBMKRodItem.getHullHeat(fuelSlot))
                    + " / " + String.format(java.util.Locale.US, "%.2f", rod.meltingPoint));
        }
    }

    // â"€â"€â"€ NBT â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€

    
    // (консолидировала задвоенные stonecutter-кластеры save/load)
    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        if (!diag) {
            tag.putDouble("fluxQuantity", lastFluxQuantity);
            tag.putDouble("fluxMod", lastFluxRatio);
        } else {
            tag.putDouble("fluxSlow", this.fluxQuantity * (1 - fluxFastRatio));
            tag.putDouble("fluxFast", this.fluxQuantity * fluxFastRatio);
        }
        tag.putBoolean("hasRod", hasRod);
        if (diag) return;
        tag.putBoolean("explodeOnBroken", explodeOnBroken);
        if (!fuelSlot.isEmpty()) tag.put("fuelSlot", com.hbm_m.platform.StackNbt.saveNew(fuelSlot, registries));
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        // The "fluxQuantity" key actually carries the server's lastFluxQuantity (see
        // writeNbtData). It has to land in BOTH fields: this same method backs the per-tick client
        // sync, and the renderer's Cherenkov glow tests lastFluxQuantity - which nothing ever
        // assigned on the client, so it stayed 0 and the blue glow never appeared no matter how
        // hard the channel was running.
        fluxQuantity     = tag.getDouble("fluxQuantity");
        lastFluxQuantity = tag.getDouble("fluxQuantity");
        fluxFastRatio   = tag.getDouble("fluxMod");
        hasRod          = tag.getBoolean("hasRod");
        explodeOnBroken = !tag.contains("explodeOnBroken") || tag.getBoolean("explodeOnBroken");
        if (tag.contains("fuelSlot"))
            fuelSlot = com.hbm_m.platform.StackNbt.parse(tag.getCompound("fuelSlot"), registries);
    }

    // ── Redstone-over-Radio (1:1 TileEntityRBMKRod) ──

    @Override
    public String[] getFunctionInfo() {
        return new String[] {
                PREFIX_VALUE + "columnheat",
                PREFIX_VALUE + "rodheat",
                PREFIX_VALUE + "depletion",
                PREFIX_VALUE + "xenon",
                PREFIX_VALUE + "fastflux",
                PREFIX_VALUE + "slowflux",
                PREFIX_VALUE + "flux"
        };
    }

    @Override
    public String provideRORValue(String name) {
        if ((PREFIX_VALUE + "columnheat").equals(name)) return "" + (int) this.heat;
        if (!fuelSlot.isEmpty() && fuelSlot.getItem() instanceof com.hbm_m.item.rbmk.RBMKRodItem) {
            if ((PREFIX_VALUE + "rodheat").equals(name))   return "" + (int) com.hbm_m.item.rbmk.RBMKRodItem.getHullHeat(fuelSlot);
            if ((PREFIX_VALUE + "depletion").equals(name)) return "" + (int) (100 - com.hbm_m.item.rbmk.RBMKRodItem.getEnrichment(fuelSlot) * 100);
            if ((PREFIX_VALUE + "xenon").equals(name))     return "" + (int) (com.hbm_m.item.rbmk.RBMKRodItem.getPoison(fuelSlot));
        }
        if ((PREFIX_VALUE + "fastflux").equals(name)) return "" + (int) (lastFluxQuantity * lastFluxRatio);
        if ((PREFIX_VALUE + "slowflux").equals(name)) return "" + (int) (lastFluxQuantity * (1 - lastFluxRatio));
        if ((PREFIX_VALUE + "flux").equals(name))     return "" + ((int) (lastFluxQuantity * lastFluxRatio) + (int) (lastFluxQuantity * (1 - lastFluxRatio)));
        return null;
    }
}

