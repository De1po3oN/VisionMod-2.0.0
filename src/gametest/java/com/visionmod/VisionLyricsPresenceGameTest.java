package com.visionmod;

import java.nio.file.Path;
import java.util.UUID;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Avatar;
import static com.visionmod.GuiTestInput.check;

/** Real world text submissions and a real integrated-server presence handshake. */
final class VisionLyricsPresenceGameTest {
    static void run(ClientGameTestContext context,TestSingleplayerContext world)throws Exception{
        context.runOnClient(mc->{
            // Keep the host's missing/real media session and HTTP lookup from replacing
            // our controlled, paused track. Native/HTTP integrations have separate tests.
            try{
                var stop=VisionMediaSession.class.getDeclaredMethod("stop");stop.setAccessible(true);stop.invoke(null);
                var retry=VisionMediaSession.class.getDeclaredField("retryAt");retry.setAccessible(true);retry.setLong(null,Long.MAX_VALUE);
            }catch(ReflectiveOperationException error){throw new AssertionError(error);}
            VisionModClient.enabled=true;VisionAppearance.playerBadge=true;
            if(!VisionExtendedFeatures.enabled(3))VisionExtendedFeatures.toggle(3);
            mc.options.hideGui=true;mc.options.setCameraType(CameraType.FIRST_PERSON);
            VisionLyricsSource.clearMediaTrack();VisionExtendedFeatures.setCustomText("VISION · Текст перед камерой");
        });
        VisionWorldPlaneGameTest.run(context,world);
        context.runOnClient(mc->mc.options.hideGui=false);
        context.waitTicks(3);
        context.runOnClient(mc->{
            VisionLyricsSource.receiveMediaTrack("Test","Artist","Synced song",1500,true);
            String fixture="[00:01.00]FIRST TIMED LINE\n[00:02.00]SECOND TIMED LINE\n[00:03.00]";
            try{
                var field=VisionLyricsLookup.class.getDeclaredField("CACHE");field.setAccessible(true);
                @SuppressWarnings("unchecked") var cache=(java.util.Map<String,LyricsResult>)field.get(null);
                cache.put("Artist\nSynced song\n0",new LyricsResult(fixture,"","Fixture"));
            }catch(ReflectiveOperationException error){throw new AssertionError(error);}
            VisionLyricsSource.setMediaLyrics("Artist","Synced song",fixture);
        });context.waitTicks(1);
        context.runOnClient(mc->{
            check(VisionWorldLyrics.lastRenderedText().equals("FIRST TIMED LINE"),"Timed world line did not render");
            check(VisionLyricsSource.caption().cue()==1000,"Timed line switched early");
        });
        var first=context.computeOnClient(mc->VisionWorldLyrics.lastAnchor());
        context.waitTicks(6);
        VisualWorldGameTest.capture(context,"lyrics-current");
        context.runOnClient(mc->{
            mc.player.setYRot(73);mc.player.yRotO=73;
            mc.player.setXRot(-16);mc.player.xRotO=-16;
        });
        context.waitTicks(5);
        context.runOnClient(mc->{
            check(first.equals(VisionWorldLyrics.lastAnchor()),"Turning dragged the active lyric");
            check(VisionWorldLyrics.lastRenderedText().equals("FIRST TIMED LINE"),"Turning changed the lyric");
            check(Math.abs(mc.gameRenderer.getMainCamera().yRot()-73)<1,"Camera did not turn");
        });
        VisualWorldGameTest.capture(context,"65-lyrics-before-cue");
        int before=rightSideGlyphs("65-lyrics-before-cue");
        context.setScreen(VisionLyricsScreen::new);
        context.waitTicks(2);
        double[] sync=context.computeOnClient(mc->{
            var screen=(VisionLyricsScreen)mc.screen;
            int half=(screen.w-42)/2;
            return new double[]{screen.x+26+half*2-14,screen.layout.bodyBottom()-36,screen.x+26+half+half/2};
        });
        GuiTestInput.move(context,sync[2],sync[1]);context.getInput().scroll(1);context.waitTicks(1);
        context.runOnClient(mc->check(VisionLyricsSource.advanceMs()==50,"Fine adjustment missed"));
        context.getInput().scroll(-1);context.waitTicks(1);
        GuiTestInput.click(context,sync[0],sync[1],0);
        GuiTestInput.click(context,sync[0],sync[1],0);
        context.waitTicks(2);
        context.runOnClient(mc->{
            var clip=mc.gameRenderer.projectPointToScreen(VisionWorldLyrics.lastAnchor());
            check(clip.x>0 && clip.x<1 && Math.abs(clip.y)<1,"Second line missed the right side of the viewport");
            var window=mc.getWindow();
            var armor=VisionHudLayout.get(VisionHudLayout.Widget.ARMOR_COLOR,window.getGuiScaledWidth(),window.getGuiScaledHeight());
            check(VisionHudLayout.occupiedBounds().contains(new HudPacking.Rect(armor.x(),armor.y(),armor.width(),armor.height())),
                "The open menu lost the armour HUD bounds");
            VisionWorldPlaneGameTest.assertFacing(mc);
            check(VisionWorldLyrics.scattering(),"Previous line did not scatter on the cue");
        });
        context.runOnClient(mc->check(VisionLyricsSource.advanceMs()==500 &&
            VisionLyricsSource.current().equals("SECOND TIMED LINE"),"Two + clicks should advance by 500ms"));
        context.setScreen(()->null);context.waitTicks(6);
        VisualWorldGameTest.capture(context,"66-lyrics-on-cue");
        int onCue=rightSideGlyphs("66-lyrics-on-cue");
        check(onCue>100 && before<onCue/10,"Unexpected next-line pixels before/on cue: "+before+"/"+onCue);
        System.out.println("[VisionMod][LYRIC_CUE] PASS: pixels before/on cue "+before+"/"+onCue+", camera turn, dust, 50ms wheel, 250ms buttons");
        context.setScreen(VisionLyricsScreen::new);context.waitTicks(2);
        GuiTestInput.click(context,sync[2],sync[1],0);
        context.setScreen(()->null);
        context.waitTicks(2);
        context.runOnClient(mc->{
            check(VisionLyricsSource.advanceMs()==0 && VisionWorldLyrics.lastRenderedText().equals("FIRST TIMED LINE"),"Reset did not restore native timing");
            VisionLyricsSource.receiveMediaTrack("Test","Artist","Synced song",2500,true);
        });context.waitTicks(4);
        VisualWorldGameTest.capture(context,"lyrics-dust");
        context.runOnClient(mc->{
            mc.options.hideGui=true;
            mc.player.setYRot(0);mc.player.yRotO=0;
            mc.player.setXRot(0);mc.player.xRotO=0;
        });
        context.runOnClient(mc->{
            check(VisionWorldLyrics.lastRenderedText().equals("SECOND TIMED LINE"),"World text retained a stale line after seek");
            VisionLyricsSource.receiveMediaTrack("Test","Artist","Synced song",3500,true);
        });context.waitTicks(2);
        long blank=context.computeOnClient(mc->VisionWorldLyrics.renderedFrames());context.waitTicks(2);
        context.runOnClient(mc->check(blank==VisionWorldLyrics.renderedFrames(),"Instrumental gap submitted a placeholder world panel"));
        context.getInput().resizeWindow(1440,900);
        int oldScale=context.computeOnClient(mc->mc.options.guiScale().get());
        context.runOnClient(mc->{mc.options.guiScale().set(2);mc.options.hideGui=false;});
        context.waitTicks(4);
        context.runOnClient(mc->{
            refreshPausedTrack();
            VisionLyricsSource.setMediaLyrics("Artist","Synced song","[00:01]Погасли фонари\n[00:05]А город всё не спит");
        });
        context.waitTicks(8);
        VisualWorldGameTest.capture(context,"67-lyrics-ru");
        VisionLyricStyleGameTest.run(context);
        int originalFov=context.computeOnClient(mc->mc.options.fov().get());
        context.runOnClient(mc->{mc.options.fov().set(110);mc.options.hideGui=true;});
        context.waitTicks(3);
        context.runOnClient(mc->{
            refreshPausedTrack();
            VisionLyricsSource.setMediaLyrics("Artist","Synced song","[00:01]Погасли фонари, а город всё не спит");
        });
        context.waitTicks(8);
        context.runOnClient(mc->VisionWorldPlaneGameTest.assertPlacement(mc,WorldLyricMotion.spot(0)));
        VisualWorldGameTest.capture(context,"68-lyrics-fov110");
        context.runOnClient(mc->{mc.options.fov().set(originalFov);mc.options.guiScale().set(oldScale);mc.options.hideGui=true;});
        context.getInput().resizeWindow(854,480);context.waitTicks(3);
        context.runOnClient(mc->{
            refreshPausedTrack();
            VisionLyricsSource.setMediaLyrics("Artist","Synced song","[00:00]"+"Слова песни ".repeat(10).strip());
        });context.waitTicks(2);
        context.runOnClient(mc->check(VisionWorldLyrics.lastRenderedRows()>3,"A long timed line was truncated to three render rows"));
        VisualWorldGameTest.capture(context,"26-complete-long-lyric-line");
        context.runOnClient(mc->{
            refreshPausedTrack();
            var plain=new LyricsResult("","First plain line\nSecond plain line","Fixture");
            VisionLyricsSource.setMediaLyrics("Artist","Synced song",plain);
            try{
                var field=VisionLyricsLookup.class.getDeclaredField("CACHE");field.setAccessible(true);
                @SuppressWarnings("unchecked") var cache=(java.util.Map<String,LyricsResult>)field.get(null);cache.put("Artist\nSynced song\n0",plain);
            }catch(ReflectiveOperationException error){throw new AssertionError(error);}
        });context.waitTicks(2);
        context.runOnClient(mc->check(VisionLyricsSource.plainMode()&&VisionLyricsSource.progress()<0&&VisionWorldLyrics.lastRenderedText().equals("First plain line"),"Plain words were lost or presented as timed lyrics"));
        context.setScreen(VisionLyricsScreen::new);context.waitTicks(2);
        double[] next=context.computeOnClient(mc->{var screen=(VisionLyricsScreen)mc.screen;int half=(screen.w-42)/2;return new double[]{screen.x+26+half+half-15,screen.layout.bodyBottom()-36};});
        GuiTestInput.click(context,next[0],next[1],0);context.waitTicks(2);
        context.runOnClient(mc->check(VisionLyricsSource.plainLineIndex()==1&&VisionWorldLyrics.lastRenderedText().equals("Second plain line"),"Real plain-line GUI control did not update the world model"));
        double[] yandex=context.computeOnClient(mc->{var screen=(VisionLyricsScreen)mc.screen;return new double[]{screen.x+30,screen.layout.bodyBottom()-36};});
        GuiTestInput.click(context,yandex[0],yandex[1],0);context.waitTicks(2);
        context.runOnClient(mc->{
            check(mc.screen instanceof VisionYandexScreen,"Yandex access editor did not open");
            var box=(net.minecraft.client.gui.components.EditBox)GuiTestInput.field(mc.screen,"token");box.setValue("fixture-token-never-submitted");box.setFocused(false);
            check(!YandexMusicAccess.connected(),"Editing a token field submitted it before connection");
        });
        VisualWorldGameTest.capture(context,"25-yandex-access-editor");
        runVocals(context);
        runTitlePicker(context);
        runSpeedClip(context);
        runManualImport(context);
        context.setScreen(()->null);
        context.runOnClient(mc->{VisionLyricsSource.clearMediaTrack();VisionExtendedFeatures.setCustomText("");mc.options.hideGui=false;});
        context.waitFor(mc->VisionPresenceClient.confirmed(mc.player.getUUID()),100);
        context.runOnClient(mc->{
            UUID id=mc.player.getUUID();
            Component name=Component.literal("Player");
            check(VisionPresenceClient.decorate(id,name).getString().equals("Player  V"),"Confirmed player has no badge");
            check(name.getString().equals("Player"),"Badge mutated the original server nickname");
            check(VisionPresenceClient.decorate(UUID.randomUUID(),name)==name,"Unknown player incorrectly marked as a mod user");
            var tab=mc.gui.getTabList();var info=mc.getConnection().getPlayerInfo(id);
            check(info!=null&&tab.getNameForDisplay(info).getString().endsWith("  V"),"Real TAB hook omitted the badge");
            // Exercise the actual injected renderer with a nonlocal avatar carrying the confirmed identity.
            try{
                var avatar=new RemotePlayer(mc.level,mc.player.getGameProfile());
                avatar.setPos(mc.player.getX()+1,mc.player.getY(),mc.player.getZ()+2);
                var renderer=mc.getEntityRenderDispatcher().getRenderer(avatar);
                var method=renderer.getClass().getMethod("extractRenderState",Avatar.class,AvatarRenderState.class,float.class);
                var state=new AvatarRenderState();method.invoke(renderer,avatar,state,1f);
                check(state.nameTag!=null&&state.nameTag.getString().endsWith("  V"),"Real avatar name tag hook omitted the badge");
            }catch(ReflectiveOperationException error){throw new AssertionError(error);}
            VisionAppearance.playerBadge=false;
            check(VisionPresenceClient.decorate(id,name)==name,"Badge visibility switch was ignored");
        });
        context.waitFor(mc->!VisionPresenceClient.confirmed(mc.player.getUUID()),100);
        context.runOnClient(mc->VisionAppearance.playerBadge=true);
        context.waitFor(mc->VisionPresenceClient.confirmed(mc.player.getUUID()),100);
        context.runOnClient(mc->VisionModClient.enabled=false);
        context.waitFor(mc->!VisionPresenceClient.confirmed(mc.player.getUUID()),100);
        context.runOnClient(mc->{
            VisionModClient.enabled=true;mc.options.hideGui=false;
            try{var retry=VisionMediaSession.class.getDeclaredField("retryAt");retry.setAccessible(true);retry.setLong(null,0);}
            catch(ReflectiveOperationException error){throw new AssertionError(error);}
        });
        context.waitFor(mc->VisionPresenceClient.confirmed(mc.player.getUUID()),100);
        System.out.println("[VisionMod][LYRICS_PRESENCE] PASS: player-anchored world plane, immediate timed seek, blank interval, plain words and actual paging/Yandex editor, server handshake/withdraw/restore, real name tag/TAB hooks and unknown-player exclusion");
    }

