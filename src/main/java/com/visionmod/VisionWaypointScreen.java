package com.visionmod;

import java.nio.file.Path;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

final class VisionWaypointScreen extends VisionPanelScreen {
    private int page,editing=-1,rgb;
    private boolean form,confirm;
    private Path scope;
    private String error="";
    private final String[] draft=new String[4];
    private final EditBox[] fields=new EditBox[4];
    VisionWaypointScreen(){super("ТОЧКИ  /  WAYPOINTS");}
    @Override protected String closeLabel(){return form?"Отмена":super.closeLabel();}
    private int rows(){return Math.max(1,(layout.bodyBottom()-layout.bodyTop()-30)/33);}
    private int last(){return Math.max(0,(VisionWaypoints.all().size()-1)/rows());}
    @Override protected void build(){
        VisionWaypoints.sync(minecraft);
        if(scope==null||!scope.equals(VisionWaypoints.scope())){
            scope=VisionWaypoints.scope();form=confirm=false;page=0;error="";
        }
        page=Math.min(page,last());
        if(!form)return;
        int part=(w-42)/3;
        for(int i=0;i<4;i++){
            int left=i==0?x+16:x+16+(i-1)*(part+5);
            var box=new EditBox(font,left,layout.bodyTop()+(i==0?13:55),i==0?w-32:part,20,
                Component.literal(i==0?"Название":"XYZ".substring(i-1,i)));
            box.setMaxLength(i==0?32:10);box.setValue(draft[i]);
            int idx=i;box.setResponder(value->{draft[idx]=value;confirm=false;error="";});
            addRenderableWidget(box);fields[i]=box;
        }
    }
    private void edit(int index){
        var pos=minecraft.player.blockPosition();
        var pin=index<0?new VisionWaypoints.Pin("Точка "+(VisionWaypoints.all().size()+1),pos.getX(),pos.getY(),pos.getZ(),VisionMenuTheme.CYAN,true):VisionWaypoints.all().get(index);
        draft[0]=pin.name();draft[1]=""+pin.x();draft[2]=""+pin.y();draft[3]=""+pin.z();rgb=pin.rgb();
        form=true;editing=index;confirm=false;error="";rebuildWidgets();
        setFocused(fields[0]);fields[0].setHighlightPos(0);
    }
    private void list(){form=confirm=false;error="";rebuildWidgets();}
    private void save(boolean delete){
        try{
            var pin=delete?null:new VisionWaypoints.Pin(draft[0],Integer.parseInt(draft[1].strip()),Integer.parseInt(draft[2].strip()),
                Integer.parseInt(draft[3].strip()),rgb,editing<0||VisionWaypoints.all().get(editing).visible(),
                editing>=0&&VisionWaypoints.all().get(editing).death());
            if(!VisionWaypoints.change(scope,editing,pin)){error="Не удалось сохранить";return;}
            if(editing<0){
                page=last();
                VisionAdvanced.waypoints=true;VisionAdvanced.save();
            }
            list();
        }catch(IllegalArgumentException ex){error="Проверь имя и целые координаты";}
    }
    @Override protected void draw(GuiGraphics g,int mx,int my,float delta){
        int top=layout.bodyTop();
        if(scope==null){VisionFonts.draw(g,font,VisionWaypoints.issue(),x+16,top,VisionMenuTheme.RED);return;}
        if(form){
            VisionFonts.draw(g,font,"Название",x+16,top,VisionMenuTheme.MUTED);
            for(int i=0;i<3;i++)VisionFonts.draw(g,font,"XYZ".substring(i,i+1),x+16+i*((w-42)/3+5),top+42,VisionMenuTheme.MUTED);
            button(g,x+16,top+82,w-32,23,"Цвет  "+VisionWorldEffects.trailColorHex(rgb),false,mx,my);
            VisionHudTheme.round(g,x+w-42,top+86,18,15,4,rgb);
            button(g,x+16,y+h-29,87,20,"Сохранить",true,mx,my);
            if(editing>=0)button(g,x+108,y+h-29,91,20,confirm?"Подтвердить":"Удалить",confirm,mx,my);
        }else{
            button(g,x+16,top,126,22,"+ Новая точка",true,mx,my);
            button(g,x+148,top,w-164,22,VisionAdvanced.waypoints?"Метки видны":"Метки скрыты",VisionAdvanced.waypoints,mx,my);
            var pins=VisionWaypoints.all();
            if(pins.isEmpty())VisionFonts.fit(g,font,"Добавь точку здесь или введи координаты",x+16,top+43,w-32,VisionMenuTheme.MUTED);
            for(int i=0;i<rows() && page*rows()+i<pins.size();i++){
                var pin=pins.get(page*rows()+i);
                int yy=top+29+i*33;
                motion.button(g,x+16,yy,w-100,29,false,hit(mx,my,x+16,yy,w-100,29));
                VisionHudTheme.round(g,x+22,yy+7,6,15,3,pin.rgb());
                String distance=Math.round(minecraft.player.position().distanceTo(pin.center()))+" м";
                VisionFonts.fit(g,font,pin.name(),x+34,yy+4,w-200,VisionMenuTheme.WHITE);
                VisionFonts.fit(g,font,pin.x()+"   "+pin.y()+"   "+pin.z(),x+34,yy+17,w-130,VisionMenuTheme.MUTED);
                VisionFonts.draw(g,font,distance,x+w-92-VisionFonts.width(font,distance),yy+4,VisionMenuTheme.CYAN);
                button(g,x+w-80,yy,64,29,pin.visible()?"Скрыть":"Показать",pin.visible(),mx,my);
            }
            motion.arrow(g,x+16,y+h-29,28,20,false,page>0,mx,my);
            motion.arrow(g,x+49,y+h-29,28,20,true,page<last(),mx,my);
            VisionFonts.fit(g,font,(page+1)+"/"+(last()+1)+" · "+minecraft.level.dimension().identifier().getPath(),x+86,y+h-23,w-184,VisionMenuTheme.MUTED);
        }
        if(!error.isEmpty())VisionFonts.fit(g,font,error,x+16,layout.bodyBottom()-12,w-32,VisionMenuTheme.RED);
    }
    @Override protected boolean menuClicked(MouseButtonEvent e,boolean twice){
        double mx=e.x(),my=e.y();int top=layout.bodyTop();
        if(e.button()==0 && scope!=null && scope.equals(VisionWaypoints.scope())){
            if(form){
                if(hit(mx,my,x+16,top+82,w-32,23)){
                    confirm=false;minecraft.setScreen(new OreColorPickerScreen("Цвет точки",()->rgb,c->rgb=c,this));return true;
                }
                if(hit(mx,my,x+16,y+h-29,87,20)){save(false);return true;}
                if(editing>=0&&hit(mx,my,x+108,y+h-29,91,20)){if(confirm)save(true);else confirm=true;return true;}
            }else{
                if(hit(mx,my,x+16,top,126,22)){edit(-1);return true;}
                if(hit(mx,my,x+148,top,w-164,22)){VisionAdvanced.waypoints=!VisionAdvanced.waypoints;VisionAdvanced.save();return true;}
                if(page>0&&hit(mx,my,x+16,y+h-29,28,20)){page--;return true;}
                if(page<last()&&hit(mx,my,x+49,y+h-29,28,20)){page++;return true;}
                for(int i=0;i<rows();i++){
                    int idx=page*rows()+i,yy=top+29+i*33;
                    if(idx>=VisionWaypoints.all().size())break;
                    if(hit(mx,my,x+16,yy,w-100,29)){edit(idx);return true;}
                    if(hit(mx,my,x+w-80,yy,64,29)){
                        if(!VisionWaypoints.change(scope,idx,VisionWaypoints.all().get(idx).flip()))error="Ошибка записи";
                        return true;
                    }
                }
            }
        }
        return super.menuClicked(e,twice);
    }
    @Override protected boolean menuScrolled(double x,double y,double h,double v){
        if(form||v==0)return false;
        page=Math.clamp(page+(v>0?-1:1),0,last());return true;
    }
    @Override public void onClose(){if(form)list();else super.onClose();}
}
