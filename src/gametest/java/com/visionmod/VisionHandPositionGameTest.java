package com.visionmod;

import java.nio.file.Path;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;

import static com.visionmod.GuiTestInput.check;

final class VisionHandPositionGameTest {
    static void run(ClientGameTestContext context, TestSingleplayerContext world) throws Exception {
        HandOffset main = VisionAppearance.mainHand, off = VisionAppearance.offHand;
        try {
            context.runOnClient(mc -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.hideGui = false;
                VisionAppearance.mainHand = VisionAppearance.offHand = HandOffset.ZERO;
            });
            world.getServer().runCommand("tp @p 0.5 -60 0.5 0 -80");
            world.getServer().runCommand("item replace entity @p weapon.mainhand with minecraft:red_concrete");
            world.getServer().runCommand("item replace entity @p weapon.offhand with minecraft:blue_concrete");
            context.waitTicks(16);
            double[] before = captureCenters(context, "41-hands-default");
            context.setScreen(() -> new VisionHandPositionScreen(new VisionAppearanceScreen()));
            context.waitTicks(2);
            PanelLayout layout = context.computeOnClient(mc -> PanelLayout.of(mc.screen.width, mc.screen.height));
            int left = layout.x()+16, width = layout.width()-32, top = layout.bodyTop();
            GuiTestInput.click(context, left+width*.29, top+35, 0);
            GuiTestInput.click(context, left+width/2., top+10, 0);
            GuiTestInput.click(context, left+width*.71, top+35, 0);
            GuiTestInput.click(context, left+width*.54, top+59, 0);
            GuiTestInput.click(context, left+width*.48, top+83, 0);
            context.waitTicks(2);
            VisualWorldGameTest.capture(context, "42-hand-position-menu");
            context.setScreen(() -> null);
            context.runOnClient(mc -> {
                HandOffset a = VisionAppearance.mainHand, b = VisionAppearance.offHand;
                check(a.x() < -30 && a.y() == 0 && a.z() == 0 && b.x() > 30 && b.y() > 0 && b.z() < 0,
                    "Sliders did not edit the selected hand independently");
                VisionAppearance.mainHand = VisionAppearance.offHand = HandOffset.ZERO;
                VisionAppearance.load();
                check(a.equals(VisionAppearance.mainHand) && b.equals(VisionAppearance.offHand), "Hand offsets did not persist");
            });
            context.waitTicks(6);
            double[] after = captureCenters(context, "43-hands-adjusted");
            check(after[0] < before[0]-.025 && after[1] > before[1]+.025,
                "Main and off-hand models did not move in opposite screen directions: "
                    + java.util.Arrays.toString(before)+" -> "+java.util.Arrays.toString(after));
            System.out.println("[VisionMod][HAND_POSITION] PASS: six coordinates, editor, persistence and both first-person models");
        } finally {
            context.runOnClient(mc -> {
                VisionAppearance.mainHand=main;
                VisionAppearance.offHand=off;
                VisionAppearance.save();
            });
        }
    }

    private static double[] captureCenters(ClientGameTestContext context, String name) throws Exception {
        VisualWorldGameTest.capture(context, name);
        var image = ImageIO.read(Path.of("vision-world-captures", name+".png").toFile());
        int[] counts = new int[2];
        double[] centers = new double[2];
        for (int y=image.getHeight()/2; y<image.getHeight()*.9; y++) {
            for (int x=0; x<image.getWidth(); x++) {
                int rgb=image.getRGB(x,y);
                int r=rgb>>16&255, g=rgb>>8&255, b=rgb&255;
                int item = r>65 && r>g*2.7 && r>b*2.3 ? 0 : b>50 && b>g*1.9 && b>r*1.7 ? 1 : -1;
                if (item>=0) { counts[item]++; centers[item]+=x; }
            }
        }
        for (int i=0;i<2;i++) {
            check(counts[i]>100, "Missing hand color in "+name+" index "+i);
            centers[i] /= (double)counts[i]*image.getWidth();
        }
        return centers;
    }
}
