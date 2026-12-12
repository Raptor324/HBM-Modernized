#version 150

in vec3 aPos;
in vec3 aNormal;
in vec2 aUv;
in vec2 aHeatMeta;

uniform mat4 uProj;
uniform mat4 uModelView;

out vec3 vNormal;
out vec2 vUv;
out vec2 vHeatMeta;
out vec3 vViewPos;

void main() {
    vec4 vp = uModelView * vec4(aPos, 1.0);
    gl_Position = uProj * vp;
    vNormal = mat3(uModelView) * aNormal;
    vUv = aUv;
    vHeatMeta = aHeatMeta;
    vViewPos = vp.xyz;
}
