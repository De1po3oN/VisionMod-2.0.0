package com.visionmod;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;

/** A fixed world plane per cue, with perspective and terrain occlusion. */
public final class VisionWorldLyrics {
    private static String cachedText = "";
    private static String[] lines = {""};
    private static long renderedFrames;
    private static Vec3 lastAnchor;
    private static String lastRenderedText="";
    private static int lastRenderedRows;
    private record Line(String text,WorldLyricMotion.Pose pose,java.util.List<net.minecraft.util.FormattedCharSequence> rows){}
    private static Line active,preview,departing;
    private static VisionLyricsSource.Caption previous;
    private static long scatteredAt;
    private static final LyricEntrance ENTRANCE=new LyricEntrance();
    private static LocalPlayer trackedPlayer;
    private static ClientLevel trackedWorld;

    private static WorldLyricMotion.Pose lastPose;
    private static final float SCALE=.020f;
    // Text render types are not all flushed after entity geometry in 1.21.11.
    // Own the font batch rather than relying on that shared, selective flush.
    private static final MultiBufferSource.BufferSource TEXT_BUFFERS=MultiBufferSource.immediate(new com.mojang.blaze3d.vertex.ByteBufferBuilder(8192));
    private VisionWorldLyrics() {}
    public static void init() {
        WorldRenderEvents.END_MAIN.register(VisionWorldLyrics::renderInWorld);
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler,mc)->reset());
    }
    public static String previewLine(String text, long ticks) {
        text = text == null ? "" : text;
        if (!text.equals(cachedText)) {
            cachedText = text;
            lines = java.util.Arrays.stream(text.split("\\|"))
                .map(String::trim).filter(s->!s.isBlank()).limit(12).toArray(String[]::new);
        }
        return lines.length == 0 ? "" : lines[(int)Math.floorMod(Math.floorDiv(ticks,70L), lines.length)];
    }
    static VisionLyricsSource.Caption current(Minecraft mc) {
        var caption = VisionLyricsSource.caption();
        if (caption.text() != null) return caption;
        long ticks=mc.level.getGameTime(),cue=Math.floorDiv(ticks,70L);
        String text=previewLine(VisionExtendedFeatures.customText(),ticks);
        String next=lines.length>1&&Math.floorMod(ticks,70L)>=34?previewLine(cachedText,ticks+70):"";
        return new VisionLyricsSource.Caption(text,next,lines,0,lines.length>1?cue:0,cue+1);
    }
    private static Line spawn(Minecraft mc,String text,Line avoid){
        float partial=mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 owner=mc.player.getPosition(partial);
        var rows=mc.font.split(VisionFonts.text(text),160);
        double gap=avoid==null?0:(6*(avoid.rows.size()+rows.size())+6)*scale();
        var pose=WorldLyricMotion.spawn(owner.x,owner.y,owner.z,mc.player.getViewYRot(partial),avoid==null?null:avoid.pose,gap);
        return pose==null?null:new Line(text,pose,rows);
    }
    private static float scale(){return SCALE*VisionAdvanced.lyricSize/100f;}
    private static void reset(){
        previous=null;active=preview=departing=null;lastPose=null;lastAnchor=null;
        trackedPlayer=null;trackedWorld=null;ENTRANCE.reset();
    }
    private static void renderInWorld(WorldRenderContext ctx) {
        Minecraft mc=Minecraft.getInstance();
        if(!VisionModClient.enabled||!VisionExtendedFeatures.enabled(3)||mc.player==null||mc.level==null){reset();return;}
        if(ctx.matrices()==null||!mc.gameRenderer.getMainCamera().isInitialized())return;
        if(trackedPlayer!=mc.player||trackedWorld!=mc.level){reset();trackedPlayer=mc.player;trackedWorld=mc.level;}
        long now=System.nanoTime();
        var caption=current(mc);
        boolean sameTrack=previous!=null && caption.source()==previous.source() && caption.recording()==previous.recording();
        if(!sameTrack || caption.cue()!=previous.cue() || !caption.text().equals(previous.text())){
            boolean promote=sameTrack && preview!=null && previous.next()==caption.cue() && preview.text.equals(caption.text());
            departing=VisionAppearance.animations && sameTrack?active:null;
            scatteredAt=now;
            active=caption.text().isBlank()?null:promote?preview:spawn(mc,caption.text(),departing);
            preview=null;ENTRANCE.reset();
            lastPose=active==null?null:active.pose;
            lastAnchor=active==null?null:point(lastPose);
        }
        previous=caption;
        if(active==null||caption.upcoming().isBlank())preview=null;
        else if(preview==null||!preview.text.equals(caption.upcoming()))preview=spawn(mc,caption.upcoming(),active);
        if(departing!=null){
            float age=(now-scatteredAt)/650_000_000f;
            if(age>=1||!VisionAppearance.animations)departing=null;
            else draw(ctx,mc,departing,1,1,age);
        }
        if(preview!=null)draw(ctx,mc,preview,.38f,1,-1);
        if(active!=null){
            var entrance=ENTRANCE.sample(active.text,now,VisionAppearance.animations);
            if(draw(ctx,mc,active,entrance.opacity(),entrance.scale(),-1)){
                lastRenderedRows=active.rows.size();lastRenderedText=active.text;renderedFrames++;
            }
        }
        TEXT_BUFFERS.endBatch();
    }
    private static Vec3 point(WorldLyricMotion.Pose p){return new Vec3(p.x(),p.y(),p.z());}
    static Vec3 previewAnchor(){return preview==null?null:point(preview.pose);}
    static boolean scattering(){return departing!=null;}
    private static boolean draw(WorldRenderContext ctx,Minecraft mc,Line line,float opacity,float zoom,float dust){
        Vec3 relative=point(line.pose).subtract(mc.gameRenderer.getMainCamera().position());
        if(relative.lengthSqr()<.04||relative.lengthSqr()>128*128)return false;
        PoseStack pose=ctx.matrices();pose.pushPose();
        try {
            pose.translate(relative.x,relative.y,relative.z);
            pose.mulPose(Axis.YP.rotationDegrees(180-line.pose.yaw()));
            float size=scale()*zoom;
            pose.scale(size,-size,size);
            var matrix=pose.last().pose();
            MultiBufferSource output=dust<0?TEXT_BUFFERS:new LyricDust(TEXT_BUFFERS,matrix,dust);
            var transform=dust<0?matrix:new org.joml.Matrix4f();
            int rgb=VisionGeometry.withAlpha(VisionAdvanced.lyricColor,Math.round(255*opacity));
            for(int i=0;i<line.rows.size();i++){
                var row=line.rows.get(i);
                mc.font.drawInBatch(row,-mc.font.width(row)*.5f,(i-(line.rows.size()-1)*.5f)*11,
                    rgb,dust<0 && opacity>.4f,transform,output,Font.DisplayMode.NORMAL,0,VisionGeometry.FULL_BRIGHT);
            }
            return true;
        } finally {pose.popPose();}
    }
    static long renderedFrames(){return renderedFrames;}
    static Vec3 lastAnchor(){return lastAnchor;}
    static WorldLyricMotion.Pose lastPose(){return lastPose;}
    static String lastRenderedText(){return lastRenderedText;}
    static int lastRenderedRows(){return lastRenderedRows;}
}
