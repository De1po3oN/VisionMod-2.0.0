package com.visionmod;

import com.visionmod.VisionHudLayout.Widget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** One editable group. Each piece supplies its own icon, durability and low-durability animation. */
final class VisionArmorHud {
    private static final EquipmentSlot[] SLOTS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final int ALERT = 0xF5FF9C90, TRACK = 0xB40B111E;
    private static final int CELL = 28, ROW = 21;
    private VisionArmorHud() {}

    // Keep each mode's existing saved position and zoom, but expose a single drag target.
    static Widget widget() {
        if (!VisionModClient.enabled) return null;
        if (VisionExtras.armorHud) return Widget.ARMOR;
        if (VisionFeaturePack.enabled(1)) return Widget.ARMOR_COLOR;
        return CombatModule.ARMOR_WARNING.active() ? Widget.ARMOR_WARNING : null;
    }

    private static boolean warningActive(Player player) {
        return CombatModule.ARMOR_WARNING.active() && player.isAlive() && !player.isSpectator();
    }

    static int damagedCount(Player player) {
        if (player == null || !warningActive(player)) return 0;
        int count = 0;
        for (var slot : SLOTS)
            if (VisionWarnings.lowDurability(player.getItemBySlot(slot), CombatModule.armorThreshold())) count++;
        return count;
    }

    // Two small, damped nudges over 0.35 s, then rest for the remainder of two seconds.
    static float shake(float ticks) {
        float t = ticks % 40f;
        if (!VisionAppearance.animations || t >= 7f) return 0f;
        return (float)Math.sin(t * (4 * Math.PI / 7)) * 1.8f * (1f - t / 7f);
    }

    /** Returns the space below the regular horizontal HUD for other widgets anchored on the left. */
    static int render(Minecraft mc, GuiGraphics g, int y, float partialTick) {
        Widget id = widget();
        if (id == null || mc.player.isSpectator() || !mc.player.isAlive()) return 0;
        boolean warningOnly = id == Widget.ARMOR_WARNING;
        boolean vertical = id == Widget.ARMOR_COLOR;
        boolean colored = VisionFeaturePack.enabled(1);
        boolean warn = warningActive(mc.player);
        int pieces = warningOnly ? damagedCount(mc.player) : SLOTS.length;
        boolean editing = VisionHudLayout.chatOpen(mc);
        if (pieces == 0 && !editing) return 0;
        int width = vertical ? 78 : pieces == 0 ? 70 : CELL * pieces;
        int height = vertical ? ROW * pieces : 32;
        int left = vertical ? g.guiWidth() - width - 12 : warningOnly ? 8 : 12;
        int top = vertical ? 18 : warningOnly ? 36 : y;
        try (var box = VisionHudLayout.draw(g, id, left, top, width, height)) {
            int index = 0;
            for (var slot : SLOTS) {
                ItemStack stack = mc.player.getItemBySlot(slot);
                boolean low = warn && VisionWarnings.lowDurability(stack, CombatModule.armorThreshold());
                if (warningOnly && !low) continue;
                int x = vertical ? 3 : index * CELL + (CELL - 16) / 2;
                int row = vertical ? index * ROW + 2 : 1;
                index++;
                if (stack.isEmpty()) {
                    if (editing) g.fill(x, row + 15, x + 16, row + 16, 0x8097A1B3);
                    continue;
                }
                // Only move the icon. Keep its value and meter fixed for readability.
                if (low && !editing) {
                    g.pose().pushMatrix();
                    g.pose().translate(shake(mc.player.tickCount % 40 + partialTick), 0);
                    g.renderItem(stack, x, row);
                    g.pose().popMatrix();
                } else g.renderItem(stack, x, row);
                if (!stack.isDamageableItem()) continue;
                int max = stack.getMaxDamage();
                int leftPoints = Math.max(0, max - stack.getDamageValue());
                float ratio = leftPoints / (float)max;
                String value = vertical ? leftPoints + " / " + max : Integer.toString(leftPoints);
                int color = low ? ALERT : colored ? EffectMath.blend(0xFFECAE8F, 0xFFA0D3BF, ratio) : 0xFFB4C7DC;
                int barX = vertical ? x + 20 : x;
                int barY = row + (vertical ? 12 : 17);
                int span = vertical ? width - barX - 4 : 16;
                int filled = leftPoints == 0 ? 0 : Math.max(1, Math.round(ratio * span));
                g.fill(barX, barY, barX + span, barY + 2, TRACK);
                if (filled > 0) g.fill(barX, barY, barX + filled, barY + 1, color);
                // Keep the full number even for equipment with custom durability.
                int textWidth = VisionFonts.width(mc.font, value);
                float scale = Math.min(1f, (vertical ? span : CELL - 2) / (float)textWidth);
                int textX = vertical ? barX : x + 8 - Math.round(textWidth * scale / 2);
                int textY = row + (vertical ? 1 : 21);
                g.pose().pushMatrix();
                g.pose().translate(textX, textY);
                g.pose().scale(scale, scale);
                VisionHudTheme.floating(g, mc.font, value, 0, 0, low ? ALERT : VisionHudTheme.TEXT);
                g.pose().popMatrix();
            }
            if (pieces == 0) {
                String hint = "Порог " + CombatModule.armorThreshold() + "%";
                VisionHudTheme.floating(g, mc.font, hint, (width - VisionFonts.width(mc.font, hint)) / 2, 12,
                    VisionHudTheme.TEXT);
            }
        }
        return id == Widget.ARMOR ? height + 6 : 0;
    }
}
