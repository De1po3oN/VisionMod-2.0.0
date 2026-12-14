package com.visionmod;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import java.util.LinkedHashMap;
import java.util.Map;

/** An isolated mod font; the game's chat, item names and resource-pack fonts are untouched. */
public final class VisionFonts {
    private static final Style UI = Style.EMPTY.withFont(new FontDescription.Resource(
        Identifier.fromNamespaceAndPath("visionmod", "ui")));
    private static final Style MENU = Style.EMPTY.withFont(new FontDescription.Resource(
        Identifier.fromNamespaceAndPath("visionmod", "menu")));
    private static final Style HEADING = Style.EMPTY.withFont(new FontDescription.Resource(
        Identifier.fromNamespaceAndPath("visionmod", "menu_heading")));
    private VisionFonts() { }
    public static MutableComponent text(String value) { return Component.literal(value).withStyle(UI); }
    // Bounded, render-thread-only layout cache. Discard measurements after resource reloads.
    private record Key(String text,boolean heading,int limit){}
    private record Label(Component text,int width){}
    private static final Map<Key,Label> labels=new LinkedHashMap<>(256,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<Key,Label> e){return size()>768;}
    };
    static void invalidate(){labels.clear();}
    private static Label label(Font font,String value,boolean heading,int limit){
        Key key=new Key(value,heading,limit);
        Label result=labels.get(key);
        if(result!=null)return result;
        Component text=Component.literal(value).withStyle(heading?HEADING:MENU);
        int width=font.width(text);
        if(width>limit){
            if(label(font,"…",heading,Integer.MAX_VALUE).width>limit)return new Label(Component.empty(),0);
            int low=0,high=value.codePointCount(0,value.length());
            while(low<high){
                int mid=(low+high+1)/2;
                String cut=value.substring(0,value.offsetByCodePoints(0,mid))+"…";
                if(font.width(Component.literal(cut).withStyle(heading?HEADING:MENU))<=limit)low=mid;
                else high=mid-1;
            }
            text=Component.literal(value.substring(0,value.offsetByCodePoints(0,low))+"…").withStyle(heading?HEADING:MENU);
            width=font.width(text);
        }
        result=new Label(text,width);
        labels.put(key,result);
        return result;
    }
    public static MutableComponent menu(String value) { return Component.literal(value).withStyle(MENU); }
    static int headingWidth(Font font,String value){return label(font,value,true,Integer.MAX_VALUE).width;}
    public static int width(Font font, String value) { return label(font,value,false,Integer.MAX_VALUE).width; }
    public static void draw(GuiGraphics g, Font font, String value, int x, int y, int color) {
        g.drawString(font,label(font,value,false,Integer.MAX_VALUE).text,x,y,color,false);
    }
    public static void centered(GuiGraphics g,Font font,String value,int center,int y,int color){
        draw(g,font,value,center-width(font,value)/2,y,color);
    }
    public static void heading(GuiGraphics g, Font font, String value, int x, int y, int width, int color) {
        if(width>0)g.drawString(font,label(font,value,true,width).text,x,y,color,false);
    }
    public static void fit(GuiGraphics g, Font font, String value, int x, int y, int width, int color) {
        if(width>0)g.drawString(font,label(font,value,false,width).text,x,y,color,false);
    }
}
