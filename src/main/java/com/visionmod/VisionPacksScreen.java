package com.visionmod;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import static com.visionmod.VisionGuiTheme.*;
import static com.visionmod.VisionPacks.*;
import static com.visionmod.VisionPacks.Slot.*;

final class VisionPacksScreen extends VisionPanelScreen {
    private static final String[] SOURCES={"PvP","Vision","Мои РП"};
    private static final String[] TABS={"Весь РП","Оружие","Блоки","Предметы","Инвентарь","Броня"};
    private static final String[] SHORT_TABS={"Весь РП","Оружие","Блоки","Предм.","Инвент.","Броня"};
    private static final Slot[][] GROUPS={{},{SWORD,MACE,AXE,PICK},{BLOCKS},
        {PEARL,WIND,TOTEM,APPLE,CRYSTAL},{INVENTORY},{ARMOR}};
    private static final int[] COLORS={0xff49deca,0xfffc8fc8,0xfffc8c50,0xff8493ff,0xff68da90,
        0xffffce64,0xff7acbff,0xffcd86fa,0xffff6d84,0xff51c7fa};

    private record Card(String key,PackLibrary remote,PackPreviews.Image icon,PackPreviews.Image second,
                        List<PackPreviews.Image> samples,PackPreviews.Preview preview,boolean available,boolean installed,int color,ItemStack symbol){}
    private final PackPreviews previews=new PackPreviews();
    private final List<Card> cards=new ArrayList<>();
    private Selection draft=current;
    int source,tab,page;
    Slot slot;
    int gap,columns,cw,ch,grid,bar,sub,buttonHeight;
    private String message="";
    private static volatile String downloading="";
    private boolean refresh=true;
    private int pages;
    private boolean allInstalled;

    VisionPacksScreen(){super("РЕСУРСПАКИ");}

    @Override protected PanelLayout panelLayout(){
        int width=Math.min(this.width-12,688),height=Math.min(this.height-12,416);
        return new PanelLayout((this.width-width)/2,(this.height-height)/2,width,height);
    }
    private boolean narrow(){return w<460;}
    private int left(){return x+12;}
    private int right(){return x+w-12;}
    private int span(){return w-24;}
    int cardX(int i){
        int n=Math.min(columns,cards.size()-(i/columns)*columns);
        return x+(w+gap-n*(cw+gap))/2+i%columns*(cw+gap);
    }
    int cardY(int i){return grid+i/columns*(ch+gap);}
    int tabX(int i){return left()+(span()+4)*i/TABS.length;}
    private static boolean section(Slot slot){return slot==BLOCKS||slot==INVENTORY||slot==ARMOR;}
    int slotX(int i){return left()+(span()+3)*i/GROUPS[tab].length;}
    int sourceX(int i){return x+w-48-(3-i)*65;}
    private int capacity(){return columns*2;}
    private int maxPage(){return pages;}
    private boolean dirty(){return !draft.equals(current);}
    @Override protected String closeLabel(){return dirty()?"Применить":"Готово";}
    @Override protected boolean highlightClose(){return dirty();}
    @Override protected void build(){
        gap=h<300?4:7;
        bar=y+(h<300?47:52);
        buttonHeight=h<300?18:22;
        sub=bar+buttonHeight+gap;
        grid=sub+buttonHeight+gap;

        if(refresh){minecraft.getResourcePackRepository().reload();refresh=false;}
        rebuild();
    }
    @Override public void removed(){
        previews.close();
        cards.clear();
        refresh=true;
        super.removed();
    }
    private List<String> keys(){
        if(source==1)return STYLES;
        if(source==2)return minecraft.getResourcePackRepository().getAvailableIds().stream()
            .filter(name->name.startsWith("file/")).sorted().toList();
        return PackLibrary.catalog().stream().filter(p->slot==null||p.slots().contains(slot.name())).map(PackLibrary::id).toList();
    }

