package com.hbm_m.client.render.debug;

import com.google.gson.Gson;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.server.level.ServerLevel;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

final class CraterSession {
    final long start = System.nanoTime(), epoch = System.currentTimeMillis();
    final String mode;
    final boolean automatic, dhOnly;
    final Path dir;
    final AtomicLong lost = new AtomicLong();
    private final ArrayBlockingQueue<String> pending = new ArrayBlockingQueue<>(32768);
    private final ConcurrentMap<Long,Integer> colors = new ConcurrentHashMap<>();
    private final AtomicInteger count = new AtomicInteger();
    volatile String reason, status = "Waiting for data";
    volatile boolean full, agentConnected, ended;
    volatile ServerLevel level;
    volatile long lastActivity, sampleAt;
    volatile int rain, loaded, carved, converted;
    private volatile long center;
    private int frames, ticks, events;
    private final Map<String,Integer> methods = new TreeMap<>();

    CraterSession(Path root,String mode) {
        this.mode = mode;
        automatic = mode.equals("auto");
        dhOnly = mode.equals("dh");
        dir = root.resolve("capture_"+epoch+"_"+mode);
    }

    void offer(String row) {
        if (reason != null) return;
        if (count.incrementAndGet()>2_000_000) full = true;
        if (full || !pending.offer(row)) lost.incrementAndGet();
    }

    void agent(String row) {
        if (!dhOnly || !(row.contains("ExplosionNukeRayParallelized.") || row.contains("BlastFeatureWindow.")))
            offer("E"+row);
    }

    void tick(long now,int chunks,int fallout) {
        loaded = chunks;
        var rt = Runtime.getRuntime();
        offer("T"+now+","+chunks+","+fallout+","+(rt.totalMemory()-rt.freeMemory())+"\n");
    }

    void carve(long key,int path) {
        if (carved++ == 0) center = key;
        offer("C"+System.nanoTime()+","+(int)key+","+(int)(key>>32)+",W"+path+"\n");
    }

    void draw(GuiGraphics gfx) {
        long origin = center;
        for (int z=-17;z<=17;z++) for (int x=-17;x<=17;x++) {
            Integer rgb = colors.get(pack((int)origin+x,(int)(origin>>32)+z));
            if (rgb!=null) gfx.fill(42+x*2,71+z*2,44+x*2,73+z*2,rgb);
        }
    }

    private static long pack(int x,int z) { return (x & 0xffffffffL) | ((long)z<<32); }

    private void index(String line) {
        String[] f = line.stripTrailing().split("\t");
        events++;
        if (f.length!=7 || !f[2].equals("0")) return;
        methods.merge(f[3],1,Integer::sum);
        if (!f[6].equals("-1")) return;
        long key = pack(Integer.parseInt(f[4]),Integer.parseInt(f[5]));
        if (colors.isEmpty() && carved==0) center = key;
        if (colors.size()>=65536 && !colors.containsKey(key)) return;
        if (f[3].endsWith(".createFromChunk")) {
            colors.put(key,0xff69d8ae);
            converted++;
        } else if (f[3].contains("addItemTo")) colors.put(key,0xff68bdff);
    }

    Path write() throws Exception {
        Files.createDirectories(dir);
        AutoCloseable jfr = startJfr();
        try (var frame = file("frames.csv","ns"); var tick = file("ticks.csv","ns,chunks,fallout,heapBytes");
             var chunks = file("chunks.csv","ns,x,z,path");var engine = file("engine.csv","ns,stage,rays,waiting,workers,tickets,dimension");
             var trace = file("events.tsv","ns\tthread\tphase\tevent\tx\tz\tdetail"); jfr) {
            while (reason==null || !pending.isEmpty()) {
                String row = pending.poll(200,TimeUnit.MILLISECONDS);
                if (row==null) continue;
                String value = row.substring(1);
                switch (row.charAt(0)) {
                    case 'E' -> { trace.write(value); index(value); }
                    case 'F' -> { frame.write(value); frames++; }
                    case 'T' -> { tick.write(value); ticks++; }
                    case 'M' -> engine.write(value);
                    case 'C' -> {
                        chunks.write(value);
                        String[] f=value.split(",");
                        colors.put(pack(Integer.parseInt(f[1]),Integer.parseInt(f[2])),0xffff9868);
                    }
                }
            }
        }
        var stats = new LinkedHashMap<String,Object>();
        stats.put("mode",mode);
        stats.put("epochMs",epoch);
        stats.put("startNs",start);
        stats.put("reason",reason);
        stats.put("frames",frames);
        stats.put("ticks",ticks);
        stats.put("carved",carved);
        stats.put("agent",agentConnected);
        stats.put("events",events);
        stats.put("lost",lost.get());
        stats.put("methods",methods);
        var gson = new Gson();
        String json = gson.toJson(stats);
        Files.writeString(dir.resolve("capture.json"),json);
        Files.writeString(dir.resolve("summary.md"),"# MK5 × DH · "+mode+"\n\n"+reason+" · "+carved+" chunks · "
                +events+" events · "+lost+" dropped\n\n[Interactive capture](capture.html)\n\n```json\n"+json+"\n```\n");
        Path report = dir.resolve("capture.html");
        try (var input = Objects.requireNonNull(getClass().getResourceAsStream("/mk5/capture.html"));
             var out = Files.newBufferedWriter(report)) {
            String[] template = new String(input.readAllBytes(),StandardCharsets.UTF_8).split("/\\*CAPTURE\\*/");
            out.write(template[0]);
            out.write(json);
            out.write(",rows=[");
            for (String file : List.of("events.tsv","chunks.csv","engine.csv","frames.csv","ticks.csv")) {
                try (var in=Files.newBufferedReader(dir.resolve(file))) {
                    in.readLine();
                    out.write("[");
                    for (String line;(line=in.readLine())!=null;) {
                        out.write(gson.toJson(line));
                        out.write(",");
                    }
                    out.write("],");
                }
            }
            out.write("]");
            out.write(template[1]);
        }
        return report;
    }

    private BufferedWriter file(String name,String header) throws IOException {
        var out=Files.newBufferedWriter(dir.resolve(name));
        out.write(header);
        out.newLine();
        return out;
    }

    private AutoCloseable startJfr() {
        try {
            Class<?> type = Class.forName("jdk.jfr.Recording");
            AutoCloseable r=(AutoCloseable)type.getConstructor().newInstance();
            try {
                type.getMethod("setMaxSize",long.class).invoke(r,128L<<20);
                for (String event:List.of("jdk.ExecutionSample","jdk.GarbageCollection","jdk.GCPhasePause","jdk.ThreadCPULoad","jdk.CPULoad"))
                    type.getMethod("enable",String.class).invoke(r,event);
                type.getMethod("setDestination",Path.class).invoke(r,dir.resolve("recording.jfr"));
                type.getMethod("start").invoke(r);
                return () -> {
                    try (r) { type.getMethod("stop").invoke(r); }
                    catch (Exception ignored) {}
                };
            } catch (Exception e) { r.close(); }
        } catch (Exception | LinkageError ignored) {}
        return () -> {};
    }
}
