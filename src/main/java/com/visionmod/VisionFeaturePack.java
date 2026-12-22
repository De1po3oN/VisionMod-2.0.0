package com.visionmod;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.phys.Vec3;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

/**
 * Vision 2.0's lightweight ORIGINAL HUD features.
 *
 * Not a port of the proprietary Fading Light classes or their resources.
 * All options are off by default. Nearby-entity scans happen at most every ten
 * client ticks and no persistent per-entity allocations are retained.
 */
public final class VisionFeaturePack {
    public static final String[] NAMES = {
        "Aspect Bars", "Armor Colorful", "Target Health", "Hit Range",
        "TNT Indicator", "Arrow Names", "Hit Pulse", "Blood Hit"
    };
    private static final Path CONFIG = FabricLoader.getInstance().getConfigDir()
        .resolve("visionmod/features-2.properties");
    private static final boolean[] ENABLED = new boolean[NAMES.length];
    private static int ticks;
    private static int nearestTnt = -1;
    private static int nearestArrow = -1;
    private static int hitPulse;
    private static int lastHitSequence;
    private static LivingEntity viewed;
    private static int targetGrace,viewedId=-1;
    private static float shownHealth,damageHealth;
    private static long lastFrame;

    private VisionFeaturePack() { }

    public static int count() { return NAMES.length; }
    public static boolean enabled(int i) { return i >= 0 && i < ENABLED.length && ENABLED[i]; }
    public static void toggle(int i) {
        if (i < 0 || i >= ENABLED.length) return;
        ENABLED[i] = !ENABLED[i];
        save();
    }
    public static void init() {
        load();
        ClientTickEvents.END_CLIENT_TICK.register(VisionFeaturePack::tick);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("visionmod", "feature_pack"),
            (g, tracker) -> render(g));
    }

    static LivingEntity viewedTarget() {
        return viewed != null && viewed.isAlive() && !viewed.isInvisible() ? viewed : null;
    }

    private static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            viewed=null;targetGrace=0;viewedId=-1;
            ticks = 0;
            nearestTnt = -1;
            nearestArrow = -1;
            lastHitSequence = VisionCombatTracker.hitSequence();
            hitPulse = 0;
            return;
        }
        if (!VisionModClient.enabled) {
            viewed=null;targetGrace=0;nearestTnt=nearestArrow=-1;hitPulse=0;
            lastHitSequence=VisionCombatTracker.hitSequence();return;
        }
        LivingEntity target = VisionCombatTracker.crosshairTarget(mc);
        if (target != null) {
            viewed = target;
            targetGrace = 12;
        } else if (viewedTarget() != null && targetGrace > 0) {
            targetGrace--;
        } else {
            viewed = null;
        }
        if (hitPulse > 0) hitPulse--;
        // Fire exactly once per client-observed hurt event after our own attack,
        // even when crosshair has moved away by the time the target reacts.
        int sequence = VisionCombatTracker.hitSequence();
        if (sequence != lastHitSequence) {
            lastHitSequence = sequence;
            if (ENABLED[6] || ENABLED[7]) hitPulse = 8;
        }
        if ((!ENABLED[6] && !ENABLED[7]) || !VisionCombatTracker.hitVisible()) hitPulse = 0;

        // Avoid scanning the player-dense world every rendered frame.
        if (++ticks < 10) return;
        ticks = 0;
        nearestTnt = -1;
        nearestArrow = -1;
        if (!ENABLED[4] && !ENABLED[5]) return;
        double tntDist = Double.MAX_VALUE, arrowDist = Double.MAX_VALUE;
        List<Entity> nearby = mc.level.getEntitiesOfClass(Entity.class,
            mc.player.getBoundingBox().inflate(32.0),
            e -> e.isAlive() && !e.isInvisible() && (e.getType() == EntityType.TNT ||
                e.getType() == EntityType.ARROW || e.getType() == EntityType.SPECTRAL_ARROW));
        for (Entity entity : nearby) {
            double d = entity.distanceToSqr(mc.player);
            if (ENABLED[4] && entity.getType() == EntityType.TNT && d < tntDist) {
                tntDist = d;
                nearestTnt = entity.getId();
            }
            if (ENABLED[5] && (entity.getType() == EntityType.ARROW ||
                entity.getType() == EntityType.SPECTRAL_ARROW) && d < arrowDist) {
                arrowDist = d;
                nearestArrow = entity.getId();
            }
        }
    }

    private static void render(GuiGraphics g) {
        Minecraft mc=Minecraft.getInstance();
        if(!VisionModClient.enabled||mc.level==null||mc.player==null||!VisionHudLayout.hudVisible(mc))return;
        int w=g.guiWidth(),h=g.guiHeight();
        long now=System.nanoTime();float seconds=lastFrame==0?.016f:(now-lastFrame)/1_000_000_000f;lastFrame=now;
        if(ENABLED[0]){
            int bar=Math.max(0,(int)Math.round((h-w/2.39)/2));
            if(bar>0){g.fill(0,0,w,bar,0xF0000000);g.fill(0,h-bar,w,h,0xF0000000);
                g.fill(0,bar-1,w,bar,0xFF242536);g.fill(0,h-bar,w,h-bar+1,0xFF242536);}
        }
        boolean editing=VisionHudLayout.chatOpen(mc);
        LivingEntity selected=viewedTarget();
        if((ENABLED[2]||ENABLED[3])&&(selected!=null||editing))drawTarget(g,mc,selected,seconds);
        if(ENABLED[4]){
            Entity e=nearestTnt<0?null:mc.level.getEntity(nearestTnt);
            if(e instanceof PrimedTnt tnt&&tnt.isAlive()&&!tnt.isInvisible())drawTnt(g,mc,tnt);
            else if(editing)drawTnt(g,mc,null);
        }
        if(ENABLED[5]){
            Entity arrow=nearestArrow<0?null:mc.level.getEntity(nearestArrow);
            if(arrow!=null&&arrow.isAlive()&&!arrow.isInvisible()){
                var camera=mc.gameRenderer.getMainCamera();
                Vec3 toward=arrow.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)).add(0,.35,0);
                double depth=toward.subtract(camera.position()).dot(Vec3.directionFromRotation(camera.xRot(),camera.yRot()));
                if(camera.isInitialized()&&depth>.3&&depth<32){
                    Vec3 clip=mc.gameRenderer.projectPointToScreen(toward);
                    if(Math.abs(clip.x)<=1&&Math.abs(clip.y)<=1)
                        drawArrow(g,mc,arrow.getName().getString(),(int)((clip.x+1)*w*.5),(int)((1-clip.y)*h*.5));
                }
            }else if(editing)drawArrow(g,mc,"Стрела",w/2+85,h/2+5);
        }
        if(hitPulse>0&&VisionCombatTracker.hitVisible()&&(ENABLED[6]||ENABLED[7])){
            float progress=EffectMath.unit((8-hitPulse+mc.getDeltaTracker().getGameTimeDeltaPartialTick(false))/8f);
            int alpha=(int)(220*EffectMath.fade(progress));
            if(ENABLED[6]){
                int radius=6+(int)(EffectMath.ease(progress)*10),color=VisionGeometry.withAlpha(VisionTools2.hitColor(),alpha);
                for(int sx=-1;sx<=1;sx+=2)for(int sy=-1;sy<=1;sy+=2)for(int k=0;k<5;k++){
                    int xx=w/2+sx*(radius+k),yy=h/2+sy*(radius+k);
                    g.fill(xx,yy,xx+2,yy+2,color);
                }
            }
            if(ENABLED[7])for(int layer=0;layer<10;layer++){
                int edge=layer*4,opacity=(int)((10-layer)*2.1*EffectMath.fade(progress));
                int c=VisionGeometry.withAlpha(0xFFD83870,opacity);
                g.fill(edge,edge,w-edge,edge+4,c);g.fill(edge,h-edge-4,w-edge,h-edge,c);
                g.fill(edge,edge+4,edge+4,h-edge-4,c);g.fill(w-edge-4,edge+4,w-edge,h-edge-4,c);
            }
        }
    }

    private static String tenths(double n){
        long rounded=Math.round(n*10);
        return rounded/10+","+rounded%10;
    }

    private static void drawTarget(GuiGraphics g,Minecraft mc,LivingEntity target,float seconds){
        boolean health=ENABLED[2];
        int width=health?140:120,height=health?32:22;
        int accent=VisionTools2.hitColor();
        try(var b=VisionHudLayout.draw(g,VisionHudLayout.Widget.TARGET,
                (g.guiWidth()-width)/2,g.guiHeight()/2+30,width,height)){
            VisionHudTheme.panel(g,0,0,width,height,accent);
            if(target instanceof AbstractClientPlayer player){
                PlayerFaceRenderer.draw(g,player.getSkin(),6,height/2-8,16);
            }else{
                // A small reticle for non-player targets, including the chat preview.
                int tint=VisionGeometry.withAlpha(VisionHudTheme.soften(accent),215);
                for(int dx=-1;dx<=1;dx+=2)for(int dy=-1;dy<=1;dy+=2){
                    int x=13+dx*6,y=height/2+dy*6;
                    int left=dx<0?x:x-3,top=dy<0?y:y-3;
                    g.fill(left,y,left+4,y+1,tint);
                    g.fill(x,top,x+1,top+4,tint);
                }
                VisionHudTheme.round(g,12,height/2-1,3,3,1,VisionHudTheme.TEXT);
            }
            int labelY=health?5:7;
            int right=width-7;
            if(ENABLED[3]){
                String range=target==null?"— м":tenths(Math.sqrt(target.distanceToSqr(mc.player)))+" м";
                int rangeX=right-VisionFonts.width(mc.font,range);
                VisionFonts.draw(g,mc.font,range,rangeX,labelY,0xEDC4BDD9);
                right=rangeX-6;
            }
            VisionHudTheme.text(g,mc.font,target==null?"Цель":target.getName().getString(),28,labelY,right-28,VisionHudTheme.TEXT);
            if(!health)return;
            float hp=target==null?0:Math.max(0,target.getHealth());
            float max=target==null?1:Math.max(1,target.getMaxHealth());
            if(target!=null){
                if(viewedId!=target.getId()){viewedId=target.getId();shownHealth=damageHealth=hp;}
                shownHealth=VisionAppearance.animations?EffectMath.smooth(shownHealth,hp,seconds):hp;
                damageHealth=VisionAppearance.animations?EffectMath.smooth(damageHealth,hp,seconds*.3f):hp;
            }
            String label=target==null?"— HP":tenths(hp)+" / "+Math.round(max)+" HP";
            int textWidth=Math.min(77,VisionFonts.width(mc.font,label));
            int meterWidth=width-41-textWidth;
            VisionHudTheme.meter(g,28,20,meterWidth,3,target==null?0:damageHealth/max,0xFFA38EA9);
            if(target!=null)VisionHudTheme.round(g,28,20,Math.round(meterWidth*EffectMath.unit(shownHealth/max)),3,1,VisionHudTheme.MINT);
            VisionHudTheme.text(g,mc.font,label,width-7-textWidth,17,textWidth,VisionHudTheme.MINT);
        }
    }

    private static void drawTnt(GuiGraphics g,Minecraft mc,PrimedTnt tnt){
        float fuse=tnt==null?0:Math.max(0,tnt.getFuse()-mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
        int tint=tnt!=null&&fuse<20?VisionHudTheme.ROSE:0xF3E2B988;
        String timer=tnt==null?"— с":tenths(fuse/20)+" с";
        String distance=tnt==null?"— м":tenths(Math.sqrt(tnt.distanceToSqr(mc.player)))+" м";
        int timerWidth=Math.max(26,VisionFonts.width(mc.font,timer));
        int width=45+timerWidth+Math.max(28,VisionFonts.width(mc.font,distance));
        try(var b=VisionHudLayout.draw(g,VisionHudLayout.Widget.TNT,(g.guiWidth()-width)/2,16,width,23)){
            VisionHudTheme.panel(g,0,0,width,b.height(),tint);
            VisionFonts.draw(g,mc.font,"TNT",7,5,tint);
            VisionFonts.draw(g,mc.font,timer,32,5,VisionHudTheme.TEXT);
            VisionFonts.draw(g,mc.font,distance,width-7-VisionFonts.width(mc.font,distance),5,VisionHudTheme.SUBTLE);
            VisionHudTheme.meter(g,7,16,width-14,2,fuse/80,tint);
        }
    }

    private static void drawArrow(GuiGraphics g,Minecraft mc,String name,int x,int y){
        String label="➜ "+name;
        int width=Math.min(128,VisionFonts.width(mc.font,label)+12);
        if(x<width/2||x>g.guiWidth()-width/2||y<17||y>g.guiHeight()-20)return;
        try(var b=VisionHudLayout.draw(g,VisionHudLayout.Widget.ARROW,x-width/2,y-17,width,16)){
            VisionHudTheme.panel(g,0,0,width,b.height(),VisionMenuTheme.CYAN);
            VisionHudTheme.text(g,mc.font,label,6,4,width-12,0xEBD1CEE7);
        }
    }

    private static void load() {
        if (!Files.isRegularFile(CONFIG)) return;
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(CONFIG)) {
            p.load(in);
            for (int i = 0; i < ENABLED.length; i++)
                ENABLED[i] = Boolean.parseBoolean(p.getProperty("feature." + i, "false"));
        } catch (Exception ex) {
            System.err.println("[VisionMod] FeaturePack settings read failed: " + ex);
        }
    }
    private static void save() {
        Properties p = new Properties();
        for (int i = 0; i < ENABLED.length; i++)
            p.setProperty("feature." + i, Boolean.toString(ENABLED[i]));
        try {
            Files.createDirectories(CONFIG.getParent());
            try (OutputStream out = Files.newOutputStream(CONFIG)) {
                p.store(out, "Vision Mod 2.0: independent HUD features (all optional)");
            }
        } catch (Exception ex) {
            System.err.println("[VisionMod] FeaturePack settings save failed: " + ex);
        }
    }
}
