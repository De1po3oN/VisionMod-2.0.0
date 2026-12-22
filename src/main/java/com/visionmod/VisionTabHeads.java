package com.visionmod;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.client.multiplayer.PlayerInfo;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Optional TAB heads side panel, showing genuine cached player skin head
 * textures without downloading skins separately. Bounded to 12 entries.
 * The vanilla TAB list is never replaced or modified.
 */
public final class VisionTabHeads {
    private static final Path CONFIG=FabricLoader.getInstance().getConfigDir()
        .resolve("visionmod/tab-heads.properties");
    public static boolean enabled=false;
    private VisionTabHeads(){}

    public static void init(){
        load();
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(
            "visionmod","tab_heads"),(g,tick)->{
            Minecraft mc=Minecraft.getInstance();
            if(!VisionModClient.enabled || !enabled || mc.player==null ||
                mc.getConnection()==null || !VisionHudLayout.hudVisible(mc) ||
                (!mc.options.keyPlayerList.isDown()&&!VisionHudLayout.chatOpen(mc)))return;
            // TAB is only open on key hold. Draw a compact supplementary panel
            // left of the native tab list; never alter its HUD/layout.
            var infos=mc.getConnection().getOnlinePlayers();
            int max=Math.min(12,infos.size());
            if(max==0)return;
            int width=74,measured=0;
            for(PlayerInfo info:infos){
                width=Math.max(width,VisionFonts.width(mc.font,info.getProfile().name())+29);
                if(++measured==max)break;
            }
            try(var pos=VisionHudLayout.draw(g,VisionHudLayout.Widget.TAB,12,12,Math.min(width,124),20+max*14)){
                int w=pos.width();
                VisionHudTheme.panel(g,0,0,w,pos.height(),VisionMenuTheme.PURPLE);
                VisionFonts.draw(g,mc.font,"Игроки",7,5,VisionHudTheme.SUBTLE);
                String total=Integer.toString(infos.size());
                VisionFonts.draw(g,mc.font,total,w-7-VisionFonts.width(mc.font,total),5,VisionHudTheme.TEXT);
                int index=0;
                for(PlayerInfo info:infos){
                    if(index>=max)break;
                    int py=17+index*14;
                    PlayerFaceRenderer.draw(g,info.getSkin(),7,py,10);
                    VisionFonts.fit(g,mc.font,info.getProfile().name(),22,py+1,w-29,VisionHudTheme.TEXT);
                    index++;
                }
            }
        });
    }
    public static void toggle(){enabled=!enabled;save();}
    public static void load(){
        if(!Files.isRegularFile(CONFIG))return;
        Properties p=new Properties();
        try(InputStream in=Files.newInputStream(CONFIG)){
            p.load(in);enabled=Boolean.parseBoolean(p.getProperty("enabled","false"));
        }catch(Exception e){System.err.println("[VisionMod] Tab Heads config: "+e);}
    }
    public static void save(){
        Properties p=new Properties();p.setProperty("enabled",Boolean.toString(enabled));
        try{Files.createDirectories(CONFIG.getParent());
            try(OutputStream out=Files.newOutputStream(CONFIG)){p.store(out,"TAB heads overlay");}
        }catch(Exception e){System.err.println("[VisionMod] Tab Heads save: "+e);}
    }
}
