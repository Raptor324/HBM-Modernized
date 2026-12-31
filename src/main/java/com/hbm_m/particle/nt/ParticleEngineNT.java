package com.hbm_m.particle.nt;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.MultiBufferSource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Renders NT particles after weather so mushroom cloud etc. are not clipped by depth.
 * Uses the level render pose stack so effects appear at correct world position (e.g. explosion center).
 */
public class ParticleEngineNT {

    public static final ParticleEngineNT INSTANCE = new ParticleEngineNT();

    // Батчи, отсортированные ОДИН раз при создании частиц.
    private final Map<net.minecraft.client.renderer.RenderType, List<ParticleNT>> particlesByType = new HashMap<>();
    private final List<net.minecraft.client.renderer.RenderType> renderOrderNormal = new ArrayList<>();
    private final List<net.minecraft.client.renderer.RenderType> renderOrderAshes = new ArrayList<>();

    // Очередь для новых частиц. Спасает от ConcurrentModificationException, если частица спавнит другую частицу внутри tick().
    private final List<ParticleNT> newParticles = new ArrayList<>();

    // ═══ Откат таймлайна (реплееры вроде Flashback) ═══
    // Собственный счётчик тиков движка: клиентский gameTime зернистый
    // (ClientboundSetTimePacket раз в 20 тиков), им нельзя резать шлейф.
    private long tickCounter = 0;
    private long lastReplayTrailTick = -1;
    private int lastEffectTick = -1;
    private int youngestCloud = Integer.MAX_VALUE;
    /**
     * Активная граница отката: частицы с spawnTick > cutoff — «будущее»,
     * их удаляем. MAX = нормальный режим. Новые частицы в режиме отката
     * получают spawnTick = cutoff, чтобы шлейф у отмотанной ракеты
     * продолжал строиться и не удалял сам себя.
     */
    private long purgeCutoff = Long.MAX_VALUE;
    private long lastWorldGameTime = Long.MIN_VALUE;
    /** История «тик движка → gameTime» для точного поиска границы отката (~2.7 ч при 20 tps). */
    private static final int GAME_TIME_HISTORY = 200_000;
    private final long[] gameTimeHistory = new long[GAME_TIME_HISTORY];

    /**
     * Раз в клиентский тик ПЕРЕД tick(): записывает мировое время в историю
     * и при уменьшении (реплеер отмотал таймлайн назад) вычисляет границу
     * отката и удаляет частицы «из будущего».
     *
     * @param rewindPurgeAllowed false на время экспорта Flashback: его
     *        setup-отмотка к startTick-40 понижает gameTime (SetTime из
     *        снапшота чанка записи), но поток далее переигрывает окно
     *        ВПЕРЁД — эффекты, пере-доставленные до момента обнаружения
     *        понижения, purge вычистил бы навсегда (их payload остался до
     *        окна, повторной доставки не будет). История и штамп ведутся
     *        как обычно, гасится только сама зачистка.
     */
    public void onWorldGameTime(long gameTime, boolean rewindPurgeAllowed) {
        // Сначала purge-проверка и поиск границы, ПОТОМ штамп: слот текущего тика
        // уже перезаписан отмотанным временем, и скан с него давал всегда
        // cutoff == tickCounter (no-op). Скан ведётся с tickCounter-1 — по истории
        // ДО отмотки; сам слот текущего тика штампуется ниже честным значением.
        if (rewindPurgeAllowed && gameTime < this.lastWorldGameTime) {
            this.purgeCutoff = findRewindCutoff(gameTime);
            purgeFutureParticles();
        }
        this.gameTimeHistory[(int) (this.tickCounter % GAME_TIME_HISTORY)] = gameTime;
        this.lastWorldGameTime = gameTime;
    }

    /** Новейший тик движка, на котором мировое время было <= gameTime. */
    private long findRewindCutoff(long gameTime) {
        long oldest = Math.max(0, this.tickCounter - GAME_TIME_HISTORY + 1);
        // tickCounter-1: слот tickCounter на момент скана ещё не штампован/перезаписан
        // (см. onWorldGameTime) — история прошлого начинается с предыдущего тика.
        for (long e = this.tickCounter - 1; e >= oldest; e--) {
            if (this.gameTimeHistory[(int) (e % GAME_TIME_HISTORY)] <= gameTime) {
                return e;
            }
        }
        return oldest;
    }

