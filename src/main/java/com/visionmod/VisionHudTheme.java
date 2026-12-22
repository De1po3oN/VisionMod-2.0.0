package com.visionmod;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** Consistent HUD surfaces. Fixed rectangle counts, no framebuffer effects. */
public final class VisionHudTheme {
    static final int TEXT=0xF5D7DCE7, SUBTLE=0xEDADB5C6, MINT=0xF099C7B5, ROSE=0xF4DA969F;
    private VisionHudTheme(){}
    static int soften(int color){
        return VisionGeometry.blendRgb(color,0xFF81899A,.34f);
    }
    // A short soft shadow preserves small unboxed labels on both sky and ground.
    static void floating(GuiGraphics g,Font font,String value,int x,int y,int color){
        int alpha=color>>>24;
        if(alpha<5)return;
        VisionFonts.draw(g,font,value,x,y+1,VisionGeometry.withAlpha(0xFF090F1B,alpha*2/3));
        VisionFonts.draw(g,font,value,x,y,color);
    }
    static void glassKey(GuiGraphics g,int x,int y,int w,int h,boolean down){
        int tint=down ? VisionGeometry.blendRgb(0xFF515C77,VisionMenuTheme.CYAN,.48f) : 0xFF0B1321;
        int opacity=VisionAppearance.opacity*(down?93:64)/100;
        g.blit(VisionPipelines.KEY_GLASS,VisionGuiTheme.MARK,x,y,-w*.5f,-h*.5f,w,h,4,4,
            VisionGeometry.withAlpha(tint,opacity));
    }
    public static void round(GuiGraphics g,int x,int y,int w,int h,int radius,int color){
        VisionGuiTheme.round(g,x,y,w,h,radius,color);
    }
    public static void panel(GuiGraphics g,int x,int y,int w,int h,int accent){
        round(g,x-1,y,w+2,h+2,6,0x1C040710);
        round(g,x,y,w,h,5,VisionGeometry.withAlpha(0xFF101621,VisionAppearance.opacity));
        g.fill(x+7,y,x+w-7,y+1,VisionGeometry.withAlpha(soften(accent),48));
        g.fill(x+1,y+7,x+2,y+h-7,VisionGeometry.withAlpha(soften(accent),82));
    }
    public static void text(GuiGraphics g,Font font,String text,int x,int y,int width,int color){
        VisionFonts.fit(g,font,text,x,y,width,color);
    }
    public static void meter(GuiGraphics g,int x,int y,int w,int h,float value,int color){
        round(g,x,y,w,h,2,0x96303A4B);
        int amount=Math.round(w*EffectMath.unit(value));
        if(amount>0)round(g,x,y,amount,h,2,VisionGeometry.withAlpha(soften(color),212));
        if(amount>3&&h>2)g.fill(x+2,y,x+amount-1,y+1,0x19FFFFFF);
    }
    public static void ring(GuiGraphics g,int x,int y,int radius,float progress,int color){
        int steps=32,active=Math.round(steps*EffectMath.unit(progress));
        for(int i=0;i<steps;i++){
            double angle=-Math.PI/2+i*Math.PI*2/steps;
            int xx=x+(int)Math.round(Math.cos(angle)*radius),yy=y+(int)Math.round(Math.sin(angle)*radius);
            g.fill(xx,yy,xx+2,yy+2,i<active?soften(color):0xAA41465C);
        }
    }
}
