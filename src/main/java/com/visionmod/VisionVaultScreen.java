package com.visionmod;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.MouseButtonEvent;

public final class VisionVaultScreen extends VisionPanelScreen {
    private static final VaultReward[] REWARDS = VaultReward.values();
    private static final int ROW = 31;
    private int page;

    public VisionVaultScreen() { super("ЗЛОВЕЩЕЕ ХРАНИЛИЩЕ"); }

    private int gridTop() { return layout.bodyTop()+43; }
    private int capacity() { return Math.max(1,(layout.bodyBottom()-gridTop())/ROW)*layout.columns(); }
    private int lastPage() { return (REWARDS.length-1)/capacity(); }
    private int left(int i) { return x+16+(i%layout.columns())*(layout.rowWidth()+10); }
    private int top(int i) { return gridTop()+(i/layout.columns())*ROW; }
    @Override protected void build() { page = Math.min(page, lastPage()); }

    @Override protected void draw(GuiGraphics g, int mx, int my, float delta) {
        String hint = "Наведи прицел с ключом в руке. Добычу выбирает сервер.";
        VisionFonts.fit(g,font,VisionVault.targets(),x+16,layout.bodyTop(),w-32,VisionGuiTheme.WHITE);
        VisionFonts.fit(g,font,"ЛКМ — одна цель · ПКМ — добавить или убрать",x+16,layout.bodyTop()+13,w-32,VisionGuiTheme.MUTED);
        for (int i=0; i<capacity() && page*capacity()+i<REWARDS.length; i++) {
            VaultReward reward=REWARDS[page*capacity()+i];
            int bx=left(i), by=top(i), bw=layout.rowWidth();
            boolean on=VisionVault.selected(reward);
            boolean hover = hit(mx,my,bx,by,bw,ROW-4);
            String label = reward.label();
            if (hover) hint = label + " · Добычу выбирает сервер.";
            motion.button(g,bx,by,bw,ROW-4,on,hover);
            g.renderItem(reward.icon(),bx+5,by+5);
            VisionFonts.fit(g,font,label,bx+26,by+10,bw-57,VisionGuiTheme.WHITE);
            VisionGuiTheme.round(g,bx+bw-24,by+9,18,9,4,on?VisionGuiTheme.accent():VisionGuiTheme.BORDER);
            VisionGuiTheme.round(g,bx+bw-(on?14:23),by+10,7,7,3,VisionGuiTheme.WHITE);
        }
        VisionFonts.fit(g,font,hint,x+16,layout.bodyTop()+26,w-32,VisionGuiTheme.MUTED);
        int bottom=y+h-29;
        motion.arrow(g,x+16,bottom,28,20,false,page>0,mx,my);
        motion.arrow(g,x+48,bottom,28,20,true,page<lastPage(),mx,my);
        VisionFonts.draw(g,font,(page+1)+" / "+(lastPage()+1),x+83,bottom+6,VisionGuiTheme.MUTED);
    }

    @Override protected boolean menuClicked(MouseButtonEvent e, boolean doubled) {
        if (e.button()==0) {
            int bottom=y+h-29;
            if (hit(e.x(),e.y(),x+16,bottom,28,20)) { page=Math.max(0,page-1); return true; }
            if (hit(e.x(),e.y(),x+48,bottom,28,20)) { page=Math.min(lastPage(),page+1); return true; }
        }
        if (e.button()==0 || e.button()==1) {
            for (int i=0; i<capacity() && page*capacity()+i<REWARDS.length; i++) {
                if (hit(e.x(),e.y(),left(i),top(i),layout.rowWidth(),ROW-4)) {
                    VaultReward reward=REWARDS[page*capacity()+i];
                    if (e.button()==0) VisionVault.selectOnly(reward);
                    else VisionVault.toggle(reward);
                    return true;
                }
            }
        }
        return super.menuClicked(e,doubled);
    }

    @Override protected boolean menuScrolled(double mx,double my,double horizontal,double vertical) {
        if (vertical==0 || !hit(mx,my,x,gridTop(),w,layout.bodyBottom()-gridTop())) return super.menuScrolled(mx,my,horizontal,vertical);
        page=Math.clamp(page+(vertical<0?1:-1),0,lastPage());
        return true;
    }
}
