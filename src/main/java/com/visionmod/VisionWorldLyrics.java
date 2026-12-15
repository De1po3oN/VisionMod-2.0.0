package com.visionmod;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FormattedCharSequence;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.resources.Identifier;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.List;

/** A fixed world plane per cue, with perspective and terrain occlusion. */
public final class VisionWorldLyrics {
    private static String cachedText = "";
    private static String[] lines = {""};
    private static long renderedFrames;
    private static Vec3 lastAnchor;
    private static String lastRenderedText="";
    private static int lastRenderedRows;
    private record Label(String text,List<FormattedCharSequence> rows,int width,float scale,int size,LyricStyle.Face face,float aspect,WorldLyricMotion.Spot spot) {}
    private record Line(Label label,Vec3 anchor,Quaternionf rotation,float span) {}
    private static Line active,departing;
    private static Label preview;
    private static int slot;
    private static float worldFov=70;
    private static long previewFrames;
    private static VisionLyricsSource.Caption previous;
    private static long scatteredAt;
    private static final LyricEntrance ENTRANCE=new LyricEntrance();
    private static LocalPlayer trackedPlayer;
    private static ClientLevel trackedWorld;

    public static void captureFov(float fov){worldFov=fov;}
    // Text render types are not all flushed after entity geometry in 1.21.11.
    // Own the font batch rather than relying on that shared, selective flush.
    private static final MultiBufferSource.BufferSource TEXT_BUFFERS=MultiBufferSource.immediate(new com.mojang.blaze3d.vertex.ByteBufferBuilder(8192));
    private VisionWorldLyrics() {}
    public static void init() {
        WorldRenderEvents.END_MAIN.register(VisionWorldLyrics::renderInWorld);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("visionmod","lyric_hint"),(g,t)->drawPreview(g));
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
    private static float aspect(Minecraft mc){
        return mc.getWindow().getWidth()/(float)Math.max(1,mc.getWindow().getHeight());
    }
    private static Label layout(Minecraft mc,String text,Label old,int index){
        float aspect=aspect(mc);
        int size=VisionAdvanced.lyricSize;
        var face=VisionAdvanced.lyricFont;
        if(old!=null && old.text.equals(text) && old.size==size && old.face==face && old.aspect==aspect)return old;
        var ideal=WorldLyricMotion.spot(index);
        int wrap=WorldLyricMotion.wrap(aspect,size);
        Label fallback=null,compact=null;
        float best=0;
        for(int limit=wrap;limit>=40;limit-=16){
            var rows=mc.font.split(face.text(text),limit);
            int width=0;
            for(var row:rows)width=Math.max(width,mc.font.width(row));
            float scale=WorldLyricMotion.scale(aspect,size,width,rows.size());
            for(int attempt=0;attempt<3;attempt++){
                float fitted=scale*(1-attempt*.15f);
                if(fitted<=best)break;
                var spot=mc.options.hideGui ? ideal : WorldLyricMotion.freeSpot(ideal,
                    mc.getWindow().getGuiScaledWidth(),mc.getWindow().getGuiScaledHeight(),
                    fitted*width,fitted*rows.size()*11,VisionHudLayout.occupiedBounds());
                if(spot==null)continue;
                var candidate=new Label(text,rows,width,fitted,size,face,aspect,spot);
                if(attempt==0)return candidate;
                compact=candidate;
                best=fitted;
                break;
            }
            if(fallback==null)fallback=new Label(text,rows,width,scale,size,face,aspect,ideal);
        }
        return compact==null?fallback:compact;
    }
    private static Line spawn(Minecraft mc,Label label){
        var camera=mc.gameRenderer.getMainCamera();
        var ray=WorldLyricMotion.ray(label.spot,label.aspect,worldFov);
        if(ray==null)return null;
        var local=new Vector3f(ray.x(),ray.y(),-1);
        var delta=new Vec3(new Vector3f(local).rotate(camera.rotation()));
        var origin=camera.position();
        if(!Double.isFinite(origin.lengthSqr()+delta.lengthSqr()))return null;
        // A close wall can shorten this one ray. After placement normal world depth applies.
        float depth=3.15f;
        var hit=mc.level.clip(new ClipContext(origin,origin.add(delta.scale(depth)),
            ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,camera.entity()));
        if(hit.getType()==HitResult.Type.BLOCK)
            depth=Math.max(.26f,(float)(origin.distanceTo(hit.getLocation())/delta.length())*.80f);
        var turn=new Quaternionf().rotationTo(0,0,-1,local.x,local.y,local.z);
        var rotation=new Quaternionf(camera.rotation()).mul(turn);
        return new Line(label,origin.add(delta.scale(depth)),rotation,depth*fittedSpan(label,ray,turn));
    }

