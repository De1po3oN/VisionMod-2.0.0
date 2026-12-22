package com.visionmod;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/**
 * Original Vision dashboard 2.0. Unlike the legacy screen this uses a searchable
 * adaptive card grid with category navigation, details and real module actions.
 *
 * No external Fading files, UI resources or bytecode are used.
 * The dashboard deliberately reuses existing module toggles/settings so that
 * a visual refresh does not silently reset the user's configurations.
 */
public final class VisionDashboardScreen extends VisionMenuScreen {
    record Module(int category, String title, String info, int binding,
                          BooleanSupplier enabled, Runnable toggle, Runnable options) { }

    private static final int VISUAL = 0;
    private static final int HUD = 1;
    private static final int COMBAT = 2;
    private static final int WORLD = 3;
    private static final int MOTION = 4;
    private static final int TOOLS = 5;
    private static final int PERFORMANCE = 6;
    private static final String[] TABS = {
        "Визуал", "Интерфейс", "Бой", "Мир", "Движение", "Утилиты", "Производительность"
    };
    private static final String[] CAPTIONS={
        "Свет, окружение и видимость", "Информация во время игры", "Отклик и эффекты сражений",
        "Детали, которые оживляют мир", "Плавность, камера и анимации", "Повседневные удобства", "Баланс качества и скорости"
    };
    private static final int WHITE=VisionGuiTheme.WHITE, MUTED=VisionGuiTheme.MUTED;
    static final String HITBOXES="Хитбоксы", NO_INTERACT="No Interact";
    static final String CAMERA_BLUR="Размытие камеры";
    static final String TAPE_MOUSE="Tape Mouse";
    static final String ROCKET_TIMER="Таймер фейерверка";
    private static final List<Module> CATALOG = catalog();

    private int category;
    private int page;
    private Module details;
    private VisionModulePanel detailPanel;
    private int modal = 0; // 0: cards; 1: ore settings; 2: advanced tools
    private static final String[] ORE_NAMES = {
        "DIAMOND", "DEBRIS", "IRON", "GOLD", "REDSTONE",
        "EMERALD", "LAPIS", "COPPER", "COAL", "QUARTZ"
    };
    private static final String[] ADVANCED_TOOLS = {
        "Цвета руд", "Частицы", "Прицел", "Производительность", "Профили"
    };
    private EditBox search;
    private List<Module> cachedModules = List.of();
    private String cachedQuery = null;
    private int cachedCategory = -1;
    private DashboardLayout layout;
    private final java.util.Map<Module,Float> switchPositions=new java.util.IdentityHashMap<>();
    private final MenuMotion motion = new MenuMotion();
    private final java.util.Map<Module,Float> hoverPositions=new java.util.IdentityHashMap<>();
    private float navigationY=Float.NaN;
    private String hoverLabel="";
    private long hoverStarted;

    private int left, top, w, h, sidebar, contentX, contentW, columns, rows, cardsPerPage;

    public VisionDashboardScreen() {
        super(Component.literal("VISION 2.0"));
    }