    private void purgeFutureParticles() {
        for (List<ParticleNT> list : this.particlesByType.values()) {
            list.removeIf(p -> {
                if (p != null && p.spawnTick > this.purgeCutoff && p.replayStart < 0) {
                    p.remove();
                    return true;
                }
                return false;
            });
        }
        this.newParticles.removeIf(p -> {
            if (p != null && p.spawnTick > this.purgeCutoff && p.replayStart < 0) {
                p.remove();
                return true;
            }
            return false;
        });
    }

    /**
     * Сбор до {@code maxK} живых NukeTorex для света взрыва (RawScreenSpaceLight):
     * в {@code out} кладутся четвёрки (x, y, z, heat), в параллельные массивы —
     * масштаб ({@code NukeTorex.getScale}), возраст в тиках ({@code age}) и
     * максимальный возраст ({@code getMaxAge}). При превышении {@code maxK}
     * приоритет отдаётся самым свежим взрывам (минимальный {@code age}), чтобы
     * активные ударные волны не вытеснялись старыми догорающими грибами
     * (списки батчей отсортированы {@code sortFarToNear} от дальних к ближним).
     */
    public int collectNukeSources(float[] out, float[] outScale, int[] outAgeTicks, int[] outMaxAgeTicks, int maxK) {
        return collectNukeSources(out, outScale, outAgeTicks, outMaxAgeTicks, null, maxK);
    }

    public int collectNukeSources(float[] out, float[] outScale, int[] outAgeTicks, int[] outMaxAgeTicks, int[] outType, int maxK) {
        int n = 0;
        for (List<ParticleNT> list : this.particlesByType.values()) {
            for (int i = 0, size = list.size(); i < size; i++) {
                ParticleNT p = list.get(i);
                if (!(p instanceof NukeTorex t) || p.dead) {
                    continue;
                }
                int slot;
                if (n < maxK) {
                    slot = n++;
                } else {
                    // Evict the oldest tracked source if this explosion is newer
                    int oldestSlot = -1;
                    int oldestAge = t.age;
                    for (int k = 0; k < maxK; k++) {
                        if (outAgeTicks[k] > oldestAge) {
                            oldestAge = outAgeTicks[k];
                            oldestSlot = k;
                        }
                    }
                    if (oldestSlot < 0) {
                        continue;
                    }
                    slot = oldestSlot;
                }
                out[slot * 4] = (float) p.x;
                out[slot * 4 + 1] = (float) p.y;
                out[slot * 4 + 2] = (float) p.z;
                out[slot * 4 + 3] = (float) t.heat;
                outScale[slot] = (float) t.getScale();
                outAgeTicks[slot] = t.age;
                outMaxAgeTicks[slot] = t.getMaxAge();
                if (outType != null) {
                    outType[slot] = t.getNukeType();
                }
            }
        }
        return n;
    }

    /** True if at least one live {@link NukeTorex} mushroom cloud exists in the particle engine. */
    public boolean hasLiveNukeTorex() {
        for (List<ParticleNT> list : this.particlesByType.values()) {
            for (int i = 0, size = list.size(); i < size; i++) {
                ParticleNT p = list.get(i);
                if (p instanceof NukeTorex && !p.dead) {
                    return true;
                }
            }
        }
        return false;
    }

    /** True if at least one live particle should render via the legacy LongRangePipeline path. */
    public boolean hasLegacyRenderableParticles() {
        if (this.particlesByType.isEmpty()) {
            return false;
        }
        boolean skipOffscreenTorex = com.hbm_m.client.render.shader.RawNukeCloudPass.isActive();
        for (List<ParticleNT> list : this.particlesByType.values()) {
            for (int i = 0, size = list.size(); i < size; i++) {
                ParticleNT p = list.get(i);
                if (p == null || p.dead) continue;
                if (skipOffscreenTorex && p instanceof NukeTorex) continue;
                return true;
            }
        }
        return false;
    }

    private final List<NukeTorex> offscreenTorexScratch = new ArrayList<>();

