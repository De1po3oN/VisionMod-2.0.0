package com.visionmod;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.MouseButtonEvent;

final class VisionLyricStyleScreen extends VisionPanelScreen {
    private final VisionLyricsScreen parent;
    VisionLyricStyleScreen(VisionLyricsScreen parent){super("ВИД ТЕКСТА");this.parent=parent;}
    @Override protected void draw(GuiGraphics g,int mx,int my,float delta){
        int top=layout.bodyTop(),cx=x+w/2;
        VisionHudTheme.round(g,x+16,top,w-32,50,6,0xFF262E46);
        float scale=VisionAdvanced.lyricSize/100f;
        g.pose().pushMatrix();g.pose().translate(cx,top+24);g.pose().scale(scale,scale);
        g.drawCenteredString(font,VisionFonts.text("Строка песни"),0,-4,VisionAdvanced.lyricColor);
        g.pose().popMatrix();
        button(g,x+16,top+57,38,26,"−",false,mx,my);
        button(g,x+60,top+57,w-120,26,"Размер "+VisionAdvanced.lyricSize+"% · сброс",false,mx,my);
        button(g,x+w-54,top+57,38,26,"+",false,mx,my);
        button(g,x+16,top+90,w-32,30,"Цвет текста   "+VisionWorldEffects.trailColorHex(VisionAdvanced.lyricColor),false,mx,my);
        VisionHudTheme.round(g,x+w-47,top+96,20,18,4,VisionAdvanced.lyricColor);
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice){
        int top=layout.bodyTop();
        if(e.button()==0){
            if(hit(e.x(),e.y(),x+16,top+90,w-32,30)){
                minecraft.setScreen(new OreColorPickerScreen("Строка песни",()->VisionAdvanced.lyricColor,
                    rgb->{VisionAdvanced.lyricColor=rgb;VisionAdvanced.save();},this));return true;
            }
            if(hit(e.x(),e.y(),x+16,top+57,38,26))VisionAdvanced.lyricSize=Math.max(50,VisionAdvanced.lyricSize-10);
            else if(hit(e.x(),e.y(),x+w-54,top+57,38,26))VisionAdvanced.lyricSize=Math.min(200,VisionAdvanced.lyricSize+10);
            else if(hit(e.x(),e.y(),x+60,top+57,w-120,26))VisionAdvanced.lyricSize=100;
            else return super.mouseClicked(e,twice);
            VisionAdvanced.save();return true;
        }
        return super.mouseClicked(e,twice);
    }
    @Override public void onClose(){minecraft.setScreen(parent);}
}