    private void rebuild(){rebuild(true);}
    private void rebuild(boolean revealSelection){
        previews.close();
        cards.clear();
        var keys=keys();
        columns=narrow()?3:5;
        int n=keys.size();
        if(n>0&&n<=columns)columns=n;
        else if(n<=columns*2&&n>0)columns=(n+1)/2;
        cw=Math.min(172,(span()-(columns-1)*gap)/columns);
        ch=n>0&&n<=columns?y+h-49-grid:(y+h-49-grid-gap)/2;
        pages=Math.max(0,(n-1)/capacity());
        int selected=keys.indexOf(draft.forSlot(slot));
        if(revealSelection&&selected>=0)page=selected/capacity();
        page=Math.min(page,pages);
        allInstalled=missing().isEmpty();
        int offset=page*capacity();
        for(int i=offset;i<Math.min(keys.size(),offset+capacity());i++){
            String key=keys.get(i);
            var entry=PackLibrary.catalog().stream().filter(p->key.equals(p.id())).findFirst().orElse(null);
            Pack pack=local(minecraft.getResourcePackRepository(),key);
            boolean onboard=STYLES.contains(key);
            var samples=slot==BLOCKS&&(onboard||pack!=null)?previews.blocks(key,pack,draft.base()):List.<PackPreviews.Image>of();
            var preview=(slot==ARMOR||slot==INVENTORY||slot==MACE&&pack!=null)&&(onboard||pack!=null)
                ?previews.section(key,pack,slot):null;
            var icon=slot==BLOCKS?null:preview!=null?preview.panel():onboard?previews.embedded(key,slot==null?SWORD:slot):
                pack==null?null:previews.external(pack,slot);
            var second=onboard&&slot==null?previews.embedded(key,MACE):null;
            boolean usable=slot==BLOCKS?!samples.isEmpty():preview!=null?preview.available():
                onboard||pack!=null&&(slot!=null?icon!=null:pack.getCompatibility().isCompatible());
            var symbol=slot==BLOCKS?Items.GRASS_BLOCK:slot==ARMOR?Items.DIAMOND_CHESTPLATE:slot==INVENTORY?Items.CHEST:
                slot==MACE||entry!=null&&entry.slots().contains("MACE")?Items.MACE:
                entry!=null&&entry.slots().contains("CRYSTAL")?Items.END_CRYSTAL:Items.DIAMOND_SWORD;
            int index=entry==null?i:PackLibrary.catalog().indexOf(entry);
            cards.add(new Card(key,entry,icon,second,samples,preview,usable,onboard||pack!=null,COLORS[index%COLORS.length],new ItemStack(symbol)));
        }
    }

    private void change(int src,int category,Slot selected){
        source=src;tab=category;slot=selected;message="";page=0;rebuild();
    }
    private void centered(GuiGraphics g,String text,int cx,int cy,int space,int color,boolean bold){
        int width=bold?VisionFonts.headingWidth(font,text):VisionFonts.width(font,text);
        float scale=Math.clamp(space/(float)Math.max(1,width),.72f,1f);
        int limit=(int)(space/scale);
        g.pose().pushMatrix();g.pose().translate(cx,cy);g.pose().scale(scale,scale);
        int start=-Math.min(width,limit)/2;
        if(bold)VisionFonts.heading(g,font,text,start,-5,limit,color);
        else VisionFonts.fit(g,font,text,start,-4,limit,color);
        g.pose().popMatrix();
    }
    private void control(GuiGraphics g,String text,int bx,int by,int bw,int bh,boolean selected,int mx,int my){
        boolean over=hit(mx,my,bx,by,bw,bh);
        motion.button(g,bx,by,bw,bh,selected,over);
        centered(g,text,bx+bw/2,by+bh/2,bw-7,over||selected?WHITE:MUTED,false);
    }