    /**
     * Collects all live {@link NukeTorex} cloudlet and flash quads sorted back-to-front
     * into {@link com.hbm_m.client.render.shader.RawNukeCloudPass} staging buffers.
     */
    public void collectOffscreenNukeQuads(com.hbm_m.client.render.shader.RawNukeCloudPass.QuadSink cloudSink,
                                          com.hbm_m.client.render.shader.RawNukeCloudPass.QuadSink flashSink,
                                          double camX, double camY, double camZ,
                                          org.joml.Vector3f camLeft, org.joml.Vector3f camUp,
                                          org.joml.Vector3f camForward, float partialTick) {
        offscreenTorexScratch.clear();
        for (List<ParticleNT> list : this.particlesByType.values()) {
            for (int i = 0, size = list.size(); i < size; i++) {
                ParticleNT p = list.get(i);
                if (p instanceof NukeTorex torex && !torex.dead) {
                    offscreenTorexScratch.add(torex);
                }
            }
        }
        int n = offscreenTorexScratch.size();
        if (n == 0) {
            return;
        }
        if (n > 1) {
            offscreenTorexScratch.sort((a, b) -> {
                double da = (a.x - camX) * (a.x - camX) + (a.y - camY) * (a.y - camY) + (a.z - camZ) * (a.z - camZ);
                double db = (b.x - camX) * (b.x - camX) + (b.y - camY) * (b.y - camY) + (b.z - camZ) * (b.z - camZ);
                return Double.compare(db, da);
            });
        }
        for (int i = 0; i < n; i++) {
            offscreenTorexScratch.get(i).appendOffscreenQuads(
                    cloudSink, flashSink, camX, camY, camZ, camLeft, camUp, camForward, partialTick);
        }
        offscreenTorexScratch.clear();
    }

    public int collectNukeSources(float[] out, float[] outScale, int maxK) {
        int[] ageScratch = new int[maxK];
        int[] maxAgeScratch = new int[maxK];
        return collectNukeSources(out, outScale, ageScratch, maxAgeScratch, maxK);
    }

    public void add(ParticleNT effect) {
        // This engine draws in world space and knows nothing of Sable ships: a particle born at a
        // ship machine's block position sits in the plot grid, millions of blocks away. The vanilla
        // engine gets the same treatment from Sable itself (ParticleExtension.initialKickOut).
        if (com.hbm_m.compat.sable.SableCompat.isLoaded()) {
            net.minecraft.world.phys.Vec3 world = com.hbm_m.compat.sable.SableCompat.toWorld(effect.level, effect.x, effect.y, effect.z);
            if (world.x != effect.x || world.y != effect.y || world.z != effect.z) {
                // Скорость задана в осях корабля (plot-сетки): без поворота вместе с позицией
                // пламя форсажа на повёрнутом судне улетает не в ту сторону.
                net.minecraft.world.phys.Vec3 motion = com.hbm_m.compat.sable.SableCompat.toWorldVector(
                        effect.level, new net.minecraft.world.phys.Vec3(effect.x, effect.y, effect.z),
                        new net.minecraft.world.phys.Vec3(effect.xd, effect.yd, effect.zd));
                effect.setPos(world.x, world.y, world.z);
                effect.xo = world.x;
                effect.yo = world.y;
                effect.zo = world.z;
                effect.xd = motion.x;
                effect.yd = motion.y;
                effect.zd = motion.z;
            }
        }
        // В нормальном режиме = текущий тик; в режиме отката новые частицы
        // (шлейф у отмотанной ракеты) штампуются границей и выживают.
        effect.spawnTick = Math.min(this.tickCounter, this.purgeCutoff);
        // Повторная доставка пакета (реплеер перематывает таймлайн и отыгрывает
        // пакеты заново; дубликат от сервера) не должна наслаивать второй гриб:
        // помеченные ReplaceOnRespawn эффекты заменяют старый экземпляр своего
        // класса поблизости вместо наложения.
        if (effect instanceof ReplaceOnRespawn) {
            double rr = 32 * 32;
            newParticles.removeIf(p -> p.getClass() == effect.getClass()
                    && net.minecraft.util.Mth.lengthSquared(p.x - effect.x, p.y - effect.y, p.z - effect.z) <= rr);
            for (List<ParticleNT> list : this.particlesByType.values()) {
                for (int i = list.size() - 1; i >= 0; i--) {
                    ParticleNT p = list.get(i);
                    if (p == null || p.getClass() != effect.getClass()) continue;
                    double dx = p.x - effect.x, dy = p.y - effect.y, dz = p.z - effect.z;
                    if (dx * dx + dy * dy + dz * dz <= rr) {
                        p.remove();
                        list.remove(i);
                    }
                }
            }
        }
        if (effect.replayStart >= 0) lastEffectTick = -1;
        this.newParticles.add(effect);
    }

