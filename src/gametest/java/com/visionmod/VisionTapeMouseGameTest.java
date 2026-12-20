package com.visionmod;

import java.util.Arrays;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import org.lwjgl.glfw.GLFW;
import static com.visionmod.GuiTestInput.*;

/** Native GUI events and server-confirmed actions in an isolated creative world. */
final class VisionTapeMouseGameTest {
    private static final BlockPos WALL=new BlockPos(14,-59,5);
    private static final int KEY=GLFW.GLFW_KEY_K;

    private record Controls(int left,int top,int half,int saveX,int saveY) {
        int right(){return left+half+12;}
        void unit(ClientGameTestContext c,int index) {
            int width=(half-8)/3;
            click(c,right()+index*(width+4)+width/2,top+76,0);
        }
    }

    private static Controls controls(ClientGameTestContext c) {
        return c.computeOnClient(mc->{
            check(mc.screen instanceof VisionTapeMouseScreen,"Tape Mouse editor did not open");
            var editor=(VisionTapeMouseScreen)mc.screen;
            return new Controls(editor.x+16,editor.layout.bodyTop(),(editor.w-44)/2,editor.x+editor.w-55,editor.y+editor.h-19);
        });
    }

    private static void settings(ClientGameTestContext c)throws Exception {
        c.getInput().resizeWindow(1280,720);
        c.waitTicks(3);
        var panel=VisionBindingGameTest.open(c,"Tape Mouse");
        VisualWorldGameTest.capture(c,"100-tape-mouse-panel");
        click(c,panel.x()+12,panel.center(2),0);
        c.waitTicks(2);
        var p=controls(c);
        click(c,p.right()+p.half()/2,p.top()+26,0);
        p.unit(c,1);
        c.runOnClient(mc->((EditBox)field(mc.screen,"amount")).setValue(""));
        click(c,p.saveX(),p.saveY(),0);
        c.waitTicks(1);
        c.runOnClient(mc->{
            check(mc.screen instanceof VisionTapeMouseScreen && !TapeMouse.right(),"Empty interval changed active settings");
            ((EditBox)field(mc.screen,"amount")).setValue("1");
        });
        move(c,p.left()+p.half()/2,p.top()+76);
        c.getInput().scroll(1);
        c.waitTicks(1);
        c.runOnClient(mc->check("2".equals(((EditBox)field(mc.screen,"amount")).getValue()),"Interval scroll failed"));
        click(c,p.left()+12,p.top()+76,0);
        click(c,p.left()+p.half()-12,p.top()+76,0);
        move(c,2,2);
        c.waitTicks(3);
        VisualWorldGameTest.capture(c,"101-tape-mouse");
        click(c,p.saveX(),p.saveY(),0);
        c.waitTicks(2);
        c.runOnClient(mc->{
            check(TapeMouse.right() && TapeMouse.unit()==1 && TapeMouse.amount()==2,"Right button or seconds lost");
            check(!TapeMouse.enabled(),"Saving settings unexpectedly started automatic clicks");
            VisionHotkeys.assign(VisionHotkeys.TAPE_MOUSE,KEY);
            try {
                VisionProfiles.save("tapemouse-test");
                var older=Arrays.copyOf(VisionHotkeys.snapshot(),95);
                VisionHotkeys.replaceAll(older);
                check(VisionHotkeys.code(VisionHotkeys.TAPE_MOUSE)==0,"Old binding list unexpectedly assigned Tape Mouse");
                TapeMouse.configure(false,10,2);
                VisionProfiles.load("tapemouse-test");
                VisionProfiles.delete("tapemouse-test");
            } catch(Exception e) {throw new AssertionError(e);}
            check(TapeMouse.right() && TapeMouse.unit()==1 && TapeMouse.amount()==2 &&
                VisionHotkeys.code(VisionHotkeys.TAPE_MOUSE)==KEY,"Profile lost timing or binding");
        });
        c.getInput().resizeWindow(640,480);
        c.waitTicks(2);
        c.setScreen(VisionTapeMouseScreen::new);
        c.waitTicks(2);
        p=controls(c);
        click(c,p.left()+p.half()/2,p.top()+26,0);
        p.unit(c,2);
        move(c,2,2);
        c.waitTicks(2);
        VisualWorldGameTest.capture(c,"102-tape-mouse-compact");
        click(c,p.saveX(),p.saveY(),0);
        c.waitTicks(2);
        c.runOnClient(mc->check(!TapeMouse.right() && TapeMouse.unit()==2 && TapeMouse.amount()==2,"Compact left/minute controls"));
        c.setScreen(VisionTapeMouseScreen::new);
        c.waitTicks(2);
        p=controls(c);
        p.unit(c,0);
        c.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        c.waitTicks(1);
        c.runOnClient(mc->check(TapeMouse.unit()==2,"Cancel should discard the draft"));
        c.setScreen(()->null);
        c.getInput().resizeWindow(854,480);
        c.waitTicks(3);
    }

