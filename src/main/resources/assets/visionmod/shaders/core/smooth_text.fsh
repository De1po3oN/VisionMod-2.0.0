#version 330
uniform sampler2D Sampler0;
in vec4 ink;
in vec2 uv;
out vec4 fragColor;
void main() {
    // Reconstruct the glyph mask, adapting the footprint to GUI scale and distance.
    // Only alpha receives the coverage, keeping thin strokes from darkening twice.
    vec2 pixel=1.0/vec2(textureSize(Sampler0,0));
    vec2 p=uv/pixel;
    vec2 centre=floor(p)+0.5;
    vec2 span=clamp(fwidth(p)*0.83,vec2(1.0),vec2(1.5));
    float sum=0.0, weights=0.0;
    for(int y=-1;y<=1;y++) for(int x=-1;x<=1;x++){
        vec2 q=centre+vec2(x,y);
        vec2 w=max(span-abs(q-p),vec2(0.0));
        float k=w.x*w.y;
        sum+=k*texture(Sampler0,q*pixel).r;
        weights+=k;
    }
    float alpha=ink.a*min(1.0,1.08*sum/weights);
    if(alpha<0.01) discard;
    fragColor=vec4(ink.rgb,alpha);
}