    // Perspective enlarges the near edge of a camera-facing plane off centre. Fit its four
    // corners in the camera frustum at spawn only, keeping a 5% margin at wide fields of view.
    private static float fittedSpan(Label label,WorldLyricMotion.Ray ray,Quaternionf turn){
        float halfW=(label.width*.5f+1)*label.scale,halfH=(label.rows.size()*5.5f+1)*label.scale;
        float right=ray.span()*label.aspect*.45f,top=ray.span()*.45f;
        float span=ray.span()/(float)Math.sqrt(1+ray.x()*ray.x()+ray.y()*ray.y());
        for(int i=0;i<4;i++){
            var corner=new Vector3f((i&1)==0?-halfW:halfW,(i&2)==0?-halfH:halfH,0).rotate(turn);
            // At unit depth, x + span * corner.x <= right * (1 - span * corner.z).
            for(int sign=-1;sign<=1;sign+=2){
                float dx=sign*corner.x+right*corner.z,dy=sign*corner.y+top*corner.z;
                if(dx>0)span=Math.min(span,(right-sign*ray.x())/dx);
                if(dy>0)span=Math.min(span,(top-sign*ray.y())/dy);
            }
        }
        return span;
    }
    private static void reset(){
        previous=null;active=departing=null;preview=null;lastAnchor=null;slot=0;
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
            if(!sameTrack)slot=0;
            else if(active!=null)slot++;
            departing=VisionAppearance.animations && sameTrack?active:null;
            scatteredAt=now;
            boolean predicted=sameTrack && previous.next()==caption.cue();
            active=caption.text().isBlank()?null:spawn(mc,layout(mc,caption.text(),predicted?preview:null,slot));
            lastAnchor=active==null?null:active.anchor;
            preview=null;
            ENTRANCE.reset();
        } else if(active!=null && (active.label.size!=VisionAdvanced.lyricSize || active.label.face!=VisionAdvanced.lyricFont)){
            active=new Line(layout(mc,caption.text(),null,slot),active.anchor,active.rotation,active.span);
        }
        previous=caption;
        preview=active==null||caption.upcoming().isBlank()?null:layout(mc,caption.upcoming(),preview,slot+1);
        if(departing!=null){
            float age=(now-scatteredAt)/650_000_000f;
            if(age>=1||!VisionAppearance.animations)departing=null;
            else draw(ctx,mc,departing,1,1,age);
        }
        if(active!=null){
            var entrance=ENTRANCE.sample(active.label.text,now,VisionAppearance.animations);
            if(draw(ctx,mc,active,entrance.opacity(),entrance.scale(),-1)){
                lastRenderedRows=active.label.rows.size();lastRenderedText=active.label.text;renderedFrames++;
            }
        }
        TEXT_BUFFERS.endBatch();
    }
    private static void drawPreview(GuiGraphics g){
        var mc=Minecraft.getInstance();
        if(preview==null||mc.options.hideGui||mc.level!=trackedWorld||mc.player!=trackedPlayer||
            !VisionModClient.enabled||!VisionExtendedFeatures.enabled(3))return;
        var spot=previewSpot();
        float scale=preview.scale*g.guiHeight();
        g.pose().pushMatrix();
        try {
            g.pose().translate(spot.u()*g.guiWidth(),spot.v()*g.guiHeight());
            g.pose().scale(scale,scale);
            for(int i=0;i<preview.rows.size();i++){
                var row=preview.rows.get(i);
                LyricStyle.gui(g,mc.font,row,-mc.font.width(row)*.5f,rowY(i,preview.rows.size()),151);
            }
            previewFrames++;
        } finally {g.pose().popMatrix();}
    }
    private static float rowY(int row,int count){return (row-(count-1)*.5f)*11-4.5f;}
    static WorldLyricMotion.Spot previewSpot(){return preview==null?null:preview.spot;}
    static long previewFrames(){return previewFrames;}
    static boolean scattering(){return departing!=null;}
    static Quaternionf lastRotation(){return active==null?null:new Quaternionf(active.rotation);}
    private static boolean draw(WorldRenderContext ctx,Minecraft mc,Line line,float opacity,float zoom,float dust){
        Vec3 relative=line.anchor.subtract(mc.gameRenderer.getMainCamera().position());
        if(relative.lengthSqr()<.04||relative.lengthSqr()>128*128)return false;
        PoseStack pose=ctx.matrices();pose.pushPose();
        try {
            pose.translate(relative.x,relative.y,relative.z);
            pose.mulPose(line.rotation);
            float size=line.span*line.label.scale*zoom;
            pose.scale(size,-size,size);
            var matrix=pose.last().pose();
            MultiBufferSource output=dust<0?TEXT_BUFFERS:new LyricDust(TEXT_BUFFERS,matrix,dust);
            var transform=dust<0?matrix:new org.joml.Matrix4f();
            // Shatter only the foreground. When walking past the fixed lyric, the
            // outline belongs on the opposite side of its plane.
            float edgeDepth=0;
            if(dust<0 && VisionAdvanced.lyricOutline!=LyricStyle.Edge.NONE){
                var normal=line.rotation.transform(new Vector3f(0,0,1));
                float side=normal.dot((float)relative.x,(float)relative.y,(float)relative.z);
                edgeDepth=Math.copySign(.0125f,side);
            }
            int alpha=Math.round(255*opacity);
            var rows=line.label.rows;
            for(int i=0;i<rows.size();i++){
                var row=rows.get(i);
                float x=-mc.font.width(row)*.5f,y=rowY(i,rows.size());
                LyricStyle.world(mc.font,row,x,y,alpha,transform,edgeDepth,output);
            }
            return true;
        } finally {pose.popPose();}
    }
    static long renderedFrames(){return renderedFrames;}
    static Vec3 lastAnchor(){return lastAnchor;}
    static String lastRenderedText(){return lastRenderedText;}
    static int lastRenderedRows(){return lastRenderedRows;}
}
