package com.visionmod;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.MouseButtonEvent;
import static com.visionmod.VisionGuiTheme.*;

final class VisionLyricStyleScreen extends VisionPanelScreen {
    private static final LyricStyle.Face[] FACES=LyricStyle.Face.values();
    private static final LyricStyle.Edge[] EDGES=LyricStyle.Edge.values();
    private final VisionLyricsScreen parent;
    private int left,inner,previewH,gap,rowH,labelW,step;
    private boolean light;
    private String textHex,edgeHex;

    VisionLyricStyleScreen(VisionLyricsScreen parent){super("ВИД ТЕКСТА");this.parent=parent;}
    @Override protected void build(){
        left=x+16;
        inner=w-32;
        int space=layout.bodyBottom()-layout.bodyTop();
        gap=Math.clamp((space-85)/12,4,9);
        rowH=Math.min(34,(space-30)/4-gap);
        previewH=space-4*(rowH+gap);
        labelW=w>=400?74:49;
        step=w>=400?6:3;
        textHex=VisionWorldEffects.trailColorHex(VisionAdvanced.lyricColor);
        edgeHex=VisionWorldEffects.trailColorHex(VisionAdvanced.lyricOutlineColor);
    }
    int row(int index){return layout.bodyTop()+previewH+gap+(rowH+gap)*index;}
    private int count(int row){return row==0?FACES.length:EDGES.length;}
    int optionX(int row,int i){return left+labelW+i*(inner-labelW+step)/count(row);}
    private int optionW(int row,int i){return optionX(row,i+1)-step-optionX(row,i);}
    private int swatchW(){return (inner-step)/2;}
    private int sizeW(){return w>=400?44:32;}
    private void sample(GuiGraphics g,int mx,int my){
        int top=layout.bodyTop(),cy=top+previewH/2;
        round(g,left,top,inner,previewH,8,light?0xFFC2D7EA:0xFF322F52);
        g.fillGradient(left+1,top+6,left+inner-1,top+previewH-5,0,light?0x50FFFFFF:0x7020223F);
        glyph(g,13,left+8,cy-7,14,light?0xFF3D5576:0xFFBBB5FF);
        var sample=VisionAdvanced.lyricFont.text("Город не спит").getVisualOrderText();
        int width=font.width(sample);
        float fit=Math.min((inner-84f)/(width+3),(previewH-4f)/13);
        float scale=Math.min(fit,Math.min(2.15f,(previewH-4f)/21)*VisionAdvanced.lyricSize/100f);
        g.pose().pushMatrix();
        g.pose().translate(x+w/2f,cy);
        g.pose().scale(scale,scale);
        LyricStyle.gui(g,font,sample,-width*.5f,-4.5f,255);
        g.pose().popMatrix();
        int bx=left+inner-40;
        motion.button(g,bx,cy-9,34,18,false,hit(mx,my,left,top,inner,previewH));
        VisionFonts.centered(g,font,"Фон",bx+17,cy-4,WHITE);
    }
    private void options(GuiGraphics g,int index,int mx,int my){
        int top=row(index),cy=top+rowH/2;
        VisionFonts.heading(g,font,index==0?"Шрифт":"Обводка",left,cy-5,labelW-2,WHITE);
        for(int i=0;i<count(index);i++){
            int bx=optionX(index,i),bw=optionW(index,i);
            boolean active=index==0?FACES[i]==VisionAdvanced.lyricFont:EDGES[i]==VisionAdvanced.lyricOutline;
            boolean hover=hit(mx,my,bx,top,bw,rowH);
            motion.button(g,bx,top,bw,rowH,active,hover);
            int ink=active||hover?WHITE:MUTED;
            var caption=(index==0?FACES[i].text(FACES[i].label):VisionFonts.menu(EDGES[i].label)).getVisualOrderText();
            int width=font.width(caption);
            float size=Math.min((bw-6f)/Math.max(1,width),index==0 && w>=400?1.24f:1f);
            g.pose().pushMatrix();g.pose().translate(bx+bw/2f,cy);
            g.pose().scale(size,size);
            g.drawString(font,caption,-width/2,-5,ink,false);
            g.pose().popMatrix();
        }
    }
    private void colorButton(GuiGraphics g,boolean outline,int mx,int my){
        int bw=swatchW(),bx=outline?left+inner-bw:left,by=row(2),cy=by+rowH/2;
        int col=outline?VisionAdvanced.lyricOutlineColor:VisionAdvanced.lyricColor;
        int d=Math.min(20,rowH-8);
        motion.button(g,bx,by,bw,rowH,false,hit(mx,my,bx,by,bw,rowH));
        round(g,bx+7,cy-d/2-1,d+2,d+2,4,MUTED);
        round(g,bx+8,cy-d/2,d,d,3,col);
        VisionFonts.draw(g,font,outline?"Обводка":"Текст",bx+d+14,cy-5,WHITE);
        String hex=outline?edgeHex:textHex;
        VisionFonts.draw(g,font,hex,bx+bw-9-VisionFonts.width(font,hex),cy-5,MUTED);
    }
    private void sizeButton(GuiGraphics g,int bx,int bw,String label,int mx,int my){
        int by=row(3);
        motion.button(g,bx,by,bw,rowH,false,hit(mx,my,bx,by,bw,rowH));
        VisionFonts.centered(g,font,label,bx+bw/2,by+rowH/2-4,WHITE);
    }
    @Override protected void draw(GuiGraphics g,int mx,int my,float delta){
        sample(g,mx,my);
        options(g,0,mx,my);
        options(g,1,mx,my);
        colorButton(g,false,mx,my);
        colorButton(g,true,mx,my);
        VisionFonts.heading(g,font,"Размер",left,row(3)+rowH/2-5,labelW,WHITE);
        int bx=left+labelW,bw=sizeW();
        sizeButton(g,bx,bw,"−",mx,my);
        sizeButton(g,bx+bw+step,inner-labelW-2*(bw+step),VisionAdvanced.lyricSize+" %",mx,my);
        sizeButton(g,left+inner-bw,bw,"+",mx,my);
        button(g,left,y+h-29,108,20,"Сбросить стиль",false,mx,my);
    }
    private void palette(boolean outline){
        minecraft.setScreen(new OreColorPickerScreen(outline?"Обводка текста":"Цвет текста",
            ()->outline?VisionAdvanced.lyricOutlineColor:VisionAdvanced.lyricColor,rgb->{
                if(outline){
                    VisionAdvanced.lyricOutlineColor=rgb;
                    if(VisionAdvanced.lyricOutline==LyricStyle.Edge.NONE)VisionAdvanced.lyricOutline=LyricStyle.Edge.THIN;
                } else VisionAdvanced.lyricColor=rgb;
                VisionAdvanced.save();
            },this));
    }
    private void resizeText(int change){
        VisionAdvanced.lyricSize=change==0?100:Math.clamp(VisionAdvanced.lyricSize+change,50,200);
        VisionAdvanced.save();
    }
    @Override protected boolean menuScrolled(double mx,double my,double dx,double dy){
        if(dy!=0 && (hit(mx,my,left,row(3),inner,rowH)||hit(mx,my,left,layout.bodyTop(),inner,previewH))){
            resizeText(dy>0?10:-10);return true;
        }
        return super.menuScrolled(mx,my,dx,dy);
    }
    @Override protected boolean menuClicked(MouseButtonEvent e,boolean doubled){
        if(e.button()!=0)return super.menuClicked(e,doubled);
        double mx=e.x(),my=e.y();
        if(hit(mx,my,left,layout.bodyTop(),inner,previewH)){light=!light;return true;}
        for(int n=0;n<2;n++)for(int i=0;i<count(n);i++){
            if(!hit(mx,my,optionX(n,i),row(n),optionW(n,i),rowH))continue;
            if(n==0)VisionAdvanced.lyricFont=FACES[i];else VisionAdvanced.lyricOutline=EDGES[i];
            VisionAdvanced.save();return true;
        }
        if(hit(mx,my,left,row(2),swatchW(),rowH)){palette(false);return true;}
        if(hit(mx,my,left+inner-swatchW(),row(2),swatchW(),rowH)){palette(true);return true;}
        int bx=left+labelW,bw=sizeW();
        if(hit(mx,my,bx,row(3),bw,rowH)){resizeText(-10);return true;}
        if(hit(mx,my,left+inner-bw,row(3),bw,rowH)){resizeText(10);return true;}
        if(hit(mx,my,bx+bw+step,row(3),inner-labelW-2*(bw+step),rowH)){resizeText(0);return true;}
        if(hit(mx,my,left,y+h-29,108,20)){
            VisionAdvanced.lyricFont=LyricStyle.Face.INTER;
            VisionAdvanced.lyricOutline=LyricStyle.Edge.SHADOW;
            VisionAdvanced.lyricColor=LyricStyle.DEFAULT_TEXT;
            VisionAdvanced.lyricOutlineColor=LyricStyle.DEFAULT_EDGE;
            resizeText(0);
            build();return true;
        }
        return super.menuClicked(e,doubled);
    }
    @Override public void onClose(){minecraft.setScreen(parent);}
}
