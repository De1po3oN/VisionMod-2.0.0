package com.visionmod;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

import static com.visionmod.CombatModule.*;

/** Observes the client's damage events. Nothing here changes movement, attacks or inventory. */
public final class VisionCombatHud {
    private static final int RED=0xFFFF7F87;
    private static final DateTimeFormatter STAMP=DateTimeFormatter.ofPattern("dd.MM HH:mm:ss");
    private record Pending(LivingEntity victim,float health,int tick,int series){}
    private record NumberAt(Vec3 position,String label,int start,boolean lethal,int side){}
    private record Bearing(double angle,int start){}
    private record Opponent(int id, UUID uuid, String name,int tick){}
    record Summary(String cause,String health,String dealt){}
    private static final Map<Integer,Pending> pending=new HashMap<>();
    private static final Map<UUID,Float> dealt=new HashMap<>();
    private static final List<NumberAt> numbers=new ArrayList<>();
    private static final List<Bearing> bearings=new ArrayList<>();
    private static LocalPlayer player;
    private static ClientLevel level;
    private static int now,lastCombat,combo,lastHit,series,recapUntil,side=1;
    private static UUID comboTarget;
    private static Opponent opponent;
    private static Summary recap;
    private static boolean died;
    private VisionCombatHud(){}

    static void init(){
        ClientTickEvents.END_CLIENT_TICK.register(VisionCombatHud::tick);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("visionmod","combat_hud"),
            (g,t)->render(g,t.getGameTimeDeltaPartialTick(false)));
        ScreenEvents.AFTER_INIT.register((mc,screen,w,h)->{
            if(screen instanceof DeathScreen)ScreenEvents.afterRender(screen).register((s,g,x,y,t)->{
                if(RECAP.active()&&recap!=null&&!mc.options.hideGui)drawRecap(g,mc,true);
            });
        });
    }

    private static void resetFight(){
        pending.clear();dealt.clear();numbers.clear();bearings.clear();
        combo=0;comboTarget=null;opponent=null;series++;
    }

    static void clear(){
        resetFight();player=null;level=null;died=false;now=0;recap=null;
        VisionStatsHud.clear();VisionWarnings.clear();
    }

    private static boolean ready(Minecraft mc){
        if(!VisionModClient.enabled||mc.level==null||mc.player==null)return false;
        if(level!=mc.level||player!=mc.player){
            resetFight();
            if(died)recapUntil=now+160;
            else if(level!=mc.level)recap=null;
            level=mc.level;player=mc.player;died=false;
        }
        return true;
    }

    private static void tick(Minecraft mc){
        if(!ready(mc)){if(player!=null)clear();return;}
        if(mc.isPaused())return;
        now++;
        VisionStatsHud.tick(mc);
        VisionWarnings.tick(mc);
        if(!died && player.isDeadOrDying())recordDeath(mc,"");
        if(died && player.isAlive() && !(mc.screen instanceof DeathScreen)){
            died=false;recapUntil=now+160;
        }
        if(!RECAP.active()||(!died&&now>recapUntil))recap=null;
        if(!DAMAGE.active())numbers.clear();
        else numbers.removeIf(n->now-n.start>=22);
        if(!DIRECTION.active())bearings.clear();
        else bearings.removeIf(b->now-b.start>=20*Setting.DIRECTION.value);
        if(!COMBO.active()||now-lastHit>=20*Setting.COMBO.value)combo=0;
        if(!RECAP.active()||now-lastCombat>300){dealt.clear();opponent=null;}
        if(!pending.isEmpty())pending.values().removeIf(p->now-p.tick>8||p.victim.isRemoved());
    }

    // The damage packet identifies the attacker, but carries no amount. Pair it
    // with the next observed HP loss for that exact entity, never a click or hurt pose.
    public static void damage(ClientboundDamageEventPacket pkt){
        if(!(DAMAGE.active()||COMBO.active()||RECAP.active()||DIRECTION.active()))return;
        Minecraft mc=Minecraft.getInstance();
        if(!ready(mc)||player.isSpectator()||died)return;
        if(pkt.entityId()==player.getId()){
            incoming(pkt);
            return;
        }
        if(!(DAMAGE.active()||COMBO.active()||RECAP.active()))return;
        int id=pkt.entityId();
        pending.remove(id);
        if(pkt.sourceCauseId()!=player.getId()&&pkt.sourceDirectId()!=player.getId())return;
        if(level.getEntity(id) instanceof LivingEntity victim && !victim.isInvisible()
            && victim.isAlive() && !victim.isSpectator() && pending.size()<64){
            pending.put(id,new Pending(victim,hp(victim),now,series));
        }
    }

    private static float hp(LivingEntity e){return e.getHealth()+e.getAbsorptionAmount();}
    private static String value(float n){
        long tenths=Math.round(n*10);
        return tenths==0&&n>0?"<0,1":tenths%10==0?""+tenths/10:tenths/10+","+tenths%10;
    }

    public static void healthChanged(int id){
        if(pending.isEmpty())return;
        var hit=pending.get(id);
        if(hit==null)return;
        var victim=hit.victim;
        if(!ready(Minecraft.getInstance())||level.getEntity(id)!=victim||victim.isInvisible())return;
        float delta=hit.health-hp(victim);
        if(delta==0)return;
        pending.remove(id);
        if(!Float.isFinite(delta)||delta<0||died)return;
        lastCombat=now;
        if(COMBO.active()&&hit.series==series){
            combo=victim.getUUID().equals(comboTarget)?combo+1:1;
            comboTarget=victim.getUUID();lastHit=now;
        }
        if(RECAP.active() && (dealt.size()<128||dealt.containsKey(victim.getUUID())))
            dealt.merge(victim.getUUID(),delta,Float::sum);
        if(DAMAGE.active()&&player.hasLineOfSight(victim)){
            if(numbers.size()>=24)numbers.removeFirst();
            Vec3 location=victim.position().add(0,victim.getBbHeight()+.28,0);
            side=-side;
            numbers.add(new NumberAt(location,"-"+value(delta),now,!victim.isAlive(),side));
        }
    }

    private static void incoming(ClientboundDamageEventPacket pkt){
        combo=0;series++;lastCombat=now;
        var source=level.getEntity(pkt.sourceCauseId());
        var direct=level.getEntity(pkt.sourceDirectId());
        if(source==null)source=direct;
        opponent=null;
        if(source!=null && source!=player && !source.isInvisible() && RECAP.active()){
            opponent=new Opponent(source.getId(),source.getUUID(),source.getName().getString(),now);
        }
        if(!DIRECTION.active())return;
        Vec3 origin=pkt.sourcePosition().orElse(source==null?null:source.position());
        if(origin==null||source==player)return;
        double dx=origin.x-player.getX(),dz=origin.z-player.getZ();
        if(dx*dx+dz*dz<.01)return;
        double angle=Math.atan2(-dx,dz);
        bearings.removeIf(b->Math.cos(b.angle-angle)>.96);
        if(bearings.size()>=5)bearings.removeFirst();
        bearings.add(new Bearing(angle,now));
    }

    public static void death(ClientboundPlayerCombatKillPacket pkt){
        Minecraft mc=Minecraft.getInstance();
        if(ready(mc)&&pkt.playerId()==player.getId())recordDeath(mc,pkt.message().getString());
    }

    private static void recordDeath(Minecraft mc,String message){
        if(died)return;
        died=true;
        if(RECAP.active()){
            String cause=message.isBlank()?"Причина неизвестна":message;
            String health="HP противника неизвестны";
            String damage="Урон за бой   "+value((float)dealt.values().stream().mapToDouble(Float::doubleValue).sum());
            if(opponent!=null && now-opponent.tick<=10){
                cause=opponent.name;
                if(level.getEntity(opponent.id) instanceof LivingEntity e && e.getUUID().equals(opponent.uuid))
                    health="Осталось   "+value(hp(e))+" HP";
                damage="Твой урон   "+value(dealt.getOrDefault(opponent.uuid,0f));
            }
            recap=new Summary(cause,health,damage);
            recapUntil=now+160;
        }
        if(DEATH.active()){
            VisionWaypoints.sync(mc);
            var pos=player.blockPosition();
            var pin=new VisionWaypoints.Pin("Смерть · "+STAMP.format(LocalDateTime.now()),
                pos.getX(),pos.getY(),pos.getZ(),RED,true,true);
            boolean saved=VisionWaypoints.change(VisionWaypoints.scope(),-1,pin);
            mc.gui.getChat().addMessage(Component.literal(pin.name()+"  ·  "+pos.toShortString()+
                (saved?"":"  ·  Не удалось сохранить точку")));
        }
        resetFight();
    }

    static int combo(){return combo;}
    static int numberCount(){return numbers.size();}
    static int directionCount(){return bearings.size();}
    static Summary summary(){return recap;}

    private static void render(GuiGraphics g,float partial){
        Minecraft mc=Minecraft.getInstance();
        if(!VisionModClient.enabled||mc.level==null||mc.level!=level||mc.player==null
            ||mc.player!=player||!VisionHudLayout.hudVisible(mc)||player.isSpectator())return;
        if(DAMAGE.active()&&!numbers.isEmpty())drawNumbers(g,mc,partial);
        if(DIRECTION.active()&&!bearings.isEmpty())drawDirections(g,mc,partial);
        if(COMBO.active()&&(combo>0||VisionHudLayout.chatOpen(mc)))drawCombo(g,mc,partial);
        if(RECAP.active()&&(recap!=null||VisionHudLayout.chatOpen(mc)))drawRecap(g,mc,false);
        VisionWarnings.render(g,partial);
        VisionStatsHud.render(g,partial);
    }

    private static void drawNumbers(GuiGraphics g,Minecraft mc,float partial){
        var camera=mc.gameRenderer.getMainCamera();
        Vec3 facing=Vec3.directionFromRotation(camera.xRot(),camera.yRot());
        for(var n:numbers){
            float age=(now-n.start+partial)/22f;
            Vec3 at=n.position.add(0,age*.62,0);
            if(at.subtract(camera.position()).dot(facing)<.1)continue;
            Vec3 clip=mc.gameRenderer.projectPointToScreen(at);
            if(!(Math.abs(clip.x)<1 && Math.abs(clip.y)<1))continue;
            if(level.clip(new ClipContext(camera.position(),at,ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,player)).getType()!=HitResult.Type.MISS)continue;
            float x=(float)((clip.x+1)*g.guiWidth()*.5),y=(float)((1-clip.y)*g.guiHeight()*.5);
            int alpha=Math.clamp((int)((1-age)*355),0,202);
            if(alpha<5)continue;
            float scale=Setting.NUMBERS.value*.0075f;
            int w=VisionFonts.width(mc.font,n.label);
            // Stagger successive hits on opposite sides, clear of the crosshair.
            float margin=scale*(w/2f+5);
            x=Math.clamp(x+n.side*(margin+8+age*7),margin,g.guiWidth()-margin);
            g.pose().pushMatrix();
            g.pose().translate(x,y);
            g.pose().scale(scale,scale);
            VisionHudTheme.floating(g,mc.font,n.label,-w/2,-4,
                VisionGeometry.withAlpha(n.lethal?0xFFEAC39D:0xFFF5B8B8,alpha));
            g.pose().popMatrix();
        }
    }

    private static void drawDirections(GuiGraphics g,Minecraft mc,float partial){
        double yaw=Math.toRadians(mc.gameRenderer.getMainCamera().yRot());
        for(var b:bearings){
            float age=(now-b.start+partial)/(20*Setting.DIRECTION.value);
            int alpha=Math.clamp((int)((1-age)*420),0,211);
            g.pose().pushMatrix();
            g.pose().translate(g.guiWidth()*.5f,g.guiHeight()*.5f);
            g.pose().rotate((float)(b.angle-yaw));
            g.pose().translate(0,-32-4*Math.max(0,1-age*6));
            for(int i=-9;i<=9;i++){
                int y=Math.abs(i)/2;
                g.fill(i,y-1,i+1,y+4,VisionGeometry.withAlpha(0xFF230D1A,alpha*2/3));
                g.fill(i,y,i+1,y+3,VisionGeometry.withAlpha(0xFFDE6872,alpha));
                g.fill(i,y,i+1,y+1,VisionGeometry.withAlpha(0xFFF2AB9A,alpha));
            }
            g.pose().popMatrix();
        }
    }

    private static void drawCombo(GuiGraphics g,Minecraft mc,float partial){
        float age=now-lastHit+partial;
        float fraction=combo==0?1:EffectMath.unit(1-age/(20*Setting.COMBO.value));
        int tint=combo>=10?0xFFE8A2A2:combo>=5?0xFFE8C398:combo>=3?0xFFCFBAEF:0xFFB4D9D4;
        int alpha=Math.round(219*Math.min(1,fraction*6));
        String count="×"+combo;
        int w=37+Math.max(14,VisionFonts.width(mc.font,count));
        try(var box=VisionHudLayout.draw(g,VisionHudLayout.Widget.COMBO,g.guiWidth()/2+47,g.guiHeight()/2-7,w,14)){
            int accent=VisionGeometry.withAlpha(tint,alpha);
            int lift=VisionAppearance.animations && combo>=3 && age<4 ? 1 : 0;
            VisionHudTheme.floating(g,mc.font,"Комбо",0,1,VisionGeometry.withAlpha(0xFFDAE0EB,alpha));
            VisionHudTheme.floating(g,mc.font,count,w-VisionFonts.width(mc.font,count),1-lift,accent);
            g.fill(0,12,w,13,VisionGeometry.withAlpha(0xFF101621,alpha/2));
            g.fill(0,12,Math.round(w*fraction),13,VisionGeometry.withAlpha(tint,alpha*2/3));
        }
    }

    private static void drawRecap(GuiGraphics g,Minecraft mc,boolean onDeathScreen){
        int width=206,height=35;
        int x=(g.guiWidth()-width)/2;
        if(onDeathScreen){
            // Vanilla draws its death title at y=60. Keep the two lines out of chat and the hotbar.
            g.pose().pushMatrix();
            g.pose().translate(x,12);
            drawCard(g,mc,width,height);
            g.pose().popMatrix();
        }else try(var box=VisionHudLayout.draw(g,VisionHudLayout.Widget.RECAP,x,18,width,height)){
            drawCard(g,mc,box.width(),box.height());
        }
    }

    private static void drawCard(GuiGraphics g,Minecraft mc,int w,int h){
        var data=recap==null?new Summary("Разбор смерти","Осталось   — HP","Твой урон   —"):recap;
        VisionHudTheme.round(g,0,0,w,h,6,VisionGeometry.withAlpha(0xFF11141D,VisionAppearance.opacity*9/10));
        VisionFonts.draw(g,mc.font,"Последний бой",9,6,VisionHudTheme.SUBTLE);
        VisionFonts.fit(g,mc.font,data.cause,90,6,w-99,VisionHudTheme.TEXT);
        g.fill(9,17,w-9,18,0x1CC3CBE1);
        VisionFonts.fit(g,mc.font,data.health,9,21,99,VisionHudTheme.TEXT);
        VisionFonts.fit(g,mc.font,data.dealt,113,21,w-120,0xE6B9C9D9);
    }
}
