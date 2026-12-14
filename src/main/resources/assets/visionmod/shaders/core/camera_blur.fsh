#version 330
uniform sampler2D Scene;
layout(std140) uniform Shutter {
    vec4 rotation;
    vec4 optics;
};
in vec2 texCoord;
out vec4 fragColor;
void main() {
    // Project the view ray into the previous camera. Each pixel has its own
    // motion vector, including at high pitch, while the samples stay in-frame.
    vec3 ray=vec3((texCoord*2.0-1.0)*optics.xy,-1.0);
    vec3 t=2.0*cross(rotation.xyz,ray);
    vec3 oldRay=ray+rotation.w*t+cross(rotation.xyz,t);
    vec2 oldUV=0.5+0.5*oldRay.xy/(max(-oldRay.z,0.05)*optics.xy);
    vec2 span=(oldUV-texCoord)*optics.z;
    float px=length(span*vec2(textureSize(Scene,0)));
    span*=min(1.0,optics.w/max(px,0.001));
    vec4 sum=texture(Scene,texCoord)*5.0;
    for(int i=1;i<=4;i++){
        vec2 stepUV=span*(float(i)*0.125);
        sum+=(texture(Scene,texCoord-stepUV)+texture(Scene,texCoord+stepUV))*float(5-i);
    }
    fragColor=sum/25.0;
}
