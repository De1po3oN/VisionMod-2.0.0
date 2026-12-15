package com.visionmod;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;

/** Shared glyphs, edge paths and colours for the editor, the screen hint and the world plane. */
final class LyricStyle {
    static final int DEFAULT_TEXT=0xFFF4F1FF, DEFAULT_EDGE=0xFF171826;
    enum Face {
        INTER("Inter","ui"), SERIF("Serif","lyric_serif"), MONO("Mono","lyric_mono"),
        CAVEAT("Caveat","lyric_caveat"), PIXEL("Пиксель",null);
        final String label;
        private final Style style;
        Face(String label,String id){
            this.label=label;
            style=id==null?Style.EMPTY:Style.EMPTY.withFont(new FontDescription.Resource(
                Identifier.fromNamespaceAndPath("visionmod",id)));
        }
        Component text(String value){return Component.literal(value).withStyle(style);}
    }
    enum Edge {
        NONE("Нет",0,0), SHADOW("Тень",.85f,1), THIN("Тонкая",.38f,8), MEDIUM("Средняя",.72f,8), THICK("Толстая",1.08f,8);
        final String label;
        private final float[] x,y;
        Edge(String label,float radius,int count){
            this.label=label;
            x=new float[count];y=new float[count];
            if(count==1){x[0]=radius;y[0]=radius;}
            else for(int i=0;i<count;i++){
                x[i]=radius*(float)Math.cos(i*Math.PI/4);
                y[i]=radius*(float)Math.sin(i*Math.PI/4);
            }
        }
        // Keep the HUD preview translucent even where multiple edge passes overlap.
        int color(int alpha){
            int a=x.length>1 && alpha<255 ? Math.round(255*(1-(float)Math.pow(1-alpha/255f,.25))) : alpha;
            return VisionGeometry.withAlpha(VisionAdvanced.lyricOutlineColor,a);
        }
    }
    private LyricStyle(){}

    static void gui(GuiGraphics g,Font font,FormattedCharSequence row,float x,float y,int alpha){
        var edge=VisionAdvanced.lyricOutline;
        int color=edge.color(alpha);
        g.pose().pushMatrix();
        g.pose().translate(x,y);
        for(int i=0;i<edge.x.length;i++){
            g.pose().pushMatrix();
            g.pose().translate(edge.x[i],edge.y[i]);
            g.drawString(font,row,0,0,color,false);
            g.pose().popMatrix();
        }
        g.drawString(font,row,0,0,VisionGeometry.withAlpha(VisionAdvanced.lyricColor,alpha),false);
        g.pose().popMatrix();
    }

    static void world(Font font,FormattedCharSequence row,float x,float y,int alpha,Matrix4f matrix,
                      float edgeDepth,MultiBufferSource output){
        if(edgeDepth!=0){
            var edge=VisionAdvanced.lyricOutline;
            int color=edge.color(alpha);
            var layer=new Matrix4f();
            // Draw back to front, giving each pass a small depth bias so overlapping
            // antialiased edges don't fight for depth on slanted text.
            for(int i=0;i<edge.x.length;i++){
                layer.set(matrix).translate(0,0,edgeDepth*(edge.x.length-i));
                font.drawInBatch(row,x+edge.x[i],y+edge.y[i],color,false,layer,output,Font.DisplayMode.NORMAL,0,VisionGeometry.FULL_BRIGHT);
            }
        }
        font.drawInBatch(row,x,y,VisionGeometry.withAlpha(VisionAdvanced.lyricColor,alpha),false,matrix,output,
            Font.DisplayMode.NORMAL,0,VisionGeometry.FULL_BRIGHT);
    }
}
