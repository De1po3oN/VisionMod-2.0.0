package com.visionmod;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;
import static com.visionmod.GuiTestInput.*;

/** Send Minecraft real clicks at the on-screen position, independent of the inverse input transform. */
final class VisionMenuScaleGameTest {
    private record View(int width, int height, DashboardLayout layout) {
        int left() { return (width-layout.width())/2; }
        int top() { return (height-layout.height())/2; }
        double x(int value,int pct) { return (width*(100-pct)*.5+value*pct)/100; }
        double y(int value,int pct) { return (height*(100-pct)*.5+value*pct)/100; }

        void press(ClientGameTestContext c,int x,int y,int button,int pct) {
            click(c,x(x,pct),y(y,pct),button);
            c.waitTicks(2);
        }
        void scale(ClientGameTestContext c,int part,int pct,int target) {
            int center=left()+layout.scaleLeft()+layout.scaleWidth()/2;
            press(c,center+part*(layout.scaleWidth()-layout.scaleButton())/2,top()+layout.banner()/2,0,pct);
            checkScale(c,target);
        }
    }

    private static View view(ClientGameTestContext c) {
        return c.computeOnClient(mc->new View(mc.screen.width,mc.screen.height,DashboardLayout.of(mc.screen.width,mc.screen.height)));
    }
    private static void checkScale(ClientGameTestContext c,int expected) {
        c.runOnClient(mc->check(VisionAppearance.menuScale.percent()==expected && mc.options.guiScale().get()==2,
            "Expected "+expected+"% and unchanged vanilla GUI, got "+VisionAppearance.menuScale));
    }
    private static void ctrl(ClientGameTestContext c,int key) {
        c.runOnClient(mc->mc.screen.keyPressed(new KeyEvent(key,0,GLFW.GLFW_MOD_CONTROL)));
    }
    private static void capture(ClientGameTestContext c,String name)throws Exception {
        move(c,2,2);
        c.waitTicks(4);
        VisualWorldGameTest.capture(c,name);
    }

    static void run(ClientGameTestContext c)throws Exception {
        int gui=c.computeOnClient(mc->mc.options.guiScale().get());
        MenuScale old=c.computeOnClient(mc->VisionAppearance.menuScale);
        int color=c.computeOnClient(mc->VisionAdvanced.hitboxColor);
        try {
            c.runOnClient(mc->{
                mc.options.guiScale().set(2);
                VisionAppearance.menuScale=MenuScale.DEFAULT;
                mc.getToastManager().clear();
                mc.gui.getChat().clearMessages(false);
            });
            c.getInput().resizeWindow(1280,720);
            c.waitTicks(3);
            c.setScreen(VisionDashboardScreen::new);
            c.waitTicks(3);
            var v=view(c);
            var l=v.layout();
            v.press(c,v.left()+24,v.top()+l.tabTop(3)+l.tabHeight()/2,0,100);
            capture(c,"97-menu-100");
            v.scale(c,-1,100,95);
            v.scale(c,1,95,100);
            move(c,v.left()+l.cardLeft(0)+15,v.top()+l.cardTop(0)+12);
            c.getInput().holdKey(GLFW.GLFW_KEY_LEFT_CONTROL);
            try {
                c.getInput().scroll(-1);
                c.waitTicks(2);
                checkScale(c,95);
            } finally { c.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_CONTROL); }
            for(int i=0;i<2;i++)ctrl(c,GLFW.GLFW_KEY_MINUS);
            checkScale(c,85);
            c.runOnClient(mc->{
                mc.screen.mouseScrolled(v.x(v.left()+l.scaleLeft()+8,85),v.y(v.top()+l.banner()/2,85),0,-1);
                check((int)field(mc.screen,"category")==3 && (int)field(mc.screen,"page")==0,"Zoom changed tab/page");
                VisionAppearance.menuScale=MenuScale.DEFAULT;
                VisionAppearance.load();
            });
            checkScale(c,80);
            capture(c,"98-menu-80");

            // Native edit box, scaled result card, nested options and palette.
            v.press(c,v.left()+l.searchLeft()+33,v.top()+l.banner()/2,0,80);
            c.getInput().typeChars("hitboxes");
            c.waitTicks(2);
            c.runOnClient(mc->check(((EditBox)field(mc.screen,"search")).getValue().equals("hitboxes"),"Scaled search missed"));
            v.press(c,v.left()+l.cardLeft(0)+15,v.top()+l.cardTop(0)+13,1,80);
            var sheet=c.computeOnClient(mc->((VisionDashboardScreen)mc.screen).detailLayout());
            v.press(c,sheet.x()+12,sheet.center(2),0,80);
            var filter=c.computeOnClient(mc->(VisionFilterScreen)mc.screen);
            v.press(c,filter.colorX()+10,filter.y+filter.h-19,0,80);
            int[] square=c.computeOnClient(mc->new int[]{(int)field(mc.screen,"sx"),(int)field(mc.screen,"sy"),(int)field(mc.screen,"size")});
            int sx=square[0],sy=square[1],size=square[2];
            move(c,v.x(sx+1,80),v.y(sy+2,80));
            c.getInput().holdMouse(0);
            c.waitTicks(2);
            move(c,v.x(sx+size-3,80),v.y(sy+size-3,80));
            c.waitTicks(3);
            c.getInput().releaseMouse(0);
            c.waitTicks(2);
            c.runOnClient(mc->{
                check((float)field(mc.screen,"sat")>.95f && (float)field(mc.screen,"value")<.05f,"Scaled palette drag missed");
                check(!(boolean)field(mc.screen,"squareDrag"),"Release missed");
            });
            c.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);c.waitTicks(2);
            v.press(c,filter.x+filter.w-27,filter.y+22,0,80);
            c.runOnClient(mc->check(mc.screen instanceof VisionDashboardScreen,"Nested X button missed"));
            c.setScreen(VisionDashboardScreen::new);
            c.getInput().resizeWindow(854,480);
            c.waitTicks(3);
            var small=view(c);
            small.press(c,small.left()+22,small.top()+small.layout.tabTop(3)+small.layout.tabHeight()/2,0,80);
            capture(c,"99-menu-compact");
            for(int i=0;i<5;i++)ctrl(c,GLFW.GLFW_KEY_KP_SUBTRACT);
            checkScale(c,65);
            c.getInput().resizeWindow(640,480);
            c.waitTicks(3);
            capture(c,"100-menu-min");
            view(c).scale(c,0,65,100);
            ctrl(c,GLFW.GLFW_KEY_MINUS);
            ctrl(c,GLFW.GLFW_KEY_0);
            checkScale(c,100);
            System.out.println("[VisionMod][MENU_SCALE] PASS: scale buttons, keys, wheel, persistence, search, nested hitbox palette drag and close, compact reset");
        } finally {
            c.setScreen(()->null);
            c.runOnClient(mc->{
                VisionAppearance.menuScale=old;VisionAppearance.save();
                VisionAdvanced.hitboxColor=color;VisionAdvanced.save();
                mc.options.guiScale().set(gui);
            });
            c.getInput().resizeWindow(854,480);
            c.waitTicks(2);
        }
    }
}
