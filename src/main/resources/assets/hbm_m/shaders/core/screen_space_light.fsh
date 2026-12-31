#version 150

in vec2 vTexCoord;
out vec4 fragColor;

uniform sampler2D uDepthTex0;
uniform sampler2D uDhDepthTex;
uniform sampler2D uSceneColor;
uniform int       uVanillaReverseZ;
uniform int       uDhReverseZ;
uniform int       uDhZeroToOne;
uniform int       uDhPresent;
uniform vec4      uDhDepthRow;
uniform float     uDhFar;
uniform float     uDhFadeDist;
uniform mat4      uProj;
uniform mat4      uProjInv;
uniform mat4      uModelView;
uniform mat4      uModelViewInv;
uniform vec3      uCamPos;
uniform vec4      uSources[8];
uniform int       uSourceCount;
uniform float     uSrcRadius[8];
uniform vec2      uSrcShock[8];
uniform vec4      uSrcExtra[8];
uniform vec3      uSrcLightTint[8];
uniform vec4      uMissileLights[16];
uniform vec4      uMissileColors[16];
uniform int       uMissileLightCount;
uniform float     uTime;
uniform float     uVanillaFar;
uniform float     uIntensity;
uniform float     uHaloStrength;
uniform float     uHeatScale;
uniform vec2      uResolution;
uniform float     uNormalScale;
uniform int       uDebugReplace;
uniform int       uSolidAdd;
uniform int       uHasScene;
uniform int       uSceneInPlace;
uniform float     uCine;
uniform int       uLightEnabled;
uniform int       uDustEnabled;
uniform int       uDhBlittedInDepth0;
uniform sampler2D uCloudColorTex;
uniform sampler2D uCloudDistTex;
uniform int       uHasCloudLayer;
uniform sampler2D uCloudBloomTex;
uniform int       uHasCloudBloom;
uniform sampler2D uTraceTex;
uniform int       uHasTraceTex;
uniform vec3      uCamBlockMod;

const int   SHADOW_STEPS     = 10;
const float SHADOW_THICKNESS = 1.8;
const float OCCLUDER_MAX_LEN = 36.0;
const int   GODRAY_STEPS     = 12;

// --- Noise utilities for 3D Wilson cloud and heat shimmer ---
float hash31(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

vec3 hash33(vec3 p3) {
    p3 = fract(p3 * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yxz + 33.33);
    return fract((p3.xxy + p3.yxx) * p3.zyx);
}

float noise3D(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float n000 = hash31(i + vec3(0,0,0));
    float n100 = hash31(i + vec3(1,0,0));
    float n010 = hash31(i + vec3(0,1,0));
    float n110 = hash31(i + vec3(1,1,0));
    float n001 = hash31(i + vec3(0,0,1));
    float n101 = hash31(i + vec3(1,0,1));
    float n011 = hash31(i + vec3(0,1,1));
    float n111 = hash31(i + vec3(1,1,1));
    return mix(mix(mix(n000, n100, f.x), mix(n010, n110, f.x), f.y),
               mix(mix(n001, n101, f.x), mix(n011, n111, f.x), f.y), f.z);
}

float fbm3D(vec3 p) {
    float v = 0.0;
    float a = 0.55;
    vec3 shift = vec3(100.0);
    for (int i = 0; i < 3; i++) {
        v += a * noise3D(p);
        p = p * 2.04 + shift;
        a *= 0.5;
    }
    return v;
}

// Intersect ray (camPos, dir) with sphere (sc, r). Returns vec2(tNear, tFar).
// If no hit, returns vec2(-1.0).
vec2 raySphere(vec3 ro, vec3 rd, vec3 sc, float r) {
    vec3 oc = ro - sc;
    float b = dot(oc, rd);
    float c = dot(oc, oc) - r * r;
    float h = b * b - c;
    if (h < 0.0) return vec2(-1.0);
    h = sqrt(h);
    return vec2(-b - h, -b + h);
}

float sampleRawDepth(vec2 uv) {
    if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) return 1.0;
    float d = textureLod(uDepthTex0, uv, 0.0).r;
    return (uVanillaReverseZ != 0) ? (1.0 - d) : d;
}

float sampleDhRawDepth(vec2 uv) {
    if (uDhPresent == 0 || uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) return -1.0;
    return textureLod(uDhDepthTex, uv, 0.0).r;
}

float linearizeVanillaDepth(vec2 uv, float depth) {
    vec4 view = uProjInv * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    return view.w > 0.0 ? 1.0 / view.w : 1e9;
}

float linearizeDhDepth(vec2 uv, float depth) {
    if (uDhReverseZ != 0 ? depth <= 0.0 : depth >= 1.0) return 1e9;
    float ndcZ = (uDhZeroToOne != 0) ? depth : (depth * 2.0 - 1.0);
    float invW = dot(uDhDepthRow, vec4(uv * 2.0 - 1.0, ndcZ, 1.0));
    return invW > 0.0 ? 1.0 / invW : 1e9;
}

bool isBlittedDhDepth(float d0, float dhDist) {
    if (dhDist >= 1e8 || dhDist < uDhFadeDist) {
        return false;
    }
    float fnEff = (8000000.0 * 0.05) / (8000000.0 - 0.05);
    float expectedBlit = clamp(1.0 - fnEff / (dhDist * 1.0001), 0.0, 1.0);
    return abs(d0 - expectedBlit) < 2.5e-5;
}

float sampleUnifiedDistanceEx(vec2 uv, out bool outIsFarLod) {
    outIsFarLod = false;
    float d0 = sampleRawDepth(uv);

    float linDh = 1e9;
    bool dhValid = false;
    bool dhPastFade = false;
    if (uDhPresent != 0) {
        linDh = linearizeDhDepth(uv, sampleDhRawDepth(uv));
        dhValid = (linDh < uDhFar && linDh > 0.0);
        dhPastFade = dhValid && (linDh >= uDhFadeDist);
    }

    if (d0 < 1.0) {
        bool blitted = dhPastFade && uDhBlittedInDepth0 != 0 && isBlittedDhDepth(d0, linDh);
        if (!blitted) {
            float lin0 = linearizeVanillaDepth(uv, d0);
            // Vanilla / Sodium chunks can extend well beyond (rd + 1) * 16 at chunk-square corners
            // and high flight altitudes (MC projection far plane is 4 * renderDistance).
            float vanillaCeiling = max(uVanillaFar * 3.5, 1024.0);
            if (lin0 <= vanillaCeiling) {
                return lin0;
            }
        }
    }

    if (dhValid) {
        outIsFarLod = true;
        return linDh;
    }
    return 1e9;
}

float sampleUnifiedDistance(vec2 uv) {
    bool unusedLod;
    return sampleUnifiedDistanceEx(uv, unusedLod);
}

// Opposite-pair surface bracketing: heals 1-px/2-px vanilla/DH Bayer8 dither discard holes
// (both exposed vanilla/DH seabed under discarded water and sky holes in terrain) without
// bleeding across real foreground silhouettes.
void tryHealBayerPair(vec2 uv, vec2 off, float dC, inout float bestDist, inout bool bestLod) {
    bool lodA, lodB;
    float dA = sampleUnifiedDistanceEx(uv - off, lodA);
    float dB = sampleUnifiedDistanceEx(uv + off, lodB);
    if (dA < 1e8 && dB < 1e8) {
        float pairMax = max(dA, dB);
        float pairMin = min(dA, dB);
        if (pairMax < dC - 2.0 && (pairMax - pairMin) < max(pairMin * 0.22, 6.0)) {
            float avg = 0.5 * (dA + dB);
            if (avg < bestDist) {
                bestDist = avg;
                bestLod = lodA && lodB;
            }
        }
    }
}

