#version 150

// Half-resolution screen-space shadow & volumetric godray trace pass for RawScreenSpaceLight.
// Outputs RGBA16F: R = weighted shadow visibility [0..1], G = accumulated godray intensity,
// B = linear view distance (or -1.0 for sky, used directly by the bilateral blur & upsample), A = 1.0.

in vec2 vTexCoord;
out vec4 fragColor;

uniform sampler2D uDepthTex0;
uniform sampler2D uDhDepthTex;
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
uniform float     uVanillaFar;
uniform float     uHeatScale;
uniform int       uDhBlittedInDepth0;
uniform vec2      uResolution;

const int   SHADOW_STEPS     = 18;
const float SHADOW_THICKNESS = 1.8;
const float OCCLUDER_MAX_LEN = 36.0;
const int   GODRAY_STEPS     = 12;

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
// bleeding across real foreground silhouettes (requires both opposite neighbors to lie on a
// continuous nearer surface).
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

float sampleUnifiedDistanceHealedEx(vec2 uv, out bool outIsFarLod) {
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
        return best;
    }
    return dC;
}

vec3 viewRay(vec2 uv, out vec3 eye) {
    eye = uProjInv[2].xyz / uProjInv[2].w;
    vec4 h = uProjInv * vec4(uv * 2.0 - 1.0, 0.0, 1.0);
    return h.xyz - eye * h.w;
}

vec3 reconstructWorldPos(vec2 uv, float distanceW) {
    vec3 eye;
    vec3 ray = viewRay(uv, eye);
    return uCamPos + (uModelViewInv * vec4(eye + ray * distanceW, 1.0)).xyz;
}

vec3 worldRayDir(vec2 uv) {
    vec3 eye;
    return normalize(mat3(uModelViewInv) * viewRay(uv, eye));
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

// Adaptive quadratic-stepped soft screen-space shadow: dense near surfaces for crisp
// building shadows, expanding smoothly up to ~420 blocks across distant DH/Voxy valleys.
// Scales area-light penumbra jitter and thickness softness with heatNorm so a huge hot
// fireball casts soft global-illumination-like penumbras rather than rigid spotlight edges.
float shadowSoft(vec3 P, vec3 S, float lightDist, float viewDist, float jitter, float heatNorm, bool startLod) {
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
    // Keep area-light target jitter tight so thin distant bridges/walls never strobe across
    // flat water when the camera moves rapidly (bilateral blur smooths the penumbra cleanly).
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
        // Crossing the vanilla/DH Bayer8 seam: suppress false self-shadowing from the 0.125-block
        // vanilla-vs-DH water height step (Y=62.875 vs Y=63.0) and 1-block LOD quantization.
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

// Smooth screen-space volumetric godrays restricted to forward hemisphere
float godraysAndWrap(vec2 uv, vec3 S, vec3 dir, float viewDist, float jitter) {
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

void main() {
    if (uSourceCount <= 0) {
        fragColor = vec4(1.0, 0.0, -1.0, 1.0);
        return;
    }

    vec2 uv = vTexCoord;
    vec3 dir = worldRayDir(uv);
    bool isFarLod = false;
    float viewDist = sampleUnifiedDistanceHealedEx(uv, isFarLod);
    bool geometry = (viewDist < 1e8);
    vec3 P = geometry ? reconstructWorldPos(uv, viewDist) : (uCamPos + dir * 1000.0);
    float jitter = interleavedGradientNoise(gl_FragCoord.xy);

    float shadowSum = 0.0;
    float shadowWeight = 0.0;
    float godraysTotal = 0.0;

    for (int i = 0; i < uSourceCount; i++) {
        vec4 src = uSources[i];
        vec3 S = src.xyz;
        float heat = src.w;
        if (heat <= 0.0) continue;

        float R = max(uSrcRadius[i], 1.0);
        float heatNorm = heat / max(uHeatScale, 1.0);

        if (geometry) {
            float lightDist = length(S - P);
            float atten = clamp(1.0 - (lightDist / R), 0.0, 1.0);
            atten *= atten;
            float w = atten * heatNorm;
            if (w > 1e-4) {
                float sh = shadowSoft(P, S, lightDist, viewDist, jitter, heatNorm, isFarLod);
                shadowSum += sh * w;
                shadowWeight += w;
            }
        }

        float camDist = length(uCamPos - S);
        float distFade = clamp(1.0 - (camDist / (R * 1.4)), 0.0, 1.0);
        distFade *= distFade;
        if (distFade * heatNorm > 1e-4) {
            godraysTotal += godraysAndWrap(uv, S, dir, viewDist, jitter) * heatNorm * distFade * 0.40;
        }
    }

    float finalShadow = (shadowWeight > 1e-4) ? (shadowSum / shadowWeight) : 1.0;
    fragColor = vec4(finalShadow, godraysTotal, geometry ? viewDist : -1.0, 1.0);
}
