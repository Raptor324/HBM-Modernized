#version 150

in vec2 texCoord;
in vec3 cinemaPosition;
in vec3 cinemaNormal;
uniform vec4 CinemaParams; // ambient, specular strength, exponent, enabled
uniform vec4 CinemaKey;    // RGB irradiance, rim power
uniform vec3 CinemaFill;
uniform vec3 CinemaRim;
uniform vec3 CinemaKeyDir;
uniform vec3 CinemaFillDir;
uniform vec3 CinemaRimDir;

// Same light response for native block_lit and Iris companion meshes.
vec3 cinemaLight(vec3 albedo) {
    if (CinemaParams.w <= 0.0 || dot(cinemaNormal, cinemaNormal) < 1e-12) return vec3(0.0);
    vec3 N = normalize(cinemaNormal);
    vec3 V = normalize(-cinemaPosition);
    float key = max(dot(N, CinemaKeyDir), 0.0);
    float fill = max(dot(N, CinemaFillDir), 0.0);
    vec3 halfDir = V + CinemaKeyDir;
    vec3 H = halfDir * inversesqrt(max(dot(halfDir, halfDir), 1e-8));
    float spec = pow(max(dot(N, H), 0.0), CinemaParams.z) * smoothstep(0.0, 0.25, key);
    float rim = pow(1.0 - clamp(abs(dot(N, V)), 0.0, 1.0), CinemaKey.w);
    rim *= smoothstep(0.0, 0.7, dot(N, CinemaRimDir));
    // Preserve the nose pigment and lettering. Let bright panels catch a broader highlight.
    float metal = smoothstep(0.12, 0.75, min(albedo.r, min(albedo.g, albedo.b)));
    vec3 diffuse = albedo * (CinemaParams.x + CinemaKey.rgb * key * smoothstep(0.0, 0.8, key) + CinemaFill * fill);
    vec3 highlight = CinemaKey.rgb * spec * CinemaParams.y * mix(0.2, 1.0, metal);
    return diffuse + highlight + CinemaRim * rim * (0.6 + 0.4 * albedo);
}

#ifdef HBM_COMPANION
uniform sampler2D Sampler0;
out vec4 fragColor;
void main() {
    vec4 texel = texture(Sampler0, texCoord);
    if (texel.a < 0.1) discard;
    fragColor = vec4(cinemaLight(texel.rgb) * texel.a, 1.0);
}
#else
in vec2 doorDistances;
in vec2 lightmapUV;
in float vertexDistance;
in float vFadeAlpha;
// World normal from the VS - for directional shading (camera-independent).
in vec3 worldNormal;
// Per-instance tint (block_lit_instanced writes InstColor; block_lit writes constant white).
in vec4 vColor;

uniform sampler2D Sampler0;
uniform sampler2D Sampler2;
uniform vec4 FogColor;
uniform float FogStart;
uniform float FogEnd;
// Dither distance fade (nucleusDitherFade, instanced programs only): 1.0 =
// screen-door dissolve instead of alpha blending - no fade-tail sort, no blend
// passes. Not uploaded by the plain block_lit program - stays 0.0.
uniform float uDitherFade;
uniform vec4 uDebugColor;

out vec4 fragColor;

// Interleaved gradient noise (Jimenez): static per-pixel threshold in [0,1).
float fadeDitherThreshold(vec2 fragCoord) {
    return fract(52.9829189 * fract(0.06711056 * fragCoord.x + 0.00583715 * fragCoord.y));
}

void main() {
    if (uDebugColor.a > 0.0) {
        fragColor = uDebugColor;
        return;
    }
    // Both texture() samples sit above the dither discard: fadeDitherThreshold
    // varies per pixel, so that discard is non-uniform across a quad, and
    // implicit-derivative texture() lookups in non-uniform control flow are
    // undefined (GLSL spec). Pure reorder - sampling has no side effects.
    vec4 baseColor = texture(Sampler0, texCoord);
    // Vanilla dynamic lightmap: encodes sky darken, client brightness (gamma),
    // night vision, darkness, and dimension tint - same as block models.
    vec3 lm = texture(Sampler2, lightmapUV).rgb;
    if (min(doorDistances.x, doorDistances.y) < 0.0) discard;

    if (uDitherFade > 0.5 && vFadeAlpha < 1.0 && vFadeAlpha <= fadeDitherThreshold(gl_FragCoord.xy)) {
        discard;
    }
    vec3 lit = baseColor.rgb * lm * vColor.rgb;

    // Vanilla-compliant directional shading: matches block face weights on cardinal
    // axes (UP: 1.0, DOWN: 0.5, N/S: 0.8, E/W: 0.6) and smoothly interpolates
    // over curved geometry without diagonal dark bands or facing inversion.
    vec3 n = vec3(0.0, 1.0, 0.0);
    if (length(worldNormal) > 1e-4) {
        n = normalize(worldNormal);
    }
    vec3 n2 = n * n;
    float yWeight = n.y > 0.0 ? 1.0 : 0.5;
    float diff = n2.x * 0.6 + n2.y * yWeight + n2.z * 0.8;
    lit *= diff;
    if (CinemaParams.w > 0.0) lit += cinemaLight(baseColor.rgb * vColor.rgb) * (1.0 - clamp(lit, 0.0, 1.0));

    // Dither mode: survivors of the bayer discard above draw at FULL alpha -
    // blending is disabled in that mode, so multiplying by vFadeAlpha here
    // would just write fractional alpha into the main FBO (post-processing /
    // screenshots read it) with no visual fade. Blend mode keeps the fade.
    float alpha = (uDitherFade > 0.5) ? baseColor.a : (baseColor.a * vFadeAlpha);
    if (alpha < 0.01) {
        discard;
    }

    // Guard against a zeroed fog state (FogEnd <= FogStart): with the old
    // max(FogEnd - FogStart, 1e-4) clamp that yielded (dist - 0) / 1e-4 = 1,
    // i.e. full FogColor fill = black machines. Mirrors the guard in
    // iris/block_lit_iris.fsh; identical output whenever FogEnd > FogStart.
    float fogFactor = 0.0;
    if (FogEnd > FogStart) {
        fogFactor = clamp((vertexDistance - FogStart) / (FogEnd - FogStart), 0.0, 1.0);
    }
    vec3 colorWithFog = mix(lit, FogColor.rgb, fogFactor);

    fragColor = vec4(colorWithFog, alpha);
}
#endif
