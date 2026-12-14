#version 330
in vec2 local;
flat in vec2 extent;
in vec4 tint;
out vec4 fragColor;
void main() {
    vec2 corner=abs(local)-extent+1.0;
    float distanceToEdge=length(max(corner,0.0))+min(max(corner.x,corner.y),0.0)-1.0;
    float pixel=max(fwidth(local.x),fwidth(local.y));
    float coverage=clamp(0.5-distanceToEdge/max(pixel,0.00001),0.0,1.0);
    fragColor=vec4(tint.rgb,tint.a*coverage);
}
