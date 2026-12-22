package com.visionmod;

import com.google.gson.Gson;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Local pins only. Saved separately from shareable Vision profiles. */
final class VisionWaypoints {
    record Pin(String name,int x,int y,int z,int rgb,boolean visible,boolean death){
        Pin(String name,int x,int y,int z,int rgb,boolean visible){
            this(name,x,y,z,rgb,visible,false);
        }
        Pin {
            name=name.strip().replaceAll("[\\p{Cntrl}§]","");
            if(name.isBlank()||name.length()>32||Math.abs((long)x)>30_000_000||Math.abs((long)z)>30_000_000||
                    Math.abs((long)y)>20_000_000)throw new IllegalArgumentException("Проверь название и координаты");
            rgb|=0xFF000000;
        }
        Vec3 center(){return new Vec3(x+.5,y+.5,z+.5);}
        Pin flip(){return new Pin(name,x,y,z,rgb,!visible,death);}
    }
    private static final Gson JSON=new Gson();
    private static List<Pin> pins=List.of();
    private static ClientLevel level;
    private static Path file;
    private static String issue="";
    private VisionWaypoints(){}
    static void init(){
        ClientTickEvents.END_CLIENT_TICK.register(VisionWaypoints::sync);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("visionmod","waypoints"),(g,t)->render(g));
    }
    static void sync(Minecraft mc){
        if(level==mc.level)return;
        level=mc.level;pins=List.of();file=null;issue="";
        if(level==null)return;
        var local=mc.getSingleplayerServer();
        var remote=mc.getCurrentServer();
        if(local==null && remote==null){level=null;issue="Нет данных о мире";return;}
        String world=local!=null?"local/"+local.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize():
            "server/"+remote.ip.toLowerCase(Locale.ROOT);
        String scope=world+"\n"+level.dimension().identifier();
        file=FabricLoader.getInstance().getConfigDir().resolve("visionmod/waypoints")
            .resolve(UUID.nameUUIDFromBytes(scope.getBytes(StandardCharsets.UTF_8))+".json");
        reload();
    }
    static void reload(){
        try{
            if(Files.exists(file)){
                if(Files.size(file)>1_000_000)throw new IOException();
                pins=List.of(JSON.fromJson(Files.readString(file),Pin[].class));
            }else pins=List.of();
        }catch(IOException|RuntimeException ex){file=null;issue="Не удалось прочитать точки";pins=List.of();}
    }
    static List<Pin> all(){return pins;}
    static String issue(){return issue;}
    static Path scope(){return file;}
    static boolean change(Path expected,int i,Pin pin){
        if(file==null||!file.equals(expected)||level!=Minecraft.getInstance().level)return false;
        var next=new ArrayList<>(pins);
        if(i<0 && pin!=null)next.add(pin);
        else if(i<0||i>=next.size())return false;
        else if(pin==null)next.remove(i);
        else next.set(i,pin);
        try{
            String json=JSON.toJson(next);
            if(json.getBytes(StandardCharsets.UTF_8).length>1_000_000)return false;
            Files.createDirectories(file.getParent());
            Path tmp=Files.createTempFile(file.getParent(),"pins-",".tmp");
            try{
                Files.writeString(tmp,json);
                try{Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
                catch(AtomicMoveNotSupportedException ex){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}
            }finally{Files.deleteIfExists(tmp);}
            pins=List.copyOf(next);return true;
        }catch(IOException ex){return false;}
    }
    private static void render(GuiGraphics g){
        Minecraft mc=Minecraft.getInstance();
        if(!VisionModClient.enabled||(!VisionAdvanced.waypoints&&!CombatModule.DEATH.active())||mc.player==null||level!=mc.level||
            !VisionHudLayout.hudVisible(mc)||pins.isEmpty())return;
        var camera=mc.gameRenderer.getMainCamera();
        Vec3 forward=Vec3.directionFromRotation(camera.xRot(),camera.yRot());
        var used=new ArrayList<HudPacking.Rect>();
        int w=g.guiWidth(),h=g.guiHeight();
        for(Pin pin:pins){
            if(!pin.visible||(!VisionAdvanced.waypoints&&!(pin.death&&CombatModule.DEATH.active())))continue;
            Vec3 point=pin.center();
            if(point.subtract(camera.position()).dot(forward)<.1)continue;
            Vec3 clip=mc.gameRenderer.projectPointToScreen(point);
            if(!(Math.abs(clip.x)<=1&&Math.abs(clip.y)<=1))continue;
            int x=(int)((clip.x+1)*w*.5),y=(int)((1-clip.y)*h*.5);
            String dist=Math.round(mc.player.position().distanceTo(point))+" м";
            int nameWidth=Math.min(VisionFonts.width(mc.font,pin.name),Math.min(126,w/3));
            int width=nameWidth+VisionFonts.width(mc.font,dist)+19;
            int left=Math.clamp(x-width/2,2,w-width-2),top=Math.clamp(y-24,3,h-19);
            HudPacking.Rect box=new HudPacking.Rect(left,top,width,16);
            for(int n=0;n<4 && used.stream().anyMatch(box::overlaps);n++){
                top-=21;box=new HudPacking.Rect(left,top,width,16);
            }
            for(int i=-2;i<=2;i++)g.fill(x-2+Math.abs(i),y+i,x+3-Math.abs(i),y+i+1,pin.rgb);
            if(top<2||used.stream().anyMatch(box::overlaps))continue;
            used.add(box);
            VisionHudTheme.panel(g,left,top,width,16,pin.rgb);
            VisionFonts.fit(g,mc.font,pin.name,left+6,top+4,nameWidth,VisionHudTheme.TEXT);
            int tint=VisionGeometry.blendRgb(pin.rgb,VisionHudTheme.TEXT,.35f);
            VisionFonts.draw(g,mc.font,dist,left+13+nameWidth,top+4,tint);
        }
    }
}
