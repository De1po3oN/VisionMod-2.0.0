package com.visionmod;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import java.util.Properties;
import static com.visionmod.GuiTestInput.*;
import static com.visionmod.CombatModule.*;

final class VisionCombatOptionsGameTest {
    static void run(ClientGameTestContext c) throws Exception {
        Properties before = new Properties();
        int[] bindings = c.computeOnClient(mc -> {
            CombatModule.write(before);
            return VisionHotkeys.snapshot();
        });
        try {
            var p=VisionBindingGameTest.open(c,"Armor Warning");
            check(p.rows()==3,"Missing armor warning threshold");
            int selected=armorThreshold()==25?0:2;
            click(c,p.optionX(selected,3)+8,p.optionY(2)+6,0);
            c.waitTicks(2);
            check(armorThreshold()==(selected==0?10:25),"Armor slider did not change");
            VisualWorldGameTest.capture(c,"126-armor-settings");
            var tags=VisionBindingGameTest.open(c,"Advanced NameTags");
            check(tags.rows()==3,"Missing armor size choice");
            for(int i=0;i<5;i++){
                click(c,tags.optionX(i,5)+tags.optionWidth(5)/2,tags.optionY(2)+tags.optionHeight()/2,0);
                c.waitTicks(2);
                check(Setting.TAG_ARMOR.value==50+i*25,"Armor size option did not change at "+i);
            }
            VisualWorldGameTest.capture(c,"151-armor-size");
            c.setScreen(()->null);
            c.runOnClient(mc->{
                int id=VisionHotkeys.combat(DIRECTION.ordinal());
                VisionHotkeys.assign(id,org.lwjgl.glfw.GLFW.GLFW_KEY_Y);
                var state=new Properties();
                for(var m:CombatModule.values())m.set(true);
                CombatModule.write(state);
                try {
                    VisionProfiles.save("combat-test");
                    for(var m:CombatModule.values())m.set(false);
                    Setting.ARMOR.value=15;
                    Setting.TAG_ARMOR.value=100;
                    VisionHotkeys.assign(id,0);
                    VisionProfiles.load("combat-test");
                    check(VisionHotkeys.code(id)==org.lwjgl.glfw.GLFW.GLFW_KEY_Y,"Missing combat hotkey");
                    var restored=new Properties();
                    CombatModule.write(restored);
                    check(state.equals(restored),"Combat profile changed on reload");
                    VisionProfiles.delete("combat-test");
                    VisionDashboardScreen.triggerModule(id);
                    check(!DIRECTION.enabled() && ARMOR_WARNING.enabled(),"Wrong module toggled");
                    for(var m:CombatModule.values())m.set(false);
                    Setting.TAG_ARMOR.value=100;
                    VisionAdvanced.load();
                    check(!DIRECTION.enabled() && ARMOR_WARNING.enabled() && armorThreshold()!=15
                            && Setting.TAG_ARMOR.value==150,
                        "Combat flags not persisted");
                } catch(Exception e){throw new AssertionError(e);}
            });
            System.out.println("[VisionMod][COMBAT_OPTIONS] PASS: armor scale and threshold UI, hotkeys, state and profile round-trip");
        } finally {
            c.setScreen(()->null);
            c.runOnClient(mc->{
                CombatModule.read(before);
                VisionAdvanced.save();
                VisionHotkeys.replaceAll(bindings);
                VisionCombatHud.clear();
            });
        }
    }
}
