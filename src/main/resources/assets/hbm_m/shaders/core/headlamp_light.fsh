#version 150

in vec2 vTexCoord;
out vec4 fragColor;

uniform sampler2D uDepthTex0;
uniform sampler2D uSceneColor;
uniform sampler2D uLightBuffer;
uniform int uLightPass; // 0 native, 1 half-resolution irradiance, 2 resolve
uniform mat4      uProj;
uniform mat4      uModelView;
uniform mat4      uModelViewInv;
uniform vec3      uCamPos;
uniform vec2      uResolution;
uniform float     uVanillaFar;

uniform vec4      uLightPos[8];
uniform vec4      uLightDir[8];
uniform vec4      uBouncePos[8];
uniform vec4      uLightStyle[8];
uniform vec4      uBlocker[32]; // center + axis length, roof axes + extents, capsule start + radius
uniform vec3      uBounceColor[8];
uniform int       uLightCount;

uniform mat4 uProjInv;
uniform int uGridSize;
uniform ivec3 uGridOffset;
uniform float uRange;
uniform bool uDetailedShadows;
uniform bool uHandPass;
uniform bool uMobPass;
uniform bool uPackHand;

const int   SHADOW_STEPS  = 8;
const float BOUNCE_RADIUS = 11.0;

float sampleRawDepth(vec2 uv) {
    if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) return 1.0;
    return textureLod(uDepthTex0, uv, 0.0).r;
}

float linearizeVanillaDepth(vec2 uv, float zNdc) {
    if (zNdc >= 0.999999) return 1e9;
    vec4 view = uProjInv * vec4(uv * 2.0 - 1.0, zNdc * 2.0 - 1.0, 1.0);
    return -view.z / max(view.w, 1e-7);
}

// Use the original depth and projection, which include vanilla view bob.
vec3 reconstructWorldPos(vec2 uv, float depth) {
    vec4 view = uProjInv * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    return uCamPos + (uModelViewInv * vec4(view.xyz / max(view.w, 1e-7), 1.0)).xyz;
}

vec3 deriveNormal(vec2 uv, vec3 P, float viewDist) {
    // One-pixel step keeps block edges crisp instead of beveling them
    vec2 off = 1.0 / max(uResolution, vec2(1.0));
    vec2 uvR = uv + vec2(off.x, 0.0);
    vec2 uvL = uv - vec2(off.x, 0.0);
    vec2 uvU = uv + vec2(0.0, off.y);
    vec2 uvD = uv - vec2(0.0, off.y);

    float rawR = sampleRawDepth(uvR);
    float dR = linearizeVanillaDepth(uvR, rawR);
    float rawL = sampleRawDepth(uvL);
    float dL = linearizeVanillaDepth(uvL, rawL);
    float rawU = sampleRawDepth(uvU);
    float dU = linearizeVanillaDepth(uvU, rawU);
    float rawD = sampleRawDepth(uvD);
    float dD = linearizeVanillaDepth(uvD, rawD);

    vec3 dX = (abs(dR - viewDist) < abs(dL - viewDist))
            ? (reconstructWorldPos(uvR, rawR) - P)
            : (P - reconstructWorldPos(uvL, rawL));
    vec3 dY = (abs(dU - viewDist) < abs(dD - viewDist))
            ? (reconstructWorldPos(uvU, rawU) - P)
            : (P - reconstructWorldPos(uvD, rawD));

    vec3 n = cross(dX, dY);
    float lenSq = dot(n, n);
    // |dx x dy|^2 scales with depth^4 and resolution^-4. Test only
    // collinearity, otherwise close walls switch to camera-facing normals.
    float scale = dot(dX, dX) * dot(dY, dY);
    if (lenSq <= scale * 1e-8) return normalize(uCamPos - P);
    return n * inversesqrt(lenSq);
}

