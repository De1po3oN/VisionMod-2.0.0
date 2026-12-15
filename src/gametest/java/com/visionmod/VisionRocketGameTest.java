package com.visionmod;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Fireworks;
import java.util.List;
import net.minecraft.client.gui.components.EditBox;
import static com.visionmod.GuiTestInput.*;
import static com.visionmod.VisionAdvanced.RocketMode.*;

final class VisionRocketGameTest {
    private static void modes(ClientGameTestContext c,TestSingleplayerContext world) throws Exception {
        world.getServer().runCommand("item replace entity @p armor.chest with minecraft:air");
        world.getServer().runCommand("tp @p 0.5 -60 40.5 0 0");
        c.runOnClient(mc->{
            mc.options.hideGui=false;
            VisionAdvanced.rocketTimer=false;
            check(VisionAdvanced.rocketMode==ELYTRA,"Default rocket mode");
        });
        c.setScreen(VisionDashboardScreen::new);
        c.waitTicks(2);
        c.runOnClient(mc->((EditBox)field(mc.screen,"search")).setValue("Таймер фейерверка"));
        var l=c.computeOnClient(mc->(DashboardLayout)field(mc.screen,"layout"));
        int x=c.computeOnClient(mc->(int)field(mc.screen,"left"));
        int y=c.computeOnClient(mc->(int)field(mc.screen,"top"));
        click(c,x+l.cardLeft(0)+14,y+l.cardTop(0)+14,1);
        var p=c.computeOnClient(mc->((VisionDashboardScreen)mc.screen).detailLayout());
        click(c,p.x()+p.w()-24,p.center(0),0);
        c.runOnClient(mc->check(VisionAdvanced.rocketTimer,"Enable timer in module details"));
        for(var mode:List.of(BOTH,ELYTRA,WITHOUT)){
            click(c,p.optionX(mode.ordinal(),3)+p.optionWidth(3)/2,p.optionY(2)+10,0);
            c.runOnClient(mc->check(VisionAdvanced.rocketMode==mode,"Rocket mode button "+mode));
        }
        c.runOnClient(mc->{
            VisionAdvanced.rocketMode=ELYTRA;
            VisionAdvanced.load();
            check(VisionAdvanced.rocketMode==WITHOUT,"Saved mode");
            try{
                VisionProfiles.save("rocket-mode");
                VisionAdvanced.rocketMode=BOTH;
                VisionProfiles.load("rocket-mode");
                VisionProfiles.delete("rocket-mode");
            }catch(Exception e){throw new AssertionError(e);}
            check(VisionAdvanced.rocketMode==WITHOUT && VisionAdvanced.rocketTimer,"Profile round trip");
        });
        c.waitTicks(3);
        VisualWorldGameTest.capture(c,"52-rocket-modes");
        c.setScreen(()->null);
        c.waitTicks(4);
        c.runOnClient(mc->{
            var other=new net.minecraft.client.player.RemotePlayer(mc.level,mc.player.getGameProfile());
            var foreign=new FireworkRocketEntity(mc.level,other,0,-59,42,new ItemStack(Items.FIREWORK_ROCKET));
            VisionRocketTimer.observe(foreign,null,1,40);
            check(VisionRocketTimer.current(mc)==null,"Timer picked up another player's rocket");
            mc.gui.getChat().clearMessages(false);
        });
        world.getServer().runOnServer(server->{
            var player=server.getPlayerList().getPlayers().getFirst();
            var stack=new ItemStack(Items.FIREWORK_ROCKET);
            stack.set(DataComponents.FIREWORKS,new Fireworks(3,List.of()));
            server.overworld().addFreshEntity(new FireworkRocketEntity(server.overworld(),player,.5,-59.8,44.5,stack));
        });
        c.waitFor(mc->VisionRocketTimer.current(mc)!=null,25);
        c.runOnClient(mc->{
            var rocket=VisionRocketTimer.current(mc);
            check(!rocket.estimate() && rocket.total()>=41,"Ground rocket lifetime");
            VisionAdvanced.rocketMode=ELYTRA;
            check(VisionRocketTimer.current(mc)==null,"No elytra while in elytra mode");
            VisionAdvanced.rocketMode=BOTH;
            check(VisionRocketTimer.current(mc)!=null,"Both modes on ground");
            VisionAdvanced.rocketMode=WITHOUT;
        });
        c.waitTicks(5);
        VisualWorldGameTest.capture(c,"53-rocket-ground");
        c.waitFor(mc->VisionRocketTimer.current(mc)==null,65);
        c.runOnClient(mc->VisionAdvanced.rocketMode=ELYTRA);
    }
    static void run(ClientGameTestContext c, TestSingleplayerContext world) throws Exception {
        for(int flight=1;flight<=3;flight++) {
            var start=VisionRocketTimer.estimate(flight,0);
            check(start.estimate() && start.left()==16.5f+10*flight,"Rocket estimate");
            float last=start.left();
            for(int age=1;age<=21+10*flight;age++){
                float next=VisionRocketTimer.estimate(flight,age).left();
                check(next>0 && next<=last,"Estimate must count down");
                last=next;
            }
        }
        // Pearls from the previous clutch test can land mid-flight and teleport the player.
        world.getServer().runCommand("kill @e[type=minecraft:ender_pearl]");
        modes(c,world);
        world.getServer().runCommand("item replace entity @p armor.chest with minecraft:elytra");
        world.getServer().runCommand("tp @p 20.5 55 18.5 0 12");
        c.runOnClient(mc->{
            mc.options.hideGui=false;
            mc.player.getInventory().setSelectedSlot(8);
            VisionAdvanced.rocketTimer=true;
            check(VisionRocketTimer.current(mc)==null,"Unexpected rocket on ground");
        });
        c.waitTicks(5);
        world.getServer().runOnServer(server->server.getPlayerList().getPlayers().getFirst().startFallFlying());
        c.waitFor(mc->mc.player.isFallFlying(),30);
        world.getServer().runOnServer(server->{
            var player=server.getPlayerList().getPlayers().getFirst();
            var stack=new ItemStack(Items.FIREWORK_ROCKET);
            stack.set(DataComponents.FIREWORKS,new Fireworks(3,List.of()));
            server.overworld().addFreshEntity(new FireworkRocketEntity(server.overworld(),stack,player));
        });
        c.waitFor(mc->VisionRocketTimer.current(mc)!=null,25);
        var first=c.computeOnClient(VisionRocketTimer::current);
        check(!first.estimate() && first.total()>=41 && first.total()<=52,"Integrated server lifetime");
        c.runOnClient(mc->{
            VisionAdvanced.rocketMode=WITHOUT;
            check(VisionRocketTimer.current(mc)==null,"Without mode should hide during elytra flight");
            VisionAdvanced.rocketMode=BOTH;
            check(VisionRocketTimer.current(mc)!=null,"Both modes in flight");
            VisionAdvanced.rocketMode=ELYTRA;
        });
        c.waitTicks(8);
        c.runOnClient(mc->check(VisionRocketTimer.current(mc).left()<first.left(),"Rocket countdown"));
        VisualWorldGameTest.capture(c,"45-rocket-timer");
        c.waitFor(mc->VisionRocketTimer.current(mc)==null,65);
        c.runOnClient(mc->{
            check(mc.player.isFallFlying(),"Expected timer expiry in flight");
            VisionAdvanced.rocketTimer=false;
        });
        System.out.println("[VisionMod][ROCKET] PASS: menu, config/profile, own ground launch, elytra, both modes, foreign rocket exclusion, estimates, countdown and expiry");
    }
}
