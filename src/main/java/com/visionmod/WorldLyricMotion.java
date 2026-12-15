package com.visionmod;

/** A hint only has viewport coordinates. The camera transforms its ray once, on the beat. */
public final class WorldLyricMotion {
    public record Spot(float u,float v) {}
    public record Ray(float x,float y,float span) {}
    private static final Spot[] SPOTS={
        new Spot(.27f,.37f), new Spot(.73f,.57f), new Spot(.265f,.54f),
        new Spot(.72f,.335f), new Spot(.28f,.61f), new Spot(.74f,.425f)
    };
    private WorldLyricMotion() {}
    public static Spot spot(int index){return SPOTS[Math.floorMod(index,SPOTS.length)];}
    // Camera space at unit depth. span is the height of that plane in blocks.
    public static Ray ray(Spot spot,float aspect,float fov){
        if(!Float.isFinite(fov)||fov<=0||fov>=179||!Float.isFinite(aspect)||aspect<=0)return null;
        float span=(float)(2*Math.tan(Math.toRadians(fov)*.5));
        return new Ray((spot.u-.5f)*span*aspect,(.5f-spot.v)*span,span);
    }
    /** Search only when reserving a new hint. A visible hint must never chase a moving widget. */
    public static Spot freeSpot(Spot ideal,int w,int h,float width,float height,
                                java.util.Collection<HudPacking.Rect> panels) {
        int rx=Math.round(width*h*.68f)+2,ry=Math.round(height*h*.62f)+2;
        if(clear(ideal,w,h,rx,ry,panels))return ideal;
        Spot best=null;
        double cost=Double.POSITIVE_INFINITY;
        for(int x=22;x<=48;x+=2)for(int y=20;y<=72;y+=2){
            float u=ideal.u<.5f?x*.01f:1-x*.01f,v=y*.01f;
            double d=(u-ideal.u)*(u-ideal.u)+(v-ideal.v)*(v-ideal.v);
            if(d>=cost)continue;
            Spot candidate=new Spot(u,v);
            if(clear(candidate,w,h,rx,ry,panels)){best=candidate;cost=d;}
        }
        return best;
    }
    private static boolean clear(Spot s,int w,int h,int rx,int ry,java.util.Collection<HudPacking.Rect> panels){
        int x=Math.round(w*s.u),y=Math.round(h*s.v);
        if(x-rx<3||x+rx>w-3||y-ry<5||y+ry>h-30)return false;
        if(Math.abs(x-w/2)<rx+14 && Math.abs(y-h/2)<ry+14)return false;
        var box=new HudPacking.Rect(x-rx,y-ry,2*rx,2*ry);
        for(var panel:panels)if(box.overlaps(panel))return false;
        return true;
    }
    public static int wrap(float aspect,int percent){
        return Math.clamp((int)(.355f*aspect/(.00585f*percent/100)),54,160);
    }
    /** Fraction of viewport height per font unit. Fit full lines without covering the crosshair. */
    public static float scale(float aspect,int percent,int width,int rows){
        return Math.min(.00585f*percent/100,Math.min(.36f*aspect/Math.max(1,width),.40f/(11*Math.max(rows,1))));
    }
}
