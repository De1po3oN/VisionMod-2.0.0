package com.visionmod;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import org.lwjgl.glfw.GLFW;
import static com.visionmod.GuiTestInput.check;

final class VisionQuickUseGameTest {
    private static AvatarRenderState render(Minecraft mc, RemotePlayer player) {
        try {
            var renderer=mc.getEntityRenderDispatcher().getRenderer(player);
            var state=new AvatarRenderState();
            renderer.getClass().getMethod("extractRenderState",Avatar.class,AvatarRenderState.class,float.class)
                .invoke(renderer,player,state,1f);
            return state;
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static void pose(Minecraft mc) {
        var remote=new RemotePlayer(mc.level,mc.player.getGameProfile());
        remote.setPos(mc.player.getX(),mc.player.getY(),mc.player.getZ()+2);
        remote.walkAnimation.update(1f,1f,1f);
        remote.hurtDuration=10;
        remote.hurtTime=6;
        VisionAdvanced.noMovement=false;
        var normal=render(mc,remote);
        VisionAdvanced.noMovement=true;
        var quiet=render(mc,remote);
        check(normal.walkAnimationSpeed>0 && quiet.walkAnimationSpeed>0 &&
            quiet.walkAnimationSpeed<normal.walkAnimationSpeed*.1f,"Walk animation amplitude");
        check(quiet.xRot>normal.xRot && quiet.xRot<normal.xRot+4 && normal.x==quiet.x &&
            normal.y==quiet.y && normal.z==quiet.z,"Hurt response should only change pose");
        VisionModClient.enabled=false;
        var off=render(mc,remote);
        VisionModClient.enabled=true;
        check(off.walkAnimationSpeed==normal.walkAnimationSpeed && off.xRot==normal.xRot,"Master switch restores poses");
        remote.hurtTime=0;
        check(render(mc,remote).xRot==normal.xRot,"Nod lingers after hurt animation");
        VisionAdvanced.noMovement=false;
        System.out.println("[VisionMod][QUIET_POSE] PASS: remote renderer, walk, hurt nod, coordinates, reset");
    }

    private static void clutch(ClientGameTestContext c, TestSingleplayerContext world, boolean enabled) {
        world.getServer().runCommand("item replace entity @p hotbar.0 with minecraft:ender_pearl 1");
        world.getServer().runCommand("item replace entity @p hotbar.4 with minecraft:wind_charge 3");
        c.runOnClient(mc->{
            VisionAdvanced.pearlClutch=enabled;
            mc.player.getInventory().setSelectedSlot(0);
            mc.player.setXRot(-75);
            mc.player.xRotO=-75;
        });
        c.waitFor(mc->mc.player.getMainHandItem().is(Items.ENDER_PEARL) &&
            mc.player.getMainHandItem().getCount()==1 &&
            !mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem()),80);
        c.getInput().holdMouse(1);
        try {
            c.waitFor(mc->mc.player.getMainHandItem().isEmpty(),5);
            c.getInput().holdKey(GLFW.GLFW_KEY_5);
            try {
                c.waitTicks(1);
            } finally { c.getInput().releaseKey(GLFW.GLFW_KEY_5); }
            c.runOnClient(mc->check(mc.player.getInventory().getSelectedSlot()==4,"Manual slot change"));
        } finally { c.getInput().releaseMouse(1); }
        c.waitTicks(5);
        world.getServer().runOnServer(server->{
            var inv=server.getPlayerList().getPlayers().getFirst().getInventory();
            check(inv.countItem(Items.ENDER_PEARL)==0 && inv.countItem(Items.WIND_CHARGE)==(enabled?2:3),
                "Clutch enabled="+enabled+" pearls="+inv.countItem(Items.ENDER_PEARL)+" charges="+inv.countItem(Items.WIND_CHARGE));
        });
        c.runOnClient(mc->VisionAdvanced.pearlClutch=false);
    }

    static void run(ClientGameTestContext c, TestSingleplayerContext world) throws Exception {
        c.runOnClient(VisionQuickUseGameTest::pose);
        world.getServer().runCommand("clear @p");
        world.getServer().runCommand("tp @p 20.5 -60 18.5 0 0");
        world.getServer().runCommand("item replace entity @p hotbar.0 with minecraft:ender_pearl 3");
        world.getServer().runCommand("item replace entity @p hotbar.4 with minecraft:wind_charge 3");
        world.getServer().runCommand("item replace entity @p hotbar.6 with minecraft:end_crystal 3");
        world.getServer().runCommand("setblock 20 -59 21 obsidian");
        world.getServer().runCommand("setblock 23 -59 18 obsidian");
        c.runOnClient(mc->{
            mc.setWindowActive(true);
            mc.player.getInventory().setSelectedSlot(0);
            VisionAdvanced.pearlClutch=false;
        });
        c.waitFor(mc->mc.player.getMainHandItem().is(Items.ENDER_PEARL) &&
            mc.player.getInventory().getItem(4).is(Items.WIND_CHARGE),80);
        c.getInput().pressKey(GLFW.GLFW_KEY_V);
        c.runOnClient(mc->{
            check(mc.player.getInventory().getSelectedSlot()==0,"Disabled swap changed slot");
            VisionAdvanced.pearlClutch=true;
        });
        c.getInput().pressKey(GLFW.GLFW_KEY_V);
        c.runOnClient(mc->check(mc.player.getInventory().getSelectedSlot()==4,"Pearl to wind"));
        c.getInput().pressKey(GLFW.GLFW_KEY_V);
        c.runOnClient(mc->{
            check(mc.player.getInventory().getSelectedSlot()==0,"Wind to pearl");
            check(mc.player.getInventory().countItem(Items.ENDER_PEARL)==3 &&
                mc.player.getInventory().countItem(Items.WIND_CHARGE)==3,"Swap consumed an item");
            VisionAdvanced.pearlClutch=false;
            VisionAdvanced.crystalOptimizer=true;
            check(VisionQuickUse.repeatDelay(mc,3)==3,"Unrelated use accelerated");
            mc.player.getInventory().setSelectedSlot(6);
        });
        System.out.println("[VisionMod][PEARL_SWAP] PASS: V disabled and both directions, no throws");
        c.waitFor(mc->mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().getZ()==21,80);
        c.runOnClient(mc->{
            check(VisionQuickUse.repeatDelay(mc,4)==4 && VisionQuickUse.repeatDelay(mc,3)==0,"Repeat interval");
            VisionAdvanced.crystalOptimizer=false;
            check(VisionQuickUse.repeatDelay(mc,3)==3,"Disabled repeat changed delay");
            VisionAdvanced.crystalOptimizer=true;
        });
        c.getInput().holdMouse(1);
        try {
            c.waitFor(mc->mc.player.getMainHandItem().getCount()==2,8);
            c.runOnClient(mc->{
                mc.player.setYRot(-90);
                mc.player.yRotO=-90;
                mc.hitResult=mc.player.pick(4.5,1f,false);
                check(mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().getX()==23,
                    "Expected second obsidian block under crosshair");
            });
            c.waitTicks(1);
            c.runOnClient(mc->check((int)GuiTestInput.field(mc,"rightClickDelay")==4,
                "Vanilla did not perform a second use on the next tick"));
        } finally {
            c.getInput().releaseMouse(1);
            c.runOnClient(mc->VisionAdvanced.crystalOptimizer=false);
        }
        c.waitTicks(5);
        world.getServer().runOnServer(server->{
            var crystals=server.overworld().getEntitiesOfClass(net.minecraft.world.entity.boss.enderdragon.EndCrystal.class,
                new net.minecraft.world.phys.AABB(18,-60,16,26,-54,24));
            check(crystals.size()==2 && server.getPlayerList().getPlayers().getFirst()
                .getInventory().countItem(Items.END_CRYSTAL)==1,"Server confirmed "+crystals.size()+" crystals");
        });
        System.out.println("[VisionMod][CRYSTAL] PASS: held use across two obsidian blocks on consecutive ticks, two server placements");
        clutch(c,world,false);
        c.waitTicks(24);
        clutch(c,world,true);
        System.out.println("[VisionMod][CLUTCH] PASS: last pearl, held use, manual slot 5 next tick, server counts OFF/ON");
    }
}
