package com.visionmod;

import com.visionmod.VisionDashboardScreen.Module;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import static com.visionmod.VisionGuiTheme.*;

/** Per-module sheet. Choices share geometry and callbacks with their hit areas. */
final class VisionModulePanel {
    private record Choice(String title, String[] values, IntSupplier current, IntConsumer set) {}
    private static final float[] ZOOM={.50f,.35f,.20f};
    private final Module module;
    private final String category;
    private final int glyph, ink;
    private final List<Choice> choices;
    private final MenuMotion motion=new MenuMotion();
    final ModuleLayout layout;
    private float position;

    VisionModulePanel(Module module,String category,int glyph,int ink,int width,int height) {
        this.module=module;
        this.category=category;
        this.glyph=glyph;
        this.ink=ink;
        position=module.enabled().getAsBoolean()?1:0;
        choices=choices(module);
        layout=ModuleLayout.of(width,height,2+(choices.isEmpty() ? module.options()==null?0:1 : choices.size()));
    }

    private static List<Choice> choices(Module m) {
        return switch(m.title()) {
            case "Armor Warning" -> List.of(new Choice("Порог прочности",new String[]{"10%","15%","25%"},
                CombatModule.Setting.ARMOR::index,CombatModule.Setting.ARMOR::select));
            case "Advanced NameTags" -> List.of(new Choice("Размер брони",new String[]{"50%","75%","100%","125%","150%"},
                CombatModule.Setting.TAG_ARMOR::index,CombatModule.Setting.TAG_ARMOR::select));
            case "Combo Counter" -> List.of(new Choice("Пауза между ударами",new String[]{"2 с","3 с","5 с"},
                CombatModule.Setting.COMBO::index,CombatModule.Setting.COMBO::select));
            case "Floating Damage" -> List.of(new Choice("Размер цифр",new String[]{"100%","125%","150%"},
                CombatModule.Setting.NUMBERS::index,CombatModule.Setting.NUMBERS::select));
            case "Damage Direction" -> List.of(new Choice("Время показа",new String[]{"1 с","2 с","3 с"},
                CombatModule.Setting.DIRECTION::index,CombatModule.Setting.DIRECTION::select));
            case VisionDashboardScreen.CAMERA_BLUR -> List.of(new Choice("Сила размытия",new String[]{"Лёгкое","Среднее","Сильное"},
                ()->VisionAdvanced.blurStrength, i->{VisionAdvanced.blurStrength=i;VisionAdvanced.save();}));
            case VisionDashboardScreen.ROCKET_TIMER -> {
                var modes=VisionAdvanced.RocketMode.values();
                yield List.of(new Choice("Когда показывать таймер",java.util.Arrays.stream(modes).map(mode->mode.label).toArray(String[]::new),
                    ()->VisionAdvanced.rocketMode.ordinal(), i->{VisionAdvanced.rocketMode=modes[i];VisionAdvanced.save();}));
            }
            case "FullBright" -> List.of(new Choice("Яркость",new String[]{"3","6","12"},
                ()->switch(VisionAppearance.brightness){case 3->0;case 6->1;case 12->2;default->-1;},
                i->{VisionAppearance.brightness=3<<i;VisionAppearance.save();}));
            case "Zoom" -> List.of(new Choice("Начальное приближение",new String[]{"2×","2,86×","5×"},
                ()->VisionExtras.zoomFactor==ZOOM[0]?0:VisionExtras.zoomFactor==ZOOM[1]?1:2,
                i->{VisionExtras.zoomFactor=ZOOM[i];VisionExtras.save();}));
            case "Free Look" -> List.of(new Choice("Сглаживание",new String[]{"Выкл","Вкл"},
                ()->FreeLook.smooth?1:0,i->{FreeLook.smooth=i==1;VisionExtras.save();}));
            case "Totem Animation" -> List.of(new Choice("Масштаб",new String[]{"50%","75%","100%"},
                ()->VisionAdvanced.totemAnimationPercent/25-2,i->{VisionAdvanced.totemAnimationPercent=50+i*25;VisionAdvanced.save();}));
            case "Custom Sound" -> List.of(new Choice("Звук попадания",new String[]{"Мягкий","Аметист","Звон"},
                VisionExtendedFeatures::soundPreset,VisionExtendedFeatures::setSoundPreset));
            case "Air Hearts","Snowflakes" -> List.of(
                new Choice("Положение",new String[]{"В мире","У камеры"},()->VisionExtras.ambientStyle,
                    i->{VisionExtras.ambientStyle=i;VisionExtras.save();}),
                new Choice("Плотность",new String[]{"Низкая","Средняя","Высокая"},()->VisionExtras.ambientDensity-1,
                    i->{VisionExtras.ambientDensity=i+1;VisionExtras.save();}));
            default -> List.of();
        };
    }