float sampleUnifiedDistanceHealedEx(vec2 uv, out bool outIsFarLod, out bool outWasHealed) {
    outWasHealed = false;
    float dC = sampleUnifiedDistanceEx(uv, outIsFarLod);
    if (uDhPresent == 0) {
        return dC;
    }
    vec2 px = 1.0 / max(uResolution, vec2(1.0));
    if (dC >= 1e8) {
        // Fast open-sky reject: a Bayer8 terrain sky hole has at least one non-sky 1px neighbor.
        bool u1, u2, u3, u4;
        float nR = sampleUnifiedDistanceEx(uv + vec2(px.x, 0.0), u1);
        float nU = sampleUnifiedDistanceEx(uv + vec2(0.0, px.y), u2);
        float nRU = sampleUnifiedDistanceEx(uv + vec2(px.x, px.y), u3);
        float nLU = sampleUnifiedDistanceEx(uv + vec2(-px.x, px.y), u4);
        if (nR >= 1e8 && nU >= 1e8 && nRU >= 1e8 && nLU >= 1e8) {
            return dC;
        }
        float best = dC;
        bool bestLod = true;
        tryHealBayerPair(uv, vec2(px.x, 0.0), dC, best, bestLod);
        tryHealBayerPair(uv, vec2(0.0, px.y), dC, best, bestLod);
        tryHealBayerPair(uv, vec2(px.x, px.y), dC, best, bestLod);
        tryHealBayerPair(uv, vec2(px.x, -px.y), dC, best, bestLod);
        if (best < dC - 1.0) {
            outIsFarLod = bestLod;
            outWasHealed = true;
            return best;
        }
        return dC;
    }
    // Restrict geometry hole healing to the vanilla/DH Bayer8 transition zone (including
    // exposed vanilla seabed under discarded water, which has outIsFarLod == false).
    float farEdge = max(uVanillaFar - 16.0, 16.0);
    float minBand = max(farEdge * 0.45, 16.0);
    float maxBand = max(uVanillaFar * 2.5, 512.0);
    if (dC < minBand || dC > maxBand) {
        return dC;
    }
    float best = dC;
    bool bestLod = outIsFarLod;
    tryHealBayerPair(uv, vec2(px.x, 0.0), dC, best, bestLod);
    tryHealBayerPair(uv, vec2(0.0, px.y), dC, best, bestLod);
    tryHealBayerPair(uv, vec2(px.x, px.y), dC, best, bestLod);
    tryHealBayerPair(uv, vec2(px.x, -px.y), dC, best, bestLod);
    if (best >= dC - 1.0) {
        tryHealBayerPair(uv, vec2(px.x * 2.0, 0.0), dC, best, bestLod);
        tryHealBayerPair(uv, vec2(0.0, px.y * 2.0), dC, best, bestLod);
        tryHealBayerPair(uv, vec2(px.x * 2.0, px.y * 2.0), dC, best, bestLod);
        tryHealBayerPair(uv, vec2(px.x * 2.0, -px.y * 2.0), dC, best, bestLod);
    }
    if (best < dC - 1.0) {
        outIsFarLod = bestLod;
        outWasHealed = true;
        return best;
    }
    return dC;
}

vec3 viewRay(vec2 uv, out vec3 eye) {
    eye = uProjInv[2].xyz / uProjInv[2].w;
    vec4 h = uProjInv * vec4(uv * 2.0 - 1.0, 0.0, 1.0);
    return h.xyz - eye * h.w;
}

vec3 reconstructRelPos(vec2 uv, float distanceW) {
    vec3 eye;
    vec3 ray = viewRay(uv, eye);
    return (uModelViewInv * vec4(eye + ray * distanceW, 1.0)).xyz;
}

vec3 reconstructWorldPos(vec2 uv, float distanceW) {
    return uCamPos + reconstructRelPos(uv, distanceW);
}

vec3 worldRayDir(vec2 uv) {
    vec3 eye;
    return normalize(mat3(uModelViewInv) * viewRay(uv, eye));
}

vec3 deriveNormal(vec2 uv, vec3 relP, float viewDist, bool isFarLod, bool wasHealed) {
    // Keep step size identical on both sides of the vanilla/DH Bayer8 transition band so walls
    // and slopes never flicker across the seam; widen to 2px only on pure distant LODs.
    float farEdge = max(uVanillaFar - 16.0, 32.0);
    bool pureFarLod = isFarLod && (viewDist > farEdge + 8.0);
    float stepPx = (pureFarLod || viewDist > 120.0) ? (uNormalScale * 2.0) : uNormalScale;
    vec2 off = stepPx / max(uResolution, vec2(1.0));
    bool lodR, lodL, lodU, lodD;
    float dR = sampleUnifiedDistanceEx(uv + vec2(off.x, 0.0), lodR);
    float dL = sampleUnifiedDistanceEx(uv - vec2(off.x, 0.0), lodL);
    float dU = sampleUnifiedDistanceEx(uv + vec2(0.0, off.y), lodU);
    float dD = sampleUnifiedDistanceEx(uv - vec2(0.0, off.y), lodD);

    // Never differentiate across a Vanilla (uDepthTex0) <-> DH/Voxy (uDhDepthTex) Bayer8 seam:
    // vanilla water sits at Y=62.875 while DH water sits at Y=63.0 (and LOD terrain has
    // sub-block/1-block quantization), so cross-buffer finite differences explode into +-85 deg
    // vertical cliff normals along the entire shaderpack Bayer8 transition ring.
    bool crossBoundary = (uDhPresent != 0) && (
            (dR < 1e8 && lodR != isFarLod) || (dL < 1e8 && lodL != isFarLod) ||
            (dU < 1e8 && lodU != isFarLod) || (dD < 1e8 && lodD != isFarLod));
    float jumpThresh = max(viewDist * 0.05, 4.0);
    bool filterJumps = isFarLod || crossBoundary || wasHealed;

    bool sameR = (dR < 1e8) && (uDhPresent == 0 || lodR == isFarLod) && (!filterJumps || abs(dR - viewDist) <= jumpThresh);
    bool sameL = (dL < 1e8) && (uDhPresent == 0 || lodL == isFarLod) && (!filterJumps || abs(dL - viewDist) <= jumpThresh);
    bool sameU = (dU < 1e8) && (uDhPresent == 0 || lodU == isFarLod) && (!filterJumps || abs(dU - viewDist) <= jumpThresh);
    bool sameD = (dD < 1e8) && (uDhPresent == 0 || lodD == isFarLod) && (!filterJumps || abs(dD - viewDist) <= jumpThresh);

    // Inverse depth 1/w is strictly linear in screen space on any flat face at any camera angle.
    float invC = 1.0 / max(viewDist, 1e-4);

    // Subtract strictly in camera-relative space (no uCamPos -> zero float32 quantization loss),
    // keeping both endpoints on the same depth buffer.
    vec3 dX = vec3(0.0);
    bool hasX = false;
    if (sameR || sameL) {
        float invR = sameR ? (1.0 / max(dR, 1e-4)) : 1e9;
        float invL = sameL ? (1.0 / max(dL, 1e-4)) : 1e9;
        bool useR = sameR && (!sameL || abs(invR - invC) < abs(invL - invC));
        dX = useR
                ? (reconstructRelPos(uv + vec2(off.x, 0.0), dR) - relP)
                : (relP - reconstructRelPos(uv - vec2(off.x, 0.0), dL));
        hasX = true;
    } else if (uDhPresent != 0 && dR < 1e8 && dL < 1e8 && lodR == lodL) {
        // Isolated Bayer8 pixel flanked on both sides by the opposite buffer: differentiate the
        // two coplanar opposite same-buffer neighbors directly (only when they sit near viewDist,
        // never across a thin foreground post silhouetted against distant DH terrain).
        float pairMax = max(dR, dL);
        float pairMin = min(dR, dL);
        float pairAvg = 0.5 * (dR + dL);
        if (abs(pairAvg - viewDist) <= jumpThresh && (pairMax - pairMin) < max(pairMin * 0.12, 4.0)) {
            dX = 0.5 * (reconstructRelPos(uv + vec2(off.x, 0.0), dR)
                      - reconstructRelPos(uv - vec2(off.x, 0.0), dL));
            hasX = true;
        }
    } else if (crossBoundary) {
        // Bayer8 checkerboard fallback: hop 2*off to land back on the same buffer parity.
        bool lodR2, lodL2;
        float dR2 = sampleUnifiedDistanceEx(uv + vec2(off.x * 2.0, 0.0), lodR2);
        float dL2 = sampleUnifiedDistanceEx(uv - vec2(off.x * 2.0, 0.0), lodL2);
        bool sR2 = (dR2 < 1e8) && (lodR2 == isFarLod) && (abs(dR2 - viewDist) <= jumpThresh);
        bool sL2 = (dL2 < 1e8) && (lodL2 == isFarLod) && (abs(dL2 - viewDist) <= jumpThresh);
        if (sR2 || sL2) {
            float invR2 = sR2 ? (1.0 / max(dR2, 1e-4)) : 1e9;
            float invL2 = sL2 ? (1.0 / max(dL2, 1e-4)) : 1e9;
            bool useR2 = sR2 && (!sL2 || abs(invR2 - invC) < abs(invL2 - invC));
            dX = useR2
                    ? 0.5 * (reconstructRelPos(uv + vec2(off.x * 2.0, 0.0), dR2) - relP)
                    : 0.5 * (relP - reconstructRelPos(uv - vec2(off.x * 2.0, 0.0), dL2));
            hasX = true;
        }
    }

    vec3 dY = vec3(0.0);
    bool hasY = false;
    if (sameU || sameD) {
        float invU = sameU ? (1.0 / max(dU, 1e-4)) : 1e9;
        float invD = sameD ? (1.0 / max(dD, 1e-4)) : 1e9;
        bool useU = sameU && (!sameD || abs(invU - invC) < abs(invD - invC));
        dY = useU
                ? (reconstructRelPos(uv + vec2(0.0, off.y), dU) - relP)
                : (relP - reconstructRelPos(uv - vec2(0.0, off.y), dD));
        hasY = true;
    } else if (uDhPresent != 0 && dU < 1e8 && dD < 1e8 && lodU == lodD) {
        float pairMax = max(dU, dD);
        float pairMin = min(dU, dD);
        float pairAvg = 0.5 * (dU + dD);
        if (abs(pairAvg - viewDist) <= jumpThresh && (pairMax - pairMin) < max(pairMin * 0.12, 4.0)) {
            dY = 0.5 * (reconstructRelPos(uv + vec2(0.0, off.y), dU)
                      - reconstructRelPos(uv - vec2(0.0, off.y), dD));
            hasY = true;
        }
    } else if (crossBoundary) {
        bool lodU2, lodD2;
        float dU2 = sampleUnifiedDistanceEx(uv + vec2(0.0, off.y * 2.0), lodU2);
        float dD2 = sampleUnifiedDistanceEx(uv - vec2(0.0, off.y * 2.0), lodD2);
        bool sU2 = (dU2 < 1e8) && (lodU2 == isFarLod) && (abs(dU2 - viewDist) <= jumpThresh);
        bool sD2 = (dD2 < 1e8) && (lodD2 == isFarLod) && (abs(dD2 - viewDist) <= jumpThresh);
        if (sU2 || sD2) {
            float invU2 = sU2 ? (1.0 / max(dU2, 1e-4)) : 1e9;
            float invD2 = sD2 ? (1.0 / max(dD2, 1e-4)) : 1e9;
            bool useU2 = sU2 && (!sD2 || abs(invU2 - invC) < abs(invD2 - invC));
            dY = useU2
                    ? 0.5 * (reconstructRelPos(uv + vec2(0.0, off.y * 2.0), dU2) - relP)
                    : 0.5 * (relP - reconstructRelPos(uv - vec2(0.0, off.y * 2.0), dD2));
            hasY = true;
        }
    }

    if (!hasX || !hasY) {
        return filterJumps ? vec3(0.0, 1.0, 0.0) : ((-relP) / max(length(relP), 1e-4));
    }

    vec3 n = cross(dX, dY);
    float lenSq = dot(n, n);
    float scale = dot(dX, dX) * dot(dY, dY);
    // Scale-invariant collinearity test (matches headlamp_light.fsh)
    if (lenSq <= scale * 1e-8 || !all(equal(n, n))) {
        return filterJumps ? vec3(0.0, 1.0, 0.0) : ((-relP) / max(length(relP), 1e-4));
    }
    n *= inversesqrt(lenSq);
    if (dot(n, -relP) < 0.0) {
        n = -n;
    }

    // Keep normal damping continuous across the vanilla/DH Bayer8 overlap band so alternating
    // vanilla and DH pixels on walls/slopes match brightness, ramping up only on pure far LODs.
    float pureDhBlend = isFarLod ? smoothstep(farEdge + 4.0, farEdge + 48.0, viewDist) : 0.0;
    float baseSmooth = smoothstep(120.0, 320.0, viewDist) * 0.45;
    float dhTargetSmooth = clamp(0.42 + smoothstep(120.0, 500.0, viewDist) * 0.33, 0.0, 0.75);
    float lodSmooth = mix(baseSmooth, max(baseSmooth, dhTargetSmooth), pureDhBlend);
    if (lodSmooth > 0.001) {
        n = normalize(mix(n, vec3(0.0, 1.0, 0.0), lodSmooth));
    }
    return n;
}

