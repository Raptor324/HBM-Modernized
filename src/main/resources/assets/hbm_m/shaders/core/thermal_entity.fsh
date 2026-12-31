#version 150

uniform sampler2D uTex;
uniform int uHasTex;

in vec3 vNormal;
in vec2 vUv;
in vec2 vHeatMeta;
in vec3 vViewPos;

out vec4 fragColor;

void main() {
    if (uHasTex != 0) {
        float texAlpha = texture(uTex, vUv).a;
        if (texAlpha < 0.15) {
            discard;
        }
    }

    float baseHeat = vHeatMeta.x;
    float relY = clamp(vHeatMeta.y, 0.0, 1.0);

    // Anatomical thermal distribution: hotter torso/chest and face, slightly cooler extremities (boots/feet and hair top)
    float lowerLimb = smoothstep(0.0, 0.28, relY);
    float headCore  = smoothstep(0.65, 0.86, relY) * (1.0 - 0.22 * smoothstep(0.91, 1.0, relY));
    float bodyGrad  = mix(0.78, 1.00, lowerLimb) + 0.10 * headCore;

    float nLen = length(vNormal);
    vec3 N = nLen > 1e-4 ? vNormal / nLen : vec3(0.0, 1.0, 0.0);
    float vLen = length(vViewPos);
    vec3 V = vLen > 1e-4 ? -vViewPos / vLen : vec3(0.0, 0.0, 1.0);

    // 3D cylindrical thermal falloff: surfaces facing the bolometer read hotter than grazing edges
    float facing = clamp(abs(dot(N, V)), 0.0, 1.0);
    float rim = mix(0.74, 1.05, pow(facing, 0.65));

    float finalHeat = clamp(baseHeat * bodyGrad * rim, 0.25, 1.45);
    float linearViewDist = max(0.05, -vViewPos.z);

    // R = entity heat, G = linear view-space depth (blocks), B = 3D facing factor, A = presence mask
    fragColor = vec4(finalHeat, linearViewDist, facing, 1.0);
}