vec3 projectToScreen(vec3 wp) {
    vec3 spView = (uModelView * vec4(wp - uCamPos, 1.0)).xyz;
    if (spView.z >= -0.15) {
        vec2 dir2D = normalize(vec2(spView.x, spView.y) + vec2(1e-4, 1e-4));
        return vec3(0.5 + dir2D * 3.5, -1.0);
    }
    vec4 clip = uProj * vec4(spView, 1.0);
    if (clip.w <= 1e-5) {
        vec2 dir2D = normalize(vec2(spView.x, spView.y) + vec2(1e-4, 1e-4));
        return vec3(0.5 + dir2D * 3.5, -1.0);
    }
    vec2 ndc = clip.xy / clip.w;
    return vec3(ndc * 0.5 + 0.5, -spView.z);
}

// Trace visible geometry between the receiver and a remote light. Fade
// contacts near the screen edge and near the emitter to avoid self-shadow.
float contactVisibility(vec3 receiver, vec3 light, float distanceToLight) {
    float obstruction = 0.0;
    int steps = uDetailedShadows ? SHADOW_STEPS * 2 : SHADOW_STEPS;
    for (int i = 1; i <= steps; ++i) {
        float t = float(i) / float(steps + 1);
        vec3 sp = projectToScreen(mix(receiver, light, t));
        vec2 border = min(sp.xy, 1.0 - sp.xy);
        if (sp.z < 0.12 || min(border.x, border.y) <= 0.0) break;
        float gap = sp.z - linearizeVanillaDepth(sp.xy, sampleRawDepth(sp.xy));
        float block = smoothstep(0.035, 0.14, gap) * (1.0 - smoothstep(0.5, 1.5, gap));
        block *= smoothstep(0.0, 0.04, min(border.x, border.y));
        block *= smoothstep(0.12, 0.45, (1.0 - t) * distanceToLight);
        obstruction = max(obstruction, block);
    }
    return 1.0 - 0.76 * obstruction;
}

// Segment from the emitter to the receiver, independent of camera visibility.
bool blockedByPanel(int i, vec3 segment) {
    vec4 center = uBlocker[4 * i];
    if (center.w == 0.0) return false;
    vec4 x = uBlocker[4 * i + 1];
    vec4 z = uBlocker[4 * i + 2];
    vec3 n = cross(z.xyz, x.xyz);
    float height = dot(center.xyz, n);
    float end = dot(segment, n);
    if (abs(end) < 1e-6 || height * end <= 0.0 || abs(end) <= abs(height) + 0.002) return false;
    vec3 hit = segment * (height / end) - center.xyz;
    return abs(dot(hit, x.xyz)) <= x.w && abs(dot(hit, z.xyz)) <= z.w;
}

// Closest points on the light ray and a finite capsule. Both start positions
// are relative to the emitter. Fade thin silhouettes as the penumbra widens.
float capsuleVisibility(int i, vec3 ray, vec3 axis, float dist, float aperture) {
    vec4 shape = uBlocker[4 * i + 3];
    float alignment = dot(axis, ray);
    float along = dot(shape.xyz, ray);
    float s = clamp((alignment * along - dot(axis, shape.xyz)) /
                    max(1.0 - alignment * alignment, 1e-6), 0.0, uBlocker[4 * i].w);
    vec3 closest = shape.xyz + axis * s;
    float t = dot(closest, ray);
    if (t <= 0.0 || t >= dist) return 1.0;
    float gap = length(closest - ray * t);
    float width = max(aperture * (1.0 - t / dist), 0.0001);
    float cover = smoothstep(-width, width, shape.w - gap)
                - smoothstep(-width, width, -shape.w - gap);
    return 1.0 - cover;
}

// Project the reflector and the direct filament independently. Chord
// length approximates radians near the axis and avoids acos at the pole.
vec3 beam(vec3 ray, vec3 axis, float distanceToLamp, vec3 filament, float focusScale) {
    vec3 delta = ray - axis;
    float radial = length(delta);
    float detail = 1.0 - smoothstep(2.0, 10.0, distanceToLamp);
    float radius = radial + detail * (0.035 * delta.y + 0.18 * delta.x * delta.z);
    float r2 = radius * radius * focusScale;
    float focus = exp(-31.0 * r2);
    float bulb = 1.0 - 0.16 * detail * exp(-800.0 * r2);
    float corona = exp(-9.0 * r2) * (1.0 + detail * 0.16 * cos(63.0 * radius));
    float spill = 1.0 - smoothstep(0.58, 0.83, radial);
    float rim = exp(-560.0 * (radial - 0.65) * (radial - 0.65));
    float reflected = 0.82 * focus * bulb + 0.115 * corona;
    vec3 direct = vec3(1.0, 0.82, 0.62) * (0.063 * spill + 0.008 * rim);
    return filament * (reflected + direct);
}