vec3 projectToScreen(vec3 wp) {
    vec4 clip = uProj * (uModelView * vec4(wp - uCamPos, 1.0));
    if (clip.w <= 0.15) {
        vec2 dir2D = normalize(clip.xy + vec2(1e-4));
        return vec3(0.5 + dir2D * 3.5, -1.0);
    }
    vec2 ndc = clip.xy / clip.w;
    return vec3(ndc * 0.5 + 0.5, clip.w);
}

float interleavedGradientNoise(vec2 fragCoord) {
    return fract(52.9829189 * fract(0.06711056 * fragCoord.x + 0.00583715 * fragCoord.y));
}

// Fallback full-res shadow raymarch (used only when half-res RGBA16F trace pass is unavailable)
float shadowSoft(vec3 P, vec3 S, float lightDist, float viewDist, float heatNorm, bool startLod) {
    float jitter = interleavedGradientNoise(gl_FragCoord.xy);
    float occ = 0.0;
    float adaptiveMax = clamp(max(96.0, viewDist * 0.85), 96.0, 420.0);
    float marchDist = min(lightDist, adaptiveMax);
    float marchScale = max(1.0, marchDist / 96.0);
    float maxOccluderLen = max(OCCLUDER_MAX_LEN, marchDist * 0.55);
    float softHeat = clamp(heatNorm, 0.0, 1.0);

    vec3 baseDir = (S - P) / max(lightDist, 1e-4);
    vec3 refUp = (abs(baseDir.y) < 0.95) ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0);
    vec3 tangA = normalize(cross(baseDir, refUp));
    vec3 tangB = cross(baseDir, tangA);
    float jitter2 = interleavedGradientNoise(gl_FragCoord.xy + vec2(17.3, 31.7));
    float penumbraRadius = softHeat * min(lightDist * 0.008, 1.0);
    vec3 jitteredS = S + (tangA * (jitter - 0.5) + tangB * (jitter2 - 0.5)) * (penumbraRadius * 2.0);
    vec3 rayDir = (jitteredS - P) / max(length(jitteredS - P), 1e-4);

    float softEdge = 1.60 + softHeat * 1.40;
    for (int i = 1; i <= SHADOW_STEPS; i++) {
        float u = (float(i) - 0.15 - jitter * 0.55) / float(SHADOW_STEPS);
        float tFrac = u * u;
        vec3 sp = P + rayDir * (marchDist * tFrac);
        vec3 sc = projectToScreen(sp);
        if (sc.z < 0.0 || sc.x < 0.01 || sc.x > 0.99 || sc.y < 0.01 || sc.y > 0.99) {
            continue;
        }
        bool tapLod = false;
        float sceneDist = sampleUnifiedDistanceEx(sc.xy, tapLod);
        float diff = sc.z - sceneDist;
        float pixelWorldBias = viewDist * 0.014;
        float thickness = max(SHADOW_THICKNESS * mix(1.0, marchScale, tFrac), pixelWorldBias) * (1.0 + softHeat * 0.45);
        if (uDhPresent != 0 && tapLod != startLod) {
            thickness = max(thickness, min(viewDist * 0.035, 3.2));
        }
        float hit = smoothstep(thickness * 0.30, thickness * softEdge, diff);
        if (hit > 0.001 && diff < maxOccluderLen) {
            float occluderFalloff = 1.0 - (diff / maxOccluderLen);
            occ = max(occ, hit * (1.0 - tFrac * 0.65) * occluderFalloff);
        }
    }
    return clamp(1.0 - occ, 0.0, 1.0);
}

