package com.visionmod;

/** Shared dashboard geometry for drawing and hit testing, in Minecraft GUI pixels. */
public record DashboardLayout(int width,int height,int sidebar,int contentWidth,int columns,int rows) {
    public static DashboardLayout of(int viewportWidth,int viewportHeight){
        int w=Math.min(752,viewportWidth-(viewportWidth>=620?48:24));
        int h=Math.min(418,viewportHeight-(viewportHeight>=360?26:16));
        int sidebar=w>=630?136:w>=485?114:48,content=w-sidebar-32;
        int columns=content>=440?3:content>=296?2:1;
        // Short windows use single-line controls. Taller ones retain descriptions.
        int rows=h<288 || h>=400 ? 4 : 3;
        return new DashboardLayout(w,h,sidebar,content,columns,rows);
    }
    public int banner(){return dense()?36:Math.min(76,width/9);}
    public int searchWidth(){return Math.min(196,Math.max(112,width/3));}
    public int closeSize(){return dense() || banner()<42 ? 24 : 30;}
    public int closeLeft(){return width-12-closeSize();}
    public int closeTop(){return (banner()-closeSize())/2;}
    public int searchLeft(){return closeLeft()-8-searchWidth();}
    public int scaleWidth(){return dense() || width<550 ? 82 : 94;}
    public int scaleLeft(){return showWordmark() ? (dense()?108:150) : 48;}
    public int scaleButton(){return (scaleWidth()-38)/2;}
    public boolean showWordmark(){return searchLeft()-8-scaleWidth()>=(dense()?108:150);}
    public int cards(){return columns*rows;}
    public int cardWidth(){return (contentWidth-10*(columns-1))/columns;}
    public boolean dense(){return height<330;}
    public boolean iconRail(){return sidebar<80;}
    public int contentLeft(){return sidebar+16;}
    public int cardHeight(){return (navigationTop()-gridTop()-10-(rows-1)*gap())/rows;}
    public boolean singleLine(){return cardHeight()<48;}
    public int gap(){return dense()?6:8;}
    public int gridTop(){return banner()+(dense()?28:39);}
    public int cardLeft(int i){return contentLeft()+(i%columns)*(cardWidth()+10);}
    public int cardTop(int i){return gridTop()+(i/columns)*(cardHeight()+gap());}
    public int navigationTop(){return height-(dense()?32:44);}
    public int footerHeight(){return dense()?20:26;}
    private int tabStep(){return Math.min(dense()?26:35,(masterTop()-12-gridTop())/7);}
    public int tabTop(int i){return gridTop()+i*tabStep();}
    public int tabHeight(){return tabStep()-(dense()?2:6);}
    public int masterTop(){return height-(dense()?32:44);}
    public int masterHeight(){return dense()?20:26;}
    public int searchTop(){return (banner()-searchHeight())/2;}
    public int searchHeight(){return dense()?24:30;}
    public int titleTop(){return banner()+(dense()?10:13);}
    public boolean compactFooter(){return dense()||contentWidth<380;}
    public int themeWidth(){return compactFooter()?26:68;}
    public int settingsWidth(){return compactFooter()?26:88;}
    public int packsWidth(){return compactFooter()?34:88;}
    public int packsLeft(){return settingsLeft()-8-packsWidth();}
    public int themeLeft(){return width-16-themeWidth();}
    public int settingsLeft(){return themeLeft()-8-settingsWidth();}
}
