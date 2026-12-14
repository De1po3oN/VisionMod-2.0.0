#version 330
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
in vec3 Position;
in vec4 Color;
in vec2 UV0;
out vec4 ink;
out vec2 uv;
void main() {
    gl_Position=ProjMat*ModelViewMat*vec4(Position,1.0);
    ink=Color*ColorModulator;
    uv=UV0;
}
