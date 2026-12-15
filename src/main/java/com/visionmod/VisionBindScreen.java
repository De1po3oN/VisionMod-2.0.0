package com.visionmod;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import static com.visionmod.VisionGuiTheme.*;

/** A transient editor. Closing, Escape and typing a reserved menu key never erase an assignment. */
final class VisionBindScreen extends Screen {
    private final Screen parent;
    private final int action;
    private final String name;
    private final MenuMotion motion = new MenuMotion();
    private int x,y,w;
    private int pending, owner = -1;
    private String warning = "";

    VisionBindScreen(Screen parent,int action,String name) {
        super(Component.literal("Горячая клавиша"));
        this.parent=parent;
        this.action=action;
        this.name=name;
    }
    @Override protected void init() {
        w=Math.min(354,width-24);
        x=(width-w)/2;
        y=(height-194)/2;
    }
    @Override public boolean isPauseScreen(){return false;}
    @Override public void onClose(){minecraft.setScreen(parent);}
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float delta){}

    private int columns(){return pending!=0 || VisionHotkeys.defaultCode(action)==0 ? 2 : 3;}
    private int buttonWidth(){return (w-32-6*(columns()-1))/columns();}
    private int buttonX(int i){return x+16+i*(buttonWidth()+6);}
    private void actionButton(GuiGraphics g,int i,String title,boolean primary,int mx,int my) {
        int left=buttonX(i), top=y+151, bw=buttonWidth();
        boolean over=inside(mx,my,left,top,bw,27);
        motion.button(g,left,top,bw,27,primary,over);
        VisionFonts.centered(g,font,title,left+bw/2,top+9,primary||over?WHITE:MUTED);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float delta) {
        motion.begin(System.nanoTime());
        backdrop(g,width,height);
        frame(g,x,y,w,194);
        editorSkyline(g,x,y,w,47,x+43+Math.min(w-94,VisionFonts.headingWidth(font,name)));
        icon(g,KEY,x+16,y+14,19,WHITE);
        VisionFonts.heading(g,font,name,x+43,y+12,w-94,WHITE);
        VisionFonts.fit(g,font,VisionHotkeys.isHold(action)?"Удерживать":"По нажатию",x+43,y+27,w-94,MUTED);
        motion.close(g,x+w-41,y+9,28,mx,my);
        boolean conflict=pending!=0;
        int color=conflict || !warning.isEmpty()?0xFFFFBE85:accent();
        round(g,x+16,y+55,w-32,61,9,VisionGeometry.blendRgb(BORDER,color,.58f));
        round(g,x+17,y+56,w-34,59,8,VisionGeometry.blendRgb(CARD,color,.07f));
        String prompt = conflict ? VisionHotkeys.keyName(pending) : "Нажми клавишу или кнопку мыши";
        VisionFonts.heading(g,font,prompt,x+(w-VisionFonts.headingWidth(font,prompt))/2,y+70,w-42,WHITE);
        String note = conflict ? (owner>=0?"Перенести клавишу на этот модуль?":"Использовать и в Vision?") :
            "Сейчас   ·   "+VisionHotkeys.label(action);
        VisionFonts.centered(g,font,note,x+w/2,y+90,color);
        String help = warning.isEmpty()?"Esc — отмена   ·   Delete — снять":warning;
        VisionFonts.fit(g,font,help,x+Math.max(16,(w-VisionFonts.width(font,help))/2),y+127,w-32,warning.isEmpty()?MUTED:color);
        if (conflict) {
            actionButton(g,0,owner>=0?"Переназначить":"Использовать",true,mx,my);
        } else {
            actionButton(g,0,"Снять",false,mx,my);
            if (columns()==3) actionButton(g,1,"Сбросить",false,mx,my);
        }
        actionButton(g,columns()-1,"Отмена",false,mx,my);
    }

    private void commit(int code) {
        VisionHotkeys.assign(action,code);
        onClose();
    }
    private void select(int code, KeyMapping mapped) {
        if (!VisionHotkeys.valid(code) || code==0) return;
        if (mapped!=null && mapped.getName().startsWith("key.visionmod.")) {
            warning="Эта клавиша управляет меню или всем модом";
            return;
        }
        owner=VisionHotkeys.owner(code);
        if (owner==action) { onClose(); return; }
        if (owner<0 && mapped==null) { commit(code); return; }
        pending=code;
        warning=owner>=0?"Занято · "+VisionDashboardScreen.actionName(owner):
            "Minecraft · "+Component.translatable(mapped.getName()).getString();
    }
    private KeyMapping mapping(int code) {
        String key = (code<0 ? com.mojang.blaze3d.platform.InputConstants.Type.MOUSE
            : com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM).getOrCreate(code<0?-code-1:code).getName();
        KeyMapping found=null;
        for (KeyMapping mapping:minecraft.options.keyMappings) {
            if (!key.equals(mapping.saveString())) continue;
            if (mapping.getName().startsWith("key.visionmod.")) return mapping;
            if (found==null) found=mapping;
        }
        return found;
    }
    @Override public boolean keyPressed(KeyEvent event) {
        int code=event.key();
        if (code==GLFW.GLFW_KEY_ESCAPE) onClose();
        else if (pending!=0) {
            if (code==GLFW.GLFW_KEY_ENTER || code==GLFW.GLFW_KEY_KP_ENTER) commit(pending);
        } else if (code==GLFW.GLFW_KEY_DELETE || code==GLFW.GLFW_KEY_BACKSPACE) commit(0);
        else if (code>0 && VisionHotkeys.valid(code)) select(code,mapping(code));
        return true;
    }
    private static boolean inside(double mx,double my,int x,int y,int w,int h) {
        return mx>=x && mx<x+w && my>=y && my<y+h;
    }
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubled) {
        double mx=event.x(), my=event.y();
        if (event.button()==0) {
            if (inside(mx,my,x+w-41,y+9,28,28)) { onClose(); return true; }
            for (int i=0;i<columns();i++) if (inside(mx,my,buttonX(i),y+151,buttonWidth(),27)) {
                if (i==columns()-1) onClose();
                else if (pending!=0) commit(pending);
                else if (i==0) commit(0);
                else {
                    int code=VisionHotkeys.defaultCode(action);
                    select(code,mapping(code));
                }
                return true;
            }
            if (!inside(mx,my,x+16,y+55,w-32,61)) return true;
        }
        int code=-1-event.button();
        if (pending==0 && VisionHotkeys.valid(code)) select(code,mapping(code));
        return true;
    }
}