    @Override protected void draw(GuiGraphics g,int mx,int my,float delta){
        if(narrow())control(g,SOURCES[source]+"  ›",x+w-123,y+11,74,22,true,mx,my);
        else for(int i=0;i<3;i++)control(g,SOURCES[i],sourceX(i),y+11,60,22,i==source,mx,my);
        for(int i=0;i<TABS.length;i++)
            control(g,narrow()?SHORT_TABS[i]:TABS[i],tabX(i),bar,tabX(i+1)-tabX(i)-4,buttonHeight,tab==i,mx,my);
        if(section(slot)){
            boolean fetch=source==0&&!allInstalled;
            int extra=source==2?88:fetch?108:0;
            String description=switch(slot){
                case INVENTORY -> narrow()?"Окна и хотбар":"Инвентарь, контейнеры и хотбар";
                case ARMOR -> narrow()?"Комплект брони":"Броня на персонаже и иконки предметов";
                default -> narrow()?"Блоки одним набором":"Один ресурспак для всех блоков";
            };
            VisionFonts.heading(g,font,description,
                left()+2,sub+buttonHeight/2-5,span()-extra-4,WHITE);
            if(fetch)control(g,"Скачать наборы",right()-103,sub,103,buttonHeight,false,mx,my);
            if(source==2)control(g,"Обновить",right()-86,sub,86,buttonHeight,false,mx,my);
        }else if(slot!=null){
            for(int i=0;i<GROUPS[tab].length;i++){
                var option=GROUPS[tab][i];
                int x1=slotX(i),w1=slotX(i+1)-x1-3;
                control(g,option.title,x1,sub,w1,buttonHeight,option==slot,mx,my);
                if(draft.overrides().containsKey(option))round(g,x1+w1-6,sub+3,3,3,1,accent());
            }
        }else if(source==0){
            String action=allInstalled?"Обновить":"Скачать все · 6,4 МБ";
            VisionFonts.heading(g,font,narrow()?"PvP · Modrinth":"Популярные PvP-паки  /  Modrinth",left()+2,sub+buttonHeight/2-5,span()-115,WHITE);
            control(g,action,right()-103,sub,103,buttonHeight,false,mx,my);
        }else if(source==1)VisionFonts.heading(g,font,"10 встроенных наборов",left()+2,sub+buttonHeight/2-5,span()-4,WHITE);
        else{
            VisionFonts.fit(g,font,"resourcepacks",left()+2,sub+buttonHeight/2-4,span()-170,MUTED);
            control(g,"Папка",right()-161,sub,70,buttonHeight,false,mx,my);
            control(g,"Обновить",right()-86,sub,86,buttonHeight,false,mx,my);
        }
        String info="";
        for(int i=0;i<cards.size();i++){
            var card=cards.get(i);
            boolean over=hit(mx,my,cardX(i),cardY(i),cw,ch);
            drawCard(g,card,i,over);
            if(over)info=hint(card);
        }
        if(cards.isEmpty()){
            centered(g,source==2?"Добавь ZIP в resourcepacks и нажми «Обновить»":"В этой группе нет PvP-текстур",
                x+w/2,grid+ch-13,span(),MUTED,true);
            control(g,"Открыть Vision",x+w/2-55,grid+ch+2,110,20,false,mx,my);
        }
        String summary=slot==null?"Основа · "+label(draft.base()):slot.title+" · "+label(draft.forSlot(slot));
        if(!draft.overrides().isEmpty())summary+="   /   Замен "+draft.overrides().size();
        if(dirty())summary+="   ·   Не применено";
        String status=!downloading.isEmpty()?downloading:!error.isEmpty()?error:!message.isEmpty()?message:!info.isEmpty()?info:summary;
        VisionFonts.fit(g,font,status,left()+2,y+h-43,span()-4,error.isEmpty()?MUTED:0xFFFF9DA3);
        int fy=y+h-29;
        control(g,"Сбросить всё",x+16,fy,75,20,false,mx,my);
        if(slot!=null)control(g,"Из основы",x+95,fy,57,20,false,mx,my);
        int max=maxPage();
        if(max>0){
            int px=x+w-153;
            motion.arrow(g,px,fy,23,20,false,page>0,mx,my);
            motion.arrow(g,px+27,fy,23,20,true,page<max,mx,my);
            if(w>410)VisionFonts.fit(g,font,(page+1)+" / "+(max+1),px-42,fy+6,40,MUTED);
        }
    }

    private String hint(Card card){
        var pack=card.remote;
        if(!card.installed&&pack!=null)
            return "Скачать "+pack.name()+" · "+pack.displaySize()+" · "+pack.author()+" · ЛКМ";
        if(!card.available)return slot==null?"Версия РП не подходит для 1.21.11":"В наборе нет этой текстуры";
        if(slot==BLOCKS)return label(card.key)+" · Выбрать все блоки пака";
        if(slot==INVENTORY)return label(card.key)+" · Изменить оформление окон и хотбара";
        if(slot==ARMOR)return label(card.key)+" · Заменить комплект брони";
        if(slot==MACE&&is3d(card))return label(card.key)+" · 3D в руке, обычная иконка в инвентаре";
        return label(card.key)+" · "+(slot==null?"Выбрать весь набор":"Заменить только «"+slot.title+"»");
    }

    private boolean is3d(Card card){
        return STYLES.contains(card.key)||card.remote!=null&&
            (card.remote.project().equals("mace-but-3d-resourcepack")||card.remote.project().equals("mace-fusion"));
    }

