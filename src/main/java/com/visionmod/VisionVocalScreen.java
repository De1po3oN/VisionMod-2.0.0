package com.visionmod;

import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;
import net.minecraft.network.chat.Component;

/** Select a vocal without mixing unrelated timelines, or correct missing catalog credits. */
final class VisionVocalScreen extends VisionPanelScreen {
    private final VisionLyricsScreen parent;
    private List<LyricsResult.Vocal> vocals;
    private List<String> lines = List.of();
    private int vocal, row;
    private boolean timed;
    private EditBox query;
    private String message = "", vocalLabel = "";

    VisionVocalScreen(VisionLyricsScreen parent) {
        super("ПОИСК И СИНХРОНИЗАЦИЯ");
        this.parent = parent;
    }

    @Override protected void build() {
        String previous = query == null ? "" : query.getValue();
        query = new EditBox(font, x+16, layout.bodyTop(), w-171, 20, Component.literal("Название или ссылка SoundCloud"));
        query.setHint(Component.literal("Название или ссылка"));
        query.setMaxLength(2048);
        query.setValue(previous);
        addRenderableWidget(query);
        refresh();
    }

    private void refresh() {
        if (vocals == VisionLyricsSource.vocals()) return;
        vocals = VisionLyricsSource.vocals();
        message = "";
        choose(VisionLyricsSource.vocalIndex());
    }

    private void choose(int index) {
        if (vocals.isEmpty()) { lines = List.of(); return; }
        vocal = Math.floorMod(index, vocals.size());
        var selection=vocals.get(vocal);
        var song=selection.song();
        long seconds=Math.round(selection.recordingMs()/1000.0);
        boolean adjusted=selection.recordingMs()>0 && song.durationMs()>0 && selection.recordingMs()!=song.durationMs();
        vocalLabel=selection.label();
        if (seconds>0 && (vocals.size()>1 || adjusted))
            vocalLabel+=" · "+seconds/60+":"+(seconds%60<10 ? "0" : "")+seconds%60;
        if (adjusted) vocalLabel+=String.format(java.util.Locale.ROOT," · ×%.2f",(double)selection.recordingMs()/song.durationMs()).replace('.',',');
        timed = !song.timed().isBlank();
        var cues = LrcTimeline.parse(song.timed()).vocalLines();
        lines = timed ? cues.stream().map(LrcTimeline.Line::text).toList() : song.plainLines();
        row = vocal == VisionLyricsSource.vocalIndex() ? Math.min(lines.size()-1,VisionLyricsSource.activeRow(cues)) : 0;
        message = "";
    }

    @Override protected void draw(GuiGraphics g,int mx,int my,float delta) {
        refresh();
        int top = layout.bodyTop(), half = (w-42)/2;
        button(g,x+w-147,top,63,20,"Найти",false,mx,my);
        boolean anchored = VisionLyricsSource.anchored(vocal);
        button(g,x+w-79,top,63,20,"Авто",!VisionLyricsLookup.manualSearch() && !anchored,mx,my);
        String status = !message.isEmpty() ? message : !VisionLyricsSource.mediaConnected()
            ? "Включи песню в плеере." : VisionLyricsLookup.status();
        if (!lines.isEmpty() && message.isEmpty() && VisionLyricsSource.mediaConnected()) {
            status = !timed ? "Без таймкодов · листай строки вручную"
                : !VisionLyricsSource.positionKnown() ? "Плеер не передаёт позицию песни"
                : anchored ? "Добавляй метки с интервалом от 8 с при смене темпа"
                : vocals.size()>1 ? "Выбери исполнителя и нажми «С этой строки» в начале фразы"
                : "Нажми «С этой строки», когда услышишь её";
        }
        VisionFonts.fit(g,font,status,x+16,top+27,w-32,VisionMenuTheme.CYAN);
        if (lines.isEmpty()) {
            VisionFonts.fit(g,font,"Название, артист — трек или ссылка SoundCloud.",x+16,top+50,w-32,VisionMenuTheme.WHITE);
            VisionFonts.fit(g,font,"Если нашлось несколько версий, выбери нужную стрелками.",x+16,top+68,w-32,VisionMenuTheme.MUTED);
            return;
        }
        selector(g,top+43,vocal,vocals.size(),vocalLabel,mx,my);
        selector(g,top+70,row,lines.size(),lines.get(row),mx,my);
        button(g,x+16,top+99,half,22,anchored?"Уточнить темп":"Показать строку",anchored,mx,my);
        button(g,x+26+half,top+99,half,22,anchored?"Задать заново":"С этой строки",!anchored && timed && VisionLyricsSource.positionKnown(),mx,my);
        if (layout.bodyBottom()-top >= 151) {
            String hint = anchored ? "Привязка в памяти игры. «Авто» сбрасывает её."
                : "Колесо листает исполнителей и строки. «Авто» сбрасывает выбор.";
            VisionFonts.fit(g,font,hint,x+16,top+135,w-32,VisionMenuTheme.MUTED);
        }
    }