    // After turning away from the first line, the second line's location is clear
    // sky below the armour HUD. Count both translucent and opaque lettering there.
    private static int rightSideGlyphs(String name)throws java.io.IOException{
        var image=ImageIO.read(Path.of("vision-world-captures",name+".png").toFile());
        int count=0;
        for(int y=image.getHeight()*56/100;y<image.getHeight()*71/100;y++)
            for(int x=image.getWidth()*55/100;x<image.getWidth()*94/100;x++){
                int rgb=image.getRGB(x,y);
                if(((rgb>>16)&255)>195 && ((rgb>>8)&255)>200 && (rgb&255)>220)count++;
            }
        return count;
    }

    // The native player normally sends samples even while paused. Refresh the test
    // session between scenes so slow renders can't trigger its ten-second timeout.
    static void refreshPausedTrack(){
        VisionLyricsSource.receiveMediaTrack("Test","Artist","Synced song",3500,true);
    }

    private static void runVocals(ClientGameTestContext context) throws Exception {
        context.runOnClient(mc -> {
            var vocals=java.util.List.of(
                new LyricsResult.Vocal("Север — Рассвет",new LyricsResult("[00:01]Утро\n[00:04]Рассвет","","Fixture",90000)),
                new LyricsResult.Vocal("Юг — Море",new LyricsResult("[00:01]Волны\n[00:08]Море\n[00:10]Прибой\n[00:28]Прилив\n[00:48]Отлив","","Fixture",110000)));
            var mix=LyricVersions.parse(LyricsSearch.query("SoundCloud","Север — Рассвет x Юг — Море (мешап)")).combine(vocals,0);
            try {
                var field=VisionLyricsLookup.class.getDeclaredField("CACHE");field.setAccessible(true);
                @SuppressWarnings("unchecked") var cache=(java.util.Map<String,LyricsResult>)field.get(null);
                cache.put("Микс\nРассвет x Море\n0",mix);
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
            VisionLyricsSource.receiveMediaTrack("Test","Микс","Рассвет x Море",37000,true);
        });
        context.setScreen(VisionLyricsScreen::new);
        context.waitTicks(2);
        double[] open=context.computeOnClient(mc->{
            var screen=(VisionLyricsScreen)mc.screen;
            return new double[]{screen.x+screen.w-140,screen.y+screen.h-19};
        });
        GuiTestInput.click(context,open[0],open[1],0);
        context.waitTicks(2);
        double[] pos=context.computeOnClient(mc->{
            check(mc.screen instanceof VisionVocalScreen,"Vocal picker missing");
            var screen=(VisionVocalScreen)mc.screen;
            return new double[]{screen.x+screen.w-29,screen.layout.bodyTop(),screen.x+screen.w*.75};
        });
        GuiTestInput.click(context,pos[0],pos[1]+54,0);
        GuiTestInput.click(context,pos[0],pos[1]+81,0);
        context.waitTicks(2);
        VisualWorldGameTest.capture(context,"57-vocal-picker");
        GuiTestInput.click(context,pos[2],pos[1]+110,0);
        context.waitTicks(2);
        context.runOnClient(mc->{
            check(mc.screen instanceof VisionLyricsScreen && "Море".equals(VisionWorldLyrics.lastRenderedText()),"Vocal cue alignment failed");
            VisionLyricsSource.receiveMediaTrack("Test","Микс","Рассвет x Море",39000,true);
        });
        context.waitTicks(2);
        context.runOnClient(mc -> check("Прибой".equals(VisionWorldLyrics.lastRenderedText()),"Selected vocal failed to follow seek"));
        context.runOnClient(mc->VisionLyricsSource.receiveMediaTrack("Test","Микс","Рассвет x Море",53000,true));
        GuiTestInput.click(context,open[0],open[1],0);
        context.waitTicks(2);
        GuiTestInput.click(context,pos[0],pos[1]+81,0);
        context.waitTicks(2);
        VisualWorldGameTest.capture(context,"59-vocal-tempo");
        double left=context.computeOnClient(mc->{
            var screen=(VisionVocalScreen)mc.screen;
            return screen.x+screen.w*.25;
        });
        GuiTestInput.click(context,left,pos[1]+110,0);
        context.waitTicks(2);
        context.runOnClient(mc->{
            check(mc.screen instanceof VisionLyricsScreen && "Прилив".equals(VisionWorldLyrics.lastRenderedText()),"Second anchor");
            VisionLyricsSource.receiveMediaTrack("Test","Микс","Рассвет x Море",69000,true);
        });
        context.setScreen(()->null);
        context.waitTicks(2);
        context.runOnClient(mc -> check("Отлив".equals(VisionWorldLyrics.lastRenderedText()),"Two-point tempo did not follow later seek"));
        VisualWorldGameTest.capture(context,"58-vocal-world");
        context.runOnClient(mc -> {
            VisionLyricsSource.receiveMediaTrack("Test","Artist","Synced song",1500,true);
            VisionLyricsLookup.tick();
            check(!VisionLyricsSource.anchored(1),"Vocal alignment leaked to another song");
            VisionLyricsSource.receiveMediaTrack("Test","Микс","Рассвет x Море",69000,true);
            VisionLyricsLookup.tick();
            check(VisionLyricsSource.anchored(1) && "Отлив".equals(VisionLyricsSource.current()),"Replay lost the second vocal or tempo");
            VisionLyricsLookup.automaticSearch();
            check(!VisionLyricsSource.anchored(1) && VisionLyricsSource.vocalIndex()==0,"Auto did not clear the remembered selection");
        });
        System.out.println("[VisionMod][VOCALS] PASS: second song and line, alignment at 37s and 53s, seek to 69s, world text, replay and reset");
    }

    private static void runTitlePicker(ClientGameTestContext context) throws Exception {
        context.runOnClient(mc -> {
            var choices=LyricsSearch.selectRecording("""
                [{"trackName":"Звезда","artistName":"Север","duration":189,"syncedLyrics":"[00:01]Сияй"},
                 {"trackName":"Звезда","artistName":"Маяки","duration":215,"syncedLyrics":"[00:04]За окном рассвет"},
                 {"trackName":"Звезда","artistName":"Волна","duration":152,"plainLyrics":"Звёзды"}]
                """,LyricsSearch.query("","Звезда"),0,true,false);
            check(choices.needsChoice() && choices.vocals().size()==3,"Expected three versions of the title");
            try {
                var field=VisionLyricsLookup.class.getDeclaredField("CACHE");field.setAccessible(true);
                @SuppressWarnings("unchecked") var cache=(java.util.Map<String,LyricsResult>)field.get(null);
                cache.put("Микс\nРассвет x Море\n0\noriginal:Звезда",choices);
                cache.put("Микс\nРассвет x Море\n0\noriginal:https://soundcloud.com/test/some_track",
                    new LyricsResult("", "Первая строка\nВторая строка", "Описание SoundCloud"));
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
            VisionLyricsSource.receiveMediaTrack("Test","Микс","Рассвет x Море",69000,true);
        });
        context.setScreen(() -> new VisionVocalScreen(new VisionLyricsScreen()));
        context.waitTicks(2);
        double[] buttons=context.computeOnClient(mc -> {
            var screen=(VisionVocalScreen)mc.screen;
            ((net.minecraft.client.gui.components.EditBox)GuiTestInput.field(screen,"query")).setValue("Звезда");
            return new double[]{screen.x+screen.w-110,screen.layout.bodyTop(),screen.x+screen.w-29,screen.x+screen.w*.75};
        });
        GuiTestInput.click(context,buttons[0],buttons[1]+10,0);
        context.waitTicks(2);
        context.runOnClient(mc -> check(VisionLyricsLookup.manualSearch() && VisionLyricsSource.vocals().size()==3,
            "Find button did not load matching artists"));
        GuiTestInput.click(context,buttons[2],buttons[1]+10,0);
        context.waitTicks(1);
        context.runOnClient(mc -> {
            check(!VisionLyricsLookup.manualSearch(),"Auto button did not reset title search");
            var screen=(VisionVocalScreen)mc.screen;
            var box=(net.minecraft.client.gui.components.EditBox)GuiTestInput.field(screen,"query");
            box.setValue("Звезда");
            screen.setFocused(box);
        });
        context.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER);
        context.waitTicks(2);
        GuiTestInput.move(context,buttons[3],buttons[1]+54);
        context.getInput().scroll(-1);
        context.waitTicks(2);
        context.runOnClient(mc->check(VisionLyricsLookup.manualSearch() && VisionLyricsSource.current().isEmpty()
            && VisionLyricsSource.vocals().size()==3,"Browsing must not put a guess in the world"));
        VisualWorldGameTest.capture(context,"70-lyrics-artists");
        GuiTestInput.click(context,buttons[3],buttons[1]+110,0);
        context.waitTicks(2);
        context.runOnClient(mc -> {
            check("За окном рассвет".equals(VisionWorldLyrics.lastRenderedText()) && VisionLyricsSource.anchored(1),
                "Wrong performer after choosing a title");
            VisionLyricsLookup.automaticSearch();
            check(!VisionLyricsLookup.manualSearch() && !VisionLyricsSource.anchored(1),"Picker reset failed");
        });
        context.setScreen(() -> new VisionVocalScreen(new VisionLyricsScreen()));
        context.waitTicks(2);
        context.runOnClient(mc -> {
            var screen=(VisionVocalScreen)mc.screen;
            var box=(net.minecraft.client.gui.components.EditBox)GuiTestInput.field(screen,"query");
            box.setValue("https://soundcloud.com/test/some_track?si="+"x".repeat(145));
            screen.setFocused(box);
        });
        context.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER);
        context.waitTicks(2);
        context.runOnClient(mc -> {
            check(VisionLyricsLookup.manualSearch() && VisionLyricsSource.plainMode()
                && VisionLyricsSource.vocals().size()==1 && VisionLyricsSource.plainLineCount()==2,
                "Public SoundCloud link with share parameters did not resolve");
            check(!VisionLyricsLookup.searchOriginal("https://soundcloud.com/test/track/s-secret"),
                "Private link was accepted");
            VisionLyricsLookup.automaticSearch();
        });
        System.out.println("[VisionMod][SOUNDCLOUD] PASS: public URL, canonical cache, plain words, private link rejected");
        System.out.println("[VisionMod][TITLE_PICKER] PASS: title only, search button, Enter, three artists, wheel, blank before selection, second performer, reset");
    }