uniform sampler2D uMaterials;
uniform sampler2D uAtlas;

// Mirrors HeadlampMaterials. Coordinates are relative to the camera block.
vec4 recordAt(int address) {
    int width = uGridSize * uGridSize;
    return texelFetch(uMaterials, ivec2(address % width, address / width), 0);
}

int cellAddress(ivec3 cell) {
    if (any(lessThan(cell, ivec3(0))) || any(greaterThanEqual(cell, ivec3(uGridSize)))) return -1;
    cell += uGridOffset;
    cell -= ivec3(greaterThanEqual(cell, ivec3(uGridSize))) * uGridSize;
    return 2 * (cell.x + uGridSize * (cell.y + uGridSize * cell.z));
}

vec3 localPos(vec3 p) {
    return p + float(uGridSize) * 0.5;
}

float opaqueCell(ivec3 cell) {
    int address = cellAddress(cell);
    return address < 0 ? 0.0 : step(0.5, recordAt(address + 1).z);
}

// Approximate the emitter footprint on a crossed voxel face. Only the two
// tangential axes can overlap neighbours. Filter occupancy, never scene RGB.
float faceCoverage(ivec3 cell, float solid, vec3 hit, vec3 axes, vec3 delta,
                   float entry, float exitT, float aperture) {
    float radius = aperture * entry;
    vec3 offset = hit - (vec3(cell) + 0.5);
    vec3 gap = max(0.5 - abs(offset), vec3(0.0));
    float normalSpeed = max(dot(abs(delta), axes), 1e-6);
    vec3 span = radius * radius * (1.0 + delta * delta / (normalSpeed * normalSpeed));
    if (all(greaterThanEqual(gap * gap + axes, min(span, vec3(0.25))))) return solid;
    vec3 extent = min(vec3(0.5), sqrt(span));
    vec3 weight = (1.0 - axes) * (1.0 - smoothstep(-extent, extent, gap));
    if (solid > 0.0) {
        // A ray entering near a corner can still pass deep through the cube.
        // Only the part of the footprint that misses both slices can leak.
        float halfStep = 0.5 * (exitT - entry);
        float midRadius = aperture * (entry + halfStep);
        vec3 midGap = gap - sign(offset) * halfStep * delta;
        weight = min(weight, 1.0 - smoothstep(vec3(-midRadius), vec3(midRadius), midGap));
        if (all(lessThanEqual(weight, vec3(0.0)))) return solid;
    }
    // Swizzling the crossing axis gives the two tangent directions.
    ivec3 a = ivec3(axes.zxy * sign(offset));
    ivec3 b = ivec3(axes.yzx * sign(offset));
    float wa = dot(weight, axes.zxy);
    float wb = dot(weight, axes.yzx);
    if (wa <= 0.0) return mix(solid, opaqueCell(cell + b), wb);
    float row = mix(solid, opaqueCell(cell + a), wa);
    if (wb <= 0.0) return row;
    return mix(row, mix(opaqueCell(cell + b), opaqueCell(cell + a + b), wa), wb);
}