    private static List<Module> catalog() {
        List<Module> m = new ArrayList<>();
        visual(m,"FullBright","Мягкий свет в тёмных местах",0);
        visual(m,"Ore Highlight","Цвета руд и радиус подсветки до 64 блоков",1);
        visual(m,"Clear Water","Прозрачность и видимость под водой",2);
        visual(m,"Clear Lava","Чёткий обзор в лаве",3);
        visual(m,"Player Hearts","Здоровье рядом с ником игрока",4);
        visual(m,"Particles","Частицы блоков, порталов и движения",5);
        m.add(new Module(VISUAL,"Free Look","Удерживай клавишу, чтобы осмотреться",VisionHotkeys.visual(6),
            ()->FreeLook.enabled,()->FreeLook.setEnabled(!FreeLook.enabled),
            null));
        m.add(new Module(VISUAL,"Скрыть ники и бирки","Подписи над игроками и мобами в мире",VisionHotkeys.HIDE_NAMES,
            ()->VisionAppearance.hideEntityNames,VisionAppearance::toggleEntityNames,null));
        m.add(new Module(VISUAL,CAMERA_BLUR,"Motion Blur при поворотах камеры",VisionHotkeys.CAMERA_BLUR,
            ()->VisionAdvanced.cameraBlur,()->{VisionAdvanced.cameraBlur=!VisionAdvanced.cameraBlur;VisionAdvanced.save();},null));
        extras(m,HUD,"CPS Counter","Текущая скорость кликов",0);
        extras(m,HUD,"Armor HUD","Иконки надетой брони и остаток прочности",1);
        extras(m,HUD,"Food + Sat","Голод и насыщение на одном виджете",2);
        extras(m,HUD,"Crosshair Editor","Форма, размер и цвет прицела",3);
        extras(m,HUD,"Shulker Summary","Содержимое шалкеров в одном списке",9);
        extras(m,HUD,"Snowflakes","Лёгкие снежинки вокруг игрока",7);
        extras(m,HUD,"Air Hearts","Плавные воздушные сердечки",8);
        m.add(new Module(HUD,"Tab Heads","Головы игроков в списке Tab",VisionHotkeys.TAB_HEADS,
            ()->VisionTabHeads.enabled,VisionTabHeads::toggle,null));
        extras(m,HUD,"Shulker Tooltip","Предпросмотр содержимого шалкера",15);
        feature(m,HUD,0); feature(m,HUD,1); feature(m,HUD,2);
        feature(m,HUD,4); feature(m,HUD,5);
        m.add(new Module(HUD,ROCKET_TIMER,"Остаток тяги на элитрах или время полёта твоей ракеты",VisionHotkeys.ROCKET_TIMER,
            ()->VisionAdvanced.rocketTimer,()->{VisionAdvanced.rocketTimer=!VisionAdvanced.rocketTimer;VisionAdvanced.save();},null));
        feature(m,COMBAT,3); feature(m,COMBAT,6); feature(m,COMBAT,7);
        world(m,COMBAT,0);
        tools(m,COMBAT,2);
        extended(m,COMBAT,1); extended(m,COMBAT,6);
        extras(m,WORLD,"Block Outline","Акцент на выбранном блоке",6);
        extras(m,WORLD,"Low Fire","Едва заметный огонь у нижнего края экрана",14);
        world(m,WORLD,1); world(m,WORLD,2); world(m,WORLD,3);
        extended(m,WORLD,0); extended(m,WORLD,2);
        extended(m,WORLD,3); extended(m,WORLD,4);
        extended(m,WORLD,7);
        m.add(new Module(WORLD,"Точки · Waypoints","Метки мира с координатами, цветом и расстоянием",VisionHotkeys.WAYPOINTS,
            ()->VisionAdvanced.waypoints,()->{VisionAdvanced.waypoints=!VisionAdvanced.waypoints;VisionAdvanced.save();},
            ()->net.minecraft.client.Minecraft.getInstance().setScreen(new VisionWaypointScreen())));
        extras(m,MOTION,"Zoom","Плавное приближение по клавише",4);
        motion(m,MOTION,0); motion(m,MOTION,1); motion(m,MOTION,2);
        motion(m,MOTION,3); motion(m,MOTION,4);
        extras(m,TOOLS,"Fast Scroller","Shift + колесо или Shift + ЛКМ по слотам",5);
        tools(m,TOOLS,0); tools(m,TOOLS,1);
        extended(m,TOOLS,5);
        m.add(new Module(TOOLS,"Зловещее хранилище","Автоключ при показе выбранной награды",VisionHotkeys.VAULT,
            VisionVault::enabled,VisionVault::toggle,
            ()->net.minecraft.client.Minecraft.getInstance().setScreen(new VisionVaultScreen())));
        extras(m,TOOLS,"Arrow Hit Sound","Звук попадания стрелой",10);
        extras(m,TOOLS,"Small Sword","Компактный меч в руке",11);
        extras(m,TOOLS,"Small Shield","Компактный щит в руке",12);
        extras(m,TOOLS,"Small Totem","Компактный тотем в руке",13);
        m.add(new Module(TOOLS,"Totem Animation","Компактная анимация активации тотема",VisionHotkeys.totemAnimationToggle(),()->VisionAdvanced.smallTotemAnimation,
            ()->{VisionAdvanced.smallTotemAnimation=!VisionAdvanced.smallTotemAnimation;VisionAdvanced.save();},null));
        m.add(new Module(TOOLS,"Shulker Grid","Предпросмотр 9 × 3 в инвентаре",VisionHotkeys.shulkerGridToggle(),()->VisionAdvanced.shulkerGrid,
            ()->{VisionAdvanced.shulkerGrid=!VisionAdvanced.shulkerGrid;VisionAdvanced.save();},null));
        m.add(new Module(PERFORMANCE,"Real FPS Boost",
            "Удобный баланс качества и скорости",VisionHotkeys.boostToggle(),
            ()->VisionRenderBoost.enabled,VisionRenderBoost::toggle,null));
        m.add(new Module(PERFORMANCE,"Adaptive Budgets",
            "Меньше нагрузки в сложных сценах",VisionHotkeys.performanceToggle(0),
            ()->VisionPerformance.adaptive,()->VisionHotkeys.togglePerformance(0),null));
        m.add(new Module(PERFORMANCE,"HUD Throttle",
            "Лёгкий интерфейс в людных местах",VisionHotkeys.performanceToggle(1),
            ()->VisionPerformance.limitHudOnBusySpawn,
            ()->VisionHotkeys.togglePerformance(1),null));
        m.add(new Module(PERFORMANCE,"Ambient Throttle",
            "Меньше фоновых эффектов при просадках",VisionHotkeys.performanceToggle(2),
            ()->VisionPerformance.reduceAmbientOnBusySpawn,
            ()->VisionHotkeys.togglePerformance(2),null));
        m.add(new Module(VISUAL,"No Movement","Почти неподвижные модели игроков и лёгкий кивок при уроне",VisionHotkeys.NO_MOVEMENT,
            ()->VisionAdvanced.noMovement,()->{VisionAdvanced.noMovement=!VisionAdvanced.noMovement;VisionAdvanced.save();},null));
        m.add(new Module(TOOLS,TAPE_MOUSE,"Автокликер · ЛКМ или ПКМ с выбранным интервалом",VisionHotkeys.TAPE_MOUSE,
            TapeMouse::enabled,TapeMouse::toggle,
            ()->net.minecraft.client.Minecraft.getInstance().setScreen(new VisionTapeMouseScreen())));
        m.add(new Module(TOOLS,"Pearl Clutch Helper","Удерживай ПКМ и выбери заряд сразу после броска перла",VisionHotkeys.PEARL_CLUTCH,
            ()->VisionAdvanced.pearlClutch,()->{VisionAdvanced.pearlClutch=!VisionAdvanced.pearlClutch;VisionAdvanced.save();},null));
        m.add(new Module(COMBAT,"Crystal Optimizer","Ускоренное размещение кристаллов при удержании ПКМ",VisionHotkeys.CRYSTAL_OPTIMIZER,
            ()->VisionAdvanced.crystalOptimizer,()->{VisionAdvanced.crystalOptimizer=!VisionAdvanced.crystalOptimizer;VisionAdvanced.save();},null));
        filter(m,VISUAL,HITBOXES,"Hitboxes · цвет рамки, игроки и животные",VisionHotkeys.HITBOXES,VisionFilter.HITBOXES);
        filter(m,TOOLS,NO_INTERACT,"Пропуск ПКМ по сундукам, верстакам и другим блокам",VisionHotkeys.NO_INTERACT,VisionFilter.NO_INTERACT);
        for(var module:CombatModule.values()){
            int category=switch(module){
                case NAMETAGS -> VISUAL;
                case ANIMATIONS -> MOTION;
                case DEATH -> WORLD;
                case SHIELD,EFFECTS,KEYS,FPS,ARMOR_WARNING -> HUD;
                default -> COMBAT;
            };
            m.add(new Module(category,module.title,module.info,VisionHotkeys.combat(module.ordinal()),
                module::enabled,module::toggle,null));
        }
        return List.copyOf(m);
    }

    private static void filter(List<Module> m,int category,String title,String info,int binding,VisionFilter filter){
        m.add(new Module(category,title,info,binding,filter::enabled,filter::toggle,
            ()->net.minecraft.client.Minecraft.getInstance().setScreen(new VisionFilterScreen(filter))));
    }

