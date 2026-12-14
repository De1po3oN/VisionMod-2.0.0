package com.visionmod;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public final class VisionRocketTimer {
    private VisionRocketTimer() {}
    record Time(float left, float total, boolean estimate) {}
    // Only immutable timing data crosses threads. Neither map retains a world or a rocket.
    private static final Map<UUID,Time> localServer = Collections.synchronizedMap(new WeakHashMap<>());
    private record Flight(int age, boolean attached) {}
    private static final Map<FireworkRocketEntity,Flight> active = new WeakHashMap<>();
    private static final ItemStack ICON = new ItemStack(Items.FIREWORK_ROCKET);

    static void init() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("visionmod","rocket_timer"),
            (g,t)->render(g,t.getGameTimeDeltaPartialTick(false)));
    }

    public static void observe(FireworkRocketEntity rocket, LivingEntity target, int age, int lifetime) {
        // Vanilla sends the launching player's ID for a free rocket. Do not
        // attribute nearby dispenser launches or other players' fireworks to us.
        var player=target!=null?target:rocket.getOwner();
        if (!(player instanceof Player)) return;
        if (!rocket.level().isClientSide()) {
            int total = lifetime + 1; // Vanilla expires when life > lifetime.
            localServer.put(rocket.getUUID(),new Time(total-age,total,false));
        } else if (player == Minecraft.getInstance().player && VisionModClient.enabled && VisionAdvanced.rocketTimer) {
            active.put(rocket,new Flight(age,target!=null));
        }
    }

    static Time estimate(int flight, int age) {
        // The server adds nextInt(6) + nextInt(7). Condition on the rocket still being alive.
        int base = 10*(1+flight)+1;
        int sum=0, count=0;
        for(int extra=0;extra<=11;extra++) {
            if(base+extra<=age) continue;
            int weight=Math.min(6,Math.min(extra+1,12-extra));
            sum+=weight*(base+extra);
            count+=weight;
        }
        float total=count==0 ? age+1 : (float)sum/count;
        return new Time(total-age,total,true);
    }

    static Time current(Minecraft mc) {
        if(!VisionModClient.enabled || !VisionAdvanced.rocketTimer || mc.player==null ||
            !mc.player.isAlive()) {
            active.clear();
            return null;
        }
        boolean equipped=mc.player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA) || mc.player.isFallFlying();
        if(!VisionAdvanced.rocketMode.shows(equipped)) return null;
        Time best=null,boost=null;
        var entries=active.entrySet().iterator();
        while(entries.hasNext()) {
            var entry=entries.next();
            var rocket=entry.getKey();
            if(rocket.isRemoved() || rocket.level()!=mc.level) {
                entries.remove();
                continue;
            }
            Time time=mc.hasSingleplayerServer()?localServer.get(rocket.getUUID()):null;
            if(time==null) {
                var data=rocket.getItem().get(DataComponents.FIREWORKS);
                time=estimate(data==null?0:data.flightDuration(),entry.getValue().age());
            }
            if(time.left<=0) continue;
            if(entry.getValue().attached() && mc.player.isFallFlying()){
                if(boost==null || time.left>boost.left) boost=time;
            } else if(best==null || time.left>best.left) best=time;
        }
        return boost!=null?boost:best;
    }

    private static void render(GuiGraphics g,float partial) {
        Minecraft mc=Minecraft.getInstance();
        if(!VisionModClient.enabled || !VisionAdvanced.rocketTimer || mc.player==null ||
            !VisionHudLayout.hudVisible(mc)) return;
        Time time=current(mc);
        if(time==null && !VisionHudLayout.chatOpen(mc)) return;
        boolean preview=time==null;
        float ticks=preview?0:Math.max(0,time.left-partial);
        float rate=mc.level.tickRateManager().tickrate();
        int tenths=Math.max(1,(int)Math.ceil(ticks*10/Math.max(1,rate)));
        String label=preview?"— с":(time.estimate?"~":"")+tenths/10+","+tenths%10+" с";
        int width=Math.max(66,VisionFonts.width(mc.font,label)+31);
        try(var b=VisionHudLayout.draw(g,VisionHudLayout.Widget.ROCKET,g.guiWidth()/2-width/2,g.guiHeight()/2+24,width,23)){
            int x=b.x(),y=b.y();
            int color=!preview && tenths<=3 ? 0xFFFFAD69 : VisionMenuTheme.CYAN;
            VisionHudTheme.panel(g,x,y,width,23,color);
            g.renderItem(ICON,x+4,y+3);
            VisionFonts.draw(g,mc.font,label,x+width-7-VisionFonts.width(mc.font,label),y+5,VisionMenuTheme.WHITE);
            VisionHudTheme.meter(g,x+23,y+16,width-30,3,preview?0:ticks/time.total,color);
        }
    }
}
