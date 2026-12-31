#version 150

// Offscreen HDR NukeTorex cloud & flash fragment shader (GL 3.2 Core / #version 150).
// MRT outputs bound via glBindFragDataLocation before link:
//   0 -> outColor (RGBA16F, premultiplied linear HDR rgb, accumulated opacity a)
//   1 -> outDist  (R32F,    premultiplied weighted linear clip-W distance; .a carries a for GL_ONE_MINUS_SRC_ALPHA)
// Global blend state: GL_ONE, GL_ONE_MINUS_SRC_ALPHA.
//   Smoke/cloudlet: outColor = vec4(rgbLin * a, a);          outDist = vec4(fragDist * a, 0.0, 0.0, a);
//   Additive flash: outColor = vec4(flashLin * flashA, 0.0); outDist = vec4(0.0);

in vec2 vUv;
in vec4 vColor;
in vec3 vMeta;   // x = puffRadius, y = puffHeat [0..1], z = mode (0=smoke, 1=flash, 2=cond/shock)
in vec3 vRelPos;

out vec4 outColor;
out vec4 outDist;

uniform sampler2D uTex;
uniform sampler2D uDepthTex0;
uniform sampler2D uDhDepthTex;
uniform int       uVanillaReverseZ;
uniform int       uDhReverseZ;
uniform int       uDhZeroToOne;
uniform int       uDhPresent;
uniform vec4      uDhDepthRow;
uniform float     uDhFar;
uniform float     uDhFadeDist;
uniform float     uVanillaFar;
uniform int       uDhBlittedInDepth0;
uniform mat4      uProjInv;
uniform vec2      uTargetSize;
uniform vec3      uCamPos;
uniform vec3      uCamRight;
uniform vec3      uCamUp;
uniform vec3      uCamForward;
uniform vec3      uSunDir;
uniform float     uDayFactor;
uniform vec4      uSources[8];
uniform vec4      uSrcExtra[8];
uniform vec3      uSrcCoreTint[8];
uniform int       uSourceCount;
uniform float     uHeatScale;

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

float sampleUnifiedDistance(vec2 uv) {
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
        return linDh;
    }
    return 1e9;
}

void main() {
    vec4 tex = texture(uTex, vUv);
    float rawAlpha = tex.a * clamp(vColor.a, 0.0, 1.0);
    if (rawAlpha <= 0.003) {
        discard;
    }

    vec2 screenUv = clamp(gl_FragCoord.xy / max(uTargetSize, vec2(1.0)), 0.0, 1.0);
    // gl_FragCoord.w == 1 / clip.w, matching sampleUnifiedDistance's clip-W metric exactly.
    float fragDist = 1.0 / max(gl_FragCoord.w, 1e-7);
    float sceneDist = sampleUnifiedDistance(screenUv);
    if (fragDist >= sceneDist) {
        discard;
    }

    // Soft-particle feathering against vanilla & DH/Voxy geometry
    float featherWidth = max(1.5, vMeta.x * 0.7);
    float depthFade = (sceneDist >= 1e8)
            ? 1.0
            : smoothstep(0.0, featherWidth, sceneDist - fragDist);
    float a = rawAlpha * depthFade;
    if (a <= 0.002) {
        discard;
    }

    // Mode 1: additive detonation flash (flare.png).
    // Writing alpha = 0.0 under GL_ONE, GL_ONE_MINUS_SRC_ALPHA makes it pure additive
    // without touching accumulated cloud opacity (colorTex.a) or weighted depth (distTex.r).
    if (vMeta.z > 0.5 && vMeta.z < 1.5) {
        vec3 flashSrgb = clamp(tex.rgb * vColor.rgb, 0.0, 1.0);
        vec3 flashLin = pow(flashSrgb, vec3(2.2)) * 4.5;
        outColor = vec4(flashLin * a, 0.0);
        outDist  = vec4(0.0);
        return;
    }

    // Mode 0 (cloudlet smoke / cap / ring) and Mode 2 (condensation / shock dust)
    vec3 baseSrgb = clamp(tex.rgb * vColor.rgb, 0.0, 1.0);
    vec3 rgbLin = pow(baseSrgb, vec3(2.2));

    // Spherical puff pseudo-normal from billboard UV (vUv = (0,0) top-left .. (1,1) bottom-right)
    vec2 q = vUv * 2.0 - 1.0;
    float r2 = dot(q, q);
    float zSphere = sqrt(max(0.0, 1.0 - r2));
    vec3 puffN = normalize(uCamRight * q.x - uCamUp * q.y - uCamForward * zSphere);

    float vHeat = clamp(vMeta.y, 0.0, 1.0);

    // Subtle directional sun + sky shading on cold smoke, preserving classic NTM brightness
    float sunWrap = dot(puffN, uSunDir) * 0.5 + 0.5;
    vec3 viewDir = vRelPos / max(length(vRelPos), 1e-4);
    float cosSun = dot(viewDir, uSunDir);
    float rimMask = smoothstep(0.25, 0.95, r2) * (1.0 - tex.a * 0.55);
    float silverRim = pow(max(0.0, cosSun), 6.0) * rimMask * 0.22 * uDayFactor;

    float dayShade = mix(0.80, 1.15, sunWrap) + silverRim;
    float nightShade = mix(0.24, 0.38, puffN.y * 0.5 + 0.5);
    float envLight = mix(nightShade, dayShade, uDayFactor);
    rgbLin *= mix(envLight, 1.0, vHeat);

    // HDR self-emission on hot plasma cloudlets (preserves both standard orange & Balefire green)
    if (vHeat > 0.05) {
        float coreBoost = smoothstep(0.05, 0.95, vHeat);
        rgbLin *= (1.0 + coreBoost * 1.95);
    }

    // Internal fireball under-lighting on cap underside & stem folds
    if (vMeta.z < 1.5 && uSourceCount > 0) {
        vec3 coreBounce = vec3(0.0);
        vec3 worldP = uCamPos + vRelPos;
        for (int i = 0; i < uSourceCount; i++) {
            vec4 src = uSources[i];
            if (src.w <= 0.0) continue;
            vec3 toCore = src.xyz - worldP;
            float dCore = length(toCore);
            float coreR = max(24.0, uSrcExtra[i].y * 95.0);
            if (dCore < coreR) {
                vec3 dirToCore = toCore / max(dCore, 1e-3);
                float facingCore = max(0.0, dot(puffN, dirToCore) * 0.72 + 0.28);
                float falloff = 1.0 - (dCore / coreR);
                falloff *= falloff;
                float heatNorm = src.w / max(uHeatScale, 1.0);
                coreBounce += uSrcCoreTint[i] * (facingCore * falloff * heatNorm * 1.05);
            }
        }
        rgbLin += (rgbLin * 0.65 + vec3(0.16)) * coreBounce * (1.0 - vHeat * 0.45);
    }

    outColor = vec4(rgbLin * a, a);
    // Write `a` into outDist.a so GL_ONE_MINUS_SRC_ALPHA blends the R32F distance attachment
    // identically to outColor.a (front-most opaque puffs dominate without overflow).
    outDist  = vec4(fragDist * a, 0.0, 0.0, a);
}
