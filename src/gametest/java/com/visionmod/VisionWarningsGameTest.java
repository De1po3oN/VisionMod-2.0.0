package com.visionmod;

import com.mojang.authlib.GameProfile;
import com.visionmod.VisionHudLayout.Widget;
import java.util.EnumSet;
import java.util.UUID;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import org.lwjgl.glfw.GLFW;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static com.visionmod.GuiTestInput.check;

final class VisionWarningsGameTest {
    private static final int OTHER = -820014;
    private static final CombatModule[] MODULES = {
        CombatModule.TOTEMS, CombatModule.TOTEM_WARNING, CombatModule.ARMOR_WARNING
    };

    private static void setArmor(boolean normal, boolean colorful) {
        VisionExtras.armorHud = normal;
        if (VisionFeaturePack.enabled(1) != colorful) VisionFeaturePack.toggle(1);
    }

    private static void capture(ClientGameTestContext c, String name, Widget expected) throws Exception {
        c.runOnClient(mc -> {
            mc.gui.getChat().clearMessages(false);
            mc.getToastManager().clear();
        });
        c.waitTicks(2);
        VisualWorldGameTest.capture(c, name);
        var field = VisionHudLayout.class.getDeclaredField("drawn");
        field.setAccessible(true);
        c.runOnClient(mc -> {
            try {
                var drawn = (EnumSet<?>) field.get(null);
                var armor = EnumSet.of(Widget.ARMOR, Widget.ARMOR_COLOR, Widget.ARMOR_WARNING);
                armor.retainAll(drawn);
                check(armor.equals(EnumSet.of(expected)), name + " drew " + armor + " instead of " + expected);
                if (name.equals("129-all-hud"))
                    check(drawn.containsAll(EnumSet.of(Widget.FPS, Widget.KEYS, Widget.EFFECTS, Widget.TOTEMS)),
                        "Missing combined widgets: " + drawn);
            } catch (IllegalAccessException e) {
                throw new AssertionError(e);
            }
        });
    }

    private static ItemStack worn(Item item, int remaining) {
        ItemStack stack = item.getDefaultInstance();
        stack.setDamageValue(stack.getMaxDamage() - remaining);
        return stack;
    }

    private static void armorLayouts(ClientGameTestContext c, TestSingleplayerContext world) throws Exception {
        int[] screen = c.computeOnClient(mc -> new int[] {mc.getWindow().getScreenWidth(),
            mc.getWindow().getScreenHeight(), mc.options.guiScale().get()});
        var oldMode = c.computeOnClient(mc -> mc.gameMode.getPlayerMode());
        var modules = EnumSet.of(CombatModule.FPS, CombatModule.KEYS, CombatModule.EFFECTS);
        var active = c.computeOnClient(mc -> {
            var previous = EnumSet.copyOf(modules);
            previous.removeIf(m -> !m.enabled());
            return previous;
        });
        var server = world.getServer();
        try {
            c.getInput().resizeWindow(1280, 720);
            c.runOnClient(mc -> {
                mc.options.guiScale().set(2);
                setArmor(true, false);
            });
            server.runOnServer(s -> {
                var player = s.getPlayerList().getPlayers().getFirst();
                player.setItemSlot(EquipmentSlot.HEAD, worn(Items.DIAMOND_HELMET, 9));
                player.setItemSlot(EquipmentSlot.CHEST, worn(Items.DIAMOND_CHESTPLATE, 464));
                player.setItemSlot(EquipmentSlot.LEGS, worn(Items.DIAMOND_LEGGINGS, 288));
                player.setItemSlot(EquipmentSlot.FEET, worn(Items.DIAMOND_BOOTS, 142));
            });
            server.runCommand("gamemode survival @p");
            c.waitFor(mc -> mc.player.getItemBySlot(EquipmentSlot.FEET).is(Items.DIAMOND_BOOTS)
                && VisionWarnings.damagedCount() == 1 && !mc.player.isCreative(), 40);
            capture(c, "127-armor", Widget.ARMOR);
            c.runOnClient(mc -> setArmor(false, true));
            capture(c, "128-color", Widget.ARMOR_COLOR);
            c.runOnClient(mc -> {
                setArmor(true, true);
                modules.forEach(m -> m.set(true));
                mc.setWindowActive(true);
                mc.mouseHandler.grabMouse();
                VisionWarnings.popped(mc, (RemotePlayer) mc.level.getEntity(OTHER));
            });
            server.runCommand("effect give @p minecraft:strength 90 1");
            server.runCommand("effect give @p minecraft:speed 25");
            c.waitFor(mc -> mc.player.hasEffect(MobEffects.STRENGTH) && mc.player.hasEffect(MobEffects.SPEED), 40);
            c.getInput().holdKey(GLFW.GLFW_KEY_W);
            try {
                capture(c, "129-all-hud", Widget.ARMOR);
            } finally {
                c.getInput().releaseKey(GLFW.GLFW_KEY_W);
            }
        } finally {
            server.runCommand("effect clear @p minecraft:strength");
            server.runCommand("effect clear @p minecraft:speed");
            server.runCommand("gamemode " + oldMode.getName() + " @p");
            c.runOnClient(mc -> {
                modules.forEach(m -> m.set(active.contains(m)));
                mc.options.guiScale().set(screen[2]);
            });
            c.getInput().resizeWindow(screen[0], screen[1]);
        }
    }

