#version 150

// Separable 7-tap depth-aware bilateral blur for half-resolution nuclear shadow (R)
// and volumetric godrays (G). Linear depth is carried in B (-1.0 = sky), avoiding
// any extra depth-buffer fetches or matrix re-linearization during filtering.

in vec2 vTexCoord;
out vec4 fragColor;

uniform sampler2D uInputTex;
uniform vec2      uDirection; // (1.0 / halfW, 0.0) for H-pass, (0.0, 1.0 / halfH) for V-pass

const float WEIGHTS[4] = float[4](0.227027, 0.1945946, 0.1216216, 0.054054);

void main() {
    vec4 center = textureLod(uInputTex, vTexCoord, 0.0);
    float centerDepth = center.b;
    bool centerSky = (centerDepth < 0.0);

    vec2 accum = center.rg * WEIGHTS[0];
    float weightSum = WEIGHTS[0];

    for (int i = 1; i <= 3; i++) {
        vec2 offset = uDirection * float(i);
        float spatialW = WEIGHTS[i];

        for (int s = -1; s <= 1; s += 2) {
            vec2 tapUv = clamp(vTexCoord + offset * float(s), 0.001, 0.999);
            vec4 tap = textureLod(uInputTex, tapUv, 0.0);
            float tapDepth = tap.b;
            bool tapSky = (tapDepth < 0.0);

            float depthW;
            if (centerSky && tapSky) {
                depthW = 1.0;
            } else if (centerSky != tapSky) {
                depthW = 0.0;
            } else {
                float relDiff = abs(tapDepth - centerDepth) / max(min(tapDepth, centerDepth), 1.0);
                depthW = exp(-relDiff * 10.0);
            }

            float w = spatialW * depthW;
            accum += tap.rg * w;
            weightSum += w;
        }
    }

    vec2 filtered = (weightSum > 1e-4) ? (accum / weightSum) : center.rg;
    fragColor = vec4(filtered.x, filtered.y, centerDepth, 1.0);
}