float visibility(vec3 start, vec3 end, float emitterRadius) {
    vec3 origin = localPos(start);
    vec3 delta = end - start;
    ivec3 stepDir = ivec3(sign(delta));
    vec3 stride = 1.0 / max(abs(delta), vec3(1e-7));
    // Distant receivers can still have a blocker inside the camera grid.
    vec3 nearT = mix(origin - float(uGridSize), -origin, greaterThanEqual(delta, vec3(0.0))) * stride;
    float entry = max(0.0, max(nearT.x, max(nearT.y, nearT.z)));
    if (entry >= 1.0) return 1.0;
    vec3 first = origin + entry * delta;
    // On a grid plane choose the cell ahead of the ray, also at t == 0.
    // Snap only the axes that entered the grid to avoid rounding outside.
    vec3 firstCell = mix(floor(first), ceil(first) - 1.0, lessThan(delta, vec3(0.0)));
    vec3 boundary = mix(vec3(0.0), vec3(float(uGridSize - 1)), lessThan(delta, vec3(0.0)));
    ivec3 cell = ivec3(mix(firstCell, boundary, equal(nearT, vec3(entry))));
    vec3 edge = (vec3(cell) + step(vec3(0.0), delta) - origin) * sign(delta) * stride;
    edge = mix(vec3(1e9), edge, notEqual(stepDir, ivec3(0)));
    float blocked = 0.0;
    vec3 axes = step(vec3(entry), nearT);
    for (int i = 0; i < 3 * uGridSize; ++i) {
        int address = cellAddress(cell);
        if (address < 0) break;
        float solid = step(0.5, recordAt(address + 1).z);
        // The cone starts at the receiver and expands towards the source.
        // Overlapping slices of the same blocker must not compound opacity.
        float t = min(edge.x, min(edge.y, edge.z));
        if (uGridSize >= 24 && emitterRadius * entry > 0.0001 && dot(axes, axes) == 1.0)
            solid = faceCoverage(cell, solid, origin + entry * delta, axes, delta, entry, min(t, 1.0), emitterRadius);
        blocked = max(blocked, solid);
        if (blocked >= 1.0) return 0.0;
        if (t >= 1.0) break;
        entry = t;
        axes = step(edge, vec3(t));
        cell += ivec3(axes) * stepDir;
        edge += axes * stride;
    }
    return 1.0 - blocked;
}

vec4 sampleLayer(int pointer, vec2 st, float footprint) {
    vec4 lo = recordAt(pointer);
    vec4 hi = recordAt(pointer + 1);
    vec2 uv = mix(mix(lo.xy, lo.zw, st.x), mix(hi.xy, hi.zw, st.x), st.y);
    return textureGrad(uAtlas, uv, (lo.zw - lo.xy) * footprint, (hi.xy - lo.xy) * footprint);
}

// The final composite carries no material ID for entities or custom meshes.
// Keep their color ratios and bound the amplification of quantization noise.
vec3 modelReflectance(vec3 scene) {
    vec3 rgb = max(scene, vec3(0.0));
    float peak = max(rgb.r, max(rgb.g, rgb.b));
    float spread = peak - min(rgb.r, min(rgb.g, rgb.b));
    float noise = (1.0 - smoothstep(0.008, 0.04, peak))
                * (1.0 - smoothstep(0.003, 0.013, spread));
    rgb = mix(rgb, vec3(dot(rgb, vec3(0.33333333))), noise);
    float gain = 1.0 + 0.65 * (1.0 - clamp(peak, 0.0, 1.0)) / (peak + 0.032);
    return pow(rgb * gain, vec3(2.2));
}

