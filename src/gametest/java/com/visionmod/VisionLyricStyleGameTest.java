package com.visionmod;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.EditBox;
import org.lwjgl.glfw.GLFW;
import static com.visionmod.GuiTestInput.*;

final class VisionLyricStyleGameTest {
    private static void choose(ClientGameTestContext c,int row,int option) {
        int[] point=c.computeOnClient(mc->{
            var screen=(VisionLyricStyleScreen)mc.screen;
            return new int[]{screen.optionX(row,option)+12,screen.row(row)+10};
        });
        click(c,point[0],point[1],0);c.waitTicks(1);
    }
    private static void color(ClientGameTestContext c,boolean edge,String hex) {
        int[] point=c.computeOnClient(mc->{
            var screen=(VisionLyricStyleScreen)mc.screen;
            return new int[]{screen.x+(edge?screen.w-48:48),screen.row(2)+9};
        });
        click(c,point[0],point[1],0);c.waitTicks(1);
        c.runOnClient(mc->{
            check(mc.screen instanceof OreColorPickerScreen,"Colour picker not open");
            ((EditBox)field(mc.screen,"field")).setValue(hex);
        });
        c.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);c.waitTicks(2);
        c.runOnClient(mc->check(mc.screen instanceof VisionLyricStyleScreen,"Colour picker lost style editor"));
    }
    static void run(ClientGameTestContext c)throws Exception{
        var anchor=c.computeOnClient(mc->VisionWorldLyrics.lastAnchor());
        c.setScreen(VisionLyricsScreen::new);c.waitTicks(2);
        var l=c.computeOnClient(mc->((VisionLyricsScreen)mc.screen).layout);
        click(c,l.x()+l.width()-70,l.bodyTop()+11,0);c.waitTicks(2);
        for(var face:LyricStyle.Face.values()){
            choose(c,0,face.ordinal());
            c.runOnClient(mc->check(VisionAdvanced.lyricFont==face,"Could not select "+face));
        }
        for(var edge:LyricStyle.Edge.values()){
            choose(c,1,edge.ordinal());
            c.runOnClient(mc->check(VisionAdvanced.lyricOutline==edge,"Could not select "+edge));
        }
        c.runOnClient(mc->VisionLyricsPresenceGameTest.refreshPausedTrack());
        choose(c,0,LyricStyle.Face.CAVEAT.ordinal());
        choose(c,1,LyricStyle.Edge.NONE.ordinal());
        color(c,false,"#FFDC82");
        c.runOnClient(mc->check(VisionAdvanced.lyricOutline==LyricStyle.Edge.NONE,"Text colour enabled outline"));
        color(c,true,"#39214C");
        c.runOnClient(mc->check(VisionAdvanced.lyricOutline==LyricStyle.Edge.THIN,"Outline colour stayed invisible"));
        choose(c,1,LyricStyle.Edge.MEDIUM.ordinal());
        c.runOnClient(mc->{
            check(VisionAdvanced.lyricColor==0xFFFFDC82 && VisionAdvanced.lyricOutlineColor==0xFF39214C,"Independent palette values");
            check(VisionWorldLyrics.lastAnchor().equals(anchor),"Style change moved world text");
            try {
                VisionProfiles.save("lyric-style-test");
                VisionAdvanced.lyricFont=LyricStyle.Face.PIXEL;
                VisionAdvanced.lyricOutline=LyricStyle.Edge.NONE;
                VisionAdvanced.lyricOutlineColor=0xFFFFFFFF;
                VisionAdvanced.load();
                check(VisionAdvanced.lyricFont==LyricStyle.Face.CAVEAT && VisionAdvanced.lyricOutline==LyricStyle.Edge.MEDIUM &&
                    VisionAdvanced.lyricOutlineColor==0xFF39214C,"Config did not restore lyric style");
                VisionAdvanced.lyricFont=LyricStyle.Face.SERIF;
                VisionAdvanced.lyricColor=0xFF000000;
                VisionAdvanced.lyricOutline=LyricStyle.Edge.THICK;
                VisionProfiles.load("lyric-style-test");
                VisionProfiles.delete("lyric-style-test");
                check(VisionAdvanced.lyricFont==LyricStyle.Face.CAVEAT && VisionAdvanced.lyricOutline==LyricStyle.Edge.MEDIUM &&
                    VisionAdvanced.lyricColor==0xFFFFDC82 && VisionAdvanced.lyricOutlineColor==0xFF39214C,"Profile did not restore lyric style");
            } catch(Exception e){throw new AssertionError(e);}
        });
        move(c,l.x()+6,l.y()+6);c.waitTicks(4);
        VisualWorldGameTest.capture(c,"69-lyrics-style");
        click(c,l.x()+l.width()/2,l.bodyTop()+12,0);c.waitTicks(2);
        VisualWorldGameTest.capture(c,"70-lyrics-light");
        c.setScreen(()->null);c.waitTicks(5);
        VisualWorldGameTest.capture(c,"71-lyrics-caveat");
        c.getInput().resizeWindow(640,480);c.waitTicks(3);
        c.setScreen(()->new VisionLyricStyleScreen(new VisionLyricsScreen()));c.waitTicks(2);
        choose(c,0,LyricStyle.Face.SERIF.ordinal());
        choose(c,1,LyricStyle.Edge.THIN.ordinal());
        var compact=c.computeOnClient(mc->((VisionLyricStyleScreen)mc.screen).layout);
        move(c,compact.x()+compact.width()/2,compact.bodyTop()+11);
        c.getInput().scroll(1);c.waitTicks(2);
        c.runOnClient(mc->check(VisionAdvanced.lyricSize==110,"Wheel did not resize the text sample"));
        VisualWorldGameTest.capture(c,"72-lyrics-compact");
        click(c,compact.x()+46,compact.y()+compact.height()-20,0);c.waitTicks(2);
        c.runOnClient(mc->check(VisionAdvanced.lyricFont==LyricStyle.Face.INTER && VisionAdvanced.lyricOutline==LyricStyle.Edge.SHADOW &&
            VisionAdvanced.lyricSize==100 && VisionAdvanced.lyricColor==LyricStyle.DEFAULT_TEXT &&
            VisionAdvanced.lyricOutlineColor==LyricStyle.DEFAULT_EDGE,"Reset style"));
        c.setScreen(()->null);c.getInput().resizeWindow(1440,900);c.waitTicks(3);
        System.out.println("[VisionMod][LYRIC_STYLE] PASS: fonts, outlines, independent palettes, config, profile, anchor, size and reset");
    }
}