// Smooth analytical atmospheric in-scattering along a ray segment [0..endDist]
float airMarch(vec3 dir, vec3 S, float endDist, float R) {
    vec3 toLight = S - uCamPos;
    float camToLightDist = length(toLight);
    vec3 lDir = toLight / max(camToLightDist, 1e-4);
    float fwd = max(0.0, dot(dir, lDir));
    if (fwd <= 0.0) return 0.0;

    float tEnd = min(endDist, R * 1.5);
    float tMid = clamp(dot(toLight, dir), 0.0, tEnd);
    vec3 pNear = uCamPos + dir * tMid;
    float dClosest = length(pNear - S);
    float coreScatter = 1.0 / (1.0 + pow(dClosest / (R * 0.14 + 1e-4), 1.85));
    float airColumn = clamp(tEnd / max(camToLightDist, 32.0), 0.0, 1.0);
    return coreScatter * fwd * airColumn;
}

// Fallback full-res volumetric godrays
float godraysAndWrap(vec2 uv, vec3 S, vec3 dir, float viewDist) {
    vec3 toLightVec = S - uCamPos;
    vec3 toLight = toLightVec / max(length(toLightVec), 1e-4);
    float cosA = dot(dir, toLight);
    if (cosA <= 0.0) return 0.0;

    vec3 sProj = projectToScreen(S);
    if (sProj.z < 0.0) return 0.0;
    vec2 sUv = sProj.xy;
    vec2 delta = (sUv - uv);
    float len = length(delta);
    if (len < 1e-4) return 0.0;

    float jitter = interleavedGradientNoise(gl_FragCoord.xy);
    vec2 stepUv = (delta / len) * min(len, 0.35) / float(GODRAY_STEPS);
    vec2 cur = uv + stepUv * jitter;
    float accum = 0.0;
    float weight = 1.0;

    float lightDepth = max(sProj.z - min(sProj.z * 0.15, 35.0), 2.0);

    for (int i = 0; i < GODRAY_STEPS; i++) {
        cur += stepUv;
        if (cur.x < 0.0 || cur.x > 1.0 || cur.y < 0.0 || cur.y > 1.0) break;
        float tapDist = sampleUnifiedDistance(cur);
        float openAir = (tapDist > 1e8)
                ? 1.0
                : smoothstep(lightDepth * 0.85, lightDepth, tapDist);
        accum += weight * openAir;
        weight *= 0.86;
    }

    float mie = 0.55 * (1.0 - 0.72 * 0.72) / pow(max(0.01, 1.0 + 0.72 * 0.72 - 2.0 * 0.72 * cosA), 1.5);
    return (accum / float(GODRAY_STEPS)) * mie * cosA * 2.4;
}

// 3D spherical shockwave with Fresnel limb, Wilson cloud, camera pulse, and cloud depth split.
// Splits contribution into front (sFront < cloudEuclid) vs behind (behind opaque cloud).
void shockwave3DShell(vec3 dir, vec2 uv, vec3 sc, float shockR, float shockFade,
                      float surfEuclid, float cloudEuclid, float cloudAlpha,
                      float ageSec, float scale,
                      inout vec3 outFrontShock, inout vec3 outBehindShock,
                      inout vec2 uvDistortScene, inout vec2 uvDistortCloud) {
    if (shockFade <= 0.001 || shockR <= 0.5) return;

    vec2 hit = raySphere(uCamPos, dir, sc, shockR);
    if (hit.y <= 0.0) return;

    float sFront = hit.x > 0.0 ? hit.x : hit.y;
    if (sFront >= surfEuclid) return;

    vec3 hitP = uCamPos + dir * sFront;
    vec3 sNorm = normalize(hitP - sc);

    float fresnel = 1.0 - abs(dot(-dir, sNorm));
    float shellThickness = shockR * 0.045 + 1.2;
    float depthInSphere = hit.y - hit.x;
    float shellDensity = smoothstep(0.0, shellThickness, depthInSphere) * pow(fresnel, 3.5);

    vec3 screenNorm = (uModelView * vec4(sNorm, 0.0)).xyz;
    vec2 distortOffset = screenNorm.xy * (0.038 * shockFade * fresnel);

    float wilsonLife = smoothstep(0.3, 1.2, ageSec) * (1.0 - smoothstep(1.5, 6.8 * scale, ageSec));
    float wilsonCloud = 0.0;
    if (wilsonLife > 0.01) {
        vec3 wCoord = hitP * 0.045 + vec3(0.0, uTime * 0.25, 0.0);
        float wNoise = fbm3D(wCoord);
        float upperDome = smoothstep(sc.y - 5.0, sc.y + shockR * 0.65, hitP.y);
        wilsonCloud = smoothstep(0.42, 0.72, wNoise) * upperDome * wilsonLife * fresnel * 1.8;
    }

    float camDist = length(uCamPos - sc);
    float camProximity = abs(camDist - shockR);
    float pulseDist = 12.0 + shockR * 0.03;
    float camPulse = (1.0 - smoothstep(0.0, pulseDist, camProximity)) * shockFade;
    if (camPulse > 0.01) {
        vec2 fromCenter = uv - vec2(0.5);
        distortOffset += normalize(fromCenter + 1e-4) * (0.045 * camPulse);
    }

    float frontFactor = (cloudAlpha > 0.001 && cloudEuclid < 1e8)
            ? (1.0 - smoothstep(cloudEuclid - 4.0, cloudEuclid + 4.0, sFront))
            : 1.0;

    uvDistortScene += distortOffset;
    uvDistortCloud += distortOffset * frontFactor;

    vec3 shockColor = vec3(0.9, 1.15, 1.5) * shellDensity * 1.45;
    shockColor += vec3(1.35, 1.4, 1.45) * wilsonCloud;
    shockColor += vec3(1.6, 1.5, 1.25) * (camPulse * 0.65);
    shockColor *= shockFade * (uLightEnabled != 0 ? uIntensity : 0.0);

    outFrontShock  += shockColor * frontFactor;
    outBehindShock += shockColor * (1.0 - frontFactor);
}

// Sky Dome Glow & Cloud Lighting
vec3 skyGlow(vec3 dir, vec3 S, vec3 lightTint) {
    vec3 toLight = S - uCamPos;
    float dLight = length(toLight);
    vec3 lDir = toLight / max(dLight, 1e-4);

    float cosTheta = dot(dir, lDir);
    float fwd = max(0.0, cosTheta);

    float rayleigh = 0.16 + 0.55 * pow(fwd, 1.5);
    float mie = 0.55 * pow(fwd, 5.0) + 1.15 * pow(fwd, 24.0);

    // Deep linear ratios produce rich amber after pow(1/2.2) instead of washed-out mustard
    vec3 colRayleigh = vec3(1.15, 0.26, 0.025) * lightTint;
    vec3 colMie = vec3(2.80, 1.35, 0.36) * lightTint;
    vec3 sky = (colRayleigh * rayleigh + colMie * mie) * 0.38;

    // abs(dir.y) keeps the horizon band strictly near dir.y == 0 (zero wash when looking down)
    float horiz = pow(1.0 - abs(dir.y), 4.0);
    sky += vec3(1.10, 0.24, 0.02) * lightTint * horiz * (0.12 + 0.30 * fwd);

    return sky;
}

// Seamless luminance- & hue-preserving surface albedo with world-locked 16x16 Minecraft
// texel micro-grain on near dark quantized vanilla blocks. Never applied to DH/Voxy LODs
// (where 1/16 block texels are sub-pixel and would moire/shimmer).
vec3 surfaceAlbedo(vec3 scene, vec3 relP, vec3 N, float viewDist, bool isFarLod) {
    vec3 rgb = max(scene, vec3(0.0));
    float peak = max(rgb.r, max(rgb.g, rgb.b));
    vec3 lin = pow(rgb, vec3(2.2));
    // Smoothly lift dark night pixels while preserving relative texel-to-texel brightness and hue
    vec3 lifted = rgb * (0.65 / (peak + 0.18));
    vec3 albedo = mix(lifted, lin, smoothstep(0.12, 0.55, peak));

    // World-locked 16x16 pixel micro-grain on near dark quantized vanilla blocks only
    if (!isFarLod) {
        float nightQuant = 1.0 - smoothstep(0.05, 0.22, peak);
        float grainMaxDist = (uDhPresent != 0) ? min(56.0, max(uVanillaFar - 32.0, 24.0)) : 56.0;
        float distMask = 1.0 - smoothstep(min(18.0, grainMaxDist * 0.4), grainMaxDist, viewDist);
        float grainStrength = nightQuant * distMask;
        if (grainStrength > 0.001) {
            vec3 worldMod = mod(uCamBlockMod + relP - N * 0.002, 64.0);
            vec3 texelCell = floor(worldMod * 16.0);
            float g1 = hash31(texelCell) - 0.5;
            float g2 = hash31(floor(texelCell * 0.5) + vec3(31.7, 11.3, 53.1)) - 0.5;
            float grain = (g1 * 0.65 + g2 * 0.35) * 0.34 * grainStrength;
            albedo *= (1.0 + grain);
        }
    }
    return max(albedo, vec3(0.0));
}

