import com.visionmod.WorldLyricMotion;
public final class WorldLyricMotionTest {
    public static void main(String[] args) {
        var first=WorldLyricMotion.spawn(10,20,30,0,null,.4);
        assert first.x()==10 && first.y()==21.45 && Math.abs(first.z()-32.6)<1e-8;
        var next=WorldLyricMotion.spawn(10,20,30,0,first,.4);
        assert Math.abs(first.y()-next.y()-.4)<1e-8;
        var third=WorldLyricMotion.spawn(10,20,30,0,next,.4);
        assert third.equals(first);
        var moved=WorldLyricMotion.spawn(50,21,32,90,third,.4);
        assert Math.abs(moved.x()-47.4)<1e-8 && moved.y()==22.45 && moved.yaw()==90;
        assert first.x()==10 && first.yaw()==0;
        assert WorldLyricMotion.spawn(Double.NaN,0,0,0,null,.4)==null;
        System.out.println("PASS: fixed lyric anchors, preview spacing, turn, translation, invalid position");
    }
}
