package com.hbm_m.explosion;

import com.hbm_m.main.MainRegistry;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntPredicate;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** Opt-in narrow beam, one file per explosion. Never retain world objects in the writer. */
final class CraterGeometryProbe {
    private final int x, y, z, minY;
    private final double dx, dy, dz;
    private final ConcurrentLinkedQueue<String> rows = new ConcurrentLinkedQueue<>();
    private final AtomicInteger segments = new AtomicInteger();
    private final String header;

    static CraterGeometryProbe open(double px, double py, double pz, int minY, int rayCount) {
        String target = System.getProperty("hbm.mk5Probe");
        if (target == null) return null;
        try {
            String[] xyz = target.split(",");
            if (xyz.length != 3) throw new IllegalArgumentException(target);
            return new CraterGeometryProbe(Integer.parseInt(xyz[0]), Integer.parseInt(xyz[1]),
                    Integer.parseInt(xyz[2]), px, py, pz, minY, rayCount);
        } catch (IllegalArgumentException ex) {
            MainRegistry.LOGGER.warn("[MK5-G1] Expected -Dhbm.mk5Probe=x,y,z");
            return null;
        }
    }

    private CraterGeometryProbe(int x, int y, int z, double px, double py, double pz, int minY, int rayCount) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.minY = minY;
        dx = x + .5 - px;
        dy = y + .5 - py;
        dz = z + .5 - pz;
        header = "origin," + px + "," + py + "," + pz + "," + x + "," + y + "," + z + "," + rayCount;
    }

    boolean beam(double a, double b, double c) {
        double projection = a * dx + b * dy + c * dz;
        return projection > 0 && dx * dx + dy * dy + dz * dz - projection * projection <= 1;
    }

    void step(int id, int bx, int by, int bz, double distance, float resistance, double before, double after) {
        if (segments.incrementAndGet() <= 131072)
            rows.add("ray," + id + "," + bx + "," + by + "," + bz + "," + distance + "," + resistance + "," + before + "," + after);
    }

    void blocks(String stage, long key, LevelChunkSection[] sections, IntPredicate mask) {
        int baseX = ChunkPos.getX(key) << 4, baseZ = ChunkPos.getZ(key) << 4;
        if (baseX > x + 2 || baseX + 15 < x - 2 || baseZ > z + 2 || baseZ + 15 < z - 2) return;
        for (int i = Math.max(x - 2, baseX); i <= Math.min(x + 2, baseX + 15); i++)
            for (int k = Math.max(z - 2, baseZ); k <= Math.min(z + 2, baseZ + 15); k++)
                for (int j = Math.max(y - 2, minY); j <= Math.min(y + 2, minY + sections.length * 16 - 1); j++) {
                    int s = (j - minY) >> 4;
                    if (sections[s] == null) continue;
                    var state = sections[s].getBlockState(i & 15, j & 15, k & 15);
                    int index = ((j - minY) << 8) | ((k & 15) << 4) | (i & 15);
                    rows.add(stage + "," + i + "," + j + "," + k + "," + (mask == null ? "-" : mask.test(index))
                            + "," + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()));
                }
    }

    void finish() {
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            try {
                Path dir = Files.createDirectories(Path.of("logs", "crater_profiler"));
                Path output = Files.createTempFile(dir, "geometry-", ".csv");
                try (var writer = Files.newBufferedWriter(output)) {
                    writer.write(header + "," + segments.get() + "\n");
                    for (String row : rows) writer.write(row + "\n");
                }
            } catch (java.io.IOException ex) {
                MainRegistry.LOGGER.warn("[MK5-G1] Cannot save geometry", ex);
            }
        });
    }
}