    private String subtitle() {
        return switch(module.title()) {
            case "Local Pet" -> VisionPetRenderer.suspended()?"Ошибка рендера · включи заново":module.info();
            case "Trails","China Hat","Jump Circles","Target ESP" -> VisionWorldEffects.suspended()?"Ошибка рендера · включи заново":module.info();
            case "Custom Models" -> VisionCustomModels.suspended()?"Ошибка модели · включи заново":"config/visionmod/custom-model.json";
            case VisionDashboardScreen.CAMERA_BLUR -> VisionCameraBlur.suspended()?"Эффект недоступен на этом рендерере":"Размывает мир при повороте камеры";
            case VisionDashboardScreen.ROCKET_TIMER -> "Время тяги или полёта · ~ означает оценку";
            default -> module.info();
        };
    }

    private String optionLabel() {
        return switch(module.title()) {
            case VisionDashboardScreen.HITBOXES -> "Группы и цвет";
            case VisionDashboardScreen.NO_INTERACT -> "Какие блоки пропускать";
            case VisionDashboardScreen.TAPE_MOUSE -> "Кнопка и интервал";
            case "World Lyrics" -> "Текст и синхронизация";
            case "Точки · Waypoints" -> "Управление точками";
            case "Crosshair Editor" -> "Редактор прицела";
            case "Ore Highlight" -> "Руды и цвета";
            case "Particles" -> "Фильтры частиц";
            case "Trails" -> "Настройки следа";
            case "Local Pet" -> "Цвет питомца";
            case "World Color" -> "Палитра мира";
            case "Hit Color" -> "Цвет попадания";
            case "Block Outline" -> "Цвет контура";
            case VisionExtendedFeatures.FRIEND_ZONE -> "Список друзей";
            case "Зловещее хранилище" -> "Выбор награды";
            default -> "Настроить эффект";
        };
    }

    private String optionValue() {
        return switch(module.title()) {
            case VisionDashboardScreen.HITBOXES -> VisionFilter.HITBOXES.summary();
            case VisionDashboardScreen.NO_INTERACT -> VisionFilter.NO_INTERACT.summary();
            case VisionDashboardScreen.TAPE_MOUSE -> TapeMouse.settings().label();
            case "World Lyrics" -> VisionMediaSession.state();
            case "Точки · Waypoints" -> "В этом измерении · "+VisionWaypoints.all().size();
            case "Local Pet" -> VisionExtendedFeatures.petColorLabel();
            case "World Color" -> VisionExtendedFeatures.colorLabel();
            case "Hit Color" -> VisionTools2.hitColorName();
            case VisionExtendedFeatures.FRIEND_ZONE -> "Друзей · "+VisionExtendedFeatures.friendCount();
            case "Ore Highlight" -> "Радиус · "+VisionPerformance.oreRadius+" бл.";
            default -> "";
        };
    }

    private static boolean hit(double mx,double my,int x,int y,int w,int h) {
        return mx>=x && mx<x+w && my>=y && my<y+h;
    }

