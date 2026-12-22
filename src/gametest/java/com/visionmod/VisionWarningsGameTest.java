package com.visionmod;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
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

    static void run(ClientGameTestContext c, TestSingleplayerContext world) throws Exception {
        boolean[] saved = c.computeOnClient(mc -> {
            var helmet = Items.DIAMOND_HELMET.getDefaultInstance();
            for (int threshold : CombatModule.Setting.ARMOR.options) {
                int limit = helmet.getMaxDamage() * threshold / 100;
                helmet.setDamageValue(helmet.getMaxDamage() - limit);
                check(VisionWarnings.lowDurability(helmet, threshold), "Missing warning at " + threshold + "%");
                helmet.setDamageValue(helmet.getMaxDamage() - limit - 1);
                check(!VisionWarnings.lowDurability(helmet, threshold), "Early warning above " + threshold + "%");
            }
            boolean[] flags = {VisionModClient.enabled, mc.options.hideGui, MODULES[0].enabled(),
                    MODULES[1].enabled(), MODULES[2].enabled()};
            VisionModClient.enabled = true;
            for (var module : MODULES) module.set(true);
            mc.options.hideGui = false;
            VisionWarnings.clear();
            return flags;
        });
        ItemStack[] inventory = new ItemStack[Inventory.INVENTORY_SIZE + 2];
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
            ItemStack helmet = Items.DIAMOND_HELMET.getDefaultInstance();
            helmet.setDamageValue(helmet.getMaxDamage() - 9);
            player.setItemSlot(EquipmentSlot.HEAD, helmet);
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
            VisualWorldGameTest.capture(c, "122-warnings");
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
            System.out.println("[VisionMod][WARNINGS] PASS: event, visibility, independent counts, inventory sync, warning only, armor repair, reset");
        } finally {
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) player.getInventory().setItem(i, inventory[i]);
                player.setItemSlot(EquipmentSlot.OFFHAND, inventory[Inventory.INVENTORY_SIZE]);
                player.setItemSlot(EquipmentSlot.HEAD, inventory[Inventory.INVENTORY_SIZE + 1]);
            });
            c.runOnClient(mc -> {
                mc.level.removeEntity(OTHER, Entity.RemovalReason.DISCARDED);
                for (int i = 0; i < MODULES.length; i++) MODULES[i].set(saved[i + 2]);
                mc.options.hideGui = saved[1];
                VisionModClient.enabled = saved[0];
                VisionWarnings.clear();
            });
            c.waitTicks(3);
        }
    }
}
