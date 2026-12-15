package com.visionmod;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import javax.imageio.ImageIO;
import java.nio.file.Path;
import static com.visionmod.GuiTestInput.*;

final class VisionCameraBlurGameTest {
    private static boolean turning;
    private static void face(Minecraft mc,float yaw){
        mc.player.setYRot(yaw);mc.player.yRotO=yaw;
        mc.player.setXRot(0);mc.player.xRotO=0;
    }
    private static double edges(String name)throws Exception{
        var frame=ImageIO.read(Path.of("vision-world-captures",name+".png").toFile());
        double score=0;
        for(int y=frame.getHeight()*4/10;y<frame.getHeight()*5/10;y++)
            for(int x=frame.getWidth()/3;x<frame.getWidth()*2/3;x++){
                int diff=(frame.getRGB(x+1,y)&255)-(frame.getRGB(x,y)&255);
                score+=diff*diff;
            }
        return score;
    }
    static void run(ClientGameTestContext c, TestSingleplayerContext world)throws Exception{
        c.setScreen(VisionDashboardScreen::new);c.waitTicks(2);
        c.runOnClient(mc->{
            mc.getToastManager().clear();
            ((EditBox)field(mc.screen,"search")).setValue("Motion Blur");
        });
        var l=c.computeOnClient(mc->(DashboardLayout)field(mc.screen,"layout"));
        int x=c.computeOnClient(mc->(int)field(mc.screen,"left")),y=c.computeOnClient(mc->(int)field(mc.screen,"top"));
        click(c,x+l.cardLeft(0)+18,y+l.cardTop(0)+15,1);
        var p=c.computeOnClient(mc->((VisionDashboardScreen)mc.screen).detailLayout());
        for(int i:new int[]{0,1,2}){
            click(c,p.optionX(i,3)+p.optionWidth(3)/2,p.optionY(2)+10,0);
            int expected=i;
            c.runOnClient(mc->check(VisionAdvanced.blurStrength==expected,"Blur strength button "+expected));
        }
        click(c,p.x()+p.w()-24,p.center(0),0);
        c.runOnClient(mc->check(!VisionAdvanced.cameraBlur,"Blur disable button"));
        click(c,p.x()+p.w()-24,p.center(0),0);
        c.runOnClient(mc->{
            VisionAdvanced.blurStrength=0;
            VisionAdvanced.load();
            check(VisionAdvanced.cameraBlur && VisionAdvanced.blurStrength==2,"Blur persistence");
        });
        c.waitTicks(3);
        VisualWorldGameTest.capture(c,"54-camera-settings");
        c.setScreen(()->null);
        world.getServer().runCommand("tp @p -20.5 -60 40.5 -12 0");
        for(int i=-11;i<=11;i++){
            int column=-21+i;
            world.getServer().runCommand("fill "+column+" -60 47 "+column+" -54 47 minecraft:"+
                (i%2==0?"sea_lantern":"obsidian"));
        }
        c.waitTicks(6);
        world.getClientWorld().waitForChunksRender();
        c.runOnClient(mc->{mc.gui.getChat().clearMessages(false);face(mc,-12);});
        WorldRenderEvents.END_MAIN.register(ctx->{
            if(turning){
                var mc=Minecraft.getInstance();
                face(mc,mc.player.getYRot()>0?-12:12);
            }
        });
        c.waitTicks(4);
        long still=c.computeOnClient(mc->VisionCameraBlur.passes());
        VisualWorldGameTest.capture(c,"55-camera-still");
        c.runOnClient(mc->{
            check(VisionCameraBlur.passes()==still,"Stationary camera should not run the shader");
            turning=true;
        });
        try{
            c.waitFor(mc->VisionCameraBlur.passes()>still+3 || VisionCameraBlur.suspended(),50);
            c.runOnClient(mc->check(!VisionCameraBlur.suspended(),"Camera pipeline failed"));
            VisualWorldGameTest.capture(c,"56-camera-turn");
            double base=edges("55-camera-still"),motion=edges("56-camera-turn");
            check(base>0 && motion<base*.7,"Expected softer world edges during turn: "+base+" vs "+motion);
            c.runOnClient(mc->VisionAdvanced.cameraBlur=false);
            long off=c.computeOnClient(mc->VisionCameraBlur.passes());
            c.waitTicks(4);
            c.runOnClient(mc->check(VisionCameraBlur.passes()==off,"Disabled blur was still running"));
            System.out.println("[VisionMod][CAMERA_BLUR] PASS: menu, settings reload, stationary, rotating, disabled. Edge energy ratio "+motion/base);
        }finally{
            c.runOnClient(mc->{turning=false;VisionAdvanced.cameraBlur=true;VisionAdvanced.blurStrength=1;face(mc,0);});
            world.getServer().runCommand("tp @p 0 -60 0 0 0");
        }
    }
}