    private static void visual(List<Module> m,String name,String info,int i) {
        m.add(new Module(VISUAL,name,info,VisionHotkeys.visual(i),
            ()->switch(i) {
                case 0 -> VisionModClient.fullBright;
                case 1 -> VisionModClient.oreHighlight;
                case 2 -> VisionModClient.clearWater;
                case 3 -> VisionModClient.clearLava;
                case 4 -> VisionModClient.playerHearts;
                case 5 -> VisionModClient.particles;
                default -> false;
            },
            ()->{
                switch(i) {
                    case 0 -> VisionModClient.fullBright=!VisionModClient.fullBright;
                    case 1 -> VisionModClient.oreHighlight=!VisionModClient.oreHighlight;
                    case 2 -> VisionModClient.clearWater=!VisionModClient.clearWater;
                    case 3 -> VisionModClient.clearLava=!VisionModClient.clearLava;
                    case 4 -> VisionModClient.playerHearts=!VisionModClient.playerHearts;
                    case 5 -> VisionModClient.particles=!VisionModClient.particles;
                    default -> {}
                }
                VisionPerformance.custom();
            },
            i==1 ? VisionDashboardScreen::openOres
                : i==5 ? ()->net.minecraft.client.Minecraft.getInstance().setScreen(new ParticleSettingsScreen())
                : null));
    }

    private static void extras(List<Module> m,int category,String title,String info,int id) {
        Runnable options = switch(id) {
            case 3 -> ()->net.minecraft.client.Minecraft.getInstance().setScreen(new VisionCrosshairEditorScreen());
            case 6 -> ()->net.minecraft.client.Minecraft.getInstance().setScreen(OreColorPickerScreen.outline(null));
            default -> null;
        };
        m.add(new Module(category,title,info,VisionHotkeys.extra(id),()->VisionExtras.enabled(id),
            ()->VisionExtras.toggle(id),options));
    }

    private static void feature(List<Module> m,int category,int id) {
        m.add(new Module(category,VisionFeaturePack.NAMES[id],
            switch(id) {
                case 0 -> "Кинематографичные полосы экрана";
                case 1 -> "Цветные шкалы прочности, отдельно или в Armor HUD";
                case 2 -> "Здоровье выбранной цели";
                case 3 -> "Расстояние до выбранной цели";
                case 4 -> "Обратный отсчёт ближайшего TNT";
                case 5 -> "Метка рядом с летящей стрелой";
                case 6 -> "Эффект успешного попадания";
                default -> "Мягкая виньетка при попадании";
            },VisionHotkeys.feature(id),
            ()->VisionFeaturePack.enabled(id),()->VisionFeaturePack.toggle(id),null));
    }

    private static void world(List<Module> m,int category,int id) {
        m.add(new Module(category,VisionWorldEffects.NAMES[id],
            switch(id) {
                case 0 -> "Контур выбранного противника";
                case 1 -> "Плавный след с цветовым переходом";
                case 2 -> "Расходящиеся кольца при приземлении";
                default -> "Декоративная шляпа для вида от третьего лица";
            },VisionHotkeys.world(id),
            ()->VisionWorldEffects.enabled(id),()->VisionWorldEffects.toggle(id),
            id==1 ? ()->net.minecraft.client.Minecraft.getInstance().setScreen(new VisionTrailSettingsScreen()) : null));
    }

    private static void extended(List<Module> m,int category,int id) {
        m.add(new Module(category,VisionExtendedFeatures.NAMES[id],
            switch(id) {
                case 0 -> "Подсветка выбранных блоков";
                case 1 -> "Уведомление о поражении цели";
                case 2 -> "Тёплые и холодные оттенки мира";
                case 3 -> "Строки песен в мире · размер и цвет текста";
                case 4 -> "Плавное следование за камерой и прыжками";
                case 5 -> "Список друзей и игроков рядом · до 48 блоков";
                case 6 -> "Звуковой отклик на попадание";
                default -> "Настройка погодных частиц";
            },VisionHotkeys.extended(id),
            ()->VisionExtendedFeatures.enabled(id),
            ()->VisionExtendedFeatures.toggle(id),
            id==3 ? ()->net.minecraft.client.Minecraft.getInstance().setScreen(new VisionLyricsScreen()) :
            id==2 ? ()->net.minecraft.client.Minecraft.getInstance().setScreen(new VisionGradientScreen(null)) :
                id==4 ? ()->net.minecraft.client.Minecraft.getInstance().setScreen(new OreColorPickerScreen("Питомец",VisionExtendedFeatures::petColor,VisionExtendedFeatures::setPetColor,null)) :
                id==5 ? ()->net.minecraft.client.Minecraft.getInstance().setScreen(new VisionFriendZoneScreen()) : null));
    }

    private static void motion(List<Module> m,int category,int id) {
        m.add(new Module(category,VisionMotionEffects.NAMES[id],
            switch(id) {
                case 0 -> "Новая плавная анимация взмаха";
                case 1 -> "Предметы ложатся на землю и замирают";
                case 2 -> "Световой след при реальном рывке копьём";
                case 3 -> "Импульс в точке попадания копьём · включая разгон";
                default -> "Лёгкие штрихи при движении камеры";
            },VisionHotkeys.motion(id),
            ()->VisionMotionEffects.selected(id),
            ()->VisionMotionEffects.toggle(id),id==2||id==3?
                ()->net.minecraft.client.Minecraft.getInstance().setScreen(new VisionSpearSettingsScreen()):null));
    }

    private static void tools(List<Module> m,int category,int id) {
        m.add(new Module(category,VisionTools2.NAMES[id],
            switch(id) {
                case 0 -> "Повторное использование предметов";
                case 1 -> "JSON-модель на теле · пример: рюкзак";
                default -> "Цвет попаданий и контура цели";
            },VisionHotkeys.tools(id),
            ()->VisionTools2.selected(id),()->VisionTools2.toggle(id),
            id==2 ? ()->net.minecraft.client.Minecraft.getInstance().setScreen(OreColorPickerScreen.hitColor(null)) : null));
    }

    private static void openOres() {
        var screen = net.minecraft.client.Minecraft.getInstance().screen;
        if (screen instanceof VisionDashboardScreen dashboard) dashboard.modal = 1;
    }