    private void drawCard(GuiGraphics g,Card card,int i,boolean hover){
        int bx=cardX(i),by=cardY(i),cx=bx+cw/2;
        boolean selected=draft.forSlot(slot).equals(card.key);
        float light=motion.light(bx,by,hover);
        int tone=card.color;
        int line=selected?tone:VisionGeometry.blendRgb(BORDER,tone,light*.63f);
        int fill=VisionGeometry.blendRgb(CARD,tone,(selected?.22f:.055f)+light*.065f);
        round(g,bx,by,cw,ch,7,line);
        round(g,bx+1,by+1,cw-2,ch-2,6,fill);
        int titleH=ch<60?14:21;
        boolean captions=ch>=72;
        boolean fetch=!card.installed&&card.remote!=null;
        boolean active=card.available||fetch;
        centered(g,label(card.key),cx,by+titleH/2+1,cw-(slot==BLOCKS&&!captions?26:10),active?WHITE:FAINT,true);
        int body=ch-titleH-(captions?18:1);
        int mid=by+titleH+body/2;
        if(fetch&&ch>=83)mid-=6;
        int size=Math.min(cw-12,body-5);
        if(!card.samples.isEmpty()){
            // One hit target per pack, with a square arrangement or a single row on short screens.
            int cols=body>=cw*.55f?2:4;
            int rows=4/cols;
            int r=Math.max(2,Math.min((cw-8)/cols,(body-2)/rows)/2-1);
            int stepX=Math.min((cw-6)/cols,2*r+Math.max(3,r/3));
            int stepY=r*2+2;
            for(int j=0;j<card.samples.size();j++){
                int dx=(2*(j%cols)-cols+1)*stepX/2,dy=(2*(j/cols)-rows+1)*stepY/2;
                card.samples.get(j).cube(g,cx+dx,mid+dy,r);
            }
        }else if(slot==ARMOR&&card.preview!=null&&(!card.preview.suits().isEmpty()||card.icon!=null)){
            card.preview.drawArmor(g,cx,mid,cw-10,body-4);
        }else if(slot==INVENTORY&&card.preview!=null&&(card.icon!=null||card.preview.bar()!=null)){
            card.preview.drawInventory(g,cx,mid,cw-10,body-6);
        }else if(card.icon!=null){
            if(card.second!=null){
                int s=Math.min(size,cw/2);
                card.icon.draw(g,cx-s*2/5,mid+1,s);
                card.second.draw(g,cx+s*2/5,mid-1,s);
            }else card.icon.draw(g,cx,mid,size);
        }else if(fetch||card.available&&slot!=null){
            int s=Math.max(8,Math.min(fetch&&ch>=83?size-14:size,36));
            if(ch>=72||!fetch){
                round(g,cx-s/2-3,mid-s/2-2,s+6,s+6,s/2+2,VisionGeometry.blendRgb(fill,tone,.14f));
                g.pose().pushMatrix();g.pose().translate(cx,mid);g.pose().scale(s/16f,s/16f);
                g.renderItem(card.symbol,-8,-8);g.pose().popMatrix();
            }
            if(fetch&&ch>=83)centered(g,section(slot)?slot.title:card.remote.subject(),cx,by+ch-26,cw-8,MUTED,false);
            if(fetch&&!captions)centered(g,"Скачать",cx,mid,cw-6,tone,false);
        }else centered(g,card.available?"Весь РП":"Нет",cx,mid,cw-6,MUTED,false);
        if(captions){
            String foot=fetch?"↓ "+card.remote.downloads()/1000+" тыс.":!card.available?"Недоступно":
                selected?"Выбрано":slot==MACE&&is3d(card)?"3D в руке":section(slot)?"Выбрать":card.remote!=null?card.remote.author():card.second!=null?"Vision  ·  32x":"Выбрать";
            centered(g,foot,cx,by+ch-10,cw-8,active?tone:FAINT,false);
        }
        if(selected){
            int markY=slot==BLOCKS&&!captions?by+3:by+ch-12;
            round(g,bx+cw-12,markY,9,9,4,tone);
            round(g,bx+cw-9,markY+3,3,3,1,BACK);
        }
    }

