#version 330
// panel.vsh provides coordinates in corner radii. One translucent quad per key.
in vec2 local;
flat in vec2 extent;
in vec4 tint;
out vec4 fragColor;
void main() {
    vec2 d = abs(local) - extent + 1.0;
    float sdf = length(max(d, 0.0)) + min(max(d.x, d.y), 0.0) - 1.0;
    float aa = max(max(fwidth(local.x), fwidth(local.y)), 0.0001);
    float mask = 1.0 - smoothstep(-0.55*aa, 0.55*aa, sdf);
    vec2 p = local / extent;
    float rim = smoothstep(-max(aa, 0.20) - 0.45*aa, -0.3*aa, sdf);
    float topLight = clamp(0.54 - 0.34*p.y - 0.12*p.x, 0.0, 1.0);
    float glint = 1.0 - smoothstep(-0.72, -0.28, 0.42*p.x + p.y);
    vec3 pearl = vec3(0.89, 0.93, 1.0);
    vec3 body = mix(tint.rgb, pearl, 0.115*topLight + 0.045*glint);
    vec3 color = mix(body, pearl, rim*(0.17 + 0.56*topLight));
    float opacity = mix(tint.a, min(0.88, tint.a+0.20), rim);
    fragColor = vec4(color, mask*opacity);
}
