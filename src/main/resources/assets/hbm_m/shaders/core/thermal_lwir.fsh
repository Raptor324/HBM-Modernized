#version 150

in vec2 vTexCoord;
out vec4 fragColor;

uniform sampler2D uDepthTex0;
uniform sampler2D uSceneColor;
uniform sampler2D uThermalMask;
uniform sampler2D uPrevThermal;

uniform mat4  uProj;
uniform mat4  uModelViewInv;
uniform vec3  uCamPos;
uniform vec2  uResolution;
uniform float uVanillaFar;

uniform vec3  uSunDir;
uniform float uDayFactor;
uniform float uCrossover;
uniform float uRainLevel;
uniform float uTime;
uniform float uFpnDrift;
uniform float uNucFreeze;
uniform float uAgcExposure;

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float luma(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

float sampleRawDepth(vec2 uv) {
    return textureLod(uDepthTex0, clamp(uv, vec2(0.001), vec2(0.999)), 0.0).r;
}

float linearizeVanillaDepth(float zNdc) {
    float zN = zNdc * 2.0 - 1.0;
    return -uProj[3][2] / max(-uProj[2][2] - zN, 1e-6);
}

bool isEntityVisibleAt(vec4 maskSample, float sceneLinearDist) {
    return (maskSample.a > 0.5) && (maskSample.g <= sceneLinearDist + 0.45);
}

// Artifact-free world thermal reconstruction:
// Keeps background terrain strictly in the [0.03 .. 0.44] cool/mid-grey range so
// White-Hot entities ([0.68 .. 1.00]) always stand out with unmistakable contrast.
float computeWorldThermal(vec2 uv, float d0, float viewDist, bool isSky) {
    float skyTemp = mix(0.035, 0.13, uRainLevel);
    if (isSky) {
        return skyTemp;
    }

    vec2 texel = 1.0 / max(uResolution, vec2(1.0));

    // 5-tap microbolometer optical low-pass filter: suppresses 16x16 pixel-art blockiness
    // while preserving smooth vertex shading, block faces, and ambient occlusion.
    vec3 c0 = textureLod(uSceneColor, uv, 0.0).rgb;
    vec3 c1 = textureLod(uSceneColor, clamp(uv + texel * vec2( 1.25,  1.25), vec2(0.001), vec2(0.999)), 0.0).rgb;
    vec3 c2 = textureLod(uSceneColor, clamp(uv + texel * vec2(-1.25,  1.25), vec2(0.001), vec2(0.999)), 0.0).rgb;
    vec3 c3 = textureLod(uSceneColor, clamp(uv + texel * vec2( 1.25, -1.25), vec2(0.001), vec2(0.999)), 0.0).rgb;
    vec3 c4 = textureLod(uSceneColor, clamp(uv + texel * vec2(-1.25, -1.25), vec2(0.001), vec2(0.999)), 0.0).rgb;
    vec3 blurred = c0 * 0.40 + (c1 + c2 + c3 + c4) * 0.15;

    float baseLuma = luma(blurred);
    float microDetail = clamp((luma(c0) - baseLuma) * 0.35, -0.04, 0.04);

    // Normalized screen-space depth relief: reveals block corners, stairs, and tunnel geometry
    // even in 100% pitch-black caves (baseLuma == 0) without any depth-normal quantization rings.
    vec2 dOff = texel * 1.5;
    float dR = linearizeVanillaDepth(sampleRawDepth(uv + vec2(dOff.x, 0.0)));
    float dL = linearizeVanillaDepth(sampleRawDepth(uv - vec2(dOff.x, 0.0)));
    float dU = linearizeVanillaDepth(sampleRawDepth(uv + vec2(0.0, dOff.y)));
    float dD = linearizeVanillaDepth(sampleRawDepth(uv - vec2(0.0, dOff.y)));

    float capD = viewDist + 1.5;
    float neighborAvgD = 0.25 * (min(dR, capD) + min(dL, capD) + min(dU, capD) + min(dD, capD));
    float depthRelief = clamp((neighborAvgD - viewDist) / max(viewDist * 0.14, 0.25), -0.06, 0.08);

    // Base ambient thermal mass (night vs solar-heated day)
    float ambientMass = mix(0.13, 0.21, uDayFactor);
    float shadedMass  = 0.18 * pow(clamp(baseLuma, 0.0, 1.0), 0.75);

    // Cave proximity relief so pitch-black underground rooms have clear depth separation
    float darkMask = 1.0 - smoothstep(0.0, 0.22, baseLuma);
    float caveProximity = darkMask * exp(-viewDist * 0.045) * 0.09;

    float terrainHeat = ambientMass + shadedMass + depthRelief + microDetail + caveProximity;

    // Water & ice cool down due to evaporative/thermal absorption
    if (blurred.b > blurred.r * 1.15 && blurred.b > blurred.g * 1.05) {
        terrainHeat -= 0.05;
    }

    // Dawn/dusk thermal crossover & rain washout flatten background terrain contrast
    terrainHeat = mix(terrainHeat, 0.20, uCrossover * 0.45);
    terrainHeat = mix(terrainHeat, 0.17, uRainLevel * 0.55);
    terrainHeat = clamp(terrainHeat, 0.04, 0.36);

    // True incandescent heat sources ONLY (lava, fire, magma, torches, glowing furnace cores)
    float luma0 = luma(c0);
    float fireMask = smoothstep(0.62, 0.95, c0.r)
                   * smoothstep(0.28, 0.75, c0.g)
                   * smoothstep(0.38, 0.68, c0.r - c0.b)
                   * smoothstep(0.55, 0.90, luma0);
    terrainHeat = mix(terrainHeat, 0.90, fireMask * 0.85);

    // Atmospheric IR transmittance fade into the horizon
    float horizonTemp = mix(0.10, 0.16, uRainLevel);
    float atmTransmittance = exp(-viewDist * mix(0.0035, 0.016, uRainLevel));
    terrainHeat = mix(horizonTemp, terrainHeat, atmTransmittance);

    return terrainHeat;
}

void main() {
    vec2 uv = clamp(vTexCoord, vec2(0.001), vec2(0.999));

    // Mechanical NUC shutter calibration freeze
    if (uNucFreeze > 0.5) {
        fragColor = vec4(textureLod(uPrevThermal, uv, 0.0).rgb, 1.0);
        return;
    }

    float d0 = sampleRawDepth(uv);
    float rawViewDist = (d0 < 0.999999) ? linearizeVanillaDepth(d0) : 1.0e9;
    bool isSky = (d0 >= 0.999999) || (rawViewDist > uVanillaFar);
    float sceneDist = isSky ? 1.0e9 : rawViewDist;

    float bgHeat = computeWorldThermal(uv, d0, sceneDist, isSky);

    // Apply AGC gain to background terrain while keeping it below the entity white-hot band
    float thermal = clamp((bgHeat - 0.02) * uAgcExposure, 0.02, 0.88);

    // Entity thermal pass + DDE (Digital Detail Enhancement) dark silhouette halo
    vec2 texel = 1.0 / max(uResolution, vec2(1.0));
    vec4 entCenter = textureLod(uThermalMask, uv, 0.0);
    vec4 entR = textureLod(uThermalMask, clamp(uv + vec2( 2.0 * texel.x, 0.0), vec2(0.001), vec2(0.999)), 0.0);
    vec4 entL = textureLod(uThermalMask, clamp(uv + vec2(-2.0 * texel.x, 0.0), vec2(0.001), vec2(0.999)), 0.0);
    vec4 entU = textureLod(uThermalMask, clamp(uv + vec2(0.0,  2.0 * texel.y), vec2(0.001), vec2(0.999)), 0.0);
    vec4 entD = textureLod(uThermalMask, clamp(uv + vec2(0.0, -2.0 * texel.y), vec2(0.001), vec2(0.999)), 0.0);

    bool centerVis = isEntityVisibleAt(entCenter, sceneDist);
    if (centerVis) {
        // Internal anatomical DDE sharpening so limbs, head, and armor plates stay crisp
        float nR = isEntityVisibleAt(entR, sceneDist) ? entR.r : entCenter.r * 0.75;
        float nL = isEntityVisibleAt(entL, sceneDist) ? entL.r : entCenter.r * 0.75;
        float nU = isEntityVisibleAt(entU, sceneDist) ? entU.r : entCenter.r * 0.75;
        float nD = isEntityVisibleAt(entD, sceneDist) ? entD.r : entCenter.r * 0.75;
        float avgEnt = 0.25 * (nR + nL + nU + nD);
        float entDde = entCenter.r + (entCenter.r - avgEnt) * 0.85;

        // Subtle atmospheric attenuation over long distances (still bright white-hot at 100+ blocks)
        float entAtm = exp(-entCenter.g * 0.0020);
        float entWhiteHot = clamp(entDde * entAtm, 0.72, 1.0);
        // S-curve boost into upper white-hot range [0.76 .. 1.0]
        entWhiteHot = mix(0.76, 1.0, smoothstep(0.45, 1.05, entWhiteHot));
        thermal = entWhiteHot;
    } else {
        // DDE Dark Halo: carve a crisp dark outline around any visible white-hot entity
        bool neighborVis = isEntityVisibleAt(entR, sceneDist)
                        || isEntityVisibleAt(entL, sceneDist)
                        || isEntityVisibleAt(entU, sceneDist)
                        || isEntityVisibleAt(entD, sceneDist);
        if (neighborVis) {
            thermal *= 0.35;
        }
    }

    // Subtle microbolometer grain + vertical Fixed Pattern Noise + horizontal scanlines
    float snowAmp = mix(0.006, 0.013, max(uCrossover, uRainLevel));
    float snow = (hash12(floor(gl_FragCoord.xy) + vec2(uTime * 37.0, uTime * 19.0)) - 0.5) * snowAmp;
    float fpn = (hash12(vec2(floor(gl_FragCoord.x), 17.0)) - 0.5) * 0.010 * uFpnDrift;
    float scanline = sin((gl_FragCoord.y + uTime * 18.0) * 1.5707963) * 0.012;
    thermal = clamp(thermal + snow + fpn - scanline, 0.0, 1.0);

    // Cool OLED phosphor white balance + subtle germanium lens edge chromatic tint & vignette
    vec2 centered = (uv - 0.5) * vec2(uResolution.x / max(uResolution.y, 1.0), 1.0);
    float rDist = length(centered);
    float vignette = 1.0 - 0.36 * smoothstep(0.48, 0.96, rDist);
    float edgeChrom = smoothstep(0.55, 0.98, rDist) * 0.04;
    vec3 oledColor = vec3(thermal) * vec3(0.94 + edgeChrom, 0.98, 1.0 - edgeChrom * 0.5) * vignette;

    // Crisp native-resolution LWIR HUD overlay: subtle corner framing brackets
    vec2 px = gl_FragCoord.xy;
    vec2 halfRes = uResolution * 0.5;
    vec2 dCenter = abs(px - halfRes);
    float tick = 0.0;
    // Outer scope corner brackets (at ~36% from screen center)
    vec2 bracketBox = halfRes * 0.72;
    vec2 bDiff = abs(dCenter - bracketBox);
    bool inBracketH = bDiff.y < 1.2 && dCenter.x <= bracketBox.x && dCenter.x >= bracketBox.x - 28.0;
    bool inBracketV = bDiff.x < 1.2 && dCenter.y <= bracketBox.y && dCenter.y >= bracketBox.y - 28.0;
    if (inBracketH || inBracketV) tick = 1.0;

    oledColor = mix(oledColor, vec3(0.72, 0.92, 0.98), tick * 0.38);

    fragColor = vec4(oledColor, 1.0);
}