    /**
     * Изолированный BufferSource движка: NT-частицы не должны флашиться
     * через общий bufferSource (внутри DH-прохода чужие батчи улетели бы
     * в DH FBO, а с ним — в композит).
     */
    public static synchronized MultiBufferSource.BufferSource buffer() {
        return com.hbm_m.platform.RenderHooks.PrivateBuffer.PARTICLES.get();
    }

    public void clear() {
        SignalFlareNT.clearTracked();
        this.particlesByType.clear();
        this.renderOrderNormal.clear();
        this.renderOrderAshes.clear();
        this.newParticles.clear();
        this.lastReplayTrailTick = -1;
        lastEffectTick = -1;
        youngestCloud = Integer.MAX_VALUE;
        this.purgeCutoff = Long.MAX_VALUE;
        this.lastWorldGameTime = Long.MIN_VALUE;
    }

    public void clearReplayEffects() {
        for (List<ParticleNT> list : particlesByType.values()) {
            list.removeIf(p -> p instanceof MissileTrailNT || p instanceof NukeTorex);
        }
        newParticles.removeIf(p -> p instanceof MissileTrailNT || p instanceof NukeTorex);
        lastReplayTrailTick = -1;
        lastEffectTick = -1;
        youngestCloud = Integer.MAX_VALUE;
    }

    /** The first client tick of export can come after the snapshot's packets. */
    public void clearForExport() {
        List<ParticleNT> recorded = new ArrayList<>();
        for (List<ParticleNT> list : particlesByType.values()) {
            for (ParticleNT p : list) if (p.replayStart >= 0 && !p.dead) recorded.add(p);
        }
        for (ParticleNT p : newParticles) if (p.replayStart >= 0 && !p.dead) recorded.add(p);
        clear();
        newParticles.addAll(recorded);
    }

    /** Flashback may deliver an entire snapshot without ticking the client. */
    public void syncReplayEffects(int tick) {
        if (tick < 0) return;
        if (tick != lastEffectTick) {
            newParticles.removeIf(p -> {
                if (p.replayStart < 0) return false;
                if (!p.dead) batch(p);
                return true;
            });
            youngestCloud = Integer.MAX_VALUE;
            for (List<ParticleNT> list : particlesByType.values()) {
                list.removeIf(p -> {
                    if (p.replayStart < 0) return false;
                    p.advanceReplay(tick);
                    if (!p.dead && p instanceof NukeTorex) youngestCloud = Math.min(youngestCloud, p.age);
                    return p.dead;
                });
            }
            // Hot trails can expire during catch-up and leave vapor in the queue.
            newParticles.removeIf(p -> {
                if (!(p instanceof MissileVaporContrailNT) || p.replayStart < 0) return false;
                p.advanceReplay(tick);
                if (!p.dead) batch(p);
                return true;
            });
            lastEffectTick = tick;
        }
        long elapsed = youngestCloud * 50L;
        com.hbm_m.powerarmor.ModEventHandlerClient.flashTimestamp =
                elapsed < com.hbm_m.powerarmor.ModEventHandlerClient.FLASH_DURATION
                        ? System.currentTimeMillis() - elapsed : 0;
    }

    /** Живые частицы (батчи + очередь новых) — для диагностического лога экспорта. */
    public int countParticles() {
        int n = this.newParticles.size();
        for (List<ParticleNT> list : this.particlesByType.values()) {
            n += list.size();
        }
        return n;
    }

    public void render(MultiBufferSource.BufferSource buffer, Camera camera, float partialTick, PoseStack levelPoseStack) {
        renderBatches(this.renderOrderNormal, buffer, camera, partialTick, levelPoseStack);
        renderBatches(this.renderOrderAshes, buffer, camera, partialTick, levelPoseStack);
    }

