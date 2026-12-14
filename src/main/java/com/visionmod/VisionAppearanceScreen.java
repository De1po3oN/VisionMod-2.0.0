package com.visionmod;

public final class VisionAppearanceScreen extends VisionOptionsScreen {
    public VisionAppearanceScreen(){super("ВНЕШНИЙ ВИД");}
    @Override protected void options(){
        option("Цветовая тема",()->"Выбрать цвета",()->minecraft.setScreen(new VisionGradientScreen(this)));
        option("Детализация эффектов",VisionAppearance::quality,VisionAppearance::cycleDetail);
        option("Непрозрачность HUD",()->Math.round(VisionAppearance.opacity*100f/255)+"%",VisionAppearance::cycleOpacity);
        option("Плавные анимации",()->VisionAppearance.animations?"ВКЛ":"ВЫКЛ",VisionAppearance::toggleAnimations);
        option("Плавный хотбар",()->VisionAppearance.smoothHotbar?"ВКЛ":"ВЫКЛ",()->{VisionAppearance.smoothHotbar=!VisionAppearance.smoothHotbar;VisionAppearance.save();});
        option("Метка VisionMod у ника",VisionPresenceClient::status,()->{VisionAppearance.playerBadge=!VisionAppearance.playerBadge;VisionAppearance.save();});
        option("Яркость FullBright",()->Integer.toString(VisionAppearance.brightness),VisionAppearance::cycleBrightness);
        option("Положение рук",()->"X / Y / Z",()->minecraft.setScreen(new VisionHandPositionScreen(this)));
        option("Масштаб предметов в руке",()->Math.round(VisionAppearance.handScale*100)+"%",VisionAppearance::cycleHandScale);
        option("Позиции HUD",()->"Сбросить размер и позицию",VisionHudLayout::reset);
    }
}
