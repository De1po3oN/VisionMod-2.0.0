package com.visionmod;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Fireworks;
import java.util.List;
import static com.visionmod.GuiTestInput.check;

final class VisionRocketGameTest {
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
        c.waitTicks(8);
        c.runOnClient(mc->check(VisionRocketTimer.current(mc).left()<first.left(),"Rocket countdown"));
        VisualWorldGameTest.capture(c,"45-rocket-timer");
        c.waitFor(mc->VisionRocketTimer.current(mc)==null,65);
        c.runOnClient(mc->{
            check(mc.player.isFallFlying(),"Expected timer expiry in flight");
            VisionAdvanced.rocketTimer=false;
        });
        System.out.println("[VisionMod][ROCKET] PASS: estimates 1-3, integrated elytra flight, exact lifetime, countdown and expiry");
    }
}
