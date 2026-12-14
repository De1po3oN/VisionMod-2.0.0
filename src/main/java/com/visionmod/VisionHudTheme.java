package com.visionmod;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** Consistent HUD surfaces. Fixed rectangle counts, no framebuffer effects. */
public final class VisionHudTheme {
    private VisionHudTheme(){}
    public static void round(GuiGraphics g,int x,int y,int w,int h,int radius,int color){
        VisionGuiTheme.round(g,x,y,w,h,radius,color);
    }
    public static void panel(GuiGraphics g,int x,int y,int w,int h,int accent){
        round(g,x-1,y,w+2,h+2,6,0x38040710);
        round(g,x,y,w,h,5,VisionGeometry.withAlpha(0xFF121828,VisionAppearance.opacity));
        g.fill(x+7,y,x+w-7,y+1,VisionGeometry.withAlpha(accent,100));
        g.fill(x+1,y+7,x+2,y+h-7,VisionGeometry.withAlpha(accent,130));
    }
    public static void text(GuiGraphics g,Font font,String text,int x,int y,int width,int color){
        VisionFonts.fit(g,font,text,x,y,width,color);
    }
    public static void meter(GuiGraphics g,int x,int y,int w,int h,float value,int color){
        round(g,x,y,w,h,2,0xFF30364A);
        int amount=Math.round(w*EffectMath.unit(value));
        if(amount>0)round(g,x,y,amount,h,2,color);
        if(amount>3)g.fill(x+2,y,x+amount-1,y+1,VisionGeometry.withAlpha(0xFFFFFFFF,60));
    }
    public static void ring(GuiGraphics g,int x,int y,int radius,float progress,int color){
        int steps=32,active=Math.round(steps*EffectMath.unit(progress));
        for(int i=0;i<steps;i++){
            double angle=-Math.PI/2+i*Math.PI*2/steps;
            int xx=x+(int)Math.round(Math.cos(angle)*radius),yy=y+(int)Math.round(Math.sin(angle)*radius);
            g.fill(xx,yy,xx+2,yy+2,i<active?color:0xFF41465C);
        }
    }
}
