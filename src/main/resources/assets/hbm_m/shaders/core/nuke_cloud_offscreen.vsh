#version 150

// Offscreen HDR mushroom cloud & detonation flash vertex shader.
// Uses the exact frame projection/modelview (matching uDepthTex0 and DH/Voxy depth)
// while disabling far-plane clipping in clip space so distant clouds need no extProj.

in vec3 aPos;
in vec2 aUv;
in vec4 aColor;
in vec3 aMeta; // x = puffRadius (world blocks), y = puffHeat [0..1], z = mode (0=smoke, 1=flash, 2=cond/shock)

uniform mat4 uProj;
uniform mat4 uModelView;
uniform int  uClipZeroToOne;

out vec2 vUv;
out vec4 vColor;
out vec3 vMeta;
out vec3 vRelPos;

void main() {
    vRelPos = aPos;
    vUv = aUv;
    vColor = aColor;
    vMeta = aMeta;

    vec4 clip = uProj * (uModelView * vec4(aPos, 1.0));
    // Preserve exact near-plane clipping (z < -w or w <= 0), disable only far-plane clipping.
    if (clip.w > 0.0 && clip.z > clip.w) {
        clip.z = clip.w * 0.9999;
    }
    // Under GL_ZERO_TO_ONE clip control (MC 26.3 vanilla), remap [-w, +w] linearly to [0, +w]
    // so near-plane clipping stays exact at clip.z == 0 while hardware depth test is disabled.
    if (uClipZeroToOne != 0) {
        clip.z = 0.5 * (clip.z + clip.w);
    }
    gl_Position = clip;
}