vec3 compressExhaust(vec3 x) {
    return x / (1.0 + max(x.r, max(x.g, x.b)));
}

// Extended Reinhard (W = 7.5): strictly 0 -> 0 with slope 1 (zero boundary seam).
// Peak highlights desaturate cleanly toward blinding white / pale ice-blue during the
// flash phase (flashMix -> 1) and crisp neutral white during decay (no muddy cream cast).
vec3 compressHdr(vec3 x, float flashMix) {
    x = max(x, vec3(0.0));
    float peak = max(x.r, max(x.g, x.b));
    vec3 peakTint = mix(vec3(1.0), vec3(0.92, 0.97, 1.08), clamp(flashMix, 0.0, 1.0));
    x = mix(x, vec3(peak) * peakTint, smoothstep(0.9, 5.0, peak) * 0.72);
    const float invW2 = 1.0 / (7.5 * 7.5);
    return clamp((x * (1.0 + x * invW2)) / (1.0 + x), 0.0, 1.0);
}

// Ground haze and ash expand around a fixed blast origin, independent of the observer.
void evalPostBlastDust(vec3 dir, vec3 S, float groundY, vec3 relP, float camDist, float R,
                       float ageSec, float scale, float heatNorm, vec3 lightTint,
                       inout vec3 outDustCol, inout float outDustAlpha,
                       inout vec3 outEmberGlow, inout float outDustDesat) {
    float scaleDur = sqrt(max(scale, 0.5));
    float dustActive = smoothstep(1.8, 4.5, ageSec)
                     * (1.0 - smoothstep(22.0 * scaleDur, 48.0 * scaleDur, ageSec));
    if (dustActive <= 0.001) return;

    float distDensity = clamp(1.0 - (camDist / max(R * 1.15, 1.0)), 0.0, 1.0);
    distDensity = distDensity * distDensity;
    float strength = dustActive * distDensity;
    if (strength <= 0.001) return;

    // Recover sub-block camera motion even when the absolute float position is coarse.
    vec3 camFine = mod(uCamBlockMod - mod(uCamPos, 64.0) + 32.0, 64.0) - 32.0;
    vec3 eyeOffset = reconstructRelPos(vTexCoord, 0.0);
    float surfEuclid = dot(relP - eyeOffset, dir);
    vec3 origin = (uCamPos - vec3(S.x, groundY, S.z)) + camFine + eyeOffset;
    float expansion = ageSec / (ageSec + 10.0 * scaleDur);

    vec3 toLight = (S - uCamPos) / max(camDist, 1e-4);
    float fwdGlow = pow(max(0.0, dot(dir, toLight)), 2.5);

    // 1. Real 3D world-space ground-hugging volumetric dust haze (5 jittered steps)
    float tStart = 4.0;
    float tEnd = min(surfEuclid, 160.0);
    if (tEnd > tStart + 0.5) {
        float jitter = interleavedGradientNoise(gl_FragCoord.xy);
        float dt = (tEnd - tStart) / 5.0;
        float invHeightScale = 1.0 / (42.0 * max(scale, 0.75));
        float hazeOptical = 0.0;
        float hazeSpread = 1.0 + 0.55 * expansion;

        for (int s = 0; s < 5; s++) {
            float t = tStart + (float(s) + jitter) * dt;
            vec3 samplePos = origin + dir * t;
            float hAbove = max(0.0, samplePos.y);
            float heightWeight = exp(-hAbove * invHeightScale);
            if (heightWeight > 0.01) {
                float nearFade = smoothstep(4.0, 22.0, t);
                samplePos.xz /= hazeSpread;
                samplePos.y -= ageSec * 0.9;
                vec3 sp = samplePos * 0.042;
                float n = noise3D(sp) * 0.65 + noise3D(sp * 2.13 + vec3(17.1, 31.4, 9.7)) * 0.35;
                hazeOptical += smoothstep(0.36, 0.80, n) * heightWeight * nearFade * (dt / 120.0);
            }
        }

        float hazeAlpha = (1.0 - exp(-hazeOptical * 2.2 * strength)) * 0.45;
        if (hazeAlpha > 0.001) {
            vec3 coldHaze = vec3(0.11, 0.10, 0.095);
            vec3 warmHaze = vec3(0.85, 0.36, 0.11) * lightTint;
            vec3 hazeCol = mix(coldHaze, warmHaze, clamp(heatNorm * (0.28 + 0.72 * fwdGlow), 0.0, 1.0));
            outDustCol += hazeCol * hazeAlpha;
            outDustAlpha = min(0.65, outDustAlpha + hazeAlpha);
            outDustDesat = max(outDustDesat, hazeAlpha * 0.55);
        }
    }

    // Trace an expanding, settling grid. Transform both ray origin and direction
    // so DDA crossings and depth tests stay in world units.
    float spread = 1.0 + 0.90 * expansion;
    vec3 cellSize = vec3(1.45 * spread, 1.85, 1.45 * spread);
    vec3 ro = (origin + vec3(0.0, 1.4 * ageSec, 0.0)) / cellSize;
    vec3 rd = dir / cellSize;
    vec3 stepDir = mix(vec3(-1.0), vec3(1.0), step(vec3(0.0), rd));
    vec3 tDelta = 1.0 / max(abs(rd), vec3(1e-6));
    vec3 invRd = stepDir * tDelta;
    vec3 cell = floor(ro);
    vec3 tMax = ((cell + step(vec3(0.0), stepDir)) - ro) * invRd;

    vec3 ashFlakeCol = mix(vec3(0.08, 0.075, 0.07), vec3(0.75, 0.38, 0.14) * lightTint,
            clamp(heatNorm * (0.35 + 0.65 * fwdGlow), 0.0, 1.0));
    vec3 emberCol = vec3(3.2, 1.05, 0.22) * lightTint * max(heatNorm, 0.0);

    // A ray can cross up to three faces before its first full cell of travel.
    // Fade before the 12-cell budget runs out, including diagonal views.
    float gridRate = dot(abs(rd), vec3(1.0));
    float range = min(22.0, 9.0 / gridRate);
    float limit = min(surfEuclid, range);
    float radialRate = (0.90 * (1.0 - expansion)) / ((ageSec + 10.0 * scaleDur) * spread);
    for (int k = 0; k < 12; k++) {
        vec3 wrappedCell = mod(cell, 128.0);
        vec3 h = hash33(wrappedCell);
        float presence = smoothstep(h.x, h.x + 0.08, 0.76 * strength);
        if (presence > 0.0) {
            vec3 p = cell + 0.18 + 0.64 * hash33(wrappedCell + vec3(7.3, 19.1, 3.7));
            vec3 toP = (p - ro) * cellSize;
            float worldT = dot(toP, dir);
            if (worldT > 0.75 && worldT < limit) {
                vec3 diff = toP - dir * worldT;
                // Align each streak with its own outward velocity and settling speed.
                vec3 velocity = (origin + toP) * radialRate;
                velocity.y = -1.4;
                float speed = length(velocity);
                vec3 windUnit = velocity / speed;
                vec3 alongW = windUnit * dot(diff, windUnit);
                float stretch = min(0.65, speed * 0.05);
                float dEllip = length(diff - alongW * stretch);
                float moteRad = (0.013 + 0.015 * h.y) * 1.85 + worldT * 0.0016;
                float mote = 1.0 - smoothstep(moteRad * 0.22, moteRad, dEllip);
                if (mote > 0.001) {
                    mote *= presence * smoothstep(0.75, 2.0, worldT)
                          * (1.0 - smoothstep(range * 0.70, range, worldT))
                          * smoothstep(0.0, 0.20, surfEuclid - worldT);
                    float glow = step(0.78, h.z) * smoothstep(0.06, 0.18, heatNorm);
                    outEmberGlow += emberCol * (mote * glow * 0.90);
                    float a = mote * (1.0 - glow) * 0.65;
                    outDustCol += ashFlakeCol * a;
                    outDustAlpha = min(0.75, outDustAlpha + a);
                }
            }
        }

        if (tMax.x < tMax.y && tMax.x < tMax.z) {
            if (tMax.x >= limit) break;
            cell.x += stepDir.x;
            tMax.x += tDelta.x;
        } else if (tMax.y < tMax.z) {
            if (tMax.y >= limit) break;
            cell.y += stepDir.y;
            tMax.y += tDelta.y;
        } else {
            if (tMax.z >= limit) break;
            cell.z += stepDir.z;
            tMax.z += tDelta.z;
        }
    }
}