    // Resolve new hotkeys through the same action as clicking the card.
    static void triggerModule(int id) {
        for (Module module : CATALOG) if (module.binding == id) { module.toggle.run(); return; }
    }

    static String actionName(int id) {
        for (Module module : CATALOG) if (module.binding == id) return module.title;
        if (id >= VisionHotkeys.ore(0) && id < VisionHotkeys.particle(0)) return "Руды · "+ORE_NAMES[id-VisionHotkeys.ore(0)];
        if (id == VisionHotkeys.totemAnimationSize()) return "Размер тотема";
        if (id == VisionHotkeys.boostCap()) return "Лимит чанков";
        return switch (id) {
            case 33 -> "Частицы блоков";
            case 34 -> "Частицы бега";
            case 35 -> "Частицы портала";
            case 36 -> "Все частицы";
            case 37 -> "Max FPS";
            case 38 -> "Баланс";
            case 39 -> "Качество";
            case 40 -> "Радиус руд";
            case 41 -> "Проверок за тик";
            case 42 -> "Секций за тик";
            case 43 -> "Целевой FPS";
            case 44 -> "Порог игроков";
            case 48 -> "Сила приближения";
            case 49 -> "Цвет обводки";
            case 50 -> "Цвет прицела";
            default -> "Другое действие";
        };
    }

    @Override protected void init() {
        String previousQuery=search==null?"":search.getValue();
        layout=DashboardLayout.of(width,height);
        w=layout.width();h=layout.height();sidebar=layout.sidebar();
        left=(width-w)/2;top=(height-h)/2;
        contentX=left+layout.contentLeft();contentW=layout.contentWidth();
        navigationY=Float.NaN;
        columns=layout.columns();rows=layout.rows();cardsPerPage=layout.cards();
        search=new EditBox(font,left+layout.searchLeft()+26,top+layout.searchTop()+(layout.searchHeight()-8)/2,layout.searchWidth()-50,14,Component.literal("Поиск"));
        search.setBordered(false);
        search.setMaxLength(48);search.setHint(Component.empty());
        search.setTextColor(WHITE);
        search.setValue(previousQuery);
        search.setResponder(value->{page=0;cachedQuery=null;});
        addRenderableWidget(search);
        if(details!=null)openDetails(details);
        page=Math.min(page,maxPage(filtered()));
        VisionMenuSession.entered(this);
    }
    private int accent(){return VisionMenuTheme.CYAN;}
    private static boolean inside(double mx,double my,int x,int y,int w,int h){return mx>=x&&my>=y&&mx<x+w&&my<y+h;}
    private static void round(GuiGraphics g,int x,int y,int w,int h,int r,int color){VisionGuiTheme.round(g,x,y,w,h,r,color);}
    private void textFit(GuiGraphics g,String text,int x,int y,int max,int color){
        VisionFonts.fit(g,font,text,x,y,max,color);
    }
    private void button(GuiGraphics g,int x,int y,int w,int h,String text,boolean selected,int mx,int my){
        motion.button(g,x,y,w,h,selected,inside(mx,my,x,y,w,h));
        textFit(g,text,x+9,y+(h-8)/2,w-18,selected?WHITE:MUTED);
    }
    private List<Module> filtered(){
        String query=search.getValue().trim().toLowerCase(Locale.ROOT);
        if(cachedCategory==category&&query.equals(cachedQuery))return cachedModules;
        cachedModules=CATALOG.stream().filter(m->query.isEmpty()?m.category==category:
            (m.title+" "+m.info).toLowerCase(Locale.ROOT).contains(query)||
                (m.title.equals(NO_INTERACT)&&"nointeract no intract но интеракт".contains(query))||
                (m.title.equals(TAPE_MOUSE)&&"tap mouse tapemouse autoclicker auto clicker автоклик авто клик тейп маус".contains(query))||
                (m.title.equals(VisionExtendedFeatures.FRIEND_ZONE)&&"social radar френд зона".contains(query))).toList();
        cachedCategory=category;cachedQuery=query;return cachedModules;
    }
    private int cardX(int i){return left+layout.cardLeft(i);}
    private int cardY(int i){return top+layout.cardTop(i);}
    private int cardWidth(){return layout.cardWidth();}
    private int maxPage(List<Module> m){return Math.max(0,(m.size()-1)/cardsPerPage);}

