package com.visionmod;

public final class ModuleLayoutTest {
    public static void main(String[] args) {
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
                        for(int n=2;n<=3;n++) {
                            assert p.optionX(0,n)>p.x() && p.optionWidth(n)>=60;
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
