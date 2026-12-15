import com.visionmod.WorldLyricMotion;
public final class WorldLyricMotionTest {
    public static void main(String[] args) {
        for(int i=0;i<12;i++){
            var spot=WorldLyricMotion.spot(i);
            var next=WorldLyricMotion.spot(i+1);
            assert Math.abs(spot.u()-next.u())>.40 && Math.abs(spot.u()-.5)>.20;
            assert spot.v()>=.3 && spot.v()<=.62;
            for(float aspect:new float[]{1,4/3f,16/9f,21/9f}){
                for(float fov:new float[]{18,45,70,95,110}){
                    var ray=WorldLyricMotion.ray(spot,aspect,fov);
                    double span=2*Math.tan(Math.toRadians(fov)/2);
                    assert Math.abs(.5+ray.x()/(span*aspect)-spot.u())<1e-6;
                    assert Math.abs(.5-ray.y()/span-spot.v())<1e-6;
                }
                for(int percent=50;percent<=200;percent+=10){
                    int wrap=WorldLyricMotion.wrap(aspect,percent);
                    for(int rows:new int[]{1,3,8,14}){
                        float scale=WorldLyricMotion.scale(aspect,percent,wrap,rows);
                        assert scale>0 && scale*rows*11<=.401 && scale*wrap/aspect<=.361;
                        assert scale*wrap/(2*aspect)<Math.abs(spot.u()-.5)-.03;
                    }
                }
            }
        }
        var panels=java.util.List.of(new com.visionmod.HudPacking.Rect(270,18,145,110));
        var preferred=WorldLyricMotion.spot(1);
        var free=WorldLyricMotion.freeSpot(preferred,427,240,.49f,.13f,panels);
        assert free!=null && free.u()>.5 && free.v()>.62 && !free.equals(preferred);
        assert WorldLyricMotion.ray(WorldLyricMotion.spot(0),1,Float.NaN)==null;
        assert WorldLyricMotion.ray(WorldLyricMotion.spot(0),0,70)==null;
        System.out.println("PASS: world lyric placement, viewport projection, field of view, sizes and margins");
    }
}
