#version 330
#extension GL_ARB_separate_shader_objects : require

// [26.x] Nucleus-Instancing: ein Bauteil-Mesh liegt dauerhaft auf der GPU, je Maschine kommt nur eine
// Instanz (Pose, Licht, Farbe) dazu. Gleiche Uniforms wie core/block (cutout_moving_block), damit Nebel,
// Lightmap und Kamera exakt wie beim bisherigen Vanilla-Pfad aussehen. Laeuft auf OpenGL und Vulkan.

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:sample_lightmap.glsl>

// Bindung 0: Mesh im Modellraum (DefaultVertexFormat.BLOCK). Color traegt die Flaechen-Schattierung,
// UV2 die Eigenleuchtkraft des Quads (lightEmission, schon als Lightmap-Koordinate).
layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV2;

// Bindung 1, je Instanz: Spalten der Pose-Matrix (kamerarelativ), Licht, Farbe (halbiert, bis 2.0).
layout(location = 4) in vec3 IModel0;
layout(location = 5) in vec3 IModel1;
layout(location = 6) in vec3 IModel2;
layout(location = 7) in vec3 IModel3;
layout(location = 8) in ivec2 ILight;
layout(location = 9) in vec4 ITint;

uniform sampler2D Sampler2;

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
layout(location = 2) out vec4 vertexColor;
layout(location = 3) out vec2 texCoord0;
// Entfernungsblende; wirkt erst nach dem Alpha-Test, damit Teile in der Blende keine Loecher bekommen.
layout(location = 4) out float fadeAlpha;

void main() {
    vec3 pos = IModel0 * Position.x + IModel1 * Position.y + IModel2 * Position.z + IModel3 + ModelOffset;
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);

    sphericalVertexDistance = fog_spherical_distance(pos);
    cylindricalVertexDistance = fog_cylindrical_distance(pos);

    vec4 tint = vec4(ITint.rgb * 2.0, 1.0);
    vertexColor = Color * tint * sample_lightmap(Sampler2, max(ILight, UV2));
    texCoord0 = UV0;
    fadeAlpha = ITint.a;
}