    /**
     * Фильтр near/far по квадрату дистанции до камеры (без лямбд: горячий
     * путь кадра, аллокация Predicate с захватом camPos на каждый вызов
     * давала постоянный GC churn).
     *
     * @param splitSq  граница в квадрате блоков
     * @param renderFar true = рисовать частицы ДАЛЬЕ границы (d² > splitSq),
     *                  false = БЛИЖЕ (d² <= splitSq)
     */
    private static boolean isNearBucket(ParticleNT p, double camX, double camY, double camZ, double splitDist, double splitSq) {
        double dx = p.x - camX, dy = p.y - camY, dz = p.z - camZ;
        double distSq = dx * dx + dy * dy + dz * dz;
        double r = p.getBoundingRadius();
        if (r <= 0.0) {
            return distSq <= splitSq;
        }
        double maxReach = splitDist - r;
        return maxReach > 0.0 && distSq <= maxReach * maxReach;
    }

    public boolean hasParticlesInBucket(Camera camera, double splitSq, boolean renderFar) {
        if (camera == null || this.particlesByType.isEmpty()) {
            return false;
        }
        boolean skipOffscreenTorex = com.hbm_m.client.render.shader.RawNukeCloudPass.isActive();
        double cx = camera.getPosition().x;
        double cy = camera.getPosition().y;
        double cz = camera.getPosition().z;
        double splitDist = Math.sqrt(splitSq);
        for (List<ParticleNT> list : this.particlesByType.values()) {
            for (int i = 0, size = list.size(); i < size; i++) {
                ParticleNT p = list.get(i);
                if (skipOffscreenTorex && p instanceof NukeTorex) {
                    continue;
                }
                boolean near = isNearBucket(p, cx, cy, cz, splitDist, splitSq);
                if (near != renderFar) {
                    return true;
                }
            }
        }
        return false;
    }

    public void renderFiltered(MultiBufferSource.BufferSource buffer, Camera camera, float partialTick, PoseStack levelPoseStack, double splitSq, boolean renderFar) {
        double cx = camera.getPosition().x;
        double cy = camera.getPosition().y;
        double cz = camera.getPosition().z;
        renderBatchesFiltered(this.renderOrderNormal, buffer, camera, partialTick, levelPoseStack, cx, cy, cz, splitSq, renderFar);
        renderBatchesFiltered(this.renderOrderAshes, buffer, camera, partialTick, levelPoseStack, cx, cy, cz, splitSq, renderFar);
    }

    private void renderBatches(List<net.minecraft.client.renderer.RenderType> order, MultiBufferSource.BufferSource buffer, Camera camera, float partialTick, PoseStack levelPoseStack) {
        // Межбатчевый порядок тоже динамический: батчи (типы = разные
        // текстуры/частицы гриба — кольца, ножка, шляпка) рисуются от дальних
        // к ближним относительно камеры, а не в порядке регистрации.
        List<net.minecraft.client.renderer.RenderType> ordered = orderDistanceSorted(order, camera);
        for (int i = 0, size = ordered.size(); i < size; i++) {
            net.minecraft.client.renderer.RenderType type = ordered.get(i);
            List<ParticleNT> list = this.particlesByType.get(type);
            if (list == null || list.isEmpty()) continue;

            if (list.get(0) instanceof com.hbm_m.client.particle.ParticleSpentCasing) {
                com.hbm_m.client.particle.ParticleSpentCasing.renderBatch(list, camera, partialTick, 0.0D, false, false);
                continue;
            }

            // Порядок отрисовки ВНУТРИ батча: от дальних к ближним (painter).
            // sortOnUpload у наших RenderType выключен (нестабилен в модпаке —
            // «Sorting state uninitialized»), поэтому порядок квайдов задаём
            // сами — сортировкой частиц. Данные почти отсортированы между
            // кадрами (частицы движутся медленно), TimSort почти O(n).
            sortFarToNear(list, camera);

            boolean skipOffscreenTorex = com.hbm_m.client.render.shader.RawNukeCloudPass.isActive();
            VertexConsumer consumer = null;
            for (int j = 0, lSize = list.size(); j < lSize; j++) {
                ParticleNT p = list.get(j);
                if (skipOffscreenTorex && p instanceof NukeTorex) continue;
                if (consumer == null) consumer = buffer().getBuffer(type);
                p.render(consumer, camera, partialTick, levelPoseStack);
            }
        }
    }

