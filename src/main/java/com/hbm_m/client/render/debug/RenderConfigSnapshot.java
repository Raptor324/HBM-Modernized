package com.hbm_m.client.render.debug;

import com.hbm_m.client.render.BakeVramPoolManager;
import com.hbm_m.client.render.ClientRenderFlags;
import com.hbm_m.client.render.ComputeScatterUploader;
import com.hbm_m.client.render.HardwareTierManager;
import com.hbm_m.client.render.IrisShadowBatchCollector;
import com.hbm_m.client.render.MdiBatchCoordinator;
import com.hbm_m.client.render.NucleusDispatcherBypass;
import com.hbm_m.client.render.NucleusGpuBaker;
import com.hbm_m.client.render.RenderDistanceHelper;
import com.hbm_m.client.render.shader.IrisReflectionBridge;
import com.hbm_m.client.render.shader.IrisShadowDistortion;
import com.hbm_m.client.render.shader.ShaderCompatibilityDetector;
import com.hbm_m.compat.dh.DhCompat;
import com.hbm_m.config.ClientConfig;
import com.hbm_m.config.ModClothConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL43;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.TreeMap;

/**
 * Immutable snapshot of all render-affecting configuration parameters across
 * {@link ModClothConfig}, {@link ClientConfig}, vanilla {@link Options},
 * {@code -Dhbm.*} JVM overrides, Iris/Oculus state, and computed effective state.
 */
@OnlyIn(Dist.CLIENT)
public final class RenderConfigSnapshot {

    private final Map<String, Object> flat;
    private final Map<String, Object> structured;

    private RenderConfigSnapshot(Map<String, Object> flat, Map<String, Object> structured) {
        this.flat = flat;
        this.structured = structured;
    }

    public Map<String, Object> toMap() {
        return structured;
    }

    public List<Map<String, Object>> diffAgainst(RenderConfigSnapshot prev) {
        if (prev == null) return Collections.emptyList();
        List<Map<String, Object>> changes = new ArrayList<>();
        for (Map.Entry<String, Object> e : flat.entrySet()) {
            String key = e.getKey();
            Object cur = e.getValue();
            Object old = prev.flat.get(key);
            if (!Objects.equals(old, cur)) {
                Map<String, Object> diff = new LinkedHashMap<>(3);
                diff.put("key", key);
                diff.put("old", old);
                diff.put("new", cur);
                changes.add(diff);
            }
        }
        for (Map.Entry<String, Object> e : prev.flat.entrySet()) {
            if (!flat.containsKey(e.getKey())) {
                Map<String, Object> diff = new LinkedHashMap<>(3);
                diff.put("key", e.getKey());
                diff.put("old", e.getValue());
                diff.put("new", null);
                changes.add(diff);
            }
        }
        return changes;
    }

    public boolean isGlDebugSyncActive() {
        return Boolean.TRUE.equals(flat.get("effective.glDebugSyncPhysical"));
    }

