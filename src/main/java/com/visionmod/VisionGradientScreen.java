package com.visionmod;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.MouseButtonEvent;

final class VisionGradientScreen extends VisionPanelScreen {
    private static final int[][] WORLD={{0xFF8F70DA,0xFF364E9B},{0xFFFFC48A,0xFFF28D73},{0xFF6F9AFF,0xFF4577D0}};
    private final VisionAppearanceScreen theme;
    VisionGradientScreen(VisionAppearanceScreen theme){
        super(theme==null?"ОТТЕНОК МИРА":"ЦВЕТА ИНТЕРФЕЙСА");this.theme=theme;
    }
    private int count(){return theme==null?WORLD.length:VisionMenuTheme.paletteSize();}
    private int preset(int n,int side){
        if(theme==null)return WORLD[n][side];
        return side==0?VisionMenuTheme.paletteColor(n):VisionMenuTheme.secondary(n);
    }
    private int color(int side){
        if(theme!=null)return side==0?VisionMenuTheme.CYAN:VisionMenuTheme.PURPLE;
        if(VisionAdvanced.worldTop==0)return preset(VisionExtendedFeatures.worldColor(),side);
        return side==0?VisionAdvanced.worldTop:VisionAdvanced.worldBottom;
    }
    private void update(int side,int rgb){
        int a=side==0?rgb:color(0),b=side==1?rgb:color(1);
        if(theme!=null)VisionMenuTheme.colors(a,b);
        else {VisionAdvanced.worldTop=a;VisionAdvanced.worldBottom=b;VisionAdvanced.save();}
    }
    private String label(int side){
        return theme==null?(side==0?"Верх":"Низ"):(side==0?"Основной":"Второй");
    }
    @Override protected void draw(GuiGraphics g,int mx,int my,float delta){
        int top=layout.bodyTop(),step=(w-32)/count(),half=(w-42)/2;
        g.fillGradient(x+16,top,x+w-16,top+42,color(0),color(1));
        for(int i=0;i<2;i++){
            int xx=x+16+i*(half+10);
            button(g,xx,top+50,half,27,label(i)+"  ↗",false,mx,my);
            VisionHudTheme.round(g,xx+half-25,top+56,15,15,4,color(i));
        }
        for(int i=0;i<count();i++){
            int xx=x+16+step*i;
            boolean selected=color(0)==preset(i,0)&&color(1)==preset(i,1);
            motion.button(g,xx,top+87,step-4,38,selected,hit(mx,my,xx,top+87,step-4,38));
            g.fillGradient(xx+5,top+92,xx+step-9,top+120,preset(i,0),preset(i,1));
        }
    }
    @Override protected boolean menuClicked(MouseButtonEvent e,boolean twice){
        int top=layout.bodyTop(),step=(w-32)/count(),half=(w-42)/2;
        if(e.button()==0){
            for(int i=0;i<2;i++)if(hit(e.x(),e.y(),x+16+i*(half+10),top+50,half,27)){
                int side=i;
                minecraft.setScreen(new OreColorPickerScreen(label(i),()->color(side),rgb->update(side,rgb),this));return true;
            }
            for(int i=0;i<count();i++)if(hit(e.x(),e.y(),x+16+step*i,top+87,step-4,38)){
                if(theme!=null)VisionMenuTheme.setPalette(i);
                else {VisionAdvanced.worldTop=VisionAdvanced.worldBottom=0;VisionAdvanced.save();VisionExtendedFeatures.setWorldColor(i);}
                return true;
            }
        }
        return super.menuClicked(e,twice);
    }
    @Override public void onClose(){if(theme==null)super.onClose();else minecraft.setScreen(theme);}
}
