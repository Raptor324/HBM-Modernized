package com.hbm_m.mixin;

import com.hbm_m.util.ChunkSaveParallelizer;

import net.minecraft.server.MinecraftServer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Отключает периодический автосейв, пока parallelizer chunk-сейвов в режиме массовой операции
 * ({@link GameTestServerMassSaveMixin} держит его всё время жизни game-test сервера).
 *
 * <p>Game-test сервер тикает без пауз, поэтому ванильный автосейв (каждые 6000 тиков в 1.20.1,
 * {@code ticksUntilAutosave} в 1.21.1) срабатывает каждые несколько секунд, а не раз в пять минут
 * при 20 TPS: в 8-минутном профиле MK5 — около сотни полных сохранений тысяч чанков на серверном
 * потоке. Мир одноразовый и всё равно сохраняется при остановке сервера, поэтому тайминги
 * профилей не должны за него платить. Выгрузка чанков сохраняется как прежде (scheduleUnload →
 * save). Вне массовой операции вызов ванильный.</p>
 *
 * <p>Оба таргета: {@code tickServer} вызывает {@code saveEverything(ZZZ)Z} напрямую (1.20.1 — по
 * {@code tickCount % 6000}, 1.21.1 — по {@code ticksUntilAutosave}); сигнатура одинаковая.</p>
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerAutosaveMixin {

    //? if >=26.1 {
    /*// 26.x: автосейв вынесен из tickServer в приватный autoSave() (ticksUntilAutosave -> this.autoSave()).
    @Redirect(method = "autoSave",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;saveEverything(ZZZ)Z"))
    private boolean hbm$skipAutosaveInMassOp(MinecraftServer server, boolean suppressLog, boolean flush, boolean forced) {
        if (ChunkSaveParallelizer.isMassOperation()) return true;
        return server.saveEverything(suppressLog, flush, forced);
    }
    *///?} else {
    @Redirect(method = "tickServer",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;saveEverything(ZZZ)Z"))
    private boolean hbm$skipAutosaveInMassOp(MinecraftServer server, boolean suppressLog, boolean flush, boolean forced) {
        if (ChunkSaveParallelizer.isMassOperation()) return true;
        return server.saveEverything(suppressLog, flush, forced);
    }
    //?}
}