vec3 surfaceReflectance(vec3 p, vec3 n, vec3 scene, float depth) {
    vec3 fallback = modelReflectance(scene);
    vec3 q = localPos(p);
    vec3 axis = abs(n);
    float alignment = max(axis.x, max(axis.y, axis.z));
    if (alignment <= 0.96) return fallback;
    int side = axis.y > 0.96 ? (n.y > 0.0 ? 1 : 0)
             : axis.z > 0.96 ? (n.z > 0.0 ? 3 : 2) : (n.x > 0.0 ? 5 : 4);
    vec3 faceNormal = round(n);
    float plane = dot(q, faceNormal);
    float confidence = smoothstep(0.96, 0.998, alignment)
                     * (1.0 - smoothstep(0.002, 0.006, abs(plane - round(plane))));
    if (confidence <= 0.0) return fallback;
    ivec3 cell = ivec3(floor(q - faceNormal * 0.006));
    int address = cellAddress(cell);
    if (address < 0) return fallback;
    float face = recordAt(address + side / 4)[side % 4];
    // Two records per cell followed by fixed six-record face slots.
    int cells = uGridSize * uGridSize * uGridSize;
    if (!(face >= float(2 * cells) && face <= float(10 * cells - 6))) return fallback;
    int pointer = int(face);
    if (float(pointer) != face || (pointer - 2 * cells) % 6 != 0) return fallback;
    vec3 f = fract(q);
    vec2 st = side < 2 ? f.xz : (side < 4 ? f.xy : f.zy);
    float footprint = 2.0 * depth / max(abs(uProj[1][1]) * uResolution.y, 1.0);
    vec4 tint = recordAt(pointer + 2);
    if (tint.w != 1.0 && tint.w != 2.0) return fallback;
    vec3 texel = sampleLayer(pointer, st, footprint).rgb * tint.rgb;
    if (tint.w > 1.5) {
        vec4 overlay = sampleLayer(pointer + 3, st, footprint);
        texel = mix(texel, overlay.rgb * recordAt(pointer + 5).rgb, overlay.a);
    }
    float radius = float(uGridSize) * 0.5;
    vec3 offset = abs(q - radius - 0.5);
    float extent = max(offset.x, max(offset.y, offset.z));
    confidence *= 1.0 - smoothstep(radius - 4.0, radius - 1.5, extent);
    return mix(fallback, pow(texel, vec3(2.2)), confidence);
}

// Sample centers are the even pixels of the full-size depth texture.
// Reject foreground/background crossings and retrace thin silhouettes.
bool resolveLight(float depth, out vec3 light) {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    ivec2 base = pixel / 2;
    ivec2 last = textureSize(uLightBuffer, 0) - 1;
    vec2 f = vec2(pixel - 2 * base) * 0.5;
    float sum = 0.0;
    light = vec3(0.0);
    for (int y = 0; y <= 1; y++) {
        for (int x = 0; x <= 1; x++) {
            vec4 sampleLight = texelFetch(uLightBuffer, min(base + ivec2(x, y), last), 0);
            vec2 weights = 1.0 - abs(vec2(x, y) - f);
            float w = weights.x * weights.y * (1.0 - smoothstep(0.003, 0.018, abs(sampleLight.a - depth) / max(depth, 0.1)));
            light += sampleLight.rgb * w;
            sum += w;
        }
    }
    light /= max(sum, 0.0001);
    return sum > 0.2;
}

