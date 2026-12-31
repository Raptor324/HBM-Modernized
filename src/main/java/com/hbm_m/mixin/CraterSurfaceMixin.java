package com.hbm_m.mixin;

//? if neoforge && <26.1 {
/*import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.hbm_m.explosion.BlastFeatureWindow;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.*;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;

// Preserve the original task, including its future and other wrappers. ChunkStep publishes status.
@Mixin(ChunkStep.class)
public abstract class CraterSurfaceMixin {
    @WrapOperation(method = "apply", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/status/ChunkStatusTask;doWork(Lnet/minecraft/world/level/chunk/status/WorldGenContext;Lnet/minecraft/world/level/chunk/status/ChunkStep;Lnet/minecraft/util/StaticCache2D;Lnet/minecraft/world/level/chunk/ChunkAccess;)Ljava/util/concurrent/CompletableFuture;",
            ordinal = 0), require = 1)
    private CompletableFuture<ChunkAccess> hbm$surface(ChunkStatusTask task, WorldGenContext ctx, ChunkStep step,
            StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk, Operation<CompletableFuture<ChunkAccess>> original) {
        if (step.targetStatus() != ChunkStatus.SURFACE || step.blockStateWriteRadius() != 0
                || !BlastFeatureWindow.requested(ctx.level(), chunk.getPos().toLong())
                || ctx.generator().getClass() != NoiseBasedChunkGenerator.class
                || !((NoiseBasedChunkGenerator)ctx.generator()).generatorSettings().is(NoiseGeneratorSettings.OVERWORLD)
                || com.hbm_m.explosion.BlastChunkUtil.serverShuttingDown(ctx.level())
                || net.minecraft.Util.backgroundExecutor().isShutdown())
            return original.call(task, ctx, step, cache, chunk);
        try {
            return CompletableFuture.supplyAsync(() -> {
                BlastFeatureWindow.parallelSurfaces.increment();
                return original.call(task, ctx, step, cache, chunk);
            },
                    net.minecraft.Util.backgroundExecutor()).thenCompose(f -> f);
        } catch (java.util.concurrent.RejectedExecutionException stopping) {
            return original.call(task, ctx, step, cache, chunk);
        }
    }
}
*///?}
