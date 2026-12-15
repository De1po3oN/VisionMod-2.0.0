package com.visionmod;

import net.minecraft.client.gui.GuiGraphics;

/** Per-screen hover animation. The hit boxes never move. */
final class MenuMotion {
    private long previous;
    private float step;
    private final java.util.Map<Long,Float> lights = new java.util.HashMap<>();

    float begin(long now) {
        long elapsed = now - previous;
        if (previous == 0 || elapsed > 250_000_000L || !VisionAppearance.animations) {
            lights.clear();
            step = 1;
        } else {
            step = (float)-Math.expm1(-elapsed / 70_000_000.0);
        }
        previous = now;
        return step;
    }

    float light(int x, int y, boolean hover) {
        long key = ((long)x << 32) | (y & 0xffffffffL);
        float start = lights.getOrDefault(key, 0f);
        float value = start + ((hover ? 1 : 0) - start) * step;
        if (value < .005f && !hover) lights.remove(key);
        else lights.put(key, value);
        return value;
    }

    void button(GuiGraphics g,int x,int y,int w,int h,boolean selected,boolean hover) {
        VisionGuiTheme.button(g,x,y,w,h,selected,light(x,y,hover));
    }

    void close(GuiGraphics g, int x, int y, int size, int mx, int my) {
        boolean over = mx >= x && mx < x+size && my >= y && my < y+size;
        float hover = light(x,y,over);
        int edge = VisionGeometry.blendRgb(0xFF68627F,0xFFFF91A8,hover);
        int face = VisionGeometry.blendRgb(0xFF242238,0xFF983850,hover);
        int r = Math.min(9,size/3);
        VisionGuiTheme.round(g,x,y,size,size,r,edge);
        VisionGuiTheme.round(g,x+1,y+1,size-2,size-2,r-1,face);
        int arm = size/4;
        g.pose().pushMatrix();
        g.pose().translate(x+size/2f,y+size/2f);
        g.pose().rotate((float)Math.PI/4);
        VisionGuiTheme.round(g,-arm,-1,2*arm,2,1,0xFFFFFFFF);
        VisionGuiTheme.round(g,-1,-arm,2,2*arm,1,0xFFFFFFFF);
        g.pose().popMatrix();
    }

    void arrow(GuiGraphics g,int x,int y,int w,int h,boolean right,boolean available,int mx,int my) {
        boolean hover = available && mx >= x && mx < x+w && my >= y && my < y+h;
        float amount = light(x,y,hover);
        // Never leave an accent on the previous direction when crossing between arrows.
        if (available) VisionGuiTheme.button(g,x,y,w,h,false,hover ? amount : 0f);
        else VisionGuiTheme.round(g,x,y,w,h,5,VisionGuiTheme.RAIL);
        int color = !available ? VisionGuiTheme.FAINT : hover ? VisionGuiTheme.accent() : VisionGuiTheme.WHITE;
        VisionGuiTheme.chevron(g,right,x+(w-12)/2,y+(h-12)/2,color);
    }
}
