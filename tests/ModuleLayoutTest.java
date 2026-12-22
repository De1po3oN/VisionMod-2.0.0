package com.visionmod;

public final class ModuleLayoutTest {
    public static void main(String[] args) {
        assert MenuScale.parse(null).equals(MenuScale.DEFAULT);
        assert MenuScale.parse("bad").equals(MenuScale.DEFAULT);
        assert MenuScale.parse("3").percent()==65;
        assert MenuScale.parse("1024").percent()==100;
        assert MenuScale.parse("76").percent()==75;
        assert MenuScale.DEFAULT.step(1).percent()==100;
        assert new MenuScale(65).step(-1).percent()==65;
        assert new MenuScale(75).step(0).equals(MenuScale.DEFAULT);
        for (int span=320;span<=900;span++) {
            for (int height : new int[]{240,329,353,360,450}) {
                DashboardLayout d=DashboardLayout.of(span,height);
                assert d.scaleLeft()>=42 && d.scaleLeft()+d.scaleWidth()+8<=d.searchLeft();
                assert d.scaleButton()>=22 && d.scaleWidth()-2*d.scaleButton()>=38;
            }
            for (int pct=65;pct<=100;pct+=5) {
                MenuScale scale=new MenuScale(pct);
                for(double logical:new double[]{0,12.25,span/2.0,span-13.75,span}) {
                    double onScreen=(span*.5)*(1-scale.factor())+logical*scale.factor();
                    assert Math.abs(scale.local(onScreen,span)-logical)<.0001;
                }
            }
        }
        int layouts=0;
        for (int width : new int[]{320, 426, 440, 640, 854, 1920}) {
            for (int height=240;height<=480;height++) {
                for (int rows=2;rows<=4;rows++) {
                    ModuleLayout p=ModuleLayout.of(width,height,rows);
                    assert p.left()>=0 && p.top()>=0 && p.left()+p.width()<=width && p.top()+p.height()<=height;
                    assert p.closeY()>=p.top() && p.closeY()+32<=p.top()+p.header();
                    assert p.closeX()+32<p.left()+p.width();
                    assert p.keyX(true)>=p.x()+120 && p.keyX(true)+72<p.clearX();
                    assert p.clearX()+48<p.x()+p.w() && p.keyX(false)+87<p.x()+p.w();
                    assert p.rowHeight()>=30 && p.row(rows-1)+p.rowHeight()<=p.top()+p.height()-18;
                    for(int row=2;row<rows;row++) {
                        assert p.optionY(row)>=p.row(row) && p.optionY(row)+p.optionHeight()<=p.row(row)+p.rowHeight();
                        for(int n=2;n<=(rows==3?5:3);n++) {
                            assert p.optionX(0,n)>p.x() && p.optionWidth(n)>=(n<=3?60:48);
                            assert p.optionX(0,n)+p.optionWidth(n)<p.optionX(1,n);
                            assert p.optionX(n-1,n)+p.optionWidth(n)<p.x()+p.w();
                        }
                    }
                    layouts++;
                }
            }
        }
        System.out.println("PASS: "+layouts+" module layouts, close button, binding, clear and choice bounds");
    }
}
