package com.hbm_m.entity.vehicle;

import java.util.List;

import org.jetbrains.annotations.NotNull;

import com.hbm_m.extprop.HbmPlayerProps;
import com.hbm_m.handler.EnumKeybind;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Radfahrzeug, das zum Arbeiten abgestellt wird: Stuetzen runter, Mast oder Startrohre hoch.
 *
 * <p>Aufgebaut wird im GUI oder mit der rechten Waffentaste. Solange der Aufbau nicht ganz eingefahren ist, faehrt das
 * Fahrzeug nicht. In Stellung arbeitet es auch ohne Besatzung, haelt seinen Chunk geladen und verbraucht dafuer
 * Treibstoff fuer den Generator.
 */
public abstract class MountedVehicle extends GroundVehicle {

    private static final EntityDataAccessor<Boolean> DEPLOYED = SynchedEntityData.defineId(MountedVehicle.class, EntityDataSerializers.BOOLEAN);

    private static final String ACTION_DEPLOY = "gui.hbm_m.vehicle.setup";
    private static final double GENERATOR_FUEL = 0.05D;
    private static final int CHUNK_REFRESH_TICKS = 200;

    /** Fortschritt des Aufbaus in Ticks, auf beiden Seiten gerechnet. */
    private int progress;
    private int lastProgress;
    private boolean synced;
    private boolean deployKeyHeld = true;

    private boolean chunkHeld;
    private int heldChunkX;
    private int heldChunkZ;

    protected MountedVehicle(EntityType<? extends MountedVehicle> type, Level level) {
        super(type, level);
    }

    /** Dauer des Aufbaus in Ticks. */
    protected abstract int deployTicks();

    /** Arbeit in Stellung, jeden Tick beim Server. */
    protected abstract void operate(ServerLevel server);

    //? if < 1.21.1 {
    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DEPLOYED, false);
    }
    //?} else {
    /*@Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DEPLOYED, false);
    }
    *///?}

    public boolean isDeployed() { return this.entityData.get(DEPLOYED); }

    /** In Stellung und betriebsbereit. */
    public boolean isReady() { return isDeployed() && this.progress >= deployTicks() && hasFuel(); }

    /** 0 = Fahrstellung, 1 = voll aufgebaut, mit weichem Anlauf und Auslauf. */
    public float getDeployment(float partialTick) {
        float linear = Mth.lerp(partialTick, this.lastProgress, this.progress) / deployTicks();
        return linear * linear * (3.0F - 2.0F * linear);
    }

    @Override
    protected boolean mayDrive() { return !isDeployed() && this.progress == 0; }

    @Override
    public boolean isEngineRunning() { return super.isEngineRunning() || isReady(); }

    @Override
    public List<String> actions() { return List.of(ACTION_DEPLOY); }

    @Override
    public void action(int id, ServerPlayer player) {
        if (id == 0) {
            toggleDeployment(player);
        }
    }

    public boolean toggleDeployment(Player player) {
        if (!isDeployed() && (Math.abs(speed()) > 0.02D || !onGround())) {
            player.displayClientMessage(Component.translatable("message.hbm_m.vehicle.moving"), true);
            return false;
        }
        setDeployed(!isDeployed());
        level().playSound(null, getX(), getY(), getZ(), isDeployed() ? SoundEvents.PISTON_EXTEND : SoundEvents.PISTON_CONTRACT,
                SoundSource.NEUTRAL, 2.0F, 0.6F);
        player.displayClientMessage(Component.translatable(isDeployed()
                ? "message.hbm_m.vehicle.setup" : "message.hbm_m.vehicle.stowed"), true);
        return true;
    }

    public void setDeployed(boolean deployed) { this.entityData.set(DEPLOYED, deployed); }

    @Override
    protected void onBoarded(Player player) {
        // Der Rechtsklick zum Einsteigen ist oft auch die Aufbautaste.
        this.deployKeyHeld = true;
    }

    @Override
    protected void serverTick(ServerLevel server) {
        Player driver = getDriver();
        if (driver != null) {
            boolean held = HbmPlayerProps.get(driver).getKeyPressed(EnumKeybind.GUN_SECONDARY);
            if (held && !this.deployKeyHeld) {
                toggleDeployment(driver);
            }
            this.deployKeyHeld = held;
        }
        advance();
        super.serverTick(server);
        keepChunkLoaded(server);
        if (isReady()) {
            if (driver == null) {
                burn(GENERATOR_FUEL);
            }
            operate(server);
        }
    }

    @Override
    protected void clientTick() {
        super.clientTick();
        if (!this.synced) {
            // Wer dazukommt, sieht die fertige Stellung und nicht noch einmal den Aufbau.
            this.synced = true;
            this.progress = isDeployed() ? deployTicks() : 0;
        }
        advance();
    }

    private void advance() {
        this.lastProgress = this.progress;
        this.progress = Mth.clamp(this.progress + (isDeployed() ? 1 : -1), 0, deployTicks());
    }

    // -- Chunk --------------------------------------------------------------------

    private void keepChunkLoaded(ServerLevel server) {
        if (!isReady()) {
            releaseChunk(server);
            return;
        }
        if (!this.chunkHeld || server.getGameTime() % CHUNK_REFRESH_TICKS == 0) {
            this.heldChunkX = getBlockX() >> 4;
            this.heldChunkZ = getBlockZ() >> 4;
            this.chunkHeld = true;
            server.setChunkForced(this.heldChunkX, this.heldChunkZ, true);
        }
    }

    private void releaseChunk(ServerLevel server) {
        if (this.chunkHeld) {
            server.setChunkForced(this.heldChunkX, this.heldChunkZ, false);
            this.chunkHeld = false;
        }
    }

    @Override
    public void remove(@NotNull RemovalReason reason) {
        if (reason.shouldDestroy() && level() instanceof ServerLevel server) {
            releaseChunk(server);
        }
        super.remove(reason);
    }

    // -- Speichern ------------------------------------------------------------------

    @Override
    public CompoundTag saveVehicle() {
        CompoundTag tag = super.saveVehicle();
        tag.putBoolean("deployed", isDeployed());
        tag.putInt("deploy_progress", this.progress);
        tag.putBoolean("chunk_held", this.chunkHeld);
        return tag;
    }

    @Override
    public void loadVehicle(CompoundTag tag) {
        super.loadVehicle(tag);
        setDeployed(tag.getBoolean("deployed"));
        this.progress = Mth.clamp(tag.getInt("deploy_progress"), 0, deployTicks());
        this.lastProgress = this.progress;
        this.chunkHeld = tag.getBoolean("chunk_held");
        this.heldChunkX = getBlockX() >> 4;
        this.heldChunkZ = getBlockZ() >> 4;
    }
}
