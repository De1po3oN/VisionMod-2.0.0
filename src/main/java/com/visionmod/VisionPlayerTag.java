package com.visionmod;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.Player;

/** Snapshot of the displayed stats. Never keep a reference to a player or world in the label cache. */
public record VisionPlayerTag(int health, int maximum, int armor, int meters, int pops, boolean detailed) {
    private static final Map<VisionPlayerTag, Component> LABELS = new HashMap<>();

    public static Component label(Avatar player, boolean detailed) {
        var local = Minecraft.getInstance().player;
        int pops = detailed && CombatModule.TOTEMS.active() && player instanceof Player p ? VisionWarnings.pops(p) : 0;
        var stats = new VisionPlayerTag(
            Math.max(0, Math.round(player.getHealth() * 10)),
            Math.max(10, Math.round(player.getMaxHealth() * 10)),
            detailed ? player.getArmorValue() : 0,
            detailed && local != null ? Math.round(local.distanceTo(player)) : 0,
            pops, detailed);
        var label = LABELS.get(stats);
        if (label == null) {
            if (LABELS.size() >= 256) LABELS.clear();
            label = stats.format();
            LABELS.put(stats, label);
        }
        return label;
    }

    private Component format() {
        if (!detailed) {
            int slots = Math.min(20, (int) Math.ceil(maximum / 20f));
            int filled = Math.min(slots, (int) Math.ceil(health / 20f));
            return Component.literal("♥".repeat(filled)).withStyle(ChatFormatting.RED)
                .append(Component.literal("♡".repeat(slots - filled)).withStyle(ChatFormatting.GRAY))
                .append(Component.literal("  " + health / 10f + "/" + maximum / 10f + " HP").withStyle(ChatFormatting.WHITE));
        }
        var label = Component.literal("♥ " + points(health) + "/" + points(maximum)).withStyle(ChatFormatting.RED)
            .append(Component.literal("   Броня " + armor).withStyle(ChatFormatting.AQUA))
            .append(Component.literal("   " + meters + " м").withStyle(ChatFormatting.WHITE));
        if (pops > 0) label.append(Component.literal("   Тотемы " + pops).withStyle(ChatFormatting.GOLD));
        return label;
    }

    private static String points(int tenths) {
        return tenths % 10 == 0 ? Integer.toString(tenths / 10) : Float.toString(tenths / 10f);
    }
}
