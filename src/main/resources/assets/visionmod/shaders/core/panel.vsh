#version 330
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
in vec3 Position;
in vec2 UV0;
in vec4 Color;
out vec2 local;
flat out vec2 extent;
out vec4 tint;
void main() {
    gl_Position=ProjMat*ModelViewMat*vec4(Position,1.0);
    local=UV0;
    extent=abs(UV0);
    tint=Color*ColorModulator;
}
