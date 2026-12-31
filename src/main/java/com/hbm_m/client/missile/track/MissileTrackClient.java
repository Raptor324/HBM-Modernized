package com.hbm_m.client.missile.track;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.hbm_m.client.ClientWorldFreeze;
import com.hbm_m.client.particle.ReplayEffects;
import com.hbm_m.client.render.missile.MissileRenderHelper;
import com.hbm_m.entity.missile.MissileBaseEntity;
import com.hbm_m.entity.missile.EntityMissileCustom;
import com.hbm_m.particle.nt.ParticleEngineNT;
import com.hbm_m.platform.RenderHooks;
import com.hbm_m.config.ModClothConfig;
import com.hbm_m.missile.track.MissileTrackPose;
import com.hbm_m.network.missile.S2CMissileTrackPacket;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/**
 * Client-side store of server missile tracks (pose + contrail), independent of chunk entity sync.
 */
public final class MissileTrackClient {

    private static final Map<Integer, TrackEntry> TRACKS = new ConcurrentHashMap<>();
    /** Drop track if no packet for this long (ms). Must exceed brief network stalls. */
    private static final long STALE_MS = 15_000L;
    /** Squared distance above which entity sync is too stale vs track pose — use track mesh only. */
    private static final double ENTITY_TRACK_DIVERGENCE_SQ = 4.0D;
    private static final float ENTITY_TRACK_ANGLE_LIMIT = 12.0F;
    /** Max client ticks to extrapolate between server pose packets (TPS spike guard). */
    private static final int MAX_EXTRAPOLATE_TICKS_FACTOR = 4;

    private static int renderFrameId;
    private static double viewerTick = Double.NaN;
    private static int lockedRenderFrameId = -1;
    private static final Map<Integer, Boolean> frameUseTrack = new HashMap<>();

    /** true = идёт экспорт Flashback (состояние на прошлом клиентском тике) — для диагностического лога. */
    private static boolean flashbackExportActive = false;

    private MissileTrackClient() {}

    public static boolean isEnabled() {
        return ModClothConfig.get().enableMissileNetworkTrack;
    }

    public static void onTrack(S2CMissileTrackPacket msg) {
        var timeline = ReplayEffects.sync();
        int sampleTick = timeline == null ? -1 : timeline.consumeMissileTick(msg.worldTick);
        if (!isEnabled()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || !level.dimension().location().equals(msg.dimensionId)) {
            return;
        }
        TRACKS.compute(msg.entityId, (id, existing) -> {
            TrackEntry entry = existing != null ? existing : new TrackEntry(id, msg.dimensionId);
            MissileTrackPose packet = new MissileTrackPose(
                    msg.x, msg.y, msg.z,
                    msg.vx, msg.vy, msg.vz,
                    msg.yaw, msg.pitch,
                    msg.launchFacing,
                    msg.entityTypeId, msg.launchItemId,
                    msg.contrailScale, msg.worldTick,
                    System.nanoTime());
            if (ClientWorldFreeze.isFlashbackReplay()) {
                entry.acceptReplayPose(level, packet, false, sampleTick);
            } else {
                entry.push(packet);
            }
            return entry;
        });
    }

    public static void onStop(int entityId) {
        TRACKS.remove(entityId);
        frameUseTrack.remove(entityId);
    }

    public static void clear() {
        TRACKS.clear();
        MissileNozzleFlare.invalidate();
        frameUseTrack.clear();
        lockedRenderFrameId = -1;
    }

