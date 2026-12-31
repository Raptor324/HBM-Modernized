#version 150
in vec3 Position;
in vec2 UV0;
in vec3 Normal;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
out vec2 texCoord;
out vec3 cinemaPosition;
out vec3 cinemaNormal;

void main() {
    vec4 view = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * view;
    cinemaPosition = view.xyz;
    cinemaNormal = transpose(inverse(mat3(ModelViewMat))) * Normal;
    texCoord = UV0;
}
