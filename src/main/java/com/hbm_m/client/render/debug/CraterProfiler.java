package com.hbm_m.client.render.debug;

import com.hbm_m.entity.ModEntities;
import com.hbm_m.explosion.ExplosionNukeRayParallelized;
import com.hbm_m.main.MainRegistry;
import dev.architectury.event.events.common.TickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerLevel;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Client and integrated-server recorder. The agent only sees a bootstrap Consumer. */
public final class CraterProfiler implements ExplosionNukeRayParallelized.CaptureObserver {
    private static volatile CraterSession active;
    private static volatile String armed;
    private static volatile boolean overlay;
    private static Path root;
    private static java.lang.reflect.Method listener;
    private static volatile long frameNs;
    private static long lastFrame;
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r,"MK5 capture export");
        t.setDaemon(true);
        return t;
    });

    public static void install() {
        root = Minecraft.getInstance().gameDirectory.toPath().resolve("logs/crater_profiler").toAbsolutePath().normalize();
        try {
            listener = Class.forName("mk5trace.TraceSink",true,null).getMethod("listen",Consumer.class);
        } catch (ReflectiveOperationException | LinkageError ignored) {}
        TickEvent.SERVER_POST.register(server -> {
            CraterSession s = active;
            if (s == null || server.isDedicatedServer()) return;
            ServerLevel level = s.level == null ? server.overworld() : s.level;
            long now = System.nanoTime();
            int rain = s.rain;
            if (now >= s.sampleAt) {
                rain = level.getEntities(ModEntities.NUKE_FALLOUT_RAIN.get(), e -> true).size();
                s.rain = rain;
                s.sampleAt = now + 1_000_000_000L;
            }
            s.tick(now,level.getChunkSource().getLoadedChunksCount(),rain);
            if (rain > 0) s.lastActivity = now;
            if (s.automatic && s.ended && now-s.lastActivity >= 60_000_000_000L) stop(s,"settled");
        });
    }

    private static void notifyUser(String message) {
        MainRegistry.LOGGER.info("[CraterProfiler] {}", message);
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.player != null) mc.player.displayClientMessage(Component.literal("[MK5] "+message),false);
        });
    }

    public static synchronized void key(boolean shift, boolean control, boolean alt) {
        if (alt) {
            IO.execute(() -> {
                try (var dirs = Files.list(root)) {
                    var path = dirs.map(p -> p.resolve("capture.html")).filter(Files::isRegularFile)
                            .max(Comparator.naturalOrder()).orElseThrow();
                    Minecraft.getInstance().execute(() -> com.hbm_m.platform.Mk5BenchWorld.openReport(path));
                } catch (Exception e) { notifyUser("No saved capture"); }
            });
            return;
        }
        if (control && !shift) {
            overlay = !overlay;
            notifyUser("HUD "+(overlay ? "on" : "off"));
            return;
        }
        if (active != null) { stop(active,"manual"); return; }
        if (armed != null) {
            armed = null;
            ExplosionNukeRayParallelized.captureObserver = null;
            notifyUser("Disarmed");
        } else if (shift && !control) {
            armed = "auto";
            ExplosionNukeRayParallelized.captureObserver = new CraterProfiler();
            notifyUser("Waiting for the next local MK5");
        } else start(control ? "dh" : "manual");
    }

    private static synchronized void start(String mode) {
        if (active != null) return;
        armed = null;
        CraterSession s = new CraterSession(root,mode);
        if (listener != null) {
            try {
                listener.invoke(null,(Consumer<String>)s::agent);
                s.agentConnected = true;
            } catch (ReflectiveOperationException e) { MainRegistry.LOGGER.warn("MK5 agent unavailable",e); }
        }
        active = s;
        ExplosionNukeRayParallelized.captureObserver = new CraterProfiler();
        IO.execute(() -> {
            try {
                Path report = s.write();
                MainRegistry.LOGGER.info("[CraterProfiler] Exported {}", report);
                Minecraft mc = Minecraft.getInstance();
                mc.execute(() -> {
                    if (mc.player != null) mc.player.displayClientMessage(Component.literal("[MK5] "+report.getParent().getFileName()+" · Open report")
                        .withStyle(Style.EMPTY.withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_FILE, report.toString()))), false);
                });
            } catch (Exception | LinkageError e) {
                MainRegistry.LOGGER.error("Crater capture export failed",e);
                stop(s,"export error");
                notifyUser("Export failed. See latest.log");
            }
        });
        notifyUser("Recording "+mode+(s.agentConnected ? " + agent" : " (no DH agent)"));
    }

    private static synchronized void stop(CraterSession s,String reason) {
        if (s == null || active != s) return;
        active = null;
        ExplosionNukeRayParallelized.captureObserver = null;
        if (listener != null) try { listener.invoke(null,(Object)null); }
        catch (ReflectiveOperationException e) { MainRegistry.LOGGER.warn("MK5 detach failed",e); }
        s.reason = reason;
        s.level = null;
        notifyUser("Saving capture · "+reason);
    }

    public static synchronized void disconnect() {
        armed = null;
        overlay = false;
        stop(active,"disconnect");
        ExplosionNukeRayParallelized.captureObserver = null;
    }

    @Override public void update(ServerLevel level,String stage,int rays,int waiting,int workers,int tickets) {
        if (level.getServer().isDedicatedServer()) return;
        if ("start".equals(stage) && armed != null) {
            synchronized (CraterProfiler.class) { if (armed != null) start("auto"); }
        }
        CraterSession s = active;
        if (s == null || s.dhOnly) return;
        s.level = level;
        s.lastActivity = System.nanoTime();
        s.ended = !stage.equals("start") && !stage.equals("progress");
        s.status = stage+" · rays "+rays+" · wait "+waiting+" · workers "+workers+" · tickets "+tickets;
        s.offer("M"+s.lastActivity+","+stage+","+rays+","+waiting+","+workers+","+tickets+","+level.dimension()+"\n");
        if (stage.equals("watchdog") || stage.equals("failed")) stop(s,stage);
    }

    @Override public void chunk(ServerLevel level,long key,int path) {
        CraterSession s = active;
        if (s != null && !s.dhOnly) s.carve(key,path);
    }

    public static void frame() {
        CraterSession s = active;
        if (s == null && !overlay) return;
        long now = System.nanoTime();
        frameNs = now-lastFrame;
        lastFrame = now;
        if (s == null) return;
        s.offer("F"+now+"\n");
        if (s.full || now-s.start > 1_800_000_000_000L) stop(s,"capture limit");
    }

    public static void draw(GuiGraphics gfx) {
        if (!overlay) return;
        var font = Minecraft.getInstance().font;
        CraterSession s = active;
        int w = Math.min(290,gfx.guiWidth()-6);
        gfx.fill(3,3,w+3,s == null ? 19 : 105,0xc0111822);
        String state = s == null ? armed == null ? "F10 record" : "armed" : s.mode+" "+(System.nanoTime()-s.start)/1_000_000_000L+"s";
        gfx.drawString(font,"MK5 "+state+" · "+(frameNs/1000000)+" ms",7,7,0xff85eeee,false);
        if (s == null) return;
        gfx.drawString(font,font.plainSubstrByWidth(s.status,w-7),7,19,0xffffffff,false);
        gfx.drawString(font,"Carved "+s.carved+" · DH "+(s.agentConnected ? s.converted : "n/a")+" · lost "+s.lost,7,30,0xffeeeeee,false);
        gfx.drawString(font,"Chunks "+s.loaded+" · fallout "+s.rain,84,48,0xffffffff,false);
        gfx.drawString(font,"W0 / W1",84,62,0xffff9868,false);
        gfx.drawString(font,"DH queue",84,74,0xff68bdff,false);
        gfx.drawString(font,"DH convert",84,86,0xff69d8ae,false);
        s.draw(gfx);
    }
}