    static void run(ClientGameTestContext c, TestSingleplayerContext world) throws Exception {
        boolean[] saved = c.computeOnClient(mc -> {
            boolean animations = VisionAppearance.animations;
            try {
                VisionAppearance.animations = true;
                check(VisionArmorHud.shake(1) > 0 && VisionArmorHud.shake(2.5f) < 0
                    && VisionArmorHud.shake(17) == 0 && VisionArmorHud.shake(41) == VisionArmorHud.shake(1),
                    "Expected a short repeating armor nudge followed by rest");
                VisionAppearance.animations = false;
                check(VisionArmorHud.shake(1) == 0, "Disabled animations still moved armor");
            } finally { VisionAppearance.animations = animations; }
            var helmet = Items.DIAMOND_HELMET.getDefaultInstance();
            for (int threshold : CombatModule.Setting.ARMOR.options) {
                int limit = helmet.getMaxDamage() * threshold / 100;
                helmet.setDamageValue(helmet.getMaxDamage() - limit);
                check(VisionWarnings.lowDurability(helmet, threshold), "Missing warning at " + threshold + "%");
                helmet.setDamageValue(helmet.getMaxDamage() - limit - 1);
                check(!VisionWarnings.lowDurability(helmet, threshold), "Early warning above " + threshold + "%");
            }
            boolean[] flags = {VisionModClient.enabled, mc.options.hideGui, MODULES[0].enabled(),
                    MODULES[1].enabled(), MODULES[2].enabled(), VisionExtras.armorHud, VisionFeaturePack.enabled(1)};
            setArmor(false, false);
            VisionModClient.enabled = true;
            for (var module : MODULES) module.set(true);
            mc.options.hideGui = false;
            VisionWarnings.clear();
            return flags;
        });
        ItemStack[] inventory = new ItemStack[Inventory.INVENTORY_SIZE + 5];
        int slot = c.computeOnClient(mc -> (mc.player.getInventory().getSelectedSlot() + 3) % 9);
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var inv = player.getInventory();
            for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
                inventory[i] = inv.getItem(i).copy();
                if (inv.getItem(i).is(Items.TOTEM_OF_UNDYING)) inv.setItem(i, ItemStack.EMPTY);
            }
            inventory[Inventory.INVENTORY_SIZE] = player.getOffhandItem().copy();
            inventory[Inventory.INVENTORY_SIZE + 1] = player.getItemBySlot(EquipmentSlot.HEAD).copy();
            inventory[Inventory.INVENTORY_SIZE + 2] = player.getItemBySlot(EquipmentSlot.CHEST).copy();
            inventory[Inventory.INVENTORY_SIZE + 3] = player.getItemBySlot(EquipmentSlot.LEGS).copy();
            inventory[Inventory.INVENTORY_SIZE + 4] = player.getItemBySlot(EquipmentSlot.FEET).copy();
            player.setItemSlot(EquipmentSlot.HEAD, worn(Items.DIAMOND_HELMET, 9));
            player.setItemSlot(EquipmentSlot.OFFHAND, Items.TOTEM_OF_UNDYING.getDefaultInstance());
            inv.setItem(slot, Items.TOTEM_OF_UNDYING.getDefaultInstance());
            inv.setItem(14, Items.TOTEM_OF_UNDYING.getDefaultInstance());
        });
        try {
            c.waitFor(mc -> mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)
                && VisionWarnings.damagedCount() > 0, 60);
            int damagedBefore = c.computeOnClient(mc -> VisionWarnings.damagedCount());
            c.runOnClient(mc -> {
                check(VisionWarnings.pops(mc.player) == 0, "Inventory changes counted as totem activations");
                var other = new RemotePlayer(mc.level, new GameProfile(UUID.randomUUID(), "North"));
                other.setId(OTHER);
                other.setPos(mc.player.getX() + 4, mc.player.getY(), mc.player.getZ());
                mc.level.addEntity(other);
                other.setInvisible(true);
                VisionWarnings.popped(mc, other);
                check(VisionWarnings.pops(other) == 0, "Invisible player generated totem feedback");
                other.setInvisible(false);
                VisionWarnings.popped(mc, other);
                VisionWarnings.popped(mc, other);
                check(VisionWarnings.pops(other) == 2 && VisionWarnings.pops(mc.player) == 0,
                        "Player counts must be independent");
            });
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                // Intentionally notify before inventory sync, as in vanilla.
                player.connection.send(new ClientboundEntityEventPacket(player, EntityEvent.PROTECTED_FROM_DEATH));
                player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            });
            c.waitFor(mc -> VisionWarnings.pops(mc.player) == 1 && VisionWarnings.remaining() == 2
                && VisionWarnings.reserveSlot() == slot, 40);
            c.waitTicks(43);
            c.runOnClient(mc -> {
                check(mc.player.getOffhandItem().isEmpty() && mc.player.getInventory().getItem(slot).is(Items.TOTEM_OF_UNDYING)
                        && mc.player.getInventory().getSelectedSlot() != slot, "A warning moved or selected a spare totem");
                check(VisionWarnings.pops(mc.player) == 1, "Duplicate activations from a single packet");
            });
            capture(c, "122-warnings", Widget.ARMOR_WARNING);
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                player.getInventory().setItem(slot, ItemStack.EMPTY);
                player.setItemSlot(EquipmentSlot.HEAD, Items.DIAMOND_HELMET.getDefaultInstance());
            });
            c.waitFor(mc -> VisionWarnings.remaining() == 1 && VisionWarnings.reserveSlot() == 14, 25);
            c.runOnClient(mc -> {
                check(mc.player.getItemBySlot(EquipmentSlot.HEAD).getDamageValue() == 0,
                        "Helmet repair did not reach client");
                check(VisionWarnings.damagedCount() == damagedBefore - 1, "Repaired armor still triggered an alert");
                for (var module : MODULES) module.set(false);
            });
            c.waitTicks(2);
            c.runOnClient(mc -> {
                for (var module : MODULES) module.set(true);
                check(VisionWarnings.pops(mc.player) == 0 && VisionWarnings.reserveSlot() < 0,
                        "Stale counts or slot survived disable");
            });
            armorLayouts(c, world);
            System.out.println("[VisionMod][WARNINGS] PASS: event, visibility, independent counts, inventory sync, warning only, armor repair, reset, four armor layouts without duplicates");
        } finally {
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) player.getInventory().setItem(i, inventory[i]);
                player.setItemSlot(EquipmentSlot.OFFHAND, inventory[Inventory.INVENTORY_SIZE]);
                player.setItemSlot(EquipmentSlot.HEAD, inventory[Inventory.INVENTORY_SIZE + 1]);
                player.setItemSlot(EquipmentSlot.CHEST, inventory[Inventory.INVENTORY_SIZE + 2]);
                player.setItemSlot(EquipmentSlot.LEGS, inventory[Inventory.INVENTORY_SIZE + 3]);
                player.setItemSlot(EquipmentSlot.FEET, inventory[Inventory.INVENTORY_SIZE + 4]);
            });
            c.runOnClient(mc -> {
                mc.level.removeEntity(OTHER, Entity.RemovalReason.DISCARDED);
                for (int i = 0; i < MODULES.length; i++) MODULES[i].set(saved[i + 2]);
                setArmor(saved[5], saved[6]);
                mc.options.hideGui = saved[1];
                VisionModClient.enabled = saved[0];
                VisionWarnings.clear();
            });
            c.waitTicks(3);
            c.runOnClient(mc -> {
                mc.gui.getChat().clearMessages(false);
                mc.getToastManager().clear();
            });
        }
    }
}
