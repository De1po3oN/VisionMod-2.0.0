package com.visionmod;

/** Same geometry for drawing and clicking, including at the smallest 320 × 240 GUI size. */
record ModuleLayout(int left,int top,int width,int height,int header,int gap,int rowHeight,int rows) {
    static ModuleLayout of(int screenWidth,int screenHeight,int rows) {
        int width=Math.min(416,screenWidth-24);
        int header=Math.min(70,Math.max(46,screenHeight/5));
        int gap=screenHeight>=300?9:6;
        int rowHeight=Math.min(50,(screenHeight-16-header-18-rows*gap)/rows);
        int height=header+rows*(rowHeight+gap)+18;
        return new ModuleLayout((screenWidth-width)/2,(screenHeight-height)/2,width,height,header,gap,rowHeight,rows);
    }
    int x(){return left+14;}
    int w(){return width-28;}
    int row(int i){return top+header+gap+i*(rowHeight+gap);}
    int center(int i){return row(i)+rowHeight/2;}
    int closeX(){return left+width-45;}
    int closeY(){return top+(header-32)/2;}
    int clearX(){return x()+w()-58;}
    int keyX(boolean bound){return bound ? clearX()-78 : x()+w()-98;}
    boolean stacked(){return rowHeight>=43;}
    int optionY(int row){return stacked()?row(row)+17:row(row)+3;}
    int optionHeight(){return rowHeight-(stacked()?21:6);}
    int optionStart(){return x()+(stacked()?5:75);}
    int optionWidth(int count){return (x()+w()-optionStart()-5-4*(count-1))/count;}
    int optionX(int i,int count){return optionStart()+i*(optionWidth(count)+4);}
}
