#version 330 core

in vec2 texCoord;
in vec2 lightmapUV;
in vec4 vColor;
in float vHeatWeight;

uniform sampler2D Sampler0;
uniform sampler2D Sampler2;
uniform vec4 uHeatColor;

out vec4 fragColor;

void main() {
    vec4 baseColor = texture(Sampler0, texCoord);
    // Vanilla dynamic lightmap (same texture the block_lit path uses): encodes
    // sky darken, client brightness (gamma), night vision and dimension tint.
    vec3 lm = texture(Sampler2, lightmapUV).rgb;

    vec4 c = baseColor * vColor;
    float alpha = c.a;
    if (alpha < 0.01) {
        discard;
    }
    vec3 lit = c.rgb * lm;
    if (vHeatWeight > 0.001) {
        vec3 hot = baseColor.rgb * uHeatColor.rgb;
        lit = mix(lit, hot, vHeatWeight);
    }
    fragColor = vec4(lit, alpha);
}
