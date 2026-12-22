package com.visionmod;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.item.component.ItemContainerContents;
import java.util.List;
import org.lwjgl.glfw.GLFW;
import static com.visionmod.VisionNamesAnimGameTest.worn;

final class VisionHudPreviewGameTest {
    static void duel(ClientGameTestContext c, TestSingleplayerContext world) throws Exception {
        var server = world.getServer();
        server.runCommand("gamemode survival @p");
        server.runOnServer(s -> {
            var p = s.getPlayerList().getPlayers().getFirst();
            p.addEffect(new MobEffectInstance(MobEffects.STRENGTH,1800,1,false,false,true));
            p.addEffect(new MobEffectInstance(MobEffects.SPEED,500,0,false,false,true));
            p.setItemSlot(EquipmentSlot.HEAD, worn(Items.DIAMOND_HELMET, 15));
            p.setItemSlot(EquipmentSlot.CHEST, worn(Items.DIAMOND_CHESTPLATE, 464));
            p.setItemSlot(EquipmentSlot.LEGS, worn(Items.DIAMOND_LEGGINGS, 288));
            p.setItemSlot(EquipmentSlot.FEET, worn(Items.DIAMOND_BOOTS, 142));
            p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.NETHERITE_SWORD));
        });
        c.runOnClient(mc -> {
            VisionExtras.armorHud = true;
            if (!VisionFeaturePack.enabled(1)) VisionFeaturePack.toggle(1);
            for (var module : List.of(CombatModule.FPS, CombatModule.KEYS, CombatModule.ARMOR_WARNING,
                                       CombatModule.EFFECTS)) module.set(true);
        });
        c.waitTicks(45);
        clean(c);
        VisualWorldGameTest.capture(c, "146-duel");
    }

    static void clean(ClientGameTestContext c) {
        c.runOnClient(mc -> {
            mc.gui.getChat().clearMessages(false);
            mc.getToastManager().clear();
        });
        c.waitTicks(2);
    }
    static void run(ClientGameTestContext c,TestSingleplayerContext world) throws Exception {
        c.getInput().resizeWindow(1280,720);
        c.runOnClient(mc->mc.options.guiScale().set(2));
        var server=world.getServer();
        c.setScreen(()->null);
        server.runCommand("tp @p 0.5 -60 0.5 0 3");
        server.runCommand("time set 1000");
        server.runCommand("clear @p");
        server.runCommand("effect clear @p");
        server.runCommand("gamemode survival @p");
        server.runOnServer(s->{
            var p=s.getPlayerList().getPlayers().getFirst();
            ItemStack box=Items.PURPLE_SHULKER_BOX.getDefaultInstance();
            box.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(List.of(
                new ItemStack(Items.DIAMOND_SWORD),new ItemStack(Items.GOLDEN_APPLE,16),
                new ItemStack(Items.ENDER_PEARL,12),new ItemStack(Items.TOTEM_OF_UNDYING),
                new ItemStack(Items.WIND_CHARGE,16),new ItemStack(Items.MACE),new ItemStack(Items.FIREWORK_ROCKET,32))));
            p.setItemSlot(EquipmentSlot.MAINHAND,box);
        });
        c.runOnClient(mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui=false;
            mc.setWindowActive(true);
            mc.mouseHandler.grabMouse();
            VisionModClient.enabled=true;
            for(var m:CombatModule.values())m.set(false);
            VisionExtras.armorHud=false;
            if(VisionFeaturePack.enabled(1))VisionFeaturePack.toggle(1);
            VisionTabHeads.enabled=true;
            VisionExtras.shulkerHud=VisionExtras.cps=VisionExtras.hungerHud=true;
            VisionWaypoints.sync(mc);
            VisionWaypoints.change(VisionWaypoints.scope(),-1,new VisionWaypoints.Pin("База",-36,-60,54,0xFF92DCCC,true));
            VisionAdvanced.waypoints=true;
        });
        c.waitTicks(15);
        c.getInput().holdKey(GLFW.GLFW_KEY_TAB);
        try {
            for(int i=0;i<4;i++)c.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
            clean(c);
            VisualWorldGameTest.capture(c,"141-utility");
        } finally { c.getInput().releaseKey(GLFW.GLFW_KEY_TAB); }
        c.runOnClient(mc -> {
            VisionTabHeads.enabled=false;
            VisionExtras.shulkerHud=VisionExtras.cps=VisionExtras.hungerHud=false;
            VisionAdvanced.rocketMode=VisionAdvanced.RocketMode.BOTH;
            VisionAdvanced.rocketTimer=true;
        });
        server.runCommand("item replace entity @p weapon.mainhand with minecraft:firework_rocket 16");
        server.runCommand("tp @p 0.5 -60 0.5 0 -7");
        c.waitTicks(8);
        server.runOnServer(s->{
            var player=s.getPlayerList().getPlayers().getFirst();
            var stack=new ItemStack(Items.FIREWORK_ROCKET);
            stack.set(DataComponents.FIREWORKS,new Fireworks(3,List.of()));
            s.overworld().addFreshEntity(new FireworkRocketEntity(s.overworld(),player,1.9,-59.8,5.5,stack));
        });
        c.waitTicks(5);
        clean(c);
        VisualWorldGameTest.capture(c,"142-rocket");
        c.runOnClient(mc->{
            VisionAdvanced.rocketTimer=false;
            VisionAdvanced.waypoints=false;
            for(int i:new int[]{2,3,4,5})if(!VisionFeaturePack.enabled(i))VisionFeaturePack.toggle(i);
        });
        server.runCommand("tp @p 0.5 -60 0.5 0 7");
        server.runCommand("item replace entity @p weapon.mainhand with minecraft:diamond_sword");
        server.runCommand("summon minecraft:husk 0.5 -60 3.2 {NoAI:1b,Silent:1b,Health:14f,Rotation:[180f,0f]}");
        server.runCommand("summon minecraft:arrow -3 -59 5 {NoGravity:1b}");
        server.runOnServer(s->{
            var level=s.overworld();
            var tnt=new PrimedTnt(level,3.8,-60,5.2,null);
            tnt.setFuse(84);
            level.addFreshEntity(tnt);
        });
        c.waitTicks(16);
        clean(c);
        VisualWorldGameTest.capture(c,"143-target");
    }
}