    public static RenderConfigSnapshot capture() {
        Map<String, Object> flat = new LinkedHashMap<>(128);
        Map<String, Object> root = new LinkedHashMap<>(12);

        ModClothConfig cfg = ModClothConfig.get();

        // 1. ModClothConfig rendering
        Map<String, Object> modRender = new LinkedHashMap<>(48);
        put(flat, modRender, "mod", "modelUpdateDistance", cfg.modelUpdateDistance);
        put(flat, modRender, "mod", "modelStaticRenderDistance", cfg.modelStaticRenderDistance);
        put(flat, modRender, "mod", "enableMissileNetworkTrack", cfg.enableMissileNetworkTrack);
        put(flat, modRender, "mod", "missileTrackMaxRangeBlocks", cfg.missileTrackMaxRangeBlocks);
        put(flat, modRender, "mod", "missileTrackInterval", cfg.missileTrackInterval);
        put(flat, modRender, "mod", "enableDhRenderBridge", cfg.enableDhRenderBridge);
        put(flat, modRender, "mod", "occlusionCullingMode", String.valueOf(cfg.occlusionCullingMode));
        put(flat, modRender, "mod", "enableOcclusionCulling_deprecated", cfg.enableOcclusionCulling);
        put(flat, modRender, "mod", "forceVanillaImmediatePath", cfg.forceVanillaImmediatePath);
        put(flat, modRender, "mod", "mdiDebugLogDispatch", cfg.mdiDebugLogDispatch);
        put(flat, modRender, "mod", "nucleusDebugCullRender", cfg.nucleusDebugCullRender);
        put(flat, modRender, "mod", "mdiVerboseSubdraws", cfg.mdiVerboseSubdraws);
        put(flat, modRender, "mod", "mdiCleanFrameReuse", cfg.mdiCleanFrameReuse);
        put(flat, modRender, "mod", "nucleusRenderDirtySkip", cfg.nucleusRenderDirtySkip);
        put(flat, modRender, "mod", "nucleusAnimCache", cfg.nucleusAnimCache);
        put(flat, modRender, "mod", "nucleusParametricAnim", cfg.nucleusParametricAnim);
        put(flat, modRender, "mod", "nucleusDitherFade", cfg.nucleusDitherFade);
        put(flat, modRender, "mod", "nucleusShadowInstancing", cfg.nucleusShadowInstancing);
        put(flat, modRender, "mod", "nucleusDoorSkinSharing", cfg.nucleusDoorSkinSharing);
        put(flat, modRender, "mod", "doorPartCulling", cfg.doorPartCulling);
        put(flat, modRender, "mod", "doorClipDebug", cfg.doorClipDebug);
        put(flat, modRender, "mod", "nucleusDispatcherBypass", cfg.nucleusDispatcherBypass);
        put(flat, modRender, "mod", "nucleusGpuBake", cfg.nucleusGpuBake);
        put(flat, modRender, "mod", "nucleusBakeHiZ", cfg.nucleusBakeHiZ);
        put(flat, modRender, "mod", "nucleusGpuScatter", cfg.nucleusGpuScatter);
        put(flat, modRender, "mod", "nucleusStagingDirect", cfg.nucleusStagingDirect);
        put(flat, modRender, "mod", "nucleusGpuCullMinInstances", cfg.nucleusGpuCullMinInstances);
        put(flat, modRender, "mod", "nucleusGpuScatterMinSpans", cfg.nucleusGpuScatterMinSpans);
        put(flat, modRender, "mod", "nucleusBakeCacheMB", cfg.nucleusBakeCacheMB);
        put(flat, modRender, "mod", "maxInstancedInstancesPerPart", cfg.maxInstancedInstancesPerPart);
        put(flat, modRender, "mod", "vatsRenderDistanceChunks", cfg.vatsRenderDistanceChunks);
        put(flat, modRender, "mod", "renderRebarSimple", cfg.renderRebarSimple);
        put(flat, modRender, "mod", "renderRebarLimit", cfg.renderRebarLimit);
        put(flat, modRender, "mod", "renderReeds", cfg.renderReeds);
        put(flat, modRender, "mod", "gunAnimsLegacy", cfg.gunAnimsLegacy);
        put(flat, modRender, "mod", "gunModelFov", cfg.gunModelFov);
        put(flat, modRender, "mod", "gunVisualRecoil", cfg.gunVisualRecoil);
        put(flat, modRender, "mod", "gunCrazyRecoil", cfg.gunCrazyRecoil);
        put(flat, modRender, "mod", "gunAnimationSpeed", cfg.gunAnimationSpeed);
        root.put("modRendering", modRender);

        // 2. graphicEffects.*
        Map<String, Object> gfx = new LinkedHashMap<>(8);
        if (cfg.graphicEffects != null) {
            put(flat, gfx, "graphicEffects", "screenSpaceLightFill", cfg.graphicEffects.screenSpaceLightFill);
            put(flat, gfx, "graphicEffects", "nukeLightIntensity", cfg.graphicEffects.nukeLightIntensity);
            put(flat, gfx, "graphicEffects", "nukeLightRadiusScale", cfg.graphicEffects.nukeLightRadiusScale);
            put(flat, gfx, "graphicEffects", "nukeCinematics", cfg.graphicEffects.nukeCinematics);
            put(flat, gfx, "graphicEffects", "nukeHaloStrength", cfg.graphicEffects.nukeHaloStrength);
            put(flat, gfx, "graphicEffects", "thermalRenderMode", String.valueOf(cfg.graphicEffects.thermalRenderMode));
        }
        root.put("graphicEffects", gfx);

        // 3. radiationPixelEffect.*
        Map<String, Object> radPx = new LinkedHashMap<>(8);
        if (cfg.radiationPixelEffect != null) {
            put(flat, radPx, "radiationPixelEffect", "enableRadiationPixelEffect", cfg.radiationPixelEffect.enableRadiationPixelEffect);
            put(flat, radPx, "radiationPixelEffect", "radiationPixelEffectThreshold", cfg.radiationPixelEffect.radiationPixelEffectThreshold);
            put(flat, radPx, "radiationPixelEffect", "radiationPixelMaxIntensityRad", cfg.radiationPixelEffect.radiationPixelMaxIntensityRad);
            put(flat, radPx, "radiationPixelEffect", "radiationPixelEffectMaxDots", cfg.radiationPixelEffect.radiationPixelEffectMaxDots);
            put(flat, radPx, "radiationPixelEffect", "radiationPixelEffectGreenChance", cfg.radiationPixelEffect.radiationPixelEffectGreenChance);
            put(flat, radPx, "radiationPixelEffect", "radiationPixelMinLifetime", cfg.radiationPixelEffect.radiationPixelMinLifetime);
            put(flat, radPx, "radiationPixelEffect", "radiationPixelMaxLifetime", cfg.radiationPixelEffect.radiationPixelMaxLifetime);
        }
        root.put("radiationPixelEffect", radPx);

        // 4. obstructionHighlight.*
        Map<String, Object> obstr = new LinkedHashMap<>(4);
        if (cfg.obstructionHighlight != null) {
            put(flat, obstr, "obstructionHighlight", "enableObstructionHighlight", cfg.obstructionHighlight.enableObstructionHighlight);
            put(flat, obstr, "obstructionHighlight", "obstructionHighlightAlpha", cfg.obstructionHighlight.obstructionHighlightAlpha);
            put(flat, obstr, "obstructionHighlight", "obstructionHighlightDuration", cfg.obstructionHighlight.obstructionHighlightDuration);
        }
        root.put("obstructionHighlight", obstr);

        // 5. Debug flags
        Map<String, Object> debug = new LinkedHashMap<>(8);
        put(flat, debug, "debug", "enableDebugRender", cfg.enableDebugRender);
        put(flat, debug, "debug", "debugRenderInSurvival", cfg.debugRenderInSurvival);
        put(flat, debug, "debug", "debugRenderTextSize", cfg.debugRenderTextSize);
        put(flat, debug, "debug", "debugRenderDistance", cfg.debugRenderDistance);
        put(flat, debug, "debug", "enableDebugLogging", cfg.enableDebugLogging);
        put(flat, debug, "debug", "glDebugOutput", cfg.glDebugOutput);
        put(flat, debug, "debug", "debugAnimCacheLog", cfg.debugAnimCacheLog);
        root.put("debug", debug);

        // 6. ClientConfig
        Map<String, Object> clientCfg = new LinkedHashMap<>(8);
        put(flat, clientCfg, "clientConfig", "doddRbmkDiagnostic", ClientConfig.doddRbmkDiagnostic);
        put(flat, clientCfg, "clientConfig", "renderCableHang", ClientConfig.renderCableHang);
        put(flat, clientCfg, "clientConfig", "nukeHudFlash", ClientConfig.nukeHudFlash);
        put(flat, clientCfg, "clientConfig", "nukeHudShake", ClientConfig.nukeHudShake);
        put(flat, clientCfg, "clientConfig", "coolingTowerParticles", ClientConfig.coolingTowerParticles);
        put(flat, clientCfg, "clientConfig", "renderHeliostatBeamLimit", ClientConfig.renderHeliostatBeamLimit);
        put(flat, clientCfg, "clientConfig", "badgesHud", ClientConfig.badgesHud);
        root.put("clientConfig", clientCfg);

        // 7. Vanilla Minecraft Options
        Map<String, Object> vanilla = new LinkedHashMap<>(20);
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.options != null) {
                Options o = mc.options;
                put(flat, vanilla, "vanilla", "renderDistance", o.renderDistance().get());
                put(flat, vanilla, "vanilla", "simulationDistance", o.simulationDistance().get());
                put(flat, vanilla, "vanilla", "entityDistanceScaling", o.entityDistanceScaling().get());
                put(flat, vanilla, "vanilla", "framerateLimit", o.framerateLimit().get());
                put(flat, vanilla, "vanilla", "enableVsync", o.enableVsync().get());
                put(flat, vanilla, "vanilla", "graphicsMode", String.valueOf(o.graphicsMode().get()));
                put(flat, vanilla, "vanilla", "ambientOcclusion", o.ambientOcclusion().get());
                put(flat, vanilla, "vanilla", "cloudStatus", String.valueOf(o.cloudStatus().get()));
                put(flat, vanilla, "vanilla", "particles", String.valueOf(o.particles().get()));
                put(flat, vanilla, "vanilla", "mipmapLevels", o.mipmapLevels().get());
                put(flat, vanilla, "vanilla", "biomeBlendRadius", o.biomeBlendRadius().get());
                put(flat, vanilla, "vanilla", "entityShadows", o.entityShadows().get());
                put(flat, vanilla, "vanilla", "fov", o.fov().get());
                put(flat, vanilla, "vanilla", "guiScale", o.guiScale().get());
                put(flat, vanilla, "vanilla", "fullscreen", o.fullscreen().get());
                put(flat, vanilla, "vanilla", "prioritizeChunkUpdates", String.valueOf(o.prioritizeChunkUpdates().get()));
            }
            if (mc != null && mc.getWindow() != null) {
                put(flat, vanilla, "vanilla", "windowWidth", mc.getWindow().getWidth());
                put(flat, vanilla, "vanilla", "windowHeight", mc.getWindow().getHeight());
            }
        } catch (Throwable ignored) {}
        root.put("vanillaOptions", vanilla);

        // 8. -Dhbm.* JVM overrides
        Map<String, Object> jvmProps = new TreeMap<>();
        try {
            Properties props = System.getProperties();
            for (String k : props.stringPropertyNames()) {
                if (k.startsWith("hbm.")) {
                    String v = props.getProperty(k);
                    jvmProps.put(k, v);
                    flat.put("jvm." + k, v);
                }
            }
            String envGlDebug = System.getenv("HBM_GL_DEBUG");
            if (envGlDebug != null) {
                jvmProps.put("env.HBM_GL_DEBUG", envGlDebug);
                flat.put("jvm.env.HBM_GL_DEBUG", envGlDebug);
            }
        } catch (Throwable ignored) {}
        root.put("jvmOverrides", jvmProps);

        // 9. Iris & Effective State
        Map<String, Object> eff = new LinkedHashMap<>(16);
        boolean glDebugPhys = false;
        boolean glDebugSyncPhys = false;
        if (RenderSystem.isOnRenderThread()) {
            try {
                glDebugPhys = GL11.glIsEnabled(GL43.GL_DEBUG_OUTPUT);
                glDebugSyncPhys = GL11.glIsEnabled(GL43.GL_DEBUG_OUTPUT_SYNCHRONOUS);
            } catch (Throwable ignored) {}
        }
        boolean irisActive = ShaderCompatibilityDetector.isExternalShaderActive();
        String packName = resolveIrisPackName(irisActive);
        ModClothConfig.OcclusionCullingMode effOcc = cfg.getEffectiveOcclusionCullingMode();
        put(flat, eff, "effective", "hardwareTier", HardwareTierManager.getActiveTier().name());
        put(flat, eff, "effective", "hardwareDegraded", HardwareTierManager.isRuntimeDegraded());
        put(flat, eff, "effective", "occlusionCullingMode", effOcc.name());
        put(flat, eff, "effective", "useInstancedBatching", ClientRenderFlags.useInstancedBatching());
        put(flat, eff, "effective", "nucleusDirtySkip", ClientRenderFlags.nucleusDirtySkip());
        put(flat, eff, "effective", "maxInstancesPerPart", ClientRenderFlags.maxInstances());
        put(flat, eff, "effective", "dispatcherBypass", NucleusDispatcherBypass.isBypassActive());
        put(flat, eff, "effective", "gpuBakeEnabled", NucleusGpuBaker.isEnabled());
        put(flat, eff, "effective", "gpuBakeCullEnabled", NucleusGpuBaker.cullEnabled());
        put(flat, eff, "effective", "mdicEnabled", NucleusGpuBaker.isMdicEnabled());
        put(flat, eff, "effective", "bakeHiZSessionDisabled", NucleusGpuBaker.isHiZSessionDisabled());
        put(flat, eff, "effective", "bakeScatterEnabled", ComputeScatterUploader.isGloballyEnabled());
        put(flat, eff, "effective", "bakeCacheBudgetMB", BakeVramPoolManager.cacheBudgetBytes() >> 20);
        put(flat, eff, "effective", "effectiveGpuCullMinInstances", MdiBatchCoordinator.effectiveGpuCullMinInstances());
        put(flat, eff, "effective", "effectiveStaticDistBlocks", RenderDistanceHelper.getStaticDistanceBlocks());
        put(flat, eff, "effective", "effectiveAnimDistBlocks", RenderDistanceHelper.getAnimatedDistanceBlocks());
        put(flat, eff, "effective", "irisPresent", IrisReflectionBridge.isIrisPresent());
        put(flat, eff, "effective", "irisShaderActive", irisActive);
        put(flat, eff, "effective", "irisPackName", packName);
        put(flat, eff, "effective", "irisExtendedShader", ShaderCompatibilityDetector.canUseIrisExtendedShader());
        put(flat, eff, "effective", "shadowInstancingActive",
                cfg.nucleusShadowInstancing && IrisShadowBatchCollector.isBatchingEnabled() && IrisShadowDistortion.isCompatible());
        put(flat, eff, "effective", "anchorSpaceShadowActive", IrisShadowBatchCollector.isAnchorSpaceShadowActive());
        put(flat, eff, "effective", "dhPresent", DhCompat.isModPresent());
        put(flat, eff, "effective", "glDebugOutputPhysical", glDebugPhys);
        put(flat, eff, "effective", "glDebugSyncPhysical", glDebugSyncPhys);
        root.put("effectiveState", eff);

        // 10. Warnings / dead-config notes
        List<String> warnings = new ArrayList<>();
        if (glDebugSyncPhys) {
            if (cfg.glDebugOutput) {
                warnings.add("GL_DEBUG_OUTPUT_SYNCHRONOUS is active (glDebugOutput=true): forces driver pipeline sync on GL calls and can degrade FPS.");
            } else {
                warnings.add("GL_DEBUG_OUTPUT_SYNCHRONOUS is active despite glDebugOutput=false (external/vanilla source such as options.txt glDebugVerbosity > 0, or restart required after disabling glDebugOutput): forces driver pipeline sync on GL calls and can degrade FPS.");
            }
        }
        if (cfg.forceVanillaImmediatePath) {
            warnings.add("forceVanillaImmediatePath=true: instancing/MDI/GPU-bake bypassed.");
        }
        if (cfg.occlusionCullingMode == ModClothConfig.OcclusionCullingMode.GPU && effOcc == ModClothConfig.OcclusionCullingMode.OFF) {
            warnings.add("occlusionCullingMode=GPU degraded to OFF (GPU lacks GL 4.3 compute).");
        }
        if (ModClothConfig.isDebugCullRender()) {
            warnings.add("nucleusDebugCullRender is active (debug green overlay).");
        }
        if (cfg.mdiDebugLogDispatch || cfg.mdiVerboseSubdraws) {
            warnings.add("Verbose MDI dispatch logging enabled (adds log I/O overhead).");
        }
        if (cfg.enableOcclusionCulling != (effOcc == ModClothConfig.OcclusionCullingMode.CPU)) {
            warnings.add("Deprecated enableOcclusionCulling mirror (" + cfg.enableOcclusionCulling + ") differs from effectiveOcclusionCullingMode (" + effOcc + ").");
        }
        warnings.add("Note: nucleusGpuCullMinInstances and nucleusGpuScatterMinSpans only apply to the non-shaderpack MDI/scatter path.");
        root.put("configWarnings", warnings);

        return new RenderConfigSnapshot(flat, root);
    }

    private static void put(Map<String, Object> flat, Map<String, Object> section,
                            String prefix, String key, Object value) {
        section.put(key, value);
        flat.put(prefix + "." + key, value);
    }

    public static String resolveIrisPackName(boolean irisActive) {
        if (!irisActive || !IrisReflectionBridge.isIrisPresent()) {
            return "NONE";
        }
        try {
            Object pack = IrisReflectionBridge.getCurrentPack();
            if (pack == null) return "ACTIVE_UNKNOWN";
            for (String mName : new String[]{"getName", "getPackName", "toString"}) {
                try {
                    Method m = pack.getClass().getMethod(mName);
                    Object res = m.invoke(pack);
                    if (res != null) {
                        String s = res.toString();
                        if (!s.isEmpty() && !s.contains("@")) return s;
                    }
                } catch (Throwable ignored) {}
            }
            return pack.getClass().getSimpleName();
        } catch (Throwable ignored) {
            return "ACTIVE_UNKNOWN";
        }
    }
}
