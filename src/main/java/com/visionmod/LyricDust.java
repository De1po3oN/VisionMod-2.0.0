package com.visionmod;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.joml.Matrix4fc;

/** Split the font's textured quads, keeping each fragment's original glyph UVs. */
final class LyricDust implements VertexConsumer, MultiBufferSource {
    private final MultiBufferSource batch;
    private final Matrix4fc transform;
    private final float progress;
    private final float[][] data=new float[5][4];
    private VertexConsumer target;
    private int index,color;
    private final java.util.Random noise=new java.util.Random(117);
    LyricDust(MultiBufferSource batch, Matrix4fc transform,float progress){
        this.batch=batch;this.transform=transform;this.progress=progress;
    }
    public VertexConsumer getBuffer(RenderType type){target=batch.getBuffer(type);return this;}
    public VertexConsumer addVertex(float x,float y,float z){
        data[0][index]=x;data[1][index]=y;data[2][index]=z;return this;
    }
    public VertexConsumer setColor(int rgb){color=rgb;return this;}
    public VertexConsumer setColor(int r,int g,int b,int a){return setColor(a<<24|r<<16|g<<8|b);}
    public VertexConsumer setUv(float u,float v){data[3][index]=u;data[4][index]=v;return this;}
    public VertexConsumer setNormal(float x,float y,float z){return this;}
    public VertexConsumer setLineWidth(float width){return this;}
    public VertexConsumer setUv1(int u,int v){return this;}
    public VertexConsumer setUv2(int u,int v){
        // BakedSheetGlyph finishes each text vertex with the packed light.
        if(++index==4){index=0;split();}
        return this;
    }
    private float sample(int i,float s,float t){
        float[] q=data[i];
        return q[0]+s*(q[1]-q[0])+t*(q[3]-q[0]);
    }
    private void split(){
        for(int i=0;i<4;i++)for(int j=0;j<3;j++){
            float s=(i+.5f)/4,t=(j+.5f)/3;
            float age=EffectMath.unit((progress-.22f*noise.nextFloat())/.78f);
            float dx=(noise.nextFloat()*23-6)*age,dy=-(4+noise.nextFloat()*19)*age+7*age*age;
            float dz=(noise.nextFloat()-.5f)*14*age;
            int rgb=VisionGeometry.withAlpha(color,Math.round((color>>>24)*(1-age*age)));
            if((rgb>>>24)<5)continue;
            for(int k=0;k<4;k++){
                float a=(k==1||k==2?.125f:-.125f), b=(k>=2?1f:-1f)/6;
                float px=s+a*(1-age),py=t+b*(1-age);
                target.addVertex(transform,sample(0,px,py)+dx,sample(1,px,py)+dy,sample(2,px,py)+dz)
                    .setColor(rgb).setUv(sample(3,s+a,t+b),sample(4,s+a,t+b)).setLight(VisionGeometry.FULL_BRIGHT);
            }
        }
    }
}