    @Override protected void renderMenu(GuiGraphics g,int mx,int my,float delta){
        long now=System.nanoTime();
        float approach=motion.begin(now);
        search.visible=details==null && modal==0;
        search.active=search.visible;
        if (!search.visible) {
            hoverLabel="";
            if (modal!=0) {
                VisionGuiTheme.frame(g,left,top,w,h);
                renderModal(g,mx,my);
                VisionGuiTheme.branding(g,font,left,top,w,h);
            } else detailPanel.draw(g,font,mx,my);
            return;
        }
        VisionGuiTheme.frame(g,left,top,w,h);
        int banner=layout.banner();
        round(g,left+1,top+banner,sidebar-1,h-banner-1,10,VisionGuiTheme.RAIL);
        g.fill(left+1,top+banner,left+sidebar,top+banner+12,VisionGuiTheme.RAIL);
        g.fill(left+sidebar,top+banner,left+sidebar+1,top+h-12,VisionGuiTheme.BORDER);
        VisionGuiTheme.skyline(g,left,top,w,banner);
        int logo=layout.dense() || !layout.showWordmark()?21:34;
        VisionGuiTheme.mark(g,left+15,top+(banner-logo)/2,logo);
        if(layout.showWordmark()){
            g.pose().pushMatrix();
            g.pose().translate(left+logo+21,top+banner/2-(layout.dense()?6:15));
            float zoom=layout.dense()?1.2f:1.75f;
            g.pose().scale(zoom,zoom);
            VisionFonts.heading(g,font,"VISION",0,0,70,WHITE);
            g.pose().popMatrix();
            if(!layout.dense())VisionFonts.draw(g,font,"2.0   /   OPEN BETA",left+logo+22,top+banner/2+8,0xFFDEDAFF);
        }
        String tooltip=renderNavigation(g,mx,my,approach);
        drawScale(g,mx,my);
        if(overScale(mx,my))tooltip="Масштаб меню · Ctrl + колесо · Нажми на % для сброса";
        int sx=left+layout.searchLeft(),sw=layout.searchWidth(),sy=top+layout.searchTop(),sh=layout.searchHeight();
        float focus=motion.light(sx,sy,search.isFocused()||inside(mx,my,sx,sy,sw,sh));
        round(g,sx-1,sy-1,sw+2,sh+2,9,VisionGuiTheme.tint(0xFF4A4766,focus*.82f));
        round(g,sx,sy,sw,sh,8,0xFF18182B);
        VisionGuiTheme.icon(g,VisionGuiTheme.SEARCH,sx+8,sy+(sh-13)/2,13,search.isFocused()?accent():MUTED);
        if(search.getValue().isEmpty()&&!search.isFocused()){
            VisionFonts.fit(g,font,"Поиск модулей",search.getX(),search.getY(),sw-(sw>=155?80:34),MUTED);
            if(sw>=155){
                round(g,sx+sw-48,sy+(sh-16)/2,41,16,4,0xFF303046);
                VisionFonts.centered(g,font,"Ctrl F",sx+sw-28,sy+(sh-8)/2,MUTED);
            }
        }
        if(!search.getValue().isBlank())motion.close(g,sx+sw-21,sy+(sh-18)/2,18,mx,my);
        motion.close(g,left+layout.closeLeft(),top+layout.closeTop(),layout.closeSize(),mx,my);
        List<Module> modules=filtered();page=Math.min(page,maxPage(modules));
        String title=search.getValue().isBlank()?TABS[category]:"Результаты поиска";
        int ty=top+layout.titleTop();
        int active=0;
        for(Module m:modules)if(m.enabled.getAsBoolean())active++;
        String count=(layout.dense()?"":"Включено  ")+active+" / "+modules.size();
        int countWidth=VisionFonts.width(font,count)+21;
        round(g,contentX+contentW-countWidth,ty-3,countWidth,17,8,VisionGuiTheme.tint(VisionGuiTheme.CARD,.09f));
        round(g,contentX+contentW-countWidth+6,ty+3,5,5,2,accent());
        VisionFonts.draw(g,font,count,contentX+contentW-countWidth+15,ty+1,WHITE);
        float scale=layout.dense()?1:1.36f;
        g.pose().pushMatrix();g.pose().translate(contentX,ty);g.pose().scale(scale,scale);
        VisionFonts.heading(g,font,title,0,0,(int)((contentW-countWidth-10)/scale),WHITE);
        g.pose().popMatrix();
        int descX=contentX+(int)(VisionFonts.headingWidth(font,title)*scale)+15;
        if(!layout.dense() && descX+VisionFonts.width(font,CAPTIONS[category])+10<contentX+contentW-countWidth && search.getValue().isBlank())
            VisionFonts.draw(g,font,CAPTIONS[category],descX,ty+3,MUTED);
        for(int i=0;i<cardsPerPage&&page*cardsPerPage+i<modules.size();i++){
            Module m=modules.get(page*cardsPerPage+i);String cardTooltip=renderCard(g,m,i,mx,my,approach);
            if(cardTooltip!=null)tooltip=cardTooltip;
        }
        if(modules.isEmpty()){
            int center=contentX+contentW/2;
            VisionGuiTheme.icon(g,VisionGuiTheme.SEARCH,center-12,top+layout.gridTop()+12,24,VisionGuiTheme.FAINT);
            String empty="Ничего не найдено";
            VisionFonts.draw(g,font,empty,center-VisionFonts.width(font,empty)/2,top+layout.gridTop()+51,WHITE);
            textFit(g,"Попробуй другое название",contentX+12,top+layout.gridTop()+68,contentW-24,MUTED);
        }
        String footerTooltip=renderFooter(g,mx,my,modules);if(footerTooltip!=null)tooltip=footerTooltip;
        VisionGuiTheme.branding(g,font,left,top,w,h);
        super.renderMenu(g,mx,my,delta);
        if(tooltip==null){hoverLabel="";hoverStarted=now;}
        else{
            if(!tooltip.equals(hoverLabel)){hoverLabel=tooltip;hoverStarted=now;}
            if(now-hoverStarted>350_000_000L)VisionGuiTheme.tooltip(g,font,tooltip,mx,my,width,height);
        }
    }
    private boolean overScale(double mx,double my){
        return inside(mx,my,left+layout.scaleLeft(),top+layout.searchTop(),layout.scaleWidth(),layout.searchHeight());
    }
    private int scalePart(double mx){
        double x=mx-left-layout.scaleLeft();
        return x<layout.scaleButton() ? -1 : x>=layout.scaleWidth()-layout.scaleButton() ? 1 : 0;
    }
    private void drawScale(GuiGraphics g,int mx,int my){
        int x=left+layout.scaleLeft(),y=top+layout.searchTop(),w=layout.scaleWidth(),h=layout.searchHeight();
        int bw=layout.scaleButton(),cy=y+h/2,percent=VisionAppearance.menuScale.percent();
        boolean over=overScale(mx,my);
        round(g,x-1,y-1,w+2,h+2,9,VisionGuiTheme.tint(0xFF4A4766,motion.light(x,y,over)*.82f));
        round(g,x,y,w,h,8,0xFF18182B);
        for(int direction=-1;direction<=1;direction++){
            int bx=direction<0?x:direction>0?x+w-bw:x+bw;
            int width=direction==0?w-bw*2:bw,cx=bx+width/2;
            boolean enabled=direction<0 ? percent>MenuScale.MIN : percent<MenuScale.MAX;
            boolean hover=enabled && over && scalePart(mx)==direction;
            float light=motion.light(bx+2,y+2,hover);
            if(light>.005f)round(g,bx+2,y+2,width-4,h-4,6,VisionGuiTheme.tint(0xFF18182B,.28f*light));
            if(direction==0){
                VisionFonts.centered(g,font,percent+"%",cx,cy-4,enabled?accent():WHITE);
            }else{
                int ink=enabled?WHITE:VisionGuiTheme.FAINT;
                round(g,cx-5,cy-1,10,2,1,ink);
                if(direction>0)round(g,cx-1,cy-5,2,10,1,ink);
            }
        }
    }
    private String renderNavigation(GuiGraphics g,int mx,int my,float approach){
        boolean rail=layout.iconRail();
        if(!rail)VisionFonts.draw(g,font,"КАТЕГОРИИ",left+16,top+layout.titleTop()+1,VisionGuiTheme.FAINT);
        else VisionGuiTheme.glyph(g,7,left+18,top+layout.titleTop()-1,12,VisionGuiTheme.FAINT);
        int target=top+layout.tabTop(category);if(!Float.isFinite(navigationY))navigationY=target;
        navigationY+=(target-navigationY)*approach;
        if(search.getValue().isBlank()){
            g.pose().pushMatrix();g.pose().translate(0,navigationY);
            round(g,left+9,0,sidebar-18,layout.tabHeight(),6,VisionGuiTheme.tint(VisionGuiTheme.CARD,.26f));
            round(g,left+9,3,3,layout.tabHeight()-6,1,accent());
            g.pose().popMatrix();
        }
        String tooltip=null;
        for(int i=0;i<TABS.length;i++){
            int y=top+layout.tabTop(i);boolean selected=category==i&&search.getValue().isBlank(),hover=inside(mx,my,left+9,y,sidebar-18,layout.tabHeight());
            float light=motion.light(left+9,y,hover&&!selected);
            if(!selected && light>.005f)round(g,left+9,y,sidebar-18,layout.tabHeight(),5,VisionGeometry.blendRgb(VisionGuiTheme.RAIL,VisionGuiTheme.HOVER,light));
            int size=layout.dense()?11:14,ix=rail?left+(sidebar-size)/2:left+17;
            VisionGuiTheme.icon(g,i,ix,y+(layout.tabHeight()-size)/2,size,selected?accent():hover?WHITE:MUTED);
            String label=i==PERFORMANCE?"Оптимизация":TABS[i];
            if(!rail)textFit(g,label,left+38,y+(layout.tabHeight()-8)/2,sidebar-49,selected?WHITE:MUTED);
            if(hover&&(rail||i==PERFORMANCE))tooltip=TABS[i];
        }
        int myy=top+layout.masterTop(),mh=layout.masterHeight();boolean over=inside(mx,my,left+9,myy,sidebar-18,mh);
        motion.button(g,left+9,myy,sidebar-18,mh,VisionModClient.enabled,over);
        VisionGuiTheme.icon(g,VisionGuiTheme.POWER,rail?left+(sidebar-11)/2:left+17,myy+(mh-11)/2,11,VisionModClient.enabled?0xFF84DEC1:VisionGuiTheme.FAINT);
        if(!rail)textFit(g,VisionModClient.enabled?"Включено":"Выключено",left+36,myy+(mh-8)/2,sidebar-48,VisionModClient.enabled?WHITE:MUTED);
        if(over)tooltip=VisionModClient.enabled?"Выключить Vision":"Включить Vision";
        return tooltip;
    }
    private int detailsSize(){return layout.dense()?14:18;}
    private int detailsX(int i){return cardX(i)+cardWidth()-detailsSize()-8;}
    private int detailsY(int i){
        int space=layout.cardHeight()-detailsSize();
        return cardY(i)+(layout.singleLine()?space/2:space-6);
    }
    private static int symbol(Module m) {
        return switch(m.title) {
            case "FullBright" -> 0;
            case "Ore Highlight" -> 1;
            case "Clear Water" -> 2;
            case "Clear Lava","Low Fire" -> 3;
            case "Player Hearts","Air Hearts" -> 4;
            case "Particles","Snowflakes" -> 5;
            case "Скрыть ники и бирки" -> 16;
            case "Custom Sound","World Lyrics","Arrow Hit Sound" -> 13;
            case "Armor HUD","Small Shield" -> 14;
            case "Real FPS Boost","CPS Counter",TAPE_MOUSE -> 15;
            case "Zoom", CAMERA_BLUR -> 18;
            case "Crosshair Editor", HITBOXES -> 8;
            case NO_INTERACT -> 9;
            case "Shulker Grid","Shulker Summary","Shulker Tooltip" -> 9;
            case "World Color","Hit Color" -> 20;
            default -> 6+m.category;
        };
    }
    private static final int[] INKS={0xFFFFCF78,0xFF72E1D2,0xFF81BAFF,0xFFFF926C,0xFFFF85AD,0xFFC09BFF};
    private String renderCard(GuiGraphics g,Module m,int i,int mx,int my,float approach){
        int x=cardX(i),y=cardY(i),cw=cardWidth(),ch=layout.cardHeight();
        boolean on=m.enabled.getAsBoolean(),hover=inside(mx,my,x,y,cw,ch);
        float target=on?1:0,position=switchPositions.getOrDefault(m,target);
        position+=(target-position)*approach;switchPositions.put(m,position);
        float light=hoverPositions.getOrDefault(m,0f);
        light+=((hover?1:0)-light)*approach;hoverPositions.put(m,light);
        int glyph=symbol(m),ink=glyph<6?INKS[glyph]:accent();
        int edge=VisionGuiTheme.tint(VisionGuiTheme.BORDER,.28f*position+.54f*light);
        int face=VisionGuiTheme.tint(VisionGuiTheme.CARD,.035f*position+.075f*light);
        round(g,x-1,y-1,cw+2,ch+2,9,edge);
        round(g,x,y,cw,ch,8,face);
        boolean single=layout.singleLine();
        int pad=8,badge=single?16:18;
        int iconY=y+(single?(ch-badge)/2:7);
        round(g,x+pad,iconY,badge,badge,5,VisionGeometry.blendRgb(face,ink,.13f+.07f*light));
        VisionGuiTheme.glyph(g,glyph,x+pad+2,iconY+2,badge-4,ink);
        int dx=detailsX(i),dy=detailsY(i),ds=detailsSize();
        boolean gear=inside(mx,my,dx,dy,ds,ds);
        int sx=(single?dx-7:x+cw-pad)-24,sy=iconY+(badge-13)/2;
        round(g,sx,sy,24,13,6,VisionGeometry.blendRgb(0xFF42455E,accent(),position));
        g.pose().pushMatrix();g.pose().translate(11*position,0);
        round(g,sx+2,sy+2,9,9,4,VisionGeometry.blendRgb(0xFFADB4CC,0xFFFFFFFF,position));
        g.pose().popMatrix();
        int tx=x+pad+badge+6,ty=iconY+(badge-10)/2,available=sx-tx-4;
        float scale=Math.clamp((float)available/Math.max(1,VisionFonts.headingWidth(font,m.title)),.82f,1f);
        g.pose().pushMatrix();g.pose().translate(tx,ty);g.pose().scale(scale,scale);
        if(VisionFonts.headingWidth(font,m.title)*scale<=available)
            VisionFonts.heading(g,font,m.title,0,0,(int)(available/scale)+1,WHITE);
        else textFit(g,m.title,0,0,(int)(available/scale),WHITE);
        g.pose().popMatrix();
        if(!single)textFit(g,m.info,x+pad,dy+(ds-8)/2,dx-x-pad-4,MUTED);
        float detail=motion.light(dx,dy,gear);
        round(g,dx,dy,ds,ds,5,VisionGuiTheme.tint(face,.075f+.22f*detail));
        VisionGuiTheme.glyph(g,17,dx+2,dy+2,ds-4,gear?WHITE:MUTED);
        if(gear)return "Параметры · ПКМ по карточке";
        if(!hover)return null;
        String key=VisionHotkeys.code(m.binding)==0?"СКМ — назначить клавишу":
            (VisionHotkeys.isHold(m.binding)?"Удерживать ":"Клавиша · ")+VisionHotkeys.label(m.binding);
        return single ? m.title+" · "+m.info+" · "+key : key+" · ПКМ — настройки";
    }
    private String renderFooter(GuiGraphics g,int mx,int my,List<Module> modules){
        int y=top+layout.navigationTop(),fh=layout.footerHeight();
        for(int n=0;n<2;n++){
            motion.arrow(g,contentX+n*32,y,26,fh,n==1,n==0?page>0:page<maxPage(modules),mx,my);
        }
        VisionFonts.draw(g,font,(page+1)+" / "+(maxPage(modules)+1),contentX+73,y+(fh-8)/2,VisionGuiTheme.FAINT);
        int sx=left+layout.settingsLeft(),tx=left+layout.themeLeft();
        int rx=left+layout.packsLeft();
        boolean packs=inside(mx,my,rx,y,layout.packsWidth(),fh);
        motion.button(g,rx,y,layout.packsWidth(),fh,false,packs);
        if(!layout.compactFooter())VisionGuiTheme.glyph(g,9,rx+7,y+(fh-12)/2,12,accent());
        VisionFonts.centered(g,font,layout.compactFooter()?"РП":"Ресурспаки",
            rx+layout.packsWidth()/2+(layout.compactFooter()?0:8),y+(fh-8)/2,packs?WHITE:MUTED);
        boolean settings=inside(mx,my,sx,y,layout.settingsWidth(),fh),theme=inside(mx,my,tx,y,layout.themeWidth(),fh);
        motion.button(g,sx,y,layout.settingsWidth(),fh,false,settings);motion.button(g,tx,y,layout.themeWidth(),fh,false,theme);
        VisionGuiTheme.icon(g,VisionGuiTheme.SETTINGS,sx+8,y+(fh-10)/2,10,MUTED);
        VisionGuiTheme.icon(g,VisionGuiTheme.PALETTE,tx+8,y+(fh-10)/2,10,accent());
        if(!layout.compactFooter()){
            textFit(g,"Параметры",sx+25,y+(fh-8)/2,layout.settingsWidth()-31,MUTED);
            textFit(g,"Тема",tx+25,y+(fh-8)/2,layout.themeWidth()-31,MUTED);
        }
        return packs?"Ресурспаки · PvP, оружие и блоки":settings?"Настройки модулей":theme?"Внешний вид и цветовая тема":null;
    }
    private void overlay(GuiGraphics g,String title,int mx,int my){
        round(g,left,top,w,h,10,VisionGuiTheme.BACK);
        VisionGuiTheme.skyline(g,left,top,w,45);
        VisionFonts.heading(g,font,title,left+24,top+25,w-66,WHITE);
        motion.close(g,left+w-43,top+8,30,mx,my);
        g.fill(left+24,top+44,left+w-24,top+45,VisionGuiTheme.BORDER);
    }
    private int oreRowStep(){return Math.min(28,(h-83)/5);}
    private int oreRadiusTop(){return top+56+5*oreRowStep()-2;}
    private void renderModal(GuiGraphics g,int mx,int my){
        overlay(g,modal==1?"Руды · ПКМ для цвета":"Настройки",mx,my);
        int gap=10,cw=(w-58)/2;
        if(modal==1){
            for(int i=0;i<ORE_NAMES.length;i++){
                int x=left+24+(i%2)*(cw+gap),y=top+56+(i/2)*oreRowStep();
                button(g,x,y,cw,oreRowStep()-4,ORE_NAMES[i],OreSelection.enabled(i),mx,my);
                g.fill(x+cw-16,y+8,x+cw-8,y+16,OreColors.getColor(i));
            }
            button(g,left+24,oreRadiusTop(),w-48,20,"Радиус · "+VisionPerformance.oreRadius+" бл.",false,mx,my);
        }else{
            for(int i=0;i<ADVANCED_TOOLS.length;i++)button(g,left+24+(i%2)*(cw+gap),top+56+(i/2)*34,cw,28,ADVANCED_TOOLS[i],false,mx,my);
            if(h>238){
                button(g,left+24,top+168,w-48,24,"Вернуть позиции HUD",false,mx,my);
                textFit(g,"Открой чат: ЛКМ — двигать, ПКМ — сбросить.",left+24,top+201,w-48,MUTED);
            }
        }
    }
    private void openAdvancedTool(int i){
        switch(i){case 0->modal=1;case 1->minecraft.setScreen(new ParticleSettingsScreen());
            case 2->minecraft.setScreen(new VisionCrosshairEditorScreen());case 3->minecraft.setScreen(new PerformanceScreen());
            case 4->minecraft.setScreen(new ConfigsScreen());default->{}}
    }
    private void openDetails(Module module) {
        details=module;
        search.setFocused(false);
        int glyph=symbol(module);
        detailPanel=new VisionModulePanel(module,TABS[module.category],glyph,glyph<6?INKS[glyph]:accent(),width,height);
    }
    ModuleLayout detailLayout() { return detailPanel.layout; }
    void bind(int id,String name) {
        search.setFocused(false);
        minecraft.setScreen(new VisionBindScreen(this,id,name));
    }
    void closeDetails() {
        if (modal!=0) {modal=0;return;}
        details=null;
        detailPanel=null;
    }

