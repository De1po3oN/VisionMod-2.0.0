package com.visionmod;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Native media status: no extension, pairing, or config-file hunt. */
public final class VisionLyricsScreen extends VisionPanelScreen {
    public VisionLyricsScreen(){super("WORLD LYRICS");}
    @Override protected void build(){
        EditBox manual=new EditBox(font,x+16,layout.bodyBottom()-22,w-32,20,Component.literal("Свои строки"));
        manual.setMaxLength(120);manual.setValue(VisionExtendedFeatures.customText());manual.setHint(Component.literal("Свои строки через | — необязательно"));
        manual.setResponder(VisionExtendedFeatures::setCustomText);addRenderableWidget(manual);
    }
    @Override protected void draw(GuiGraphics g,int mx,int my,float delta){
        int top=layout.bodyTop();
        button(g,x+16,top,w-140,24,VisionExtendedFeatures.enabled(3)?"World Lyrics · вкл":"Включить World Lyrics",VisionExtendedFeatures.enabled(3),mx,my);
        button(g,x+w-118,top,102,24,"Вид текста",false,mx,my);
        VisionHudTheme.round(g,x+w-37,top+6,12,12,3,VisionAdvanced.lyricColor);
        line(g,VisionMediaSession.state(),top+35,VisionMenuTheme.WHITE);
        line(g,VisionLyricsSource.mediaConnected()?VisionLyricsSource.trackLabel():"Включи музыку и возвращайся в игру.",top+53,VisionMenuTheme.MUTED);
        line(g,VisionLyricsSource.hasImport()||VisionLyricsSource.manualClock()?VisionLyricsSource.status():VisionLyricsLookup.status(),top+71,VisionMenuTheme.CYAN);
        int row=layout.bodyBottom()-47,half=(w-42)/2;
        boolean timed = !VisionLyricsSource.plainMode() && VisionLyricsSource.hasTimedLyrics();
        if (row > top+117) {
            String hint = VisionLyricsSource.anchored(VisionLyricsSource.vocalIndex()) ? "Изменился темп? Добавь ещё одну метку в «Поиске»."
                : timed ? "+ раньше, − позже · колесо над сдвигом — шаг 50 мс"
                : !VisionLyricsSource.vocals().isEmpty() ? "Выбери вокал и привяжи строку в разделе «Поиск»."
                : VisionLyricsSource.plainMode() ? "Листай строки стрелками или задай позицию песни."
                : "Текст появится в мире, когда начнутся слова.";
            line(g,hint,top+91,VisionMenuTheme.MUTED);
        }
        button(g,x+16,row,half,22,"Яндекс Музыка",YandexMusicAccess.connected(),mx,my);
        if(VisionLyricsSource.plainMode()){
            int right=x+26+half;
            motion.arrow(g,right,row,30,22,false,true,mx,my);motion.arrow(g,right+half-30,row,30,22,true,true,mx,my);
            VisionFonts.centered(g,font,(VisionLyricsSource.plainLineIndex()+1)+"/"+VisionLyricsSource.plainLineCount(),right+half/2,row+7,VisionMenuTheme.WHITE);
        } else if (timed) {
            int right = x+26+half;
            int shift = VisionLyricsSource.advanceMs();
            button(g,right,row,28,22,"−",false,mx,my);
            button(g,right+half-28,row,28,22,"+",false,mx,my);
            button(g,right+30,row,half-60,22,(shift>0?"+":"")+shift+" мс",shift!=0,mx,my);
        }
        button(g,x+16,y+h-29,w-211,20,w<400?"Импорт":"Импорт и синхронизация",VisionLyricsSource.hasImport(),mx,my);
        button(g,x+w-187,y+h-29,78,20,"Поиск",!VisionLyricsSource.vocals().isEmpty(),mx,my);
    }
    private void line(GuiGraphics g,String text,int top,int color){VisionFonts.fit(g,font,text,x+16,top,w-32,color);}
    @Override protected boolean menuScrolled(double mx,double my,double dx,double dy){
        int half=(w-42)/2;
        if(dy!=0 && hit(mx,my,x+26+half,layout.bodyBottom()-47,half,22) &&
                !VisionLyricsSource.plainMode() && VisionLyricsSource.hasTimedLyrics()){
            VisionLyricsSource.setAdvanceMs(VisionLyricsSource.advanceMs()+(dy>0?50:-50));
            return true;
        }
        return super.menuScrolled(mx,my,dx,dy);
    }
    @Override protected boolean menuClicked(MouseButtonEvent e,boolean doubled){
        if(e.button()==0&&hit(e.x(),e.y(),x+w-187,y+h-29,78,20)){minecraft.setScreen(new VisionVocalScreen(this));return true;}
        if(e.button()==0&&hit(e.x(),e.y(),x+16,y+h-29,w-211,20)){minecraft.setScreen(new VisionManualLyricsScreen(this));return true;}
        if(e.button()==0&&hit(e.x(),e.y(),x+w-118,layout.bodyTop(),102,24)){minecraft.setScreen(new VisionLyricStyleScreen(this));return true;}
        if(e.button()==0&&hit(e.x(),e.y(),x+16,layout.bodyTop(),w-140,24)){VisionExtendedFeatures.toggle(3);return true;}
        int row=layout.bodyBottom()-47,half=(w-42)/2,right=x+26+half;
        if(e.button()==0&&hit(e.x(),e.y(),x+16,row,half,22)){minecraft.setScreen(new VisionYandexScreen());return true;}
        if(e.button()==0&&VisionLyricsSource.plainMode()){
            if(hit(e.x(),e.y(),right,row,30,22)){VisionLyricsSource.movePlainLine(-1);return true;}
            if(hit(e.x(),e.y(),right+half-30,row,30,22)){VisionLyricsSource.movePlainLine(1);return true;}
        }
        if (e.button()==0 && !VisionLyricsSource.plainMode() && VisionLyricsSource.hasTimedLyrics()) {
            int shift = VisionLyricsSource.advanceMs();
            if (hit(e.x(),e.y(),right,row,28,22)) VisionLyricsSource.setAdvanceMs(shift-250);
            else if (hit(e.x(),e.y(),right+half-28,row,28,22)) VisionLyricsSource.setAdvanceMs(shift+250);
            else if (hit(e.x(),e.y(),right+30,row,half-60,22)) VisionLyricsSource.setAdvanceMs(0);
            else return super.menuClicked(e,doubled);
            return true;
        }
        return super.menuClicked(e,doubled);
    }
}
