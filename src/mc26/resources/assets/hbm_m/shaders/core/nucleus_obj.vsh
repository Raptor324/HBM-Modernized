#version 330
#extension GL_ARB_separate_shader_objects : require

// [26.x] Instanzierte OBJ-Bauteile von Mobs, Raketen usw. Rechnet wie core/entity, nur kommen Pose, Licht, Overlay und
// Farbe je Instanz statt je Ecke. Laeuft auf OpenGL und Vulkan.

#include <minecraft:light.glsl>
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:sample_lightmap.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec2 UV0;
layout(location = 2) in vec4 Normal;

layout(location = 3) in vec3 IModel0;
layout(location = 4) in vec3 IModel1;
layout(location = 5) in vec3 IModel2;
layout(location = 6) in vec3 IModel3;
layout(location = 7) in ivec2 ILight;
layout(location = 8) in ivec2 IOverlay;
layout(location = 9) in vec4 IColor;

uniform sampler2D Sampler1;
uniform sampler2D Sampler2;

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
#ifdef PER_FACE_LIGHTING
layout(location = 2) out vec4 vertexPerFaceColorBack;
layout(location = 3) out vec4 vertexPerFaceColorFront;
#else
layout(location = 2) out vec4 vertexColor;
#endif
layout(location = 4) out vec4 lightMapColor;
layout(location = 5) out vec4 overlayColor;
layout(location = 6) out vec2 texCoord0;

// Beschichtungen liegen genau auf dem deckenden Modell: die Tiefe muss in beiden Pipelines gleich herauskommen.
invariant gl_Position;

void main() {
    vec3 pos = IModel0 * Position.x + IModel1 * Position.y + IModel2 * Position.z + IModel3;
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);

    sphericalVertexDistance = fog_spherical_distance(pos);
    cylindricalVertexDistance = fog_cylindrical_distance(pos);

    // Normalen mit der Kofaktor-Matrix (= inverse Transponierte bis auf die Laenge), stimmt auch bei Streckung.
    vec3 c0 = cross(IModel1, IModel2);
    vec3 n = c0 * Normal.x + cross(IModel2, IModel0) * Normal.y + cross(IModel0, IModel1) * Normal.z;
    n *= (dot(IModel0, c0) < 0.0 ? -1.0 : 1.0) / max(length(n), 1.0e-12);

#ifdef PER_FACE_LIGHTING
    vec2 light = minecraft_compute_light(Light0_Direction, Light1_Direction, n);
    vertexPerFaceColorBack = minecraft_mix_light_separate(-light, IColor);
    vertexPerFaceColorFront = minecraft_mix_light_separate(light, IColor);
#else
    vertexColor = minecraft_mix_light(Light0_Direction, Light1_Direction, n, IColor);
#endif
    lightMapColor = sample_lightmap(Sampler2, ILight);
    overlayColor = texelFetch(Sampler1, IOverlay, 0);
    texCoord0 = UV0;
}
