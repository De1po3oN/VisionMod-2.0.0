package com.visionmod;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** Consistent HUD surfaces. Fixed rectangle counts, no framebuffer effects. */
public final class VisionHudTheme {
    static final int TEXT=0xF5DEE4EF, SUBTLE=0xF1BCC6D6, MINT=0xF4A8D8C6, ROSE=0xF8E7A8AD;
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
        if(w<=0 || h<=0)return;
        // A single, softly lit pane. Keep the saved HUD opacity and theme hues.
        int r=Math.min(6,Math.min(w,h)/3);
        int tint=VisionGeometry.blendRgb(0xFF080F1D,accent,.052f);
        g.blit(VisionPipelines.KEY_GLASS,VisionGuiTheme.MARK,x,y,-w*.5f,-h*.5f,w,h,r,r,
            VisionGeometry.withAlpha(tint,VisionAppearance.opacity*85/100));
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
