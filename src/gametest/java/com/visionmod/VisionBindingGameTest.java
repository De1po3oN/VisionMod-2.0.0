package com.visionmod;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.EditBox;
import org.lwjgl.glfw.GLFW;
import static com.visionmod.GuiTestInput.*;

final class VisionBindingGameTest {
    private static final int BLUR=VisionHotkeys.CAMERA_BLUR;
    static ModuleLayout open(ClientGameTestContext c,String title) {
        c.setScreen(VisionDashboardScreen::new);
        c.waitTicks(2);
        var card=c.computeOnClient(mc->{
            var l=DashboardLayout.of(mc.screen.width,mc.screen.height);
            ((EditBox)field(mc.screen,"search")).setValue(title);
            return new int[]{(mc.screen.width-l.width())/2+l.cardLeft(0)+13,(mc.screen.height-l.height())/2+l.cardTop(0)+14};
        });
        click(c,card[0],card[1],1);
        c.waitTicks(2);
        return c.computeOnClient(mc->((VisionDashboardScreen)mc.screen).detailLayout());
    }
    private static void change(ClientGameTestContext c,ModuleLayout p) {
        click(c,p.keyX(VisionHotkeys.code(BLUR)!=0)+15,p.center(1),0);
        c.waitTicks(2);
        c.runOnClient(mc->check(mc.screen instanceof VisionBindScreen,"Binding chip did not open"));
    }
    static void run(ClientGameTestContext c) throws Exception {
        int[] saved=c.computeOnClient(mc->VisionHotkeys.snapshot());
        boolean enabled=c.computeOnClient(mc->VisionAdvanced.cameraBlur);
        int scale=c.computeOnClient(mc->mc.options.guiScale().get());
        try {
            c.runOnClient(mc->{
                mc.options.guiScale().set(2);
                @SuppressWarnings("unchecked") var modules=(List<VisionDashboardScreen.Module>)field(VisionMenuSession.dashboard(),"CATALOG");
                var seen = new HashSet<Integer>();
                for (var module : modules) check(module.binding()>=0 && module.binding()<VisionHotkeys.count() && seen.add(module.binding()),
                    "Invalid or duplicate slot for "+module.title());
                check(seen.size()==83,"Module count "+seen.size());
                check(!seen.contains(22) && seen.contains(16) && seen.contains(55) && VisionHotkeys.ore(0)==23,
                    "Retired tooltip slot or remaining shulker and ore slots changed");
                for (int n : new int[]{33,51,53,56,93,95,96}) {
                    var old = Arrays.copyOf(saved,n);
                    old[22] = GLFW.GLFW_KEY_C; // The retired slot must not conflict with Zoom.
                    VisionHotkeys.replaceAll(old);
                    old[22] = 0;
                    check(Arrays.equals(Arrays.copyOf(old,VisionHotkeys.count()),VisionHotkeys.snapshot()),"Legacy slots "+n);
                }
                VisionHotkeys.assign(22, GLFW.GLFW_KEY_C);
                check(VisionHotkeys.code(22)==0, "Retired tooltip is still assignable");
                VisionHotkeys.replaceAll(saved);
            });
            c.getInput().resizeWindow(640,480);c.waitTicks(2);
            var p=open(c,"Snowflakes");
            check(p.rows()==4 && p.row(3)+p.rowHeight()<p.top()+p.height(),"Four row layout does not fit");
            VisualWorldGameTest.capture(c,"60-settings-compact");
            p=open(c,"Motion Blur");
            change(c,p);
            c.getInput().pressKey(GLFW.GLFW_KEY_K);c.waitTicks(2);
            c.runOnClient(mc->{
                check(mc.screen instanceof VisionDashboardScreen && VisionHotkeys.code(BLUR)==GLFW.GLFW_KEY_K,"New hotkey");
                check(VisionAdvanced.cameraBlur==enabled,"Assignment triggered the action");
                try {
                    VisionProfiles.save("binding-test");
                    var path = VisionProfiles.directory().resolve("binding-test.json");
                    var profile = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                    check(!profile.has("shulkerTooltip") && profile.has("shulkerGrid") && profile.has("shulkerHud"),
                        "Incorrect shulker options in exported profile");
                    profile.addProperty("shulkerTooltip", true);
                    var keys = profile.getAsJsonArray("hotkeys");
                    keys.set(22, keys.get(BLUR));
                    Files.writeString(path, profile.toString());
                    VisionHotkeys.assign(BLUR,0);
                    VisionProfiles.load("binding-test");
                    VisionProfiles.delete("binding-test");
                    check(VisionHotkeys.owner(GLFW.GLFW_KEY_K)==BLUR && VisionHotkeys.code(22)==0,
                        "Retired tooltip interfered with a profile binding");
                } catch(Exception e) {throw new AssertionError(e);}
            });
            VisualWorldGameTest.capture(c,"61-settings-bound");
            change(c,p);
            c.getInput().pressKey(GLFW.GLFW_KEY_C);c.waitTicks(2);
            c.runOnClient(mc->check(mc.screen instanceof VisionBindScreen && VisionHotkeys.code(BLUR)==GLFW.GLFW_KEY_K,"Conflict silently replaced a key"));
            VisualWorldGameTest.capture(c,"62-settings-conflict");
            c.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);c.waitTicks(2);
            c.runOnClient(mc->check(VisionHotkeys.code(BLUR)==GLFW.GLFW_KEY_K && VisionHotkeys.code(VisionHotkeys.extra(4))==GLFW.GLFW_KEY_C,"Cancel changed a binding"));
            click(c,p.closeX()+4,p.closeY()+4,0);c.waitTicks(1);
            c.runOnClient(mc->check(field(mc.screen,"details")==null,"Close missed its visible corner"));
            var close=c.computeOnClient(mc->{
                var l=DashboardLayout.of(mc.screen.width,mc.screen.height);
                return new int[]{(mc.screen.width-l.width())/2+l.closeLeft()+7,(mc.screen.height-l.height())/2+l.closeTop()+7};
            });
            click(c,close[0],close[1],0);c.waitTicks(2);
            c.runOnClient(mc->check(mc.screen==null,"Main X did not close the dashboard"));
            c.getInput().holdKey(GLFW.GLFW_KEY_K);c.waitTicks(3);
            c.runOnClient(mc->check(VisionAdvanced.cameraBlur!=enabled,"Assigned key did not toggle the module"));
            c.getInput().releaseKey(GLFW.GLFW_KEY_K);c.waitTicks(1);
            c.getInput().resizeWindow(1280,720);c.waitTicks(2);
            p=open(c,"Motion Blur");
            change(c,p);
            c.getInput().pressKey(GLFW.GLFW_KEY_C);c.waitTicks(1);
            c.getInput().pressKey(GLFW.GLFW_KEY_ENTER);c.waitTicks(2);
            c.runOnClient(mc->check(VisionHotkeys.owner(GLFW.GLFW_KEY_C)==BLUR && VisionHotkeys.code(VisionHotkeys.extra(4))==0,"Confirmed replacement"));
            change(c,p);
            click(c,p.x()+p.w()/2,p.center(1),3);c.waitTicks(2);
            c.runOnClient(mc->check(VisionHotkeys.code(BLUR)==-4,"Mouse 4 missed"));
            click(c,p.clearX()+18,p.center(1),0);c.waitTicks(1);
            c.runOnClient(mc->check(VisionHotkeys.code(BLUR)==0,"Clear button failed"));
            var lyrics=open(c,"World Lyrics");
            click(c,lyrics.x()+4,lyrics.top()+14,0);
            click(c,lyrics.x(),lyrics.row(1)-2,0);
            c.waitTicks(2);
            c.runOnClient(mc->check(mc.screen instanceof VisionDashboardScreen && field(mc.screen,"details")!=null,
                "Header or gap changed active module"));
            VisualWorldGameTest.capture(c,"63-settings-lyrics");
            click(c,lyrics.x()+40,lyrics.center(2),0);c.waitTicks(2);
            c.runOnClient(mc->check(mc.screen instanceof VisionLyricsScreen,"Lyrics options did not open"));
            c.setScreen(PerformanceScreen::new);c.waitTicks(2);
            VisualWorldGameTest.capture(c,"64-settings-performance");
            var loc=c.computeOnClient(mc->PanelLayout.of(mc.screen.width,mc.screen.height));
            click(c,loc.rowX(0)+loc.rowWidth()-33,loc.rowY(0)+17,0);c.waitTicks(2);
            c.runOnClient(mc->check(mc.screen instanceof VisionBindScreen,"Performance bind control"));
            int preset=c.computeOnClient(mc->VisionHotkeys.code(VisionHotkeys.preset(0)));
            c.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_SHIFT);c.waitTicks(2);
            c.runOnClient(mc->check(mc.screen instanceof VisionBindScreen && !((String)field(mc.screen,"warning")).isEmpty(),"Reserved menu key"));
            click(c,loc.x()+loc.width()/2,loc.y()+loc.height()/2-15,0);c.waitTicks(2);
            c.runOnClient(mc->check(mc.screen instanceof VisionBindScreen && (int)field(mc.screen,"pending")==-1,"Missing Minecraft conflict"));
            var cancel=c.computeOnClient(mc->new int[]{(mc.screen.width+Math.min(354,mc.screen.width-24))/2-28,mc.screen.height/2-74});
            click(c,cancel[0],cancel[1],0);c.waitTicks(2);
            c.runOnClient(mc->check(mc.screen instanceof PerformanceScreen && VisionHotkeys.code(VisionHotkeys.preset(0))==preset,
                "Binding X changed the key instead of cancelling"));
            click(c,loc.x()+loc.width()-24,loc.y()+22,0);c.waitTicks(2);
            c.runOnClient(mc->check(mc.screen instanceof VisionDashboardScreen,"Editor X did not go back"));
            System.out.println("[VisionMod][BINDS] PASS: 83 modules, retired slot, old and current profiles, keyboard, gameplay, conflict, cancel, confirm, mouse, clear, nested settings, reserved keys and four close buttons");
        } finally {
            c.setScreen(()->null);
            c.runOnClient(mc->{VisionHotkeys.replaceAll(saved);VisionAdvanced.cameraBlur=enabled;VisionAdvanced.save();mc.options.guiScale().set(scale);});
            c.getInput().resizeWindow(854,480);c.waitTicks(2);
        }
    }
}