    private void renderBatchesFiltered(List<net.minecraft.client.renderer.RenderType> order, MultiBufferSource.BufferSource buffer, Camera camera, float partialTick, PoseStack levelPoseStack,
                                       double camX, double camY, double camZ, double splitSq, boolean renderFar) {
        List<net.minecraft.client.renderer.RenderType> ordered = orderDistanceSorted(order, camera);
        boolean skipOffscreenTorex = com.hbm_m.client.render.shader.RawNukeCloudPass.isActive();
        for (int i = 0, size = ordered.size(); i < size; i++) {
            net.minecraft.client.renderer.RenderType type = ordered.get(i);
            List<ParticleNT> list = this.particlesByType.get(type);
            if (list == null || list.isEmpty()) continue;

            if (list.get(0) instanceof com.hbm_m.client.particle.ParticleSpentCasing) {
                com.hbm_m.client.particle.ParticleSpentCasing.renderBatch(list, camera, partialTick, splitSq, true, renderFar);
                continue;
            }

            sortFarToNear(list, camera);

            double splitDist = Math.sqrt(splitSq);
            VertexConsumer consumer = null;
            for (int j = 0, lSize = list.size(); j < lSize; j++) {
                ParticleNT p = list.get(j);
                if (skipOffscreenTorex && p instanceof NukeTorex) continue;
                boolean near = isNearBucket(p, camX, camY, camZ, splitDist, splitSq);
                if (near == renderFar) continue;
                if (consumer == null) consumer = buffer().getBuffer(type);
                p.render(consumer, camera, partialTick, levelPoseStack);
            }
        }
    }

