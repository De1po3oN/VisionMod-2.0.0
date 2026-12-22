package com.visionmod;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.level.material.FogType;
import static com.visionmod.GuiTestInput.*;

final class VisionFeatureUpdateGameTest {
    static void run(ClientGameTestContext c,TestSingleplayerContext world)throws Exception{
        world.getServer().runCommand("gamemode creative @p");
        world.getServer().runCommand("tp @p 0.5 -60 40.5 0 0");
        world.getServer().runOnServer(s->s.getPlayerList().getPlayers().getFirst().stopFallFlying());
        c.runOnClient(mc->{
            mc.getToastManager().clear();mc.options.hideGui=false;
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            VisionExtras.cps=true;VisionHudLayout.reset();
        });
        c.waitTicks(10);
        c.runOnClient(mc->mc.gui.getChat().clearMessages(false));
        c.setScreen(()->new ChatScreen("",false));c.waitTicks(3);
        var cps=VisionHudLayout.Widget.CPS;
        var before=c.computeOnClient(mc->VisionHudLayout.get(cps,mc.screen.width,mc.screen.height));
        move(c,before.x()+40,before.y()+15);
        c.getInput().scroll(1);c.waitTicks(3);
        var after=c.computeOnClient(mc->VisionHudLayout.get(cps,mc.screen.width,mc.screen.height));
        check(after.width()==Math.round(before.width()*1.1f) && after.height()==Math.round(before.height()*1.1f),"Chat wheel should scale CPS by 10%: "+before+" -> "+after);
        VisualWorldGameTest.capture(c,"46-hud-scale");
        click(c,after.x()+30,after.y()+12,1);c.waitTicks(2);
        c.runOnClient(mc->check(VisionHudLayout.get(cps,mc.screen.width,mc.screen.height).width()==before.width(),"HUD reset"));
        c.setScreen(VisionCrosshairEditorScreen::new);c.waitTicks(2);
        var l=c.computeOnClient(mc->((VisionPanelScreen)mc.screen).layout);
        click(c,l.x()+140,l.y()+l.height()-19,0);c.waitTicks(2);
        c.runOnClient(mc->check(!VisionAdvanced.crosshairOutline,"Crosshair outline remained on"));
        VisualWorldGameTest.capture(c,"47-reticle");
        c.setScreen(()->new VisionLyricStyleScreen(new VisionLyricsScreen()));c.waitTicks(2);
        int[] ys=c.computeOnClient(mc->{
            var style=(VisionLyricStyleScreen)mc.screen;
            return new int[]{style.row(3)+10,style.row(2)+10};
        });
        click(c,l.x()+l.width()-34,ys[0],0);
        click(c,l.x()+52,ys[1],0);c.waitTicks(2);
        c.runOnClient(mc->{
            check(mc.screen instanceof OreColorPickerScreen && VisionAdvanced.lyricSize==110,"Lyric size and picker");
        });
        int left=c.computeOnClient(mc->(int)field(mc.screen,"fieldX"));
        click(c,left+5,l.bodyTop()+119,0);c.waitTicks(2);
        c.runOnClient(mc->check(VisionAdvanced.lyricColor==0xFF4BD69C,"Swatch did not set text color"));
        VisualWorldGameTest.capture(c,"48-palette");
        c.setScreen(VisionWaypointScreen::new);c.waitTicks(2);
        click(c,l.x()+40,l.bodyTop()+11,0);c.waitTicks(2);
        c.runOnClient(mc->{
            var fields=(EditBox[])field(mc.screen,"fields");
            String[] values={"Маяк","5","-58","66"};
            for(int i=0;i<4;i++)fields[i].setValue(values[i]);
        });
        VisualWorldGameTest.capture(c,"49-points-edit");
        click(c,l.x()+35,l.y()+l.height()-19,0);c.waitTicks(3);
        c.runOnClient(mc->{
            VisionWaypoints.reload();
            check(VisionWaypoints.all().size()==1 && VisionWaypoints.all().getFirst().name().equals("Маяк"),"Save and reload waypoint");
        });
        VisualWorldGameTest.capture(c,"49-points-list");
        c.setScreen(()->null);c.waitTicks(4);
        VisualWorldGameTest.capture(c,"50-points-world");
        c.setScreen(VisionWaypointScreen::new);c.waitTicks(2);
        click(c,l.x()+l.width()-50,l.bodyTop()+40,0);
        c.runOnClient(mc->check(!VisionWaypoints.all().getFirst().visible(),"Hide pin"));
        click(c,l.x()+40,l.bodyTop()+41,0);c.waitTicks(2);
        c.runOnClient(mc->((EditBox[])field(mc.screen,"fields"))[0].setValue("Отменённое изменение"));
        click(c,l.x()+l.width()-50,l.y()+l.height()-19,0);c.waitTicks(2);
        c.runOnClient(mc->check(VisionWaypoints.all().getFirst().name().equals("Маяк"),"Cancel edit"));
        click(c,l.x()+40,l.bodyTop()+41,0);c.waitTicks(2);
        click(c,l.x()+140,l.y()+l.height()-19,0);
        c.runOnClient(mc->check(VisionWaypoints.all().size()==1,"Delete requires confirmation"));
        click(c,l.x()+140,l.y()+l.height()-19,0);
        c.runOnClient(mc->check(VisionWaypoints.all().isEmpty(),"Remove pin"));
        c.setScreen(()->null);
        System.out.println("[VisionMod][EDITORS] PASS: native chat wheel, reset, reticle, lyrics, swatch, add/reload/hide/delete pin");
        c.runOnClient(mc->{mc.options.hideGui=true;});
        world.getServer().runCommand("fill -4 -60 38 4 -55 62 minecraft:glass hollow");
        world.getServer().runCommand("fill -3 -59 60 3 -56 60 minecraft:sea_lantern");
        world.getServer().runCommand("fill 0 -59 60 0 -56 60 minecraft:obsidian");
        for(String fluid:new String[]{"water","lava"}){
            boolean water=fluid.equals("water");
            world.getServer().runCommand("fill -3 -59 39 3 -56 59 minecraft:"+fluid);
            world.getServer().runCommand("tp @p 0.5 -59 40.5 0 0");
            c.waitFor(mc->mc.gameRenderer.getMainCamera().getFluidInCamera()==(water?FogType.WATER:FogType.LAVA),60);
            world.getClientWorld().waitForChunksRender();
            for(boolean on:new boolean[]{false,true}){
                c.runOnClient(mc->{VisionModClient.clearWater=water&&on;VisionModClient.clearLava=!water&&on;});
                c.waitTicks(4);
                c.runOnClient(mc->{
                    var fog=(FogRenderer)field(mc.gameRenderer,"fogRenderer");
                    var a=fog.getBuffer(FogRenderer.FogMode.WORLD);
                    var b=fog.getBuffer(FogRenderer.FogMode.NONE);
                    check((a.buffer()==b.buffer())==on,"Unexpected fog buffer in "+fluid);
                });
                VisualWorldGameTest.capture(c,"51-"+fluid+"-"+(on?"clear":"fog"));
            }
            world.getServer().runCommand("fill -3 -59 39 3 -56 59 air");
        }
        world.getServer().runCommand("tp @p 0 -60 0 0 0");
        c.runOnClient(mc->{mc.options.hideGui=false;VisionModClient.clearWater=VisionModClient.clearLava=true;});
        System.out.println("[VisionMod][LIQUID] PASS: water and lava use the empty fog buffer only when enabled");
    }
}
