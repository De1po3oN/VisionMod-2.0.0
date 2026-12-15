package com.visionmod;

import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.client.gui.GuiGraphics;

/** Mod menu surfaces and original vector icons; separate from the in-game HUD. */
public final class VisionGuiTheme {
    public static final int BACK=0xFF0E101B, RAIL=0xFF141524, CARD=0xFF1A1D30,
        HOVER=0xFF292C46, BORDER=0xFF30334C, WHITE=0xFFF0F3FA,
        MUTED=0xFFAFB3CF, FAINT=0xFF8389AB;
    public static final int SEARCH=7, SETTINGS=8, LEFT=9, PALETTE=10, POWER=11, LOGO=12, KEY=13, CLOSE=14;
    private VisionGuiTheme() { }
    public static int accent(){return VisionMenuTheme.CYAN;}
    public static int tint(int background,float amount){return VisionGeometry.blendRgb(background,accent(),amount);}

    // UVs encode offsets from the centre in units of the corner radius.
    // GuiGraphics handles transforms, clipping and ordering with a single quad.
    public static void round(GuiGraphics g,int x,int y,int w,int h,int radius,int color){
        if(w<=0||h<=0)return;
        int r=Math.clamp(radius,0,Math.min(w/2,h/2));
        if(r==0){g.fill(x,y,x+w,y+h,color);return;}
        g.blit(VisionPipelines.PANEL,MARK,x,y,-w*.5f,-h*.5f,w,h,r,r,color);
    }
    public static void frame(GuiGraphics g,int x,int y,int w,int h){
        round(g,x-8,y+1,w+16,h+18,17,0x1702050B);
        round(g,x-4,y+2,w+8,h+8,13,0x3A02050B);
        round(g,x-1,y-1,w+2,h+2,11,BORDER);
        round(g,x,y,w,h,10,BACK);
    }
    public static void backdrop(GuiGraphics g,int width,int height){
        g.fillGradient(0,0,width,height,0x94060919,0xCA070812);
    }
    public static void branding(GuiGraphics g,Font font,int x,int y,int w,int h){
        String label="ТГК: "+VisionMenuTheme.TELEGRAM+"  ·  Сервер: "+VisionMenuTheme.SERVER;
        g.pose().pushMatrix();g.pose().translate(x+w/2f,y+h-8);g.pose().scale(.75f,.75f);
        VisionFonts.centered(g,font,label,0,0,MUTED);g.pose().popMatrix();
    }
    public static void button(GuiGraphics g,int x,int y,int w,int h,boolean selected,boolean hover){
        button(g,x,y,w,h,selected,hover?1f:0f);
    }
    static void button(GuiGraphics g,int x,int y,int w,int h,boolean selected,float light){
        int edge=tint(0xFF434663,selected?.62f+.28f*light:.64f*light);
        int face=VisionGeometry.blendRgb(0xFF202339,0xFF393955,light);
        round(g,x,y,w,h,5,edge);
        round(g,x+1,y+1,w-2,h-2,4,tint(face,selected?.19f:.07f*light));
        if(selected)round(g,x+2,y+4,2,h-8,1,accent());
    }
    private static final Identifier DUSK=Identifier.fromNamespaceAndPath("visionmod","textures/gui/dusk.png");
    private static final Identifier MARK=Identifier.fromNamespaceAndPath("visionmod","textures/gui/mark.png");
    private static final Identifier GLYPHS=Identifier.fromNamespaceAndPath("visionmod","textures/gui/glyphs.png");
    static void prepare(net.minecraft.client.Minecraft mc,int step){
        switch(step){
            case 0 -> mc.getTextureManager().getTexture(DUSK);
            case 1 -> mc.getTextureManager().getTexture(GLYPHS);
            case 2 -> mc.getTextureManager().getTexture(MARK);
            case 3 -> VisionFonts.width(mc.font,"АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ абвгдеёжзийклмнопрстуфхцчшщъыьэюя 0123456789");
            case 4 -> VisionFonts.headingWidth(mc.font,"ABCDEFGHIJKLMNOPQRSTUVWXYZ abcdefghijklmnopqrstuvwxyz Визуал Интерфейс Камера");
        }
    }
    public static void skyline(GuiGraphics g,int x,int y,int w,int h){
        g.blit(RenderPipelines.GUI_TEXTURED,DUSK,x,y,0f,0f,w,h,1400,160,1400,160);
        if(h>=60 && VisionAppearance.animations){
            double t=System.nanoTime()/1_000_000_000.0;
            for(int i=0;i<4;i++){
                int px=x+w*(34+i*9)/100,py=y+h*(i%2==0?18:32)/100;
                int color=VisionGeometry.withAlpha(WHITE,(int)(130+105*Math.sin(t*1.65+i*2.2)));
                g.fill(px-1,py,px+2,py+1,color);
                g.fill(px,py-1,px+1,py+2,color);
            }
        }
    }
    /** Shade just the title where it crosses the bright part of the banner. */
    static void editorSkyline(GuiGraphics g,int x,int y,int w,int h,int titleEnd){
        skyline(g,x,y,w,h);
        if(titleEnd<x+w*2/5)return;
        int end=Math.min(titleEnd-x,w-30);
        g.pose().pushMatrix();
        g.pose().translate(x,y);
        g.pose().rotate(-(float)Math.PI/2);
        g.fillGradient(-h,10,0,end-10,0x000E101B,0xAC0E101B);
        g.fillGradient(-h,end-10,0,end+26,0xAC0E101B,0x000E101B);
        g.pose().popMatrix();
    }
    public static void mark(GuiGraphics g,int x,int y,int size){
        g.blit(RenderPipelines.GUI_TEXTURED,MARK,x,y,0f,0f,size,size*9/10,160,144,160,144);
    }
    public static void glyph(GuiGraphics g,int index,int x,int y,int size,int color){
        g.blit(RenderPipelines.GUI_TEXTURED,GLYPHS,x,y,index*96f,0f,size,size,96,96,22*96,96,color);
    }
    public static void icon(GuiGraphics g,int kind,int x,int y,int size,int color){
        int index=switch(kind){
            case SEARCH -> 18;
            case SETTINGS -> 17;
            case PALETTE -> 20;
            case POWER -> 19;
            case KEY -> 21;
            default -> kind+6;
        };
        if(kind==LOGO)mark(g,x,y,size);
        else if(kind==CLOSE){line(g,x+2,y+2,x+size-2,y+size-2,color);line(g,x+2,y+size-2,x+size-2,y+2,color);}
        else if(kind==LEFT){line(g,x+8,y+2,x+4,y+6,color);line(g,x+4,y+6,x+8,y+10,color);}
        else glyph(g,index,x,y,size,color);
    }
    public static void chevron(GuiGraphics g,boolean right,int x,int y,int color){
        if(right){line(g,x+3,y+2,x+7,y+6,color);line(g,x+7,y+6,x+3,y+10,color);}
        else icon(g,LEFT,x,y,12,color);
    }
    private static void line(GuiGraphics g,float ax,float ay,float bx,float by,int color){
        float dx=bx-ax,dy=by-ay;
        g.pose().pushMatrix();g.pose().translate(ax,ay);g.pose().rotate((float)Math.atan2(dy,dx));
        g.fill(0,0,Math.max(1,Math.round((float)Math.hypot(dx,dy))),1,color);g.pose().popMatrix();
    }
    public static void tooltip(GuiGraphics g,Font font,String label,int mx,int my,int width,int height){
        int w=Math.min(width-12,VisionFonts.width(font,label)+18),x=Math.clamp(mx+10,6,width-w-6),y=Math.min(my+15,height-24);
        round(g,x-1,y-1,w+2,21,5,BORDER);round(g,x,y,w,19,4,RAIL);
        VisionFonts.fit(g,font,label,x+9,y+5,w-18,WHITE);
    }
}
