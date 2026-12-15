package com.visionmod;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.item.ItemStack;
import static com.visionmod.VisionGuiTheme.*;

/** A shared selection grid. The same rectangles handle clicks at every GUI scale. */
final class VisionFilterScreen extends VisionPanelScreen {
    final VisionFilter filter;
    private final ItemStack[] icons;
    private int rowHeight, gap, columnWidth, gridTop;

    VisionFilterScreen(VisionFilter filter){
        super(filter==VisionFilter.HITBOXES?"ХИТБОКСЫ":"NO INTERACT");
        this.filter=filter;
        icons=filter.groups.stream().map(group->new ItemStack(group.icon)).toArray(ItemStack[]::new);
    }

    @Override protected void build(){
        gap=h>=300?7:3;
        gridTop=layout.bodyTop()+(h>=300?29:21);
        int rows=(icons.length+1)/2;
        rowHeight=(layout.bodyBottom()-gridTop-(rows-1)*gap)/rows;
        columnWidth=(w-32-gap)/2;
    }

    int left(int index){return x+16+(index%2)*(columnWidth+gap);}
    int top(int index){return gridTop+(index/2)*(rowHeight+gap);}
    private int bar(){return layout.bodyTop()-4;}
    private int right(){return x+w-16;}

    @Override protected void draw(GuiGraphics g,int mx,int my,float delta){
        int end=right(),bar=bar();
        String summary=filter.summary();
        VisionFonts.heading(g,font,summary,x+16,bar+5,w-211,WHITE);
        button(g,end-174,bar,37,20,"Все",false,mx,my);
        button(g,end-133,bar,50,20,"Снять",false,mx,my);
        button(g,end-79,bar,79,20,filter.enabled?"Включено":"Выключено",filter.enabled,mx,my);
        boolean details=rowHeight>=33 && columnWidth>=180;
        String hint="";
        for(int i=0;i<icons.length;i++){
            var group=filter.groups.get(i);
            int bx=left(i),by=top(i),cy=by+rowHeight/2;
            boolean on=filter.selected.contains(group);
            boolean hover=hit(mx,my,bx,by,columnWidth,rowHeight);
            motion.button(g,bx,by,columnWidth,rowHeight,on,hover);
            int offset=details?12:6;
            g.renderItem(icons[i],bx+offset,cy-8);
            int textX=bx+offset+21,space=bx+columnWidth-28-textX;
            int titleWidth=VisionFonts.headingWidth(font,group.title);
            float textScale=Math.min(1,space/(float)titleWidth);
            g.pose().pushMatrix();
            g.pose().translate(textX,cy-(details?7:0));
            g.pose().scale(textScale,textScale);
            VisionFonts.heading(g,font,group.title,0,-5,titleWidth,on||hover?WHITE:MUTED);
            g.pose().popMatrix();
            if(details)VisionFonts.fit(g,font,group.description,textX,cy+3,space,MUTED);
            if(hover && (!details || VisionFonts.width(font,group.description)>space))hint=group.description;
            int sx=bx+columnWidth-24;
            round(g,sx,cy-5,18,10,5,on?accent():0xFF454960);
            round(g,sx+(on?9:1),cy-4,8,8,4,WHITE);
        }
        button(g,x+16,y+h-29,102,20,"По умолчанию",false,mx,my);
        if(w>=460){
            String help=filter==VisionFilter.HITBOXES?"Показаны выбранные группы":"ПКМ пропускает выбранные блоки";
            VisionFonts.centered(g,font,help,x+w/2+12,y+h-23,MUTED);
        }
        if(!hint.isEmpty())tooltip(g,font,hint,mx,my,width,height);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e,boolean doubled){
        if(e.button()!=0)return super.mouseClicked(e,doubled);
        double mx=e.x(),my=e.y();
        if(hit(mx,my,right()-79,bar(),79,20)){filter.toggle();return true;}
        if(hit(mx,my,right()-174,bar(),37,20))filter.selected.addAll(filter.groups);
        else if(hit(mx,my,right()-133,bar(),50,20))filter.selected.clear();
        else if(hit(mx,my,x+16,y+h-29,102,20))filter.resetSelection();
        else {
            for(int i=0;i<icons.length;i++){
                if(!hit(mx,my,left(i),top(i),columnWidth,rowHeight))continue;
                var group=filter.groups.get(i);
                if(!filter.selected.add(group))filter.selected.remove(group);
                VisionAdvanced.save();
                return true;
            }
            return super.mouseClicked(e,doubled);
        }
        VisionAdvanced.save();
        return true;
    }
}