    @Override protected boolean menuClicked(MouseButtonEvent e,boolean doubled){
        double mx=e.x(),my=e.y();int b=e.button();
        if (modal!=0) {
            if(b==0&&inside(mx,my,left+w-43,top+8,30,30)){closeDetails();return true;}
            int cw=(w-58)/2;
            for(int i=0;i<(modal==1?10:ADVANCED_TOOLS.length);i++){
                int x=left+24+(i%2)*(cw+10),y=top+56+(i/2)*(modal==1?oreRowStep():34);
                if(!inside(mx,my,x,y,cw,modal==1?oreRowStep()-4:28))continue;
                if(modal==1){
                    if(b==0)OreSelection.toggle(i);
                    if(b==1)minecraft.setScreen(new OreColorPickerScreen(i));
                    if(b==2)bind(VisionHotkeys.ore(i),ORE_NAMES[i]);
                }
                else if(b==0)openAdvancedTool(i);
                return true;
            }
            if(modal==1&&b==0&&inside(mx,my,left+24,oreRadiusTop(),w-48,20))VisionHotkeys.cyclePerformanceValue(0);
            if(modal==2&&h>238&&b==0&&inside(mx,my,left+24,top+168,w-48,24))VisionHudLayout.reset();
            return true;
        }
        if (details!=null) {detailPanel.click(this,mx,my,b);return true;}
        if(b==0 && overScale(mx,my)){
            VisionAppearance.changeMenuScale(scalePart(mx));
            return true;
        }
        if (b==0 && inside(mx,my,left+layout.closeLeft(),top+layout.closeTop(),layout.closeSize(),layout.closeSize())) {
            onClose();
            return true;
        }
        if(b==0&&inside(mx,my,left+layout.searchLeft(),top+layout.searchTop(),layout.searchWidth(),layout.searchHeight())){
            if(mx>=left+layout.searchLeft()+layout.searchWidth()-24&&!search.getValue().isBlank()){search.setValue("");setFocused(search);search.setFocused(true);return true;}
            if(inside(mx,my,search.getX(),search.getY(),search.getWidth(),search.getHeight()))return super.menuClicked(e,doubled);
            setFocused(search);search.setFocused(true);return true;
        }
        if(b==0){
            for(int i=0;i<TABS.length;i++)if(inside(mx,my,left+9,top+layout.tabTop(i),sidebar-18,layout.tabHeight())){
                category=i;page=0;search.setValue("");search.setFocused(false);return true;
            }
            if(inside(mx,my,left+9,top+layout.masterTop(),sidebar-18,layout.masterHeight())){VisionModClient.enabled=!VisionModClient.enabled;return true;}
            if(inside(mx,my,left+layout.packsLeft(),top+layout.navigationTop(),layout.packsWidth(),layout.footerHeight())){
                minecraft.setScreen(new VisionPacksScreen());return true;
            }
            if(inside(mx,my,left+layout.settingsLeft(),top+layout.navigationTop(),layout.settingsWidth(),layout.footerHeight())){modal=2;search.setFocused(false);return true;}
            if(inside(mx,my,left+layout.themeLeft(),top+layout.navigationTop(),layout.themeWidth(),layout.footerHeight())){minecraft.setScreen(new VisionAppearanceScreen());return true;}
        }
        List<Module> modules=filtered();
        if(b==0){
            if(page>0&&inside(mx,my,contentX,top+layout.navigationTop(),26,layout.footerHeight())){page--;return true;}
            if(page<maxPage(modules)&&inside(mx,my,contentX+32,top+layout.navigationTop(),26,layout.footerHeight())){page++;return true;}
        }
        for(int i=0;i<cardsPerPage&&page*cardsPerPage+i<modules.size();i++)if(inside(mx,my,cardX(i),cardY(i),cardWidth(),layout.cardHeight())){
            Module m=modules.get(page*cardsPerPage+i);
            search.setFocused(false);
            if(b==0){if(inside(mx,my,detailsX(i),detailsY(i),detailsSize(),detailsSize()))openDetails(m);else m.toggle.run();}
            else if(b==1)openDetails(m);
            else if(b==2)bind(m.binding,m.title);
            return true;
        }
        return super.menuClicked(e,doubled);
    }
    @Override protected boolean menuScrolled(double mx,double my,double horizontal,double vertical){
        if(vertical!=0 && modal==0 && details==null && (overScale(mx,my) || minecraft.hasControlDown())){
            VisionAppearance.changeMenuScale(vertical>0?1:-1);
            return true;
        }
        if(vertical!=0 && modal==0 && details==null &&
            inside(mx,my,contentX,top+layout.gridTop(),contentW,h-layout.gridTop())){
            page=Math.clamp(page+(vertical<0?1:-1),0,maxPage(filtered()));
            return true;
        }
        return super.menuScrolled(mx,my,horizontal,vertical);
    }
    @Override public boolean keyPressed(KeyEvent e){
        if(VisionMenuSession.closeFromKey(this,e))return true;
        if(e.key()==GLFW.GLFW_KEY_ESCAPE&&(details!=null||modal!=0)){closeDetails();return true;}
        if(details!=null||modal!=0)return true;
        if(e.hasControlDown()){
            switch(e.key()){
                case GLFW.GLFW_KEY_MINUS, GLFW.GLFW_KEY_KP_SUBTRACT -> {VisionAppearance.changeMenuScale(-1);return true;}
                case GLFW.GLFW_KEY_EQUAL, GLFW.GLFW_KEY_KP_ADD -> {VisionAppearance.changeMenuScale(1);return true;}
                case GLFW.GLFW_KEY_0, GLFW.GLFW_KEY_KP_0 -> {VisionAppearance.changeMenuScale(0);return true;}
            }
        }
        if(e.hasControlDown() && e.key()==GLFW.GLFW_KEY_F){
            setFocused(search);
            search.setFocused(true);
            search.setCursorPosition(search.getValue().length());
            search.setHighlightPos(0);
            return true;
        }
        return super.keyPressed(e);
    }
    @Override public boolean isPauseScreen(){return false;}
}
