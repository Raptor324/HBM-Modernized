#version 150

in vec3 Position;
in vec3 Normal;
in vec2 UV0;

#ifdef USE_INSTANCING
// int bone_id: reserved for merged mesh / hierarchy documentation (see OLD/render.md).
// Full part pose comes via InstPos/InstRot (CPU); no UBO/SSBO in the VS - Oculus/Iris compatibility.
#ifdef USE_VERTEX_BONE_ID
in int BoneId;
in vec3 InstPos;
// Packed quat: 4 snorm16 halves in 2 record words, read as GL_SHORT normalized
// ([-1,1] floats - no shader decode needed; CPU encoder packSnorm16).
in vec4 InstRot;
in vec3 InstBboxMin;
// xyz = bbox extent; w = per-instance fade (keeps attrib count <= 16 with BoneId).
in vec4 InstBboxSize;
// Corner light, PACKED u8 (normalized 0..1; decode to the 0..240 texel grid by x240):
in vec4 InstLightC01;  // corner0.u, corner0.v, corner1.u, corner1.v
in vec4 InstLightC23;
in vec4 InstLightC45;
in vec4 InstLightC67;
#else
in vec3 InstPos;
// Packed quat: 4 snorm16 halves in 2 record words, read as GL_SHORT normalized.
in vec4 InstRot;
in vec3 InstBboxMin;
in vec3 InstBboxSize;
// Corner light, PACKED u8 (normalized 0..1; decode to the 0..240 texel grid by x240):
in vec4 InstLightC01;  // corner0.u, corner0.v, corner1.u, corner1.v
in vec4 InstLightC23;
in vec4 InstLightC45;
in vec4 InstLightC67;
in float InstFadeAlpha;
#endif
#endif

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform float FadeAlpha;
uniform float MissileExhaust;

// 8-corner trilinear lightmap uniforms (used by the non-instanced path).
// Corner index encoding matches LightSampleCache.getOrSample8:
//   bit 0 -> x, bit 1 -> y, bit 2 -> z; set = max side.
uniform vec3 BboxMin;
uniform vec3 BboxSize;
uniform vec4 LightC01;
uniform vec4 LightC23;
uniform vec4 LightC45;
uniform vec4 LightC67;

out vec2 texCoord;
out vec2 doorDistances;
// Vanilla lightmap UV: sampled from Sampler2 in block_lit.fsh.
out vec2 lightmapUV;
out float vertexDistance;
out vec3 fragNormal;
out vec3 cinemaNormal;
out vec3 cinemaPosition;
uniform vec4 CinemaParams;
// World normal (instance/model rotation without view matrix) for directional shading.
out vec3 worldNormal;
// Per-vertex fade: InstBboxSize.w when instancing (batched flush reads stale uniform otherwise).
out float vFadeAlpha;
// Per-instance tint: THIS program has no such attribute (old VAO layout) - always white.
// The attribute path InstColor@13 lives in block_lit_instanced.vsh; the shared
// block_lit.fsh multiplies by vColor in both cases.
out vec4 vColor;

#ifdef USE_INSTANCING
mat4 quatToMat4(vec4 q) {
    float xx = q.x * q.x;
    float yy = q.y * q.y;
    float zz = q.z * q.z;
    float xy = q.x * q.y;
    float xz = q.x * q.z;
    float yz = q.y * q.z;
    float wx = q.w * q.x;
    float wy = q.w * q.y;
    float wz = q.w * q.z;

    return mat4(
        1.0 - 2.0 * (yy + zz), 2.0 * (xy + wz),       2.0 * (xz - wy),       0.0,
        2.0 * (xy - wz),       1.0 - 2.0 * (xx + zz), 2.0 * (yz + wx),       0.0,
        2.0 * (xz + wy),       2.0 * (yz - wx),       1.0 - 2.0 * (xx + yy), 0.0,
        0.0,                   0.0,                   0.0,                   1.0
    );
}
#endif

// Trilinear blend of corner (block, sky) samples on the 0..240 lightmap grid.
// Raw values are fed into the vanilla dynamic lightmap texture in the fragment
// shader so client brightness, night vision, and dimension curves match blocks.
vec2 trilinearLightUv(vec3 w, vec4 c01, vec4 c23, vec4 c45, vec4 c67) {
    vec2 c0 = c01.xy;
    vec2 c1 = c01.zw;
    vec2 c2 = c23.xy;
    vec2 c3 = c23.zw;
    vec2 c4 = c45.xy;
    vec2 c5 = c45.zw;
    vec2 c6 = c67.xy;
    vec2 c7 = c67.zw;

    vec2 x00 = mix(c0, c1, w.x);
    vec2 x10 = mix(c2, c3, w.x);
    vec2 x01 = mix(c4, c5, w.x);
    vec2 x11 = mix(c6, c7, w.x);
    vec2 y0  = mix(x00, x10, w.y);
    vec2 y1  = mix(x01, x11, w.y);
    return mix(y0, y1, w.z);
}