    private static void toggle(ClientGameTestContext c,boolean expected) {
        c.getInput().holdKey(KEY);
        try { c.waitTicks(2); } finally { c.getInput().releaseKey(KEY); }
        c.waitTicks(1);
        c.runOnClient(mc->check(TapeMouse.enabled()==expected,"Tape Mouse binding did not toggle exactly once"));
    }

    private static void actions(ClientGameTestContext c,TestSingleplayerContext world) {
        var server=world.getServer();
        server.runCommand("tp @p 14.5 -60 1.5 0 0");
        server.runCommand("item replace entity @p hotbar.0 with minecraft:dirt 16");
        server.runCommand("setblock 14 -59 5 minecraft:stone");
        c.runOnClient(mc->{
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.setWindowActive(true);
            mc.mouseHandler.grabMouse();
            mc.player.getInventory().setSelectedSlot(0);
        });
        c.waitFor(mc->mc.player.getMainHandItem().is(Items.DIRT) &&
            mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(WALL),100);
        c.setScreen(VisionTapeMouseScreen::new);
        c.runOnClient(mc->{
            TapeMouse.configure(true,1,0);
            TapeMouse.toggle();
        });
        c.waitTicks(10);
        c.runOnClient(mc->check(TapeMouse.enabled() && mc.screen instanceof VisionTapeMouseScreen &&
            mc.level.getBlockState(WALL.north()).isAir(),"Editor did not suspend clicks"));
        c.setScreen(()->null);
        c.runOnClient(mc->{mc.mouseHandler.grabMouse();mc.setWindowActive(false);});
        c.waitTicks(6);
        c.runOnClient(mc->{
            check(mc.level.getBlockState(WALL.north()).isAir(),"Clicked while unfocused");
            VisionModClient.enabled=false;
            mc.setWindowActive(true);
        });
        c.waitTicks(6);
        c.runOnClient(mc->{
            check(mc.level.getBlockState(WALL.north()).isAir(),"Clicked with Vision disabled");
            VisionModClient.enabled=true;
            mc.mouseHandler.grabMouse();
        });
        c.waitFor(mc->mc.level.getBlockState(WALL.north(2)).is(Blocks.DIRT),100);
        toggle(c,false);
        c.waitTicks(4);
        server.runOnServer(s->check(s.overworld().getBlockState(WALL.north()).is(Blocks.DIRT) &&
            s.overworld().getBlockState(WALL.north(2)).is(Blocks.DIRT),"Repeated right clicks did not reach server"));
        c.runOnClient(mc->TapeMouse.configure(false,1,0));
        toggle(c,true);
        c.waitFor(mc->mc.level.getBlockState(WALL.north()).isAir(),100);
        toggle(c,false);
        c.waitTicks(5);
        server.runOnServer(s->check(s.overworld().getBlockState(WALL.north()).isAir() &&
            s.overworld().getBlockState(WALL.north(2)).isAir(),"Repeated attacks did not reach server"));
        server.runCommand("setblock 14 -59 3 minecraft:stone");
        c.waitFor(mc->mc.level.getBlockState(WALL.north(2)).is(Blocks.STONE),40);
        c.waitTicks(10);
        server.runOnServer(s->check(s.overworld().getBlockState(WALL.north(2)).is(Blocks.STONE),"Click after toggle off"));
        server.runCommand("fill 14 -59 2 14 -59 5 air");
    }

    static void run(ClientGameTestContext c,TestSingleplayerContext world)throws Exception {
        var bindings=c.computeOnClient(mc->VisionHotkeys.snapshot());
        var previous=c.computeOnClient(mc->TapeMouse.settings());
        boolean wasEnabled=c.computeOnClient(mc->VisionModClient.enabled);
        var menuScale=c.computeOnClient(mc->VisionAppearance.menuScale);
        int gui=c.computeOnClient(mc->mc.options.guiScale().get());
        try {
            c.runOnClient(mc->{
                VisionModClient.enabled=true;
                mc.options.guiScale().set(2);
                VisionAppearance.menuScale=MenuScale.DEFAULT;
                mc.getToastManager().clear();
                check(!TapeMouse.enabled(),"Unexpected automatic activation");
                TapeMouse.configure(false,500,0);
            });
            settings(c);
            actions(c,world);
            System.out.println("[VisionMod][TAPE_MOUSE] PASS: editor, compact, units, validation, profiles, legacy keys, scroll, cancel, menu/focus/master pause, server placement and attack, toggle off");
        } finally {
            c.runOnClient(mc->{
                VisionModClient.enabled=wasEnabled;
                TapeMouse.restore(previous);
                VisionAdvanced.save();
                VisionHotkeys.replaceAll(bindings);
                VisionAppearance.menuScale=menuScale;
                mc.options.guiScale().set(gui);
            });
        }
    }
}