void main() {
    bool prepass = uLightPass == 1;
    vec2 uv = (prepass ? gl_FragCoord.xy * 2.0 - 0.5 : gl_FragCoord.xy) / uResolution;
    if (uLightCount <= 0) discard;


    float d0 = sampleRawDepth(uv);
    vec4 skin = vec4(0.0);
    if (uMobPass) {
        // Only replace the visible base mesh. Retain the original composite
        // for occluders, cutouts, armor and surfaces missing from this pass.
        if (abs(gl_FragCoord.z - d0) > 0.0000006) discard;
        skin = textureLod(uAtlas, vTexCoord, 0.0);
        if (skin.a < 0.99) discard;
    }
    float viewDist = (d0 < 0.999999) ? linearizeVanillaDepth(uv, d0) : 1e9;
    // Vanilla clears depth before the hand pass. Iris draws the hand
    // into the world target with a compressed clip-space Z range.
    bool hand = uHandPass || (uPackHand && viewDist < 0.115);
    if (uHandPass && d0 >= 0.999999) discard;
    bool hasGeometry = d0 < 0.999999 && viewDist <= uVanillaFar && viewDist <= 128.0;
    vec3 P = hasGeometry ? reconstructWorldPos(uv, d0) : vec3(0.0);

    if (hand) {
        // Hand depth uses its own projection. Place it in front of the
        // camera for lighting and keep it out of the terrain UV lookup.
        P = uCamPos + normalize(P - uCamPos) * 0.48;
    }

    vec3 totalIrradiance = vec3(0.0);
    bool resolved = false;
    if (uLightPass == 2 && hasGeometry && !hand)
        resolved = resolveLight(viewDist, totalIrradiance);
    vec3 glareAccum = vec3(0.0);
    bool normalComputed = false;
    vec3 N = vec3(0.0, 1.0, 0.0);

    float aspect = uResolution.x / max(uResolution.y, 1.0);
    int count = min(uLightCount, 8);

    for (int i = 0; i < count; i++) {
        vec3 Lpos = uLightPos[i].xyz;
        float heat = clamp(uLightPos[i].w, 0.0, 1.0);
        if (heat <= 0.005) continue;

        vec3 Ldir = normalize(uLightDir[i].xyz);
        vec4 style = uLightStyle[i];
        float rangeScale = style.x > 0.01 ? style.x : 1.0;
        float focusScale = style.y > 0.01 ? style.y : 1.0;
        float glareScale = style.z > 0.01 ? style.z : 1.0;
        float tintMode = style.w;

        vec3 lampTint;
        if (tintMode > 2.5) {
            lampTint = mix(vec3(0.75, 0.02, 0.01), vec3(1.0, 0.08, 0.05), heat);
        } else if (tintMode > 1.5) {
            lampTint = mix(vec3(1.0, 0.45, 0.12), vec3(1.0, 0.97, 0.86), heat * heat);
        } else if (tintMode > 0.5) {
            lampTint = mix(vec3(1.0, 0.35, 0.05), vec3(1.0, 0.86, 0.48), heat * heat);
        } else {
            lampTint = mix(vec3(1.0, 0.14, 0.012), vec3(1.0, 0.64, 0.30), heat * heat);
        }
        float heatPower = pow(heat, 2.2);
        bool isFirstPersonLamp = uLightDir[i].w > 0.5;
        bool vehicleLight = uLightDir[i].w < -0.5;

        // Warm glass-bulb lens glare for 3rd-person / ArmorStand / other players
        if (!prepass && !isFirstPersonLamp && !hand) {
            vec3 sp = projectToScreen(Lpos);
            if (sp.z > 0.25 && sp.x > -0.25 && sp.x < 1.25 && sp.y > -0.25 && sp.y < 1.25) {
                vec2 spUv = clamp(sp.xy, 0.001, 0.999);
                float sceneD = linearizeVanillaDepth(spUv, sampleRawDepth(spUv));
                if (sp.z < sceneD + 0.18 && !blockedByPanel(i, uCamPos - Lpos)) {
                    vec2 dVec = (uv - sp.xy) * vec2(aspect, 1.0);
                    float dScreen = length(dVec);
                    float facing = clamp(dot(Ldir, normalize(uCamPos - Lpos)), 0.0, 1.0);
                    float invD = 1.0 / max(sp.z * 0.45, 0.8);
                    float radius = dScreen / max(0.002, 0.014 * invD);
                    float lens = exp(-radius * radius) + 0.12 * exp(-radius * 0.48);
                    float axial = pow(facing, 18.0);
                    float vis = 0.04 + 0.36 * facing + 2.6 * axial;
                    float bloom = 0.055 * axial * exp(-radius * 0.17);
                    float unobstructed = smoothstep(-0.18, 0.0, sceneD - sp.z);
                    glareAccum += lampTint * ((lens * vis + bloom) * heatPower * unobstructed * glareScale);
                }
            }
        }

        if (!hasGeometry || resolved) continue;

        // At arm's length the reflector has a finite apparent size.
        // Pull the local emitter towards the eye to keep it on this side
        // of a close wall, then blend continuously into the helmet pose.
        if (isFirstPersonLamp)
            Lpos = mix(uCamPos, Lpos, smoothstep(0.12, 0.65, length(P - uCamPos)));
        vec3 fromLight = P - Lpos;
        float dist = length(fromLight);
        float effRange = uRange * rangeScale;
        if (dist < effRange && !blockedByPanel(i, fromLight)) {
            vec3 ray = fromLight / max(dist, 0.0001);
            vec3 profile = beam(ray, Ldir, dist, lampTint, focusScale);
            float fade = 1.0 - smoothstep(effRange * 0.47, effRange, dist);
            float falloffDist = rangeScale > 1.2 ? dist / max(1.0, rangeScale * 0.72) : dist;
            float power = heatPower * fade / (falloffDist * falloffDist + 0.12);
            if (tintMode > 2.5) {
                power *= 0.28;
            } else if (tintMode > 1.5) {
                power *= 2.8;
            }
            float scatter = 0.14 / (1.0 + falloffDist * falloffDist);
            if (!normalComputed) {
                N = hand ? normalize(uCamPos - P) : deriveNormal(uv, P, viewDist);
                normalComputed = true;
            }
            float cosine = max(0.0, dot(N, -ray));
            vec3 energy = power * (17.0 * profile * cosine + lampTint * scatter * (0.25 + cosine));
            if (energy.r > 0.0) {
                vec3 start = P + N * 0.012;
                // Effective aperture radius in blocks: helmet, lamps, searchlight.
                bool vehicleSpot = uBlocker[4 * i].w > 0.0;
                float aperture = vehicleSpot ? 0.10 : (tintMode < 0.5 ? 0.045 : 0.085);
                float shadow = visibility(start, Lpos, aperture);
                // Do not sample the same thin silhouette again at discrete screen depths.
                if (vehicleSpot && shadow > 0.0)
                    shadow *= capsuleVisibility(i, ray, Ldir, dist, aperture);
                else if (!hand && !isFirstPersonLamp && !vehicleLight && shadow > 0.0 && uGridSize >= 24)
                    shadow *= contactVisibility(start, Lpos, dist);
                totalIrradiance += energy * shadow;
            }
        }

        // 2. Soft warm 1-bounce GI fill near the hit surface
        float bouncePower = uBouncePos[i].w;
        if (!hand && bouncePower > 0.001) {
            vec3 bPos = uBouncePos[i].xyz;
            vec3 toBounce = bPos - P;
            float bDist = length(toBounce);
            if (bDist < BOUNCE_RADIUS) {
                if (!normalComputed) {
                    N = deriveNormal(uv, P, viewDist);
                    normalComputed = true;
                }
                float cosine = max(0.0, dot(N, toBounce / max(bDist, 1e-4)));
                if (cosine > 0.0) {
                    float fade = 1.0 - smoothstep(5.0, BOUNCE_RADIUS, bDist);
                    float indirect = fade * cosine * bouncePower * heatPower / (1.0 + bDist * bDist);
                    totalIrradiance += lampTint * uBounceColor[i] * (indirect * 1.5 * visibility(P + N * 0.012, bPos, 0.25));
                }
            }
        }
    }

    if (prepass) {
        fragColor = vec4(totalIrradiance, hasGeometry ? viewDist : 0.0);
        return;
    }
    if (totalIrradiance.r <= 0.0 && glareAccum.r <= 0.0) discard;
    if (resolved && totalIrradiance.r > 0.0) {
        normalComputed = true;
        if (!uMobPass) N = deriveNormal(uv, P, viewDist);
    }
    vec4 scene = texelFetch(uSceneColor, ivec2(gl_FragCoord.xy), 0);
    fragColor = scene;
    vec3 lit = scene.rgb;
    if (normalComputed && totalIrradiance.r > 0.0) {
        vec3 diffuse;
        if (uMobPass) diffuse = pow(skin.rgb, vec3(2.2));
        else if (hand) diffuse = modelReflectance(scene.rgb);
        else diffuse = surfaceReflectance(P, N, scene.rgb, viewDist);
        vec3 ambient = pow(max(scene.rgb, vec3(0.0)), vec3(2.2));
        // Roll off reflected radiance per channel, preserving the original
        // scene. Only bright materials near the filament approach white.
        vec3 reflected = diffuse * totalIrradiance;
        vec3 mapped = reflected / (1.0 + reflected);
        vec3 radiance = ambient + mapped * max(1.0 - ambient, vec3(0.0));
        lit = pow(radiance, vec3(1.0 / 2.2));
    }
    // Only the visible bulb emits light independently of the surface.
    fragColor.rgb = lit + max(vec3(1.0) - lit, vec3(0.0)) * (glareAccum / (1.0 + glareAccum));
}