    private List<PackLibrary> missing(){
        return PackLibrary.catalog().stream().filter(p->slot==null||p.slots().contains(slot.name()))
            .filter(p->!minecraft.getResourcePackRepository().isAvailable(p.id())).toList();
    }
    private void refreshFiles(){
        minecraft.getResourcePackRepository().reload();
        message="";rebuild();
    }
    private void download(List<PackLibrary> list,boolean choose){
        if(!downloading.isEmpty())return;
        if(list.isEmpty()){refreshFiles();return;}
        var directory=minecraft.getResourcePackDirectory();
        var selected=slot;
        int from=source;
        var before=draft;
        message="";error="";downloading="Подключение к Modrinth…";
        CompletableFuture.supplyAsync(()->{
            int failed=0,count=0;
            for(var pack:list){
                downloading="Загрузка "+(++count)+" / "+list.size()+" · "+pack.name();
                try{pack.download(directory);}
                catch(Exception e){failed++;System.err.println("[Vision] "+pack.project()+": "+e);}
            }
            return failed;
        }).whenCompleteAsync((failed,err)->{
            downloading="";
            if(!(minecraft.screen instanceof VisionPacksScreen screen))return;
            screen.refreshFiles();
            if(err!=null||failed>0){screen.message="Не все РП скачаны. Проверь сеть и папку resourcepacks";return;}
            if(choose&&screen==this&&slot==selected&&source==from&&draft.equals(before)){
                String key=list.getFirst().id();
                if(cards.stream().anyMatch(c->c.key.equals(key)&&c.available)){
                    draft=draft.select(slot,key);
                    screen.message="Выбран "+label(key)+" · Нажми «Применить»";
                }else screen.message="Пак загружен. Выбери его карточку";
            }else screen.message="Загружено · "+list.size();
        },minecraft);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e,boolean doubled){
        double mx=e.x(),my=e.y();
        if(e.button()!=0)return super.mouseClicked(e,doubled);
        message="";error="";
        if(narrow()){
            if(hit(mx,my,x+w-123,y+11,74,22)){change((source+1)%3,tab,slot);return true;}
        }else for(int i=0;i<3;i++)if(hit(mx,my,sourceX(i),y+11,60,22)){change(i,tab,slot);return true;}
        for(int i=0;i<TABS.length;i++)if(hit(mx,my,tabX(i),bar,tabX(i+1)-tabX(i)-4,buttonHeight)){
            Slot next=i==0?null:GROUPS[i][0];
            // Start with live examples even before the first PvP download.
            boolean offline=section(next)&&slot!=next&&source==0&&PackLibrary.catalog().stream()
                .noneMatch(p->p.slots().contains(next.name())&&minecraft.getResourcePackRepository().isAvailable(p.id()));
            change(offline?1:source,i,next);return true;
        }
        if(section(slot)){
            if(source==0&&!allInstalled&&hit(mx,my,right()-103,sub,103,buttonHeight)){download(missing(),false);return true;}
            if(source==2&&hit(mx,my,right()-86,sub,86,buttonHeight)){refreshFiles();return true;}
        }else if(slot!=null){
            for(int i=0;i<GROUPS[tab].length;i++)if(hit(mx,my,slotX(i),sub,slotX(i+1)-slotX(i)-3,buttonHeight)){
                change(source,tab,GROUPS[tab][i]);return true;
            }
        }else if(source==0&&hit(mx,my,right()-103,sub,103,buttonHeight)){download(missing(),false);return true;}
        else if(source==2){
            if(hit(mx,my,right()-161,sub,70,buttonHeight)){
                net.minecraft.util.Util.getPlatform().openPath(minecraft.getResourcePackDirectory());return true;
            }
            if(hit(mx,my,right()-86,sub,86,buttonHeight)){refreshFiles();return true;}
        }
        for(int i=0;i<cards.size();i++)if(hit(mx,my,cardX(i),cardY(i),cw,ch)){
            var card=cards.get(i);
            if(!card.installed&&card.remote!=null)download(List.of(card.remote),true);
            else if(card.available)draft=draft.select(slot,card.key);
            else message=hint(card);
            return true;
        }
        if(cards.isEmpty()&&hit(mx,my,x+w/2-55,grid+ch+2,110,20)){change(1,tab,slot);return true;}
        int fy=y+h-29;
        if(hit(mx,my,x+16,fy,75,20)){draft=EMPTY;if(section(slot))rebuild();return true;}
        if(slot!=null&&hit(mx,my,x+95,fy,57,20)){draft=draft.select(slot,"");return true;}
        int px=x+w-153;
        if(maxPage()>0&&hit(mx,my,px,fy,50,20)){
            if(mx<px+23)turn(-1);else if(mx>=px+27)turn(1);
            return true;
        }
        if(dirty()&&hit(mx,my,x+w-93,fy,77,20)){
            if(downloading.isEmpty()&&save(draft)){
                previews.close();cards.clear();
                minecraft.reloadResourcePacks().thenRunAsync(()->{
                    draft=current;
                    if(minecraft.screen==this)rebuild();
                },minecraft);
            }
            return true;
        }
        return super.mouseClicked(e,doubled);
    }
    private void turn(int n){
        int next=Math.clamp(page+n,0,maxPage());
        if(next!=page){page=next;rebuild(false);}
    }
    @Override public boolean mouseScrolled(double mx,double my,double horizontal,double vertical){
        if(vertical!=0&&maxPage()>0&&hit(mx,my,left(),grid,span(),2*ch+gap)){turn(vertical<0?1:-1);return true;}
        return super.mouseScrolled(mx,my,horizontal,vertical);
    }
}