    /**
     * Lock entity vs track render choice for the current frame (before entity pass).
     * Prevents the same missile drawing twice when packets arrive mid-frame during lag.
     */
    public static void beginRenderFrame() {
        var snapshot = ReplayEffects.sync();
        renderFrameId++;
        viewerTick = Double.NaN;
        MissileNozzleFlare.invalidate();
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && isEnabled() && ClientWorldFreeze.isFlashbackReplay()) {
            if (!TRACKS.isEmpty()) viewerTick = ClientWorldFreeze.flashbackViewerTick();
            sampleReplayEntities(level);
            // A replay can deliver new poses without the vanilla tick which drains the NT queue.
            if (snapshot == null) ParticleEngineNT.INSTANCE.flushReplayTrails();
        }
        if (snapshot != null) ParticleEngineNT.INSTANCE.syncReplayEffects(ReplayEffects.tick());
    }

    /**
     * Some recordings have only entity transforms. Flashback can apply a transform before
     * MissileBaseEntity.tick copies it to xOld, or skip that tick altogether. Keep our own
     * endpoints, and retire entity-only entries as soon as the recorded entity disappears.
     */
    private static void sampleReplayEntities(ClientLevel level) {
        TRACKS.values().removeIf(entry -> entry.entitySample
                && (!(level.getEntity(entry.entityId) instanceof MissileBaseEntity m) || !m.isAlive() || !m.isEngineActive()));
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof MissileBaseEntity missile) || missile instanceof EntityMissileCustom
                    || !missile.isAlive() || !missile.isEngineActive()) continue;
            int id = missile.getId();
            TrackEntry entry = TRACKS.get(id);
            if (entry != null && !entry.entitySample
                    && !entry.packetStreamStalled(missile.getX(), missile.getY(), missile.getZ())) continue;
            if (entry != null && entry.curr != null && entry.curr.x() == missile.getX()
                    && entry.curr.y() == missile.getY() && entry.curr.z() == missile.getZ()
                    && entry.curr.yaw() == missile.getYRot() && entry.curr.pitch() == missile.getXRot()) continue;
            var data = MissileRenderHelper.resolveFlightData(missile);
            if (data == null) continue;
            if (entry == null) {
                entry = new TrackEntry(id, level.dimension().location());
                TRACKS.put(id, entry);
            }
            Vec3 v = missile.getDeltaMovement();
            entry.acceptReplayPose(level, new MissileTrackPose(missile.getX(), missile.getY(), missile.getZ(),
                    v.x, v.y, v.z, missile.getYRot(), missile.getXRot(), missile.getLaunchFacing(),
                    BuiltInRegistries.ENTITY_TYPE.getKey(missile.getType()), data.itemId(),
                    missile.getContrailScaleForSync(), level.getGameTime(), System.nanoTime()), true, ReplayEffects.tick());
        }
    }

    public static void tick() {
        if (!isEnabled()) {
            TRACKS.clear();
            return;
        }
        Minecraft mc = Minecraft.getInstance();

        ClientLevel level = mc.level;
        if (level == null) {
            clear(); // Очищаем ракеты, чтобы они не переносились в другую сессию
            return;
        }

        // Мир на паузе (пауза-меню SP, Flashback-реплей на паузе, /tick freeze):
        // поток поз остановлен, но клиентские тики продолжаются. Экстраполяцию
        // выключаем — иначе ракета улетает от записанной траектории, а tickStale
        // заодно удаляет «протухший» трек. Детект общий с NT-частицами:
        // com.hbm_m.client.ClientWorldFreeze. Экспорт Flashback — НЕ пауза:
        // поток поз на всём его прогоне идёт, поэтому frozen здесь false.
        boolean frozen = com.hbm_m.client.ClientWorldFreeze.isWorldFrozen();

        logFlashbackExportStart();

        tickStale(frozen);

        for (TrackEntry entry : TRACKS.values()) {
            entry.tick(level, frozen);
        }
    }

    /**
     * Диагностика старта экспорта Flashback: одним INFO-логом состояние всех
     * треков на входе (поза, скорость, решённый путь рендера). Если ракета
     * всё же не летит в конкретном экспорте, этот лог — первая точка, куда
     * смотреть (признак — chunkBoundary=false при «залипшем» wasTrack).
     */
    private static void logFlashbackExportStart() {
        boolean exporting = com.hbm_m.client.ClientWorldFreeze.isFlashbackExporting();
        if (exporting == flashbackExportActive) {
            return;
        }
        flashbackExportActive = exporting;
        if (!exporting) {
            return;
        }
        StringBuilder sb = new StringBuilder("[Flashback export] start: ").append(TRACKS.size()).append(" missile track(s)");
        int logged = 0;
        for (TrackEntry e : TRACKS.values()) {
            if (e.curr == null) continue;
            if (logged++ == 8) {
                sb.append(" | ...");
                break;
            }
            sb.append(String.format(" | #%d (%.0f,%.0f,%.0f) vy=%.1f chunkBoundary=%b wasTrack=%b launch=%b",
                    e.entityId, e.curr.x(), e.curr.y(), e.curr.z(), e.curr.vy(),
                    e.crossedChunkBoundary, e.wasTrackWorldRender, e.isLaunchPhase()));
        }
        com.hbm_m.main.MainRegistry.LOGGER.info(sb.toString());
    }

    private static void tickStale(boolean frozen) {
        long now = System.currentTimeMillis();
        ClientLevel level = Minecraft.getInstance().level;
        Iterator<Map.Entry<Integer, TrackEntry>> it = TRACKS.entrySet().iterator();
        while (it.hasNext()) {
            TrackEntry entry = it.next().getValue();
            if (level != null && !level.dimension().location().equals(entry.dimensionId)) {
                it.remove();
                continue;
            }
            if (entry.curr == null) {
                continue;
            }
            if (frozen) {
                // Пауза реплея: пакеты не идут, но данные трека считаем «свежими»
                // сколько бы реального времени ни прошло — трек держим до разморозки.
                entry.markFresh(now);
                continue;
            }
            if (now - entry.lastPacketMillis > STALE_MS) {
                it.remove();
            }
        }
    }

    public static Iterable<TrackEntry> entries() {
        return TRACKS.values();
    }

    public static TrackEntry get(int entityId) {
        return TRACKS.get(entityId);
    }

    public static boolean hasActiveTrack(int entityId) {
        return isEnabled() && TRACKS.containsKey(entityId);
    }

    /**
     * Authoritative track mesh (and track contrail) instead of vanilla entity draw.
     * Vanilla only while the client still has a nearby entity in the spawn chunk, or during ascent
     * within view distance — otherwise track (teleport / unloaded entity / far flight).
     */
    public static boolean shouldUseTrackWorldRender(int entityId) {
        if (!isEnabled()) {
            return false;
        }
        TrackEntry entry = TRACKS.get(entityId);
        if (entry == null || entry.curr == null) {
            return false;
        }
        // Never bounce between a packet stream and a replay entity whose previous position was reset.
        if (entry.replay) return true;
        if (lockedRenderFrameId != renderFrameId) {
            lockedRenderFrameId = renderFrameId;
            frameUseTrack.clear();
            for (TrackEntry track : TRACKS.values()) {
                if (track.curr != null) {
                    frameUseTrack.put(track.entityId, resolveUseTrackWorldRender(track));
                }
            }
        }
        Boolean locked = frameUseTrack.get(entityId);
        return locked != null ? locked : resolveUseTrackWorldRender(entry);
    }

    private static boolean resolveUseTrackWorldRender(TrackEntry entry) {
        if (entry.wasTrackWorldRender && entry.crossedChunkBoundary && !entry.isLaunchPhase()) {
            return true;
        }
        return !shouldPreferVanillaEntityRender(entry);
    }

    /**
     * Keep vanilla entity lerp for launch wobble when the client entity is actually present and close.
     * If the entity is unloaded (spectator teleport, tracking range) or far away, track must draw instead.
     */
    public static boolean shouldPreferVanillaEntityRender(TrackEntry entry) {
        if (entry == null || entry.curr == null) {
            return false;
        }
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return false;
        }
        Entity entity = level.getEntity(entry.entityId);
        if (!(entity instanceof com.hbm_m.entity.missile.MissileBaseEntity) || !entity.isAlive()) {
            return false;
        }
        // A replay can restore a projectile from a different instant even inside the launch chunk.
        if (entry.divergesFromTrack(entity.getX(), entity.getY(), entity.getZ(), entity.getYRot(), entity.getXRot())) {
            return false;
        }
        if (!entry.crossedChunkBoundary) return true;
        if (!entry.isLaunchPhase()) {
            return false;
        }
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double dx = entity.getX() - camera.x;
        double dy = entity.getY() - camera.y;
        double dz = entity.getZ() - camera.z;
        double distSq = dx * dx + dy * dy + dz * dz;
        double maxDist = MissileTrackWorldRender.maxSafeRenderDistanceBlocks() * 0.85D;
        return distSq <= maxDist * maxDist;
    }

    public static final class TrackEntry {
        public final int entityId;
        public final ResourceLocation dimensionId;
        private MissileTrackPose prev;
        private MissileTrackPose curr;
        private long lastPacketMillis;

        // Физические координаты для сглаживания (Logical Tick)
        private double x, y, z;
        private double xo, yo, zo;
        private float yaw, pitch;
        private float yRotO, xRotO;

        private double contrailRemainder;
        private int clientTicksSinceUpdate;

        private int spawnChunkX;
        private int spawnChunkZ;
        private boolean crossedChunkBoundary;
        private boolean wasTrackWorldRender;
        private boolean replay;
        private boolean entitySample;
        private float replayFraction;
        private double viewerOffset = Double.NaN;
        private double lastPacketViewerTick = Double.NaN;
        private Vec3 lastEntityPosition;
        private int movesWithoutPacket;

        TrackEntry(int entityId, ResourceLocation dimensionId) {
            this.entityId = entityId;
            this.dimensionId = dimensionId;
        }

        // A recording may contain only the initial mod packet. Count actual changes, never frames:
        // a slow export or a paused timeline must not cause a handoff to a stale entity.
        boolean packetStreamStalled(double x, double y, double z) {
            // Vanilla can keep lerping towards an old target while the replay clock
            // is stopped. Those movements are not evidence of missing packets.
            int tolerance = Math.max(2, ModClothConfig.get().missileTrackInterval + 1);
            if (Math.abs(viewerTick - lastPacketViewerTick) <= tolerance) return false;
            if (lastEntityPosition == null || lastEntityPosition.distanceToSqr(x, y, z) > 1E-12) {
                lastEntityPosition = new Vec3(x, y, z);
                movesWithoutPacket++;
            }
            return movesWithoutPacket > tolerance;
        }

        /** Drive playback from recorded motion, independent of the client tick and its freeze flag. */
        void acceptReplayPose(ClientLevel level, MissileTrackPose pose, boolean fromEntity, int sampleTick) {
            lastPacketMillis = System.currentTimeMillis();
            boolean changedSource = !replay || entitySample != fromEntity;
            replay = true;
            entitySample = fromEntity;
            if (!fromEntity) {
                movesWithoutPacket = 0;
                lastPacketViewerTick = viewerTick;
            }
            long delta = curr == null ? 0 : pose.worldTick() - curr.worldTick();
            boolean reset = changedSource || curr == null || delta < 0
                    || !pose.entityTypeId().equals(curr.entityTypeId())
                    || (!fromEntity && delta > Math.max(4L, 4L * ModClothConfig.get().missileTrackInterval));
            if (!reset) {
                double dx = pose.x() - x, dy = pose.y() - y, dz = pose.z() - z;
                double distanceSq = dx * dx + dy * dy + dz * dz;
                // Replay level time may stay constant between time packets. Deduplicate by pose too.
                if (distanceSq < 1E-12 && pose.yaw() == yaw && pose.pitch() == pitch) {
                    curr = pose;
                    return;
                }
                // Do not connect unrelated snapshots when jumping through an entity-only recording.
                reset = fromEntity && distanceSq > 64.0 * 64.0;
            }
            prev = reset ? null : curr;
            curr = pose;
            replayFraction = -1;
            if (reset) {
                viewerOffset = Double.NaN;
                contrailRemainder = 0;
                syncVisualStateFromPose(pose);
                return;
            }
            xo = x;
            yo = y;
            zo = z;
            yRotO = yaw;
            xRotO = pitch;
            x = pose.x();
            y = pose.y();
            z = pose.z();
            yaw = pose.yaw();
            pitch = pose.pitch();
            tickContrail(level, sampleTick >= 0 ? sampleTick : ReplayEffects.tick());
        }

        void push(MissileTrackPose pose) {
            lastPacketMillis = System.currentTimeMillis();
            long nowNanos = System.nanoTime();

            long elapsed = curr == null ? 0 : pose.worldTick() - curr.worldTick();
            int interval = Math.max(1, ModClothConfig.get().missileTrackInterval);
            if (curr == null || elapsed < 0 || elapsed > (long) MAX_EXTRAPOLATE_TICKS_FACTOR * interval
                    || !pose.entityTypeId().equals(curr.entityTypeId())) {
                // Seek, stale timeline or reused entity ID. Never sweep trails between unrelated poses.
                ChunkPos spawnChunk = new ChunkPos(BlockPos.containing(pose.x(), pose.y(), pose.z()));
                spawnChunkX = spawnChunk.x;
                spawnChunkZ = spawnChunk.z;
                crossedChunkBoundary = false;
                wasTrackWorldRender = false;
                contrailRemainder = 0;
                prev = null;
                syncVisualStateFromPose(pose);
                lockedRenderFrameId = -1;
            } else if (elapsed > 0) {
                prev = curr;
            }
            curr = pose.withReceiveNanos(nowNanos);
            clientTicksSinceUpdate = 0;
        }

        MissileTrackPose latest() {
            return curr;
        }

        /** Пока мир на паузе пакеты не идут: освежаем «свежесть», чтобы tickStale не удалил трек. */
        void markFresh(long nowMillis) {
            this.lastPacketMillis = nowMillis;
        }

        void tick(ClientLevel level, boolean frozen) {
            if (curr == null) {
                return;
            }

            // Replay packets already advanced the endpoints and emitted the swept segment.
            if (replay || frozen) return;

            updateChunkBoundary(level);

            boolean useTrack = shouldUseTrackWorldRender(entityId);
            if (!useTrack) {
                Entity entity = level.getEntity(entityId);
                if (entity != null) {
                    syncVisualStateFromEntity(entity);
                }
                wasTrackWorldRender = false;
                clientTicksSinceUpdate++;
                return;
            }

            if (!wasTrackWorldRender) {
                // Keep the last visible pose on an ordinary handoff. A seek or stale entity must not
                // draw a connecting trail from the old timeline or rotate through the restored pose.
                if (prev == null || divergesFromTrack(x, y, z, yaw, pitch)) {
                    syncVisualStateFromPose(curr);
                }
                contrailRemainder = 0;
            }
            wasTrackWorldRender = true;

            xo = x;
            yo = y;
            zo = z;
            yRotO = yaw;
            xRotO = pitch;

            clientTicksSinceUpdate++;

            int interval = prev == null ? Math.max(1, ModClothConfig.get().missileTrackInterval)
                    : (int) Math.max(1L, curr.worldTick() - prev.worldTick());
            int extrapTicks = Math.min(clientTicksSinceUpdate, interval * MAX_EXTRAPOLATE_TICKS_FACTOR);

            // 1. Предсказываем ГДЕ ракета должна быть прямо сейчас на сервере (Цель)
            double targetX = curr.x() + curr.vx() * extrapTicks;
            double targetY = curr.y() + curr.vy() * extrapTicks;
            double targetZ = curr.z() + curr.vz() * extrapTicks;

            // 2. Добавляем базовую скорость к нашим текущим визуальным координатам
            if (clientTicksSinceUpdate <= extrapTicks) {
                x += curr.vx();
                y += curr.vy();
                z += curr.vz();
            }

            // 3. Мягко "дотягиваем" визуальные координаты до идеальной цели.
            // При ускорении ракета будет сглаживать ошибку предсказания без рывков.
            double lerpPos = 0.33D;
            x = Mth.lerp(lerpPos, x, targetX);
            y = Mth.lerp(lerpPos, y, targetY);
            z = Mth.lerp(lerpPos, z, targetZ);

            // То же самое для вращения
            float targetYaw = curr.yaw();
            float targetPitch = curr.pitch();
            float yawVel = 0;
            float pitchVel = 0;

            if (prev != null) {
                yawVel = Mth.wrapDegrees(curr.yaw() - prev.yaw()) / interval;
                pitchVel = Mth.wrapDegrees(curr.pitch() - prev.pitch()) / interval;

                targetYaw += yawVel * extrapTicks;
                targetPitch += pitchVel * extrapTicks;
            }

            if (clientTicksSinceUpdate <= extrapTicks) {
                yaw += yawVel;
                pitch += pitchVel;
            }

            yaw = Mth.rotLerp(0.33F, yaw, targetYaw);
            pitch = Mth.rotLerp(0.33F, pitch, targetPitch);

            // 4. Генерируем партиклы следа (Контрейлы)
            // Это должно происходить ИМЕННО в тиках для идеально ровного интервала спавна
            if (level != null) {
                tickContrail(level, -1);
            }
        }

        private void updateChunkBoundary(ClientLevel level) {
            if (crossedChunkBoundary) {
                return;
            }
            Entity entity = level.getEntity(entityId);
            double checkX = entity != null && !wasTrackWorldRender ? entity.getX() : x;
            double checkZ = entity != null && !wasTrackWorldRender ? entity.getZ() : z;
            ChunkPos currentChunk = new ChunkPos(BlockPos.containing(checkX, 0.0D, checkZ));
            int chunkX = currentChunk.x;
            int chunkZ = currentChunk.z;
            if (chunkX != spawnChunkX || chunkZ != spawnChunkZ) {
                crossedChunkBoundary = true;
            }
        }

        /** Ascent phase — vanilla entity lerp gives smooth launch like 1.7.10 {@code EntityThrowableInterp}. */
        boolean isLaunchPhase() {
            return curr != null && curr.vy() > 0.0D;
        }

        private boolean divergesFromTrack(double x, double y, double z, float yaw, float pitch) {
            double dx = x - curr.x(), dy = y - curr.y(), dz = z - curr.z();
            return dx * dx + dy * dy + dz * dz > ENTITY_TRACK_DIVERGENCE_SQ
                    || Math.abs(Mth.wrapDegrees(pitch - curr.pitch())) > ENTITY_TRACK_ANGLE_LIMIT
                    || Math.abs(Mth.wrapDegrees(yaw - curr.yaw())) > ENTITY_TRACK_ANGLE_LIMIT;
        }

        private void syncVisualStateFromPose(MissileTrackPose pose) {
            x = xo = pose.x();
            y = yo = pose.y();
            z = zo = pose.z();
            yaw = yRotO = pose.yaw();
            pitch = xRotO = pose.pitch();
        }

        private void syncVisualStateFromEntity(Entity entity) {
            x = xo = entity.getX();
            y = yo = entity.getY();
            z = zo = entity.getZ();
            yaw = yRotO = entity.getYRot();
            pitch = xRotO = entity.getXRot();
        }

        private void tickContrail(ClientLevel level, int replayTick) {
            var facing = curr.launchFacing();
            contrailRemainder = MissileTrackContrail.spawn(level,
                    new MissileVisualPose(xo, yo, zo, MissileVisualPose.orientation(yRotO, xRotO, facing)),
                    new MissileVisualPose(x, y, z, MissileVisualPose.orientation(yaw, pitch, facing)),
                    com.hbm_m.client.render.missile.MissileRenderHelper.resolveFromTrack(curr),
                    curr.contrailScale(), contrailRemainder, replayTick);
        }

        private float replayProgress() {
            if (!Double.isFinite(viewerTick) || entitySample || prev == null
                    || curr.worldTick() - prev.worldTick() != 1) {
                viewerOffset = Double.NaN;
                return Mth.clamp(RenderHooks.getPartialTickRaw(), 0, 1);
            }
            // The editor and the recorded world have different tick origins. A packet
            // can arrive a few frames after the editor crossed a tick boundary. Keep
            // the established origin across that boundary instead of holding a frame
            // and then jumping. Limit prediction to one recorded step.
            if (replayFraction < 0) {
                double offset = curr.worldTick() - Math.floor(viewerTick);
                if (offset != viewerOffset - 1) viewerOffset = offset;
            }
            if (!Double.isFinite(viewerOffset)) return Mth.clamp(RenderHooks.getPartialTickRaw(), 0, 1);
            return (float) Mth.clamp(viewerTick + viewerOffset - curr.worldTick(), 0.0, 2.0);
        }

        public InterpolatedPose interpolate(float partialTick) {
            if (curr == null) {
                return null;
            }

            // Рендер теперь только интерполирует между двумя логическими кадрами клиента (xo -> x)
            // Никакой экстраполяции во время рендера — абсолютная плавность движения (500+ FPS)
            if (replay) {
                // A frozen DeltaTracker reports 1 even while Flashback supplies fractional frames.
                // Keep the last displayed position on pause and never rewind an old segment.
                if (!ClientWorldFreeze.isFlashbackReplayPaused() || ClientWorldFreeze.isFlashbackExporting()) {
                    replayFraction = Math.max(replayFraction, replayProgress());
                } else if (replayFraction < 0) {
                    // Single-step or initial seek while paused. An already displayed frame stays put.
                    replayFraction = 1;
                }
                partialTick = replayFraction;
            }
            double interpX = Mth.lerp(partialTick, xo, x);
            double interpY = Mth.lerp(partialTick, yo, y);
            double interpZ = Mth.lerp(partialTick, zo, z);

            float interpYaw = Mth.rotLerp(partialTick, yRotO, yaw);
            float interpPitch = Mth.rotLerp(partialTick, xRotO, pitch);

            return new InterpolatedPose(
                    curr, prev != null ? prev : curr,
                    interpX, interpY, interpZ, interpYaw, interpPitch);
        }

        /**
         * Текущая экстраполированная позиция трека (логический тик клиента).
         * Используется звуковым движком ({@code MissileSoundEngine}) как поза источника,
         * чтобы звук работал на дистанциях, где ванильная сущность давно выгружена.
         */
        public Vec3 visualPos() {
            return new Vec3(x, y, z);
        }

        /** Позиция трека на предыдущий логический тик — для оценки скорости источника. */
        public Vec3 visualPrevPos() {
            return new Vec3(xo, yo, zo);
        }
    }

    public record InterpolatedPose(
            MissileTrackPose current,
            MissileTrackPose previous,
            double x, double y, double z,
            float yaw, float pitch
    ) {}
}