    private void surface(GuiGraphics g,int row,boolean hover) {
        int x=layout.x(),y=layout.row(row),w=layout.w(),h=layout.rowHeight();
        float light=motion.light(x,y,hover);
        round(g,x,y,w,h,9,tint(BORDER,.55f*light));
        round(g,x+1,y+1,w-2,h-2,8,tint(CARD,.095f*light));
    }
    private void header(GuiGraphics g,Font font,int mx,int my) {
        var p=layout;
        frame(g,p.left(),p.top(),p.width(),p.height());
        int center=p.top()+p.header()/2;
        int badge=p.header()>55?40:34;
        int tx=p.x()+badge+10;
        int room=p.closeX()-tx-8;
        int titleWidth=VisionFonts.headingWidth(font,module.title());
        float size=Math.clamp((float)room/Math.max(1,titleWidth),1f,1.35f);
        editorSkyline(g,p.left(),p.top(),p.width(),p.header(),tx+Math.min(room,Math.round(titleWidth*size)));
        round(g,p.x(),center-badge/2,badge,badge,10,VisionGeometry.blendRgb(BACK,ink,.19f));
        glyph(g,glyph,p.x()+7,center-badge/2+7,badge-14,ink);
        VisionFonts.draw(g,font,category,tx,center-14,0xFFD6D8F1);
        g.pose().pushMatrix();
        g.pose().translate(tx,center-1);
        g.pose().scale(size,size);
        VisionFonts.heading(g,font,module.title(),0,0,(int)(room/size),WHITE);
        g.pose().popMatrix();
        motion.close(g,p.closeX(),p.closeY(),32,mx,my);
    }