void main() {
    doorDistances = vec2(1.0);
    mat4 modelView;
    mat4 worldRot = mat4(1.0);
    vec3 bboxMin;
    vec3 bboxSize;
    vec4 lc01;
    vec4 lc23;
    vec4 lc45;
    vec4 lc67;

#ifdef USE_INSTANCING
    mat4 rotMatrix = quatToMat4(InstRot);
    mat4 translation = mat4(1.0);
    translation[3] = vec4(InstPos, 1.0);
    // InstPos/InstRot are WORLD coordinates (FrameViewState): camera movement
    // does not change the records (span diff yields zero upload for a static scene).
    // Camera (R_cam*T(-cam)) comes via ModelViewMat, so viewPos stays view-space;
    // fog/depth are unaffected.
    mat4 instBase = translation * rotMatrix;
    modelView = ModelViewMat * instBase;
    worldRot = rotMatrix;
    bboxMin = InstBboxMin;
    bboxSize = InstBboxSize.xyz;
    // Corner light: packed u8, normalized fetch decodes to the 0..240 texel grid
    // by x240 (byte x 240/255; CPU encoder InstancedStaticPartRenderer.packLightU8).
    lc01 = InstLightC01 * 240.0;
    lc23 = InstLightC23 * 240.0;
    lc45 = InstLightC45 * 240.0;
    lc67 = InstLightC67 * 240.0;

    // Part world normal (no view rotation) - for shading; fragNormal keeps
    // its previous semantics (instance rotation, camera-independent).
    fragNormal = mat3(instBase) * Normal;
#else
    modelView = ModelViewMat;
    bboxMin = BboxMin;
    bboxSize = BboxSize;
    lc01 = LightC01;
    lc23 = LightC23;
    lc45 = LightC45;
    lc67 = LightC67;

    fragNormal = mat3(modelView) * Normal;
#endif

    // World normal: instance rotation only (or identity for the non-instanced path),
    // no view matrix - shading is camera-rotation independent.
    worldNormal = mat3(worldRot) * Normal;

    // Safeguard: when bboxSize has a zero axis the division below would NaN the
    // whole vertex. Clamp to a tiny epsilon per-axis so degenerate meshes still
    // render (with a uniform brightness collapsing all corners to one value).
    vec3 safeSize = max(bboxSize, vec3(1e-4));
    vec3 w = clamp((Position - bboxMin) / safeSize, 0.0, 1.0);

    vec2 uvLm = trilinearLightUv(w, lc01, lc23, lc45, lc67);

    vec4 viewPos = modelView * vec4(Position, 1.0);
    if (CinemaParams.w > 0.0) {
        cinemaPosition = viewPos.xyz;
        cinemaNormal = transpose(inverse(mat3(modelView))) * Normal;
    }
    gl_Position = ProjMat * viewPos;

    texCoord = UV0;
    // Center within the 16x16 lightmap cell like vanilla block UV2 -> texcoord.
    lightmapUV = (uvLm + vec2(8.0)) / 256.0;
    vertexDistance = length(viewPos.xyz);

#ifdef USE_INSTANCING
#ifdef USE_VERTEX_BONE_ID
    vFadeAlpha = InstBboxSize.w;
#else
    // This file's USE_INSTANCING path has no InstBboxSize.w (vec3 attribute);
    // the per-instance fade arrives as its own attribute (see :35).
    vFadeAlpha = InstFadeAlpha;
#endif
#else
    vFadeAlpha = FadeAlpha;
#endif
    vColor = vec4(1.0);
#ifndef USE_INSTANCING
    if (MissileExhaust > 0.5) {
        // Model-space -Y points out of the nozzles, independent of camera and launch orientation.
        float t = 1.0 - smoothstep(0.0, CinemaParams.w > 0.0 ? 3.0 : 10.0, Position.y);
        float facing = clamp(-Normal.y, -1.0, 1.0);
        float bounce = 0.48 * (1.0 + min(facing, 0.0));
        float heat = t * (bounce + 0.52 * max(facing, 0.0));
        if (CinemaParams.w > 0.0) heat *= 0.38;
        lightmapUV.x = max(lightmapUV.x, (8.0 + 240.0 * sqrt(heat)) / 256.0);
        vColor.rgb += vec3(0.65, 0.21, 0.015) * heat;
    }
#endif
}
