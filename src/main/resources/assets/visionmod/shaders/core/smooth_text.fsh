#version 330
uniform sampler2D Sampler0;
in vec4 ink;
in vec2 uv;
out vec4 fragColor;
void main() {
    // Reconstruct the glyph mask, adapting the footprint to GUI scale and distance.
    // Only alpha receives the coverage, keeping thin strokes from darkening twice.
    ivec2 atlas=textureSize(Sampler0,0);
    vec2 p=uv*vec2(atlas);
    ivec2 centre=ivec2(floor(p));
    vec2 span=clamp(fwidth(p)*0.83,vec2(1.0),vec2(1.5));
    float sum=0.0, weights=0.0;
    for(int y=-1;y<=1;y++) for(int x=-1;x<=1;x++){
        ivec2 q=centre+ivec2(x,y);
        vec2 w=max(span-abs(vec2(q)+0.5-p),vec2(0.0));
        float k=w.x*w.y;
        // Beyond the atlas edge the gutter is transparent. The default repeat
        // sampler would blend strokes from the opposite side into this glyph.
        if(all(greaterThanEqual(q,ivec2(0))) && all(lessThan(q,atlas)))
            sum+=k*texelFetch(Sampler0,q,0).r;
        weights+=k;
    }
    float alpha=ink.a*min(1.0,1.08*sum/weights);
    if(alpha<0.01) discard;
    fragColor=vec4(ink.rgb,alpha);
}