    private static void runSpeedClip(ClientGameTestContext context) throws Exception {
        final String title="Рассвет (+25%)";
        java.util.function.IntConsumer play=ms->{
            VisionLyricsSource.receiveMediaTrack(new SystemMediaTrack("SoundCloud",title,"DJ",ms,true,21000,1,true,
                "https://soundcloud.com/test/clip"),System.nanoTime());
            VisionLyricsLookup.tick();
        };
        context.runOnClient(mc -> {
            var version=LyricVersions.parse(LyricsSearch.query("DJ",title),true);
            var clip=LyricsSearch.editedRecording("""
                [{"trackName":"Рассвет","artistName":"Север","duration":180,"syncedLyrics":"[00:10]Вдали\\n[01:10]Гаснут звёзды\\n[01:20]Утро у окна"}]
                """,version.parts().getFirst(),version,21000,true);
            check(clip.needsChoice() && clip.vocals().size()==1,"A cut needs a manual starting line");
            try {
                var field=VisionLyricsLookup.class.getDeclaredField("CACHE");field.setAccessible(true);
                @SuppressWarnings("unchecked") var cache=(java.util.Map<String,LyricsResult>)field.get(null);
                cache.put("DJ\n"+title+"\n21000\nsoundcloud:/test/clip",clip);
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
            play.accept(3000);
            check(VisionLyricsSource.current().isEmpty(),"No auto-start for a clip with an unknown intro");
        });
        context.setScreen(() -> new VisionVocalScreen(new VisionLyricsScreen()));
        context.waitTicks(2);
        double[] buttons=context.computeOnClient(mc -> {
            var screen=(VisionVocalScreen)mc.screen;
            return new double[]{screen.x+screen.w-29,screen.layout.bodyTop(),screen.x+screen.w*.75};
        });
        GuiTestInput.click(context,buttons[0],buttons[1]+81,0);
        context.waitTicks(2);
        VisualWorldGameTest.capture(context,"71-lyrics-clip");
        GuiTestInput.click(context,buttons[2],buttons[1]+110,0);
        context.waitTicks(2);
        context.runOnClient(mc -> {
            check("Гаснут звёзды".equals(VisionWorldLyrics.lastRenderedText()),"Clip did not start at the chosen phrase");
            play.accept(10999);
            check("Гаснут звёзды".equals(VisionLyricsSource.current()),"Clip jumped before cue");
            play.accept(11000);
        });
        context.waitTicks(2);
        context.runOnClient(mc -> {
            check("Утро у окна".equals(VisionWorldLyrics.lastRenderedText()),"A ten-second lyric gap should now last eight seconds");
            VisionLyricsSource.receiveMediaTrack("Test","Artist","Synced song",1500,true);
            play.accept(11000);
            check(VisionLyricsSource.anchored(0) && "Утро у окна".equals(VisionLyricsSource.current()),"Clip replay lost rate or cue");
            VisionLyricsLookup.automaticSearch();
            check(VisionLyricsSource.current().isEmpty(),"Reset restored an unconfirmed preview");
        });
        System.out.println("[VisionMod][LYRIC_CLIP] PASS: +25% edit, no unconfirmed words, second phrase, 10999/11000 ms boundary, replay, reset");
    }

    private static void runManualImport(ClientGameTestContext context)throws Exception{
        context.setScreen(VisionLyricsScreen::new);context.waitTicks(1);
        double[] importer=context.computeOnClient(mc->{
            var screen=(VisionLyricsScreen)mc.screen;
            return new double[]{screen.x+30,screen.y+screen.h-19};
        });
        GuiTestInput.click(context,importer[0],importer[1],0);context.waitTicks(1);
        String clipboard=context.computeOnClient(mc->mc.keyboardHandler.getClipboard());
        try{
            double[] paste=context.computeOnClient(mc->{
                check(mc.screen instanceof VisionManualLyricsScreen,"Import editor did not open");
                var screen=(VisionManualLyricsScreen)mc.screen;
                VisionLyricsSource.receiveMediaTrack(new SystemMediaTrack("Fixture","Unknown track","Fixture",0,true,10000,1,false),System.nanoTime());
                mc.keyboardHandler.setClipboard("[00:00]First imported words\n[00:03]Second imported words");
                return new double[]{screen.x+30,screen.layout.bodyTop()+26};
            });
            GuiTestInput.click(context,paste[0],paste[1],0);context.waitTicks(1);
            double[] play=context.computeOnClient(mc->{
                check(VisionLyricsSource.hasImport()&&VisionLyricsSource.plainMode(),"Clipboard LRC should be readable before a clock is selected");
                var screen=(VisionManualLyricsScreen)mc.screen;
                var input=(net.minecraft.client.gui.components.EditBox)GuiTestInput.field(screen,"position");
                input.setValue("00:03.100");
                return new double[]{screen.x+110,screen.layout.bodyTop()+71};
            });
            GuiTestInput.click(context,play[0],play[1],0);context.waitTicks(2);
            context.runOnClient(mc->check(VisionLyricsSource.manualPlaying()&&VisionWorldLyrics.lastRenderedText().equals("Second imported words"),
                "Manual playback did not render the pasted LRC at the entered position"));
            VisualWorldGameTest.capture(context,"36-lyrics-manual-import");
            System.out.println("[VisionMod][LYRICS_IMPORT] PASS: clipboard LRC, missing native position, actual manual start button, rendered lyric");
        }finally{
            context.runOnClient(mc->{mc.keyboardHandler.setClipboard(clipboard);VisionLyricsSource.clearImport();});
        }
    }
}