// Depth-aware 4-tap joint bilateral upsample of the offscreen HDR cloud layer (RGBA16F + R32F).
// Includes thin foreground silhouette protection: when all 4 half-res taps fall across a
// depth discontinuity (e.g. a 1-pixel fence post or leaf in front of sky), checks
// centerDist < minTapCloudDist so foreground geometry cleanly occludes the mushroom.
void sampleCloudBilateral(vec2 uv, float centerDist, out vec4 outCloudHdr, out float outCloudDist) {
    vec4 coarseCol = textureLod(uCloudColorTex, uv, 0.0);
    if (coarseCol.a <= 0.001 && dot(coarseCol.rgb, vec3(1.0)) <= 0.001) {
        outCloudHdr = vec4(0.0);
        outCloudDist = 1e9;
        return;
    }

    vec2 cloudSize = vec2(textureSize(uCloudColorTex, 0));
    // Full-res path needs no upsampling
    if (cloudSize.x >= uResolution.x - 1.0 && cloudSize.y >= uResolution.y - 1.0) {
        outCloudHdr = coarseCol;
        float dW = textureLod(uCloudDistTex, uv, 0.0).r;
        outCloudDist = (coarseCol.a > 1e-4) ? (dW / coarseCol.a) : 1e9;
        return;
    }

    vec2 texel = 1.0 / max(cloudSize, vec2(1.0));
    vec2 fpos = uv * cloudSize - 0.5;
    vec2 base = floor(fpos);
    vec2 frac = clamp(fpos - base, 0.0, 1.0);
    vec2 uv00 = (base + 0.5) * texel;
    vec2 uvMin = texel * 0.5;
    vec2 uvMax = 1.0 - uvMin;
    bool centerSky = (centerDist >= 1e8);

    vec4 sumCol = vec4(0.0);
    float sumDistW = 0.0;
    float weightSum = 0.0;
    float minTapCloudDist = 1e9;

    for (int iy = 0; iy < 2; iy++) {
        float wy = (iy == 0) ? (1.0 - frac.y) : frac.y;
        for (int ix = 0; ix < 2; ix++) {
            float wx = (ix == 0) ? (1.0 - frac.x) : frac.x;
            vec2 tapUv = clamp(uv00 + vec2(float(ix), float(iy)) * texel, uvMin, uvMax);
            vec4 tapCol = textureLod(uCloudColorTex, tapUv, 0.0);
            float tapDistW = textureLod(uCloudDistTex, tapUv, 0.0).r;
            if (tapCol.a > 1e-4) {
                minTapCloudDist = min(minTapCloudDist, tapDistW / tapCol.a);
            }

            float tapSceneDist = sampleUnifiedDistance(tapUv);
            bool tapSky = (tapSceneDist >= 1e8);

            float wd;
            if (centerSky && tapSky) {
                wd = 1.0;
            } else if (centerSky != tapSky) {
                wd = 0.0;
            } else {
                float relDiff = abs(tapSceneDist - centerDist) / max(min(tapSceneDist, centerDist), 1.0);
                wd = exp(-relDiff * 16.0);
            }

            float w = wx * wy * wd;
            sumCol += tapCol * w;
            sumDistW += tapDistW * w;
            weightSum += w;
        }
    }

    if (weightSum > 1e-4) {
        outCloudHdr = sumCol / weightSum;
        float normDistW = sumDistW / weightSum;
        outCloudDist = (outCloudHdr.a > 1e-4) ? (normDistW / outCloudHdr.a) : 1e9;
    } else {
        // Thin foreground silhouette fallback: occlude if this pixel is in front of the cloud
        if (!centerSky && ((minTapCloudDist < 1e8 && centerDist < minTapCloudDist)
                || (minTapCloudDist >= 1e8 && centerDist < uVanillaFar))) {
            outCloudHdr = vec4(0.0);
            outCloudDist = 1e9;
        } else {
            outCloudHdr = coarseCol;
            outCloudDist = minTapCloudDist;
        }
    }
}

// Depth-aware 4-tap bilateral upsample of the half-res blurred shadow (R) and godrays (G).
vec2 sampleTraceBilateral(vec2 uv, float centerDist) {
    vec2 traceSize = vec2(textureSize(uTraceTex, 0));
    vec2 texel = 1.0 / max(traceSize, vec2(1.0));
    vec2 fpos = uv * traceSize - 0.5;
    vec2 base = floor(fpos);
    vec2 frac = clamp(fpos - base, 0.0, 1.0);
    vec2 uv00 = (base + 0.5) * texel;
    vec2 uvMin = texel * 0.5;
    vec2 uvMax = 1.0 - uvMin;
    bool centerSky = (centerDist >= 1e8);

    vec2 sum = vec2(0.0);
    float weightSum = 0.0;

    for (int iy = 0; iy < 2; iy++) {
        float wy = (iy == 0) ? (1.0 - frac.y) : frac.y;
        for (int ix = 0; ix < 2; ix++) {
            float wx = (ix == 0) ? (1.0 - frac.x) : frac.x;
            vec2 tapUv = clamp(uv00 + vec2(float(ix), float(iy)) * texel, uvMin, uvMax);
            vec4 tap = textureLod(uTraceTex, tapUv, 0.0);
            float tapDepth = tap.b;
            bool tapSky = (tapDepth < 0.0);

            float wd;
            if (centerSky && tapSky) {
                wd = 1.0;
            } else if (centerSky != tapSky) {
                wd = 0.0;
            } else {
                float relDiff = abs(tapDepth - centerDist) / max(min(tapDepth, centerDist), 1.0);
                wd = exp(-relDiff * 12.0);
            }

            float w = wx * wy * wd;
            sum += tap.rg * w;
            weightSum += w;
        }
    }

    if (weightSum > 1e-4) {
        return sum / weightSum;
    }
    return textureLod(uTraceTex, uv, 0.0).rg;
}

vec3 fetchScene(vec2 uv) {
    if (uSceneInPlace != 0) {
        return texelFetch(uSceneColor, ivec2(gl_FragCoord.xy), 0).rgb;
    }
    return texture(uSceneColor, clamp(uv, 0.001, 0.999)).rgb;
}

