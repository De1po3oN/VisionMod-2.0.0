package com.visionmod;

/** Each cue owns a fixed point and plane, including while it is a preview. */
public final class WorldLyricMotion {
    public record Pose(double x,double y,double z,float yaw){}
    public static final double DISTANCE=2.6,HEIGHT=1.45;
    private WorldLyricMotion(){}
    public static Pose spawn(double x,double y,double z,float yaw,Pose previous,double spacing){
        if(!Double.isFinite(x)||!Double.isFinite(y)||!Double.isFinite(z)||!Float.isFinite(yaw))return null;
        double angle=Math.toRadians(yaw);
        double px=x-Math.sin(angle)*DISTANCE,pz=z+Math.cos(angle)*DISTANCE,py=y+HEIGHT;
        // Alternate between the main and lower line if both captions would overlap.
        if(previous!=null && Math.hypot(previous.x-px,previous.z-pz)<3.5 && Math.abs(previous.y-py)<spacing-.01){
            py=previous.y<py-.05?previous.y+spacing:previous.y-spacing;
        }
        return new Pose(px,py,pz,yaw);
    }
}