    void draw(GuiGraphics g,Font font,int mx,int my) {
        var p=layout;
        float step=motion.begin(System.nanoTime());
        header(g,font,mx,my);
        int x=p.x(),w=p.w(),h=p.rowHeight(),cy=p.center(0);
        boolean on=module.enabled().getAsBoolean();
        boolean hover=hit(mx,my,x,p.row(0),w,h);
        surface(g,0,hover);
        position+=((on?1:0)-position)*step;
        int track=VisionGeometry.blendRgb(0xFF494D67,accent(),position);
        int toggleX=x+w-45;
        round(g,toggleX,cy-9,34,18,9,track);
        g.pose().pushMatrix();
        g.pose().translate(16*position,0);
        round(g,toggleX+3,cy-6,12,12,6,WHITE);
        g.pose().popMatrix();
        int tx=x+12;
        VisionFonts.heading(g,font,on?"Включено":"Выключено",tx,cy-11,w-72,on?accent():WHITE);
        String desc=subtitle();
        VisionFonts.fit(g,font,desc,tx,cy+3,w-65,MUTED);
        bindRow(g,font,mx,my);
        if (!choices.isEmpty()) {
            for(int i=0;i<choices.size();i++) choice(g,font,choices.get(i),2+i,mx,my);
        } else if(module.options()!=null) {
            int ry=p.row(2),mid=p.center(2);
            surface(g,2,hit(mx,my,x,ry,w,h));
            icon(g,SETTINGS,x+11,mid-8,16,accent());
            String value=optionValue();
            VisionFonts.heading(g,font,optionLabel(),x+36,mid-(value.isEmpty()?5:12),w-69,WHITE);
            if (!value.isEmpty()) VisionFonts.fit(g,font,value,x+36,mid+3,w-69,MUTED);
            chevron(g,true,x+w-25,mid-6,accent());
        }
        branding(g,font,p.left(),p.top(),p.width(),p.height());
        if (hover && VisionFonts.width(font,desc)>w-65)
            tooltip(g,font,desc,mx,my,p.left()*2+p.width(),p.top()*2+p.height());
    }
    private void bindRow(GuiGraphics g,Font font,int mx,int my) {
        var p=layout;
        int id=module.binding(),x=p.x(),cy=p.center(1);
        boolean bound=VisionHotkeys.code(id)!=0;
        int keyX=p.keyX(bound), keyW=bound?72:87;
        boolean overClear=bound&&hit(mx,my,p.clearX(),cy-12,48,24);
        boolean over=!overClear&&hit(mx,my,x,p.row(1),p.w(),p.rowHeight());
        surface(g,1,over);
        icon(g,KEY,x+11,cy-8,16,accent());
        int space=keyX-x-39;
        VisionFonts.heading(g,font,space>=100?"Горячая клавиша":"Клавиша",x+36,cy-11,space,WHITE);
        VisionFonts.fit(g,font,VisionHotkeys.isHold(id)?"Удерживать":"По нажатию",x+36,cy+3,space,MUTED);
        float light=motion.light(keyX,cy-12,over);
        round(g,keyX,cy-12,keyW,24,6,tint(BORDER,.42f+.4f*light));
        round(g,keyX+1,cy-11,keyW-2,21,5,tint(CARD,.15f+.14f*light));
        String label=bound ? VisionHotkeys.label(id) : "Назначить";
        int span=VisionFonts.width(font,label);
        VisionFonts.fit(g,font,label,keyX+Math.max(5,(keyW-span)/2),cy-5,keyW-10,WHITE);
        if (bound) {
            round(g,p.clearX(),cy-12,48,24,6,overClear?0xFF5C2B44:0xFF312637);
            VisionFonts.centered(g,font,"Снять",p.clearX()+24,cy-4,0xFFFFA9BB);
        }
    }
    private static int foreground(int color) {
        int brightness=((color>>16)&255)*299+((color>>8)&255)*587+(color&255)*114;
        return brightness>147000?BACK:WHITE;
    }
    private void choice(GuiGraphics g,Font font,Choice choice,int row,int mx,int my) {
        var p=layout;
        surface(g,row,false);
        int count=choice.values().length, w=p.optionWidth(count),y=p.optionY(row),h=p.optionHeight();
        VisionFonts.heading(g,font,choice.title(),p.x()+11,p.stacked()?p.row(row)+5:p.center(row)-5,
            p.stacked()?p.w()-22:62,WHITE);
        int selected=choice.current().getAsInt();
        for(int i=0;i<count;i++) {
            int x=p.optionX(i,count);
            float light=motion.light(x,y,hit(mx,my,x,y,w,h));
            boolean active=i==selected;
            round(g,x,y,w,h,6,active?accent():tint(0xFF292C43,.20f*light));
            String label=choice.values()[i];
            int color=active?(foreground(accent())):light>.25f?WHITE:MUTED;
            VisionFonts.centered(g,font,label,x+w/2,y+(h-8)/2,color);
        }
    }

    void click(VisionDashboardScreen parent,double mx,double my,int button) {
        var p=layout;
        int id=module.binding();
        if (button==0 && hit(mx,my,p.closeX(),p.closeY(),32,32)) {parent.closeDetails();return;}
        if (button==2) {parent.bind(id,module.title());return;}
        if (button!=0) return;
        if (hit(mx,my,p.x(),p.row(0),p.w(),p.rowHeight())) {module.toggle().run();return;}
        if (hit(mx,my,p.x(),p.row(1),p.w(),p.rowHeight())) {
            if (VisionHotkeys.code(id)!=0 && hit(mx,my,p.clearX(),p.center(1)-12,48,24)) VisionHotkeys.assign(id,0);
            else parent.bind(id,module.title());
            return;
        }
        if (choices.isEmpty()) {
            if (module.options()!=null && hit(mx,my,p.x(),p.row(2),p.w(),p.rowHeight())) module.options().run();
            return;
        }
        for(int row=2;row<p.rows();row++) {
            Choice choice=choices.get(row-2);
            int count=choice.values().length;
            for(int i=0;i<count;i++) if (hit(mx,my,p.optionX(i,count),p.optionY(row),p.optionWidth(count),p.optionHeight())) {
                if (choice.current().getAsInt()!=i) choice.set().accept(i);
                return;
            }
        }
    }
}