void main() {
    if (uSourceCount <= 0 && uMissileLightCount <= 0 && uHasCloudLayer == 0) {
        if (uDebugReplace != 0) {
            fragColor = vec4(0.0);
        } else {
            discard;
        }
        return;
    }

    vec2 uv = vTexCoord;
    vec3 dir = worldRayDir(uv);
    bool isFarLod = false;
    bool wasHealed = false;
    float viewDist = sampleUnifiedDistanceHealedEx(uv, isFarLod, wasHealed);
    bool geometry = (viewDist < 1e8);
    vec3 relP = geometry ? reconstructRelPos(uv, viewDist) : (dir * 1000.0);
    vec3 P = uCamPos + relP;
    float surfEuclid = geometry ? length(relP) : viewDist;

    // Sample offscreen HDR mushroom cloud + depth
    vec4 cloudHdr = vec4(0.0);
    float cloudDist = 1e9;
    if (uHasCloudLayer != 0) {
        sampleCloudBilateral(uv, viewDist, cloudHdr, cloudDist);
    }
    float cloudAlpha = clamp(cloudHdr.a, 0.0, 1.0);
    float cloudEuclid = (cloudDist < 1e8) ? length(reconstructRelPos(uv, cloudDist)) : 1e9;

    vec3 cloudBloom = (uHasCloudBloom != 0)
            ? max(textureLod(uCloudBloomTex, uv, 0.0).rgb, vec3(0.0)) * 0.38
            : vec3(0.0);

    bool doLight = (uLightEnabled != 0 && uIntensity > 0.001 && (uSourceCount > 0 || uMissileLightCount > 0));
    // Do not skip behind-light under active shockwaves so refracting an opaque cloud edge
    // never exposes an unlit dark band behind the shifted silhouette.
    bool anyActiveShock = false;
    if (uCine > 0.001) {
        for (int i = 0; i < uSourceCount; i++) {
            if (uSrcShock[i].y > 0.001 && uSrcShock[i].x > 0.5) {
                anyActiveShock = true;
                break;
            }
        }
    }
    bool skipBehindLight = (!doLight || (cloudAlpha >= 0.996 && !anyActiveShock));

    vec3 N = (!skipBehindLight && geometry) ? deriveNormal(uv, relP, viewDist, isFarLod, wasHealed) : vec3(0.0, 1.0, 0.0);

    vec3 surfaceIrradiance = vec3(0.0);
    vec3 exhaustSurface = vec3(0.0);
    vec3 exhaustHalo = vec3(0.0);
    vec3 behindAtmLight = vec3(0.0);
    vec3 frontAtmLight = vec3(0.0);
    vec3 frontShockwave = vec3(0.0);
    vec3 behindShockwave = vec3(0.0);
    vec3 flashBleach = vec3(0.0);
    float maxFlashMix = 0.0;
    vec3 dustCol = vec3(0.0);
    float dustAlpha = 0.0;
    vec3 emberGlow = vec3(0.0);
    float dustDesat = 0.0;
    vec2 uvDistortScene = vec2(0.0);
    vec2 uvDistortCloud = vec2(0.0);

    bool usePreTraced = (uHasTraceTex != 0);
    vec2 preTraced = (usePreTraced && !skipBehindLight) ? sampleTraceBilateral(uv, viewDist) : vec2(1.0, 0.0);
    if (usePreTraced && !skipBehindLight) {
        vec3 primaryTint = (uSourceCount > 0) ? uSrcLightTint[0] : vec3(1.0);
        float gr = preTraced.y / (1.0 + preTraced.y * 0.35);
        float grSkyDamp = geometry ? 1.0 : 0.30;
        behindAtmLight += vec3(1.15, 0.56, 0.19) * primaryTint * gr * grSkyDamp;
    }

    for (int i = 0; i < uSourceCount; i++) {
        vec4 src = uSources[i];
        vec3 S = src.xyz;
        float heat = src.w;
        if (heat <= 0.0) continue;

        float R = max(uSrcRadius[i], 1.0);
        vec2 shock = uSrcShock[i];
        vec4 extra = uSrcExtra[i];
        vec3 lightTint = uSrcLightTint[i];
        float ageSec = extra.x;
        float scale = extra.y;
        float groundY = extra.z;
        float flashPulse = extra.w;
        float heatNorm = heat / max(uHeatScale, 1.0);

        // 1. 3D spherical shockwave shell (depth-split against cloudEuclid)
        if (uCine > 0.001) {
            shockwave3DShell(dir, uv, vec3(S.x, groundY, S.z), shock.x, shock.y,
                    surfEuclid, cloudEuclid, cloudAlpha, ageSec, scale,
                    frontShockwave, behindShockwave, uvDistortScene, uvDistortCloud);
        }

        float camDist = length(uCamPos - S);
        float distFade = clamp(1.0 - (camDist / (R * 1.4)), 0.0, 1.0);
        distFade *= distFade;

        if (doLight) {
            // 2. Direct surface irradiance (behind any visible cloud, multiplied by scene albedo)
            if (!skipBehindLight) {
                if (geometry) {
                    vec3 toLight = S - P;
                    float lightDist = length(toLight);
                    vec3 L = toLight / max(lightDist, 1e-4);

                    float atten = clamp(1.0 - (lightDist / R), 0.0, 1.0);
                    atten = atten * atten;

                    float rawNdotL = dot(N, L);
                    float wrapNdotL = clamp((rawNdotL + 0.28) / 1.28, 0.0, 1.0);
                    float NdotL = mix(max(0.0, rawNdotL), wrapNdotL, 0.45);
                    float shadow = usePreTraced ? preTraced.x : shadowSoft(P, S, lightDist, viewDist, heatNorm, isFarLod);

                    vec3 skyBounce = vec3(1.8, 0.65, 0.14) * lightTint * max(0.0, N.y * 0.5 + 0.5) * atten * 0.55;
                    surfaceIrradiance += (vec3(7.5, 3.2, 0.85) * lightTint * (NdotL * shadow) + skyBounce) * atten * heatNorm;
                }

                // 3. Fallback full-res volumetric godrays (behind opaque cloud)
                if (!usePreTraced) {
                    float godraysRaw = godraysAndWrap(uv, S, dir, viewDist) * heatNorm * distFade * 0.40;
                    float gr = godraysRaw / (1.0 + godraysRaw * 0.35);
                    float grSkyDamp = geometry ? 1.0 : 0.30;
                    behindAtmLight += vec3(1.15, 0.56, 0.19) * lightTint * gr * grSkyDamp;
                }

                // 4. Sky & horizon glow (full on sky, very subtle distance haze on far geometry)
                float skyMask = geometry ? clamp(viewDist / 384.0, 0.0, 0.045) : 1.0;
                behindAtmLight += skyGlow(dir, S, lightTint) * heatNorm * uHaloStrength * distFade * skyMask * 0.85;
            }

            // 5. Atmospheric line-of-sight air in-scattering, split around cloudDist:
            //    full air column behind cloud + foreground air column in front of cloud.
            vec3 airCol = vec3(2.4, 0.88, 0.20) * lightTint * heatNorm * distFade * 0.16;
            if (!skipBehindLight) {
                behindAtmLight += airCol * airMarch(dir, S, viewDist, R);
            }
            if (cloudAlpha > 0.001 && cloudDist < 1e8) {
                frontAtmLight += airCol * airMarch(dir, S, min(viewDist, cloudDist), R) * cloudAlpha;
            }
        }

        // 6. Double-pulse initial thermal flash: angularly focused HDR energy + halation
        //    instead of a flat 2D screen wash, preserving scene depth and volume.
        if (doLight && uCine > 0.001 && flashPulse > 0.01) {
            float flashAtten = clamp(1.0 - (camDist / (R * 1.5)), 0.0, 1.0);
            flashAtten *= flashAtten;
            vec3 toFlash = (S - uCamPos) / max(camDist, 1e-4);
            float flashFocus = 0.25 + 0.75 * pow(max(0.0, dot(dir, toFlash)), 2.5);
            float fStrength = flashPulse * flashAtten;
            maxFlashMix = max(maxFlashMix, fStrength);
            flashBleach += vec3(2.4, 2.6, 3.1) * lightTint * (fStrength * flashFocus * 0.85);
        }

        // 7. Experimental 3D world-space post-blast dust haze & flying ash/ember motes
        if (uDustEnabled != 0 && uCine > 0.001) {
            evalPostBlastDust(dir, S, groundY, relP, camDist, R, ageSec, scale, heatNorm, lightTint,
                    dustCol, dustAlpha, emberGlow, dustDesat);
        }
    }

    if (doLight) {
        surfaceIrradiance *= uIntensity;
        behindAtmLight    *= uIntensity;
        frontAtmLight     *= uIntensity;
        flashBleach       *= uIntensity;
    }

    // 8. Flying ballistic missile exhaust point lights (local surface glow + depth-occluded nozzle halo).
    //    Applied after nuke uIntensity scaling so high nukeLightIntensity values do not flood the sky
    //    or wash the fiery orange exhaust out into pale cream.
    if (doLight && uMissileLightCount > 0) {
        for (int i = 0; i < uMissileLightCount; i++) {
            vec4 ml = uMissileLights[i];
            vec4 mc = uMissileColors[i];
            vec3 M = ml.xyz;
            float R = max(ml.w, 1.0);
            float mInt = mc.w;
            if (mInt <= 0.0) continue;

            vec3 camToM = M - uCamPos;
            float tClose = dot(camToM, dir);
            float perp = length((dir * tClose) - camToM);

            if (geometry && !skipBehindLight) {
                vec3 mP = P;
                float d = length(M - mP);
                // Distant track-rendered missiles write extended-projection depth (near=0.05, far=8e6);
                // when vanilla uProjInv decodes those pixels short of M, recover true world position.
                if (d >= R && tClose > 32.0 && perp < min(R * 0.35, 16.0)) {
                    float d0m = sampleRawDepth(uv);
                    if (d0m < 1.0) {
                        float fnExt = (8000000.0 * 0.05) / (8000000.0 - 0.05);
                        float zExt = fnExt / max(1.0 - d0m, 1e-7);
                        if (abs(zExt - tClose) < min(R * 0.45, 20.0)) {
                            mP = reconstructWorldPos(uv, zExt);
                            d = length(M - mP);
                        }
                    }
                }
                if (d < R) {
                    vec3 toM = M - mP;
                    vec3 L = toM / max(d, 1e-4);
                    float a = 1.0 - d / R;
                    a = a * a;
                    // The hull gets its own vertex lighting. Keep bounce on nearby terrain subtle.
                    float diffuse = 0.035 + 0.965 * max(dot(N, L), 0.0);
                    float boost = 1.0 + 0.35 / (1.0 + d * d * 0.25);
                    exhaustSurface += mc.rgb * diffuse * a * boost * mInt;
                }
            }

            if (tClose > 0.5 && (!geometry || tClose < surfEuclid + 0.08)) {
                float maxHaloR = R * 0.24;
                if (perp < maxHaloR) {
                    float distFade = 1.0 / (1.0 + tClose * 0.0025);
                    float halo = exp(-perp / max(R * 0.030, 0.45)) * 0.22
                               + exp(-perp / max(R * 0.080, 1.0)) * 0.022;
                    halo *= 1.0 - smoothstep(maxHaloR * 0.55, maxHaloR, perp);
                    if (!skipBehindLight) {
                        exhaustHalo += mc.rgb * halo * mInt * distFade;
                    }
                }
            }
        }
    }

    behindAtmLight += behindShockwave;

    // Heat shimmer distortion on near illuminated surfaces when scene copy is available
    if (uHasScene != 0 && uSceneInPlace == 0 && uSolidAdd == 0 && uDebugReplace == 0
            && uCine > 0.001 && viewDist < 80.0
            && dot(surfaceIrradiance + behindAtmLight + frontAtmLight + frontShockwave, vec3(1.0)) > 0.01) {
        vec3 shimmerCoord = P * 0.12 + vec3(0.0, uTime * 2.5, 0.0);
        vec2 shimmerOffset = (vec2(fbm3D(shimmerCoord), fbm3D(shimmerCoord + 12.5)) - 0.5) * 0.007;
        uvDistortScene += shimmerOffset * clamp(1.0 - viewDist / 80.0, 0.0, 1.0);
    }

    // Refract the offscreen mushroom cloud when a 3D shockwave passes in front of it.
    // Re-sample through sampleCloudBilateral and depth-check against viewDist so refraction
    // never smears the mushroom cloud onto foreground buildings, trees, or terrain.
    if (uHasCloudLayer != 0 && dot(uvDistortCloud, uvDistortCloud) > 1e-8) {
        vec2 refractedCloudUv = clamp(uv + uvDistortCloud, 0.001, 0.999);
        vec4 refractedCol;
        float refractedDist;
        sampleCloudBilateral(refractedCloudUv, viewDist, refractedCol, refractedDist);
        if (!geometry || (refractedDist < 1e8 && refractedDist < viewDist)) {
            cloudHdr = refractedCol;
            cloudAlpha = clamp(cloudHdr.a, 0.0, 1.0);
        }
    }

    // Separate classic NTM smoke [0..cloudAlpha] from HDR core/flash excess (> cloudAlpha)
    vec3 cloudBase   = min(cloudHdr.rgb, vec3(cloudAlpha));
    vec3 cloudExcess = max(cloudHdr.rgb - cloudBase, vec3(0.0));

    vec3 frontAdded = frontAtmLight + frontShockwave + flashBleach + cloudExcess + cloudBloom + emberGlow;

    if (uHasScene != 0 && uSolidAdd == 0 && uDebugReplace == 0) {
        // Exact bit-for-bit passthrough when neither light, cloud, bloom, dust, nor distortion touches this pixel
        bool hasAnyWork = (cloudAlpha > 0.0005)
                || (dustAlpha > 0.0005)
                || (dustDesat > 0.0005)
                || (dot(surfaceIrradiance + behindAtmLight + frontAdded + exhaustSurface + exhaustHalo, vec3(1.0)) > 0.0001)
                || (dot(uvDistortScene, uvDistortScene) > 1e-10);
        if (!hasAnyWork) {
            fragColor = vec4(fetchScene(uv), 1.0);
            return;
        }

        vec3 baseScene = fetchScene(uv + uvDistortScene);

        // Mild fallout desaturation when experimental post-blast dust is active
        if (dustDesat > 0.001) {
            float luma = dot(baseScene, vec3(0.2126, 0.7152, 0.0722));
            baseScene = mix(baseScene, vec3(luma), dustDesat);
        }

        // 1. Linear scene + light BEHIND the mushroom cloud (surface * albedo + sky/godrays/behind-air)
        vec3 ambient = pow(max(baseScene, vec3(0.0)), vec3(2.2));
        vec3 albedo  = geometry ? surfaceAlbedo(baseScene, relP, N, viewDist, isFarLod) : vec3(1.0);
        vec3 behindLight = surfaceIrradiance * albedo + behindAtmLight;
        // During intense nuclear flash, explosion energy suppresses the dark night lightmap
        if (geometry && maxFlashMix > 0.01) {
            float suppress = clamp(maxFlashMix * 0.65, 0.0, 0.65);
            ambient = mix(ambient, ambient * 0.35, suppress);
        }
        vec3 sceneLit = ambient + compressHdr(behindLight, maxFlashMix) * max(1.0 - ambient, vec3(0.0));

        // Preserve the amber hue and the original texture. Do not lift dark pixels like a nuclear flash.
        vec3 engine = exhaustSurface * mix(ambient, max(baseScene, vec3(0.0)), 0.32) + exhaustHalo;
        sceneLit += compressExhaust(engine) * max(1.0 - sceneLit, vec3(0.0));

        // 2. Composite offscreen mushroom cloud: base smoke keeps exact NTM brightness without darkening
        vec3 withCloud = sceneLit * (1.0 - cloudAlpha) + cloudBase;

        // 3. Light IN FRONT of cloud (front shockwave, front air, flash) + HDR core/flash excess + bloom
        vec3 finalLin = withCloud + compressHdr(frontAdded, maxFlashMix) * max(1.0 - withCloud, vec3(0.0));

        // 4. Post-blast dust & ash overlay (depth-weighted, transparent near camera)
        if (dustAlpha > 0.001) {
            finalLin = finalLin * (1.0 - dustAlpha) + dustCol;
        }

        fragColor = vec4(pow(max(finalLin, vec3(0.0)), vec3(1.0 / 2.2)), 1.0);
    } else {
        // Fallback when scene texture copy is unavailable (premultiplied GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
        vec3 cloudUnprem = (cloudAlpha > 1e-4) ? (cloudBase / cloudAlpha) : vec3(0.0);
        vec3 cloudSrgb = pow(max(cloudUnprem, vec3(0.0)), vec3(1.0 / 2.2)) * cloudAlpha;
        vec3 addLin = (compressHdr(surfaceIrradiance * 0.5 + behindAtmLight, maxFlashMix)
                     + compressExhaust(exhaustSurface * 0.16 + exhaustHalo)) * (1.0 - cloudAlpha)
                + compressHdr(frontAdded, maxFlashMix) + dustCol;
        vec3 addSrgb = pow(max(addLin, vec3(0.0)), vec3(1.0 / 2.2));
        fragColor = vec4(cloudSrgb + addSrgb, clamp(cloudAlpha + dustAlpha * (1.0 - cloudAlpha), 0.0, 1.0));
    }
}