    /**
     * Копия списка типов, отсортированная по дистанции центроида частиц
     * батча от камеры (дальние раньше). Типы без живых частиц — в конец.
     */
    private List<net.minecraft.client.renderer.RenderType> orderDistanceSorted(List<net.minecraft.client.renderer.RenderType> order, Camera camera) {
        int size = order.size();
        if (size <= 1) {
            return order;
        }
        double cx = camera.getPosition().x;
        double cy = camera.getPosition().y;
        double cz = camera.getPosition().z;
        double[] dists = new double[size];
        Integer[] indices = new Integer[size];
        for (int i = 0; i < size; i++) {
            dists[i] = batchDistance(order.get(i), cx, cy, cz);
            indices[i] = i;
        }
        java.util.Arrays.sort(indices, (a, b) -> Double.compare(dists[b], dists[a]));
        List<net.minecraft.client.renderer.RenderType> sorted = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            sorted.add(order.get(indices[i]));
        }
        return sorted;
    }

    /** Дистанция центроида частиц батча от камеры; MAX для пустых батчей. */
    private double batchDistance(net.minecraft.client.renderer.RenderType type, double cx, double cy, double cz) {
        List<ParticleNT> list = this.particlesByType.get(type);
        if (list == null || list.isEmpty()) {
            return Double.MAX_VALUE;
        }
        double sx = 0, sy = 0, sz = 0;
        for (int i = 0, size = list.size(); i < size; i++) {
            ParticleNT p = list.get(i);
            sx += p.x;
            sy += p.y;
            sz += p.z;
        }
        double n = list.size();
        double dx = sx / n - cx;
        double dy = sy / n - cy;
        double dz = sz / n - cz;
        return dx * dx + dy * dy + dz * dz;
    }

    /** Сортировка частиц батча от дальних к ближним относительно камеры. */
    private static void sortFarToNear(List<ParticleNT> list, Camera camera) {
        double cx = camera.getPosition().x;
        double cy = camera.getPosition().y;
        double cz = camera.getPosition().z;
        list.sort((a, b) -> {
            double da = (a.x - cx) * (a.x - cx) + (a.y - cy) * (a.y - cy) + (a.z - cz) * (a.z - cz);
            double db = (b.x - cx) * (b.x - cx) + (b.y - cy) * (b.y - cy) + (b.z - cz) * (b.z - cz);
            return Double.compare(db, da);
        });
    }

    public void renderFlashOnly(MultiBufferSource.BufferSource buffer, Camera camera, float partialTick, PoseStack levelPoseStack) {
        boolean skipOffscreenTorex = com.hbm_m.client.render.shader.RawNukeCloudPass.isActive();
        for (List<ParticleNT> list : this.particlesByType.values()) {
            if (list.isEmpty()) continue;
            for (int i = 0, size = list.size(); i < size; i++) {
                ParticleNT p = list.get(i);
                if (skipOffscreenTorex && p instanceof NukeTorex) continue;
                p.renderFlashOnly(buffer, camera, partialTick, levelPoseStack);
            }
        }
    }

    public void renderFlashOnlyFiltered(MultiBufferSource.BufferSource buffer, Camera camera, float partialTick, PoseStack levelPoseStack, java.util.function.Predicate<ParticleNT> filter) {
        for (List<ParticleNT> list : this.particlesByType.values()) {
            if (list.isEmpty()) continue;
            for (int i = 0, size = list.size(); i < size; i++) {
                ParticleNT p = list.get(i);
                if (!filter.test(p)) continue;
                p.renderFlashOnly(buffer, camera, partialTick, levelPoseStack);
            }
        }
    }

    public java.util.Map<net.minecraft.client.renderer.RenderType, List<ParticleNT>> debugBatches() {
        return this.particlesByType;
    }

    public boolean renderNukeTorexForMask(VertexConsumer consumer, Camera camera, float partialTick,
                                          double splitSq, boolean filterByDistance, boolean renderFar) {
        double cx = camera.getPosition().x;
        double cy = camera.getPosition().y;
        double cz = camera.getPosition().z;
        double splitDist = filterByDistance ? Math.sqrt(splitSq) : 0.0;
        boolean drewAny = false;
        for (List<ParticleNT> list : this.particlesByType.values()) {
            if (list.isEmpty()) continue;
            for (int i = 0, size = list.size(); i < size; i++) {
                ParticleNT p = list.get(i);
                if (!(p instanceof NukeTorex torex) || torex.dead) continue;
                if (filterByDistance) {
                    boolean near = isNearBucket(p, cx, cy, cz, splitDist, splitSq);
                    if (near == renderFar) continue;
                }
                torex.renderCloudletsForMask(consumer, camera, partialTick);
                drewAny = true;
            }
        }
        return drewAny;
    }

    private void batch(ParticleNT particle) {
        var type = particle.getRenderType();
        if (type == null) return;
        List<ParticleNT> list = this.particlesByType.get(type);
        if (list == null) {
            list = new ArrayList<>();
            this.particlesByType.put(type, list);
            (particle instanceof ParticleAshesNT ? this.renderOrderAshes : this.renderOrderNormal).add(type);
        }
        list.add(particle);
    }

    /**
     * Flashback may advance the recording without running the client pre-tick. Only advance
     * existing trails when a new segment actually arrived and no ordinary NT tick ran.
     * Other effects retain their normal pause, queue and rewind behavior.
     */
    public void flushReplayTrails() {
        boolean segment = false;
        for (ParticleNT p : newParticles) {
            if (p instanceof MissileContrailNT && !p.dead) {
                segment = true;
                break;
            }
        }
        if (!segment) return;
        if (lastReplayTrailTick == tickCounter) {
            for (List<ParticleNT> list : particlesByType.values()) {
                list.removeIf(p -> {
                    if (!(p instanceof MissileTrailNT)) return false;
                    if (!p.dead) p.tick();
                    return p.dead;
                });
            }
        }
        lastReplayTrailTick = tickCounter;
        newParticles.removeIf(p -> {
            if (!(p instanceof MissileTrailNT)) return false;
            if (!p.dead) batch(p);
            return true;
        });
    }

    public void tick() {
        this.tickCounter++;
        if (this.tickCounter >= this.purgeCutoff) this.purgeCutoff = Long.MAX_VALUE;

        if (!this.newParticles.isEmpty()) {
            for (int i = 0, size = this.newParticles.size(); i < size; i++) {
                ParticleNT p = this.newParticles.get(i);
                if (p != null && !p.dead) batch(p);
            }
            this.newParticles.clear();
        }

        // 2. Тикаем все батчи (in-place очистка мертвых частиц, как у вас и было, но теперь без сложных сдвигов массивов)
        for (List<ParticleNT> list : this.particlesByType.values()) {
            if (list.isEmpty()) continue;

            int alive = 0;
            int originalSize = list.size();

            for (int i = 0; i < originalSize; i++) {
                ParticleNT particle = list.get(i);
                if (particle == null) continue;

                if (particle.replayStart < 0) particle.tick();

                if (!particle.dead) {
                    list.set(alive++, particle);
                }
            }

            if (originalSize > alive) {
                list.subList(alive, originalSize).clear();
            }
        }
    }
}
