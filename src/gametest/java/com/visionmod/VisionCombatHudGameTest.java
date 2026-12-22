package com.visionmod;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import static com.visionmod.CombatModule.*;
import static com.visionmod.GuiTestInput.check;

/** Final scenario in a disposable integrated world. All damage originates on the server. */
final class VisionCombatHudGameTest {
    private static final String TARGET = "@e[tag=vision_combat_target,limit=1]";
    private static final String HIT = "damage " + TARGET + " 4 minecraft:player_attack by @p";
    private static final String FROM_TARGET = " minecraft:mob_attack by " + TARGET;

    private static LivingEntity target(Minecraft mc) {
        for (var e : mc.level.entitiesForRendering()) {
            if (e instanceof LivingEntity mob && mob.getType() == EntityType.HUSK && mob.distanceTo(mc.player) < 10)
                return mob;
        }
        return null;
    }

    static void run(ClientGameTestContext c, TestSingleplayerContext world) throws Exception {
        var server = world.getServer();
        c.setScreen(() -> null);
        c.runOnClient(mc -> {
            mc.setWindowActive(true);
            mc.mouseHandler.grabMouse();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = false;
            VisionModClient.enabled = true;
            VisionCombatHud.clear();
            for (var m : new CombatModule[]{DAMAGE, COMBO, DIRECTION, RECAP, DEATH}) m.set(true);
            VisionWaypoints.sync(mc);
        });
        var pins = c.computeOnClient(mc -> VisionWaypoints.all());
        server.runCommand("tp @p 0.5 -60 0.5 0 0");
        server.runCommand("summon minecraft:husk 0.5 -60 4.5 {NoAI:1b,Silent:1b,PersistenceRequired:1b,Tags:[\"vision_combat_target\"]}");
        // Remove the husk's innate armor so the expected damage is exactly 3 x 4 HP.
        server.runCommand("attribute " + TARGET + " minecraft:armor base set 0");
        c.waitFor(mc -> mc.player.tickCount >= 65 && target(mc) != null, 100);
        String name = c.computeOnClient(mc -> target(mc).getName().getString());

        server.runCommand(HIT);
        c.waitFor(mc -> VisionCombatHud.combo() == 1 && VisionCombatHud.numberCount() == 1, 25);
        c.waitTicks(13);
        server.runCommand(HIT);
        c.waitFor(mc -> VisionCombatHud.combo() == 2 && VisionCombatHud.numberCount() >= 1, 25);
        c.runOnClient(mc -> mc.gui.getChat().clearMessages(false));
        c.waitTicks(4);
        VisualWorldGameTest.capture(c, "130-combo");
        server.runCommand("gamemode survival @p");
        c.waitTicks(13);
        server.runCommand("damage @p 2" + FROM_TARGET);
        c.waitFor(mc -> VisionCombatHud.directionCount() == 1 && VisionCombatHud.combo() == 0, 25);

        server.runCommand(HIT);
        c.waitFor(mc -> VisionCombatHud.combo() == 1 && VisionCombatHud.numberCount() > 0, 20);
        c.waitTicks(4);
        c.runOnClient(mc -> {
            mc.gui.getChat().clearMessages(false);
            check(target(mc).getHealth() == 8, "Unexpected server-reported target HP");
            check(VisionCombatHud.directionCount() == 1, "Incoming hit indicator vanished after counterattack");
        });
        VisualWorldGameTest.capture(c, "124-combat");

        c.waitTicks(12);
        var pos = c.computeOnClient(mc -> mc.player.blockPosition());
        server.runCommand("damage @p 100" + FROM_TARGET);
        c.waitFor(mc -> mc.screen instanceof DeathScreen && VisionCombatHud.summary() != null, 60);
        c.waitTicks(4);
        c.runOnClient(mc -> {
            var recap = VisionCombatHud.summary();
            check(recap.cause().equals(name) && recap.health().endsWith(" 8 HP") && recap.dealt().endsWith(" 12"),
                "Incorrect attacker, remaining HP or cumulative damage: " + recap);
            var saved = VisionWaypoints.all();
            check(saved.size() == pins.size()+1 && saved.subList(0, pins.size()).equals(pins),
                "Death event duplicated a waypoint or overwrote existing waypoints");
            var point = saved.getLast();
            check(point.death() && point.visible() && point.x() == pos.getX() && point.y() == pos.getY()
                && point.z() == pos.getZ(), "Wrong death waypoint " + point + " expected " + pos);
            VisionWaypoints.reload();
            check(VisionWaypoints.all().equals(saved), "Death waypoint did not survive reload");
        });
        VisualWorldGameTest.capture(c, "125-recap");
        c.getInput().resizeWindow(1280,720);
        c.waitTicks(3);
        VisualWorldGameTest.capture(c, "132-recap-wide");
        System.out.println("[VisionMod][COMBAT] PASS: three attributed hits, combo reset, direction, recap and persisted death coordinates");
    }
}
