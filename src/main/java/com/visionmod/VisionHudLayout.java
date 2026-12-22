package com.visionmod;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Chat-open HUD editor for every moveable Vision HUD text/panel.
 * Does not capture input outside widget bounds or interfere with chat entry.
 * Saved positions are normalized to the current GUI scale/resolution.
 *
 * World-space overlays (player hearts, world ESP, pet, chat, vanilla reticle)
 * are deliberately not movable screen HUD panels.
 */
public final class VisionHudLayout {
    public enum Widget {
        CPS("CPS"),
        FOOD("Food & Saturation"),
        ARMOR("Armor HUD"),
        SHULKER("Shulker HUD"),
        ARMOR_COLOR("Armor Colorful"),
        TARGET("Target Health / Hit Range"),
        TNT("TNT Indicator"),
        ARROW("Arrow Names"),
        LYRICS("World Lyrics"),
        KILL("Kill Effect"),
        TAB("TAB Heads"),
        SOCIAL(VisionExtendedFeatures.FRIEND_ZONE),
        ROCKET("Таймер фейерверка"),
        SHIELD(CombatModule.SHIELD.title),
        EFFECTS(CombatModule.EFFECTS.title),
        MACE(CombatModule.MACE.title),
        KEYS(CombatModule.KEYS.title),
        FPS(CombatModule.FPS.title),
        TOTEMS(CombatModule.TOTEMS.title),
        TOTEM_WARNING(CombatModule.TOTEM_WARNING.title),
        ARMOR_WARNING(CombatModule.ARMOR_WARNING.title),
        COMBO(CombatModule.COMBO.title),
        RECAP(CombatModule.RECAP.title);

        public final String label;
        private boolean moved;
        private float xRatio,yRatio;
        private int x,y,w,h,baseW,baseH;
        private int percent=100;
        private float scale=1;
        Widget(String label) { this.label=label; }
    }
    public record Bounds(int x,int y,int width,int height) {
        public boolean contains(double px,double py) {
            return px>=x && py>=y && px<x+width && py<y+height;
        }
    }
    private static final Path CONFIG=FabricLoader.getInstance().getConfigDir()
        .resolve("visionmod/hud-layout.properties");
    private static final java.util.EnumSet<Widget> drawn=java.util.EnumSet.noneOf(Widget.class);
    private static Widget dragging;
    private static double gripX,gripY;
    private static boolean initiated;
    private static final java.util.EnumMap<Widget,HudPacking.Rect> occupied=new java.util.EnumMap<>(Widget.class);
    private VisionHudLayout(){}