    private void selector(GuiGraphics g,int y,int index,int count,String value,int mx,int my) {
        motion.arrow(g,x+16,y,28,22,false,count>1,mx,my);
        motion.arrow(g,x+w-44,y,28,22,true,count>1,mx,my);
        VisionFonts.fit(g,font,(index+1)+"/"+count+"   "+value,x+51,y+7,w-102,VisionMenuTheme.WHITE);
    }

    private void search() {
        String value=query.getValue().strip();
        if (VisionLyricsLookup.searchInput(value)==null) {
            message="Введи название или прямую ссылку soundcloud.com/автор/трек";
            return;
        }
        message=VisionLyricsLookup.searchOriginal(value) ? "" : "Включи песню и введи название оригинала.";
    }
    @Override public boolean keyPressed(KeyEvent event) {
        if (query.isFocused() && (event.key()==GLFW.GLFW_KEY_ENTER || event.key()==GLFW.GLFW_KEY_KP_ENTER)) {
            search();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override protected boolean menuClicked(MouseButtonEvent e,boolean doubled) {
        refresh();
        int top=layout.bodyTop(), half=(w-42)/2;
        double mx=e.x(), my=e.y();
        if (e.button()==0) {
            if (hit(mx,my,x+w-147,top,63,20)) {
                search();
                return true;
            }
            if (hit(mx,my,x+w-79,top,63,20)) {
                VisionLyricsLookup.automaticSearch();
                query.setValue("");
                message="";
                return true;
            }
            if (!lines.isEmpty()) {
                for (int dir : new int[]{-1,1}) {
                    int arrow=dir<0 ? x+16 : x+w-44;
                    if (hit(mx,my,arrow,top+43,28,22)) { if(vocals.size()>1) choose(vocal+dir); return true; }
                    if (hit(mx,my,arrow,top+70,28,22)) { row=Math.floorMod(row+dir,lines.size()); return true; }
                }
                boolean align=hit(mx,my,x+26+half,top+99,half,22);
                if (!align && hit(mx,my,x+16,top+99,half,22) && VisionLyricsSource.anchored(vocal)) {
                    if (VisionLyricsSource.refineTempo(vocal,row)) onClose();
                    else message="Выбери более позднюю строку через 8 с или позже.";
                    return true;
                }
                if (align || hit(mx,my,x+16,top+99,half,22)) {
                    if (VisionLyricsSource.chooseVocal(vocal,row,align)) onClose();
                    else message="Нужны таймкоды и позиция плеера.";
                    return true;
                }
            }
        }
        return super.menuClicked(e,doubled);
    }
    @Override protected boolean menuScrolled(double mx, double my, double dx, double dy) {
        refresh();
        if (vocals.size()>1 && dy!=0 && hit(mx,my,x+16,layout.bodyTop()+43,w-32,22)) {
            choose(vocal+(dy>0 ? -1 : 1));
            return true;
        }
        if (!lines.isEmpty() && dy != 0 && hit(mx,my,x+16,layout.bodyTop()+70,w-32,22)) {
            row = Math.clamp(row+(dy > 0 ? -1 : 1),0,lines.size()-1);
            return true;
        }
        return super.menuScrolled(mx,my,dx,dy);
    }
    @Override public void onClose() { minecraft.setScreen(parent); }
}
