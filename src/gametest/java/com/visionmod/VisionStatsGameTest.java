package com.visionmod;

import java.util.EnumSet;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;
import static com.visionmod.GuiTestInput.check;

final class VisionStatsGameTest {
    static void run(ClientGameTestContext c, TestSingleplayerContext world) throws Exception {
        var modules = EnumSet.of(CombatModule.SHIELD, CombatModule.EFFECTS, CombatModule.MACE,
            CombatModule.KEYS, CombatModule.FPS);
        boolean master = c.computeOnClient(mc -> VisionModClient.enabled);
        var original = c.computeOnClient(mc -> mc.player.getMainHandItem().copy());
        var previous = c.computeOnClient(mc -> {
            var active = EnumSet.copyOf(modules);
            active.removeIf(m -> !m.enabled());
            return active;
        });
        var server = world.getServer();
        var shield = new ItemStack(Items.SHIELD);
        try {
            c.runOnClient(mc -> {
                VisionModClient.enabled = true;
                modules.forEach(m -> m.set(true));
                mc.player.setItemSlot(EquipmentSlot.MAINHAND, shield);
                check(VisionStatsHud.duration(new MobEffectInstance(MobEffects.SPEED, 1220), 20).equals("1:01"),
                    "Minute conversion");
                check(VisionStatsHud.duration(new MobEffectInstance(MobEffects.SPEED, 1), 20).equals("0,1 с"),
                    "Last tick disappeared too early");
                check(VisionStatsHud.duration(new MobEffectInstance(MobEffects.SPEED, -1), 20).equals("∞"),
                    "Infinite effect time");
                mc.setWindowActive(true);
                mc.mouseHandler.grabMouse();
            });
            server.runCommand("effect give @p minecraft:strength 90 1");
            server.runCommand("effect give @p minecraft:speed 25");
            c.waitFor(mc -> mc.player.hasEffect(MobEffects.STRENGTH) && mc.player.hasEffect(MobEffects.SPEED),60);
            c.runOnClient(mc -> {
                mc.player.getCooldowns().addCooldown(shield, 73);
                check(VisionStatsHud.shieldTicks(mc) == 73, "Custom shield cooldown length");
                mc.player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.MACE));
                double distance = mc.player.fallDistance;
                try {
                    mc.player.fallDistance = 1.5;
                    check(VisionStatsHud.smashBonus(mc.player) == 0, "Smash threshold");
                    mc.player.fallDistance = 4;
                    check(VisionStatsHud.smashBonus(mc.player) == 14, "Smash mid-range");
                    mc.player.fallDistance = 9;
                    check(VisionStatsHud.smashBonus(mc.player) == 23, "Smash long fall");
                } finally {
                    mc.player.fallDistance = distance;
                }
            });
            c.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
            c.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
            c.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
            c.getInput().holdKey(GLFW.GLFW_KEY_W);
            try {
                c.waitTicks(4);
                c.runOnClient(mc -> {
                    mc.gui.getChat().clearMessages(false);
                    int remaining = VisionStatsHud.shieldTicks(mc);
                    check(remaining > 0 && remaining < 73, "Shield timer stopped after switching slots");
                    check(VisionExtras.clickRate(true)==2 && VisionExtras.clickRate(false)==1, "Left/right CPS");
                    check(mc.options.keyUp.isDown(), "Physical input was lost");
                });
                VisualWorldGameTest.capture(c, "121-stats");
            } finally {
                c.getInput().releaseKey(GLFW.GLFW_KEY_W);
            }
            c.runOnClient(mc -> CombatModule.EFFECTS.set(false));
            c.waitTicks(2);
            VisualWorldGameTest.capture(c, "131-effects-off");
            c.runOnClient(mc -> {
                check(mc.player.hasEffect(MobEffects.STRENGTH) && mc.player.hasEffect(MobEffects.SPEED),
                    "Switching timer off must preserve potion effects");
                CombatModule.EFFECTS.set(true);
            });
            System.out.println("[VisionMod][STATS] PASS: timers, shield swap, smash thresholds, input, HUD capture");
        } finally {
            server.runCommand("effect clear @p minecraft:strength");
            server.runCommand("effect clear @p minecraft:speed");
            c.runOnClient(mc -> {
                var cooldowns = mc.player.getCooldowns();
                cooldowns.removeCooldown(cooldowns.getCooldownGroup(shield));
                check(VisionStatsHud.shieldTicks(mc) == 0, "Removed cooldown still visible");
                mc.player.setItemSlot(EquipmentSlot.MAINHAND, original);
                modules.forEach(m -> m.set(previous.contains(m)));
                VisionModClient.enabled = master;
            });
        }
    }
}
