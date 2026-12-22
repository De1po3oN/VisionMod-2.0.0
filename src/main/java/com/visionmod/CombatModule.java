package com.visionmod;

import java.util.Properties;

/** Append only. The order here is also the order of the new keybinding slots. */
public enum CombatModule {
    DAMAGE("Floating Damage","Потерянные HP и поглощение над целью после твоего удара"),
    COMBO("Combo Counter","Серия попаданий по одной цели до ответного удара"),
    SHIELD("Shield Status","Время до восстановления твоего щита"),
    EFFECTS("Status Effect Timer","Оставшееся время эффектов зелий"),
    TOTEMS("Totem Counter","Срабатывания тотемов у тебя и у других игроков"),
    MACE("Mace Helper","Высота падения и готовность удара булавой"),
    KEYS("Keystrokes","Клавиши движения, прыжок и клики ЛКМ и ПКМ"),
    FPS("FPS & Ping","Частота кадров и задержка до сервера"),
    RECAP("Death Recap","Кто убил, сколько HP осталось и сколько урона ты нанёс"),
    DEATH("Death Coordinates","Сохранять точку смерти с временем и координатами"),
    NAMETAGS("Advanced NameTags","Над ником видны HP, расстояние, тотемы и прочность брони"),
    ANIMATIONS("Better Animations","Плавные движения рук с оружием, едой и луком"),
    TOTEM_WARNING("Totem Warning","После срабатывания показывает запас и подсвечивает тотем"),
    ARMOR_WARNING("Armor Warning","Изношенная вещь подрагивает и показывает прочность"),
    DIRECTION("Damage Direction","Указатель вокруг прицела со стороны удара");

    final String title,info;
    private boolean enabled;
    CombatModule(String title,String info){this.title=title;this.info=info;}
    String key(){return "combat."+name();}
    public boolean active(){return VisionModClient.enabled && enabled;}
    public boolean enabled(){return enabled;}
    public void set(boolean value){enabled=value;}
    void toggle(){set(!enabled);VisionAdvanced.save();}

    enum Setting {
        ARMOR("armorThreshold",15,10,15,25),
        COMBO("comboSeconds",3,2,3,5),
        NUMBERS("damageScale",125,100,125,150),
        DIRECTION("directionSeconds",2,1,2,3),
        TAG_ARMOR("tagArmorScale",100,50,75,100,125,150);

        final String key;
        final int[] options;
        int value;
        Setting(String key,int defaultValue,int... options){
            this.key="combat."+key;this.options=options;value=defaultValue;
        }
        int index(){
            for(int i=0;i<options.length;i++)if(value==options[i])return i;
            return 0;
        }
        void select(int i){value=options[i];VisionAdvanced.save();}
    }
    public static int armorThreshold(){return Setting.ARMOR.value;}
    static void read(Properties p){
        for(var m:values())m.set(Boolean.parseBoolean(p.getProperty(m.key())));
        for(var s:Setting.values())for(int n:s.options)
            if(Integer.toString(n).equals(p.getProperty(s.key)))s.value=n;
    }
    static void write(Properties p){
        for(var m:values())p.setProperty(m.key(),Boolean.toString(m.enabled()));
        for(var s:Setting.values())p.setProperty(s.key,Integer.toString(s.value));
    }
}
