#version 150

// 3-mode Dual Kawase HDR bloom filter for the offscreen nuclear mushroom cloud (GL 3.2 Core).
// uMode == 0: extract HDR excess (> 1.0, soft knee) + 5-tap Dual Kawase downsample
// uMode == 1: 5-tap Dual Kawase downsample
// uMode == 2: 8-tap Dual Kawase tent upsample

in vec2 vTexCoord;
out vec4 fragColor;

uniform sampler2D uInputTex;
uniform vec2      uTexelSize; // 1.0 / inputTextureResolution
uniform int       uMode;

vec3 extractExcess(vec4 sampleCol) {
    // Cloud color is premultiplied linear HDR: base smoke sits in [0..a],
    // glowing core & additive flash exceed max(a, 1.0) -> extract only > 1.0 HDR energy.
    vec3 base = min(sampleCol.rgb, vec3(clamp(sampleCol.a, 0.0, 1.0)));
    vec3 excess = max(sampleCol.rgb - base, vec3(0.0));
    float luma = max(excess.r, max(excess.g, excess.b));
    float knee = smoothstep(0.15, 0.75, luma);
    return min(excess * knee, vec3(12.0));
}

vec3 sampleSrc(vec2 uv) {
    vec4 s = textureLod(uInputTex, clamp(uv, 0.0, 1.0), 0.0);
    return (uMode == 0) ? extractExcess(s) : s.rgb;
}

void main() {
    if (uMode < 2) {
        // 5-tap Dual Kawase downsample (offset = 1.0 * srcTexel so corners span a 4x4 footprint)
        vec2 hp = uTexelSize;
        vec3 sum = sampleSrc(vTexCoord) * 4.0;
        sum += sampleSrc(vTexCoord - hp);
        sum += sampleSrc(vTexCoord + hp);
        sum += sampleSrc(vTexCoord + vec2(hp.x, -hp.y));
        sum += sampleSrc(vTexCoord + vec2(-hp.x, hp.y));
        fragColor = vec4(sum * 0.125, 1.0);
    } else {
        // 8-tap Dual Kawase upsample (half-texel base offset avoids diamond ringing on sparks)
        vec2 o = uTexelSize * 0.5;
        vec3 sum = vec3(0.0);
        sum += sampleSrc(vTexCoord + vec2(-o.x * 2.0, 0.0));
        sum += sampleSrc(vTexCoord + vec2(-o.x,  o.y)) * 2.0;
        sum += sampleSrc(vTexCoord + vec2( 0.0,  o.y * 2.0));
        sum += sampleSrc(vTexCoord + vec2( o.x,  o.y)) * 2.0;
        sum += sampleSrc(vTexCoord + vec2( o.x * 2.0, 0.0));
        sum += sampleSrc(vTexCoord + vec2( o.x, -o.y)) * 2.0;
        sum += sampleSrc(vTexCoord + vec2( 0.0, -o.y * 2.0));
        sum += sampleSrc(vTexCoord + vec2(-o.x, -o.y)) * 2.0;
        fragColor = vec4(sum / 12.0, 1.0);
    }
}
