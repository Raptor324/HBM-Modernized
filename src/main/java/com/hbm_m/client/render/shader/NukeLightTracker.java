package com.hbm_m.client.render.shader;

import com.hbm_m.client.ClientWorldFreeze;
import com.hbm_m.client.missile.track.MissileNozzleFlare;
import com.hbm_m.client.render.IrisShadowBatchCollector;
import com.hbm_m.particle.nt.ParticleEngineNT;
import com.hbm_m.platform.RenderHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Tracks nuclear explosion sources and calculates continuous explosion physics.
 * Decouples explosion particle tracking and physics simulation from OpenGL rendering.
 *
 * <p>Computes continuous explosion age directly from each {@code NukeTorex}'s tick age
 * plus the render frame's {@code partialTick} (frozen cleanly when the world is paused
 * or tick-frozen via {@link ClientWorldFreeze#isWorldFrozen()}). Computes Sedov-Taylor
 * shockwave expansion, dynamic fireball ascent, and continuous heat curves.</p>
 */
public final class NukeLightTracker {

    private NukeLightTracker() {}

    /** Maximum simultaneous explosion light sources (must match screen_space_light.fsh arrays). */
    public static final int MAX_SOURCES = 8;

    /** Maximum simultaneous ballistic missile exhaust point lights (must match screen_space_light.fsh). */
    public static final int MAX_MISSILE_LIGHTS = 16;

    /** Base radius (blocks) for a scale=1.0 flying ballistic missile exhaust light. */
    private static final float MISSILE_LIGHT_BASE_RADIUS = 14.0F;

    /** Unit light radius, blocks: per-source radius = R_UNIT * scale * radiusScale. */
    public static final float R_UNIT = 768.0F;

    /** Heat scale normalization constant. */
    public static final float HEAT_SCALE = 50.0F;

    /** Base vertical lift for the light source, blocks. */
    public static final float LIGHT_SOURCE_LIFT = 42.0F;

    /** Current frame light sources: 4-tuples (x, y + dynamicLift, z, heat). */
    private static final float[] sources = new float[MAX_SOURCES * 4];

    /** Mushroom cloud scales of sources (NukeTorex.getScale). */
    private static final float[] srcScale = new float[MAX_SOURCES];

    /** Per-source tick ages (NukeTorex.age). */
    private static final int[] srcAgeTicks = new int[MAX_SOURCES];

    /** Per-source maximum tick ages (NukeTorex.getMaxAge). */
    private static final int[] srcMaxAgeTicks = new int[MAX_SOURCES];

    /** Per-source explosion type (0 = standard, 1 = balefire green, 2 = rainbow/special). */
    private static final int[] srcType = new int[MAX_SOURCES];

    /** Per-source core bounce tint RGB for internal cloud under-lighting. */
    private static final float[] srcCoreTint = new float[MAX_SOURCES * 3];

    /** Per-source world light tint multiplier RGB for screen_space_light.fsh. */
    private static final float[] srcLightTint = new float[MAX_SOURCES * 3];

    /** Per-source light radius. */
    private static final float[] srcRadius = new float[MAX_SOURCES];

    /** Continuous shockwave parameters: pairs (radius blocks, fade [0..1]). */
    private static final float[] srcShock = new float[MAX_SOURCES * 2];

    /** Extra per-source parameters: 4-tuples (ageSec, scale, groundY, flashPulse). */
    private static final float[] srcExtra = new float[MAX_SOURCES * 4];

    /** Ballistic missile exhaust lights: 4-tuples (x, y, z, radius). */
    private static final float[] missileLights = new float[MAX_MISSILE_LIGHTS * 4];

    /** Ballistic missile exhaust colors: 4-tuples (linear R, G, B, intensity). */
    private static final float[] missileColors = new float[MAX_MISSILE_LIGHTS * 4];

    /** Scratch distance-squared array for keeping the closest MAX_MISSILE_LIGHTS missiles. */
    private static final double[] missileDistSq = new double[MAX_MISSILE_LIGHTS];

    private static int sourceCount;
    private static int missileLightCount;
    private static float timeSeconds;
    private static float lastUnfrozenPartialTick;
    private static long lastCollectedRenderFrame = -1L;

    public static float radiusScale() {
        return com.hbm_m.config.ModClothConfig.get().graphicEffects.nukeLightRadiusScale;
    }

    /**
     * Collects live nuclear explosion sources from {@link ParticleEngineNT} and
     * computes continuous tick-interpolated age and shockwave parameters.
     * Memoized per {@link IrisShadowBatchCollector#renderFrame()} so multiple
     * passes in the same frame do not rescan particles or recompute curves.
     *
     * @return count of active explosion sources
     */
    public static int collectAndTrackSources() {
        long frame = IrisShadowBatchCollector.renderFrame();
        if (frame > 0 && frame == lastCollectedRenderFrame) {
            return sourceCount;
        }
        lastCollectedRenderFrame = frame;
        sourceCount = ParticleEngineNT.INSTANCE.collectNukeSources(
                sources, srcScale, srcAgeTicks, srcMaxAgeTicks, srcType, MAX_SOURCES);
        float partialTick = resolvePartialTick();
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            timeSeconds = ((level.getGameTime() % 100_000L) + partialTick) / 20.0F;
        }
        if (sourceCount > 0) {
            updateContinuousSources(partialTick);
        }
        collectMissileLights(level, RenderHooks.getPartialTick());
        return sourceCount;
    }

    private static void collectMissileLights(ClientLevel level, float partialTick) {
        missileLightCount = 0;
        if (level == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = mc.gameRenderer != null ? mc.gameRenderer.getMainCamera().getPosition() : Vec3.ZERO;

        for (var engine : MissileNozzleFlare.engines(partialTick)) {
            Vec3 center = engine.lightCenter();
            addMissileLight(engine.id(), center.x, center.y, center.z, engine.scale(), cam);
        }
    }

    private static void addMissileLight(int entityId, double mx, double my, double mz,
                                        float rawScale, Vec3 cam) {
        float scale = Mth.clamp(rawScale > 0.01F ? rawScale : 1.0F, 0.7F, 2.2F);
        double dx = mx - cam.x;
        double dy = my - cam.y;
        double dz = mz - cam.z;
        double distSq = dx * dx + dy * dy + dz * dz;
        // Skip missiles beyond 2048 blocks (negligible screen contribution)
        if (distSq > 2048.0D * 2048.0D) return;

        int slot;
        if (missileLightCount < MAX_MISSILE_LIGHTS) {
            slot = missileLightCount++;
        } else {
            int farthest = 0;
            for (int i = 1; i < MAX_MISSILE_LIGHTS; i++) {
                if (missileDistSq[i] > missileDistSq[farthest]) farthest = i;
            }
            if (distSq >= missileDistSq[farthest]) return;
            slot = farthest;
        }

        float radius = MISSILE_LIGHT_BASE_RADIUS * scale;
        float flicker = 0.90F + 0.10F
                * (float) Math.sin(timeSeconds * 37.0F + entityId * 1.7F)
                * (float) Math.cos(timeSeconds * 19.0F + entityId * 0.9F);
        float intensity = 0.38F * flicker;

        missileDistSq[slot] = distSq;
        int off = slot * 4;
        missileLights[off]     = (float) mx;
        missileLights[off + 1] = (float) my;
        missileLights[off + 2] = (float) mz;
        missileLights[off + 3] = radius;
        // Linear HDR deep fiery rocket exhaust orange-amber (avoids creamy desaturation)
        missileColors[off]     = 2.6F;
        missileColors[off + 1] = 0.88F;
        missileColors[off + 2] = 0.14F;
        missileColors[off + 3] = intensity;
    }

    private static float resolvePartialTick() {
        if (ClientWorldFreeze.isWorldFrozen()) {
            return lastUnfrozenPartialTick;
        }
        float pt = RenderHooks.getPartialTick();
        if (pt < 0.0F) {
            pt = 0.0F;
        } else if (pt > 1.0F) {
            pt = 1.0F;
        }
        lastUnfrozenPartialTick = pt;
        return pt;
    }

    /**
     * Updates continuous heat, fireball ascent, and Sedov-Taylor 3D shockwave expansion per frame.
     */
    private static void updateContinuousSources(float partialTick) {
        for (int i = 0; i < sourceCount; i++) {
            float groundY = sources[i * 4 + 1];
            float scale = Math.max(0.5F, srcScale[i]);

            srcRadius[i] = R_UNIT * scale * radiusScale();

            float maxAgeSec = Math.max(1.0F, srcMaxAgeTicks[i] / 20.0F);
            float ageSec = Math.max(0.0F, (srcAgeTicks[i] + partialTick) / 20.0F);

            // Dynamic fireball ascent: starts low at detonation (~12 * scale) and rises into
            // the mushroom cap (~50 * scale) over the first 10 seconds.
            float ascentProgress = 1.0F - (float) Math.exp(-ageSec / (4.2F * Math.max(0.75F, scale)));
            float dynamicLift = (12.0F + (LIGHT_SOURCE_LIFT + 8.0F - 12.0F) * ascentProgress) * Math.max(0.75F, scale);
            sources[i * 4 + 1] = groundY + dynamicLift;

            float lifeFrac = Math.min(1.0F, ageSec / maxAgeSec);
            float scaleClamped = Math.max(0.75F, scale);
            float flashDecay = (float) Math.exp(-ageSec / (3.5F * scaleClamped));
            float afterglow = (float) Math.pow(1.0F - lifeFrac, 1.35);
            float continuousHeat = HEAT_SCALE * Math.min(1.0F, flashDecay * 0.45F + afterglow * 0.75F);
            sources[i * 4 + 3] = continuousHeat;

            // Double-pulse nuclear flash factor: intense initial spike (0..0.4s) + secondary thermal maximum (0.5..2.8s)
            float pulse1 = (float) Math.exp(-ageSec * 7.5F);
            float pulse2 = (float) Math.exp(-Math.pow((ageSec - 0.85F) / (1.35F * Math.sqrt(scale)), 2.0));
            float flashPulse = Math.min(1.0F, pulse1 * 0.85F + pulse2 * 0.95F);

            // Sedov-Taylor 3D shockwave expansion: longer duration so the 3D dome visibly sweeps across the world
            float waveDuration = 9.5F * (float) Math.pow(scale, 0.65F);
            float u = Math.min(1.45F, ageSec / Math.max(0.5F, waveDuration));
            float progress = (float) Math.pow(u + 0.012F, 0.68F) - (float) Math.pow(0.012F, 0.68F);
            float shockR = srcRadius[i] * 1.08F * progress;
            float shockFade = Math.max(0.0F, 1.0F - u * 0.72F);
            shockFade = shockFade * shockFade * Math.min(1.0F, ageSec * 8.0F);

            srcShock[i * 2] = shockR;
            srcShock[i * 2 + 1] = shockFade;

            srcExtra[i * 4] = ageSec;
            srcExtra[i * 4 + 1] = scale;
            srcExtra[i * 4 + 2] = groundY;
            srcExtra[i * 4 + 3] = flashPulse;

            int t = srcType[i];
            if (t == 1) {
                // Balefire emerald green core & world light tint
                srcCoreTint[i * 3] = 0.45F;
                srcCoreTint[i * 3 + 1] = 1.85F;
                srcCoreTint[i * 3 + 2] = 0.38F;
                srcLightTint[i * 3] = 0.45F;
                srcLightTint[i * 3 + 1] = 1.35F;
                srcLightTint[i * 3 + 2] = 0.55F;
            } else if (t == 2) {
                // Neutral white tint for special/rainbow plumes
                srcCoreTint[i * 3] = 1.35F;
                srcCoreTint[i * 3 + 1] = 1.35F;
                srcCoreTint[i * 3 + 2] = 1.35F;
                srcLightTint[i * 3] = 0.90F;
                srcLightTint[i * 3 + 1] = 1.05F;
                srcLightTint[i * 3 + 2] = 1.30F;
            } else {
                // Standard blackbody warm orange-gold core
                srcCoreTint[i * 3] = 1.85F;
                srcCoreTint[i * 3 + 1] = 1.05F;
                srcCoreTint[i * 3 + 2] = 0.42F;
                srcLightTint[i * 3] = 1.0F;
                srcLightTint[i * 3 + 1] = 1.0F;
                srcLightTint[i * 3 + 2] = 1.0F;
            }
        }
    }

    public static int getSourceCount() {
        return sourceCount;
    }

    public static int getMissileLightCount() {
        return missileLightCount;
    }

    public static float[] getMissileLights() {
        return missileLights;
    }

    public static float[] getMissileColors() {
        return missileColors;
    }

    public static float[] getSources() {
        return sources;
    }

    public static float[] getSrcRadius() {
        return srcRadius;
    }

    public static float[] getSrcShock() {
        return srcShock;
    }

    public static float[] getSrcExtra() {
        return srcExtra;
    }

    public static float[] getSrcCoreTint() {
        return srcCoreTint;
    }

    public static float[] getSrcLightTint() {
        return srcLightTint;
    }

    public static float getLastPartialTick() {
        return resolvePartialTick();
    }

    public static float getTimeSeconds() {
        return timeSeconds;
    }

    public static void reset() {
        sourceCount = 0;
        missileLightCount = 0;
        lastUnfrozenPartialTick = 0.0F;
        lastCollectedRenderFrame = -1L;
    }

    public static String src0String() {
        if (sourceCount <= 0) {
            return "none";
        }
        return "(" + sources[0] + ", " + sources[1] + ", " + sources[2] + ", heat=" + sources[3] + ")";
    }

    public static double camDist0(float camX, float camY, float camZ) {
        if (sourceCount <= 0) {
            return -1.0;
        }
        double dx = sources[0] - camX;
        double dy = sources[1] - camY;
        double dz = sources[2] - camZ;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