    public static void init() {
        load();
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("visionmod","hud_layout_frame"),(g,t)->{
            // Menus temporarily hide the widgets. Lyrics starting now must still
            // leave room for the HUD when the screen closes.
            if(!hudVisible(Minecraft.getInstance()))return;
            occupied.clear();
            drawn.clear();
            for(Widget id:Widget.values())if(id.moved&&id.w>0&&shown(id)){
                int px=Math.round(id.xRatio*Math.max(0,g.guiWidth()-id.w));
                int py=Math.round(id.yRatio*Math.max(0,g.guiHeight()-id.h));
                occupied.put(id,new HudPacking.Rect(px,py,id.w,id.h));
            }
        });
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof ChatScreen)) return;
            ScreenEvents.afterRender(screen).register((scr,g,mx,my,delta) -> renderEditor(g,mx,my));
            ScreenMouseEvents.allowMouseScroll(screen).register((scr,mx,my,horizontal,vertical) ->
                !resize(mx,my,vertical));
            ScreenMouseEvents.allowMouseClick(screen).register((scr,click) ->
                !begin(click));
            ScreenMouseEvents.allowMouseDrag(screen).register((scr,click,dx,dy) ->
                !drag(click));
            ScreenMouseEvents.allowMouseRelease(screen).register((scr,click) ->
                !release(click));
            ScreenEvents.remove(screen).register(scr -> {
                if (dragging!=null) save();
                dragging=null;
            });
        });
    }

    public static boolean chatOpen(Minecraft mc) {return mc.screen instanceof ChatScreen;}
    public static boolean hudVisible(Minecraft mc) {
        return !mc.options.hideGui && (mc.screen == null || chatOpen(mc));
    }
    // World rendering precedes the HUD. Reserve the last completed HUD's visible rectangles.
    static java.util.Collection<HudPacking.Rect> occupiedBounds(){
        return occupied.values();
    }
    public static boolean moved(Widget id){return id.moved;}

    // Keep drawing coordinates in the widget's native units. Only hit testing and
    // packing use scaled screen pixels. Every scope restores the GUI transform.
    record Drawing(GuiGraphics graphics,int width,int height) implements AutoCloseable {
        int x(){return 0;}
        int y(){return 0;}
        public void close(){graphics.pose().popMatrix();}
    }
    static Drawing draw(GuiGraphics g,Widget id,int x,int y,int width,int height){
        drawn.add(id);
        Bounds box=place(id,x,y,width,height);
        g.pose().pushMatrix();
        g.pose().translate(box.x(),box.y());
        g.pose().scale(id.scale,id.scale);
        return new Drawing(g,width,height);
    }
    public static Bounds place(Widget widget,int defaultX,int defaultY,int width,int height){
        Minecraft mc=Minecraft.getInstance();
        int screenW=mc.getWindow().getGuiScaledWidth();
        int screenH=mc.getWindow().getGuiScaledHeight();
        widget.baseW=width;widget.baseH=height;
        widget.scale=Math.min(widget.percent/100f,Math.min(screenW/(float)width,screenH/(float)height));
        int ww=Math.round(width*widget.scale), hh=Math.round(height*widget.scale);
        int x=widget.moved ? Math.round(widget.xRatio*Math.max(0,screenW-ww)):defaultX;
        int y=widget.moved ? Math.round(widget.yRatio*Math.max(0,screenH-hh)):defaultY;
        x=Math.max(0,Math.min(Math.max(0,screenW-ww),x));
        y=Math.max(0,Math.min(Math.max(0,screenH-hh),y));
        occupied.remove(widget);
        if(!widget.moved&&widget!=Widget.ARROW){
            var packed=HudPacking.find(x,y,ww,hh,screenW,screenH,occupied.values());
            x=packed.x();y=packed.y();
        }
        occupied.put(widget,new HudPacking.Rect(x,y,ww,hh));
        widget.x=x;widget.y=y;widget.w=ww;widget.h=hh;
        return new Bounds(x,y,ww,hh);
    }
    public static Bounds get(Widget id,int w,int h) {
        if (id.w<=0 || id.h<=0) {
            int xx=switch(id) {
                case ARMOR_COLOR, LYRICS, SOCIAL -> w-160;
                case TARGET, KILL -> w/2-75;
                case ARROW -> w/2+65;
                case TNT -> w/2-62;
                default -> 8;
            };
            int yy=switch(id) {
                case TARGET -> h/2+35;
                case KILL -> h/2-38;
                case ARMOR_COLOR -> 18;
                case LYRICS -> 22;
                case SOCIAL -> Math.max(12,h-90);
                case TNT -> 17;
                case TAB -> 26;
                case SHULKER -> 47;
                case ARMOR -> 34;
                case FOOD -> 21;
                default -> 8;
            };
            int rw=switch(id){
                case ARMOR_COLOR -> 132;
                case TARGET -> 150;
                case LYRICS -> 156;
                case SHULKER -> 220;
                case FOOD -> 190;
                case TNT -> 124;
                case KILL -> 190;
                case TAB -> 118;
                default -> 125;
            };
            int rh=switch(id){case ARMOR_COLOR -> 66;case TARGET -> 45;case LYRICS -> 29;case TAB -> 45;default -> 13;};
            return place(id,xx,yy,rw,rh);
        }
        return new Bounds(id.x,id.y,id.w,id.h);
    }
    private static boolean shown(Widget id) {
        if(!VisionModClient.enabled)return false;
        return switch(id){
            case CPS -> VisionExtras.cps;
            case FOOD -> VisionExtras.hungerHud;
            case ARMOR -> VisionExtras.armorHud;
            case SHULKER -> VisionExtras.shulkerHud;
            case ARMOR_COLOR -> VisionFeaturePack.enabled(1);
            case TARGET -> VisionFeaturePack.enabled(2) || VisionFeaturePack.enabled(3);
            case TNT -> VisionFeaturePack.enabled(4);
            case ARROW -> VisionFeaturePack.enabled(5);
            case LYRICS -> false; // Kept as a config key; lyrics now live in the world.
            case KILL -> VisionExtendedFeatures.enabled(1);
            case TAB -> VisionTabHeads.enabled;
            case SOCIAL -> VisionExtendedFeatures.enabled(5);
            case ROCKET -> VisionAdvanced.rocketTimer;
            case SHIELD -> CombatModule.SHIELD.active();
            case EFFECTS -> CombatModule.EFFECTS.active();
            case MACE -> CombatModule.MACE.active();
            case KEYS -> CombatModule.KEYS.active();
            case FPS -> CombatModule.FPS.active();
            case TOTEMS -> CombatModule.TOTEMS.active();
            case TOTEM_WARNING -> CombatModule.TOTEM_WARNING.active();
            case ARMOR_WARNING -> CombatModule.ARMOR_WARNING.active();
            case COMBO -> CombatModule.COMBO.active();
            case RECAP -> CombatModule.RECAP.active();
        };
    }

    // Actual HUD panels take precedence over placeholders for effects that are
    // currently inactive. Leave the vanilla input line and its clicks alone.
    private static Widget pick(double mx,double my,int w,int h){
        if(my>=h-16)return null;
        Widget candidate=null;
        for(Widget id:Widget.values()){
            if(!shown(id)||!get(id,w,h).contains(mx,my))continue;
            if(candidate==null||drawn.contains(id)||!drawn.contains(candidate))candidate=id;
        }
        return candidate;
    }

    private static void renderEditor(GuiGraphics g,int mouseX,int mouseY) {
        Minecraft mc=Minecraft.getInstance();
        if(mc.player==null||mc.level==null||!VisionModClient.enabled)return;
        int screenW=g.guiWidth(),screenH=g.guiHeight();
        Widget selected=dragging!=null?dragging:pick(mouseX,mouseY,screenW,screenH);
        for(Widget id:Widget.values()){
            if(!shown(id))continue;
            Bounds b=get(id,screenW,screenH);
            if(b.y()>=screenH-16)continue;
            int color=id==dragging?0xFFE8B6FF:id==selected?0xFF81E6DD:drawn.contains(id)?0xAA888DB0:0x557A83AA;
            int bottom=Math.min(screenH-16,b.y()+b.height());
            g.fill(b.x()-2,b.y()-2,b.x()+b.width()+2,b.y(),color);
            g.fill(b.x()-2,bottom,b.x()+b.width()+2,bottom+2,color);
            g.fill(b.x()-2,b.y(),b.x(),bottom,color);
            g.fill(b.x()+b.width(),b.y(),b.x()+b.width()+2,bottom,color);
        }
        String hint="ЛКМ · двигать   Колесо · размер   ПКМ · сброс";
        if(selected!=null){
            String name=selected.label+"  "+Math.round(selected.scale*100)+"%";
            hint=VisionFonts.width(mc.font,name+"    "+hint)<=screenW-16?name+"    "+hint:name+"   ·   Колесо меняет размер";
        }
        int half=VisionFonts.width(mc.font,hint)/2+6;
        VisionHudTheme.round(g,screenW/2-half,0,half*2,13,3,0xF5121828);
        VisionFonts.centered(g,mc.font,hint,screenW/2,3,0xFF9AE7EF);
    }

    static boolean resize(double mx,double my,double delta){
        if(delta==0)return false;
        Minecraft mc=Minecraft.getInstance();
        int w=mc.getWindow().getGuiScaledWidth(),h=mc.getWindow().getGuiScaledHeight();
        if(!chatOpen(mc)||mc.player==null||mc.level==null)return false;
        Widget id=dragging!=null?dragging:pick(mx,my,w,h);
        if(id==null)return false;
        Bounds b=get(id,w,h);
        int limit=Math.min(250,(int)(100*Math.min(w/(double)id.baseW,h/(double)id.baseH)));
        int next=Math.clamp(id.percent+(delta>0?10:-10),50,Math.max(50,limit));
        if(next==id.percent)return true;
        id.percent=next;
        float factor=next/(100f*id.scale);
        int nw=Math.round(id.baseW*next/100f),nh=Math.round(id.baseH*next/100f);
        id.moved=true;
        id.xRatio=Math.clamp((float)(mx-(mx-b.x)*factor)/Math.max(1,w-nw),0f,1f);
        id.yRatio=Math.clamp((float)(my-(my-b.y)*factor)/Math.max(1,h-nh),0f,1f);
        Bounds changed=place(id,b.x,b.y,id.baseW,id.baseH);
        if(dragging==id){gripX=mx-changed.x;gripY=my-changed.y;}
        save();
        return true;
    }

    private static boolean begin(MouseButtonEvent e) {
        if(e.button()!=GLFW.GLFW_MOUSE_BUTTON_LEFT&&e.button()!=GLFW.GLFW_MOUSE_BUTTON_RIGHT)return false;
        Minecraft mc=Minecraft.getInstance();
        if(mc.player==null||mc.level==null)return false;
        Widget id=pick(e.x(),e.y(),mc.getWindow().getGuiScaledWidth(),mc.getWindow().getGuiScaledHeight());
        if(id==null)return false;
        if(e.button()==GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            id.moved=false;id.percent=100;
            id.w=id.h=0;
            save();
            return true;
        }
        dragging=id;
        gripX=e.x()-id.x;gripY=e.y()-id.y;
        initiated=true;
        return true;
    }
    private static boolean drag(MouseButtonEvent e){
        if(dragging==null || e.button()!=GLFW.GLFW_MOUSE_BUTTON_LEFT)return false;
        Minecraft mc=Minecraft.getInstance();
        int w=mc.getWindow().getGuiScaledWidth(),h=mc.getWindow().getGuiScaledHeight();
        int usableW=Math.max(1,w-dragging.w),usableH=Math.max(1,h-dragging.h);
        int xx=(int)Math.round(Math.max(0,Math.min(usableW,e.x()-gripX)));
        int yy=(int)Math.round(Math.max(0,Math.min(Math.min(usableH,h-22),e.y()-gripY)));
        dragging.moved=true;
        dragging.xRatio=xx/(float)usableW; dragging.yRatio=yy/(float)usableH;
        dragging.x=xx;dragging.y=yy;
        return true;
    }
    private static boolean release(MouseButtonEvent e) {
        if(dragging==null || e.button()!=GLFW.GLFW_MOUSE_BUTTON_LEFT)return false;
        // Click without motion can still select an overlay; no unwanted reset.
        dragging=null;
        if(initiated){save();initiated=false;}
        return true;
    }
    private static void load(){
        Properties p=new Properties();
        if(!Files.isRegularFile(CONFIG))return;
        try(InputStream in=Files.newInputStream(CONFIG)){
            p.load(in);
            for(Widget id:Widget.values()){
                String prefix=id.name().toLowerCase(java.util.Locale.ROOT)+".";
                try{id.percent=Math.clamp(Integer.parseInt(p.getProperty(prefix+"size","100")),50,250);}
                catch(NumberFormatException ignored){id.percent=100;}
                if(!Boolean.parseBoolean(p.getProperty(prefix+"moved","false")))continue;
                float x=Float.parseFloat(p.getProperty(prefix+"x","0"));
                float y=Float.parseFloat(p.getProperty(prefix+"y","0"));
                if(Float.isFinite(x)&&Float.isFinite(y)&&x>=0&&x<=1&&y>=0&&y<=1) {
                    id.moved=true;id.xRatio=x;id.yRatio=y;
                }
            }
        }catch(Exception ex){System.err.println("[VisionMod] HUD layout load: "+ex);}
    }
    private static void save(){
        Properties p=new Properties();
        for(Widget id:Widget.values()){
            String prefix=id.name().toLowerCase(java.util.Locale.ROOT)+".";
            p.setProperty(prefix+"size",Integer.toString(id.percent));
            p.setProperty(prefix+"moved",Boolean.toString(id.moved));
            p.setProperty(prefix+"x",Float.toString(id.xRatio));
            p.setProperty(prefix+"y",Float.toString(id.yRatio));
        }
        try{
            Files.createDirectories(CONFIG.getParent());
            try(OutputStream out=Files.newOutputStream(CONFIG)) {
                p.store(out,"VisionMod HUD positions; editable while chat is open");
            }
        }catch(Exception ex){System.err.println("[VisionMod] HUD layout save: "+ex);}
    }
    public static void reset() {
        for(Widget id:Widget.values()){id.moved=false;id.percent=100;id.w=0;id.h=0;}
        save();
    }
}
