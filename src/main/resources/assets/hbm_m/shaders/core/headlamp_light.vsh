#version 150

in vec3 Position;
in vec2 UV0;
uniform bool uMobPass;
uniform mat4 uProj;
uniform mat4 uMobView;
out vec2 vTexCoord;

void main() {
    vec4 pos = vec4(Position, 1.0);
    gl_Position = uMobPass ? uProj * uMobView * pos : pos;
    vTexCoord = uMobPass ? UV0 : Position.xy * 0.5 + 0.5;
}
