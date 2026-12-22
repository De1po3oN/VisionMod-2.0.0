package com.visionmod;

import java.awt.image.BufferedImage;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.CameraType;
import net.minecraft.world.level.material.FogType;
import org.lwjgl.glfw.GLFW;
import static com.visionmod.GuiTestInput.check;

/** Compare the real fire overlay to the same stationary view without fire. */
final class VisionLowFireGameTest {
    private static boolean clearLavaReference;

    private static BufferedImage frame(ClientGameTestContext c, String name, boolean burning) throws Exception {
        c.runOnClient(mc -> mc.player.setSharedFlagOnFire(burning));
        c.waitTicks(2);
        c.runOnClient(mc -> check(mc.player.isOnFire()==burning,"Fire flag lost"));
        VisualWorldGameTest.capture(c,name);
        return ImageIO.read(Path.of("vision-world-captures",name+".png").toFile());
    }

    private static void measure(BufferedImage clear, boolean low, BufferedImage... frames) {
        int w=clear.getWidth(),h=clear.getHeight(),pixels=0,above=0,peak=0;
        for(int y=0;y<h;y++) for(int x=0;x<w;x++){
            int reference = (clear.getRGB(x,y) >> 16) & 255;
            int gain = 0;
            for (var fire : frames)
                gain = Math.max(gain, ((fire.getRGB(x,y) >> 16) & 255) - reference);
            if(gain<8)continue;
            pixels++;
            if(y<h*.95)above++;
            peak=Math.max(peak,gain);
        }
        System.out.println("[VisionMod][FIRE] low="+low+" changed="+pixels+" above bottom 5%="+above+" peak red gain="+peak);
        if(low){
            check(pixels>w,"Low Fire disappeared");
            check(above<w/5 && peak<85,"Fire too tall or too bright");
        }else check(above>w*h/16 && peak>100,"Vanilla fire missing");
    }

    // A single trough of the animated vanilla sprite can be shorter than
    // the height threshold. Measure the region covered over several frames.
    private static void vanilla(ClientGameTestContext c, BufferedImage clear, String name) throws Exception {
        BufferedImage[] frames = new BufferedImage[6];
        for (int i = 0; i < frames.length; ++i)
            frames[i] = frame(c, i == 0 ? name : name + "-" + i, true);
        measure(clear, false, frames);
    }

    static void run(ClientGameTestContext c, TestSingleplayerContext world) throws Exception {
        var server=world.getServer();
        server.runCommand("tp @p 0.5 -60 0.5 0 0");
        var old=c.computeOnClient(mc -> new boolean[]{VisionModClient.enabled,VisionExtras.lowFire,mc.options.hideGui,VisionExtras.zoom});
        try {
            c.runOnClient(mc->{
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.hideGui=true;
                mc.gui.getChat().clearMessages(false);
                mc.getToastManager().clear();
                VisionModClient.enabled=true;
                VisionExtras.zoom=true;
                VisionExtras.lowFire=false;
            });
            world.getClientWorld().waitForChunksRender();
            c.waitTicks(15);
            var clear=frame(c,"103-fire-clear",false);
            vanilla(c,clear,"104-fire-vanilla");
            c.runOnClient(mc->VisionDashboardScreen.triggerModule(VisionHotkeys.extra(14)));
            var low=frame(c,"105-fire-low",true);
            measure(clear,true,low);
            c.getInput().holdKey(GLFW.GLFW_KEY_C);
            try {
                // Compare the same camera projection. During the zoom transition the
                // ground texture moves even with no fire, producing false positives.
                c.waitFor(mc -> VisionExtras.zoomHeld && VisionZoom.factor(mc) == VisionExtras.zoomFactor, 60);
                var zoom=frame(c,"106-fire-zoom-clear",false);
                measure(zoom,true,frame(c,"107-fire-zoom-low",true));
            } finally { c.getInput().releaseKey(GLFW.GLFW_KEY_C); }
            c.waitFor(mc -> VisionZoom.factor(mc) == 1f, 60);
            c.runOnClient(mc->{
                mc.gui.getChat().clearMessages(false);
                mc.options.hideGui=false;
            });
            c.waitTicks(4);
            frame(c,"110-fire-hotbar",true);
            c.runOnClient(mc->mc.options.hideGui=true);
            // The HUD perspective narrows in lava even at a fixed world FOV.
            // Lava re-ignites the client every tick. Clear both flags after physics
            // only while capturing the reference frame in the same liquid.
            WorldRenderEvents.END_MAIN.register(ctx -> {
                if (clearLavaReference) {
                    var player=Minecraft.getInstance().player;
                    player.setRemainingFireTicks(0);
                    player.setSharedFlagOnFire(false);
                }
            });
            // Opaque walls hide the animated surface of the fluid itself. Otherwise
            // the lava texture would change between frames even with no overlay.
            server.runCommand("fill -1 -61 -1 1 -58 1 minecraft:gray_concrete hollow");
            server.runCommand("fill 0 -60 0 0 -59 0 minecraft:lava");
            try {
                c.waitFor(mc->mc.gameRenderer.getMainCamera().getFluidInCamera()==FogType.LAVA,50);
                c.waitTicks(6);
                c.runOnClient(mc->clearLavaReference=true);
                var lava=frame(c,"111-fire-lava-clear",false);
                c.runOnClient(mc->clearLavaReference=false);
                measure(lava,true,frame(c,"112-fire-lava-low",true));
            } finally {
                c.runOnClient(mc->clearLavaReference=false);
                server.runCommand("fill -1 -60 -1 1 -58 1 minecraft:air");
                server.runCommand("fill -1 -61 -1 1 -61 1 minecraft:grass_block");
            }
            c.waitFor(mc->mc.gameRenderer.getMainCamera().getFluidInCamera()==FogType.NONE,50);
            c.runOnClient(mc->{
                mc.player.setRemainingFireTicks(0);
                VisionModClient.enabled=false;
            });
            world.getClientWorld().waitForChunksRender();
            c.waitTicks(10);
            var off=frame(c,"108-fire-off-clear",false);
            vanilla(c,off,"109-fire-off");
            System.out.println("[VisionMod][LOW_FIRE] PASS: toggle, faint bottom edge, zoom, lava and global OFF");
        }finally{
            c.runOnClient(mc->{
                mc.player.setSharedFlagOnFire(false);
                VisionModClient.enabled=old[0];
                VisionExtras.lowFire=old[1];
                mc.options.hideGui=old[2];
                VisionExtras.zoom=old[3];
                VisionExtras.save();
            });
        }
    }
}
